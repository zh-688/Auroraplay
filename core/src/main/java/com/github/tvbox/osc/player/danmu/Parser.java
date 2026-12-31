package com.github.tvbox.osc.player.danmu;

import android.graphics.Color;
import android.text.TextUtils;

import com.github.tvbox.osc.util.FileUtils;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.OkGoHelper;
import com.github.tvbox.osc.util.SSL.SSLSocketFactoryCompat;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.security.cert.CertificateException;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.OkHttpClient;
import okhttp3.Request;

/**
 * 弹幕原文取回与字段解析：file 读本地、http 拉网络（超时/证书失败各重试一次），
 * 其余当作 XML 本体；解析成条目交给逐帧引擎（见 FrameComments）。
 */
public final class Parser {
    public interface CancelChecker {
        boolean isCancelled();

        /** 登记正在执行的 HTTP 调用，取消时由登记方直接 cancel 掉，
         *  同步 execute 立刻抛错退出，不再等满 20 秒超时。 */
        default void registerCall(okhttp3.Call call) {
        }
    }

    private Parser() {
    }

    private static final long HTTP_TIMEOUT_MS = 20 * 1000L;
    private static final X509TrustManager TRUST_ALL_CERT = new X509TrustManager() {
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
    private static final HostnameVerifier TRUST_ALL_HOSTNAME = new HostnameVerifier() {
        @Override
        public boolean verify(String hostname, SSLSession session) {
            return true;
        }
    };
    private static volatile OkHttpClient HTTP_CLIENT = buildHttpClient(false);
    private static volatile OkHttpClient UNSAFE_HTTP_CLIENT = buildHttpClient(true);

    /** 取弹幕原文：file 读本地、http 拉网络（超时/证书失败各重试一次），其余当作 XML 本体 */
    static String loadSource(String input, CancelChecker checker) {
        if (isCancelled(checker)) return "";
        if (TextUtils.isEmpty(input)) return "";
        String source = input.trim();
        if (source.startsWith("file")) return FileUtils.read(source);
        if (source.startsWith("http")) {
            try {
                if (isCancelled(checker)) return "";
                okhttp3.Response response = executeHttp(source, checker);
                if (isCancelled(checker)) {
                    response.close();
                    return "";
                }
                String content = readBody(response);
                LOG.i("echo-danmu http code: " + response.code()
                        + ", encoding: " + response.header("Content-Encoding", "")
                        + ", length: " + content.length());
                return content;
            } catch (SocketTimeoutException e) {
                if (isCancelled(checker)) return "";
                if (isLocalProxy(source)) {
                    try {
                        LOG.e("echo-danmu load timeout, retry local proxy");
                        if (isCancelled(checker)) return "";
                        okhttp3.Response response = executeHttp(source, checker);
                        if (isCancelled(checker)) {
                            response.close();
                            return "";
                        }
                        String content = readBody(response);
                        LOG.i("echo-danmu retry http code: " + response.code()
                                + ", encoding: " + response.header("Content-Encoding", "")
                                + ", length: " + content.length());
                        return content;
                    } catch (Throwable retryError) {
                        LOG.e("echo-danmu retry error: " + retryError.getMessage());
                    }
                }
                LOG.e("echo-danmu load error: timeout");
                return "";
            } catch (Throwable th) {
                if (isCancelled(checker)) return "";
                if (source.startsWith("https") && isSslError(th)) {
                    try {
                        LOG.i("echo-danmu ssl verify failed, retry unsafe ssl");
                        if (isCancelled(checker)) return "";
                        okhttp3.Response response = executeUnsafeHttp(source, checker);
                        if (isCancelled(checker)) {
                            response.close();
                            return "";
                        }
                        String content = readBody(response);
                        LOG.i("echo-danmu unsafe ssl http code: " + response.code()
                                + ", encoding: " + response.header("Content-Encoding", "")
                                + ", length: " + content.length());
                        return content;
                    } catch (Throwable retryError) {
                        LOG.e("echo-danmu unsafe ssl retry error: " + retryError.getMessage());
                    }
                }
                LOG.e("echo-danmu load error: " + th.getMessage());
                return "";
            }
        }
        return source;
    }

    private static boolean isCancelled(CancelChecker checker) {
        return checker != null && checker.isCancelled();
    }

    private static OkHttpClient buildHttpClient(boolean unsafeSsl) {
        // 从默认客户端派生：代理/共享 DNS、/file 令牌全继承，只改超时与证书口径
        OkHttpClient.Builder builder = OkGoHelper.getDefaultClient().newBuilder();
        builder.readTimeout(HTTP_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        builder.writeTimeout(HTTP_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        builder.connectTimeout(HTTP_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        builder.retryOnConnectionFailure(true);
        if (unsafeSsl) {
            SSLSocketFactory sslSocketFactory = new SSLSocketFactoryCompat(TRUST_ALL_CERT);
            builder.sslSocketFactory(sslSocketFactory, TRUST_ALL_CERT);
            builder.hostnameVerifier(TRUST_ALL_HOSTNAME);
        }
        return builder.build();
    }

    public static synchronized void resetHttpClient() {
        HTTP_CLIENT = buildHttpClient(false);
        UNSAFE_HTTP_CLIENT = buildHttpClient(true);
    }

    private static okhttp3.Response executeHttp(String source, CancelChecker checker) throws IOException {
        Request request = new Request.Builder().url(source).get().build();
        okhttp3.Call call = HTTP_CLIENT.newCall(request);
        if (checker != null) checker.registerCall(call);
        if (isCancelled(checker)) call.cancel();
        return call.execute();
    }

    private static okhttp3.Response executeUnsafeHttp(String source, CancelChecker checker) throws IOException {
        Request request = new Request.Builder().url(source).get().build();
        okhttp3.Call call = UNSAFE_HTTP_CLIENT.newCall(request);
        if (checker != null) checker.registerCall(call);
        if (isCancelled(checker)) call.cancel();
        return call.execute();
    }

    private static boolean isSslError(Throwable th) {
        while (th != null) {
            if (th instanceof SSLException) return true;
            th = th.getCause();
        }
        return false;
    }

    private static boolean isLocalProxy(String source) {
        return source.startsWith("http://127.0.0.1:")
                || source.startsWith("http://localhost:");
    }

    private static String readBody(okhttp3.Response response) throws IOException {
        if (response.body() == null) return "";
        byte[] bytes = com.github.catvod.net.OkHttp.readBytesCapped(response.body());
        if (looksXml(bytes)) return new String(bytes, "UTF-8");
        String encoding = response.header("Content-Encoding", "");
        if ("gzip".equalsIgnoreCase(encoding)) {
            bytes = readAll(new GZIPInputStream(new ByteArrayInputStream(bytes)));
        } else if ("deflate".equalsIgnoreCase(encoding)) {
            bytes = inflate(bytes);
        }
        return new String(bytes, "UTF-8");
    }

    private static boolean looksXml(byte[] bytes) {
        if (bytes == null) return false;
        for (byte value : bytes) {
            char ch = (char) (value & 0xff);
            if (Character.isWhitespace(ch)) continue;
            return ch == '<';
        }
        return false;
    }

    private static byte[] inflate(byte[] bytes) throws IOException {
        try {
            return readAll(new InflaterInputStream(new ByteArrayInputStream(bytes)));
        } catch (IOException e) {
            Inflater inflater = new Inflater(true);
            try {
                return readAll(new InflaterInputStream(new ByteArrayInputStream(bytes), inflater));
            } finally {
                inflater.end();
            }
        }
    }

    private static byte[] readAll(InputStream input) throws IOException {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } finally {
            input.close();
        }
    }

    static int parseType(String value) {
        int type;
        try {
            type = Math.round(Float.parseFloat(value.trim()));
        } catch (Throwable ignored) {
            type = 1;
        }
        // 0 is used by a few sources for ordinary scrolling comments.
        if (type <= 0) type = 1;
        // Bilibili modes are 1..7. Unknown modes are safest as scroll.
        return type >= 1 && type <= 7 ? type : 1;
    }

    static boolean looksLikeColor(String value) {
        String text = value == null ? "" : value.trim();
        if (text.startsWith("#") || text.startsWith("0x") || text.startsWith("0X")) return true;
        try {
            return Long.parseLong(text) > 255L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean looksLikeUserId(String value) {
        String text = value == null ? "" : value.trim();
        try {
            // In the alternate layout this slot is usually a uid, while a color is
            // always a 24-bit RGB value.
            return Long.parseLong(text) > 0x00ffffffL;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static int parseColor(String value) {
        String text = value == null ? "" : value.trim();
        try {
            long color;
            if (text.startsWith("#")) {
                color = Long.parseLong(text.substring(1), 16);
            } else if (text.startsWith("0x") || text.startsWith("0X")) {
                color = Long.parseLong(text.substring(2), 16);
            } else {
                color = Long.parseLong(text);
            }
            return (int) ((0x00000000ff000000L | color) & 0x00000000ffffffffL);
        } catch (Throwable ignored) {
            return Color.WHITE;
        }
    }

    static String decodeXmlString(String text) {
        if (TextUtils.isEmpty(text)) return "";
        if (text.indexOf('&') < 0) return text;
        return text.replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&gt;", ">")
                .replace("&lt;", "<");
    }
}
