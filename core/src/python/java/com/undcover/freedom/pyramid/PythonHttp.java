package com.undcover.freedom.pyramid;

import org.json.JSONObject;

import java.util.Iterator;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Uses the app's configured OkHttp stack for Python sites which reject the
 * embedded Python requests TLS/network fingerprint.
 */
public final class PythonHttp {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private PythonHttp() {
    }

    public static String request(String method, String url, String headersJson, String body, boolean followRedirects) {
        JSONObject result = new JSONObject();
        okhttp3.Call call = null;
        try {
            Request.Builder builder = new Request.Builder().url(url);
            if (headersJson != null && !headersJson.isEmpty()) {
                JSONObject headers = new JSONObject(headersJson);
                Iterator<String> keys = headers.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    builder.header(key, headers.optString(key));
                }
            }

            RequestBody requestBody = null;
            if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) {
                requestBody = RequestBody.create(body == null ? "" : body, JSON);
            }
            Request request = builder.method(method, requestBody).build();
            okhttp3.OkHttpClient client = com.github.catvod.net.OkHttp.client();
            if (!followRedirects) {
                client = client.newBuilder().followRedirects(false).followSslRedirects(false).build();
            }
            call = client.newCall(request);
            // 在搜索作用域里才登记，暂停/超时可真掐断；详情/播放不登记
            com.github.catvod.crawler.Spider.registerSearchCall(call);
            try (Response response = call.execute()) {
                result.put("status_code", response.code());
                JSONObject responseHeaders = new JSONObject();
                for (String name : response.headers().names()) {
                    responseHeaders.put(name, response.header(name));
                }
                result.put("headers", responseHeaders);
                result.put("text", com.github.catvod.net.OkHttp.readStringCapped(response.body(), com.github.catvod.net.OkHttp.MAX_LARGE_BODY_BYTES));
            }
        } catch (Throwable error) {
            result = new JSONObject();
            try {
                result.put("error", error.toString());
            } catch (Exception ignored) {
            }
        } finally {
            if (call != null) com.github.catvod.crawler.Spider.unregisterSearchCall(call);
        }
        return result.toString();
    }
}
