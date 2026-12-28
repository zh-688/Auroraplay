package com.github.catvod.net;

import androidx.collection.ArrayMap;
import com.github.tvbox.osc.util.LOG;

import com.github.tvbox.osc.util.SSL.SSLSocketFactoryCompat;
import com.github.tvbox.osc.util.OkGoHelper;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.Call;
import okhttp3.ConnectionPool;
import okhttp3.FormBody;
import okhttp3.Headers;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.MediaType;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import okio.BufferedSource;

public class OkHttp {

    private static final long TIMEOUT = TimeUnit.SECONDS.toMillis(30);
    /** 文本/字节响应体封顶：接口/HTML/播放列表/字幕/弹幕都远小于此；超了直接报错，不截断（截断的 JSON 更难查），也不让异常大响应把内存吃光。流式下载/播放分片不走这里。 */
    public static final long MAX_BODY_BYTES = 32L * 1024 * 1024;

    public static byte[] readBytesCapped(ResponseBody body) throws IOException {
        if (body == null) return new byte[0];
        long declared = body.contentLength();
        if (declared > MAX_BODY_BYTES) throw new IOException("response body too large: " + declared);
        BufferedSource source = body.source();
        Buffer buffer = new Buffer();
        // 多读 1 字节判超限：Content-Length 可缺失/说谎（gzip 解压后更大），以实际读到的为准
        while (buffer.size() <= MAX_BODY_BYTES) {
            long read = source.read(buffer, Math.min(64 * 1024L, MAX_BODY_BYTES + 1 - buffer.size()));
            if (read == -1) break;
        }
        if (buffer.size() > MAX_BODY_BYTES) throw new IOException("response body too large: >" + MAX_BODY_BYTES);
        return buffer.readByteArray();
    }

    public static String readStringCapped(ResponseBody body) throws IOException {
        if (body == null) return "";
        Charset charset = StandardCharsets.UTF_8;
        MediaType type = body.contentType();
        if (type != null) {
            Charset declared = type.charset(StandardCharsets.UTF_8);
            if (declared != null) charset = declared;
        }
        String text = new String(readBytesCapped(body), charset);
        // ResponseBody.string() 原本会吃掉 BOM，这里补上，免得 m3u8/JSON 头多一个 \uFEFF
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }
    private static OkDns dns;
    private static OkHttpClient client;

    public static synchronized OkDns dns() {
        if (dns == null) dns = new OkDns();
        return dns;
    }

    public static synchronized OkHttpClient client() {
        if (client != null) return client;
        OkHttpClient base = OkGoHelper.getDefaultClient();
        if (base != null) return client = base.newBuilder().dns(dns()).build();
        OkHttpClient.Builder builder = new OkHttpClient.Builder().connectionPool(new ConnectionPool(10, 5, TimeUnit.MINUTES)).dns(dns()).proxySelector(OkGoHelper.proxySelector()).proxyAuthenticator(OkGoHelper.proxyAuthenticator()).connectTimeout(TIMEOUT, TimeUnit.MILLISECONDS).readTimeout(TIMEOUT, TimeUnit.MILLISECONDS).writeTimeout(TIMEOUT, TimeUnit.MILLISECONDS);
        setOkHttpSsl(builder);
        return client = builder.build();
    }

    public static OkHttpClient player() {
        // 媒体流量宽松校验;配置/源站走 client() 严格校验
        OkHttpClient media = OkGoHelper.getItvClient();
        return media != null ? media : client();
    }

    public static OkHttpClient client(long timeout) {
        return client().newBuilder().connectTimeout(timeout, TimeUnit.MILLISECONDS).readTimeout(timeout, TimeUnit.MILLISECONDS).writeTimeout(timeout, TimeUnit.MILLISECONDS).build();
    }

    public static OkHttpClient noRedirect() {
        return noRedirect(TIMEOUT);
    }

    public static OkHttpClient noRedirect(long timeout) {
        OkHttpClient base = OkGoHelper.getNoRedirectClient();
        if (base == null) base = client();
        return base.newBuilder().dns(dns()).connectTimeout(timeout, TimeUnit.MILLISECONDS).readTimeout(timeout, TimeUnit.MILLISECONDS).writeTimeout(timeout, TimeUnit.MILLISECONDS).followRedirects(false).followSslRedirects(false).build();
    }

    public static synchronized void reset() {
        client = null;
        dns = null;
    }

    public static synchronized void resetClient() {
        client = null;
    }

    public static OkHttpClient client(boolean redirect, long timeout) {
        return redirect ? client(timeout) : noRedirect(timeout);
    }

    public static String string(String url) {
        if (url == null || !url.startsWith("http")) return "";
        try (Response res = newCall(url).execute()) {
            return readStringCapped(res.body());
        } catch (Exception e) {
            LOG.e("OkHttp", e);
            return "";
        }
    }

    public static String string(String url, long timeout) {
        if (url == null || !url.startsWith("http")) return "";
        try (Response res = newCall(client(timeout), url).execute()) {
            return readStringCapped(res.body());
        } catch (Exception e) {
            LOG.e("OkHttp", e);
            return "";
        }
    }

    public static String string(String url, Map<String, String> headers) {
        if (url == null || !url.startsWith("http")) return "";
        try (Response res = newCall(url, headers).execute()) {
            return readStringCapped(res.body());
        } catch (Exception e) {
            LOG.e("OkHttp", e);
            return "";
        }
    }

    public static Call newCall(String url) {
        return client().newCall(new Request.Builder().url(url).build());
    }

    public static Call newCall(String url, String tag) {
        return client().newCall(new Request.Builder().url(url).tag(tag).build());
    }

    public static Call newCall(OkHttpClient client, String url) {
        return client.newCall(new Request.Builder().url(url).build());
    }

    public static Call newCall(OkHttpClient client, String url, String tag) {
        return client.newCall(new Request.Builder().url(url).tag(tag).build());
    }

    public static Call newCall(String url, Map<String, String> headers) {
        return client().newCall(new Request.Builder().url(url).headers(headers(headers)).build());
    }

    public static Call newCall(String url, Map<String, String> headers, ArrayMap<String, String> params) {
        return client().newCall(new Request.Builder().url(buildUrl(url, params)).headers(headers(headers)).build());
    }

    public static Call newCall(String url, Map<String, String> headers, RequestBody body) {
        return client().newCall(new Request.Builder().url(url).headers(headers(headers)).post(body).build());
    }

    public static Call newCall(String url, RequestBody body, String tag) {
        return client().newCall(new Request.Builder().url(url).post(body).tag(tag).build());
    }

    public static Call newCall(OkHttpClient client, String url, RequestBody body) {
        return client.newCall(new Request.Builder().url(url).post(body).build());
    }

    public static void cancel(String tag) {
        cancel(client(), tag);
    }

    public static void cancel(OkHttpClient client, String tag) {
        if (client == null || tag == null) return;
        for (Call call : client.dispatcher().queuedCalls()) if (tag.equals(call.request().tag())) call.cancel();
        for (Call call : client.dispatcher().runningCalls()) if (tag.equals(call.request().tag())) call.cancel();
    }

    public static void cancelAll() {
        cancelAll(client());
    }

    public static void cancelAll(OkHttpClient client) {
        if (client != null) client.dispatcher().cancelAll();
    }

    public static FormBody toBody(ArrayMap<String, String> params) {
        FormBody.Builder body = new FormBody.Builder();
        if (params != null) for (Map.Entry<String, String> entry : params.entrySet()) body.add(entry.getKey(), entry.getValue());
        return body.build();
    }

    private static Headers headers(Map<String, String> headers) {
        return headers == null ? new Headers.Builder().build() : Headers.of(headers);
    }

    private static void setOkHttpSsl(OkHttpClient.Builder builder) {
        // 严格校验:平台信任管理器 + 主机名校验,只借 Compat 打开 TLS 协议版本
        try {
            javax.net.ssl.TrustManagerFactory factory = javax.net.ssl.TrustManagerFactory.getInstance(
                    javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm());
            factory.init((java.security.KeyStore) null);
            for (javax.net.ssl.TrustManager tm : factory.getTrustManagers()) {
                if (tm instanceof X509TrustManager) {
                    X509TrustManager trustManager = (X509TrustManager) tm;
                    SSLSocketFactory sslSocketFactory = new SSLSocketFactoryCompat(trustManager);
                    builder.sslSocketFactory(sslSocketFactory, trustManager);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static HttpUrl buildUrl(String url, ArrayMap<String, String> params) {
        HttpUrl.Builder builder = HttpUrl.parse(url).newBuilder();
        if (params != null) for (Map.Entry<String, String> entry : params.entrySet()) builder.addQueryParameter(entry.getKey(), entry.getValue());
        return builder.build();
    }
}
