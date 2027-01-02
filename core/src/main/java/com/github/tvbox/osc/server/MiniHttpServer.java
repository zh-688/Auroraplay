package com.github.tvbox.osc.server;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.FilterOutputStream;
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
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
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
 * <p>无进展看门狗（StallGuard）：Java Socket 没有写超时，慢客户端
 * 不读、上游流卡住都会把工作线程永久钉在 write/read 里，64 线程池
 * 被占满后服务假死。看门狗按阶段计「距上次有字节进展」的时间，
 * 不是总时长——大文件/代理流只要持续有数据就不掐：上游读无数据
 * {@link #UPSTREAM_STALL_TIMEOUT}、客户端写不出去
 * {@link #CLIENT_WRITE_STALL_TIMEOUT}（留足暂停播放不读的余量）、
 * 请求体无进展用读超时；请求头另有从首字节起的总时限，防逐字节
 * 滴漏绕过 SO_TIMEOUT 的 slowloris。serve() 阶段不武装：handler
 * 自己的网络调用有其超时，关 socket 也打不断它。到期关 socket 并
 * 关正在读的上游流，两边阻塞的线程一起放行。accept 持续失败
 * （如 fd 耗尽）指数退避，不忙循环烧 CPU。
 *
 * <p>纯 Java 无 Android 依赖，可独立编译跑协议测试。
 */
public abstract class MiniHttpServer {

    public static final String MIME_PLAINTEXT = "text/plain";
    /** 与旧库同名同值：请求读取超时（毫秒）的历史默认。 */
    public static final int SOCKET_READ_TIMEOUT = 5000;
    /** 本地服务默认读超时：长连接空闲 30 秒回收，播放分片复用连接少重连。 */
    public static final int DEFAULT_READ_TIMEOUT = 30000;
    /** 响应流上游无数据上限：站点卡住 60 秒回收线程，播放器会重试分片。 */
    public static final int UPSTREAM_STALL_TIMEOUT = 60000;
    /**
     * 客户端不读导致写阻塞的上限：暂停播放时播放器停读、服务端写
     * 阻塞是正常状态，给 180 秒余量；超过关连接，恢复播放靠播放器
     * 重连/Range 续传，换线程不被永久占满。
     */
    public static final int CLIENT_WRITE_STALL_TIMEOUT = 180000;

    private static final long ACCEPT_BACKOFF_MIN_MILLIS = 50;
    private static final long ACCEPT_BACKOFF_MAX_MILLIS = 1000;
    /** 全进程一条守护线程扫所有连接的看门狗，不随连接数涨线程。 */
    private static final ScheduledExecutorService WATCHDOG =
            Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "mini-http-watchdog");
                    thread.setDaemon(true);
                    return thread;
                }
            });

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
    // package-private：同包协议测试调小超时验证看门狗，生产只经 start() 写。
    volatile int readTimeout = DEFAULT_READ_TIMEOUT;
    volatile long upstreamStallMillis = UPSTREAM_STALL_TIMEOUT;
    volatile long clientWriteStallMillis = CLIENT_WRITE_STALL_TIMEOUT;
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
        Thread thread = acceptThread;
        if (thread != null) thread.interrupt();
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

    /** accept 失败退避：50ms 起翻倍封顶 1s，成功清零。纯函数供单测。 */
    static long nextAcceptBackoffMillis(long current) {
        if (current <= 0) return ACCEPT_BACKOFF_MIN_MILLIS;
        return Math.min(ACCEPT_BACKOFF_MAX_MILLIS, current * 2);
    }

    private void acceptLoop() {
        long backoffMillis = 0;
        while (running) {
            final Socket client;
            try {
                client = serverSocket.accept();
                backoffMillis = 0;
            } catch (IOException e) {
                // fd 耗尽等持续失败时 accept 立刻抛错，裸 continue 会
                // 忙循环烧满一核；退避后重试，stop 关 socket/中断即退出。
                if (!running || serverSocket == null || serverSocket.isClosed()) return;
                backoffMillis = nextAcceptBackoffMillis(backoffMillis);
                try {
                    Thread.sleep(backoffMillis);
                } catch (InterruptedException interrupted) {
                    if (!running) return;
                }
                continue;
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
            handleStreams(client.getInputStream(), client.getOutputStream(),
                    client.getInetAddress(), new Runnable() {
                        @Override
                        public void run() {
                            closeQuietly(client);
                        }
                    });
        } catch (IOException ignored) {
            // 客户端断开/超时：连接级回收，不打扰上层。
        }
    }

    /** 一条连接的请求循环；抽出 socket 是为能用管道流做协议测试。 */
    void handleStreams(final InputStream in, final OutputStream out, InetAddress remoteAddress) {
        handleStreams(in, out, remoteAddress, new Runnable() {
            @Override
            public void run() {
                closeQuietly(in);
                closeQuietly(out);
            }
        });
    }

    void handleStreams(InputStream rawIn, OutputStream rawOut, InetAddress remoteAddress,
                       Runnable closer) {
        final StallGuard guard = new StallGuard(closer, readTimeout, readTimeout,
                upstreamStallMillis, clientWriteStallMillis);
        InputStream in = new BufferedInputStream(
                new ProgressInputStream(rawIn, guard), COPY_BUFFER);
        OutputStream out = new BufferedOutputStream(
                new ProgressOutputStream(rawOut, guard), COPY_BUFFER);
        long interval = Math.max(25, Math.min(1000, guard.minTimeoutMillis() / 4));
        ScheduledFuture<?> watchdog = null;
        try {
            watchdog = WATCHDOG.scheduleAtFixedRate(new Runnable() {
                @Override
                public void run() {
                    guard.fireIfExpired();
                }
            }, interval, interval, TimeUnit.MILLISECONDS);
        } catch (RuntimeException ignored) {
            // 调度器不可用时退回只有 SO_TIMEOUT，不因看门狗起不来断服务。
        }
        try {
            for (int count = 0; count < MAX_REQUESTS_PER_CONNECTION; count++) {
                Session session;
                try {
                    session = readRequest(in, out, remoteAddress, guard);
                } catch (ResponseException e) {
                    writeSimple(out, e.getStatus(), e.getMessage(), false, guard);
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
                boolean written = writeResponse(out, session, response, keepAlive, guard);
                session.cleanupTempFiles();
                if (!written || !keepAlive) return;
            }
        } catch (IOException ignored) {
            // 客户端断开/超时：连接级回收，不打扰上层。
        } finally {
            if (watchdog != null) watchdog.cancel(false);
        }
    }

    /** 读请求头并组装 Session；返回 null 表示连接应直接关闭（EOF/超时）。 */
    private Session readRequest(InputStream in, OutputStream out, InetAddress remoteAddress,
                                StallGuard guard) throws IOException, ResponseException {
        guard.arm(StallGuard.Phase.HEAD);
        try {
            return readRequestHead(in, out, remoteAddress, guard);
        } finally {
            // 头读完进 serve 阶段不武装；失败路径由 writeSimple 重新武装写阶段。
            guard.disarm();
        }
    }

    private Session readRequestHead(InputStream in, OutputStream out, InetAddress remoteAddress,
                                    StallGuard guard) throws IOException, ResponseException {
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
            if (headerBytes > MAX_HEADER_BYTES || headers.size() >= MAX_HEADERS) {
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
                remoteAddress, guard);
    }

    private boolean writeResponse(OutputStream out, Session session, Response response,
                                  boolean keepAlive, StallGuard guard) {
        InputStream data = response.data;
        guard.arm(StallGuard.Phase.CLIENT_WRITE);
        guard.watch(data);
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
            // HEAD 不回体：chunked 响应也不能发 Transfer-Encoding +
            // 终止块，长连接上下一个响应会被误读。未知长度不报
            // Content-Length（报 0 会让客户端以为资源是空的）：
            // HEAD 本身无体，长连接定界不靠长度头。
            boolean headChunked = chunked && session.method == Method.HEAD;
            writeHead(out, statusCode, reason, response.mimeType, headers,
                    chunked ? -1 : length, chunked && !headChunked, keepAlive);
            // 头先真发出去再读上游：out 是 32KB 缓冲，不 flush 的话
            // 上游首字节慢/卡住时客户端连状态行都收不到，看门狗关
            // 连接还会把缓冲里的头一起丢掉。
            out.flush();
            if (session.method == Method.HEAD) {
                closeQuietly(data);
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
                // 读前标上游阶段、写前标客户端阶段：看门狗按当前
                // 阻塞点选时限，任一侧有字节进展都刷新计时。
                guard.setPhase(StallGuard.Phase.UPSTREAM_READ);
                int read = data.read(buffer, 0, want);
                if (read < 0) break;
                if (read == 0) continue;
                guard.progress();
                guard.setPhase(StallGuard.Phase.CLIENT_WRITE);
                if (chunked) {
                    out.write((Integer.toHexString(read) + "\r\n")
                            .getBytes(StandardCharsets.US_ASCII));
                    out.write(buffer, 0, read);
                    out.write(new byte[]{'\r', '\n'});
                } else {
                    out.write(buffer, 0, read);
                }
                // 每块真发：上游小块慢吐时不攒满 32KB 才给客户端，
                // 写阻塞也正好落在 CLIENT_WRITE 阶段被看门狗盯着。
                out.flush();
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
            guard.disarm();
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
            sb.append("Content-Type: ")
                    .append(mimeType.replace("\r", "").replace("\n", ""))
                    .append("\r\n");
        }
        for (Map.Entry<String, String> e : headers.entrySet()) {
            if (e.getValue() == null || e.getKey() == null) continue;
            // 头名与值都去 CRLF：spider 给的头名带换行会拆出伪造响应头。
            String key = e.getKey().replace("\r", "").replace("\n", "").trim();
            if (key.isEmpty() || key.contains(":")) continue;
            sb.append(key).append(": ")
                    .append(e.getValue().replace("\r", "").replace("\n", ""))
                    .append("\r\n");
        }
        if (chunked) {
            sb.append("Transfer-Encoding: chunked\r\n");
        } else if (length >= 0) {
            sb.append("Content-Length: ").append(length).append("\r\n");
        }
        // length<0 且非 chunked 只出现在 HEAD 未知长度：不发长度头
        sb.append("Date: ").append(httpDate()).append("\r\n");
        sb.append("Connection: ").append(keepAlive ? "keep-alive" : "close").append("\r\n");
        sb.append("\r\n");
        out.write(sb.toString().getBytes(StandardCharsets.ISO_8859_1));
    }

    private void writeSimple(OutputStream out, Response.Status status, String text,
                             boolean keepAlive, StallGuard guard) {
        guard.arm(StallGuard.Phase.CLIENT_WRITE);
        try {
            byte[] body = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
            writeHead(out, status.getRequestStatus(), status.getDescription(), MIME_PLAINTEXT,
                    new LinkedHashMap<String, String>(), body.length, false, keepAlive);
            out.write(body);
            out.flush();
        } catch (IOException ignored) {
        } finally {
            guard.disarm();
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
    static long[] parseRange(String header, long length) {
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

    /**
     * 无进展看门狗：按当前阻塞阶段选时限，距上次字节进展超时就关
     * 连接（并关正在读的上游流，打断阻塞在上游 read 的线程；只关
     * socket 打不断它）。HEAD 特殊：首字节到达起算总时限且进展不
     * 顺延，防逐字节滴漏；首字节未到不计（空闲由 SO_TIMEOUT 管）。
     * 状态方法同步，*At 形式带显式时钟供纯单测。
     */
    static final class StallGuard {
        enum Phase {DISARMED, HEAD, BODY, UPSTREAM_READ, CLIENT_WRITE}

        private final Runnable closer;
        private final long headTimeoutNanos;
        private final long bodyStallNanos;
        private final long upstreamStallNanos;
        private final long clientWriteStallNanos;
        private Phase phase = Phase.DISARMED;
        private long lastProgressNanos;
        private long headDeadlineNanos;
        private InputStream watched;
        private boolean fired;

        StallGuard(Runnable closer, long headTimeoutMillis, long bodyStallMillis,
                   long upstreamStallMillis, long clientWriteStallMillis) {
            this.closer = closer;
            this.headTimeoutNanos = millisToNanos(headTimeoutMillis);
            this.bodyStallNanos = millisToNanos(bodyStallMillis);
            this.upstreamStallNanos = millisToNanos(upstreamStallMillis);
            this.clientWriteStallNanos = millisToNanos(clientWriteStallMillis);
            this.lastProgressNanos = System.nanoTime();
        }

        private static long millisToNanos(long millis) {
            return Math.max(1, millis) * 1000000L;
        }

        long minTimeoutMillis() {
            long min = Math.min(Math.min(headTimeoutNanos, bodyStallNanos),
                    Math.min(upstreamStallNanos, clientWriteStallNanos));
            return Math.max(1, min / 1000000L);
        }

        synchronized void arm(Phase next) {
            armAt(next, System.nanoTime());
        }

        synchronized void armAt(Phase next, long nowNanos) {
            phase = next;
            lastProgressNanos = nowNanos;
            headDeadlineNanos = 0;
        }

        /** 切换阻塞点不刷新进展计时：时限从上次真进展起算。 */
        synchronized void setPhase(Phase next) {
            phase = next;
            if (next != Phase.HEAD) headDeadlineNanos = 0;
        }

        synchronized void disarm() {
            phase = Phase.DISARMED;
            watched = null;
            headDeadlineNanos = 0;
        }

        synchronized void watch(InputStream stream) {
            watched = stream;
        }

        synchronized void progress() {
            lastProgressNanos = System.nanoTime();
        }

        synchronized void progressAt(long nowNanos) {
            lastProgressNanos = nowNanos;
        }

        /** socket 读到字节：刷新进展；HEAD 首字节定死总时限。 */
        synchronized void onReadBytes(int count) {
            onReadBytesAt(count, System.nanoTime());
        }

        synchronized void onReadBytesAt(int count, long nowNanos) {
            if (count <= 0) return;
            lastProgressNanos = nowNanos;
            if (phase == Phase.HEAD && headDeadlineNanos == 0) {
                headDeadlineNanos = nowNanos + headTimeoutNanos;
            }
        }

        synchronized boolean expiredAt(long nowNanos) {
            switch (phase) {
                case HEAD:
                    return headDeadlineNanos != 0 && nowNanos - headDeadlineNanos >= 0;
                case BODY:
                    return nowNanos - lastProgressNanos >= bodyStallNanos;
                case UPSTREAM_READ:
                    return nowNanos - lastProgressNanos >= upstreamStallNanos;
                case CLIENT_WRITE:
                    return nowNanos - lastProgressNanos >= clientWriteStallNanos;
                default:
                    return false;
            }
        }

        void fireIfExpired() {
            InputStream stream;
            synchronized (this) {
                if (fired || !expiredAt(System.nanoTime())) return;
                fired = true;
                stream = watched;
                watched = null;
                phase = Phase.DISARMED;
            }
            // 关流放锁外：close 可能等上游，期间 worker 的 progress/
            // disarm 不该被堵；fired 已置位保证只关一次。异常吞掉，
            // 免得看门狗调度任务被一次坏 close 永久取消。
            try {
                closeQuietly(stream);
            } catch (RuntimeException ignored) {
            }
            try {
                if (closer != null) closer.run();
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** 底层 socket 读计数：缓冲层之下的真进展才刷新看门狗。 */
    private static final class ProgressInputStream extends FilterInputStream {
        private final StallGuard guard;

        ProgressInputStream(InputStream in, StallGuard guard) {
            super(in);
            this.guard = guard;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value >= 0) guard.onReadBytes(1);
            return value;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int count = super.read(buffer, offset, length);
            guard.onReadBytes(count);
            return count;
        }
    }

    /** 底层 socket 写计数：写进缓冲不算进展，真写出去才算。 */
    private static final class ProgressOutputStream extends FilterOutputStream {
        private final StallGuard guard;

        ProgressOutputStream(OutputStream out, StallGuard guard) {
            super(out);
            this.guard = guard;
        }

        @Override
        public void write(int value) throws IOException {
            super.write(value);
            guard.progress();
        }

        @Override
        public void write(byte[] buffer, int offset, int length) throws IOException {
            super.write(buffer, offset, length);
            if (length > 0) guard.progress();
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
        private final StallGuard guard;
        private final List<File> tempFiles = new ArrayList<File>();
        private boolean bodyConsumed;
        private boolean continueSent;

        Session(Method method, String uri, String queryString, Map<String, String> parms,
                Map<String, String> headers, String httpVersion, InputStream in,
                OutputStream out, InetAddress remoteAddress, StallGuard guard) {
            this.method = method;
            this.uri = uri;
            this.queryString = queryString;
            this.parms = parms;
            this.headers = headers;
            this.httpVersion = httpVersion;
            this.in = in;
            this.out = out;
            this.remoteAddress = remoteAddress;
            this.guard = guard;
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
            // 请求体读阶段武装无进展看门狗（含 100-continue 写）；
            // 读完回 serve 阶段解除，handler 后续耗时不归看门狗管。
            guard.arm(StallGuard.Phase.BODY);
            try {
                parseBodyArmed(files);
            } finally {
                guard.disarm();
            }
        }

        private void parseBodyArmed(Map<String, String> files)
                throws IOException, ResponseException {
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
            guard.arm(StallGuard.Phase.BODY);
            try {
                return drainUnreadBodyArmed();
            } finally {
                guard.disarm();
            }
        }

        private boolean drainUnreadBodyArmed() {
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
            while ((line = readLine(in, 8192)) != null && !line.isEmpty()) {
                // trailer 超上限就断连接：剩下的行留在流里会被当成
                // 下一个请求解析，长连接直接串话。
                if (++guard > 100) throw new IOException("Too many trailers");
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
                // part 数封顶：小 boundary 能在 64MB 体里切出几百万段，
                // segments 列表先把内存吃光。
                if (segments.size() > 512) {
                    throw new ResponseException(Response.Status.PAYLOAD_TOO_LARGE,
                            "Too Many Parts");
                }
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
