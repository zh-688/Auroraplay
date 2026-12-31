package com.github.tvbox.osc.util;


import androidx.annotation.NonNull;

import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.base.App;
import com.github.tvbox.osc.bean.ProxyRule;
import com.github.tvbox.osc.player.danmu.Parser;
import com.github.tvbox.osc.util.net.OkProxySelector;
import com.github.tvbox.osc.util.net.ProxyAuthenticator;
import com.github.tvbox.osc.util.SSL.SSLSocketFactoryCompat;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.github.tvbox.osc.util.Prefs;

import java.io.File;
import java.net.InetAddress;
import java.security.cert.CertificateException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.X509TrustManager;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.io.IOException;
import java.util.LinkedHashMap;

import okhttp3.Cache;
import okhttp3.ConnectionPool;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.dnsoverhttps.DnsOverHttps;
import com.github.tvbox.osc.player.exo.ExoMediaSourceHelper;


public class OkGoHelper {
    public static final long DEFAULT_MILLISECONDS = 20000;      //默认的超时时间

    // 内置doh json
    private static final String dnsConfigJson = "["
            + "{\"name\": \"腾讯\", \"url\": \"https://doh.pub/dns-query\"},"
            + "{\"name\": \"阿里\", \"url\": \"https://dns.alidns.com/dns-query\"},"
            + "{\"name\": \"360\", \"url\": \"https://doh.360.cn/dns-query\"}"
            + "]";
    static OkHttpClient ItvClient = null;
    private static OkProxySelector proxySelector = null;
    private static ProxyAuthenticator proxyAuthenticator = null;

    public static synchronized OkProxySelector proxySelector() {
        if (proxySelector == null) proxySelector = new OkProxySelector();
        return proxySelector;
    }

    public static synchronized ProxyAuthenticator proxyAuthenticator() {
        if (proxyAuthenticator == null) proxyAuthenticator = new ProxyAuthenticator(proxySelector());
        return proxyAuthenticator;
    }

    // 单一共享解析器（深层优化三批）：默认/noRedirect/媒体/源/py/封面及所有
    // 小客户端共用这一个 OkDns 实例，hosts 精确+子串、DoH 口径全应用一致；
    // 此前默认链与源链各一份解析器、hosts 只对一半请求生效。
    private static final com.github.catvod.net.OkDns SHARED_DNS = new com.github.catvod.net.OkDns();

    public static com.github.catvod.net.OkDns sharedDns() {
        return SHARED_DNS;
    }

    /**
     * 本机 /file 自动带进程令牌（深层优化三批）：/file 已收窄为必须带令牌，
     * 内部请求（配置/ext/jar/封面/播放，凡从默认客户端派生的）由拦截器统一
     * 加 x-local-token 头，URL 本身不带令牌、不进日志和配置内容；其它应用
     * 直连 127.0.0.1/file 没令牌一律 403。只认回环+本机服务端口+/file/ 前缀，
     * 令牌绝不发往任何外部地址。
     */
    private static Interceptor localFileTokenInterceptor() {
        return chain -> {
            Request request = chain.request();
            HttpUrl url = request.url();
            String host = url.host();
            if (("127.0.0.1".equals(host) || "localhost".equals(host))
                    && url.port() == com.github.tvbox.osc.server.RemoteServer.serverPort
                    && url.encodedPath().startsWith("/file/")
                    && request.header("x-local-token") == null) {
                request = request.newBuilder()
                        .header("x-local-token", com.github.tvbox.osc.server.RemoteServer.token())
                        .build();
            }
            return chain.proceed(request);
        };
    }

    public static void setProxyList(List<ProxyRule> proxyRules) {
        // 不占 OkGoHelper 类锁：懒建时 OkHttp.client() 持自己的锁等 ensureClients，
        // 这里再持类锁等 OkHttp.reset() 会互等。选择器内部是 CopyOnWriteArrayList
        // 且 clear/addAll 自带同步，裸调用安全；还没建客户端时规则先存选择器，
        // 首次建客户端直接带上。
        proxySelector().clear();
        if (proxyRules != null && !proxyRules.isEmpty()) proxySelector().addAll(proxyRules);
        com.github.catvod.net.OkHttp.reset();
    }

    static void initExoOkHttpClient() {
        // 只从 buildClients 调，此时 defaultClient 已赋值；读字段而非 getter，
        // 免得 ensureClients 在类锁内重入递归
        OkHttpClient base = defaultClient;
        OkHttpClient.Builder builder = base != null ? base.newBuilder() : new OkHttpClient.Builder();
        Interceptor loggingInterceptor = debugLoggingInterceptor("OkExoPlayer");
        builder.addInterceptor(loggingInterceptor);

        builder.retryOnConnectionFailure(true);
        builder.followRedirects(true);
        builder.followSslRedirects(true);
        if (base == null) {
            // 正常路径 base 是刚建好的默认客户端，代理/共享 DNS、/file 令牌拦截器
            // 全部派生继承，不再逐项重设（重设一份新解析器正是旧口径不一致的来源）
            builder.proxySelector(proxySelector());
            builder.proxyAuthenticator(proxyAuthenticator());
            builder.dns(sharedDns());
            builder.addInterceptor(localFileTokenInterceptor());
        }

        try {
            setOkHttpSsl(builder);
        } catch (Throwable th) {
            LOG.e("OkGoHelper", th);
        }

        ItvClient=builder.build();

        if (com.github.tvbox.osc.security.ExecutionGuard.available("media3")) {
            ExoMediaSourceHelper.getInstance(App.getInstance()).setOkClient(ItvClient);
        }
    }

    public static DnsOverHttps dnsOverHttps = null;

    public static ArrayList<String> dnsHttpsList = new ArrayList<>();

    public static boolean is_doh = false;
    public static Map<String, String> myHosts = null;

    public static String getDohUrl(int type) {
        String json=Prefs.get(Settings.DOH_JSON);
        if(json.isEmpty())json=dnsConfigJson;
        JsonArray jsonArray = JsonParser.parseString(json).getAsJsonArray();
        if (type >= 1 && type < dnsHttpsList.size()) {
            JsonObject dnsConfig = jsonArray.get(type - 1).getAsJsonObject();
            return dnsConfig.get("url").getAsString();  // 获取对应的 URL
        }
        return "";
    }

    public static void setDnsList() {
        dnsHttpsList.clear();
        String json=Prefs.get(Settings.DOH_JSON);
        if(json.isEmpty())json=dnsConfigJson;
        JsonArray jsonArray = JsonParser.parseString(json).getAsJsonArray();
        dnsHttpsList.add("关闭");
        for (int i = 0; i < jsonArray.size(); i++) {
            JsonObject dnsConfig = jsonArray.get(i).getAsJsonObject();
            String name = dnsConfig.has("name") ? dnsConfig.get("name").getAsString() : "Unknown Name";
            dnsHttpsList.add(name);
        }
        if(Prefs.get(Settings.DOH_URL)+1>dnsHttpsList.size())Prefs.put(Settings.DOH_URL, 0);
        myHosts = ApiConfig.get().getMyHost();
    }

    private static List<InetAddress> DohIps(JsonArray ips) {
        List<InetAddress> inetAddresses = new ArrayList<>();
        if (ips != null) {
            for (int j = 0; j < ips.size(); j++) {
                try {
                    InetAddress inetAddress = InetAddress.getByName(ips.get(j).getAsString());
                    inetAddresses.add(inetAddress);  // 添加到 List 中
                } catch (Exception e) {
                    LOG.e("OkGoHelper", e);  // 处理无效的 IP 字符串
                }
            }
        }
        return inetAddresses;
    }

    static void initDnsOverHttps() {
        Integer dohSelector=Prefs.get(Settings.DOH_URL);
        JsonArray ips=null;
        try {
            dnsHttpsList.clear();
            dnsHttpsList.add("关闭");
            String json=Prefs.get(Settings.DOH_JSON);
            if(json.isEmpty())json=dnsConfigJson;
            JsonArray jsonArray = JsonParser.parseString(json).getAsJsonArray();
            if(dohSelector>jsonArray.size()) {
                Prefs.put(Settings.DOH_URL, 0);
                dohSelector = 0;
            }
            for (int i = 0; i < jsonArray.size(); i++) {
                JsonObject dnsConfig = jsonArray.get(i).getAsJsonObject();
                String name = dnsConfig.has("name") ? dnsConfig.get("name").getAsString() : "Unknown Name";
                dnsHttpsList.add(name);
                if(dohSelector==(i+1))ips = dnsConfig.has("ips") ? dnsConfig.getAsJsonArray("ips") : null;
            }
        } catch (Exception e) {
            LOG.e("OkGoHelper", e);
        }

        String dohUrl = getDohUrl(dohSelector);
        // DoH 关闭（档位 0 / 无 URL）不建专用客户端与磁盘缓存：此前关着也建
        // 100MB dohcache 客户端，永远用不上。dnsOverHttps 置 null 后 OkDns
        // 走系统 DNS，与此前 url=null 时 DnsOverHttps.lookup 的回退一致；
        // RemoteServer 的 /dns-query 本就对 null 返回空。
        // 重建（reloadDns 改档位/代理）先关旧客户端连接池与 cache：
        // 同目录双 Cache 官方不支持，旧池连接也不该留着。
        closeDohClient();
        if (dohUrl.isEmpty()) {
            dnsOverHttps = null;
            return;
        }
        OkHttpClient.Builder builder = new OkHttpClient.Builder();
        builder.proxySelector(proxySelector());
        builder.proxyAuthenticator(proxyAuthenticator());
        // DoH 专用小连接池+短超时：解析卡住不能拖满默认 10s×2（A/AAAA），5s 还没回来就走系统 DNS 兜底
        builder.connectionPool(new ConnectionPool(2, 5, TimeUnit.MINUTES));
        builder.connectTimeout(5, TimeUnit.SECONDS);
        builder.readTimeout(5, TimeUnit.SECONDS);
        builder.writeTimeout(5, TimeUnit.SECONDS);
        builder.callTimeout(8, TimeUnit.SECONDS);
        Interceptor loggingInterceptor = debugLoggingInterceptor("OkExoPlayer");
        builder.addInterceptor(loggingInterceptor);
        // 证书严格校验(配置/源站/DoH 流量);媒体宽松只在 initExoOkHttpClient
        // App 还没起来（极早期取用）时不挂磁盘缓存，别 NPE 把懒建打死
        // 上限 5MB：DNS 响应每条几百字节，100MB 纯浪费预算展示与磁盘。
        if (App.getInstance() != null) {
            builder.cache(new Cache(new File(App.getInstance().getCacheDir().getAbsolutePath(), "dohcache"), 5 * 1024 * 1024));
        }
        OkHttpClient dohClient = builder.build();
        dnsOverHttps = new DnsOverHttps.Builder().client(dohClient).url(HttpUrl.get(dohUrl)).bootstrapDnsHosts((ips!=null && !dohUrl.equals("https://doh.pub/dns-query"))?DohIps(ips):null).build();
    }

    /** 关旧 DoH 客户端的连接池与磁盘缓存（重建/关闭时）；无旧客户端直接返回。 */
    private static void closeDohClient() {
        DnsOverHttps old = dnsOverHttps;
        if (old == null) return;
        try {
            OkHttpClient oldClient = old.client();
            oldClient.connectionPool().evictAll();
            Cache oldCache = oldClient.cache();
            if (oldCache != null) oldCache.close();
        } catch (Exception e) {
            LOG.e("OkGoHelper", e);
        }
    }

    static OkHttpClient defaultClient = null;
    static OkHttpClient noRedirectClient = null;

    // 客户端懒建（深层优化二批）：此前 App.onCreate 同步建 DoH（含磁盘缓存目录）、
    // 默认、noRedirect、媒体（Itv）四个客户端，冷启动首帧前白付这笔钱——首页
    // 快照先上屏时根本还没发请求。改成首次真正取用（发请求/封面/播放/代理）时
    // 一次建齐，之后与原来完全一致（同一批客户端、同一连接池口径）。
    // 代价只是首个请求多付一次建客户端的几毫秒，且发生在后台请求线程/取图线程，
    // 不挡首帧。取消类路径用 peek* 只看不建，避免为取消而建。
    private static volatile boolean clientsBuilt = false;

    private static void ensureClients() {
        if (clientsBuilt) return;
        synchronized (OkGoHelper.class) {
            if (clientsBuilt) return;
            buildClients();
            clientsBuilt = true;
        }
    }

    /** 取默认客户端（未建先建，恒非空）。 */
    public static OkHttpClient getDefaultClient() {
        ensureClients();
        return defaultClient;
    }

    /** 只看不建：取消请求等路径用，没建过说明还没发过请求，无可取消。 */
    public static OkHttpClient peekDefaultClient() {
        return defaultClient;
    }

    public static OkHttpClient getNoRedirectClient() {
        ensureClients();
        return noRedirectClient;
    }

    public static OkHttpClient getItvClient() {
        ensureClients();
        return ItvClient;
    }

    /** DoH 解析器（未建先建）；App 还没起来时返回 null，调用方退回系统 DNS。 */
    public static DnsOverHttps dnsOverHttps() {
        if (App.getInstance() == null) return dnsOverHttps;
        ensureClients();
        return dnsOverHttps;
    }

    /** 冷启动不再建客户端；保留入口只为标注懒建点，首次取用时才真建。 */
    public static void init() {
    }

    private static void buildClients() {
        initDnsOverHttps();

        OkHttpClient.Builder builder = new OkHttpClient.Builder();
        // 主连接池显式化：10 条空闲连接保活 5 分钟（默认 5 条）。封面墙/搜索多主机来回切时
        // 少重握手；noRedirect/媒体/源/py/封面客户端都从这里派生、共用这一个池。
        // buildClients/reloadDns 各建新池，换 DNS/代理后旧连接不被复用。
        builder.connectionPool(new ConnectionPool(10, 5, TimeUnit.MINUTES));
        Interceptor loggingInterceptor = debugLoggingInterceptor("OkGo");

        //builder.retryOnConnectionFailure(false);

        builder.addInterceptor(loggingInterceptor);

        builder.readTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS);
        builder.writeTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS);
        builder.connectTimeout(DEFAULT_MILLISECONDS, TimeUnit.MILLISECONDS);

        builder.dns(sharedDns());
        builder.addInterceptor(localFileTokenInterceptor());
        builder.proxySelector(proxySelector());
        builder.proxyAuthenticator(proxyAuthenticator());
        // 证书严格校验(配置/源站/DoH 流量);媒体宽松只在 initExoOkHttpClient


        OkHttpClient okHttpClient = builder.build();

        defaultClient = okHttpClient;

        builder.followRedirects(false);
        builder.followSslRedirects(false);
        noRedirectClient = builder.build();

        initExoOkHttpClient();
    }

    public static void reloadDns() {
        // 还没建过就不用为改设置提前建：下次首次取用时按新 Prefs 值建即可。
        // reset 放类锁外，理由同 setProxyList（防与 OkHttp.client() 互等）
        synchronized (OkGoHelper.class) {
            if (clientsBuilt) buildClients();
        }
        Parser.resetHttpClient();
        com.github.catvod.net.OkHttp.resetClient();
    }

    private static synchronized void setOkHttpSsl(OkHttpClient.Builder builder) {
        try {
            // 自定义一个信任所有证书的TrustManager，添加SSLSocketFactory的时候要用到
            final X509TrustManager trustAllCert =
                    new X509TrustManager() {
                        @Override
                        public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) throws CertificateException {
                        }

                        @Override
                        public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) throws CertificateException {
                        }

                        @Override
                        public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                            return new java.security.cert.X509Certificate[]{};
                        }
                    };
            final SSLSocketFactory sslSocketFactory = new SSLSocketFactoryCompat(trustAllCert);
            builder.sslSocketFactory(sslSocketFactory, trustAllCert);
            builder.hostnameVerifier((hostname, session) -> true);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // ---- 原 OkGo 封装的等价替代:同一 defaultClient、回调回主线程、按 tag 取消 ----
    // OkGo 已删除;这里只保留实际用到的 GET 字符串请求/同步 GET/按 tag 取消。

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final Set<Call> IN_FLIGHT = ConcurrentHashMap.newKeySet();

    public interface StringCallback {
        void onSuccess(String body);
        void onError(int code);
    }

    public static GetRequest get(String url) {
        return new GetRequest(url);
    }

    public static final class GetRequest {
        private final String url;
        private Object tag;
        private final LinkedHashMap<String, String> params = new LinkedHashMap<>();

        private GetRequest(String url) {
            this.url = url;
        }

        public GetRequest tag(Object tag) {
            this.tag = tag;
            return this;
        }

        public GetRequest params(String key, Object value) {
            if (key != null && value != null) params.put(key, String.valueOf(value));
            return this;
        }

        public GetRequest params(Map<String, ?> map) {
            if (map != null) {
                for (Map.Entry<String, ?> entry : map.entrySet()) params(entry.getKey(), entry.getValue());
            }
            return this;
        }

        private Call newCall() {
            HttpUrl parsed = url == null ? null : HttpUrl.parse(url);
            if (parsed == null) return null;
            HttpUrl.Builder urlBuilder = parsed.newBuilder();
            for (Map.Entry<String, String> entry : params.entrySet()) {
                urlBuilder.addQueryParameter(entry.getKey(), entry.getValue());
            }
            Request request = new Request.Builder().url(urlBuilder.build()).tag(tag).get().build();
            return getDefaultClient().newCall(request);
        }

        /** 同步执行(原 OkGo 无参 execute);调用方负责关闭返回的 Response,须在后台线程调用。 */
        public Response execute() throws IOException {
            Call call = newCall();
            if (call == null) throw new IOException("invalid url: " + url);
            IN_FLIGHT.add(call);
            try {
                return call.execute();
            } finally {
                IN_FLIGHT.remove(call);
            }
        }

        public void execute(StringCallback callback) {
            Call call = newCall();
            if (call == null) {
                MAIN_HANDLER.post(() -> callback.onError(-1));
                return;
            }
            IN_FLIGHT.add(call);
            call.enqueue(new Callback() {
                @Override
                public void onFailure(@NonNull Call call, @NonNull IOException e) {
                    IN_FLIGHT.remove(call);
                    MAIN_HANDLER.post(() -> callback.onError(-1));
                }

                @Override
                public void onResponse(@NonNull Call call, @NonNull Response response) {
                    IN_FLIGHT.remove(call);
                    int code = response.code();
                    if (!response.isSuccessful()) {
                        response.close();
                        MAIN_HANDLER.post(() -> callback.onError(code));
                        return;
                    }
                    String body;
                    try {
                        ResponseBody responseBody = response.body();
                        if (responseBody == null) throw new IOException("empty body");
                        body = com.github.catvod.net.OkHttp.readStringCapped(responseBody);
                    } catch (Throwable th) {
                        response.close();
                        MAIN_HANDLER.post(() -> callback.onError(code));
                        return;
                    }
                    MAIN_HANDLER.post(() -> callback.onSuccess(body));
                }
            });
        }
    }

    /** 按 tag 取消本封装发出的请求;与原 OkGo.cancelTag 语义一致,回调仍会走 onError。 */
    public static void cancelTag(Object tag) {
        if (tag == null) return;
        for (Call call : IN_FLIGHT) {
            if (tag.equals(call.request().tag())) call.cancel();
        }
    }

    /** 按 tag 前缀取消：搜索请求 tag 是「detail_fallback_search|sourceKey」，整轮取消用前缀、单源超时用完整 tag。 */
    public static void cancelTagPrefix(String prefix) {
        if (prefix == null || prefix.isEmpty()) return;
        for (Call call : IN_FLIGHT) {
            Object tag = call.request().tag();
            if (tag instanceof String && ((String) tag).startsWith(prefix)) call.cancel();
        }
    }

    /** 同步 GET(原 OkGo execute);调用方负责关闭返回的 Response。 */
    public static Response executeGet(String url, Map<String, String> headers) throws IOException {
        Request.Builder builder = new Request.Builder().url(url).get();
        if (headers != null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) builder.header(entry.getKey(), entry.getValue());
            }
        }
        return getDefaultClient().newCall(builder.build()).execute();
    }

    /** 调试日志开关打开时记录方法/地址/状态码/耗时;关闭时直通,不再依赖 OkGo 的日志拦截器。 */
    private static Interceptor debugLoggingInterceptor(String tag) {
        boolean debug = Prefs.get(Settings.DEBUG_OPEN);
        return chain -> {
            if (!debug) return chain.proceed(chain.request());
            long startedAt = System.currentTimeMillis();
            Response response = chain.proceed(chain.request());
            Log.i(tag, chain.request().method() + " " + chain.request().url()
                    + " -> " + response.code() + " " + (System.currentTimeMillis() - startedAt) + "ms");
            return response;
        };
    }
}
