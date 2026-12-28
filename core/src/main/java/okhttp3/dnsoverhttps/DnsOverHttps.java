/*
 * Copyright (C) 2018 Square, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package okhttp3.dnsoverhttps;

import android.util.Log;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.CacheControl;
import okhttp3.Dns;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;
import okio.ByteString;

/**
 * DNS over HTTPS implementation.
 * <p>
 * Implementation of https://tools.ietf.org/html/draft-ietf-doh-dns-over-https-13
 *
 * <blockquote>A DNS API client encodes a single DNS query into an HTTP request
 * using either the HTTP GET or POST method and the other requirements
 * of this section.  The DNS API server defines the URI used by the
 * request through the use of a URI Template.</blockquote>
 *
 * <h3>Warning: This is a non-final API.</h3>
 *
 * <p><strong>As of OkHttp 3.11, this feature is an unstable preview: the API is subject to change,
 * and the implementation is incomplete. We expect that OkHttp 3.12 or 3.13 will finalize this API.
 * Until then, expect API and behavior changes when you update your OkHttp dependency.</strong>
 */
public class DnsOverHttps implements Dns {
    public static final MediaType DNS_MESSAGE = MediaType.get("application/dns-message");
    public static final int MAX_RESPONSE_SIZE = 64 * 1024;
    private final OkHttpClient client;
    private HttpUrl url;
    private final boolean includeIPv6;
    private final boolean post;
    private final boolean resolvePrivateAddresses;
    private final boolean resolvePublicAddresses;
    /** 按 DNS 记录 TTL 的内存缓存：DoH 服务端不一定给 HTTP 缓存头，原来只靠 dohcache 时同一域名反复真查。TTL 封顶 1 小时，0 不缓存。 */
    private static final long MAX_TTL_SECONDS = 3600;
    private static final int MAX_CACHE_ENTRIES = 512;
    /** A 先到后给 AAAA 的短宽限：同批并发查询通常相差很小，等这一小会儿能把 v6
     * 一并交给 OkHttp 做连接回退；AAAA 慢/无响应时最多多等这么久，不等齐。 */
    private static final long IPV6_GRACE_MS = 250;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    private static final class Cached {
        final List<InetAddress> addresses;
        final long expiresAtNanos;

        Cached(List<InetAddress> addresses, long ttlSeconds) {
            this.addresses = addresses;
            this.expiresAtNanos = System.nanoTime() + ttlSeconds * 1_000_000_000L;
        }
    }

    DnsOverHttps(Builder builder) {
        if (builder.client == null) {
            throw new NullPointerException("client not set");
        }
        if (builder.url == null) {
            // throw new NullPointerException("url not set");
        }

        this.url = builder.url;
        this.includeIPv6 = builder.includeIPv6;
        this.post = builder.post;
        this.resolvePrivateAddresses = builder.resolvePrivateAddresses;
        this.resolvePublicAddresses = builder.resolvePublicAddresses;
        this.client = builder.client.newBuilder().dns(buildBootstrapClient(builder)).build();
    }

    public void setUrl(HttpUrl newUrl) {
        this.url = newUrl;
        cache.clear();
    }

    private static Dns buildBootstrapClient(Builder builder) {
        List<InetAddress> hosts = builder.bootstrapDnsHosts;

        if (hosts != null) {
            return new BootstrapDns(builder.url.host(), hosts);
        } else {
            return builder.systemDns;
        }
    }

    public HttpUrl url() {
        return url;
    }

    public boolean post() {
        return post;
    }

    public boolean includeIPv6() {
        return includeIPv6;
    }

    public OkHttpClient client() {
        return client;
    }

    public boolean resolvePrivateAddresses() {
        return resolvePrivateAddresses;
    }

    public boolean resolvePublicAddresses() {
        return resolvePublicAddresses;
    }

    @Override
    public List<InetAddress> lookup(String hostname) throws UnknownHostException {
        if (this.url == null)
            return Dns.SYSTEM.lookup(hostname);
        if (!resolvePrivateAddresses || !resolvePublicAddresses) {
            boolean privateHost = isPrivateHost(hostname);

            if (privateHost && !resolvePrivateAddresses) {
                throw new UnknownHostException("private hosts not resolved");
            }

            if (!privateHost && !resolvePublicAddresses) {
                throw new UnknownHostException("public hosts not resolved");
            }
        }
        return lookupHttps(hostname);
    }

    public byte[] lookupHttpsForwardSync(String hostname) throws Throwable {
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        try {
            byteArrayOutputStream.write(executeRequestsSync(hostname, DnsRecordCodec.TYPE_A));
        } finally {

        }
        try {
            byteArrayOutputStream.write(executeRequestsSync(hostname, DnsRecordCodec.TYPE_AAAA));
        } finally {

        }
        return byteArrayOutputStream.toByteArray();
    }

    /** 一次查询的 A/AAAA 汇合状态：A 有结果先拍板，再短等 AAAA 合并做 v6 回退；
     * A 空/失败才等 AAAA 兜底。AAAA 慢/无响应最多多等 IPV6_GRACE_MS，不等齐。 */
    private static final class LookupState {
        final boolean includeIPv6;
        final CountDownLatch decided = new CountDownLatch(1);
        final CountDownLatch bothDone = new CountDownLatch(1);
        final List<Exception> failures = new ArrayList<>(2);
        List<InetAddress> aAddresses = new ArrayList<>();
        List<InetAddress> aaaaAddresses = new ArrayList<>();
        long aTtl;
        long aaaaTtl;
        boolean aDone;
        boolean aaaaDone;

        LookupState(boolean includeIPv6) {
            this.includeIPv6 = includeIPv6;
            this.aaaaDone = !includeIPv6;
        }

        synchronized void complete(int type, DnsRecordCodec.Decoded decoded) {
            if (type == DnsRecordCodec.TYPE_A) {
                aAddresses = decoded.addresses;
                aTtl = decoded.ttlSeconds;
                aDone = true;
            } else {
                aaaaAddresses = decoded.addresses;
                aaaaTtl = decoded.ttlSeconds;
                aaaaDone = true;
            }
            if (isDecidedLocked()) decided.countDown();
            if (aDone && aaaaDone) bothDone.countDown();
        }

        synchronized void fail(int type, Exception error) {
            failures.add(error);
            if (type == DnsRecordCodec.TYPE_A) aDone = true;
            else aaaaDone = true;
            if (isDecidedLocked()) decided.countDown();
            if (aDone && aaaaDone) bothDone.countDown();
        }

        private boolean isDecidedLocked() {
            // A 拿到地址立刻返回；A 空/失败才等 AAAA 兜底
            return (aDone && !aAddresses.isEmpty()) || (aDone && aaaaDone);
        }

        synchronized boolean isDecided() {
            return isDecidedLocked();
        }

        synchronized boolean needsNetwork(int type) {
            return type == DnsRecordCodec.TYPE_A ? !aDone : !aaaaDone;
        }
    }

    private List<InetAddress> lookupHttps(String hostname) throws UnknownHostException {
        String key = hostname.toLowerCase(Locale.ROOT);
        Cached cached = cache.get(key);
        if (cached != null) {
            if (System.nanoTime() < cached.expiresAtNanos) return new ArrayList<>(cached.addresses);
            cache.remove(key, cached);
        }

        LookupState state = new LookupState(includeIPv6);
        // 先看 HTTP 缓存：A/AAAA 都查缓存，命中就合并，不为 v6 额外发网络请求
        DnsRecordCodec.Decoded aCached = tryCacheOnly(hostname, DnsRecordCodec.TYPE_A, state);
        if (aCached != null) state.complete(DnsRecordCodec.TYPE_A, aCached);
        if (includeIPv6) {
            DnsRecordCodec.Decoded aaaaCached = tryCacheOnly(hostname, DnsRecordCodec.TYPE_AAAA, state);
            if (aaaaCached != null) state.complete(DnsRecordCodec.TYPE_AAAA, aaaaCached);
        }
        boolean aFromCache = aCached != null && !aCached.addresses.isEmpty();

        List<okhttp3.Call> pending = new ArrayList<>(2);
        if (!state.isDecided()) {
            if (state.needsNetwork(DnsRecordCodec.TYPE_A)) {
                pending.add(enqueueLookup(hostname, DnsRecordCodec.TYPE_A, state));
            }
            if (!state.isDecided() && includeIPv6 && state.needsNetwork(DnsRecordCodec.TYPE_AAAA)) {
                pending.add(enqueueLookup(hostname, DnsRecordCodec.TYPE_AAAA, state));
            }
            try {
                state.decided.await();
                // A 已有结果但 AAAA 还在飞：短等合并 v6，OkHttp 连接 v4 失败时能回退 v6。
                // A 来自缓存时不为 AAAA 发起/等待网络（上面只查了缓存），保持缓存命中零等待。
                boolean waitV6;
                synchronized (state) {
                    waitV6 = includeIPv6 && !aFromCache && !state.aAddresses.isEmpty() && !state.aaaaDone;
                }
                if (waitV6) state.bothDone.await(IPV6_GRACE_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                synchronized (state) {
                    state.failures.add(e);
                }
            }
            // 宽限后还没回来的 AAAA 掐掉，不占连接
            for (okhttp3.Call call : pending) call.cancel();
        }

        List<InetAddress> results;
        long ttl;
        synchronized (state) {
            // A 在前、AAAA 在后合并去重：OkHttp 先试 v4，失败自动回退 v6
            LinkedHashSet<InetAddress> merged = new LinkedHashSet<>(state.aAddresses);
            merged.addAll(state.aaaaAddresses);
            results = new ArrayList<>(merged);
            // 缓存时长取两类记录里较短的正 TTL，任一类过期就重查
            if (state.aTtl > 0 && state.aaaaTtl > 0) ttl = Math.min(state.aTtl, state.aaaaTtl);
            else ttl = Math.max(state.aTtl, state.aaaaTtl);
        }
        if (!results.isEmpty()) {
            storeCache(key, results, ttl);
            return results;
        }
        return Dns.SYSTEM.lookup(hostname);
    }

    private void storeCache(String key, List<InetAddress> addresses, long ttlSeconds) {
        if (ttlSeconds <= 0 || addresses.isEmpty()) return;
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            long now = System.nanoTime();
            cache.entrySet().removeIf(entry -> now >= entry.getValue().expiresAtNanos);
            if (cache.size() >= MAX_CACHE_ENTRIES) cache.clear();
        }
        cache.put(key, new Cached(new ArrayList<>(addresses), Math.min(ttlSeconds, MAX_TTL_SECONDS)));
    }

    private DnsRecordCodec.Decoded tryCacheOnly(String hostname, int type, LookupState state) {
        Response response = getCacheOnlyResponse(buildRequest(hostname, type));
        if (response == null) return null;
        try {
            return readResponse(hostname, response);
        } catch (Exception e) {
            // 缓存条目坏了就当没命中，走网络重查
            synchronized (state) {
                state.failures.add(e);
            }
            return null;
        }
    }

    private okhttp3.Call enqueueLookup(final String hostname, final int type, final LookupState state) {
        okhttp3.Call call = client.newCall(buildRequest(hostname, type));
        call.enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(okhttp3.Call call, IOException e) {
                state.fail(type, e);
            }

            @Override
            public void onResponse(okhttp3.Call call, Response response) {
                try {
                    state.complete(type, readResponse(hostname, response));
                } catch (Exception e) {
                    state.fail(type, e);
                }
            }
        });
        return call;
    }

    private byte[] executeRequestsSync(String hostname, int type) throws IOException {
        okhttp3.Request request = buildRequest(hostname, type);
        Response response = getCacheOnlyResponse(request);
        if (response == null) {
            response = client.newCall(request).execute();
        }
        try {
            if (!response.isSuccessful()) {
                throw new IOException("response: " + response.code() + " " + response.message());
            }
            return readCapped(response.body());
        } finally {
            response.close();
        }
    }

    /** 响应体封顶读：Content-Length 可缺失，以实际读到的字节判超限。 */
    private static byte[] readCapped(ResponseBody body) throws IOException {
        if (body == null) return new byte[0];
        if (body.contentLength() > MAX_RESPONSE_SIZE) {
            throw new IOException("response size exceeds limit (" + MAX_RESPONSE_SIZE
                    + " bytes): " + body.contentLength() + " bytes");
        }
        BufferedSource source = body.source();
        Buffer buffer = new Buffer();
        while (buffer.size() <= MAX_RESPONSE_SIZE) {
            long read = source.read(buffer, Math.min(8192L, MAX_RESPONSE_SIZE + 1L - buffer.size()));
            if (read == -1) break;
        }
        if (buffer.size() > MAX_RESPONSE_SIZE) {
            throw new IOException("response size exceeds limit (" + MAX_RESPONSE_SIZE + " bytes)");
        }
        return buffer.readByteArray();
    }

    private List<InetAddress> throwBestFailure(String hostname, List<Exception> failures)
            throws UnknownHostException {
        if (failures.size() == 0) {
            throw new UnknownHostException(hostname);
        }

        Exception failure = failures.get(0);

        if (failure instanceof UnknownHostException) {
            throw (UnknownHostException) failure;
        }

        UnknownHostException unknownHostException = new UnknownHostException(hostname);
        unknownHostException.initCause(failure);

        for (int i = 1; i < failures.size(); i++) {
            unknownHostException.addSuppressed(failures.get(i));
        }

        throw unknownHostException;
    }

    private @Nullable
    Response getCacheOnlyResponse(okhttp3.Request request) {
        if (!post && client.cache() != null) {
            try {
                okhttp3.Request cacheRequest = request.newBuilder().cacheControl(CacheControl.FORCE_CACHE).build();

                Response cacheResponse = client.newCall(cacheRequest).execute();

                if (cacheResponse.code() != 504) {
                    return cacheResponse;
                }
                cacheResponse.close();
            } catch (IOException ioe) {
                // Failures are ignored as we can fallback to the network
                // and hopefully repopulate the cache.
            }
        }

        return null;
    }

    private DnsRecordCodec.Decoded readResponse(String hostname, Response response) throws Exception {
        if (response.cacheResponse() == null && response.protocol() != Protocol.HTTP_2) {
            Log.w("DnsOverHttps", "Incorrect protocol: " + response.protocol());
        }

        try {
            if (!response.isSuccessful()) {
                throw new IOException("response: " + response.code() + " " + response.message());
            }

            ByteString responseBytes = ByteString.of(readCapped(response.body()));

            return DnsRecordCodec.decodeAnswersWithTtl(hostname, responseBytes);
        } finally {
            response.close();
        }
    }

    private okhttp3.Request buildRequest(String hostname, int type) {
        okhttp3.Request.Builder requestBuilder = new okhttp3.Request.Builder().header("Accept", DNS_MESSAGE.toString());

        ByteString query = DnsRecordCodec.encodeQuery(hostname, type);

        if (post) {
            requestBuilder = requestBuilder.url(url).post(RequestBody.create(query, DNS_MESSAGE));
        } else {
            String encoded = query.base64Url().replace("=", "");
            HttpUrl requestUrl = url.newBuilder().addQueryParameter("dns", encoded).build();

            requestBuilder = requestBuilder.url(requestUrl);
        }

        return requestBuilder.build();
    }

    static boolean isPrivateHost(String host) {
        // 原用 okhttp3.internal.publicsuffix.PublicSuffixDatabase（内部 API，5.x 不保证稳定）；
        // 改用公开 API HttpUrl.topPrivateDomain()，同一份 public suffix 列表：
        // IP 字面量、单标签主机名、裸 public suffix 均返回 null，与原判定等价。
        // 无法构造 HttpUrl 的主机名（非法字符/IPv6 字面量等）按私有处理，不送 DoH。
        try {
            return new HttpUrl.Builder().scheme("https").host(host).build()
                    .topPrivateDomain() == null;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    public static final class Builder {
        @Nullable
        OkHttpClient client = null;
        @Nullable
        HttpUrl url = null;
        boolean includeIPv6 = true;
        boolean post = false;
        Dns systemDns = Dns.SYSTEM;
        @Nullable
        List<InetAddress> bootstrapDnsHosts = null;
        boolean resolvePrivateAddresses = false;
        boolean resolvePublicAddresses = true;

        public Builder() {
        }

        public DnsOverHttps build() {
            return new DnsOverHttps(this);
        }

        public Builder client(OkHttpClient client) {
            this.client = client;
            return this;
        }

        public Builder url(HttpUrl url) {
            this.url = url;
            return this;
        }

        public Builder includeIPv6(boolean includeIPv6) {
            this.includeIPv6 = includeIPv6;
            return this;
        }

        public Builder post(boolean post) {
            this.post = post;
            return this;
        }

        public Builder resolvePrivateAddresses(boolean resolvePrivateAddresses) {
            this.resolvePrivateAddresses = resolvePrivateAddresses;
            return this;
        }

        public Builder resolvePublicAddresses(boolean resolvePublicAddresses) {
            this.resolvePublicAddresses = resolvePublicAddresses;
            return this;
        }

        public Builder bootstrapDnsHosts(@Nullable List<InetAddress> bootstrapDnsHosts) {
            this.bootstrapDnsHosts = bootstrapDnsHosts;
            return this;
        }

        public Builder bootstrapDnsHosts(InetAddress... bootstrapDnsHosts) {
            return bootstrapDnsHosts(Arrays.asList(bootstrapDnsHosts));
        }

        public Builder systemDns(Dns systemDns) {
            this.systemDns = systemDns;
            return this;
        }
    }
}
