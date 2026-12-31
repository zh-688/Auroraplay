package com.github.tvbox.osc.server;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 自研极简 HTTP/1.1 本地服务，替代 NanoHTTPD（2026-12-31 大工程 1）。
 *
 * <p>只服务本机回环的播放/spider 回调与本地文件，不做通用 Web 服务器：
 * 无 TLS、无虚拟主机、无 gzip（回环流量压缩收益可忽略，省一层
 * Content-Encoding 与 Range 互斥的复杂度）。
 *
 * <p>处理面：GET/HEAD/POST 等方法、query 与 form 参数合并、multipart
 * （文本 part 进 parms、文件 part 落临时文件进 files，与旧 parseBody
 * 形状一致）、chunked 请求体与 chunked 响应、Content-Length 响应、
 * 单段 Range（206/416，仅定长且可定位的流；chunked 代理流靠 spider
 * 自己看 params 里的 range 头回 206 + Content-Range 头透传）、
 * keep-alive 长连接、Expect: 100-continue、并发连接池、读超时与
 * 客户端断开回收。请求头/请求行/请求体都有上限，超限断开或 413，
 * 不让本机恶意或失控客户端把线程与内存占满。
 *
 * <p>纯 Java 无 Android 依赖，可独立编译跑协议测试。
 */
public abstract class MiniHttpServer {

    public static final String MIME_PLAINTEXT = "text/plain";
    /** 与旧库同名同值：请求读取超时（毫秒）的历史默认。 */
    public static final int SOCKET_READ_TIMEOUT = 5000;
    /** 本地服务默认读超时：长连接空闲 30 秒回收，播放分片复用连接少重连。 */
    public static final int DEFAULT_READ_TIMEOUT = 30000;

    private static final int MAX_REQUEST_LINE = 16 * 1024;
    private static final int MAX_HEADER_BYTES = 64 * 1024;
    private static final int MAX_HEADERS = 200;
    private static final long MAX_BODY_BYTES = 64L * 1024 * 1024;
    private static final long MAX_DRAIN_BYTES = 8L * 1024 * 1024;
    private static final int MAX_REQUESTS_PER_CONNECTION = 1000;
    private static final int COPY_BUFFER = 32 * 1024;

    private final String hostname;
    private final int port;
    private volatile ServerSocket serverSocket;
    private volatile Thread acceptThread;
    private volatile ThreadPoolExecutor workers;
    private volatile boolean running;
    private volatile int readTimeout = DEFAULT_READ_TIMEOUT;
    private final Set<Socket> activeSockets = ConcurrentHashMap.newKeySet();

    protected MiniHttpServer(String hostname, int port) {
        this.hostname = hostname;
        this.port = port;
    }

    /** 子类处理一个请求；返回 null 视为 500。抛异常也回 500 并关连接。 */
    public abstract Response serve(Session session);

    public synchronized void start() throws IOException {
        start(DEFAULT_READ_TIMEOUT, true);
    }

    /**
     * 同步 bind 后才返回：端口被占直接抛 IOException，调用方
     * （ControlManager 递增端口重试）靠这个语义。daemon 只决定
     * accept 线程是否守护线程，工作线程恒为守护线程。
     */
    public synchronized void start(int timeout, boolean daemon) throws IOException {
        if (running) return;
        readTimeout = timeout > 0 ? timeout : DEFAULT_READ_TIMEOUT;
        ServerSocket socket = new ServerSocket();
        socket.setReuseAddress(true);
        InetAddress address = hostname == null ? null : InetAddress.getByName(hostname);
        socket.bind(new InetSocketAddress(address, port), 128);
        serverSocket = socket;
        workers = new ThreadPoolExecutor(4, 64, 60, TimeUnit.SECONDS,
                new LinkedBlockingQueue<Runnable>(128), new DaemonThreadFactory(),
                new ThreadPoolExecutor.AbortPolicy());
        running = true;
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        }, "mini-http-accept");
        acceptThread.setDaemon(daemon);
        acceptThread.start();
    }

    public synchronized void stop() {
        running = false;
        closeQuietly(serverSocket);
        serverSocket = null;
        for (Socket socket : activeSockets) closeQuietly(socket);
        activeSockets.clear();
        if (workers != null) {
            workers.shutdownNow();
            workers = null;
        }
        acceptThread = null;
    }

    public boolean isAlive() {
        return running && serverSocket != null && !serverSocket.isClosed();
    }

    /** 实际监听端口（构造传 0 时由系统分配，测试用）。 */
    public int getListeningPort() {
        ServerSocket socket = serverSocket;
        return socket == null ? -1 : socket.getLocalPort();
    }

    private void acceptLoop() {
        while (running) {
            final Socket client;
            try {
                client = serverSocket.accept();
            } catch (IOException e) {
                if (running) continue;
                return;
            }
            activeSockets.add(client);
            ThreadPoolExecutor pool = workers;
            if (pool == null) {
                activeSockets.remove(client);
                closeQuietly(client);
                return;
            }
            try {
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            handleConnection(client);
                        } finally {
                            activeSockets.remove(client);
                            closeQuietly(client);
                        }
                    }
                });
            } catch (RuntimeException rejected) {
                // 池满：直接断开，客户端（播放器/OkHttp）会重试，
                // 好过无限排队把请求拖到超时。
                activeSockets.remove(client);
                closeQuietly(client);
            }
        }
    }

    private void handleConnection(Socket client) {
        try {
            client.setTcpNoDelay(true);
            client.setKeepAlive(true);
            client.setSoTimeout(readTimeout);
            handleStreams(new BufferedInputStream(client.getInputStream(), COPY_BUFFER),
                    new BufferedOutputStream(client.getOutputStream(), COPY_BUFFER),
                    client.getInetAddress());
        } catch (IOException ignored) {
            // 客户端断开/超时：连接级回收，不打扰上层。
        }
    }

    /** 一条连接的请求循环；抽出 socket 是为能用管道流做协议测试。 */
    void handleStreams(InputStream in, OutputStream out, InetAddress remoteAddress) {
        try {
            for (int count = 0; count < MAX_REQUESTS_PER_CONNECTION; count++) {
                Session session;
                try {
                    session = readRequest(in, out, remoteAddress);
                } catch (ResponseException e) {
                    writeSimple(out, e.getStatus(), e.getMessage(), false);
                    return;
                }
                if (session == null) return; // 客户端正常关连接或空闲超时
                boolean keepAlive = session.wantsKeepAlive();
                Response response;
                try {
                    response = serve(session);
                    if (response == null) response = fixedText(Response.Status.INTERNAL_ERROR, "500");
                } catch (Throwable th) {
                    response = fixedText(Response.Status.INTERNAL_ERROR, "500");
                    keepAlive = false;
                }
                boolean bodyDrained = session.drainUnreadBody();
                if (!bodyDrained) keepAlive = false;
                boolean written = writeResponse(out, session, response, keepAlive);
                session.cleanupTempFiles();
                if (!written || !keepAlive) return;
            }
        } catch (IOException ignored) {
            // 客户端断开/超时：连接级回收，不打扰上层。
        }
    }

    /** 读请求头并组装 Session；返回 null 表示连接应直接关闭（EOF/超时）。 */
    private Session readRequest(InputStream in, OutputStream out, InetAddress remoteAddress)
            throws IOException, ResponseException {
        String requestLine;
        try {
            requestLine = readLine(in, MAX_REQUEST_LINE);
            // 容忍长连接上请求之间的空行（RFC 7230 建议至少容忍一个）。
            int skipped = 0;
            while (requestLine != null && requestLine.isEmpty() && skipped++ < 4) {
                requestLine = readLine(in, MAX_REQUEST_LINE);
            }
        } catch (SocketTimeoutException e) {
            return null;
        } catch (LineTooLongException e) {
            throw new ResponseException(Response.Status.BAD_REQUEST, "Request Line Too Long");
        }
        if (requestLine == null) return null;
        String[] parts = requestLine.split(" ", 3);
        if (parts.length < 2) throw new ResponseException(Response.Status.BAD_REQUEST, "Bad Request");
        Method method = Method.lookup(parts[0]);
        if (method == null) {
            throw new ResponseException(Response.Status.NOT_IMPLEMENTED, "Not Implemented");
        }
        String version = parts.length >= 3 ? parts[2].trim() : "HTTP/1.0";
        Map<String, String> headers = new HashMap<String, String>();
        int headerBytes = 0;
        String lastKey = null;
        while (true) {
            String line;
            try {
                line = readLine(in, MAX_HEADER_BYTES);
            } catch (LineTooLongException e) {
                throw new ResponseException(Response.Status.BAD_REQUEST, "Headers Too Large");
            }
            if (line == null) return null;
            if (line.isEmpty()) break;
            headerBytes += line.length();
            if (headerBytes > MAX_HEADER_BYTES || headers.size() > MAX_HEADERS) {
                throw new ResponseException(Response.Status.BAD_REQUEST, "Headers Too Large");
            }
            if ((line.charAt(0) == ' ' || line.charAt(0) == '\t') && lastKey != null) {
                headers.put(lastKey, headers.get(lastKey) + " " + line.trim());
                continue;
            }
            int colon = line.indexOf(':');
            if (colon <= 0) throw new ResponseException(Response.Status.BAD_REQUEST, "Bad Header");
            lastKey = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            headers.put(lastKey, line.substring(colon + 1).trim());
        }
        String rawUri = parts[1];
        // absolute-form（代理式请求行）剥掉 scheme 与 authority。
        int schemeEnd = rawUri.indexOf("://");
        if (schemeEnd > 0) {
            int pathStart = rawUri.indexOf('/', schemeEnd + 3);
            rawUri = pathStart >= 0 ? rawUri.substring(pathStart) : "/";
        }
        String rawPath = rawUri;
        String rawQuery = null;
        int q = rawUri.indexOf('?');
        if (q >= 0) {
            rawPath = rawUri.substring(0, q);
            rawQuery = rawUri.substring(q + 1);
        }
        Map<String, String> parms = new HashMap<String, String>();
        if (rawQuery != null) decodeParms(rawQuery, parms);
        String uri = decodePercent(rawPath, false);
        if (uri.isEmpty()) uri = "/";
        return new Session(method, uri, rawQuery, parms, headers, version, in, out,
                remoteAddress);
    }

    private boolean writeResponse(OutputStream out, Session session, Response response,
                                  boolean keepAlive) {
        InputStream data = response.data;
        try {
            int statusCode = response.status.getRequestStatus();
            String reason = response.status.getDescription();
            long length = response.contentLength;
            boolean chunked = length < 0;
            Map<String, String> headers = new LinkedHashMap<String, String>();
            for (Map.Entry<String, String> e : response.headers.entrySet()) {
                String key = e.getKey();
                // 帧定界头由本层独占，handler/spider 给的同名头丢弃，
                // 免得 chunked 与 Content-Length 并存让客户端误判。
                if (key.equalsIgnoreCase("Content-Length")
                        || key.equalsIgnoreCase("Transfer-Encoding")
                        || key.equalsIgnoreCase("Connection")) continue;
                headers.put(key, e.getValue());
            }
            long rangeStart = 0;
            long rangeLength = length;
            String rangeHeader = session.headers.get("range");
            if (rangeHeader != null && statusCode == 200 && length >= 0
                    && (session.method == Method.GET || session.method == Method.HEAD)
                    && !hasHeader(headers, "Content-Range")) {
                long[] range = parseRange(rangeHeader, length);
                if (range != null && range[0] < 0) {
                    // 不可满足：416，带完整长度，空体。
                    closeQuietly(data);
                    headers.put("Content-Range", "bytes */" + length);
                    headers.put("Accept-Ranges", "bytes");
                    writeHead(out, 416, Response.Status.RANGE_NOT_SATISFIABLE.getDescription(),
                            response.mimeType, headers, 0, false, keepAlive);
                    out.flush();
                    return true;
                }
                if (range != null && isSeekable(data)) {
                    rangeStart = range[0];
                    rangeLength = range[1] - range[0] + 1;
                    if (!seek(data, rangeStart)) {
                        return false;
                    }
                    statusCode = 206;
                    reason = Response.Status.PARTIAL_CONTENT.getDescription();
                    headers.put("Content-Range",
                            "bytes " + range[0] + "-" + range[1] + "/" + length);
                    headers.put("Accept-Ranges", "bytes");
                    length = rangeLength;
                }
            }
            if (statusCode == 200 && length >= 0 && isSeekable(data)
                    && !hasHeader(headers, "Accept-Ranges")) {
                headers.put("Accept-Ranges", "bytes");
            }
            writeHead(out, statusCode, reason, response.mimeType, headers,
                    chunked ? -1 : length, chunked, keepAlive);
            if (session.method == Method.HEAD) {
                closeQuietly(data);
                if (chunked) out.write(new byte[]{'0', '\r', '\n', '\r', '\n'});
                out.flush();
                return true;
            }
            if (data == null) {
                if (chunked) out.write(new byte[]{'0', '\r', '\n', '\r', '\n'});
                out.flush();
                return true;
            }
            byte[] buffer = new byte[COPY_BUFFER];
            long remaining = chunked ? Long.MAX_VALUE : length;
            while (remaining > 0) {
                int want = (int) Math.min(buffer.length, remaining);
                int read = data.read(buffer, 0, want);
                if (read < 0) break;
                if (read == 0) continue;
                if (chunked) {
                    out.write((Integer.toHexString(read) + "\r\n")
                            .getBytes(StandardCharsets.US_ASCII));
                    out.write(buffer, 0, read);
                    out.write(new byte[]{'\r', '\n'});
                } else {
                    out.write(buffer, 0, read);
                }
                remaining -= read;
            }
            if (chunked) {
                out.write(new byte[]{'0', '\r', '\n', '\r', '\n'});
            } else if (remaining > 0) {
                // 定长流提前结束：长度对不上只能断连接，免得长连接
                // 上下一个响应被当成本响应的尾巴。
                out.flush();
                return false;
            }
            out.flush();
            return true;
        } catch (IOException e) {
            return false;
        } finally {
            closeQuietly(data);
        }
    }

    private void writeHead(OutputStream out, int statusCode, String reason, String mimeType,
                           Map<String, String> headers, long length, boolean chunked,
                           boolean keepAlive) throws IOException {
        StringBuilder sb = new StringBuilder(512);
        sb.append("HTTP/1.1 ").append(statusCode).append(' ')
                .append(reason == null ? "" : reason).append("\r\n");
        if (mimeType != null && !hasHeader(headers, "Content-Type")) {
            sb.append("Content-Type: ").append(mimeType).append("\r\n");
        }
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getValue() == null) continue;
            sb.append(e.getKey()).append(": ")
                    .append(e.getValue().replace("\r", "").replace("\n", ""))
                    .append("\r\n");
        }
        if (chunked) {
            sb.append("Transfer-Encoding: chunked\r\n");
        } else {
            sb.append("Content-Length: ").append(Math.max(0, length)).append("\r\n");
        }
        sb.append("Date: ").append(httpDate()).append("\r\n");
        sb.append("Connection: ").append(keepAlive ? "keep-alive" : "close").append("\r\n");
        sb.append("\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    private void writeSimple(OutputStream out, Response.Status status, String text, boolean keepAlive) {
        try {
            byte[] body = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
            writeHead(out, status.getRequestStatus(), status.getDescription(), MIME_PLAINTEXT,
                    new LinkedHashMap<String, String>(), body.length, false, keepAlive);
            out.write(body);
            out.flush();
        } catch (IOException ignored) {
        }
    }

    private static Response fixedText(Response.Status status, String text) {
        return newFixedLengthResponse(status, MIME_PLAINTEXT, text);
    }

    public static Response newFixedLengthResponse(Response.Status status, String mimeType, String text) {
        byte[] bytes = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
        return new Response(status, mimeType, new ByteArrayInputStream(bytes), bytes.length);
    }

    public static Response newFixedLengthResponse(Response.Status status, String mimeType,
                                                  InputStream data, long totalBytes) {
        return new Response(status, mimeType,
                data == null ? new ByteArrayInputStream(new byte[0]) : data,
                Math.max(0, totalBytes));
    }

    public static Response newChunkedResponse(Response.Status status, String mimeType, InputStream data) {
        return new Response(status, mimeType,
                data == null ? new ByteArrayInputStream(new byte[0]) : data, -1);
    }

    // ------------------------------------------------------------------
    // 工具
    // ------------------------------------------------------------------

    private static String httpDate() {
        SimpleDateFormat format = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("GMT"));
        return format.format(new Date());
    }

    private static boolean hasHeader(Map<String, String> headers, String name) {
        for (String key : headers.keySet()) {
            if (key.equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    private static boolean isSeekable(InputStream data) {
        return data instanceof ByteArrayInputStream || data instanceof FileInputStream;
    }

    private static boolean seek(InputStream data, long position) {
        if (position <= 0) return true;
        try {
            if (data instanceof FileInputStream) {
                ((FileInputStream) data).getChannel().position(position);
                return true;
            }
            long skipped = 0;
            while (skipped < position) {
                long n = data.skip(position - skipped);
                if (n <= 0) {
                    if (data.read() < 0) return false;
                    n = 1;
                }
                skipped += n;
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * 解析单段 Range。返回 [start,end]（含端点）；不可满足返回 [-1,-1]；
     * 语法不认识/多段返回 null（忽略 Range 回整段，RFC 允许）。
     */
    private static long[] parseRange(String header, long length) {
        String value = header.trim().toLowerCase(Locale.ROOT);
        if (!value.startsWith("bytes=")) return null;
        String spec = value.substring(6).trim();
        if (spec.contains(",")) return null;
        int dash = spec.indexOf('-');
        if (dash < 0) return null;
        String startText = spec.substring(0, dash).trim();
        String endText = spec.substring(dash + 1).trim();
        try {
            if (startText.isEmpty()) {
                if (endText.isEmpty()) return null;
                long suffix = Long.parseLong(endText);
                if (suffix <= 0 || length == 0) return new long[]{-1, -1};
                long start = Math.max(0, length - suffix);
                return new long[]{start, length - 1};
            }
            long start = Long.parseLong(startText);
            if (start < 0) return null;
            if (start >= length) return new long[]{-1, -1};
            long end = endText.isEmpty() ? length - 1 : Long.parseLong(endText);
            if (end < start) return new long[]{-1, -1};
            return new long[]{start, Math.min(end, length - 1)};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void decodeParms(String encoded, Map<String, String> parms) {
        int start = 0;
        while (start <= encoded.length()) {
            int amp = encoded.indexOf('&', start);
            String pair = amp < 0 ? encoded.substring(start) : encoded.substring(start, amp);
            if (!pair.isEmpty()) {
                int eq = pair.indexOf('=');
                String key = eq < 0 ? pair : pair.substring(0, eq);
                String value = eq < 0 ? "" : pair.substring(eq + 1);
                parms.put(decodePercent(key, true), decodePercent(value, true));
            }
            if (amp < 0) break;
            start = amp + 1;
        }
    }

    /** percent 解码为 UTF-8；plusAsSpace 只用于 query/form，路径里的 + 是字面量。 */
    static String decodePercent(String text, boolean plusAsSpace) {
        if (text == null) return null;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '%' && i + 2 < text.length()) {
                int hi = Character.digit(text.charAt(i + 1), 16);
                int lo = Character.digit(text.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    bytes.write((hi << 4) + lo);
                    i += 2;
                    continue;
                }
            }
            if (c == '+' && plusAsSpace) {
                bytes.write(' ');
            } else if (c < 0x80) {
                bytes.write(c);
            } else {
                byte[] encoded = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
                bytes.write(encoded, 0, encoded.length);
            }
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String readLine(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(128);
        int c;
        boolean any = false;
        while ((c = in.read()) >= 0) {
            any = true;
            if (c == '\n') break;
            if (line.size() >= maxBytes) throw new LineTooLongException();
            line.write(c);
        }
        if (!any) return null;
        byte[] bytes = line.toByteArray();
        int len = bytes.length;
        if (len > 0 && bytes[len - 1] == '\r') len--;
        return new String(bytes, 0, len, StandardCharsets.ISO_8859_1);
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (IOException ignored) {
        }
    }

    private static final class LineTooLongException extends IOException {
    }

    private static final class DaemonThreadFactory implements ThreadFactory {
        private final AtomicInteger next = new AtomicInteger(1);

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "mini-http-" + next.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }

    public enum Method {
        GET, POST, HEAD, PUT, DELETE, OPTIONS, PATCH, TRACE, CONNECT;

        static Method lookup(String name) {
            for (Method method : values()) {
                if (method.name().equalsIgnoreCase(name)) return method;
            }
            return null;
        }
    }

    public static class ResponseException extends Exception {
        private final Response.Status status;

        public ResponseException(Response.Status status, String message) {
            super(message);
            this.status = status;
        }

        public Response.Status getStatus() {
            return status;
        }
    }

    public static final class Response {
        private final Response.Status status;
        private final String mimeType;
        private final InputStream data;
        /** -1 表示 chunked。 */
        private final long contentLength;
        private final Map<String, String> headers = new LinkedHashMap<String, String>();

        Response(Response.Status status, String mimeType, InputStream data, long contentLength) {
            this.status = status == null ? Response.Status.OK : status;
            this.mimeType = mimeType;
            this.data = data;
            this.contentLength = contentLength;
        }

        public void addHeader(String name, String value) {
            if (name == null || value == null) return;
            String existing = null;
            for (String key : headers.keySet()) {
                if (key.equalsIgnoreCase(name)) existing = key;
            }
            if (existing != null) headers.remove(existing);
            headers.put(name, value);
        }

        public Response.Status getStatus() {
            return status;
        }
        /** 状态码 + 原因短语；lookup 对未知码现造，不回 null（旧库回 null 会在下游 NPE）。 */
        public static final class Status {
            public static final Status OK = new Status(200, "OK");
            public static final Status CREATED = new Status(201, "Created");
            public static final Status ACCEPTED = new Status(202, "Accepted");
            public static final Status NO_CONTENT = new Status(204, "No Content");
            public static final Status PARTIAL_CONTENT = new Status(206, "Partial Content");
            public static final Status MOVED_PERMANENTLY = new Status(301, "Moved Permanently");
            public static final Status FOUND = new Status(302, "Found");
            public static final Status SEE_OTHER = new Status(303, "See Other");
            public static final Status NOT_MODIFIED = new Status(304, "Not Modified");
            public static final Status TEMPORARY_REDIRECT = new Status(307, "Temporary Redirect");
            public static final Status PERMANENT_REDIRECT = new Status(308, "Permanent Redirect");
            public static final Status BAD_REQUEST = new Status(400, "Bad Request");
            public static final Status UNAUTHORIZED = new Status(401, "Unauthorized");
            public static final Status FORBIDDEN = new Status(403, "Forbidden");
            public static final Status NOT_FOUND = new Status(404, "Not Found");
            public static final Status METHOD_NOT_ALLOWED = new Status(405, "Method Not Allowed");
            public static final Status REQUEST_TIMEOUT = new Status(408, "Request Timeout");
            public static final Status RANGE_NOT_SATISFIABLE =
                    new Status(416, "Range Not Satisfiable");
            public static final Status PAYLOAD_TOO_LARGE = new Status(413, "Payload Too Large");
            public static final Status INTERNAL_ERROR = new Status(500, "Internal Server Error");
            public static final Status NOT_IMPLEMENTED = new Status(501, "Not Implemented");
            public static final Status SERVICE_UNAVAILABLE = new Status(503, "Service Unavailable");

            private static final Status[] KNOWN = {
                    OK, CREATED, ACCEPTED, NO_CONTENT, PARTIAL_CONTENT, MOVED_PERMANENTLY, FOUND,
                    SEE_OTHER, NOT_MODIFIED, TEMPORARY_REDIRECT, PERMANENT_REDIRECT, BAD_REQUEST,
                    UNAUTHORIZED, FORBIDDEN, NOT_FOUND, METHOD_NOT_ALLOWED, REQUEST_TIMEOUT,
                    PAYLOAD_TOO_LARGE, RANGE_NOT_SATISFIABLE, INTERNAL_ERROR, NOT_IMPLEMENTED,
                    SERVICE_UNAVAILABLE
            };

            private final int code;
            private final String description;

            public Status(int code, String description) {
                this.code = code;
                this.description = description;
            }

            public static Status lookup(int code) {
                for (Status status : KNOWN) {
                    if (status.code == code) return status;
                }
                return new Status(code, "Status " + code);
            }

            public int getRequestStatus() {
                return code;
            }

            public String getDescription() {
                return description;
            }

            @Override
            public String toString() {
                return code + " " + description;
            }
        }
    }

    /**
     * 一个请求。parms 是 query 参数，parseBody 后合并 form/multipart
     * 文本字段（同名后者覆盖）；headers 键全小写。两者都是可变 HashMap，
     * 沿用旧调用方往里 put 的习惯（如代理把 headers 并进 params）。
     */
    public static final class Session {
        private final Method method;
        private final String uri;
        private final String queryString;
        private final Map<String, String> parms;
        private final Map<String, String> headers;
        private final String httpVersion;
        private final InputStream in;
        private final OutputStream out;
        private final InetAddress remoteAddress;
        private final List<File> tempFiles = new ArrayList<File>();
        private boolean bodyConsumed;
        private boolean continueSent;

        Session(Method method, String uri, String queryString, Map<String, String> parms,
                Map<String, String> headers, String httpVersion, InputStream in,
                OutputStream out, InetAddress remoteAddress) {
            this.method = method;
            this.uri = uri;
            this.queryString = queryString;
            this.parms = parms;
            this.headers = headers;
            this.httpVersion = httpVersion;
            this.in = in;
            this.out = out;
            this.remoteAddress = remoteAddress;
        }

        public Method getMethod() {
            return method;
        }

        public String getUri() {
            return uri;
        }

        public String getQueryParameterString() {
            return queryString;
        }

        public Map<String, String> getParms() {
            return parms;
        }

        public Map<String, String> getHeaders() {
            return headers;
        }

        public String getRemoteIpAddress() {
            return remoteAddress == null ? "" : remoteAddress.getHostAddress();
        }

        boolean wantsKeepAlive() {
            String connection = headers.get("connection");
            if (connection != null) {
                String value = connection.toLowerCase(Locale.ROOT);
                if (value.contains("close")) return false;
                if (value.contains("keep-alive")) return true;
            }
            return !"HTTP/1.0".equalsIgnoreCase(httpVersion);
        }

        /**
         * 读完请求体并按 Content-Type 分发，形状与旧库一致：
         * form-urlencoded 字段进 parms；multipart 文本 part 进 parms、
         * 文件 part 落临时文件、files 放 字段名->临时路径 且 parms 放
         * 字段名->原始文件名；其他类型整段文本进 files 的 postData。
         * 只能调一次，重复调直接返回。
         */
        public void parseBody(Map<String, String> files) throws IOException, ResponseException {
            if (bodyConsumed) return;
            byte[] body = readBodyBytes();
            bodyConsumed = true;
            if (body.length == 0) return;
            String contentType = headers.get("content-type");
            String lower = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
            Charset charset = charsetOf(contentType);
            if (lower.startsWith("multipart/form-data")) {
                parseMultipart(body, contentType, charset, files);
            } else if (lower.startsWith("application/x-www-form-urlencoded")) {
                decodeParms(new String(body, charset), parms);
            } else {
                String text = new String(body, charset).trim();
                if (!text.isEmpty() && files != null) files.put("postData", text);
            }
        }

        /** handler 没读体时排空小请求体保长连接；太大就放弃连接。 */
        boolean drainUnreadBody() {
            if (bodyConsumed) return true;
            // 客户端在等 100 才发体、handler 又没读体：直接回最终响应并关连接，
            // 不能在这里等一个不会来的请求体。
            String expect = headers.get("expect");
            if (expect != null && !continueSent
                    && expect.toLowerCase(Locale.ROOT).contains("100-continue")) {
                return false;
            }
            try {
                long remaining = declaredBodyLength();
                if (remaining < 0) {
                    // chunked 未读：逐块排空，上限同下。
                    return drainChunked();
                }
                if (remaining > MAX_DRAIN_BYTES) return false;
                byte[] buffer = new byte[COPY_BUFFER];
                while (remaining > 0) {
                    int read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (read < 0) return false;
                    remaining -= read;
                }
                bodyConsumed = true;
                return true;
            } catch (IOException e) {
                return false;
            }
        }

        void cleanupTempFiles() {
            for (File file : tempFiles) {
                try {
                    if (file.exists() && !file.delete()) file.deleteOnExit();
                } catch (SecurityException ignored) {
                }
            }
            tempFiles.clear();
        }

        private long declaredBodyLength() {
            String transferEncoding = headers.get("transfer-encoding");
            if (transferEncoding != null
                    && transferEncoding.toLowerCase(Locale.ROOT).contains("chunked")) {
                return -1;
            }
            String length = headers.get("content-length");
            if (length == null) return 0;
            try {
                return Math.max(0, Long.parseLong(length.trim()));
            } catch (NumberFormatException e) {
                return Long.MAX_VALUE;
            }
        }

        private boolean drainChunked() throws IOException {
            long total = 0;
            while (true) {
                String sizeLine = readLine(in, 8192);
                if (sizeLine == null) return false;
                long size = parseChunkSize(sizeLine);
                if (size < 0) return false;
                if (size == 0) {
                    readTrailers();
                    bodyConsumed = true;
                    return true;
                }
                total += size;
                if (total > MAX_DRAIN_BYTES) return false;
                if (!skipFully(in, size + 2)) return false;
            }
        }

        private byte[] readBodyBytes() throws IOException, ResponseException {
            sendContinueIfNeeded();
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            String transferEncoding = headers.get("transfer-encoding");
            if (transferEncoding != null
                    && transferEncoding.toLowerCase(Locale.ROOT).contains("chunked")) {
                byte[] buffer = new byte[COPY_BUFFER];
                while (true) {
                    String sizeLine = readLine(in, 8192);
                    if (sizeLine == null) throw new IOException("EOF in chunked body");
                    long size = parseChunkSize(sizeLine);
                    if (size < 0) throw new ResponseException(Response.Status.BAD_REQUEST, "Bad Chunk");
                    if (size == 0) {
                        readTrailers();
                        break;
                    }
                    if (body.size() + size > MAX_BODY_BYTES) {
                        throw new ResponseException(Response.Status.PAYLOAD_TOO_LARGE, "Body Too Large");
                    }
                    long remaining = size;
                    while (remaining > 0) {
                        int read = in.read(buffer, 0,
                                (int) Math.min(buffer.length, remaining));
                        if (read < 0) throw new IOException("EOF in chunked body");
                        body.write(buffer, 0, read);
                        remaining -= read;
                    }
                    // 块尾 CRLF
                    int cr = in.read();
                    int lf = in.read();
                    if (cr != '\r' || lf != '\n') {
                        throw new ResponseException(Response.Status.BAD_REQUEST, "Bad Chunk Ending");
                    }
                }
                return body.toByteArray();
            }
            long length = declaredBodyLength();
            if (length > MAX_BODY_BYTES) {
                throw new ResponseException(Response.Status.PAYLOAD_TOO_LARGE, "Body Too Large");
            }
            byte[] buffer = new byte[COPY_BUFFER];
            long remaining = length;
            while (remaining > 0) {
                int read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                if (read < 0) throw new IOException("EOF in body");
                body.write(buffer, 0, read);
                remaining -= read;
            }
            return body.toByteArray();
        }

        private void sendContinueIfNeeded() throws IOException {
            if (continueSent) return;
            String expect = headers.get("expect");
            if (expect != null && expect.toLowerCase(Locale.ROOT).contains("100-continue")) {
                out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
            }
            continueSent = true;
        }

        private void readTrailers() throws IOException {
            String line;
            int guard = 0;
            while ((line = readLine(in, 8192)) != null && !line.isEmpty() && guard++ < 100) {
                // 忽略 trailer 头
            }
        }

        private static long parseChunkSize(String line) {
            int semi = line.indexOf(';');
            String text = (semi >= 0 ? line.substring(0, semi) : line).trim();
            try {
                return Long.parseLong(text, 16);
            } catch (NumberFormatException e) {
                return -1;
            }
        }

        private static boolean skipFully(InputStream in, long count) throws IOException {
            long remaining = count;
            byte[] buffer = new byte[COPY_BUFFER];
            while (remaining > 0) {
                int read = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                if (read < 0) return false;
                remaining -= read;
            }
            return true;
        }

        private static Charset charsetOf(String contentType) {
            if (contentType != null) {
                String lower = contentType.toLowerCase(Locale.ROOT);
                int index = lower.indexOf("charset=");
                if (index >= 0) {
                    String name = contentType.substring(index + 8).trim();
                    int semi = name.indexOf(';');
                    if (semi >= 0) name = name.substring(0, semi).trim();
                    name = name.replace("\"", "").replace("'", "");
                    try {
                        return Charset.forName(name);
                    } catch (Exception ignored) {
                    }
                }
            }
            return StandardCharsets.UTF_8;
        }

        private void parseMultipart(byte[] body, String contentType, Charset charset,
                                    Map<String, String> files)
                throws IOException, ResponseException {
            String boundary = null;
            for (String part : contentType.split(";")) {
                String trimmed = part.trim();
                if (trimmed.toLowerCase(Locale.ROOT).startsWith("boundary=")) {
                    boundary = trimmed.substring(9).trim().replace("\"", "");
                }
            }
            if (boundary == null || boundary.isEmpty()) {
                throw new ResponseException(Response.Status.BAD_REQUEST, "No Boundary");
            }
            byte[] delimiter = ("--" + boundary).getBytes(StandardCharsets.ISO_8859_1);
            List<int[]> segments = new ArrayList<int[]>();
            int searchFrom = 0;
            while (true) {
                int at = indexOf(body, delimiter, searchFrom);
                if (at < 0) break;
                int after = at + delimiter.length;
                boolean closing = after + 1 < body.length
                        && body[after] == '-' && body[after + 1] == '-';
                segments.add(new int[]{at, after, closing ? 1 : 0});
                if (closing) break;
                searchFrom = after;
            }
            for (int i = 0; i + 1 < segments.size(); i++) {
                int contentStart = segments.get(i)[1];
                int contentEnd = segments.get(i + 1)[0];
                // part 内容以 CRLF 开头、以 CRLF 结尾（结尾 CRLF 属定界符）
                if (contentStart + 1 < contentEnd
                        && body[contentStart] == '\r' && body[contentStart + 1] == '\n') {
                    contentStart += 2;
                }
                if (contentEnd - 2 >= contentStart
                        && body[contentEnd - 2] == '\r' && body[contentEnd - 1] == '\n') {
                    contentEnd -= 2;
                }
                int headerEnd = indexOf(body, new byte[]{'\r', '\n', '\r', '\n'}, contentStart);
                if (headerEnd < 0 || headerEnd + 4 > contentEnd) continue;
                String partHeaders = new String(body, contentStart,
                        headerEnd - contentStart, StandardCharsets.ISO_8859_1);
                int dataStart = headerEnd + 4;
                String name = dispositionValue(partHeaders, "name");
                if (name == null) continue;
                String filename = dispositionValue(partHeaders, "filename");
                if (filename == null) {
                    parms.put(name, new String(body, dataStart,
                            Math.max(0, contentEnd - dataStart), charset));
                } else {
                    File temp = File.createTempFile("mini-http-", ".tmp");
                    tempFiles.add(temp);
                    OutputStream fileOut = new FileOutputStream(temp);
                    try {
                        fileOut.write(body, dataStart, Math.max(0, contentEnd - dataStart));
                    } finally {
                        fileOut.close();
                    }
                    if (files != null) files.put(name, temp.getAbsolutePath());
                    parms.put(name, filename);
                }
            }
        }

        private static String dispositionValue(String headers, String key) {
            String lower = headers.toLowerCase(Locale.ROOT);
            // 前置分号/空格，避免 name 误命中 filename 的尾巴
            int at = lower.indexOf("; " + key + "=\"");
            if (at >= 0) at += 2;
            else {
                at = lower.indexOf(" " + key + "=\"");
                if (at >= 0) at += 1;
            }
            if (at < 0) return null;
            int start = at + key.length() + 2;
            int end = headers.indexOf('"', start);
            return end < 0 ? null : headers.substring(start, end);
        }

        private static int indexOf(byte[] haystack, byte[] needle, int from) {
            outer:
            for (int i = Math.max(0, from); i + needle.length <= haystack.length; i++) {
                for (int j = 0; j < needle.length; j++) {
                    if (haystack[i + j] != needle[j]) continue outer;
                }
                return i;
            }
            return -1;
        }
    }
}
