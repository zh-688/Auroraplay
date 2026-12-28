package com.undcover.freedom.pyramid;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Java transport for new-style python spiders (self.net), mirroring
 * the FongMi host semantics 紫映 ships: options {method, headers,
 * params, data, body, postType json|form|text, timeout(ms),
 * redirect 0|1, cookie}. Derived from the app OkHttp client, so
 * connection pool / HTTP2 / gzip / DNS / proxy rules / TLS are the
 * app's own; cookies are kept per siteKey and shared by session().
 */
public final class PythonNet {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final MediaType TEXT = MediaType.get("text/plain; charset=utf-8");
    private static final Map<String, MemoryCookieJar> JARS = new ConcurrentHashMap<>();

    private final String siteKey;
    private final MemoryCookieJar jar;

    public PythonNet(String siteKey) {
        this.siteKey = siteKey == null ? "" : siteKey;
        this.jar = JARS.computeIfAbsent(this.siteKey, key -> new MemoryCookieJar());
    }

    public PythonNet session() {
        // New Net over the same per-site cookie jar; python side keeps
        // its own cache object shared across sessions.
        return new PythonNet(siteKey);
    }

    public String getUserAgent() {
        try {
            return "okhttp/" + okhttp3.OkHttp.VERSION;
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Returns {metadataJson, bodyBytes}; metadata {code, headers, url, error?}. */
    public Object[] reqParts(String url, String optionsJson) {
        JSONObject meta = new JSONObject();
        Executed executed = null;
        try {
            JSONObject options = parse(optionsJson);
            executed = execute(url, options);
            try (Response response = executed.response) {
                meta.put("code", response.code());
                JSONObject headers = new JSONObject();
                for (String name : response.headers().names()) {
                    headers.put(name, response.header(name));
                }
                meta.put("headers", headers);
                meta.put("url", response.request().url().toString());
                byte[] body = com.github.catvod.net.OkHttp.readBytesCapped(response.body(), com.github.catvod.net.OkHttp.MAX_LARGE_BODY_BYTES);
                return new Object[]{meta.toString(), body};
            }
        } catch (Throwable error) {
            try {
                meta.put("code", 0);
                meta.put("headers", new JSONObject());
                meta.put("error", String.valueOf(error));
            } catch (Exception ignored) {
            }
            return new Object[]{meta.toString(), new byte[0]};
        } finally {
            if (executed != null) com.github.catvod.crawler.Spider.unregisterSearchCall(executed.call);
        }
    }

    public void download(String url, String optionsJson, String path) throws Exception {
        JSONObject options = parse(optionsJson);
        Executed executed = execute(url, options);
        try (Response response = executed.response) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IllegalStateException("download failed: " + response.code());
            }
            File file = new File(path);
            File parent = file.getAbsoluteFile().getParentFile();
            if (parent != null) parent.mkdirs();
            try (InputStream in = response.body().byteStream();
                 FileOutputStream out = new FileOutputStream(file)) {
                byte[] buffer = new byte[65536];
                int read;
                while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            }
        } finally {
            com.github.catvod.crawler.Spider.unregisterSearchCall(executed.call);
        }
    }

    public static final class Stream {
        private final Response response;
        private final okhttp3.Call call;
        private final InputStream in;
        private final String metadata;

        Stream(Executed executed) throws Exception {
            this.response = executed.response;
            this.call = executed.call;
            this.in = response.body() == null ? null : response.body().byteStream();
            JSONObject meta = new JSONObject();
            meta.put("code", response.code());
            JSONObject headers = new JSONObject();
            for (String name : response.headers().names()) {
                headers.put(name, response.header(name));
            }
            meta.put("headers", headers);
            meta.put("contentType", response.header("Content-Type", ""));
            this.metadata = meta.toString();
        }

        public String metadata() {
            return metadata;
        }

        public byte[] readChunk(int size) throws Exception {
            if (in == null) return null;
            byte[] buffer = new byte[size];
            int read = in.read(buffer);
            if (read == -1) return null;
            if (read == size) return buffer;
            byte[] chunk = new byte[read];
            System.arraycopy(buffer, 0, chunk, 0, read);
            return chunk;
        }

        public void close() {
            com.github.catvod.crawler.Spider.unregisterSearchCall(call);
            response.close();
        }
    }

    public Stream openStream(String url, String optionsJson) throws Exception {
        return new Stream(execute(url, parse(optionsJson)));
    }

    /** 已发出的请求：响应 + Call 本体，Call 登记在搜索登记表里供暂停/超时真取消。 */
    private static final class Executed {
        final Response response;
        final okhttp3.Call call;

        Executed(Response response, okhttp3.Call call) {
            this.response = response;
            this.call = call;
        }
    }

    public String getCookie(String url) {
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null) return "";
        StringBuilder out = new StringBuilder();
        for (Cookie cookie : jar.loadForRequest(parsed)) {
            if (out.length() > 0) out.append("; ");
            out.append(cookie.name()).append("=").append(cookie.value());
        }
        return out.toString();
    }

    public boolean setCookie(String url, String cookie) {
        HttpUrl parsed = HttpUrl.parse(url);
        if (parsed == null || cookie == null) return false;
        List<Cookie> cookies = new ArrayList<>();
        for (String part : cookie.split(";")) {
            String pair = part.trim();
            int eq = pair.indexOf('=');
            if (eq > 0) {
                cookies.add(new Cookie.Builder()
                        .name(pair.substring(0, eq).trim())
                        .value(pair.substring(eq + 1).trim())
                        .domain(parsed.host())
                        .path("/")
                        .build());
            }
        }
        jar.saveFromResponse(parsed, cookies);
        return true;
    }

    private Executed execute(String url, JSONObject options) throws Exception {
        Request request = buildRequest(url, options);
        long timeout = options.optLong("timeout", 10000);
        OkHttpClient client = com.github.catvod.net.OkHttp.client().newBuilder()
                .cookieJar(options.optBoolean("cookie", true) ? jar : CookieJar.NO_COOKIES)
                .followRedirects(options.optInt("redirect", 1) == 1)
                .followSslRedirects(options.optInt("redirect", 1) == 1)
                .connectTimeout(timeout, TimeUnit.MILLISECONDS)
                .readTimeout(timeout, TimeUnit.MILLISECONDS)
                .writeTimeout(timeout, TimeUnit.MILLISECONDS)
                .build();
        okhttp3.Call call = client.newCall(request);
        // 在搜索作用域里才登记；详情/播放的请求不登记，取消搜索不误伤
        com.github.catvod.crawler.Spider.registerSearchCall(call);
        try {
            return new Executed(call.execute(), call);
        } catch (Exception error) {
            com.github.catvod.crawler.Spider.unregisterSearchCall(call);
            throw error;
        }
    }

    private Request buildRequest(String url, JSONObject options) throws Exception {
        JSONObject params = options.optJSONObject("params");
        if (params != null && params.length() > 0) {
            StringBuilder query = new StringBuilder();
            Iterator<String> keys = params.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (query.length() > 0) query.append("&");
                query.append(URLEncoder.encode(key, "UTF-8"))
                        .append("=")
                        .append(URLEncoder.encode(params.optString(key), "UTF-8"));
            }
            url = url + (url.contains("?") ? "&" : "?") + query;
        }
        Request.Builder builder = new Request.Builder().url(url);
        JSONObject headers = options.optJSONObject("headers");
        boolean hasUserAgent = false;
        if (headers != null) {
            Iterator<String> keys = headers.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if ("user-agent".equalsIgnoreCase(key)) hasUserAgent = true;
                builder.header(key, headers.optString(key));
            }
        }
        if (!hasUserAgent) {
            String ua = getUserAgent();
            if (!ua.isEmpty()) builder.header("User-Agent", ua);
        }
        String method = options.optString("method", "get").toUpperCase();
        RequestBody body = null;
        if (options.has("data") && !options.isNull("data")) {
            Object data = options.get("data");
            String postType = options.optString("postType", "json").toLowerCase();
            if ("form".equals(postType) && data instanceof JSONObject) {
                FormBody.Builder form = new FormBody.Builder();
                JSONObject object = (JSONObject) data;
                Iterator<String> keys = object.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    form.add(key, object.isNull(key) ? "" : object.optString(key));
                }
                body = form.build();
            } else if ("text".equals(postType)) {
                body = RequestBody.create(String.valueOf(data), TEXT);
            } else {
                body = RequestBody.create(data instanceof JSONObject || data instanceof JSONArray
                        ? data.toString() : JSONObject.quote(String.valueOf(data)), JSON);
            }
            if ("GET".equals(method)) method = "POST";
        } else if (options.has("body") && !options.isNull("body")) {
            body = RequestBody.create(options.optString("body"), TEXT);
            if ("GET".equals(method)) method = "POST";
        }
        if (body == null && !"GET".equals(method) && !"HEAD".equals(method)) {
            body = RequestBody.create("", TEXT);
        }
        return builder.method(method, body).build();
    }

    private static JSONObject parse(String json) throws Exception {
        return json == null || json.isEmpty() ? new JSONObject() : new JSONObject(json);
    }

    static final class MemoryCookieJar implements CookieJar {
        private final Map<String, Cookie> store = new ConcurrentHashMap<>();

        @Override
        public void saveFromResponse(HttpUrl url, List<Cookie> cookies) {
            long now = System.currentTimeMillis();
            for (Cookie cookie : cookies) {
                String key = cookie.domain() + "|" + cookie.path() + "|" + cookie.name();
                if (cookie.expiresAt() <= now) store.remove(key);
                else store.put(key, cookie);
            }
        }

        @Override
        public List<Cookie> loadForRequest(HttpUrl url) {
            long now = System.currentTimeMillis();
            List<Cookie> out = new ArrayList<>();
            for (Map.Entry<String, Cookie> entry : store.entrySet()) {
                Cookie cookie = entry.getValue();
                if (cookie.expiresAt() <= now) {
                    store.remove(entry.getKey());
                } else if (cookie.matches(url)) {
                    out.add(cookie);
                }
            }
            return out;
        }
    }

    // Referenced to keep StandardCharsets import honest on older lint.
    static final java.nio.charset.Charset UTF8 = StandardCharsets.UTF_8;
}
