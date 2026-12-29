package com.github.tvbox.osc.viewmodel;

import android.text.TextUtils;

import android.util.Base64;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.github.catvod.net.OkHttp;
import com.github.catvod.crawler.Spider;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.base.App;
import com.github.tvbox.osc.bean.AbsJson;
import com.github.tvbox.osc.bean.AbsSortJson;
import com.github.tvbox.osc.bean.AbsSortXml;
import com.github.tvbox.osc.bean.AbsXml;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.bean.MovieSort;
import com.github.tvbox.osc.bean.SourceBean;
import com.github.tvbox.osc.event.RefreshEvent;
import com.github.tvbox.osc.player.thirdparty.RemoteTVBox;
import com.github.tvbox.osc.util.DefaultConfig;
import com.github.tvbox.osc.util.FileUtils;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.MD5;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.github.tvbox.osc.util.OkGoHelper;
import com.orhanobut.hawk.Hawk;
import com.thoughtworks.xstream.XStream;
import com.thoughtworks.xstream.io.xml.DomDriver;

import org.greenrobot.eventbus.EventBus;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;


import java.io.IOException;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.Call;

/**
 * @author pj567
 * @date :2020/12/18
 * @description:
 */
public class SourceViewModel extends ViewModel {
    private static final String PUSH_AGENT = "push_agent";
    private static final String PUSH_FALLBACK = "push_fallback";
    private static final String PUSH_HEADERS_MARKER = "@Headers=";
    private static final String PUSH_DIRECT_FLAG = "直连";
    private static final String PUSH_SNIFF_FLAG = "嗅探";

    public MutableLiveData<AbsSortXml> sortResult;
    public MutableLiveData<AbsXml> listResult;
    public MutableLiveData<AbsXml> searchResult;
    public MutableLiveData<AbsXml> quickSearchResult;
    public MutableLiveData<AbsXml> detailFallbackSearchResult;
    public MutableLiveData<AbsXml> detailResult;
    public MutableLiveData<JSONObject> actionResult;
    public MutableLiveData<JSONObject> playResult;
    public Gson gson;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicInteger playRequestSeq = new AtomicInteger();
    private boolean resolvePushDetails = true;

    /** 移动端在选中 push:// 集时跳转详情，避免混合线路被整体改成推送源。 */
    public void setResolvePushDetails(boolean resolve) {
        resolvePushDetails = resolve;
    }

    public SourceViewModel() {
        sortResult = new MutableLiveData<>();
        listResult = new MutableLiveData<>();
        searchResult = new MutableLiveData<>();
        quickSearchResult = new MutableLiveData<>();
        detailFallbackSearchResult = new MutableLiveData<>();
        detailResult = new MutableLiveData<>();
        actionResult = new MutableLiveData<>();
        playResult = new MutableLiveData<>();
        gson=new Gson();
    }

    private static String sourceName(SourceBean sourceBean) {
        return sourceBean == null ? "null" : sourceBean.getName();
    }

    private static void trace(String flow, SourceBean sourceBean, String phase, String detail) {
        LOG.trace(flow, sourceBean == null ? null : sourceBean.getKey(), sourceName(sourceBean), phase, detail);
    }

    private static String safe(String value) {
        return value == null ? "null" : value;
    }

    private static String summarizeSort(AbsSortXml data) {
        if (data == null) return "result=null";
        StringBuilder out = new StringBuilder();
        int classCount = data.classes == null || data.classes.sortList == null ? 0 : data.classes.sortList.size();
        int listCount = data.list == null || data.list.videoList == null ? 0 : data.list.videoList.size();
        int homeCount = data.videoList == null ? 0 : data.videoList.size();
        out.append("classes=").append(classCount).append(" list=").append(listCount).append(" home=").append(homeCount);
        if (data.classes != null && data.classes.sortList != null) {
            for (MovieSort.SortData item : data.classes.sortList) {
                out.append(" | class{id=").append(safe(item.id)).append(",name=").append(safe(item.name))
                        .append(",style=").append(safe(item.style)).append(",flag=").append(safe(item.flag)).append("}");
            }
        }
        appendVideoSummary(out, data.videoList != null ? data.videoList : (data.list == null ? null : data.list.videoList));
        return out.toString();
    }

    private static String summarizeXml(AbsXml data) {
        if (data == null) return "result=null";
        int count = data.movie == null || data.movie.videoList == null ? 0 : data.movie.videoList.size();
        StringBuilder out = new StringBuilder("videos=").append(count).append(" msg=").append(safe(data.msg));
        appendVideoSummary(out, data.movie == null ? null : data.movie.videoList);
        return out.toString();
    }

    private static void appendVideoSummary(StringBuilder out, List<Movie.Video> videos) {
        if (videos == null) return;
        int limit = Math.min(videos.size(), 30);
        for (int i = 0; i < limit; i++) {
            Movie.Video item = videos.get(i);
            if (item == null) continue;
            out.append(" | vod{id=").append(safe(item.id)).append(",name=").append(safe(item.name))
                    .append(",remarks=").append(safe(item.note)).append(",state=").append(safe(item.state))
                    .append(",tag=").append(safe(item.tag)).append(",yearText=").append(safe(item.yearText)).append(",year=").append(item.year)
                    .append(",style=").append(safe(item.style)).append("}");
        }
        if (videos.size() > limit) out.append(" | ...").append(videos.size() - limit).append(" more");
    }

    // ---- 源请求调度（深层优化三批）----
    // 此前所有 spider 请求挤一条全局单线程：一个慢源的搜索/分类能把详情、
    // 播放堵在后面几十秒；搜索又是同步调用，完全绕过这条队列、和同源的
    // 详情并发跑同一 spider 实例。现改按源队列调度：
    //   同源串行（同一 spider 实例不并发，状态不打架）、跨源并行（8 工人）；
    //   详情/播放/动作 HIGH 优先于首页/分类 NORMAL，搜索 LOW 最后；
    //   LOW 最多占 6 个工人、非 HIGH 最多占 7 个，永远给详情/播放留位，
    //   搜索再多也不会把起播堵死（已在跑的任务不抢占，只排队序）。
    // 搜索的同步调用也进同一调度（调用方等 Future），同源搜索与详情不再并发。
    private static final int PRIORITY_HIGH = 0;
    private static final int PRIORITY_NORMAL = 1;
    private static final int PRIORITY_LOW = 2;
    private static final SourceScheduler SOURCE_SCHEDULER = new SourceScheduler();

    /**
     * 兼容旧入口（jar 源可能引用）：无源键的普通任务走同一调度。
     * getFixUrl 的 extend 拉取也走这里（NORMAL、无串行约束），不占源队列。
     */
    public static final ExecutorService spThreadPool = new java.util.concurrent.AbstractExecutorService() {
        @Override
        public void execute(@NonNull Runnable command) {
            SOURCE_SCHEDULER.submit(null, PRIORITY_NORMAL, command);
        }

        @Override
        public void shutdown() {
        }

        @Override
        @NonNull
        public List<Runnable> shutdownNow() {
            return new ArrayList<>();
        }

        @Override
        public boolean isShutdown() {
            return false;
        }

        @Override
        public boolean isTerminated() {
            return false;
        }

        @Override
        public boolean awaitTermination(long timeout, @NonNull TimeUnit unit) {
            return false;
        }
    };

    // type4 接口源的 extend 预处理（拉 extend 后异步发 HTTP），不是 spider
    // 请求、不碰 spider 实例，保留独立小池，不进源队列。
    private static final ExecutorService httpPrepareThreadPool = Executors.newFixedThreadPool(3);
    private final Map<String, Future<?>> sortTasks = new ConcurrentHashMap<>();
    private final Map<String, Future<?>> listTasks = new ConcurrentHashMap<>();

    private static final class SourceScheduler {
        private static final int WORKERS = 8;
        private static final int LOW_CAP = 6;
        private static final int NON_HIGH_CAP = 7;

        private final Object lock = new Object();
        private final ArrayList<Task> queue = new ArrayList<>();
        private final java.util.HashSet<String> runningKeys = new java.util.HashSet<>();
        private final ThreadLocal<String> currentKey = new ThreadLocal<>();
        private int workers;
        private int running;
        private int runningLow;
        private int runningNormal;
        private long sequence;

        Future<?> submit(String sourceKey, int priority, Runnable body) {
            Task task;
            synchronized (lock) {
                task = new Task(sourceKey, priority, sequence++, body);
                // 按 (优先级, 入队序) 插入，同优先级先来先跑
                int index = queue.size();
                while (index > 0) {
                    Task other = queue.get(index - 1);
                    if (other.priority < priority
                            || (other.priority == priority && other.sequence < task.sequence)) break;
                    index--;
                }
                queue.add(index, task);
                if (workers < WORKERS && workers < running + queue.size()) {
                    workers++;
                    Thread worker = new Thread(this::workerLoop, "source-scheduler-" + workers);
                    worker.setDaemon(true);
                    worker.start();
                }
                lock.notifyAll();
            }
            return task;
        }

        /** 当前线程是否正以该源键在调度器里跑（同步搜索重入时直接内联，防自堵）。 */
        boolean isCurrentKey(String sourceKey) {
            return sourceKey != null && sourceKey.equals(currentKey.get());
        }

        private void workerLoop() {
            while (true) {
                Task task;
                synchronized (lock) {
                    while (true) {
                        task = pickLocked();
                        if (task != null) break;
                        try {
                            lock.wait();
                        } catch (InterruptedException ignored) {
                            // 取消任务时 interrupt 可能打到等待中的工人，继续等即可
                        }
                    }
                    queue.remove(task);
                    task.runner = Thread.currentThread();
                    running++;
                    if (task.priority == PRIORITY_LOW) runningLow++;
                    else if (task.priority == PRIORITY_NORMAL) runningNormal++;
                    if (task.sourceKey != null) runningKeys.add(task.sourceKey);
                }
                currentKey.set(task.sourceKey);
                try {
                    task.run();
                } finally {
                    currentKey.remove();
                    // 任务可能被 cancel(true) 打断并留下中断标记，清掉免得下轮 wait 误抛
                    Thread.interrupted();
                    synchronized (lock) {
                        running--;
                        if (task.priority == PRIORITY_LOW) runningLow--;
                        else if (task.priority == PRIORITY_NORMAL) runningNormal--;
                        if (task.sourceKey != null) runningKeys.remove(task.sourceKey);
                        task.runner = null;
                        lock.notifyAll();
                    }
                }
            }
        }

        private Task pickLocked() {
            for (Task task : queue) {
                if (task.isCancelled()) continue;
                if (task.sourceKey != null && runningKeys.contains(task.sourceKey)) continue;
                if (task.priority == PRIORITY_LOW
                        && (runningLow >= LOW_CAP || runningLow + runningNormal >= NON_HIGH_CAP)) continue;
                if (task.priority == PRIORITY_NORMAL
                        && runningLow + runningNormal >= NON_HIGH_CAP) continue;
                return task;
            }
            return null;
        }

        private final class Task extends java.util.concurrent.FutureTask<Void> {
            final String sourceKey;
            final int priority;
            final long sequence;
            volatile Thread runner;

            Task(String sourceKey, int priority, long sequence, Runnable body) {
                super(body, null);
                this.sourceKey = sourceKey;
                this.priority = priority;
                this.sequence = sequence;
            }

            @Override
            public boolean cancel(boolean mayInterruptIfRunning) {
                boolean cancelled = super.cancel(mayInterruptIfRunning);
                if (cancelled) {
                    synchronized (lock) {
                        if (queue.remove(this)) {
                            lock.notifyAll();
                        } else if (mayInterruptIfRunning && runner != null) {
                            runner.interrupt();
                        }
                    }
                }
                return cancelled;
            }
        }
    }

    /**
     * 搜索同步调用进同一调度：调用方线程等结果（语义与旧同步调用一致），
     * 实际 spider 调用在调度工人上跑，同源串行、跨源并行、优先级排队。
     * 调用方被中断（暂停搜索 shutdownNow）时连带取消排队/在跑任务。
     */
    private void runSearchSync(String sourceKey, int priority, Runnable body) {
        if (SOURCE_SCHEDULER.isCurrentKey(sourceKey)) {
            body.run();
            return;
        }
        Future<?> task = SOURCE_SCHEDULER.submit(sourceKey, priority, body);
        try {
            task.get();
        } catch (InterruptedException e) {
            task.cancel(true);
            Thread.currentThread().interrupt();
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException) throw (RuntimeException) cause;
            if (cause instanceof Error) throw (Error) cause;
            LOG.e("SourceViewModel", cause);
        }
    }

    /** Cancel an in-flight homepage request when the user leaves loading or switches sites. */
    public void cancelSort(String sourceKey) {
        if (TextUtils.isEmpty(sourceKey)) return;
        OkGoHelper.cancelTag(sourceKey + "_sort");
        Future<?> task = sortTasks.remove(sourceKey);
        if (task != null) task.cancel(true);
    }

    public void cancelHomeRequests(String sourceKey) {
        cancelSort(sourceKey);
        cancelList(sourceKey);
    }

    /** Category changes must not cancel the homepage that is refreshing behind its snapshot. */
    public void cancelList(String sourceKey) {
        if (TextUtils.isEmpty(sourceKey)) return;
        OkGoHelper.cancelTag(sourceKey + "_list");
        Future<?> task = listTasks.remove(sourceKey);
        if (task != null) task.cancel(true);
    }

    //homeContent缓存，最多存储5个sourceKey的AbsSortXml对象
    private static final Map<String, AbsSortXml> sortCache = new LinkedHashMap<String, AbsSortXml>(5, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Entry<String, AbsSortXml> eldest) {
            return size() > 5;
        }
    };

    private static void cacheSort(String sourceKey, AbsSortXml sortXml) {
        if (sortXml == null || sortXml.requestFailed) return;
        // 分类拿到就算成功：py 源 homeContent 只给分类、没推荐（或 homeVideoContent 没实现
        // 导致 recommendFailed）时以前永不缓存，每次切接口都重新联网跑 homeContent，
        // 本地包有推荐却命中缓存秒回，切换刷新就只在自定义站源一侧可见。
        boolean hasClasses = sortXml.classes != null && sortXml.classes.sortList != null
                && !sortXml.classes.sortList.isEmpty();
        if (!hasClasses && !hasHomeRecVideos(sortXml)) return;
        attachSortSource(sourceKey, sortXml);
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (!shouldBypassSortCache(sourceKey, sourceBean) && !hasActionSort(sortXml)) {
            sortCache.put(sourceKey, sortXml);
        }
    }

    public static void clearSortCache(String sourceKey) {
        sortCache.remove(sourceKey);
    }

    public static void clearRuntimeCache() {
        sortCache.clear();
        extendCache.clear();
    }

    private static AbsSortXml attachSortSource(String sourceKey, AbsSortXml sortXml) {
        if (sortXml != null) {
            sortXml.sourceKey = sourceKey;
        }
        return sortXml;
    }

    private void postSortResult(String sourceKey, AbsSortXml sortXml) {
        if (sortXml == null) {
            sortXml = new AbsSortXml();
            // Keep the source-bearing result expected by observers, without
            // disguising a failed request as a successful empty home response.
            sortXml.requestFailed = true;
        }
        sortResult.postValue(attachSortSource(sourceKey, sortXml));
    }

    private static boolean hasActionSort(AbsSortXml sortXml) {
        if (sortXml == null) return false;
        if (hasActionVideo(sortXml.videoList)) return true;
        return sortXml.list != null && hasActionVideo(sortXml.list.videoList);
    }

    private static boolean hasHomeRecVideos(AbsSortXml sortXml) {
        return sortXml != null && sortXml.videoList != null && !sortXml.videoList.isEmpty();
    }

    private static boolean hasActionVideo(List<Movie.Video> videos) {
        if (videos == null) return false;
        for (Movie.Video video : videos) {
            if (video != null && video.action != null) return true;
        }
        return false;
    }

    private static boolean shouldBypassSortCache(String sourceKey, SourceBean sourceBean) {
        return isFirstSource(sourceKey) && isDoubanSource(sourceBean);
    }

    private static boolean isFirstSource(String sourceKey) {
        List<SourceBean> sources = ApiConfig.get().getSourceBeanList();
        return !sources.isEmpty() && sources.get(0) != null && sourceKey.equals(sources.get(0).getKey());
    }

    private static boolean isDoubanSource(SourceBean sourceBean) {
        if (sourceBean == null) return false;
        return containsDouban(sourceBean.getKey())
                || containsDouban(sourceBean.getName())
                || containsDouban(sourceBean.getApi())
                || containsDouban(sourceBean.getExt());
    }

    private static boolean containsDouban(String value) {
        if (TextUtils.isEmpty(value)) return false;
        String lower = value.toLowerCase();
        return lower.contains("douban") || value.contains("\u8c46\u74e3");
    }


    // homeContent
    public void getSort(final String sourceKey) {
        final long startedAt = System.currentTimeMillis();
        LOG.trace("sort", sourceKey, null, "开始", "method=homeContent sourceKey=" + sourceKey);
        if (sourceKey == null) {
            LOG.trace("sort", null, null, "结束", "reason=sourceKey-null elapsedMs=" + (System.currentTimeMillis() - startedAt));
            postSortResult(null, null);
            return;
        }

        cancelSort(sourceKey);

        // 优先检查缓存
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null) {
            LOG.i("echo--getSort-source-null--" + sourceKey);
            postSortResult(sourceKey, null);
            trace("sort", null, "结束", "reason=source-null elapsedMs=" + (System.currentTimeMillis() - startedAt));
            return;
        }
        trace("sort", sourceBean, "开始", "type=" + sourceBean.getType() + " api=" + safe(sourceBean.getApi()));
        if(sourceBean.getName().length()<=3 && sourceBean.getName().endsWith("搜")){
            postSortResult(sourceKey, null);
            return;
        }

        if (!shouldBypassSortCache(sourceKey, sourceBean)) {
            AbsSortXml cached = sortCache.get(sourceKey);
            if (cached != null) {
                // 无推荐的源（py 自定义站源）缓存的分类照样命中，不再每次切接口重跑 homeContent
                attachSortSource(sourceKey, cached);
                postSortResult(sourceKey, cached);
                trace("sort", sourceBean, "缓存", summarizeSort(cached) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                return;
            }
        }

        final int type = sourceBean.getType();
        if (usesSpider(sourceBean)) {
            Runnable waitResponse = new Runnable() {
                @Override
                public void run() {
                    ExecutorService executor = Executors.newSingleThreadExecutor();
                    Future<String> future = executor.submit(new Callable<String>() {
                        @Override
                        public String call() throws Exception {
                            Spider sp = ApiConfig.get().getCSP(sourceBean);
                            String json = sp.homeContent(true);
                            trace("sort", sourceBean, "原始返回 homeContent", json);
                            return json;
                        }
                    });
                    String sortJson = null;
                    try {
                        sortJson = future.get(30, TimeUnit.SECONDS);
                    } catch (TimeoutException e) {
                        LOG.i("echo--getSort-timeout--" + sourceBean.getKey());
                        LOG.e("SourceViewModel", e);
                        future.cancel(true);
                    } catch (InterruptedException e) {
                        // 取消也要回结果：等待方（HomeViewModel）靠这次回调释放
                        // 请求通道，静默不回会让它等满 30s 超时，后续分类全堵住。
                        future.cancel(true);
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException e) {
                        Throwable cause = e.getCause();
                        LOG.i("echo--getSort-error--" + sourceBean.getKey() + "--" + e.getClass().getSimpleName() + "--" + (cause != null ? cause.getClass().getSimpleName() + ":" + cause.getMessage() : e.getMessage()));
                        LOG.e("SourceViewModel", e);
                    } finally {
                        if (sortJson != null && !Thread.currentThread().isInterrupted()) {
                            final AbsSortXml sortXml = sortJson(sortResult, sortJson);
                            trace("sort", sourceBean, "解析结果", summarizeSort(sortXml) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            attachSortSource(sourceKey, sortXml);
                            if (sortXml != null && Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 1) {
                                AbsXml absXml = json(null, sortJson, sourceBean.getKey());
                                if (absXml != null && absXml.movie != null && absXml.movie.videoList != null && absXml.movie.videoList.size() > 0) {
                                    sortXml.videoList = absXml.movie.videoList;
                                    postSortResult(sourceKey, sortXml);
                                    cacheSort(sourceKey, sortXml);
                                } else {
                                    getHomeRecList(sourceBean, null, new HomeRecCallback() {
                                        @Override
                                        public void done(List<Movie.Video> videos) {
                                            sortXml.recommendFailed = videos == null;
                                            sortXml.videoList = videos;
                                            postSortResult(sourceKey, sortXml);
                                            cacheSort(sourceKey, sortXml);
                                        }
                                    });
                                }
                            } else {
                                postSortResult(sourceKey, sortXml);
                                cacheSort(sourceKey, sortXml);
                            }
                        } else {
                            trace("sort", sourceBean, "结束", "result=null elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postSortResult(sourceKey, null);
                        }
                        try {
                            executor.shutdownNow();
                        } catch (Throwable th) {
                            LOG.e("SourceViewModel", th);
                        }
                    }
                }
            };
            Future<?> task = SOURCE_SCHEDULER.submit(sourceKey, PRIORITY_NORMAL, waitResponse);
            sortTasks.put(sourceKey, task);
        } else if (type == 0 || type == 1) {
            OkGoHelper.get(sourceBean.getApi())
                    .tag(sourceBean.getKey() + "_sort")
                    .execute(new OkGoHelper.StringCallback() {

                        @Override
                        public void onSuccess(String body) {
                            AbsSortXml sortXml = null;
                            if (type == 0) {
                                String xml = body;
                                trace("sort", sourceBean, "原始返回 homeContent", xml);
                                sortXml = sortXml(sortResult, xml);
                            } else if (type == 1) {
                                String json = body;
                                trace("sort", sourceBean, "原始返回 homeContent", json);
                                sortXml = sortJson(sortResult, json);
                            }
                            trace("sort", sourceBean, "解析结果", summarizeSort(sortXml) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            attachSortSource(sourceKey, sortXml);
                            if (sortXml != null && Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 1 && sortXml.list != null && sortXml.list.videoList != null && sortXml.list.videoList.size() > 0) {
                                ArrayList<String> ids = new ArrayList<>();
                                for (Movie.Video vod : sortXml.list.videoList) {
                                    ids.add(vod.id);
                                }
                                final AbsSortXml finalSortXml = sortXml;
                                getHomeRecList(sourceBean, ids, new HomeRecCallback() {
                                    @Override
                                    public void done(List<Movie.Video> videos) {
                                        finalSortXml.recommendFailed = videos == null;
                                        finalSortXml.videoList = videos;
                                        postSortResult(sourceKey, finalSortXml);
                                        cacheSort(sourceKey, finalSortXml);
                                    }
                                });
                            } else {
                                postSortResult(sourceKey, sortXml);
                                cacheSort(sourceKey, sortXml);
                            }
                        }

                        @Override
                        public void onError(int code) {
                            trace("sort", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postSortResult(sourceKey, null);
                        }
                    });
        }else if (type == 4) {
            String extend=sourceBean.getExt();
            extend=getFixUrl(extend);
            if(URLEncoder.encode(extend).length()<1000){
                OkGoHelper.GetRequest request = OkGoHelper.get(sourceBean.getApi())
                        .tag(sourceBean.getKey() + "_sort")
                        .params("filter", "true");
                // 当 extend 不为空且非空字符串时添加参数
                if (extend != null && !extend.isEmpty()) {
                    request.params("extend", extend);
                }
                request.execute(new OkGoHelper.StringCallback() {

                            @Override
                            public void onSuccess(String body) {
                                String sortJson  = body;
                                trace("sort", sourceBean, "原始返回 homeContent", sortJson);
                                if (sortJson != null) {
                                    final AbsSortXml sortXml = sortJson(sortResult, sortJson);
                                    trace("sort", sourceBean, "解析结果", summarizeSort(sortXml) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                                    attachSortSource(sourceKey, sortXml);
                                    if (sortXml != null && Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 1) {
                                        AbsXml absXml = json(null, sortJson, sourceBean.getKey());
                                        if (absXml != null && absXml.movie != null && absXml.movie.videoList != null && absXml.movie.videoList.size() > 0) {
                                            sortXml.videoList = absXml.movie.videoList;
                                        }
                                    }
                                    // Type 4 has no separate homeVideoContent endpoint here.
                                    // An empty recommendation list in its home response is valid.
                                    postSortResult(sourceKey, sortXml);
                                    cacheSort(sourceKey, sortXml);
                                } else {
                                    postSortResult(sourceKey, null);
                                }
                            }

                            @Override
                            public void onError(int code) {
                                trace("sort", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                                postSortResult(sourceKey, null);
                            }
                        });
            }else {
                try {
                    Map<String, String> params = new HashMap<>();
                    params.put("filter","true");
                    if (extend != null && !extend.isEmpty()) {
                        params.put("extend",extend);
                    }
                    RemoteTVBox.post(sourceBean.getApi(), params, new okhttp3.Callback() {
                        @Override
                        public void onFailure(@NonNull Call call, IOException e) {
                            postSortResult(sourceKey, null);
                        }

                        @Override
                        public void onResponse(@NonNull Call call, @NonNull okhttp3.Response response) throws IOException {
                            okhttp3.ResponseBody body = response.body();
                            assert body != null;
                            String sortJson = body.string();
                            final AbsSortXml sortXml = sortJson(sortResult, sortJson);
                            attachSortSource(sourceKey, sortXml);
                            if (sortXml != null && Hawk.get(HawkConfig.HOME_REC, HawkConfig.DEFAULT_HOME_REC) == 1) {
                                AbsXml absXml = json(null, sortJson, sourceBean.getKey());
                                if (absXml != null && absXml.movie != null && absXml.movie.videoList != null && absXml.movie.videoList.size() > 0) {
                                    sortXml.videoList = absXml.movie.videoList;
                                }
                            }
                            postSortResult(sourceKey, sortXml);
                            cacheSort(sourceKey, sortXml);
                        }
                    });
                } catch (Exception ignored) {
                    postSortResult(sourceKey, null);
                }
            }
        } else {
            postSortResult(sourceKey, null);
        }
    }
    // categoryContent
    public void getList(MovieSort.SortData sortData, int page) {
        final long startedAt = System.currentTimeMillis();
        if (sortData == null) {
            LOG.i("echo-getList-sortData-null");
            listResult.postValue(null);
            return;
        }
        SourceBean homeSourceBean = ApiConfig.get().getHomeSourceBean();
        if (homeSourceBean != null) {
            cancelList(homeSourceBean.getKey());
        }
        trace("list", homeSourceBean, "开始", "method=categoryContent id=" + safe(sortData.id) + " page=" + page + " filters=" + sortData.filterSelect);
        int type = homeSourceBean.getType();
        if (usesSpider(homeSourceBean)) {
            Future<?> task = SOURCE_SCHEDULER.submit(homeSourceBean.getKey(), PRIORITY_NORMAL, new Runnable() {
                @Override
                public void run() {
                    ExecutorService executor = Executors.newSingleThreadExecutor();
                    Future<String> future = executor.submit(new Callable<String>() {
                        @Override
                        public String call() throws Exception {
                            Spider sp = ApiConfig.get().getCSP(homeSourceBean);
                            return sp.categoryContent(sortData.id, page + "", true, sortData.filterSelect);
                        }
                    });
                    String json = null;
                    try {
                        json = future.get(homeSourceBean.getPlayTimeoutSeconds(), TimeUnit.SECONDS);
//                        LOG.i("echo-categoryContent:"+json);
                    } catch (TimeoutException e) {
                        LOG.i("echo--getList-timeout--" + homeSourceBean.getKey());
                        LOG.e("SourceViewModel", e);
                        future.cancel(true);
                    } catch (InterruptedException e) {
                        // 同 getSort：取消必须回 null 释放 HomeViewModel 的
                        // listMutex，否则切分类后新分类排队等满 30s 才发出
                        // （日志：beeg 分类取消后 av01 分类请求迟迟不发出）。
                        future.cancel(true);
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException e) {
                        Throwable cause = e.getCause();
                        LOG.i("echo--getList-error--" + homeSourceBean.getKey() + "--" + e.getClass().getSimpleName() + "--" + (cause != null ? cause.getClass().getSimpleName() + ":" + cause.getMessage() : e.getMessage()));
                        LOG.e("SourceViewModel", e);
                    } finally {
                        executor.shutdownNow();
                        if (json != null && !Thread.currentThread().isInterrupted()) {
                            trace("list", homeSourceBean, "原始返回 categoryContent", json);
                            json(listResult, json,homeSourceBean.getKey());
                            trace("list", homeSourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } else {
                            listResult.postValue(null);
                        }
                    }
                }
            });
            listTasks.put(homeSourceBean.getKey(), task);
        } else if (type == 0 || type == 1) {
            OkGoHelper.get(homeSourceBean.getApi())
                    .tag(homeSourceBean.getKey() + "_list")
                    .params("ac", type == 0 ? "videolist" : "detail")
                    .params("t", sortData.id)
                    .params("pg", page)
                    .params(sortData.filterSelect)
                    .params("f", (sortData.filterSelect == null || sortData.filterSelect.size() <= 0) ? "" : new JSONObject(sortData.filterSelect).toString())
                    .execute(new OkGoHelper.StringCallback() {


                        @Override
                        public void onSuccess(String body) {
                            if (type == 0) {
                                String xml = body;
                                trace("list", homeSourceBean, "原始返回 categoryContent", xml);
                                xml(listResult, xml, homeSourceBean.getKey());
                            } else {
                                String json = body;
                                trace("list", homeSourceBean, "原始返回 categoryContent", json);
                                json(listResult, json, homeSourceBean.getKey());
                            }
                            trace("list", homeSourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("list", homeSourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            listResult.postValue(null);
                        }
                    });
        }else if (type == 4) {
            String ext= "";
            String extend=homeSourceBean.getExt();
            extend=getFixUrl(extend);
            if (sortData.filterSelect != null && sortData.filterSelect.size() > 0) {
                try {
                    String selectExt = new JSONObject(sortData.filterSelect).toString();
                    ext = Base64.encodeToString(selectExt.getBytes("UTF-8"), Base64.DEFAULT |  Base64.NO_WRAP);
                } catch (UnsupportedEncodingException e) {
                    LOG.e("SourceViewModel", e);
                }
            }else {
                ext = Base64.encodeToString("{}".getBytes(), Base64.DEFAULT |  Base64.NO_WRAP);
            }

            OkGoHelper.GetRequest request = OkGoHelper.get(homeSourceBean.getApi())
                    .tag(homeSourceBean.getKey() + "_list")
                    .params("ac", "detail")
                    .params("filter", "true")
                    .params("t", sortData.id)
                    .params("pg", page)
                    .params("ext", ext);
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                request.params("extend", extend);
            }
            request.execute(new OkGoHelper.StringCallback() {

                        @Override
                        public void onSuccess(String body) {
                            String json = body;
                            trace("list", homeSourceBean, "原始返回 categoryContent", json);
                            json(listResult, json, homeSourceBean.getKey());
                            trace("list", homeSourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("list", homeSourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            listResult.postValue(null);
                        }
                    });

        } else {
            listResult.postValue(null);
        }
    }

    /** Loads a folder/category for a specific source (used by inline search folders). */
    public void getList(String sourceKey, String id) {
        getList(sourceKey, id, 1, null);
    }

    /** Loads a category page of one source with extend filters (vod_content category links). */
    public void getList(String sourceKey, String id, int page, Map<String, String> filters) {
        final long startedAt = System.currentTimeMillis();
        final SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null || TextUtils.isEmpty(id)) {
            listResult.postValue(null);
            return;
        }
        final int pg = Math.max(page, 1);
        final HashMap<String, String> extendParams = filters == null ? new HashMap<>() : new HashMap<>(filters);
        final int type = sourceBean.getType();
        trace("list", sourceBean, "开始", "method=categoryContent id=" + id + " page=" + pg + " filters=" + extendParams);
        if (usesSpider(sourceBean)) {
            SOURCE_SCHEDULER.submit(sourceKey, PRIORITY_NORMAL, new Runnable() {
                @Override
                public void run() {
                    ExecutorService executor = Executors.newSingleThreadExecutor();
                    Future<String> future = executor.submit(new Callable<String>() {
                        @Override
                        public String call() throws Exception {
                            Spider sp = ApiConfig.get().getCSP(sourceBean);
                            return sp.categoryContent(id, String.valueOf(pg), true, extendParams);
                        }
                    });
                    String json = null;
                    try {
                        json = future.get(sourceBean.getPlayTimeoutSeconds(), TimeUnit.SECONDS);
                    } catch (Throwable ignored) {
                        future.cancel(true);
                    } finally {
                        executor.shutdown();
                        if (json != null) {
                            trace("list", sourceBean, "原始返回 categoryContent", json);
                            json(listResult, json, sourceBean.getKey());
                            trace("list", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } else {
                            listResult.postValue(null);
                        }
                    }
                }
            });
        } else if (type == 0 || type == 1) {
            OkGoHelper.GetRequest request = OkGoHelper.get(sourceBean.getApi())
                    .tag(sourceBean.getKey() + "_folder")
                    .params("ac", type == 0 ? "videolist" : "detail")
                    .params("t", id)
                    .params("pg", pg)
                    .params(extendParams);
            if (!extendParams.isEmpty()) {
                request.params("f", new JSONObject(extendParams).toString());
            }
            request.execute(new OkGoHelper.StringCallback() {

                @Override
                public void onSuccess(String body) {
                    trace("list", sourceBean, "原始返回 categoryContent", body);
                    if (type == 0) xml(listResult, body, sourceBean.getKey());
                    else json(listResult, body, sourceBean.getKey());
                    trace("list", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                }

                @Override
                public void onError(int code) {
                    trace("list", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                    listResult.postValue(null);
                }
            });
        } else if (type == 4) {
            String extend = getFixUrl(sourceBean.getExt());
            String ext;
            try {
                ext = Base64.encodeToString(
                        new JSONObject(extendParams).toString().getBytes("UTF-8"),
                        Base64.DEFAULT | Base64.NO_WRAP);
            } catch (UnsupportedEncodingException e) {
                ext = Base64.encodeToString("{}".getBytes(), Base64.DEFAULT | Base64.NO_WRAP);
            }
            OkGoHelper.GetRequest request = OkGoHelper.get(sourceBean.getApi())
                    .tag(sourceBean.getKey() + "_folder")
                    .params("ac", "detail")
                    .params("filter", "true")
                    .params("t", id)
                    .params("pg", pg)
                    .params("ext", ext);
            if (!TextUtils.isEmpty(extend)) request.params("extend", extend);
            request.execute(new OkGoHelper.StringCallback() {

                @Override
                public void onSuccess(String body) {
                    trace("list", sourceBean, "原始返回 categoryContent", body);
                    json(listResult, body, sourceBean.getKey());
                    trace("list", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                }

                @Override
                public void onError(int code) {
                    trace("list", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                    listResult.postValue(null);
                }
            });
        } else {
            listResult.postValue(null);
        }
    }

    interface HomeRecCallback {
        void done(List<Movie.Video> videos);
    }
//    homeVideoContent
    void getHomeRecList(SourceBean sourceBean, ArrayList<String> ids, HomeRecCallback callback) {
        int type = sourceBean.getType();
        if (usesSpider(sourceBean)) {
            Runnable waitResponse = new Runnable() {
                @Override
                public void run() {
                    ExecutorService executor = Executors.newSingleThreadExecutor();
                    Future<String> future = executor.submit(new Callable<String>() {
                        @Override
                        public String call() throws Exception {
                            Spider sp = ApiConfig.get().getCSP(sourceBean);
                            String json = sp.homeVideoContent();
                            trace("home-rec", sourceBean, "原始返回 homeVideoContent", json);
                            return json;
                        }
                    });
                    String sortJson = null;
                    try {
                        sortJson = future.get(20, TimeUnit.SECONDS);
                    } catch (TimeoutException e) {
                        LOG.e("SourceViewModel", e);
                        future.cancel(true);
                    } catch (InterruptedException | ExecutionException e) {
                        LOG.e("SourceViewModel", e);
                    } finally {
                        if (sortJson != null) {
                            AbsXml absXml = json(null, sortJson, sourceBean.getKey());
                            trace("home-rec", sourceBean, "解析结果", summarizeXml(absXml));
                            if (absXml != null && absXml.movie != null && absXml.movie.videoList != null) {
                                callback.done(absXml.movie.videoList);
                            } else {
                                callback.done(null);
                            }
                        } else {
                            callback.done(null);
                        }
                        try {
                            executor.shutdown();
                        } catch (Throwable th) {
                            LOG.e("SourceViewModel", th);
                        }
                    }
                }
            };
            SOURCE_SCHEDULER.submit(sourceBean.getKey(), PRIORITY_NORMAL, waitResponse);
        } else if (type == 0 || type == 1) {
            OkGoHelper.get(sourceBean.getApi())
                    .tag("detail")
                    .params("ac", sourceBean.getType() == 0 ? "videolist" : "detail")
                    .params("ids", TextUtils.join(",", ids))
                    .execute(new OkGoHelper.StringCallback() {


                        @Override
                        public void onSuccess(String body) {
                            AbsXml absXml;
                            if (sourceBean.getType() == 0) {
                                String xml = body;
                                trace("home-rec", sourceBean, "原始返回 homeVideoContent", xml);
                                absXml = xml(null, xml, sourceBean.getKey());
                            } else {
                                String json = body;
                                trace("home-rec", sourceBean, "原始返回 homeVideoContent", json);
                                absXml = json(null, json, sourceBean.getKey());
                            }
                            trace("home-rec", sourceBean, "解析结果", summarizeXml(absXml));
                            if (absXml != null && absXml.movie != null && absXml.movie.videoList != null) {
                                callback.done(absXml.movie.videoList);
                            } else {
                                callback.done(null);
                            }
                        }

                        @Override
                        public void onError(int code) {
                            callback.done(null);
                        }
                    });
        } else {
            callback.done(null);
        }
    }
    // detailContent
    public void getDetail(String sourceKey, String urlid) {
        getDetail(sourceKey, urlid, false);
    }

    public void getDetail(String sourceKey, String urlid, boolean fallback) {
        final long startedAt = System.currentTimeMillis();
        LOG.trace("detail", sourceKey, null, "开始", "method=detailContent id=" + safe(urlid) + " fallback=" + fallback);
        if (TextUtils.isEmpty(urlid)) {
            postDetailError(sourceKey, "推送或详情地址为空");
            return;
        }
        if (urlid.startsWith("push://")) {
            try {
                urlid = decodePushUrl(urlid);
            } catch (Exception e) {
                postDetailError(sourceKey, "推送地址编码无效");
                return;
            }
            SourceBean requested = ApiConfig.get().getSource(sourceKey);
            if (isCastPushUrl(urlid)) sourceKey = PUSH_FALLBACK;
            else if (!PUSH_FALLBACK.equals(sourceKey) && (requested == null || !requested.isPush())) {
                sourceKey = ApiConfig.get().getPushSourceBean().getKey();
            }
        } else if (PUSH_AGENT.equals(sourceKey) && isCastPushUrl(urlid)) {
            sourceKey = PUSH_FALLBACK;
        }
        String id = urlid;

        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null || TextUtils.isEmpty(id)) {
            postDetailError(sourceKey, sourceBean == null ? "推送站点已失效，请检查接口配置后重试" : "推送地址为空");
            return;
        }
        if (isPushFallback(sourceKey, sourceBean)) {
            trace("detail", sourceBean, "结束", "push-fallback elapsedMs=" + (System.currentTimeMillis() - startedAt));
            AbsXml data = createPushDetail(urlid, PUSH_FALLBACK);
            data.sourceKey = sourceKey;
            detailResult.postValue(data);
            return;
        }
        trace("detail", sourceBean, "开始", "type=" + sourceBean.getType() + " id=" + safe(id));
        int type = sourceBean.getType();
        if (usesSpider(sourceBean)) {
            SOURCE_SCHEDULER.submit(sourceBean.getKey(), PRIORITY_HIGH, new Runnable() {
                @Override
                public void run() {
                    ExecutorService executor = Executors.newSingleThreadExecutor();
                    Future<String> future = executor.submit(new Callable<String>() {
                        @Override
                        public String call() {
                            Spider sp = ApiConfig.get().getCSP(sourceBean);
                            List<String> ids = new ArrayList<>();
                            ids.add(id);
                            try {
                                trace("detail", sourceBean, "请求 detailContent", "ids=" + id);
                                return sp.detailContent(ids);
                            } catch (Exception e) {
                                LOG.i("echo--getDetail--error: " + e.getMessage());
                                return "";
                            }
                        }
                    });

                    String json = null;
                    try {
                        // 移动端详情等待 30 秒，预留自动回退和回传时间。
                        int timeoutSeconds = fallback ? 6 : (!resolvePushDetails && sourceBean.isPush() ? 25 : 30);
                        json = future.get(timeoutSeconds, TimeUnit.SECONDS);
                        trace("detail", sourceBean, "原始返回 detailContent", json);
                    } catch (TimeoutException e) {
                        LOG.i("echo--getDetail--timeout");
                        future.cancel(true);
                    } catch (Exception e) {
                        LOG.i("echo--getDetail--error: " + e.getMessage());
                    } finally {
                        postDetailResponse(json, sourceBean, id, false);
                        executor.shutdown();
                    }
                }
            });
        } else if (type == 0 || type == 1|| type == 4) {
            String extend=sourceBean.getExt();
            extend=fallback ? getFixUrl(extend, 6) : getFixUrl(extend);

            OkGoHelper.GetRequest request = OkGoHelper.get(sourceBean.getApi())
                    .tag("detail")
                    .params("ac", type == 0 ? "videolist" : "detail")
                    .params("ids", id);
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                request.params("extend", extend);
            }
            request.execute(new OkGoHelper.StringCallback() {


                        @Override
                        public void onSuccess(String body) {
                            if (type == 0) {
                                String xml = body;
                                trace("detail", sourceBean, "原始返回 detailContent", xml);
                                postDetailResponse(xml, sourceBean, id, true);
                            } else {
                                String json = body;
                                trace("detail", sourceBean, "原始返回 detailContent", json);
                                postDetailResponse(json, sourceBean, id, false);
                            }
                            trace("detail", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("detail", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postDetailResponse("", sourceBean, id, false);
                        }
                    });
        } else {
            AbsXml data = new AbsXml();
            data.sourceKey = sourceKey;
            detailResult.postValue(data);
        }
    }

    private void postDetailError(String sourceKey, String message) {
        AbsXml data = new AbsXml();
        data.sourceKey = sourceKey;
        data.msg = message;
        detailResult.postValue(data);
    }

    private void postDetailResponse(String text, SourceBean source, String id, boolean xmlFormat) {
        AbsXml data = xmlFormat ? xml(null, text, source.getKey()) : json(null, text, source.getKey());
        if (!hasPlayableDetail(data) && source.isPush() && containsHttpPushUrl(id)) {
            data = createPushDetail(id, PUSH_FALLBACK);
            // 用外层 key 过滤过期回包，实际播放源由 Video.sourceKey 携带。
            data.sourceKey = source.getKey();
        }
        if (data == null) {
            data = new AbsXml();
            data.sourceKey = source.getKey();
        }
        if (source.isPush() && data.movie != null && data.movie.videoList != null && !data.movie.videoList.isEmpty()) {
            data.movie.videoList.get(0).id = id;
        }
        AbsXml resolved = data;
        SOURCE_SCHEDULER.submit(source.getKey(), PRIORITY_HIGH,
                () -> detailResult.postValue(resolvePushDetails ? checkPush(resolved) : resolved));
    }

    private String decodePushUrl(String value) throws Exception {
        String payload = value.substring(7);
        if (payload.startsWith("b64:")) {
            String encoded = payload.substring(4).replace('-', '+').replace('_', '/');
            return new String(Base64.decode(encoded, Base64.DEFAULT | Base64.NO_WRAP), "UTF-8");
        }
        // 未转义的 URL 中 '+' 和 '%2F' 都可能参与签名，不应再按表单解码。
        if (payload.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")) return payload;
        return URLDecoder.decode(payload, "UTF-8");
    }

    private boolean isDirectPushVideo(String url) {
        return isHttpPushUrl(url) && DefaultConfig.isVideoFormat(url);
    }

    private boolean isHttpPushUrl(String url) {
        return url != null && (url.startsWith("http://") || url.startsWith("https://"));
    }

    private boolean containsHttpPushUrl(String text) {
        return text != null && java.util.regex.Pattern.compile("(?i)https?://[^\\s<>\"，。；！]+")
                .matcher(text).find();
    }

    private boolean hasPlayableDetail(AbsXml data) {
        if (data == null || data.movie == null || data.movie.videoList == null || data.movie.videoList.isEmpty()) return false;
        Movie.Video video = data.movie.videoList.get(0);
        if (video == null || video.urlBean == null || video.urlBean.infoList == null) return false;
        for (Movie.Video.UrlBean.UrlInfo route : video.urlBean.infoList) {
            if (route == null || route.beanList == null) continue;
            for (Movie.Video.UrlBean.UrlInfo.InfoBean episode : route.beanList) {
                if (episode != null && !TextUtils.isEmpty(episode.url)) return true;
            }
        }
        return false;
    }

    public void action(String sourceKey, String action) {
        LOG.trace("action", sourceKey, null, "开始", "action=" + safe(action));
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null || action == null) {
            actionResult.postValue(null);
            return;
        }
        if (usesSpider(sourceBean)) {
            SOURCE_SCHEDULER.submit(sourceKey, PRIORITY_HIGH, new Runnable() {
                @Override
                public void run() {
                    try {
                        Spider sp = ApiConfig.get().getCSP(sourceBean);
                        String json = sp.action(action);
                        trace("action", sourceBean, "原始返回 action", json);
                        actionResult.postValue(TextUtils.isEmpty(json) ? null : new JSONObject(json));
                    } catch (Throwable th) {
                        trace("action", sourceBean, "异常", th.getClass().getSimpleName() + ":" + safe(th.getMessage()));
                        LOG.e("SourceViewModel", th);
                        actionResult.postValue(null);
                    }
                }
            });
        } else {
            actionResult.postValue(null);
        }
    }

    // searchContent
    public void getSearch(String sourceKey, String wd) {
        getSearch(sourceKey, wd, "");
    }

    public void getSearch(String sourceKey, String wd, String searchToken) {
        getSearch(sourceKey, wd, searchToken, searchResult, "search", PRIORITY_LOW);
    }

    public void getDetailFallbackSearch(String sourceKey, String wd, String searchToken) {
        getDetailFallbackSearch(sourceKey, wd, searchToken, false);
    }

    /** urgent=true 是用户正等着的详情回退快搜，提级 NORMAL，不排在整轮搜索后面。 */
    public void getDetailFallbackSearch(String sourceKey, String wd, String searchToken, boolean urgent) {
        getSearch(sourceKey, wd, searchToken, detailFallbackSearchResult, "detail_fallback_search",
                urgent ? PRIORITY_NORMAL : PRIORITY_LOW);
    }

    private void getSearch(String sourceKey, String wd, String searchToken, MutableLiveData<AbsXml> result, String requestTag, int priority) {
        final long startedAt = System.currentTimeMillis();
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null) {
            postEmptySearchResult(result, sourceKey, searchToken);
            return;
        }
        int type = sourceBean.getType();
        trace("search", sourceBean, "开始", "method=searchContent wd=" + safe(wd) + " quick=false requestTag=" + requestTag);
        if (usesSpider(sourceBean)) {
            // 同步调用进同一调度（同源串行/跨源并行/低优先级），调用方等结果；
            // 搜索作用域标记必须在真正跑 spider 的工人线程上打，登记才对得上
            runSearchSync(sourceKey, priority, () -> {
                String previousScope = Spider.beginSearchScope(sourceKey);
                try {
                    Spider sp = ApiConfig.get().getCSP(sourceBean);
                    String search = sp.searchContent(wd, false);
                    trace("search", sourceBean, "原始返回 searchContent", search);
                    if (!TextUtils.isEmpty(search)) {
                        json(result, search, sourceBean.getKey(), searchToken);
                    } else {
                        json(result, "", sourceBean.getKey(), searchToken);
                    }
                } catch (Throwable th) {
                    LOG.e("SourceViewModel", th);
                    json(result, "", sourceBean.getKey(), searchToken);
                } finally {
                    Spider.endSearchScope(previousScope);
                }
            });
        } else if (type == 0 || type == 1) {
            OkGoHelper.get(sourceBean.getApi())
                    .params("wd", wd)
                    .params(type == 1 ? "ac" : null, type == 1 ? "detail" : null)
                    .tag(requestTag + "|" + sourceKey)
                    .execute(new OkGoHelper.StringCallback() {

                        @Override
                        public void onSuccess(String body) {
                            if (type == 0) {
                                String xml = body;
                                trace("search", sourceBean, "原始返回 searchContent", xml);
                                xml(result, xml, sourceBean.getKey(), searchToken);
                            } else {
                                String json = body;
                                trace("search", sourceBean, "原始返回 searchContent", json);
                                json(result, json, sourceBean.getKey(), searchToken);
                            }
                            trace("search", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("search", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postEmptySearchResult(result, sourceBean.getKey(), searchToken);
                        }
                    });
        }else if (type == 4) {
            final String searchWd = wd;
            httpPrepareThreadPool.execute(new Runnable() {
                @Override
                public void run() {
            String extend=sourceBean.getExt();
            extend=getFixUrlDirect(extend);
            OkGoHelper.GetRequest request = OkGoHelper.get(sourceBean.getApi())
                    .tag(requestTag + "|" + sourceKey)
                    .params("wd", searchWd)
                    .params("ac" ,"detail")
                    .params("quick" ,"false");
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                request.params("extend", extend);
            }
            request.execute(new OkGoHelper.StringCallback() {

                    @Override
                    public void onSuccess(String body) {
                            String json = body;
                            trace("search", sourceBean, "原始返回 searchContent", json);
                            json(result, json, sourceBean.getKey(), searchToken);
                            trace("search", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                    }

                    @Override
                    public void onError(int code) {
                        LOG.i("echo-t4 search-onError");
                        trace("search", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        postEmptySearchResult(result, sourceBean.getKey(), searchToken);
                    }
                });
                }
            });
        } else {
            postEmptySearchResult(result, sourceBean.getKey(), searchToken);
        }
    }
    // searchContent
    public void getQuickSearch(String sourceKey, String wd) {
        getQuickSearch(sourceKey, wd, "");
    }

    public void getQuickSearch(String sourceKey, String wd, String searchToken) {
        final long startedAt = System.currentTimeMillis();
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null) {
            postEmptySearchResult(quickSearchResult, sourceKey, searchToken);
            return;
        }
        int type = sourceBean.getType();
        trace("quick-search", sourceBean, "开始", "method=searchContent wd=" + safe(wd) + " quick=true");
        if (usesSpider(sourceBean)) {
            runSearchSync(sourceKey, PRIORITY_NORMAL, () -> {
                String previousScope = Spider.beginSearchScope(sourceKey);
                try {
                    Spider sp = ApiConfig.get().getCSP(sourceBean);
                    String search = sp.searchContent(wd, true);
                    trace("quick-search", sourceBean, "原始返回 searchContent", search);
                    json(quickSearchResult, search, sourceBean.getKey(), searchToken);
                } catch (Throwable th) {
                    LOG.e("SourceViewModel", th);
                    postEmptySearchResult(quickSearchResult, sourceBean.getKey(), searchToken);
                } finally {
                    Spider.endSearchScope(previousScope);
                }
            });
        } else if (type == 0 || type == 1) {
            OkGoHelper.get(sourceBean.getApi())
                    .params("wd", wd)
                    .params(type == 1 ? "ac" : null, type == 1 ? "detail" : null)
                    .tag("quick_search")
                    .execute(new OkGoHelper.StringCallback() {

                        @Override
                        public void onSuccess(String body) {
                            if (type == 0) {
                                String xml = body;
                                trace("quick-search", sourceBean, "原始返回 searchContent", xml);
                                xml(quickSearchResult, xml, sourceBean.getKey(), searchToken);
                            } else {
                                String json = body;
                                trace("quick-search", sourceBean, "原始返回 searchContent", json);
                                json(quickSearchResult, json, sourceBean.getKey(), searchToken);
                            }
                            trace("quick-search", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("quick-search", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postEmptySearchResult(quickSearchResult, sourceBean.getKey(), searchToken);
                        }
                    });
        }else if (type == 4) {
            final String searchWd = wd;
            httpPrepareThreadPool.execute(new Runnable() {
                @Override
                public void run() {
            String extend=sourceBean.getExt();
            extend=getFixUrlDirect(extend);

            OkGoHelper.GetRequest request = OkGoHelper.get(sourceBean.getApi())
                    .tag("search")
                    .params("wd", searchWd)
                    .params("ac" ,"detail")
                    .params("quick" ,"true");
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                request.params("extend", extend);
            }
            request.execute(new OkGoHelper.StringCallback() {

                    @Override
                    public void onSuccess(String body) {
                        String json = body;
                        trace("quick-search", sourceBean, "原始返回 searchContent", json);
                        json(quickSearchResult, json, sourceBean.getKey(), searchToken);
                        trace("quick-search", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                    }

                    @Override
                    public void onError(int code) {
                        trace("quick-search", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        postEmptySearchResult(quickSearchResult, sourceBean.getKey(), searchToken);
                    }
                });
                }
            });
        } else {
            postEmptySearchResult(quickSearchResult, sourceBean.getKey(), searchToken);
        }
    }
    // playerContent
    public void getPlay(String sourceKey, String playFlag, String progressKey, String url, String subtitleKey) {
        final long startedAt = System.currentTimeMillis();
        final int requestSeq = playRequestSeq.incrementAndGet();
        if (!resolvePushDetails && url != null && url.startsWith("push://")) {
            try {
                JSONObject redirect = new JSONObject();
                redirect.put("url", url);
                redirect.put("parse", 0);
                redirect.put("flag", playFlag);
                postPlayResult(requestSeq, redirect);
            } catch (JSONException e) {
                postPlayResult(requestSeq, null);
            }
            return;
        }
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        LOG.trace("play", sourceKey, null, "开始", "method=playerContent flag=" + safe(playFlag) + " url=" + safe(url) + " seq=" + requestSeq);
        boolean pushFallback = isPushFallback(sourceKey, sourceBean);
        PushUrl pushUrl = pushFallback ? parsePushUrl(url) : createPushUrl(url);
        String requestUrl = pushUrl.url;
        if (pushFallback) {
            trace("play", sourceBean, "结束", "push-fallback elapsedMs=" + (System.currentTimeMillis() - startedAt));
            postPlayResult(requestSeq, createPushPlayResult(url, pushUrl, progressKey, subtitleKey, playFlag));
            return;
        }
        if (sourceBean == null) {
            postPlayResult(requestSeq, null);
            return;
        }
        JSONObject pushFallbackResult = sourceBean.isPush() && isDirectPushVideo(requestUrl)
                ? createDirectPlayResult(url, pushUrl, progressKey, subtitleKey, playFlag) : null;
        int type = sourceBean.getType();
        if (usesSpider(sourceBean)) {
            SOURCE_SCHEDULER.submit(sourceBean.getKey(), PRIORITY_HIGH, new Runnable() {
                @Override
                public void run() {
                    ExecutorService executor = Executors.newSingleThreadExecutor();
                    Future<String> future = executor.submit(new Callable<String>() {
                        @Override
                        public String call() throws Exception {
                            Spider sp = ApiConfig.get().getCSP(sourceBean);
                            if (TextUtils.isEmpty(requestUrl)) return "";
                            try {
                                trace("play", sourceBean, "请求 playerContent", "flag=" + playFlag + " url=" + requestUrl);
                                return sp.playerContent(playFlag, requestUrl, ApiConfig.get().getVipParseFlags());
                            } catch (Exception e) {
                                LOG.i("echo--getPlay--error: " + e.getMessage());
                                return "";
                            }
                        }
                    });

                    try {
                        String json = future.get(sourceBean.getPlayTimeoutSeconds(), TimeUnit.SECONDS);
                        trace("play", sourceBean, "原始返回 playerContent", json);
                        // 处理返回的 JSON
                        if (!TextUtils.isEmpty(json)) {
                            JSONObject result = normalizePlayerResult(new JSONObject(json));
                            result.put("key", url);
                            mergePushHeaders(result, pushUrl);
                            result.put("proKey", progressKey);
                            result.put("subtKey", subtitleKey);
                            if (!result.has("flag"))
                                result.put("flag", playFlag);
                            if (TextUtils.isEmpty(result.optString("url", "")) && shouldDirectPlay(sourceBean, requestUrl)) {
                                postPlayResult(requestSeq, createDirectPlayResult(url, pushUrl, progressKey, subtitleKey, playFlag));
                            } else {
                                postPlayResult(requestSeq, result);
                            }
                            trace("play", sourceBean, "解析结果", "json=" + result.toString() + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } else {
                            postPlayResult(requestSeq, pushFallbackResult);
                        }
                    } catch (TimeoutException e) {
                        // 如果超时了，处理超时逻辑
                        LOG.i("echo--getPlay--timeout");
                        future.cancel(true);
                        postPlayResult(requestSeq, pushFallbackResult);
                    } catch (Exception e) {
                        // 捕获其他异常
                        LOG.i("echo--getPlay--error: " + e.getMessage());
                            trace("play", sourceBean, "异常", e.getClass().getSimpleName() + ":" + safe(e.getMessage()) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        postPlayResult(requestSeq, pushFallbackResult);
                    } finally {
                        executor.shutdown();
                    }
                }
            });
        } else if (type == 0 || type == 1) {
            JSONObject result = new JSONObject();
            try {
                result.put("key", url);
                String playUrl = sourceBean.getPlayerUrl().trim();
                if (DefaultConfig.isVideoFormat(requestUrl) && playUrl.isEmpty()) {
                    result.put("parse", 0);
                    result.put("url", requestUrl);
                } else {
                    result.put("parse", 1);
                    result.put("url", requestUrl);
                }
                mergePushHeaders(result, pushUrl);
                result.put("proKey", progressKey);
                result.put("subtKey", subtitleKey);
                result.put("playUrl", playUrl);
                result.put("flag", playFlag);
                postPlayResult(requestSeq, result);
            } catch (Throwable th) {
                LOG.e("SourceViewModel", th);
                postPlayResult(requestSeq, pushFallbackResult);
            }
        } else if (type == 4) {
            String extend=sourceBean.getExt();
            extend=getFixUrl(extend);

            OkGoHelper.GetRequest request = OkGoHelper.get(sourceBean.getApi())
                    .tag("play")
                    .params("play", requestUrl)
                    .params("flag" ,playFlag);
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                request.params("extend", extend);
            }
            request.execute(new OkGoHelper.StringCallback() {

                    @Override
                    public void onSuccess(String body) {
                        String json = body;
                        trace("play", sourceBean, "原始返回 playerContent", json);
                        try {
                            JSONObject result = normalizePlayerResult(new JSONObject(json));
                            result.put("key", url);
                            mergePushHeaders(result, pushUrl);
                            result.put("proKey", progressKey);
                            result.put("subtKey", subtitleKey);
                            if (!result.has("flag"))
                                result.put("flag", playFlag);
                            postPlayResult(requestSeq, result);
                            trace("play", sourceBean, "解析结果", result.toString() + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } catch (Throwable th) {
                            LOG.e("SourceViewModel", th);
                            postPlayResult(requestSeq, pushFallbackResult);
                        }
                    }

                    @Override
                    public void onError(int code) {
                        trace("play", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        postPlayResult(requestSeq, pushFallbackResult);
                    }
                });
        }else {
            postPlayResult(requestSeq, pushFallbackResult);
        }
    }

    public void cancelPlayRequest() {
        playRequestSeq.incrementAndGet();
    }

    private boolean shouldDirectPlay(SourceBean sourceBean, String requestUrl) {
        return sourceBean != null
                && !TextUtils.isEmpty(requestUrl)
                && (requestUrl.startsWith("http://") || requestUrl.startsWith("https://"));
    }

    private JSONObject createDirectPlayResult(String rawUrl, PushUrl pushUrl, String progressKey, String subtitleKey, String playFlag) {
        try {
            JSONObject result = new JSONObject();
            result.put("key", rawUrl);
            result.put("proKey", progressKey);
            result.put("subtKey", subtitleKey);
            result.put("flag", playFlag);
            result.put("parse", 0);
            result.put("jx", 0);
            result.put("url", pushUrl.url);
            mergePushHeaders(result, pushUrl);
            LOG.i("echo--getPlay--direct:" + pushUrl.url);
            return result;
        } catch (Throwable th) {
            LOG.e("SourceViewModel", th);
            return null;
        }
    }

    private JSONObject normalizePlayerResult(JSONObject result) {
        if (result == null) return null;
        try {
            String playUrl = result.optString("playUrl", "");
            String url = result.optString("url", "");
            if (TextUtils.isEmpty(url)) return result;
            if (url.startsWith("[") && url.endsWith("]")) {
                JSONArray array = new JSONArray(url);
                for (int i = 0; i < array.length(); i++) {
                    Object item = array.get(i);
                    if (item instanceof String) {
                        String str = (String) item;
                        if (str.startsWith("proxy://")) {
                            str = DefaultConfig.checkReplaceProxy(str);
                            array.put(i, str);
                        } else if (str.startsWith("video://")) {
                            str = str.substring(8);
                            array.put(i, str);
                        }
                    }
                }
                result.put("url", array.toString());
                result.put("parse", 0);
                return result;
            }
            if (url.startsWith("video://")) {
                url = url.substring(8);
                result.put("url", url);
                result.put("parse", 1);
            } else if (url.startsWith("proxy://")) {
                url = DefaultConfig.checkReplaceProxy(url);
                result.put("url", url);
                result.put("parse", 0);
            } else if (playUrl.length() == 0
                    && DefaultConfig.isVideoFormat(url)
                    && !result.has("parse")
                    && !result.has("jx")) {
                result.put("parse", 0);
            }
        } catch (Throwable th) {
            LOG.e("SourceViewModel", th);
        }
        return result;
    }

    private static boolean usesSpider(SourceBean sourceBean) {
        return sourceBean != null && sourceBean.getType() == 3;
    }

    private boolean isPushFallback(String sourceKey, SourceBean sourceBean) {
        return PUSH_FALLBACK.equals(sourceKey) || (sourceBean != null && PUSH_AGENT.equals(sourceBean.getKey()) && sourceBean.getType() == -1);
    }

    private boolean isCastPushUrl(String url) {
        return !TextUtils.isEmpty(url) && url.contains(PUSH_HEADERS_MARKER);
    }

    private AbsXml createPushDetail(String url, String sourceKey) {
        AbsXml data = new AbsXml();
        data.sourceKey = sourceKey;
        Movie movie = new Movie();
        movie.videoList = new ArrayList<>();
        Movie.Video video = new Movie.Video();
        video.id = url;
        video.name = "推送播放";
        video.type = "推送";
        video.sourceKey = sourceKey;
        video.urlBean = new Movie.Video.UrlBean();
        video.urlBean.infoList = new ArrayList<>();
        Movie.Video.UrlBean.UrlInfo urlInfo = new Movie.Video.UrlBean.UrlInfo();
        urlInfo.flag = PUSH_DIRECT_FLAG;
        urlInfo.beanList = new ArrayList<>();
        for (String line : url.split("\\r?\\n")) {
            line = line.trim();
            if (line.isEmpty()) continue;
            String name = "播放 " + (urlInfo.beanList.size() + 1);
            String address = line;
            int separator = line.indexOf('$');
            // URL 本身可以包含 '$'；只有标题位于协议之前时才作为分隔符。
            if (separator > 0 && !line.matches("(?i)^[a-z][a-z0-9+.-]*://.*")
                    && line.substring(separator + 1).trim().matches("(?i)^[a-z][a-z0-9+.-]*://.*")) {
                name = line.substring(0, separator).trim();
                address = line.substring(separator + 1).trim();
            }
            // 普通分享文本的文案可出现在 URL 前后；只裁掉空白/标点，保留签名的 +、%、$ 和头标记。
            java.util.regex.Matcher link = java.util.regex.Pattern.compile("(?i)https?://[^\\s<>\"，。；！]+")
                    .matcher(address);
            if (link.find()) {
                address = link.group();
            } else if (!address.matches("(?i)^(rtsp|rtmp|file|content)://.*")) {
                continue;
            }
            urlInfo.beanList.add(new Movie.Video.UrlBean.UrlInfo.InfoBean(name, address));
        }
        if (urlInfo.beanList.isEmpty()) {
            data.msg = "未识别可播放地址，请检查链接或分享内容";
            data.movie = movie;
            return data;
        }
        StringBuilder urls = new StringBuilder();
        for (Movie.Video.UrlBean.UrlInfo.InfoBean item : urlInfo.beanList) {
            if (urls.length() > 0) urls.append('#');
            urls.append(item.name).append('$').append(item.url);
        }
        urlInfo.urls = urls.toString();
        if (!urlInfo.beanList.get(0).name.startsWith("播放 ")) video.name = urlInfo.beanList.get(0).name;
        Movie.Video.UrlBean.UrlInfo sniffInfo = new Movie.Video.UrlBean.UrlInfo();
        sniffInfo.flag = PUSH_SNIFF_FLAG;
        sniffInfo.urls = urlInfo.urls;
        sniffInfo.beanList = new ArrayList<>();
        for (Movie.Video.UrlBean.UrlInfo.InfoBean item : urlInfo.beanList) {
            sniffInfo.beanList.add(new Movie.Video.UrlBean.UrlInfo.InfoBean(item.name, item.url));
        }
        // 默认依地址选路；两条线路保留同一原始地址，用户可随时手动切换。
        if (shouldSniffPushUrl(urlInfo.beanList.get(0).url)) {
            video.urlBean.infoList.add(sniffInfo);
            video.urlBean.infoList.add(urlInfo);
        } else {
            video.urlBean.infoList.add(urlInfo);
            video.urlBean.infoList.add(sniffInfo);
        }
        movie.videoList.add(video);
        data.movie = movie;
        return data;
    }

    private JSONObject createPushPlayResult(String rawUrl, PushUrl pushUrl, String progressKey, String subtitleKey, String playFlag) {
        try {
            JSONObject result = new JSONObject();
            result.put("key", rawUrl);
            result.put("proKey", progressKey);
            result.put("subtKey", subtitleKey);
            result.put("flag", playFlag);
            boolean sniff = PUSH_SNIFF_FLAG.equals(playFlag)
                    || (!PUSH_DIRECT_FLAG.equals(playFlag) && shouldSniffPushUrl(rawUrl));
            result.put("parse", sniff ? 1 : 0);
            result.put("url", pushUrl.url);
            mergePushHeaders(result, pushUrl);
            return result;
        } catch (Throwable th) {
            LOG.e("SourceViewModel", th);
            return null;
        }
    }

    private boolean shouldSniffPushUrl(String rawUrl) {
        PushUrl parsed = parsePushUrl(rawUrl);
        return isHttpPushUrl(parsed.url) && !DefaultConfig.isVideoFormat(parsed.url) && !isCastPushUrl(rawUrl);
    }

    private void mergePushHeaders(JSONObject result, PushUrl pushUrl) {
        if (result == null || pushUrl == null || pushUrl.headers.isEmpty()) return;
        try {
            JSONObject header = result.optJSONObject("header");
            if (header == null) header = result.optJSONObject("headers");
            if (header == null) header = new JSONObject();
            for (String key : pushUrl.headers.keySet()) {
                header.put(key, pushUrl.headers.get(key));
            }
            result.put("header", header);
        } catch (Throwable ignored) {
        }
    }

    private PushUrl createPushUrl(String rawUrl) {
        PushUrl pushUrl = new PushUrl();
        pushUrl.url = rawUrl == null ? "" : rawUrl;
        return pushUrl;
    }

    private PushUrl parsePushUrl(String rawUrl) {
        PushUrl pushUrl = createPushUrl(rawUrl);
        parseMarkedHeaders(pushUrl);
        return pushUrl;
    }

    private boolean parseMarkedHeaders(PushUrl pushUrl) {
        String marker = PUSH_HEADERS_MARKER;
        int start = pushUrl.url.indexOf(marker);
        if (start < 0) return false;
        int valueStart = start + marker.length();
        int end = pushUrl.url.indexOf('@', valueStart);
        if (end < 0) return false;
        try {
            String text = URLDecoder.decode(pushUrl.url.substring(valueStart, end), "UTF-8");
            JSONObject json = new JSONObject(text);
            Iterator<String> keys = json.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                String value = json.optString(key, "");
                if (!TextUtils.isEmpty(key)) pushUrl.headers.put(key, value);
            }
            pushUrl.url = pushUrl.url.substring(0, start) + pushUrl.url.substring(end + 1);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static class PushUrl {
        String url = "";
        HashMap<String, String> headers = new HashMap<>();
    }

    private void postPlayResult(int requestSeq, JSONObject result) {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                if (requestSeq != playRequestSeq.get()) {
                    LOG.i("echo--getPlay--ignore stale result");
                    return;
                }
                playResult.setValue(result);
            }
        });
    }

    private static final ConcurrentHashMap<String, String> extendCache = new ConcurrentHashMap<>();

    private String getFixUrl(final String extend) {
        return getFixUrl(extend, 20);
    }

    private String getFixUrl(final String extend, final long timeoutSeconds) {
        if (TextUtils.isEmpty(extend)) return "";
        if(!extend.startsWith("http"))return extend;
        final String key = MD5.string2MD5(extend);
        if (extendCache.containsKey(key)) {
            LOG.i("echo-getFixUrl Cache");
            return extendCache.get(key);
        }
        Future<String> future = spThreadPool.submit(new Callable<String>() {
            @Override
            public String call() {
                String result = extend;
                if (extend.startsWith("http://127.0.0.1")) {
                    String path = extend.replaceAll("^http.+/file/", FileUtils.getRootPath() + "/");
                    path = path.replaceAll("localhost/", "/");
                    result = FileUtils.readFileToString(path, "UTF-8");
                    result = tryMinifyJson(result);
                    extendCache.putIfAbsent(key, result);
                } else if (extend.startsWith("http")) {
                    result = OkHttp.string(extend, null);
                    if (!result.isEmpty()) {
                        result = tryMinifyJson(result);
                        if(result.length()>2500)result = extend;
                        extendCache.putIfAbsent(key, result);
                    }
                }
                return result;
            }
        });

        try {
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException te) {
            LOG.e("SourceViewModel", te);
            future.cancel(true);
            return extend;
        } catch (Exception e) {
            LOG.e("SourceViewModel", e);
            return extend;
        }
    }

    private String tryMinifyJson(String raw) {
        try {
            raw = raw.trim();
            JsonElement jsonElement = JsonParser.parseString(raw);
            return gson.toJson(jsonElement);
        } catch (Exception e) {
            return raw;
        }
    }

    private MovieSort.SortFilter getSortFilter(JsonObject obj) {
        String key = obj.get("key").getAsString();
        String name = obj.get("name").getAsString();
        JsonArray kv = obj.getAsJsonArray("value");
        LinkedHashMap<String, String> values = new LinkedHashMap<>();
        for (JsonElement ele : kv) {
            JsonObject ele_obj = ele.getAsJsonObject();
            String values_key=ele_obj.has("n")?ele_obj.get("n").getAsString():"";
            String values_value=ele_obj.has("v")?ele_obj.get("v").getAsString():"";
            values.put(values_key, values_value);
        }
        MovieSort.SortFilter filter = new MovieSort.SortFilter();
        filter.key = key;
        filter.name = name;
        filter.values = values;
        return filter;
    }

    private AbsSortXml sortJson(MutableLiveData<AbsSortXml> result, String json) {
        try {
            if (TextUtils.isEmpty(json)) {
                return new AbsSortJson().toAbsSortXml();
            }
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            AbsSortJson sortJson = gson.fromJson(obj, new TypeToken<AbsSortJson>() {
            }.getType());
            AbsSortXml data = sortJson.toAbsSortXml();
            try {
                if (obj.has("filters")) {
                    LinkedHashMap<String, ArrayList<MovieSort.SortFilter>> sortFilters = new LinkedHashMap<>();
                    JsonObject filters = obj.getAsJsonObject("filters");
                    for (String key : filters.keySet()) {
                        ArrayList<MovieSort.SortFilter> sortFilter = new ArrayList<>();
                        JsonElement one = filters.get(key);
                        if (one.isJsonObject()) {
                            sortFilter.add(getSortFilter(one.getAsJsonObject()));
                        } else {
                            for (JsonElement ele : one.getAsJsonArray()) {
                                sortFilter.add(getSortFilter(ele.getAsJsonObject()));
                            }
                        }
                        sortFilters.put(key, sortFilter);
                    }
                    if (data.classes != null && data.classes.sortList != null) {
                        for (MovieSort.SortData sort : data.classes.sortList) {
                            if (sortFilters.containsKey(sort.id) && sortFilters.get(sort.id) != null) {
                                sort.filters = sortFilters.get(sort.id);
                            }
                        }
                    }
                }
            } catch (Throwable th) {

            }
            return data;
        } catch (Exception e) {
            return null;
        }
    }

    private AbsSortXml sortXml(MutableLiveData<AbsSortXml> result, String xml) {
        try {
            XStream xstream = new XStream(new DomDriver());//创建Xstram对象
            xstream.autodetectAnnotations(true);
            xstream.processAnnotations(AbsSortXml.class);
            xstream.ignoreUnknownElements();
            AbsSortXml data = (AbsSortXml) xstream.fromXML(xml);
            for (MovieSort.SortData sort : data.classes.sortList) {
                if (sort.filters == null) {
                    sort.filters = new ArrayList<>();
                }
            }
            return data;
        } catch (Exception e) {
            return null;
        }
    }

    private void absXml(AbsXml data, String sourceKey) {
        absXml(data, sourceKey, "");
    }

    private void absXml(AbsXml data, String sourceKey, String searchToken) {
        data.sourceKey = sourceKey;
        data.searchToken = searchToken;
        if (data.movie != null && data.movie.videoList != null) {
            for (Movie.Video video : data.movie.videoList) {
                if (video.urlBean != null && video.urlBean.infoList != null) {
                    for (Movie.Video.UrlBean.UrlInfo urlInfo : video.urlBean.infoList) {
                        String[] str = null;
                        if (urlInfo.urls.contains("#")) {
                            str = urlInfo.urls.split("#");
                        } else {
                            str = new String[]{urlInfo.urls};
                        }
                        List<Movie.Video.UrlBean.UrlInfo.InfoBean> infoBeanList = new ArrayList<>();
//                        for (String s : str) {
//                            if (s.contains("$")) {
//                                String[] ss = s.split("\\$");
//                                if (ss.length >= 2) {
//                                    infoBeanList.add(new Movie.Video.UrlBean.UrlInfo.InfoBean(ss[0], ss[1]));
//                                }
//                                //infoBeanList.add(new Movie.Video.UrlBean.UrlInfo.InfoBean(s.substring(0, s.indexOf("$")), s.substring(s.indexOf("$") + 1)));
//                            }
//                        }
                        for (String s : str) {
                            String[] ss = s.split("\\$", 2);
                            if (ss.length > 0) {
                                if (ss.length >= 2) {
                                    infoBeanList.add(new Movie.Video.UrlBean.UrlInfo.InfoBean(ss[0], ss[1]));
                                } else {
                                    infoBeanList.add(new Movie.Video.UrlBean.UrlInfo.InfoBean((infoBeanList.size() + 1) + "", ss[0]));
                                }
                            }
                        }
                        urlInfo.beanList = infoBeanList;
                    }
                }
                video.sourceKey = sourceKey;
            }
        }
    }

    private AbsXml checkPush(AbsXml data) {
        if (data.movie == null || data.movie.videoList == null || data.movie.videoList.isEmpty()) return data;
        Movie.Video video = data.movie.videoList.get(0);
        if (video == null || video.urlBean == null || video.urlBean.infoList == null) return data;
        for (int i = 0; i < video.urlBean.infoList.size(); i++) {
            Movie.Video.UrlBean.UrlInfo route = video.urlBean.infoList.get(i);
            if (route == null || route.beanList == null) continue;
            for (Movie.Video.UrlBean.UrlInfo.InfoBean episode : route.beanList) {
                if (episode.url == null || !episode.url.startsWith("push://")) continue;
                ExecutorService executor = Executors.newSingleThreadExecutor();
                Future<AbsXml> request = executor.submit(() -> resolvePushDetail(decodePushUrl(episode.url), data.sourceKey));
                try {
                    AbsXml resolved = request.get(15, TimeUnit.SECONDS);
                    Movie.Video pushed = resolved == null || resolved.movie == null || resolved.movie.videoList == null
                            || resolved.movie.videoList.isEmpty() ? null : resolved.movie.videoList.get(0);
                    if (pushed != null && pushed.urlBean != null && pushed.urlBean.infoList != null
                            && !pushed.urlBean.infoList.isEmpty()) {
                        if (route.beanList.size() == 1) video.urlBean.infoList.remove(i);
                        else route.beanList.remove(episode);
                        video.urlBean.infoList.addAll(pushed.urlBean.infoList);
                        video.sourceKey = pushed.sourceKey;
                        video.id = decodePushUrl(episode.url);
                        return data;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return data;
                } catch (Exception e) {
                    LOG.i("echo--push-detail--error: " + e.getMessage());
                } finally {
                    request.cancel(true);
                    executor.shutdownNow();
                }
                episode.name = "解析失败 >>> " + episode.name;
            }
        }
        return data;
    }

    private AbsXml resolvePushDetail(String url, String sourceKey) throws Exception {
        if (TextUtils.isEmpty(url)) return null;
        SourceBean source = ApiConfig.get().getSource(sourceKey);
        if (source == null || !source.isPush()) source = ApiConfig.get().getPushSourceBean();
        if (isCastPushUrl(url) || isPushFallback(source.getKey(), source)) {
            return createPushDetail(url, PUSH_FALLBACK);
        }
        AbsXml data = null;
        try {
        if (usesSpider(source)) {
            List<String> ids = new ArrayList<>();
            ids.add(url);
            data = json(null, ApiConfig.get().getCSP(source).detailContent(ids), source.getKey());
        } else if (source.getType() == 0 || source.getType() == 1 || source.getType() == 4) {
            OkGoHelper.GetRequest request = OkGoHelper.get(source.getApi())
                    .params("ac", source.getType() == 0 ? "videolist" : "detail")
                    .params("ids", url);
            if (!TextUtils.isEmpty(source.getExt())) request.params("extend", getFixUrlDirect(source.getExt()));
            try (okhttp3.Response response = request.execute()) {
                okhttp3.ResponseBody responseBody = response.body();
                String body = responseBody == null ? "" : responseBody.string();
                data = source.getType() == 0 ? xml(null, body, source.getKey()) : json(null, body, source.getKey());
            }
        }
        } catch (Exception e) {
            if (!containsHttpPushUrl(url)) throw e;
        }
        if (!hasPlayableDetail(data) && containsHttpPushUrl(url)) return createPushDetail(url, PUSH_FALLBACK);
        return data;
    }
    private AbsXml xml(MutableLiveData<AbsXml> result, String xml, String sourceKey) {
        return xml(result, xml, sourceKey, "");
    }

    private AbsXml xml(MutableLiveData<AbsXml> result, String xml, String sourceKey, String searchToken) {
        try {
            XStream xstream = new XStream(new DomDriver());//创建Xstram对象
            xstream.autodetectAnnotations(true);
            xstream.processAnnotations(AbsXml.class);
            xstream.ignoreUnknownElements();
            if (xml.contains("<year></year>")) {
                xml = xml.replace("<year></year>", "<year>0</year>");
            }
            if (xml.contains("<state></state>")) {
                xml = xml.replace("<state></state>", "<state>0</state>");
            }
            AbsXml data = (AbsXml) xstream.fromXML(xml);
            absXml(data, sourceKey, searchToken);
            trace("parse", ApiConfig.get().getSource(sourceKey), "XML解析结果", summarizeXml(data));
            if (searchResult == result) {
                EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_SEARCH_RESULT, data));
            } else if (quickSearchResult == result) {
                postSearchResult(result, data);
                EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_QUICK_SEARCH_RESULT, data));
            } else if (result != null) {
                if (result == detailResult) {
                	data = checkPush(data);
                    detailResult.postValue(data);
                }else {
                    postSearchResult(result, data);
                }
            }
            return data;
        } catch (Exception e) {
            LOG.trace("parse", sourceKey, null, "XML解析异常", e.getClass().getSimpleName() + ":" + safe(e.getMessage()));
            if (searchResult == result || quickSearchResult == result || detailFallbackSearchResult == result) {
                postEmptySearchResult(result, sourceKey, searchToken);
            } else if (result != null) {
                if (result == detailResult) {
                    AbsXml data = new AbsXml();
                    data.sourceKey = sourceKey;
                    result.postValue(data);
                } else {
                    result.postValue(null);
                }
            }
            return null;
        }
    }

    private AbsXml json(MutableLiveData<AbsXml> result, String json, String sourceKey) {
        return json(result, json, sourceKey, "");
    }

    private AbsXml json(MutableLiveData<AbsXml> result, String json, String sourceKey, String searchToken) {
        try {
            AbsJson absJson = gson.fromJson(json, new TypeToken<AbsJson>() {
            }.getType());
            AbsXml data = absJson.toAbsXml();
            absXml(data, sourceKey, searchToken);
            trace("parse", ApiConfig.get().getSource(sourceKey), "JSON解析结果", summarizeXml(data));
            if (searchResult == result) {
                EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_SEARCH_RESULT, data));
            } else if (quickSearchResult == result) {
                postSearchResult(result, data);
                EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_QUICK_SEARCH_RESULT, data));
            } else if (result != null) {
                if (result == detailResult) {
                	data = checkPush(data);
                    detailResult.postValue(data);
                }else {
                    postSearchResult(result, data);
                }
            }
            return data;
        } catch (Exception e) {
            LOG.trace("parse", sourceKey, null, "JSON解析异常", e.getClass().getSimpleName() + ":" + safe(e.getMessage()));
            if (searchResult == result || quickSearchResult == result || detailFallbackSearchResult == result) {
                postEmptySearchResult(result, sourceKey, searchToken);
            } else if (result != null) {
                if (result == detailResult) {
                    AbsXml data = new AbsXml();
                    data.sourceKey = sourceKey;
                    result.postValue(data);
                } else {
                    result.postValue(null);
                }
            }
            return null;
        }
    }

    private String getFixUrlDirect(final String extend) {
        if (TextUtils.isEmpty(extend)) return "";
        if (!extend.startsWith("http")) return extend;
        final String key = MD5.string2MD5(extend);
        if (extendCache.containsKey(key)) {
            return extendCache.get(key);
        }
        String result = extend;
        try {
            if (extend.startsWith("http://127.0.0.1")) {
                String path = extend.replaceAll("^http.+/file/", FileUtils.getRootPath() + "/");
                path = path.replaceAll("localhost/", "/");
                result = FileUtils.readFileToString(path, "UTF-8");
                result = tryMinifyJson(result);
                extendCache.putIfAbsent(key, result);
            } else {
                result = OkHttp.string(extend, null);
                if (!TextUtils.isEmpty(result)) {
                    result = tryMinifyJson(result);
                    if (result.length() > 2500) result = extend;
                    extendCache.putIfAbsent(key, result);
                }
            }
        } catch (Throwable th) {
            LOG.e("SourceViewModel", th);
            return extend;
        }
        return result;
    }

    private void postEmptySearchResult(MutableLiveData<AbsXml> result, String sourceKey) {
        postEmptySearchResult(result, sourceKey, "");
    }

    private void postEmptySearchResult(MutableLiveData<AbsXml> result, String sourceKey, String searchToken) {
        AbsXml data = new AbsXml();
        data.sourceKey = sourceKey;
        data.searchToken = searchToken;
        if (searchResult == result) {
            EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_SEARCH_RESULT, data));
        } else if (quickSearchResult == result) {
            postSearchResult(result, data);
            EventBus.getDefault().post(new RefreshEvent(RefreshEvent.TYPE_QUICK_SEARCH_RESULT, data));
        } else if (result != null) {
            postSearchResult(result, data);
        }
    }

    private void postSearchResult(final MutableLiveData<AbsXml> result, final AbsXml data) {
        if (result == detailFallbackSearchResult) {
            mainHandler.post(new Runnable() {
                @Override
                public void run() {
                    result.setValue(data);
                }
            });
        } else {
            result.postValue(data);
        }
    }

    @Override
    protected void onCleared() {
        super.onCleared();
    }
}
