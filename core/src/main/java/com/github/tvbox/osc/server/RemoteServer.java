package com.github.tvbox.osc.server;

import static com.github.tvbox.osc.util.RegexUtils.getPattern;

import android.annotation.SuppressLint;
import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Environment;
import android.text.TextUtils;
import android.util.Base64;

import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.base.App;
import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.event.RefreshEvent;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.LocalConfigSources;
import com.github.tvbox.osc.util.OkGoHelper;
import com.github.tvbox.osc.util.Proxy;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.MessageDigest;
import java.security.SecureRandom;


/**
 * @author pj567
 * @date :2021/1/5
 * @description:
 */
public class RemoteServer extends MiniHttpServer {
    private Context mContext;
    public static int serverPort = 9978;
    private volatile boolean isStarted = false;
    public static String m3u8Content;
    private final CacheRequestProcess cacheRequestProcess = new CacheRequestProcess();
    // 敏感端点(/cache、/dns-query、/file)的进程内令牌;播放/spider 回调端点豁免。
    // /file 此前无令牌：同机任何应用连 127.0.0.1 就能读外部存储任意文件；
    // 收窄后内部请求由默认客户端拦截器自动带 x-local-token（见 OkGoHelper），
    // clan:// 本地配置/ext/jar/封面/播放全走派生客户端，不受影响。
    private static final String TOKEN = newToken();

    private static String newToken() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    public static String token() {
        return TOKEN;
    }

    private boolean hasToken(Session session) {
        String given = session.getParms().get("token");
        if (given == null) given = session.getHeaders().get("x-local-token");
        return given != null && MessageDigest.isEqual(
                given.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                TOKEN.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private Response forbidden() {
        return createPlainTextResponse(Response.Status.FORBIDDEN, "403");
    }

    public RemoteServer(int port, Context context) {
        // 只绑回环:同 WiFi 设备连不上,本机播放/spider 回调不受影响
        super("127.0.0.1", port);
        mContext = context;
    }

    @Override
    public void start(int timeout, boolean daemon) throws IOException {
        super.start(timeout, daemon);
        isStarted = true;
        // 原 EventBus ServerEvent 通知全仓无订阅者，第4批随 EventBus 一并删。
    }

    @Override
    public void stop() {
        super.stop();
        isStarted = false;
    }

    private Response getProxy(Object[] rs){
        InputStream stream = null;
        try {
            if (rs == null || rs.length < 3) {
                LOG.e("echo-proxy error: empty proxy result");
                return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "500");
            }
            if (rs[0] instanceof Response) return (Response) rs[0];
            // py 回 int、js 回 JSON 数字或字符串、jar 形状不一：统一收口，
            // 不再强转 (int)/(String)/(InputStream) 一言不合 500。
            // 先接管流再解析状态码：解析抛错时 catch 才能把流关掉。
            if (rs[2] instanceof InputStream) stream = (InputStream) rs[2];
            else if (rs[2] instanceof byte[]) stream = new ByteArrayInputStream((byte[]) rs[2]);
            else if (rs[2] != null) stream = new ByteArrayInputStream(
                    String.valueOf(rs[2]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            int code = rs[0] instanceof Number ? ((Number) rs[0]).intValue()
                    : Integer.parseInt(String.valueOf(rs[0]).trim());
            String mime = rs[1] == null ? "application/octet-stream" : String.valueOf(rs[1]);
            // 内存流已知长度就定长回：带 Content-Length 且支持 Range/HEAD；
            // 网络流长度未知走 chunked，Range 靠 spider 看 params 里的
            // range 头自己回 206（头在下面透传）。
            Response response = stream instanceof ByteArrayInputStream
                    ? newFixedLengthResponse(Response.Status.lookup(code), mime, stream,
                            ((ByteArrayInputStream) stream).available())
                    : newChunkedResponse(Response.Status.lookup(code), mime, stream);
            // 添加头部信息
            if (rs.length >= 4 && rs[3] instanceof Map) {
                // spider 给的头值不一定是 String（js 数字等）：统一转串，
                // 不强转抛错把已打开的上游流漏掉。
                Map<?, ?> mapHeader = (Map<?, ?>) rs[3];
                for (Map.Entry<?, ?> entry : mapHeader.entrySet()) {
                    if (entry.getKey() == null || entry.getValue() == null) continue;
                    response.addHeader(String.valueOf(entry.getKey()),
                            String.valueOf(entry.getValue()));
                }
            }
            return response;
        } catch (Throwable th) {
            if (stream != null) {
                try { stream.close(); } catch (Throwable ignored) { }
            }
            LOG.e("echo-proxy error: " + th.getMessage());
            return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "500");
        }
    }

    @Override
    public Response serve(Session session) {
        if (!session.getUri().isEmpty()) {
            String fileName = session.getUri();
            // 本地服务已先切 query 再解码路径，解码出的 '?' 可以是文件名的一部分。
            // HEAD 与 GET 同路，服务层只回头不回体。
            if (session.getMethod() == Method.GET || session.getMethod() == Method.HEAD) {
                if (isProxyRequest(fileName, session.getParms())) {
                    return handleProxy(session);
                }
                if (cacheRequestProcess.isRequest(session, fileName)) {
                    if (!hasToken(session)) return forbidden();
                    return cacheRequestProcess.doResponse(session, fileName, session.getParms(), null);
                }
                if (fileName.startsWith("/file/")) {
                    if (!hasToken(session)) return forbidden();
                    try {
                        String f = fileName.substring(6);
                        String root = Environment.getExternalStorageDirectory().getCanonicalPath();
                        String file = root + "/" + f;
                        File localFile = new File(file).getCanonicalFile();
                        // 路径白名单:规范化后必须仍在外部存储根目录内,../ 跳出直接拒绝
                        if (!localFile.getPath().equals(root)
                                && !localFile.getPath().startsWith(root + File.separator)) {
                            return forbidden();
                        }
                        InputStream linked = LocalConfigSources.open(mContext, localFile);
                        if (linked != null) {
                            Response response = newChunkedResponse(Response.Status.OK, "application/octet-stream", linked);
                            response.addHeader("Cache-Control", "no-store");
                            return response;
                        }
                        synchronized (LocalConfigSources.IO_LOCK) {
                            if (localFile.exists()) {
                                if (localFile.isFile()) {
                                    // 定长回本地文件：播放器拖动发 Range 能 206 定位，
                                    // 不再整文件 chunked 从头喂。
                                    return newFixedLengthResponse(Response.Status.OK, "application/octet-stream", new FileInputStream(localFile), localFile.length());
                                } else {
                                    return newFixedLengthResponse(Response.Status.OK, MIME_PLAINTEXT, fileList(root, f));
                                }
                            } else {
                                return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "File " + file + " not found!");
                            }
                        }
                    } catch (Throwable th) {
                        return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, th.getMessage());
                    }
                } else if (fileName.equals("/dns-query")) {
                    if (!hasToken(session)) return forbidden();
                    String name = session.getParms().get("name");
                    byte[] rs = null;
                    try {
                        okhttp3.dnsoverhttps.DnsOverHttps doh = OkGoHelper.dnsOverHttps();
                        rs = doh != null ? doh.lookupHttpsForwardSync(name) : new byte[0];
                    } catch (Throwable th) {
                        rs = new byte[0];
                    }
                    return newFixedLengthResponse(Response.Status.OK, "application/dns-message", new ByteArrayInputStream(rs), rs.length);
                } else if (fileName.equals("/action")) {
                    return handleAction(session.getParms());
                } else if (fileName.equals("/media")) {
                    return handleMedia();
                }  else if (fileName.startsWith("/proxyM3u8")) {
//                    com.github.tvbox.osc.util.LOG.i("echo-proxyM3u8 length:" + (m3u8Content == null ? 0 : m3u8Content.length()));
                    return newFixedLengthResponse(Response.Status.OK, "application/vnd.apple.mpegurl", m3u8Content == null ? "" : m3u8Content);
                }
                 else if (fileName.startsWith("/dash/")) {
                    String dashData = App.getInstance().getDashData();
                    try {
                        String data = new String(Base64.decode(dashData, Base64.DEFAULT | Base64.NO_WRAP), "UTF-8");
                        return newFixedLengthResponse(
                                Response.Status.OK,
                                "application/dash+xml",
                                data
                        );
                    } catch (Throwable th) {
                        return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, dashData);
                    }
                }
            } else if (session.getMethod() == Method.POST) {
                Map<String, String> files = new HashMap<String, String>();
                try {
                    if (session.getHeaders().containsKey("content-type")) {
                        String hd = session.getHeaders().get("content-type");
                        if (hd != null) {
                            // cuke: 修正中文乱码问题
                            if (hd.toLowerCase().contains("multipart/form-data") && !hd.toLowerCase().contains("charset=")) {
                                Matcher matcher = getPattern("[ |\t]*(boundary[ |\t]*=[ |\t]*['|\"]?[^\"^'^;^,]*['|\"]?)", Pattern.CASE_INSENSITIVE).matcher(hd);
                                String boundary = matcher.find() ? matcher.group(1) : null;
                                if (boundary != null) {
                                    session.getHeaders().put("content-type", "multipart/form-data; charset=utf-8; " + boundary);
                                }
                            }
                        }
                    }
                    session.parseBody(files);
                } catch (IOException IOExc) {
                    return createPlainTextResponse(Response.Status.INTERNAL_ERROR, "SERVER INTERNAL ERROR: IOException: " + IOExc.getMessage());
                } catch (ResponseException rex) {
                    return createPlainTextResponse(rex.getStatus(), rex.getMessage());
                }
                if (cacheRequestProcess.isRequest(session, fileName)) {
                    if (!hasToken(session)) return forbidden();
                    return cacheRequestProcess.doResponse(session, fileName, session.getParms(), files);
                }
            }
        }
        return createPlainTextResponse(Response.Status.NOT_FOUND, "Error 404, file not found.");
    }

    private boolean isProxyRequest(String fileName, Map<String, String> params) {
        if (params == null) return false;
        if (!params.containsKey("do") && !params.containsKey("go")) return false;
        return fileName.equals("/proxy") || fileName.equals("/");
    }

    private Response handleProxy(Session session) {
        Map<String, String> params = session.getParms();
        // 控制参数以 query 为准：同名请求头不能改掉 do/go/siteKey 的
        // 路由；本地令牌头绝不进 params，spider 拿到就能读 /file。
        String doValue = params.get("do");
        String goValue = params.get("go");
        String siteKeyValue = params.get("siteKey");
        params.putAll(session.getHeaders());
        params.remove("x-local-token");
        if (doValue != null) params.put("do", doValue); else params.remove("do");
        if (goValue != null) params.put("go", goValue); else params.remove("go");
        if (siteKeyValue != null) params.put("siteKey", siteKeyValue);
        else params.remove("siteKey");
        if (params.containsKey("do")) {
            boolean isDanmuProxy = "danmu".equals(params.get("do"));
            if (isDanmuProxy) normalizeDanmuParams(params);
            if (isDanmuProxy) LOG.i("echo-proxy-danmu params: " + params.toString());
            Object[] rs = ApiConfig.get().proxyLocal(params);
            return getProxy(rs);
        }
        if (params.containsKey("go")) {
            Object[] rs = Proxy.proxy(params);
            return getProxy(rs);
        }
        return getProxy(null);
    }

    private Response handleAction(Map<String, String> params) {
        if (params == null) return createPlainTextResponse(Response.Status.OK, "ok");
        String action = params.get("do");
        if ("refresh".equals(action)) {
            handleRefreshAction(params);
        }
        return createPlainTextResponse(Response.Status.OK, "ok");
    }

    private void handleRefreshAction(Map<String, String> params) {
        String type = params.get("type");
        if ("danmaku".equals(type)) {
            String path = params.get("path");
            RefreshEvent.post(new RefreshEvent(RefreshEvent.TYPE_DANMU_REFRESH, path == null ? "" : path));
        }
    }

    private Response handleMedia() {
        try {
            android.app.Activity activity = App.getInstance().getCurrentActivity();
            if (activity == null) return createJSONResponse(Response.Status.OK, "{}");
            final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
            final com.google.gson.JsonObject[] result = new com.google.gson.JsonObject[1];
            result[0] = new com.google.gson.JsonObject();
            final android.app.Activity act = activity;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (act instanceof com.github.tvbox.osc.base.MediaInfoProvider) {
                            result[0] = ((com.github.tvbox.osc.base.MediaInfoProvider) act).getMediaInfo();
                        }
                    } catch (Throwable th) {
                        LOG.e("echo-media handleMedia error: " + th.getMessage());
                    } finally {
                        latch.countDown();
                    }
                }
            });
            latch.await(2, java.util.concurrent.TimeUnit.SECONDS);
            return createJSONResponse(Response.Status.OK, result[0].toString());
        } catch (Throwable th) {
            LOG.e("echo-media error: " + th.getMessage());
            return createJSONResponse(Response.Status.OK, "{}");
        }
    }

    private void normalizeDanmuParams(Map<String, String> params) {
        try {
            VodInfo vodInfo = App.getInstance().getVodInfo();
            if (vodInfo == null) return;
            if (!TextUtils.isEmpty(vodInfo.name)) params.put("vodName", vodInfo.name);
            if (!isNumeric(params.get("vodIndex"))) {
                String episode = getCurrentEpisodeIndex(vodInfo);
                if (!TextUtils.isEmpty(episode)) params.put("vodIndex", episode);
            }
        } catch (Throwable th) {
            LOG.e("echo-proxy-danmu normalize error: " + th.getMessage());
        }
    }

    private String getCurrentEpisodeIndex(VodInfo vodInfo) {
        if (vodInfo.seriesMap != null && !TextUtils.isEmpty(vodInfo.playFlag)) {
            java.util.List<VodInfo.VodSeries> series = vodInfo.seriesMap.get(vodInfo.playFlag);
            if (series != null && vodInfo.playIndex >= 0 && vodInfo.playIndex < series.size()) {
                VodInfo.VodSeries current = series.get(vodInfo.playIndex);
                if (current != null && !TextUtils.isEmpty(current.name)) {
                    String number = extractNumber(current.name);
                    return TextUtils.isEmpty(number) ? current.name : number;
                }
            }
        }
        return String.valueOf(Math.max(0, vodInfo.playIndex) + 1);
    }

    private boolean isNumeric(String text) {
        return !TextUtils.isEmpty(text) && text.matches("\\d+");
    }

    private String extractNumber(String text) {
        if (TextUtils.isEmpty(text)) return "";
        Matcher matcher = getPattern("\\d+").matcher(text);
        return matcher.find() ? matcher.group() : "";
    }

    public boolean isStarting() {
        return isStarted;
    }

    public String getServerAddress() {
        // 服务只绑回环,不再给出局域网地址
        return getLoadAddress();
    }

    public String getLoadAddress() {
        return "http://127.0.0.1:" + RemoteServer.serverPort + "/";
    }

    public static Response createPlainTextResponse(Response.Status status, String text) {
        return newFixedLengthResponse(status, MIME_PLAINTEXT, text);
    }

    public static Response createJSONResponse(Response.Status status, String text) {
        return newFixedLengthResponse(status, "application/json", text);
    }

    @SuppressLint("DefaultLocale")
    public static String getLocalIPAddress(Context context) {
        WifiManager wifiManager = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
        int ipAddress = wifiManager.getConnectionInfo().getIpAddress();
        if (ipAddress == 0) {
            try {
                Enumeration<NetworkInterface> enumerationNi = NetworkInterface.getNetworkInterfaces();
                while (enumerationNi.hasMoreElements()) {
                    NetworkInterface networkInterface = enumerationNi.nextElement();
                    String interfaceName = networkInterface.getDisplayName();
                    if (interfaceName.equals("eth0") || interfaceName.equals("wlan0")) {
                        Enumeration<InetAddress> enumIpAddr = networkInterface.getInetAddresses();
                        while (enumIpAddr.hasMoreElements()) {
                            InetAddress inetAddress = enumIpAddr.nextElement();
                            if (!inetAddress.isLoopbackAddress() && inetAddress instanceof Inet4Address) {
                                return inetAddress.getHostAddress();
                            }
                        }
                    }
                }
            } catch (SocketException e) {
                LOG.e("RemoteServer", e);
            }
        } else {
            return String.format("%d.%d.%d.%d", (ipAddress & 0xff), (ipAddress >> 8 & 0xff), (ipAddress >> 16 & 0xff), (ipAddress >> 24 & 0xff));
        }
        return "0.0.0.0";
    }

    String fileTime(long time, String fmt) {
        Calendar calendar = Calendar.getInstance();
        calendar.setTimeInMillis(time);
        Date date = calendar.getTime();
        SimpleDateFormat sdf = new SimpleDateFormat(fmt);
        return sdf.format(date);
    }

    String fileList(String root, String path) {
        File file = new File(root + "/" + path);
        File[] list = file.listFiles();
        JsonObject info = new JsonObject();
        info.addProperty("remote", getServerAddress().replace("http://", "clan://"));
        info.addProperty("del", 0);
        if (path.isEmpty()) {
            info.addProperty("parent", ".");
        } else {
            info.addProperty("parent", file.getParentFile().getAbsolutePath().replace(root + "/", "").replace(root, ""));
        }
        if (list == null || list.length == 0) {
            info.add("files", new JsonArray());
            return info.toString();
        }
        Arrays.sort(list, new Comparator<File>() {
            @Override
            public int compare(File o1, File o2) {
                if (o1.isDirectory() && o2.isFile()) return -1;
                return o1.isFile() && o2.isDirectory() ? 1 : o1.getName().compareTo(o2.getName());
            }
        });
        JsonArray result = new JsonArray();
        for (File f : list) {
            if (f.getName().startsWith(".")) {
                if (f.getName().equals(".koreplay_folder")) {
                    info.addProperty("del", 1);
                }
                continue;
            }
            JsonObject fileObj = new JsonObject();
            fileObj.addProperty("name", f.getName());
            fileObj.addProperty("path", f.getAbsolutePath().replace(root + "/", ""));
            fileObj.addProperty("time", fileTime(f.lastModified(), "yyyy/MM/dd aHH:mm:ss"));
            fileObj.addProperty("dir", f.isDirectory() ? 1 : 0);
            result.add(fileObj);
        }
        info.add("files", result);
        return info.toString();
    }

}
