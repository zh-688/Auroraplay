package com.github.tvbox.osc.api;

import static com.github.tvbox.osc.util.RegexUtils.getPattern;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Base64;

import com.github.tvbox.osc.player.MediaUriResolver;
import com.github.catvod.crawler.JarLoader;
import com.github.catvod.crawler.JsLoader;
import com.github.catvod.crawler.pyLoader;
import com.github.catvod.crawler.Spider;
import com.github.catvod.crawler.SpiderNull;
import com.github.catvod.crawler.python.IPyLoader;
import com.github.tvbox.osc.base.App;
import com.github.tvbox.osc.bean.ParseBean;
import com.github.tvbox.osc.bean.ProxyRule;
import com.github.tvbox.osc.bean.SourceBean;
import com.github.tvbox.osc.server.ControlManager;
import com.github.tvbox.osc.util.AES;
import com.github.tvbox.osc.util.AdBlocker;
import com.github.tvbox.osc.util.DefaultConfig;
import com.github.tvbox.osc.util.FileUtils;
import com.github.tvbox.osc.util.HistoryHelper;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.LocalConfigSources;
import com.github.tvbox.osc.util.M3u8;
import com.github.tvbox.osc.util.MD5;
import com.github.tvbox.osc.util.OkGoHelper;
import com.github.tvbox.osc.util.Proxy;
import com.github.tvbox.osc.util.VideoParseRuler;
import com.github.tvbox.osc.util.WebSniffRules;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.github.tvbox.osc.util.Prefs;
import com.github.tvbox.osc.util.Settings;
import com.github.tvbox.osc.util.PrefsConfig;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URLDecoder;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @author pj567
 * @date :2020/12/18
 * @description:
 */
public class ApiConfig {
    private static ApiConfig instance;
    private final LinkedHashMap<String, SourceBean> sourceBeanList;
    private SourceBean mHomeSource;
    private ParseBean mDefaultParse;
    private final List<ParseBean> parseBeanList;
    private List<String> vipParseFlags;
    private Map<String,String> myHosts;
    private String spider = null;
    private String currentPyKey = "";
    private String currentPlaySourceKey = "";
    public String wallpaper = "";
    public String logo = "";
    private String danmaku = "";

    private final SourceBean emptyHome = new SourceBean();

    private JarLoader jarLoader;
    private synchronized JarLoader jarLoader() {
        if (jarLoader == null) jarLoader = new JarLoader();
        return jarLoader;
    }
    private JsLoader jsLoader;
    private synchronized JsLoader jsLoader() {
        if (jsLoader == null) jsLoader = new JsLoader();
        return jsLoader;
    }
    private IPyLoader pyLoader;
    private synchronized IPyLoader pyLoader() {
        if (pyLoader == null) pyLoader = new pyLoader();
        return pyLoader;
    }
    private final Gson gson;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService configLoadExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService jarLoadExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService danmuSearchExecutor = Executors.newSingleThreadExecutor();

    /**
     * Jar 改为后台加载、不再挡首页：这里记着正在加载的那一份，
     * 真正要用 jar spider 的请求（getCSP/jsonExt/proxy）在闸门前等它完成，
     * 没等到就按以前未加载时的行为走（SpiderNull/空结果）。
     * 代次用来作废被新接口/新配置顶掉的旧加载，防止旧 jar 抢先装进 main。
     */
    private final AtomicInteger jarGeneration = new AtomicInteger();
    private volatile CompletableFuture<Boolean> pendingJarLoad;
    /**
     * pendingJarLoad 是否只是 parseJson 预置的占位（配置已解析、loadJar
     * 还没被调用）：闸门先等它，loadJar 真正开始时把完成结果链给它，
     * 不让 parse 完成到 loadJar 之间出现“没人等、jar 没装就放行”的空窗。
     */
    private volatile boolean pendingJarIsPreset;
    /** Python 运行时预热只做一次（进程内），失败放行下次再试。 */
    private final AtomicBoolean pythonWarmStarted = new AtomicBoolean();
    private final ExecutorService pythonWarmExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "python-warm");
        thread.setDaemon(true);
        return thread;
    });

    private final String userAgent = "okhttp/3.15";

    private ApiConfig() {
        clearLoader();
        sourceBeanList = new LinkedHashMap<>();
        parseBeanList = new ArrayList<>();
        searchSourceBeanList = new ArrayList<>();
        gson = new Gson();
        loadDefaultConfig();
    }

    public static ApiConfig get() {
        if (instance == null) {
            synchronized (ApiConfig.class) {
                if (instance == null) {
                    instance = new ApiConfig();
                }
            }
        }
        return instance;
    }

    public static String FindResult(String json, String configKey) {
        String content = json;
        try {
            if (AES.isJson(content)) return content;
            Pattern pattern = getPattern("[A-Za-z0-9]{8}\\*\\*");
            Matcher matcher = pattern.matcher(content);
            if(matcher.find()){
                content=content.substring(content.indexOf(matcher.group()) + 10);
                content = new String(Base64.decode(content, Base64.DEFAULT));
            }
            content = content.trim();
            if (content.startsWith("2423")) {
                content = content.replaceAll("\\s+", "");
                String data = content.substring(content.indexOf("2324") + 4, content.length() - 26);
                content = new String(AES.toBytes(content)).toLowerCase();
                String key = AES.rightPadding(content.substring(content.indexOf("$#") + 2, content.indexOf("#$")), "0", 16);
                String iv = AES.rightPadding(content.substring(content.length() - 13), "0", 16);
                json = AES.CBC(data, key, iv);
            }else if (configKey !=null && !AES.isJson(content)) {
                json = AES.ECB(content, configKey);
            }
            else{
                json = content;
            }
        } catch (Exception e) {
            LOG.e("ApiConfig", e);
        }
        return json;
    }

    private static byte[] getImgJar(String body){
        Pattern pattern = getPattern("[A-Za-z0-9]{8}\\*\\*");
        Matcher matcher = pattern.matcher(body);
        if(matcher.find()){
            body = body.substring(body.indexOf(matcher.group()) + 10);
            return Base64.decode(body, Base64.DEFAULT);
        }
        return "".getBytes();
    }

    private String TempKey = null;
    private String configUrl(String apiUrl){
        TempKey = null;
        String configUrl = "", pk = ";pk;";
        apiUrl=apiUrl.replace("file://", "clan://localhost/");
        if (apiUrl.contains(pk)) {
            String[] a = apiUrl.split(pk);
            TempKey = a[1];
            if (apiUrl.startsWith("clan")){
                configUrl = clanToAddress(a[0]);
            }else if (apiUrl.startsWith("http")){
                configUrl = a[0];
            }else {
                configUrl = "http://" + a[0];
            }
        } else if (apiUrl.startsWith("clan")) {
            configUrl = clanToAddress(apiUrl);
        } else if (!apiUrl.startsWith("http")) {
            configUrl = "http://" + apiUrl;
        } else {
            configUrl = apiUrl;
        }
        return configUrl;
    }
    public void loadConfig(boolean useCache, LoadConfigCallback callback, Activity activity) {
        String apiUrl = Prefs.get(PrefsConfig.API_URL, "");
        if (apiUrl.isEmpty()) {
            callback.error("-1");
            return;
        }
        // The script catalog is regenerated at the same URL whenever custom sources change.
        final boolean allowCachedConfig = !LocalConfigSources.isScriptCatalogUrl(apiUrl)
                && !LocalConfigSources.isManaged(App.getInstance(), apiUrl);
        File cache = new File(App.getInstance().getFilesDir().getAbsolutePath() + "/" + MD5.encode(apiUrl));
        if (useCache && allowCachedConfig && cache.exists()) {
            // 缓存读+解析挪到后台线程：大接口几百毫秒，调用方可能是主线程
            // （切接口），同步解析会把界面卡住。回调统一回主线程，与联网
            // 路径一致。缓存坏了/空站源就落到下面真联网，不报假成功。
            configLoadExecutor.execute(() -> {
                try {
                    String json = readConfigFile(cache);
                    if (!apiUrl.equals(Prefs.get(PrefsConfig.API_URL, ""))) {
                        mainHandler.post(() -> callback.error("接口已切换"));
                        return;
                    }
                    if (switchApiCollectionIfNeeded(apiUrl, json)) {
                        loadConfig(false, callback, activity);
                        return;
                    }
                    clearApiLinesIfUnmatched(apiUrl);
                    parseJson(apiUrl, json);
                    mainHandler.post(() -> {
                        callback.notice("已使用本地缓存配置");
                        callback.success();
                    });
                    return;
                } catch (Throwable th) {
                    LOG.e("ApiConfig", th);
                }
                fetchConfig(apiUrl, cache, allowCachedConfig, callback, activity);
            });
            return;
        }
        fetchConfig(apiUrl, cache, allowCachedConfig, callback, activity);
    }

    private void fetchConfig(String apiUrl, File cache, boolean allowCachedConfig,
                             LoadConfigCallback callback, Activity activity) {
        String configUrl=configUrl(apiUrl);

        final String configKey = TempKey;

        fetchConfigAsync(apiUrl, configUrl, configKey, new ConfigFetchCallback() {
            @Override
            public void success(String json) {
                // 解析整份配置挪后台线程（回调原本在主线程），结果回主线程报。
                configLoadExecutor.execute(() -> {
                    if (!apiUrl.equals(Prefs.get(PrefsConfig.API_URL, ""))) {
                        mainHandler.post(() -> callback.error("接口已切换"));
                        return;
                    }
                    try {
                        if (switchApiCollectionIfNeeded(apiUrl, json)) {
                            FileUtils.saveCache(cache, json);
                            loadConfig(false, callback, activity);
                            return;
                        }
                        clearApiLinesIfUnmatched(apiUrl);
                        parseJson(apiUrl, json);
                        FileUtils.saveCache(cache, json);
                        mainHandler.post(callback::success);
                    } catch (Throwable th) {
                        LOG.e("ApiConfig", th);
                        String msg = th.getMessage() != null && th.getMessage().contains("没有可用站源")
                                ? th.getMessage() : "配置解析失败";
                        mainHandler.post(() -> callback.error(msg));
                    }
                });
            }

            @Override
            public void error(String error) {
                configLoadExecutor.execute(() -> {
                    if (!apiUrl.equals(Prefs.get(PrefsConfig.API_URL, ""))) {
                        mainHandler.post(() -> callback.error("接口已切换"));
                        return;
                    }
                    if (allowCachedConfig && cache.exists()) {
                        try {
                            String json = readConfigFile(cache);
                            if (switchApiCollectionIfNeeded(apiUrl, json)) {
                                loadConfig(false, callback, activity);
                                return;
                            }
                            clearApiLinesIfUnmatched(apiUrl);
                            parseJson(apiUrl, json);
                            // 联网失败兜底缓存也算成功，但必须和真联网区分告知，
                            // 免得强制刷新其实没刷到新配置还报无声成功。
                            mainHandler.post(() -> {
                                callback.notice("网络拉取失败，已使用本地缓存配置");
                                callback.success();
                            });
                            return;
                        } catch (Throwable th) {
                            LOG.e("ApiConfig", th);
                        }
                    }
                    mainHandler.post(() -> callback.error("拉取配置失败\n" + error));
                });
            }
        });
    }

    private static final int LOAD_JAR_MAX_RETRY = 1;

    public void loadJar(boolean useCache, String spider, LoadConfigCallback callback) {
        if (JarLoader.PY_ONLY) {
            // py-only 版不下载不装 jar：放行 parse 预置的闸门占位，直接成功，
            // 接口里 py 源照常加载，jar 源已在解析时过滤。
            jarGeneration.incrementAndGet();
            CompletableFuture<Boolean> pending = pendingJarLoad;
            pendingJarLoad = null;
            pendingJarIsPreset = false;
            if (pending != null) pending.complete(true);
            callback.success();
            return;
        }
        // 新一次加载顶掉旧的：旧加载即使后完成也不许把旧 jar 装进 main，
        // 它的回调也不再打扰界面；等闸门的请求认最新这一份。
        final int generation = jarGeneration.incrementAndGet();
        final CompletableFuture<Boolean> pending = new CompletableFuture<>();
        CompletableFuture<Boolean> previousPending = pendingJarLoad;
        boolean previousWasPreset = pendingJarIsPreset;
        pendingJarLoad = pending;
        pendingJarIsPreset = false;
        if (previousPending != null && !previousPending.isDone()) {
            // parse 预置的占位、或被顶掉的旧加载：等闸门的人可能正等着
            // 那一份，把这次的结果链给它，别让它白等到 60s 超时。
            pending.whenComplete((result, error) ->
                    previousPending.complete(result != null && result));
            if (!previousWasPreset && jarLoader != null) {
                // 真加载被顶掉：清掉已装/在装的旧 main 并作废其代次，
                // 免得旧 jar 还留在 main 里被新配置误用（JarLoader 的
                // epoch 守卫保证在途旧加载清完之后装不回来）。
                jarLoader.clear();
            }
        }
        loadJar(useCache, spider, new LoadConfigCallback() {
            @Override
            public void success() {
                pending.complete(true);
                if (generation == jarGeneration.get()) callback.success();
            }

            @Override
            public void error(String msg) {
                pending.complete(false);
                if (generation == jarGeneration.get()) callback.error(msg);
            }

            @Override
            public void notice(String msg) {
                if (generation == jarGeneration.get()) callback.notice(msg);
            }
        }, 0, generation);
    }

    /**
     * 等后台 jar 加载完成。只在真正要用 jar 的后台线程上调用；
     * 主线程不堵（完成通知要走主线程回调，堵住会自己等自己），
     * 超时/被中断就放行，调用方按未加载处理。
     */
    /** 首页/分类请求发之前在后台线程等 jar 装好，避免等待吃掉请求本身的超时。 */
    public void awaitJarLoad() {
        awaitPendingJar();
    }

    /** 主 jar 还在后台加载中：搜索单源超时据此顺延，不把等 jar 算进搜索时间。 */
    public boolean isJarLoadPending() {
        CompletableFuture<Boolean> pending = pendingJarLoad;
        return pending != null && !pending.isDone();
    }

    private void awaitPendingJar() {
        if (Looper.myLooper() == Looper.getMainLooper()) return;
        // 循环重读最新一份：等的那份被 clearLoader 作废（切接口）后，
        // 新配置的预置/加载可能已经顶上，继续等新的一份，别 jar 还没
        // 装就放行。总等待封顶 60s，预置没人接也不会无限白等。
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
        while (true) {
            CompletableFuture<Boolean> pending = pendingJarLoad;
            if (pending == null || pending.isDone()) return;
            long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remainingMs <= 0) {
                LOG.i("echo---await jar timeout");
                return;
            }
            try {
                pending.get(remainingMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Throwable th) {
                LOG.i("echo---await jar timeout: " + th.getMessage());
                return;
            }
            // 等的那份完成了；若期间已被新一份顶替，循环回去等新的。
            if (pendingJarLoad == pending) return;
        }
    }

    /**
     * Python 预热与配置加载并行：先看上次缓存的配置里有没有 .py 站源，
     * 有才在后台把 Chaquopy 运行时拉起来，首页第一个 py 请求不用再
     * 串行等 Python.start + 加载 app 模块。没缓存/没 py 就什么都不做，
     * jar/type4 接口不白付 Python 启动的内存和 CPU。
     */
    public void warmPythonForConfig(String apiUrl) {
        if (com.github.catvod.crawler.pyLoader.NO_PY || TextUtils.isEmpty(apiUrl) || pythonWarmStarted.get()) return;
        pythonWarmExecutor.execute(() -> {
            try {
                File cache = new File(App.getInstance().getFilesDir().getAbsolutePath()
                        + "/" + MD5.encode(apiUrl));
                if (cache.isFile() && readConfigFile(cache).contains(".py")) warmPythonNow();
            } catch (Throwable th) {
                LOG.i("echo---python warm sniff failed: " + th.getMessage());
            }
        });
    }

    /** 已知要用 py（自定义站源里有 .py、或首页源就是 .py）时直接预热。 */
    public void warmPythonNow() {
        if (com.github.catvod.crawler.pyLoader.NO_PY) return;
        if (!pythonWarmStarted.compareAndSet(false, true)) return;
        pythonWarmExecutor.execute(() -> {
            try {
                pyLoader().warmUp();
                LOG.i("echo---python warm done");
            } catch (Throwable th) {
                pythonWarmStarted.set(false);
                LOG.e("ApiConfig python warm", th);
            }
        });
    }

    private interface JarLoadCallback {
        void complete(boolean success);
    }

    private interface JarDownloadCallback {
        void complete(File file, String error);
    }

    private interface ConfigFetchCallback {
        void success(String body);

        void error(String error);
    }

    private void fetchConfigAsync(final String apiUrl, final String requestUrl, final String configKey, final ConfigFetchCallback callback) {
        configLoadExecutor.execute(new Runnable() {
            @Override
            public void run() {
                String result = "";
                String error = "";
                okhttp3.Response response = null;
                try {
                    okhttp3.Request request = new okhttp3.Request.Builder()
                            .url(requestUrl)
                            .build();
                    okhttp3.OkHttpClient client = OkGoHelper.getDefaultClient();
                    if (client == null) client = com.github.catvod.net.OkHttp.client();
                    response = client.newCall(request).execute();
                    if (!response.isSuccessful()) {
                        error = "HTTP " + response.code();
                        if (com.github.tvbox.osc.util.LocalConfigSources.isManaged(App.getInstance(), apiUrl)) {
                            error = "本地配置读取失败，请检查原文件和读取授权（" + error + "）";
                        }
                    } else if (response.body() == null) {
                        error = "empty body";
                    } else {
                        result = FindResult(com.github.catvod.net.OkHttp.readStringCapped(response.body(), com.github.catvod.net.OkHttp.MAX_LARGE_BODY_BYTES), configKey);
                        if (apiUrl.startsWith("clan")) {
                            result = clanContentFix(clanToAddress(apiUrl), result);
                        }
                        result = fixContentPath(apiUrl, result);
                    }
                } catch (Throwable th) {
                    error = th.getMessage();
                    if (TextUtils.isEmpty(error)) error = th.toString();
                } finally {
                    if (response != null) closeQuietly(response.body());
                }
                final String finalResult = result;
                final String finalError = error;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (TextUtils.isEmpty(finalError)) {
                            callback.success(finalResult);
                        } else {
                            callback.error(finalError);
                        }
                    }
                });
            }
        });
    }

    private void loadJarAsync(File file, int generation, JarLoadCallback callback) {
        jarLoadExecutor.execute(new Runnable() {
            @Override
            public void run() {
                boolean success = false;
                try {
                    // 已被新接口顶掉的旧加载不许再装 jar，免得 main 里是旧包。
                    success = generation == jarGeneration.get()
                            && file != null && file.exists() && jarLoader().load(file.getAbsolutePath());
                } catch (Throwable th) {
                    LOG.e("echo---jar Loader threw exception: " + th.getMessage());
                }
                final boolean result = success;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.complete(result);
                    }
                });
            }
        });
    }

    private void downloadJarAsync(String url, boolean isJarInImg, File cache, JarDownloadCallback callback) {
        jarLoadExecutor.execute(new Runnable() {
            @Override
            public void run() {
                File result = null;
                String error = "";
                okhttp3.Response response = null;
                InputStream inputStream = null;
                FileOutputStream outputStream = null;
                // 唯一名 tmp：并发下载同一 jar 各写各的，不互踩半截内容
                // （core 不能依赖 app-mobile 的 CacheFileIo，就地等价实现）
                File temp = new File(cache.getAbsolutePath() + "." + UUID.randomUUID() + ".tmp");
                try {
                    File cacheDir = cache.getParentFile();
                    if (cacheDir != null && !cacheDir.exists()) cacheDir.mkdirs();
                    deleteStaleJarTmp(cache);
                    okhttp3.Request request = new okhttp3.Request.Builder()
                            .url(url)
                            .header("User-Agent", userAgent)
                            .build();
                    okhttp3.OkHttpClient client = OkGoHelper.getDefaultClient();
                    if (client == null) client = com.github.catvod.net.OkHttp.client();
                    response = client.newCall(request).execute();
                    if (!response.isSuccessful()) {
                        error = "HTTP " + response.code();
                    } else if (response.body() == null) {
                        error = "empty body";
                    } else if (isJarInImg) {
                        String respData = com.github.catvod.net.OkHttp.readStringCapped(response.body(), com.github.catvod.net.OkHttp.MAX_LARGE_BODY_BYTES);
                        byte[] imgJar = getImgJar(respData);
                        if (imgJar == null || imgJar.length == 0) {
                            error = "empty img jar";
                        } else {
                            outputStream = new FileOutputStream(temp);
                            outputStream.write(imgJar);
                            outputStream.flush();
                            closeQuietly(outputStream);
                            outputStream = null;
                            result = replaceCache(temp, cache);
                        }
                    } else {
                        inputStream = response.body().byteStream();
                        outputStream = new FileOutputStream(temp);
                        byte[] buffer = new byte[16384];
                        int bytesRead;
                        long total = 0;
                        while ((bytesRead = inputStream.read(buffer)) != -1) {
                            total += bytesRead;
                            // 与大响应体上限同档：失控/恶意 jar 地址不能把磁盘写满。
                            if (total > com.github.catvod.net.OkHttp.MAX_LARGE_BODY_BYTES) {
                                throw new IOException("jar file too large");
                            }
                            outputStream.write(buffer, 0, bytesRead);
                        }
                        outputStream.flush();
                        closeQuietly(outputStream);
                        outputStream = null;
                        result = replaceCache(temp, cache);
                    }
                } catch (Throwable th) {
                    error = th.getMessage();
                } finally {
                    closeQuietly(inputStream);
                    closeQuietly(outputStream);
                    if (response != null) closeQuietly(response.body());
                    if (result == null && temp.exists()) temp.delete();
                }
                final File finalResult = result;
                final String finalError = error;
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        callback.complete(finalResult, finalError);
                    }
                });
            }
        });
    }

    private File replaceCache(File temp, File cache) throws IOException {
        // 原子替换，不先删旧 cache：中途失败/被杀，旧 jar 仍是完整一份；
        // 原先先删后 rename、再 copyFile 兜底，失败会把能用的旧 jar 弄没。
        try {
            Files.move(temp.toPath(), cache.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Files.move(temp.toPath(), cache.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return cache;
    }

    /** 删同 jar 之前下载被杀留下的 tmp 孤儿；只删够旧的，新鲜的可能正在下载。 */
    private void deleteStaleJarTmp(File cache) {
        File dir = cache.getParentFile();
        if (dir == null) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        long now = System.currentTimeMillis();
        String prefix = cache.getName() + ".";
        for (File file : files) {
            if (file.isFile() && file.getName().startsWith(prefix)
                    && file.getName().endsWith(".tmp")
                    && now - file.lastModified() > 60L * 60 * 1000) {
                file.delete();
            }
        }
    }

    private void closeQuietly(java.io.Closeable closeable) {
        try {
            if (closeable != null) closeable.close();
        } catch (Throwable ignored) {
        }
    }

    private void loadJar(boolean useCache, String spider, LoadConfigCallback callback, int retryCount, int generation) {
        String[] urls = spider.split(";md5;");
        String jarUrl = urls[0];
        final boolean managedLocal = com.github.tvbox.osc.util.LocalConfigSources.isManaged(App.getInstance(), jarUrl);
        String md5 = urls.length > 1 ? urls[1].trim() : "";
        File cache = new File(App.getInstance().getFilesDir().getAbsolutePath() + "/csp/"+MD5.string2MD5(jarUrl)+".jar");

        if (!managedLocal && (!md5.isEmpty() || useCache)) {
            if (cache.exists() && (useCache || MD5.getFileMd5(cache).equalsIgnoreCase(md5))) {
                if (cache.exists()) {
                    loadJarAsync(cache, generation, new JarLoadCallback() {
                        @Override
                        public void complete(boolean success) {
                            if (success) {
                                callback.success();
                            } else {
                                jarLoadWarning(callback, "站源 Jar 加载失败，已继续加载接口");
                            }
                        }
                    });
                    return;
                }
                if (jarLoader().load(cache.getAbsolutePath())) {
                    callback.success();
                } else {
                    jarLoadWarning(callback, "站源 Jar 加载失败，已继续加载接口");
                }
                return;
            }
        } else {
            // 没有 md5 时不再按时间猜缓存：每次都重新拉，换包才能生效；拉失败会退回本地那份
            LOG.i("echo-load jar refresh:" + jarUrl);
        }

        boolean isJarInImg = jarUrl.startsWith("img+");
        jarUrl = jarUrl.replace("img+", "");
        LOG.i("echo-load jar start:"+jarUrl);
        final String requestUrl = jarUrl;
        downloadJarAsync(requestUrl, isJarInImg, cache, new JarDownloadCallback() {
            private boolean retryLoad(String reason) {
                // 已被新接口顶掉：不再重试旧包，直接收尾放行闸门。
                if (generation != jarGeneration.get()) {
                    callback.success();
                    return true;
                }
                if (retryCount >= LOAD_JAR_MAX_RETRY) return false;
                if (cache.exists() && !cache.delete()) {
                    LOG.i("echo---delete bad jar cache failed:" + cache.getAbsolutePath());
                }
                LOG.i("echo---retry load jar reason:" + reason + " url:" + requestUrl + " retry:" + (retryCount + 1));
                loadJar(false, spider, callback, retryCount+1, generation);
                return true;
            }

            @Override
            public void complete(File file, String error) {
                if (file != null && file.exists()) {
                    loadJarAsync(file, generation, new JarLoadCallback() {
                        @Override
                        public void complete(boolean success) {
                            if (success) {
                                LOG.i("echo---load-jar-success");
                                callback.success();
                            } else {
                                LOG.e("echo---jar Loader returned false");
                                if (retryLoad("loader_false")) return;
                                jarLoadWarning(callback, "站源 Jar 加载失败，已继续加载接口");
                            }
                        }
                    });
                    return;
                }
                if (!TextUtils.isEmpty(error)) {
                    LOG.i("echo---jar Request failed: " + error);
                }
                if (!managedLocal && cache.exists()) {
                    loadJarAsync(cache, generation, new JarLoadCallback() {
                        @Override
                        public void complete(boolean success) {
                            if (success) {
                                callback.success();
                            } else {
                                if (retryLoad("request_error")) return;
                                jarLoadWarning(callback, "站源 Jar 加载失败，已继续加载接口");
                            }
                        }
                    });
                    return;
                }
                if (retryLoad("request_error")) return;
                jarLoadWarning(callback, "站源 Jar 加载失败，已继续加载接口");
            }
        });
    }

    /** Jar 是可选扩展，失败时提示用户但不能阻断主接口配置加载。 */
    private void jarLoadWarning(LoadConfigCallback callback, String message) {
        LOG.i("echo---jar ignored: " + message);
        callback.notice(message);
        callback.success();
    }

    private void parseJson(String apiUrl, File f) throws Throwable {
        parseJson(apiUrl, readConfigFile(f));
    }

    private String readConfigFile(File f) throws Throwable {
        if (f.length() > com.github.catvod.net.OkHttp.MAX_LARGE_BODY_BYTES) {
            throw new IOException("config file too large");
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader bReader = new BufferedReader(
                new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
            String s;
            while ((s = bReader.readLine()) != null) {
                sb.append(s).append("\n");
            }
        }
        return sb.toString();
    }

    private boolean switchApiCollectionIfNeeded(String apiUrl, String jsonStr) {
        ArrayList<String> apiLines = parseApiCollection(jsonStr);
        if (apiLines.isEmpty()) {
            return false;
        }
        String firstApi = HistoryHelper.getApiLineUrl(apiLines.get(0));
        if (TextUtils.isEmpty(firstApi) || firstApi.equals(apiUrl)) {
            return false;
        }
        ArrayList<String> savedLines = Prefs.get(PrefsConfig.API_LINE_LIST, new ArrayList<String>());
        Prefs.put(PrefsConfig.API_LINE_LIST, HistoryHelper.mergeApiLines(savedLines, apiLines));
        Prefs.put(PrefsConfig.API_LINE_SOURCE, apiUrl);
        Prefs.put(PrefsConfig.API_URL, firstApi);
        HistoryHelper.setApiHistory(apiUrl);
        return true;
    }

    private ArrayList<String> parseApiCollection(String jsonStr) {
        ArrayList<String> apiLines = new ArrayList<>();
        try {
            String json = trimJsonObject(jsonStr);
            if (TextUtils.isEmpty(json)) {
                return apiLines;
            }
            JsonObject infoJson = gson.fromJson(json, JsonObject.class);
            if (infoJson == null || infoJson.has("sites") || !infoJson.has("urls") || !infoJson.get("urls").isJsonArray()) {
                return apiLines;
            }
            JsonArray urls = infoJson.get("urls").getAsJsonArray();
            for (JsonElement element : urls) {
                String name = "";
                String url = "";
                if (element.isJsonObject()) {
                    JsonObject item = element.getAsJsonObject();
                    name = DefaultConfig.safeJsonString(item, "name", "");
                    url = DefaultConfig.safeJsonString(item, "url", "");
                    if (TextUtils.isEmpty(url)) {
                        url = DefaultConfig.safeJsonString(item, "api", "");
                    }
                } else if (element.isJsonPrimitive()) {
                    url = element.getAsString();
                }
                if (!TextUtils.isEmpty(url)) {
                    apiLines.add(HistoryHelper.buildApiLine(name, url));
                }
            }
        } catch (Throwable ignored) {
        }
        return apiLines;
    }

    private String trimJsonObject(String content) {
        if (content == null) {
            return "";
        }
        String trimContent = content.trim();
        int start = trimContent.indexOf("{");
        int end = trimContent.lastIndexOf("}");
        if (start >= 0 && end > start) {
            return trimContent.substring(start, end + 1);
        }
        return trimContent;
    }

    private void resetConfigData() {
        clearSpiderCache();
        // 分类缓存只按 sourceKey 存、无配置指纹：配置重解析（切接口/
        // 刷新）必须清掉，否则同 key 新配置会命中旧接口的分类。
        com.github.tvbox.osc.viewmodel.SourceViewModel.clearRuntimeCache();
        currentPlaySourceKey = "";
        logo = "";
        wallpaper = "";
        danmaku = "";
        spider = "";
        // 首页源/默认解析一并清：新配置没站源/没解析时不许残留旧的，
        // 否则界面还拿旧源当当前源用。
        mHomeSource = null;
        mDefaultParse = null;
        vipParseFlags = new ArrayList<>();
        myHosts = new HashMap<>();
        sourceBeanList.clear();
        parseBeanList.clear();
        searchSourceBeanList = new ArrayList<>();
    }

    /** 站点条目是否可用：字段齐全且不是已不支持的相对 /spider/ 接口。 */
    static boolean isUsableSite(JsonObject obj) {
        return isUsableSite(obj, JarLoader.PY_ONLY, com.github.catvod.crawler.pyLoader.NO_PY);
    }

    static boolean isUsableSite(JsonObject obj, boolean pyOnly) {
        return isUsableSite(obj, pyOnly, false);
    }

    static boolean isUsableSite(JsonObject obj, boolean pyOnly, boolean noPy) {
        if (obj == null || !obj.has("key") || !obj.has("type") || !obj.has("api")) return false;
        if (!obj.get("key").isJsonPrimitive() || !obj.get("type").isJsonPrimitive()
                || !obj.get("api").isJsonPrimitive()) return false;
        try {
            obj.get("type").getAsInt();
        } catch (Exception e) {
            return false;
        }
        String api = obj.get("api").isJsonPrimitive() ? obj.get("api").getAsString().trim() : "";
        // 空 key/api 的条目点进去必然失败，还会占首页源位：按不可用跳过。
        if (obj.get("key").getAsString().trim().isEmpty() || api.isEmpty()) return false;
        if (api.startsWith("/spider/") && !api.contains("://")) return false;
        // py-only 版只留 py 源与直连 type0/1：type3 里非 .py 的是 jar/js 源，
        // 宿主已不在包里，列表里直接不出现，免得点进去空转。
        if (pyOnly && obj.get("type").isJsonPrimitive()
                && obj.get("type").getAsInt() == 3 && !isPyApi(api)) return false;
        // 无 py 版（曙光）反过来：type3 的 .py 源宿主不在包里，列表不出现；
        // jar/js/直连保留。
        if (noPy && obj.get("type").isJsonPrimitive()
                && obj.get("type").getAsInt() == 3 && isPyApi(api)) return false;
        return true;
    }

    /** js 源判定：路径以 .js 结尾（可带参数），大小写不敏感。与 getCSP 分发同一口径。 */
    public static boolean isJsApi(String api) {
        String lower = api == null ? "" : api.toLowerCase(java.util.Locale.ROOT);
        return lower.endsWith(".js") || lower.contains(".js?");
    }

    /** py 源判定：含 .py 且不是 js 结尾（x.py.js 是 js 源），大小写不敏感。 */
    public static boolean isPyApi(String api) {
        String lower = api == null ? "" : api.toLowerCase(java.util.Locale.ROOT);
        return lower.contains(".py") && !isJsApi(lower);
    }

    /** 配置里可用站源数；0 表示这份配置不能当成功加载。 */
    static int usableSiteCount(JsonObject infoJson) {
        if (infoJson == null || !infoJson.has("sites") || !infoJson.get("sites").isJsonArray()) {
            return 0;
        }
        int count = 0;
        for (JsonElement opt : infoJson.get("sites").getAsJsonArray()) {
            if (opt.isJsonObject() && isUsableSite(opt.getAsJsonObject())) count++;
        }
        return count;
    }

    private void clearApiLinesIfUnmatched(String apiUrl) {
        ArrayList<String> apiLines = Prefs.get(PrefsConfig.API_LINE_LIST, new ArrayList<String>());
        if (apiLines.isEmpty()) {
            return;
        }
        for (String apiLine : apiLines) {
            if (apiUrl.equals(HistoryHelper.getApiLineUrl(apiLine))) {
                return;
            }
        }
        HistoryHelper.clearApiLineList();
    }

    private static  String jarCache ="true";
    private void parseJson(String apiUrl, String jsonStr) {
        JsonObject infoJson = gson.fromJson(jsonStr, JsonObject.class);
        // 有效站源为 0 直接抛错走失败/回滚，不报假成功。先校验再 reset，
        // 坏配置不会先把旧配置的站源清掉才发现自己是空的。
        if (usableSiteCount(infoJson) == 0) {
            throw new IllegalStateException("配置里没有可用站源");
        }
        resetConfigData();
        WebSniffRules.load(infoJson.has("rules") && infoJson.get("rules").isJsonArray()
                ? infoJson.getAsJsonArray("rules") : null,
                infoJson.has("ads") && infoJson.get("ads").isJsonArray() ? infoJson.getAsJsonArray("ads") : null);
        // spider
        spider = DefaultConfig.safeJsonString(infoJson, "spider", "");
        jarCache = DefaultConfig.safeJsonString(infoJson, "jarCache", "true");
        danmaku = DefaultConfig.safeJsonString(infoJson, "danmaku", "");
        // wallpaper
        wallpaper = DefaultConfig.safeJsonString(infoJson, "wallpaper", "");
        // logo
        logo = DefaultConfig.safeJsonString(infoJson, "logo", "");
        // 远端站点源
        SourceBean firstSite = null;
        for (JsonElement opt : infoJson.get("sites").getAsJsonArray()) {
            // 单条站源写坏（非对象/key 非字符串等）只跳过这一条，不拖垮整份配置
            if (opt == null || !opt.isJsonObject()) {
                LOG.i("echo-skip malformed site config: " + opt);
                continue;
            }
            JsonObject obj = (JsonObject) opt;
            if (!isUsableSite(obj)) {
                LOG.i("echo-skip incomplete/unsupported site config: " + obj);
                continue;
            }
            String siteKey = obj.get("key").getAsString().trim();
            // 重复 key 只留第一条：后条覆盖会让 firstSite/首页源指向
            // 已不在表里的那份，搜索与切换按 key 取到的又是另一份。
            if (sourceBeanList.containsKey(siteKey)) {
                LOG.i("echo-skip duplicate site key: " + siteKey);
                continue;
            }
            SourceBean sb = new SourceBean();
            sb.setKey(siteKey);
            sb.setName(DefaultConfig.safeJsonString(obj, "name", siteKey).trim());
            sb.setType(obj.get("type").getAsInt());
            sb.setApi(obj.get("api").getAsString().trim());
            sb.setSearchable(DefaultConfig.safeJsonInt(obj, "searchable", 1));
            sb.setQuickSearch(DefaultConfig.safeJsonInt(obj, "quickSearch", 1));
            sb.setPush(DefaultConfig.safeJsonInt(obj, "push", 0));
            sb.setIndexs(DefaultConfig.safeJsonInt(obj, "indexs", 0));
            sb.setChangeable(DefaultConfig.safeJsonInt(obj, "changeable", 1));
            if(siteKey.startsWith("py_")){
                sb.setFilterable(1);
            }else {
                sb.setFilterable(DefaultConfig.safeJsonInt(obj, "filterable", 1));
            }
            sb.setPlayerUrl(DefaultConfig.safeJsonString(obj, "playUrl", ""));
            sb.setExt(DefaultConfig.safeJsonString(obj, "ext", ""));
            sb.setJar(DefaultConfig.safeJsonString(obj, "jar", ""));
            sb.setPlayerType(DefaultConfig.safeJsonInt(obj, "playerType", -1));
            sb.setCategories(DefaultConfig.safeJsonStringList(obj, "categories"));
            sb.setTimeout(DefaultConfig.safeJsonInt(obj, "timeout", 0));
            sb.setClickSelector(DefaultConfig.safeJsonString(obj, "click", ""));
            sb.setStyle(DefaultConfig.safeJsonString(obj, "style", ""));
            sb.setHide(DefaultConfig.safeJsonInt(obj, "hide", 0));
            sb.setHeader(DefaultConfig.safeJsonString(obj, "header", ""));
            if (firstSite == null || (firstSite.getHide() == 1 && sb.getHide() != 1)) firstSite = sb;
            sourceBeanList.put(siteKey, sb);
        }
        if (sourceBeanList != null && sourceBeanList.size() > 0) {
            String home = Prefs.get(PrefsConfig.HOME_API, "");
            SourceBean sh = getSource(home);
            if (sh == null) {
                assert firstSite != null;
                setSourceBean(firstSite);
            }
            else
                setSourceBean(sh);
        }
        // 需要使用vip解析的flag
        vipParseFlags = DefaultConfig.safeJsonStringList(infoJson, "flags");
        // 解析地址
        parseBeanList.clear();
        if(infoJson.has("parses") && infoJson.get("parses").isJsonArray()){
            JsonArray parses = infoJson.get("parses").getAsJsonArray();
            for (JsonElement opt : parses) {
                // 单条解析写坏只跳过这一条，不拖垮整份配置
                try {
                    JsonObject obj = (JsonObject) opt;
                    int parseType = DefaultConfig.safeJsonInt(obj, "type", 0);
                    // 极光不带 jar 宿主：type2/3 是 jar 解析，选了也必然失败，列表里不出现
                    if (JarLoader.PY_ONLY && (parseType == 2 || parseType == 3)) continue;
                    ParseBean pb = new ParseBean();
                    pb.setName(obj.get("name").getAsString().trim());
                    pb.setUrl(obj.get("url").getAsString().trim());
                    pb.setClick(DefaultConfig.safeJsonString(obj, "click", ""));
                    String ext = obj.has("ext") && obj.get("ext").isJsonObject()
                            ? obj.get("ext").getAsJsonObject().toString() : "";
                    pb.setExt(ext);
                    pb.setType(parseType);
                    parseBeanList.add(pb);
                } catch (Exception e) {
                    LOG.i("echo-skip malformed parse config: " + opt);
                }
            }
            if(!parseBeanList.isEmpty())addSuperParse();
        }
        // 获取默认解析
        if (parseBeanList != null && parseBeanList.size() > 0) {
            String defaultParse = Prefs.get(PrefsConfig.DEFAULT_PARSE, "");
            if (!TextUtils.isEmpty(defaultParse))
                for (ParseBean pb : parseBeanList) {
                    if (pb.getName().equals(defaultParse))
                        setDefaultParse(pb);
                }
            if (mDefaultParse == null)
                setDefaultParse(parseBeanList.get(0));
        }

        myHosts = new HashMap<>();
        if (infoJson.has("hosts") && infoJson.get("hosts").isJsonArray()) {
            JsonArray hostsArray = infoJson.getAsJsonArray("hosts");
            for (int i = 0; i < hostsArray.size(); i++) {
                if (!hostsArray.get(i).isJsonPrimitive()) continue;
                String entry = hostsArray.get(i).getAsString();
                String[] parts = entry.split("=", 2); // 只分割一次，防止 value 里有 =
                if (parts.length == 2) {
                    myHosts.put(parts[0], parts[1]);
                }
            }
        }

        loadProxyRules(infoJson);

        //video parse rule for host
        if (infoJson.has("rules")) {
            VideoParseRuler.clearRule();
        }
        if (infoJson.has("rules") && infoJson.get("rules").isJsonArray()) {
            for(JsonElement oneHostRule : infoJson.getAsJsonArray("rules")) {
                if (!oneHostRule.isJsonObject()) continue;
                JsonObject obj = (JsonObject) oneHostRule;
                //嗅探过滤规则
                if (obj.has("host") && obj.get("host").isJsonPrimitive()) {
                    String host = obj.get("host").getAsString();
                    if (obj.has("rule") && obj.get("rule").isJsonArray()) {
                        JsonArray ruleJsonArr = obj.getAsJsonArray("rule");
                        ArrayList<String> rule = new ArrayList<>();
                        for (JsonElement one : ruleJsonArr) {
                            if (!one.isJsonPrimitive()) continue;
                            String oneRule = one.getAsString();
                            rule.add(oneRule);
                        }
                        if (rule.size() > 0) {
                            VideoParseRuler.addHostRule(host, rule);
                        }
                    }
                    if (obj.has("filter") && obj.get("filter").isJsonArray()) {
                        JsonArray filterJsonArr = obj.getAsJsonArray("filter");
                        ArrayList<String> filter = new ArrayList<>();
                        for (JsonElement one : filterJsonArr) {
                            if (!one.isJsonPrimitive()) continue;
                            String oneFilter = one.getAsString();
                            filter.add(oneFilter);
                        }
                        if (filter.size() > 0) {
                            VideoParseRuler.addHostFilter(host, filter);
                        }
                    }
                }
                //广告过滤规则
                if (obj.has("hosts") && obj.get("hosts").isJsonArray()
                        && obj.has("regex") && obj.get("regex").isJsonArray()) {
                    ArrayList<String> rule = new ArrayList<>();
                    ArrayList<String> ads = new ArrayList<>();
                    JsonArray regexArray = obj.getAsJsonArray("regex");
                    for (JsonElement one : regexArray) {
                        if (!one.isJsonPrimitive()) continue;
                        String regex = one.getAsString();
                        if (M3u8.isAd(regex)) ads.add(regex);
                        else rule.add(regex);
                    }
                    JsonArray array = obj.getAsJsonArray("hosts");
                    for (JsonElement one : array) {
                        if (!one.isJsonPrimitive()) continue;
                        String host = one.getAsString();
                        VideoParseRuler.addHostRule(host, rule);
                        VideoParseRuler.addHostRegex(host, ads);
                    }
                }
                //嗅探脚本规则 如 click
                if (obj.has("hosts") && obj.get("hosts").isJsonArray()
                        && obj.has("script") && obj.get("script").isJsonArray()) {
                    ArrayList<String> scripts = new ArrayList<>();
                    JsonArray scriptArray = obj.getAsJsonArray("script");
                    for (JsonElement one : scriptArray) {
                        if (!one.isJsonPrimitive()) continue;
                        String script = one.getAsString();
                        scripts.add(script);
                    }
                    JsonArray array = obj.getAsJsonArray("hosts");
                    for (JsonElement one : array) {
                        if (!one.isJsonPrimitive()) continue;
                        String host = one.getAsString();
                        VideoParseRuler.addHostScript(host, scripts);
                    }
                }
            }
        }

        if (infoJson.has("doh") && infoJson.get("doh").isJsonArray()) {
            String doh_json = infoJson.getAsJsonArray("doh").toString();
            if(!Settings.DOH_JSON.get().equals(doh_json)){
                Settings.DOH_URL.put(0);
                Settings.DOH_JSON.put(doh_json);
            }
        }else {
            Settings.DOH_JSON.put("");
        }
        OkGoHelper.setDnsList();
        // jar 闸门预置：配置解析完到调用方 loadJar 之间若有人要用 jar，
        // 先等这份占位；loadJar 开始时把结果链给它（见 loadJar），
        // 没人接时 clearLoader/下一次解析会作废它，不会泄漏白等。
        if (!JarLoader.PY_ONLY && !TextUtils.isEmpty(spider)) {
            pendingJarLoad = new CompletableFuture<>();
            pendingJarIsPreset = true;
        }
        LOG.i("echo-api-config-----------load");
        //追加的广告拦截
        if(infoJson.has("ads") && infoJson.get("ads").isJsonArray()){
            for (JsonElement host : infoJson.getAsJsonArray("ads")) {
                if (!host.isJsonPrimitive()) continue;
                if(!AdBlocker.hasHost(host.getAsString())){
                    AdBlocker.addAdHost(host.getAsString());
                }
            }
        }
    }

    private void loadDefaultConfig() {
        String defaultAds="{\"ads\": [\"mimg.0c1q0l.cn\", \"www.googletagmanager.com\", \"www.google-analytics.com\", \"mc.usihnbcq.cn\", \"mg.g1mm3d.cn\", \"mscs.svaeuzh.cn\", \"cnzz.hhttm.top\", \"tp.vinuxhome.com\", \"cnzz.mmstat.com\", \"www.baihuillq.com\", \"s23.cnzz.com\", \"z3.cnzz.com\", \"c.cnzz.com\", \"stj.v1vo.top\", \"z12.cnzz.com\", \"img.mosflower.cn\", \"tips.gamevvip.com\", \"ehwe.yhdtns.com\", \"xdn.cqqc3.com\", \"www.jixunkyy.cn\", \"sp.chemacid.cn\", \"hm.baidu.com\", \"s9.cnzz.com\", \"z6.cnzz.com\", \"um.cavuc.com\", \"mav.mavuz.com\", \"wofwk.aoidf3.com\", \"z5.cnzz.com\", \"xc.hubeijieshikj.cn\", \"tj.tianwenhu.com\", \"xg.gars57.cn\", \"k.jinxiuzhilv.com\", \"cdn.bootcss.com\", \"ppl.xunzhuo123.com\", \"xomk.jiangjunmh.top\", \"img.xunzhuo123.com\", \"z1.cnzz.com\", \"s13.cnzz.com\", \"xg.huataisangao.cn\", \"z7.cnzz.com\", \"xg.huataisangao.cn\", \"z2.cnzz.com\", \"s96.cnzz.com\", \"q11.cnzz.com\", \"thy.dacedsfa.cn\", \"xg.whsbpw.cn\", \"s19.cnzz.com\", \"z8.cnzz.com\", \"s4.cnzz.com\", \"f5w.as12df.top\", \"ae01.alicdn.com\", \"www.92424.cn\", \"k.wudejia.com\", \"vivovip.mmszxc.top\", \"qiu.xixiqiu.com\", \"cdnjs.hnfenxun.com\", \"cms.qdwght.com\"]}";
        JsonObject defaultJson=gson.fromJson(defaultAds, JsonObject.class);
        // 广告地址
        if(AdBlocker.isEmpty()){
            //默认广告拦截
            for (JsonElement host : defaultJson.getAsJsonArray("ads")) {
                AdBlocker.addAdHost(host.getAsString());
            }
        }
        LOG.i("echo-default-config-----------load");
    }
    public String getSpider() {
        return spider;
    }

    public String getDanmaku() {
        return danmaku == null ? "" : danmaku;
    }

    public Spider getCSP(SourceBean sourceBean) {
        // Relative /spider/{key}/{type} interfaces are unsupported; only
        // QuickJS (.js), Python (.py) and Java/Jar spiders are dispatched.
        if (sourceBean.getApi().startsWith("/spider/") && !sourceBean.getApi().contains("://")) {
            currentPyKey = "";
            return new SpiderNull();
        }
        if (isJsApi(sourceBean.getApi())){
            currentPyKey = "";
            return jsLoader().getSpider(sourceBean.getKey(), sourceBean.getApi(), sourceBean.getExt(), sourceBean.getJar());
        }
        else if (isPyApi(sourceBean.getApi())) {
            if (com.github.catvod.crawler.pyLoader.NO_PY) {
                currentPyKey = "";
                return new SpiderNull();
            }
            currentPyKey = sourceBean.getKey();
            pyLoader().setRecentPyKey(currentPyKey);
            return pyLoader().getSpider(sourceBean.getKey(), sourceBean.getApi(), sourceBean.getExt());
        }
        else {
            currentPyKey = "";
            // 主 jar 后台加载中就等它：不等的话 getSpider 直接返回空 Spider，
            // 首页/分类会误判源挂了。站源自带 jar 的在 getSpider 里同步加载，不用等。
            if (TextUtils.isEmpty(sourceBean.getJar())) awaitPendingJar();
            return jarLoader().getSpider(sourceBean.getKey(), sourceBean.getApi(), sourceBean.getExt(), sourceBean.getJar());
        }
    }

    /** 按给定 key 顺序原地重排站点，并刷新搜索源缓存。 */
    public boolean reorderSources(List<String> orderedKeys) {
        if (orderedKeys == null || orderedKeys.isEmpty()) {
            return false;
        }
        synchronized (this) {
            if (sourceBeanList.size() <= 1) {
                return false;
            }
            // 未列出的 key（首页选择器不显示的隐藏源）保留原位置，
            // 列出的 key 按新顺序填其余位置，不把隐藏源甩到队尾。
            java.util.Set<String> listed = new java.util.HashSet<>();
            for (String key : orderedKeys) {
                if (sourceBeanList.containsKey(key)) listed.add(key);
            }
            java.util.ArrayDeque<String> queue = new java.util.ArrayDeque<>();
            for (String key : orderedKeys) {
                if (listed.contains(key) && !queue.contains(key)) queue.add(key);
            }
            LinkedHashMap<String, SourceBean> reordered = new LinkedHashMap<>(sourceBeanList.size());
            for (Map.Entry<String, SourceBean> entry : sourceBeanList.entrySet()) {
                String key = listed.contains(entry.getKey()) ? queue.poll() : entry.getKey();
                reordered.put(key, sourceBeanList.get(key));
            }
            List<String> before = new ArrayList<>(sourceBeanList.keySet());
            List<String> after = new ArrayList<>(reordered.keySet());
            if (before.equals(after)) {
                return false;
            }
            sourceBeanList.clear();
            sourceBeanList.putAll(reordered);
            searchSourceBeanList = new ArrayList<>();
            return true;
        }
    }

    /** 从当前内存站点列表移除指定 key，并刷新搜索源缓存。 */
    public boolean removeSource(String key) {
        if (key == null || key.isEmpty()) {
            return false;
        }
        synchronized (this) {
            SourceBean removed = sourceBeanList.remove(key);
            if (removed == null) {
                return false;
            }
            searchSourceBeanList = new ArrayList<>();
            // 该源的分类缓存一并清：同 key 以后换了定义不能命中旧分类。
            com.github.tvbox.osc.viewmodel.SourceViewModel.clearSortCache(key);
            if (mHomeSource != null && key.equals(mHomeSource.getKey())) {
                mHomeSource = null;
            }
            return true;
        }
    }

    /** 清空全部站点与当前首页站源（例如删除最后一个自定义站源且无其他接口时）。 */
    public void clearAllSources() {
        synchronized (this) {
            // 复用 reset：连 jar/py/js loader、首页源、默认解析、分类
            // 缓存一起清，不留“站源没了但旧 jar 还装着”的半状态。
            resetConfigData();
        }
    }


    public void searchDanmuUi(String name, String episode, boolean longClick) {
        danmuSearchExecutor.execute(() -> {
            try {
                awaitPendingJar();
                jarLoader().searchDanmuUi(name, episode, longClick);
            } catch (Throwable th) {
                LOG.e("ApiConfig searchDanmuUi error: " + th.getMessage());
                LOG.e("ApiConfig", th);
            }
        });
    }

    public boolean hasDanmuSearchUi() {
        return jarLoader().hasDanmuSearchUi();
    }

    private boolean isScriptSpiderApi(String api) {
        return isPyApi(api) || isJsApi(api);
    }

    public Object[] proxyLocal(Map<String, String> param) {
        SourceBean source = getCurrentProxySource(param);
        String api = source.getApi();

        String siteKey = param.get("siteKey");
        String action = param.get("do");

        // 带 siteKey 的 py/js 请求按该站点自己的爬虫处理，只调一次：
        // 返回空就是这个源没处理，不再落到下面重复调同一爬虫或误试 jar。
        if (isScriptSite(source, siteKey)) {
            Object[] byKey = proxyBySiteKey(source, siteKey, param);
            return byKey != null ? byKey : proxyDirect(param);
        }

        boolean isJs = "js".equals(action);
        boolean isPy = "py".equals(action);
        boolean isApiJs = isJsApi(api);
        boolean isApiPy = isPyApi(api);

        boolean canUseType3 = !TextUtils.isEmpty(siteKey)
                && source.getType() == 3
                && !isJs
                && !isPy
                && !isApiJs
                && !isApiPy;

        if (canUseType3) {
            try {
                Spider spider = getCSP(source);

                Object[] result = spider.proxy(param);
                if (result != null) return result;

                result = jarLoader().proxyInvoke(param);
                if (result != null) return result;

                result = proxyDirect(param);
                if (result != null) return result;

                return null;
            } catch (Throwable th) {
                LOG.e("echo-proxy siteKey error: " + th.getMessage());
                return null;
            }
        }

        if (isJs) {
            return jsLoader().proxyInvoke(param);
        }

        if (isPy) {
            return pyLoader().proxyInvoke(param, getCurrentPyKey());
        }

        if (isApiPy) {
            return pyLoader().proxyInvoke(param, getCurrentPyKey());
        }

        awaitPendingJar();
        return jarLoader().proxyInvoke(param);
    }

    /** siteKey 对应的站源是不是 py/js 脚本源（type3 才算，直连地址里带 .py 不算）。 */
    private boolean isScriptSite(SourceBean source, String siteKey) {
        return source != null && !TextUtils.isEmpty(siteKey)
                && siteKey.equals(source.getKey())
                && source.getType() == 3
                && isScriptSpiderApi(source.getApi() == null ? "" : source.getApi());
    }

    private Object[] proxyBySiteKey(SourceBean source, String siteKey, Map<String, String> param) {
        String api = source.getApi() == null ? "" : source.getApi();
        String ext = source.getExt();
        String jar = source.getJar();
        try {
            if (isPyApi(api)) {
                pyLoader().setRecentPyKey(siteKey);
                pyLoader().getSpider(siteKey, api, ext);
                return pyLoader().proxyInvoke(param, siteKey);
            }
            jsLoader().getSpider(siteKey, api, ext, jar);
            return jsLoader().proxyInvoke(param);
        } catch (Throwable th) {
            LOG.e("echo-proxy siteKey spider: " + th.getMessage());
        }
        return null;
    }

    private Object[] proxyDirect(Map<String, String> param) {
        try {
            String url = param.get("url");
            if (TextUtils.isEmpty(url)) return null;
            url = URLDecoder.decode(url, "UTF-8");
            if (!url.startsWith("http://") && !url.startsWith("https://")) return null;
            if (!DefaultConfig.isVideoFormat(url)) return null;
            if (url.contains(".m3u8")) {
                param.put("url", url);
                param.put("go", "live");
                param.put("type", "m3u8");
                return Proxy.itv(param);
            }
            return null;
        } catch (Throwable th) {
            LOG.e("echo-proxy direct fallback error: " + th.getMessage());
            return null;
        }
    }

    private SourceBean getCurrentProxySource(Map<String, String> param) {
        String siteKey = param.get("siteKey");
        if (TextUtils.isEmpty(siteKey)) {
            siteKey = currentPlaySourceKey;
            if (!TextUtils.isEmpty(siteKey)) param.put("siteKey", siteKey);
        }
        SourceBean sourceBean = TextUtils.isEmpty(siteKey) ? null : getSource(siteKey);
        return sourceBean == null ? ApiConfig.get().getHomeSourceBean() : sourceBean;
    }

    public void setCurrentPlaySourceKey(String sourceKey) {
        currentPlaySourceKey = sourceKey == null ? "" : sourceKey;
    }

    private String getCurrentPyKey() {
        SourceBean sourceBean = getCurrentProxySource(new HashMap<String, String>());
        if (sourceBean.getApi().contains(".py")) {
            if (!sourceBean.getKey().equals(currentPyKey)) {
                currentPyKey = sourceBean.getKey();
                pyLoader().getSpider(currentPyKey, sourceBean.getApi(), sourceBean.getExt());
                pyLoader().setRecentPyKey(currentPyKey);
            }
            return currentPyKey;
        }
        return currentPyKey;
    }

    public JSONObject jsonExt(String key, LinkedHashMap<String, String> jxs, String url) {
        awaitPendingJar();
        return jarLoader().jsonExt(key, jxs, url);
    }

    public JSONObject jsonExtMix(String flag, String key, String name, LinkedHashMap<String, HashMap<String, String>> jxs, String url) {
        awaitPendingJar();
        return jarLoader().jsonExtMix(flag, key, name, jxs, url);
    }

    public interface LoadConfigCallback {
        void success();

        void error(String msg);
        void notice(String msg);
    }

    public interface FastParseCallback {
        void success(boolean parse, String url, Map<String, String> header);

        void fail(int code, String msg);
    }

    public SourceBean getSource(String key) {
        if (!sourceBeanList.containsKey(key)) {
            if ("push_agent".equals(key) || "push_fallback".equals(key)) {
                SourceBean sourceBean = new SourceBean();
                sourceBean.setKey(key);
                sourceBean.setName("push_fallback".equals(key) ? "直接播放 / 网页嗅探" : "推送");
                sourceBean.setType(-1);
                sourceBean.setPlayerType(-1);
                return sourceBean;
            }
            return null;
        }
        return sourceBeanList.get(key);
    }

    /** 保留配置顺序，隐藏站点也可能是接口专门提供的推送解析器。 */
    public List<SourceBean> getPushSourceBeanList() {
        List<SourceBean> sources = new ArrayList<>();
        for (SourceBean source : sourceBeanList.values()) {
            if (source.isPush()) sources.add(source);
        }
        return sources;
    }

    public SourceBean getPushSourceBean() {
        SourceBean legacy = sourceBeanList.get("push_agent");
        if (legacy != null) return legacy;
        List<SourceBean> sources = getPushSourceBeanList();
        return sources.isEmpty() ? getSource("push_agent") : sources.get(0);
    }

    public void setSourceBean(SourceBean sourceBean) {
        this.mHomeSource = sourceBean;
        Prefs.put(PrefsConfig.HOME_API, sourceBean.getKey());
        String config = Prefs.get(PrefsConfig.API_URL, "");
        if (config != null && !config.isEmpty()) {
            Prefs.put(PrefsConfig.apiHome(MD5.string2MD5(config)), sourceBean.getKey());
        }
    }

    public void setDefaultParse(ParseBean parseBean) {
        if (this.mDefaultParse != null)
            this.mDefaultParse.setDefault(false);
        this.mDefaultParse = parseBean;
        Prefs.put(PrefsConfig.DEFAULT_PARSE, parseBean.getName());
        parseBean.setDefault(true);
    }

    public ParseBean getDefaultParse() {
        return mDefaultParse;
    }

    public List<SourceBean> getSourceBeanList() {
        return copySources();
    }
    public List<SourceBean> getSwitchSourceBeanList() {
        return copySources();
    }

    /**
     * 配置可能正在后台线程解析（冷启动读缓存），界面线程这时来拷贝
     * 会撞上 ConcurrentModificationException：撞上就重拷，几次都不行先给空表，解析完界面会再取。
     */
    private List<SourceBean> copySources() {
        for (int attempt = 0; attempt < 4; attempt++) {
            try {
                return new ArrayList<>(sourceBeanList.values());
            } catch (java.util.ConcurrentModificationException | ArrayIndexOutOfBoundsException | NullPointerException ignored) {
                Thread.yield();
            }
        }
        return new ArrayList<>();
    }

    private List<SourceBean> searchSourceBeanList;
    public List<SourceBean> getSearchSourceBeanList() {
        if(searchSourceBeanList.isEmpty()){
            LOG.i("echo-第一次getSearchSourceBeanList");
            ArrayList<SourceBean> searchable = new ArrayList<>();
            // 配置可能正在后台解析：走 copySources 的防撞拷贝，不直接
            // 迭代正在被改的表；返回副本，调用方改表不污染缓存。
            for (SourceBean bean : copySources()) {
                if (bean.isSearchable()) {
                    searchable.add(bean);
                }
            }
            searchSourceBeanList = searchable;
        }
        return new ArrayList<>(searchSourceBeanList);
    }

    public List<ParseBean> getParseBeanList() {
        return parseBeanList;
    }

    public List<String> getVipParseFlags() {
        return vipParseFlags;
    }

    public SourceBean getHomeSourceBean() {
        return mHomeSource == null ? emptyHome : mHomeSource;
    }

    String clanToAddress(String lanLink) {
        if (lanLink.startsWith("clan://localhost/")) {
            return lanLink.replace("clan://localhost/", ControlManager.get().getAddress(true) + "file/");
        } else {
            String link = lanLink.substring(7);
            int end = link.indexOf('/');
            // clan://host 没有路径段：原样返回让拉取失败报错，
            // 不在配置加载入口抛 StringIndexOutOfBounds 闪退。
            if (end < 0) return lanLink;
            return "http://" + link.substring(0, end) + "/file/" + link.substring(end + 1);
        }
    }

    String clanContentFix(String lanLink, String content) {
        int fileAt = lanLink.indexOf("/file/");
        if (fileAt < 0) return content;
        String fix = lanLink.substring(0, fileAt + 6);
        return content.replace("clan://localhost/", fix).replace("file://", fix);
    }

    String fixContentPath(String url, String content) {
        if (content.contains("\"./") || content.contains("\"../")) {
            url=url.replace("file://","clan://localhost/");
            if(!url.startsWith("http") && !url.startsWith("clan://")){
                url = "http://" + url;
            }
            if(url.startsWith("clan://"))url=clanToAddress(url);
            content = content.replace("../", MediaUriResolver.resolve(url, "../"));
            content = content.replace("./", MediaUriResolver.resolve(url, "./"));
        }
        return content;
    }

    public Map<String,String> getMyHost() {
        return myHosts;
    }

    private void loadProxyRules(JsonObject infoJson) {
        if (!infoJson.has("proxy")) {
            OkGoHelper.setProxyList(null);
            return;
        }
        try {
            OkGoHelper.setProxyList(ProxyRule.arrayFrom(infoJson.get("proxy")));
        } catch (Throwable th) {
            LOG.e("ApiConfig", th);
            OkGoHelper.setProxyList(null);
        }
    }

    public void clearJarLoader()
    {
        if (jarLoader != null) jarLoader.clear();
    }

    private void addSuperParse()
    {
        ParseBean superPb = new ParseBean();
        superPb.setName("超级解析");
        superPb.setUrl("SuperParse");
        superPb.setExt("");
        superPb.setType(4);
        parseBeanList.add(0, superPb);
    }

    public void clearLoader(){
        // 配置重解析会清掉已装的 jar：在途的旧加载一并作废并放行闸门，
        // 新配置的 jar 由随后 loadJar 重新装。Python 运行时本身不清，
        // 预热成果保留，只清 spider 实例。
        jarGeneration.incrementAndGet();
        CompletableFuture<Boolean> pending = pendingJarLoad;
        pendingJarLoad = null;
        pendingJarIsPreset = false;
        if (pending != null) pending.complete(false);
        if (jarLoader != null) jarLoader.clear();
        if (pyLoader != null) pyLoader.clear();
        if (jsLoader != null) jsLoader.clear();
    }

    public void clearSpiderCache() {
        currentPyKey = "";
        clearLoader();
    }
}
