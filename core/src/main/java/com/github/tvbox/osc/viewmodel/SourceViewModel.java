package com.github.tvbox.osc.viewmodel;

import android.text.TextUtils;

import android.util.Base64;

import androidx.annotation.NonNull;

import com.github.catvod.net.OkHttp;
import com.github.catvod.crawler.Spider;
import com.github.tvbox.osc.api.ApiConfig;
import com.github.tvbox.osc.bean.AbsJson;
import com.github.tvbox.osc.bean.AbsSortJson;
import com.github.tvbox.osc.bean.AbsSortXml;
import com.github.tvbox.osc.bean.AbsXml;
import com.github.tvbox.osc.bean.Movie;
import com.github.tvbox.osc.bean.MovieSort;
import com.github.tvbox.osc.bean.SourceBean;
import com.github.tvbox.osc.bean.XmlSourceParser;
import com.github.tvbox.osc.player.thirdparty.RemoteTVBox;
import com.github.tvbox.osc.util.DefaultConfig;
import com.github.tvbox.osc.util.FileUtils;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.MD5;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.github.tvbox.osc.util.OkGoHelper;
import com.github.tvbox.osc.util.Settings;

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
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.Call;

/**
 * @author pj567
 * @date :2020/12/18
 * @description:
 */
/**
 * 站源请求入口：每个请求返回自己的一次性 CompletableFuture，界面层 suspend
 * 直接 await（见 app-mobile 的 awaitResult），不再经共享 LiveData 字段回包。
 * 旧写法所有请求共用 sortResult/listResult 等字段，靠每请求新建实例、注册
 * 观察者顺序、token/requestId 守卫防旧结果盖新；现在一次请求一份 future，
 * 迟到结果只能完成自己那份，取消后 complete 直接被丢弃。
 * 调度语义不变：同源串行、跨源并行上限、优先级都还在下面的 SourceScheduler。
 * 类名保留 SourceViewModel（jar 源可能按名引用 spThreadPool 等静态面）。
 */
public class SourceViewModel {
    private static final String PUSH_AGENT = "push_agent";
    private static final String PUSH_FALLBACK = "push_fallback";
    private static final String PUSH_HEADERS_MARKER = "@Headers=";
    private static final String PUSH_DIRECT_FLAG = "直连";
    private static final String PUSH_SNIFF_FLAG = "嗅探";

    public Gson gson;
    private boolean resolvePushDetails = true;

    // xml/json 解析后回包的种类：决定解析失败时回空对象还是 null、详情是否
    // 过 checkPush。以前靠和 detailResult/detailFallbackSearchResult 字段比
    // 身份区分，字段删了改显式传种类，矩阵与旧版逐格一致（见 xml/json）。
    private static final int RESULT_LIST = 0;
    private static final int RESULT_DETAIL = 1;
    private static final int RESULT_SEARCH = 2;

    /**
     * 一次请求一份的 future。界面层取消/超时会 cancel 它：已排进调度器的
     * spider 任务连带取消（释放同源串行位），迟到的 complete 被丢弃，
     * 取消后不塞数据。HTTP 请求的 OkGo tag 是同源共享的（如 "detail"、
     * key+"_sort"），在这里按 tag 掐会误伤同源新请求，所以不掐 tag——
     * 与旧版一致，HTTP 靠 cancelSort/cancelList/搜索 cancelNetwork 显式掐，
     * 本请求的迟到回包只完成自己这份已取消的 future，界面看不到。
     */
    private static final class RequestFuture<T> extends CompletableFuture<T> {
        private volatile Runnable cancelAction;
        private final AtomicBoolean cancelActionRan = new AtomicBoolean();

        void onCancel(Runnable action) {
            cancelAction = action;
            if (isCancelled()) runCancelAction();
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            boolean cancelled = super.cancel(mayInterruptIfRunning);
            if (cancelled) runCancelAction();
            return cancelled;
        }

        private void runCancelAction() {
            Runnable action = cancelAction;
            if (action != null && cancelActionRan.compareAndSet(false, true)) {
                action.run();
            }
        }
    }

    /** 移动端在选中 push:// 集时跳转详情，避免混合线路被整体改成推送源。 */
    public void setResolvePushDetails(boolean resolve) {
        resolvePushDetails = resolve;
    }

    public SourceViewModel() {
        gson = new Gson();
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
    static final int PRIORITY_HIGH = 0;
    static final int PRIORITY_NORMAL = 1;
    static final int PRIORITY_LOW = 2;
    /**
     * 同源 spider 调用租约：取消/超时后僵尸线程没真停之前，调度器
     * 不放行同源下一个任务。所有内层 spider 调用经 submitSpiderCall。
     * 必须先于 SOURCE_SCHEDULER 初始化：调度器构造时向租约注册唤醒。
     */
    static final SourceLease SPIDER_LEASE = new SourceLease();
    private static final SourceScheduler SOURCE_SCHEDULER = new SourceScheduler();

    /** 内层 spider 调用统一入口：独立线程 + 租约登记（见 SourceLease）。 */
    static Future<String> submitSpiderCall(String sourceKey, Callable<String> call) {
        return SPIDER_LEASE.submit(sourceKey, call);
    }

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

    static final class SourceScheduler {
        private static final int WORKERS = 8;
        private static final int LOW_CAP = 6;
        private static final int NON_HIGH_CAP = 7;
        /**
         * 同源排队上限：僵尸租约占着串行位时同源任务会一直堆，堆满后
         * 丢最旧的非 HIGH 任务（多半已被新操作顶替），HIGH（详情/播放）
         * 不丢。被丢任务的 onDropped 负责给等待方回包；没给 onDropped
         * 的靠调用方外层超时收尾。
         */
        static final int MAX_QUEUED_PER_SOURCE = 6;

        private final Object lock = new Object();
        private final ArrayList<Task> queue = new ArrayList<>();
        private final java.util.HashSet<String> runningKeys = new java.util.HashSet<>();
        private final ThreadLocal<String> currentKey = new ThreadLocal<>();
        private int workers;
        private int running;
        private int runningLow;
        private int runningNormal;
        private long sequence;

        SourceScheduler() {
            // 每个实例都注册：被租约挡住的任务靠释放通知叫醒工人，
            // 只通知静态实例时其他实例的任务会一直等下去。
            SPIDER_LEASE.addOnRelease(this::wake);
        }

        Future<?> submit(String sourceKey, int priority, Runnable body) {
            return submit(sourceKey, priority, body, null);
        }

        Future<?> submit(String sourceKey, int priority, Runnable body, Runnable onDropped) {
            Task task;
            Task dropped = null;
            synchronized (lock) {
                task = new Task(sourceKey, priority, sequence++, body, onDropped);
                if (sourceKey != null) {
                    int queued = 0;
                    Task oldestLow = null;
                    Task oldestNormal = null;
                    for (Task other : queue) {
                        if (!sourceKey.equals(other.sourceKey) || other.isCancelled()) continue;
                        queued++;
                        if (other.priority == PRIORITY_LOW
                                && (oldestLow == null || other.sequence < oldestLow.sequence)) {
                            oldestLow = other;
                        } else if (other.priority == PRIORITY_NORMAL
                                && (oldestNormal == null || other.sequence < oldestNormal.sequence)) {
                            oldestNormal = other;
                        }
                    }
                    if (queued >= MAX_QUEUED_PER_SOURCE) {
                        dropped = oldestLow != null ? oldestLow : oldestNormal;
                        if (dropped != null) queue.remove(dropped);
                    }
                }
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
            if (dropped != null) {
                dropped.cancel(false);
                if (dropped.onDropped != null) dropped.onDropped.run();
            }
            return task;
        }

        /** 租约释放后叫醒等待的工人重新挑任务。 */
        void wake() {
            synchronized (lock) {
                lock.notifyAll();
            }
        }

        int queuedCount(String sourceKey) {
            synchronized (lock) {
                int count = 0;
                for (Task task : queue) {
                    if (sourceKey != null && sourceKey.equals(task.sourceKey)
                            && !task.isCancelled()) count++;
                }
                return count;
            }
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
                // 僵尸租约：上一个同源调用取消/超时后还没真停，不放行。
                if (task.sourceKey != null && SPIDER_LEASE.isHeld(task.sourceKey)) continue;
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
            final Runnable onDropped;
            volatile Thread runner;

            Task(String sourceKey, int priority, long sequence, Runnable body, Runnable onDropped) {
                super(body, null);
                this.sourceKey = sourceKey;
                this.priority = priority;
                this.sequence = sequence;
                this.onDropped = onDropped;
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
    private void runSearchSync(String sourceKey, int priority, Runnable body, Runnable onDropped) {
        if (SOURCE_SCHEDULER.isCurrentKey(sourceKey)) {
            body.run();
            return;
        }
        Future<?> task = SOURCE_SCHEDULER.submit(sourceKey, priority, body, onDropped);
        try {
            task.get();
        } catch (java.util.concurrent.CancellationException e) {
            // 排队堆积被丢弃：onDropped 已给等待方回包，这里直接收尾。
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
        // 分类拿到就算成功并缓存，没推荐也一样：不缓存的话每次切接口都重新联网跑 homeContent。
        boolean hasClasses = sortXml.classes != null && sortXml.classes.sortList != null
                && !sortXml.classes.sortList.isEmpty();
        if (!hasClasses && !hasHomeRecVideos(sortXml)) return;
        // 真联网结果：打入缓存时刻并清播种标记，首页据此判断续期。
        sortXml.cachedAtMs = System.currentTimeMillis();
        sortXml.seeded = false;
        attachSortSource(sourceKey, sortXml);
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (!shouldBypassSortCache(sourceKey, sourceBean) && !hasActionSort(sortXml)) {
            synchronized (sortCache) {
                sortCache.put(sourceKey, sortXml);
            }
        }
    }

    /**
     * 冷启动快照播种：不联网窗口内把上次的分类/推荐放进 homeContent 缓存，
     * 随后的 getSort 直接命中缓存，不再发 homeContent（spider 也不用为首页
     * 先初始化；分类/详情请求时照常初始化，副作用只是推迟到真正用时）。
     * 调用方（HomeViewModel）负责判定快照新鲜、分类齐全、站源指纹未变；
     * 这里再守一遍缓存本身的规矩：已有真缓存不覆盖、带 action 的推荐和
     * 豆瓣首源不进缓存（与 cacheSort 一致），不合规矩就返回 false 走原路。
     * 分类深拷贝一份，界面改 filterSelect 不会污染缓存里的那份。
     */
    public static boolean seedSortCache(String sourceKey, List<MovieSort.SortData> sorts,
                                        List<Movie.Video> recommend) {
        if (TextUtils.isEmpty(sourceKey) || sorts == null || sorts.isEmpty()) return false;
        synchronized (sortCache) {
            if (sortCache.containsKey(sourceKey)) return true;
        }
        AbsSortXml sortXml = new AbsSortXml();
        sortXml.classes = new MovieSort();
        sortXml.classes.sortList = new ArrayList<>(sorts.size());
        for (MovieSort.SortData sort : sorts) {
            if (sort == null || TextUtils.isEmpty(sort.id) || TextUtils.isEmpty(sort.name)) return false;
            sortXml.classes.sortList.add(copySort(sort));
        }
        sortXml.videoList = recommend == null ? new ArrayList<>() : new ArrayList<>(recommend);
        if (hasActionSort(sortXml)) return false;
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null || shouldBypassSortCache(sourceKey, sourceBean)) return false;
        // getSort 对这类源在查缓存前就返回空，播种了也命中不了，别白播。
        String name = sourceBean.getName();
        if (name != null && name.length() <= 3 && name.endsWith("搜")) return false;
        // 快照播种：标记 seeded + 播种时刻，首页别把播种当真联网续期。
        sortXml.cachedAtMs = System.currentTimeMillis();
        sortXml.seeded = true;
        attachSortSource(sourceKey, sortXml);
        synchronized (sortCache) {
            // 播种期间真请求可能已经把结果放进来了，以真结果为准。
            if (!sortCache.containsKey(sourceKey)) sortCache.put(sourceKey, sortXml);
        }
        LOG.trace("sort", sourceKey, sourceName(sourceBean), "快照播种",
                "classes=" + sortXml.classes.sortList.size() + " recommend=" + sortXml.videoList.size());
        return true;
    }

    private static MovieSort.SortData copySort(MovieSort.SortData sort) {
        MovieSort.SortData copy = new MovieSort.SortData(sort.id, sort.name);
        copy.sort = sort.sort;
        copy.flag = sort.flag;
        copy.style = sort.style;
        copy.filters = new ArrayList<>();
        if (sort.filters != null) {
            for (MovieSort.SortFilter filter : sort.filters) {
                if (filter == null) continue;
                MovieSort.SortFilter filterCopy = new MovieSort.SortFilter();
                filterCopy.key = filter.key;
                filterCopy.name = filter.name;
                filterCopy.values = filter.values == null
                        ? new LinkedHashMap<>() : new LinkedHashMap<>(filter.values);
                copy.filters.add(filterCopy);
            }
        }
        return copy;
    }

    public static void clearSortCache(String sourceKey) {
        synchronized (sortCache) {
            sortCache.remove(sourceKey);
        }
    }

    public static void clearRuntimeCache() {
        synchronized (sortCache) {
            sortCache.clear();
        }
        extendCache.clear();
    }

    private static AbsSortXml attachSortSource(String sourceKey, AbsSortXml sortXml) {
        if (sortXml != null) {
            sortXml.sourceKey = sourceKey;
        }
        return sortXml;
    }

    private void postSortResult(String sourceKey, AbsSortXml sortXml,
                                RequestFuture<AbsSortXml> request) {
        if (sortXml == null) {
            sortXml = new AbsSortXml();
            // Keep the source-bearing result expected by callers, without
            // disguising a failed request as a successful empty home response.
            sortXml.requestFailed = true;
        }
        request.complete(attachSortSource(sourceKey, sortXml));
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
    public CompletableFuture<AbsSortXml> getSort(final String sourceKey) {
        RequestFuture<AbsSortXml> request = new RequestFuture<>();
        getSort(sourceKey, request);
        return request;
    }

    private void getSort(final String sourceKey, final RequestFuture<AbsSortXml> request) {
        final long startedAt = System.currentTimeMillis();
        LOG.trace("sort", sourceKey, null, "开始", "method=homeContent sourceKey=" + sourceKey);
        if (sourceKey == null) {
            LOG.trace("sort", null, null, "结束", "reason=sourceKey-null elapsedMs=" + (System.currentTimeMillis() - startedAt));
            postSortResult(null, null, request);
            return;
        }

        cancelSort(sourceKey);

        // 优先检查缓存
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null) {
            LOG.i("echo--getSort-source-null--" + sourceKey);
            postSortResult(sourceKey, null, request);
            trace("sort", null, "结束", "reason=source-null elapsedMs=" + (System.currentTimeMillis() - startedAt));
            return;
        }
        trace("sort", sourceBean, "开始", "type=" + sourceBean.getType() + " api=" + safe(sourceBean.getApi()));
        if(sourceBean.getName().length()<=3 && sourceBean.getName().endsWith("搜")){
            postSortResult(sourceKey, null, request);
            return;
        }

        if (!shouldBypassSortCache(sourceKey, sourceBean)) {
            AbsSortXml cached;
            synchronized (sortCache) {
                cached = sortCache.get(sourceKey);
            }
            if (cached != null) {
                attachSortSource(sourceKey, cached);
                postSortResult(sourceKey, cached, request);
                trace("sort", sourceBean, "缓存", summarizeSort(cached) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                return;
            }
        }

        final int type = sourceBean.getType();
        if (usesSpider(sourceBean)) {
            Runnable waitResponse = new Runnable() {
                @Override
                public void run() {
                    Future<String> future = submitSpiderCall(sourceKey, new Callable<String>() {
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
                        // 取消也要完成 future：等待方（HomeViewModel）靠它
                        // 释放请求通道，静默不回会让它等满 30s 超时。
                        future.cancel(true);
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException e) {
                        Throwable cause = e.getCause();
                        LOG.i("echo--getSort-error--" + sourceBean.getKey() + "--" + e.getClass().getSimpleName() + "--" + (cause != null ? cause.getClass().getSimpleName() + ":" + cause.getMessage() : e.getMessage()));
                        LOG.e("SourceViewModel", e);
                    } finally {
                        if (sortJson != null && !Thread.currentThread().isInterrupted()) {
                            final AbsSortXml sortXml = sortJson(sortJson);
                            trace("sort", sourceBean, "解析结果", summarizeSort(sortXml) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            attachSortSource(sourceKey, sortXml);
                            if (sortXml != null && Settings.HOME_REC.get() == 1) {
                                AbsXml absXml = json(null, RESULT_LIST, sortJson, sourceBean.getKey());
                                if (absXml != null && absXml.movie != null && absXml.movie.videoList != null && absXml.movie.videoList.size() > 0) {
                                    sortXml.videoList = absXml.movie.videoList;
                                    postSortResult(sourceKey, sortXml, request);
                                    cacheSort(sourceKey, sortXml);
                                } else {
                                    getHomeRecList(sourceBean, null, new HomeRecCallback() {
                                        @Override
                                        public void done(List<Movie.Video> videos) {
                                            sortXml.recommendFailed = videos == null;
                                            sortXml.videoList = videos;
                                            postSortResult(sourceKey, sortXml, request);
                                            cacheSort(sourceKey, sortXml);
                                        }
                                    });
                                }
                            } else {
                                postSortResult(sourceKey, sortXml, request);
                                cacheSort(sourceKey, sortXml);
                            }
                        } else {
                            trace("sort", sourceBean, "结束", "result=null elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postSortResult(sourceKey, null, request);
                        }
                    }
                }
            };
            Future<?> task = SOURCE_SCHEDULER.submit(sourceKey, PRIORITY_NORMAL, waitResponse, () -> postSortResult(sourceKey, null, request));
            sortTasks.put(sourceKey, task);
            request.onCancel(() -> task.cancel(true));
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
                                sortXml = sortXml(xml);
                            } else if (type == 1) {
                                String json = body;
                                trace("sort", sourceBean, "原始返回 homeContent", json);
                                sortXml = sortJson(json);
                            }
                            trace("sort", sourceBean, "解析结果", summarizeSort(sortXml) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            attachSortSource(sourceKey, sortXml);
                            if (sortXml != null && Settings.HOME_REC.get() == 1 && sortXml.list != null && sortXml.list.videoList != null && sortXml.list.videoList.size() > 0) {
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
                                        postSortResult(sourceKey, finalSortXml, request);
                                        cacheSort(sourceKey, finalSortXml);
                                    }
                                });
                            } else {
                                postSortResult(sourceKey, sortXml, request);
                                cacheSort(sourceKey, sortXml);
                            }
                        }

                        @Override
                        public void onError(int code) {
                            trace("sort", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postSortResult(sourceKey, null, request);
                        }
                    });
        }else if (type == 4) {
            String extend=sourceBean.getExt();
            extend=getFixUrl(extend);
            if(URLEncoder.encode(extend).length()<1000){
                OkGoHelper.GetRequest httpRequest = OkGoHelper.get(sourceBean.getApi())
                        .tag(sourceBean.getKey() + "_sort")
                        .params("filter", "true");
                // 当 extend 不为空且非空字符串时添加参数
                if (extend != null && !extend.isEmpty()) {
                    httpRequest.params("extend", extend);
                }
                httpRequest.execute(new OkGoHelper.StringCallback() {

                            @Override
                            public void onSuccess(String body) {
                                String sortJson  = body;
                                trace("sort", sourceBean, "原始返回 homeContent", sortJson);
                                if (sortJson != null) {
                                    final AbsSortXml sortXml = sortJson(sortJson);
                                    trace("sort", sourceBean, "解析结果", summarizeSort(sortXml) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                                    attachSortSource(sourceKey, sortXml);
                                    if (sortXml != null && Settings.HOME_REC.get() == 1) {
                                        AbsXml absXml = json(null, RESULT_LIST, sortJson, sourceBean.getKey());
                                        if (absXml != null && absXml.movie != null && absXml.movie.videoList != null && absXml.movie.videoList.size() > 0) {
                                            sortXml.videoList = absXml.movie.videoList;
                                        }
                                    }
                                    // Type 4 has no separate homeVideoContent endpoint here.
                                    // An empty recommendation list in its home response is valid.
                                    postSortResult(sourceKey, sortXml, request);
                                    cacheSort(sourceKey, sortXml);
                                } else {
                                    postSortResult(sourceKey, null, request);
                                }
                            }

                            @Override
                            public void onError(int code) {
                                trace("sort", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                                postSortResult(sourceKey, null, request);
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
                            postSortResult(sourceKey, null, request);
                        }

                        @Override
                        public void onResponse(@NonNull Call call, @NonNull okhttp3.Response response) throws IOException {
                            okhttp3.ResponseBody body = response.body();
                            assert body != null;
                            String sortJson = body.string();
                            final AbsSortXml sortXml = sortJson(sortJson);
                            attachSortSource(sourceKey, sortXml);
                            if (sortXml != null && Settings.HOME_REC.get() == 1) {
                                AbsXml absXml = json(null, RESULT_LIST, sortJson, sourceBean.getKey());
                                if (absXml != null && absXml.movie != null && absXml.movie.videoList != null && absXml.movie.videoList.size() > 0) {
                                    sortXml.videoList = absXml.movie.videoList;
                                }
                            }
                            postSortResult(sourceKey, sortXml, request);
                            cacheSort(sourceKey, sortXml);
                        }
                    });
                } catch (Exception ignored) {
                    postSortResult(sourceKey, null, request);
                }
            }
        } else {
            postSortResult(sourceKey, null, request);
        }
    }
    // categoryContent
    public CompletableFuture<AbsXml> getList(MovieSort.SortData sortData, int page) {
        RequestFuture<AbsXml> request = new RequestFuture<>();
        getList(sortData, page, request);
        return request;
    }

    private void getList(MovieSort.SortData sortData, int page,
                         final RequestFuture<AbsXml> request) {
        final long startedAt = System.currentTimeMillis();
        if (sortData == null) {
            LOG.i("echo-getList-sortData-null");
            request.complete(null);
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
                    Future<String> future = submitSpiderCall(homeSourceBean.getKey(), new Callable<String>() {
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
                        // 同 getSort：取消必须完成 future（回 null）释放
                        // HomeViewModel 的 listMutex，否则新分类等满 30s
                        // （日志：beeg 分类取消后 av01 分类请求迟迟不发出）。
                        future.cancel(true);
                        Thread.currentThread().interrupt();
                    } catch (ExecutionException e) {
                        Throwable cause = e.getCause();
                        LOG.i("echo--getList-error--" + homeSourceBean.getKey() + "--" + e.getClass().getSimpleName() + "--" + (cause != null ? cause.getClass().getSimpleName() + ":" + cause.getMessage() : e.getMessage()));
                        LOG.e("SourceViewModel", e);
                    } finally {
                        if (json != null && !Thread.currentThread().isInterrupted()) {
                            trace("list", homeSourceBean, "原始返回 categoryContent", json);
                            json(request, RESULT_LIST, json, homeSourceBean.getKey());
                            trace("list", homeSourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } else {
                            request.complete(null);
                        }
                    }
                }
            }, () -> request.complete(null));
            listTasks.put(homeSourceBean.getKey(), task);
            request.onCancel(() -> task.cancel(true));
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
                                xml(request, RESULT_LIST, xml, homeSourceBean.getKey());
                            } else {
                                String json = body;
                                trace("list", homeSourceBean, "原始返回 categoryContent", json);
                                json(request, RESULT_LIST, json, homeSourceBean.getKey());
                            }
                            trace("list", homeSourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("list", homeSourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            request.complete(null);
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

            OkGoHelper.GetRequest httpRequest = OkGoHelper.get(homeSourceBean.getApi())
                    .tag(homeSourceBean.getKey() + "_list")
                    .params("ac", "detail")
                    .params("filter", "true")
                    .params("t", sortData.id)
                    .params("pg", page)
                    .params("ext", ext);
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                httpRequest.params("extend", extend);
            }
            httpRequest.execute(new OkGoHelper.StringCallback() {

                        @Override
                        public void onSuccess(String body) {
                            String json = body;
                            trace("list", homeSourceBean, "原始返回 categoryContent", json);
                            json(request, RESULT_LIST, json, homeSourceBean.getKey());
                            trace("list", homeSourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("list", homeSourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            request.complete(null);
                        }
                    });

        } else {
            request.complete(null);
        }
    }

    /** Loads a folder/category for a specific source (used by inline search folders). */
    public CompletableFuture<AbsXml> getList(String sourceKey, String id) {
        return getList(sourceKey, id, 1, null);
    }

    /** Loads a category page of one source with extend filters (vod_content category links). */
    public CompletableFuture<AbsXml> getList(String sourceKey, String id, int page,
                                             Map<String, String> filters) {
        RequestFuture<AbsXml> request = new RequestFuture<>();
        getList(sourceKey, id, page, filters, request);
        return request;
    }

    private void getList(String sourceKey, String id, int page, Map<String, String> filters,
                         final RequestFuture<AbsXml> request) {
        final long startedAt = System.currentTimeMillis();
        final SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null || TextUtils.isEmpty(id)) {
            request.complete(null);
            return;
        }
        final int pg = Math.max(page, 1);
        final HashMap<String, String> extendParams = filters == null ? new HashMap<>() : new HashMap<>(filters);
        final int type = sourceBean.getType();
        trace("list", sourceBean, "开始", "method=categoryContent id=" + id + " page=" + pg + " filters=" + extendParams);
        if (usesSpider(sourceBean)) {
            Future<?> task = SOURCE_SCHEDULER.submit(sourceKey, PRIORITY_NORMAL, new Runnable() {
                @Override
                public void run() {
                    Future<String> future = submitSpiderCall(sourceKey, new Callable<String>() {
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
                        if (json != null) {
                            trace("list", sourceBean, "原始返回 categoryContent", json);
                            json(request, RESULT_LIST, json, sourceBean.getKey());
                            trace("list", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } else {
                            request.complete(null);
                        }
                    }
                }
            }, () -> request.complete(null));
            request.onCancel(() -> task.cancel(true));
        } else if (type == 0 || type == 1) {
            OkGoHelper.GetRequest httpRequest = OkGoHelper.get(sourceBean.getApi())
                    .tag(sourceBean.getKey() + "_folder")
                    .params("ac", type == 0 ? "videolist" : "detail")
                    .params("t", id)
                    .params("pg", pg)
                    .params(extendParams);
            if (!extendParams.isEmpty()) {
                httpRequest.params("f", new JSONObject(extendParams).toString());
            }
            httpRequest.execute(new OkGoHelper.StringCallback() {

                @Override
                public void onSuccess(String body) {
                    trace("list", sourceBean, "原始返回 categoryContent", body);
                    if (type == 0) xml(request, RESULT_LIST, body, sourceBean.getKey());
                    else json(request, RESULT_LIST, body, sourceBean.getKey());
                    trace("list", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                }

                @Override
                public void onError(int code) {
                    trace("list", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                    request.complete(null);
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
            OkGoHelper.GetRequest httpRequest = OkGoHelper.get(sourceBean.getApi())
                    .tag(sourceBean.getKey() + "_folder")
                    .params("ac", "detail")
                    .params("filter", "true")
                    .params("t", id)
                    .params("pg", pg)
                    .params("ext", ext);
            if (!TextUtils.isEmpty(extend)) httpRequest.params("extend", extend);
            httpRequest.execute(new OkGoHelper.StringCallback() {

                @Override
                public void onSuccess(String body) {
                    trace("list", sourceBean, "原始返回 categoryContent", body);
                    json(request, RESULT_LIST, body, sourceBean.getKey());
                    trace("list", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                }

                @Override
                public void onError(int code) {
                    trace("list", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                    request.complete(null);
                }
            });
        } else {
            request.complete(null);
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
                    Future<String> future = submitSpiderCall(sourceBean.getKey(), new Callable<String>() {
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
                            AbsXml absXml = json(null, RESULT_LIST, sortJson, sourceBean.getKey());
                            trace("home-rec", sourceBean, "解析结果", summarizeXml(absXml));
                            if (absXml != null && absXml.movie != null && absXml.movie.videoList != null) {
                                callback.done(absXml.movie.videoList);
                            } else {
                                callback.done(null);
                            }
                        } else {
                            callback.done(null);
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
                                absXml = xml(null, RESULT_LIST, xml, sourceBean.getKey());
                            } else {
                                String json = body;
                                trace("home-rec", sourceBean, "原始返回 homeVideoContent", json);
                                absXml = json(null, RESULT_LIST, json, sourceBean.getKey());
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
    public CompletableFuture<AbsXml> getDetail(String sourceKey, String urlid) {
        return getDetail(sourceKey, urlid, false);
    }

    public CompletableFuture<AbsXml> getDetail(String sourceKey, String urlid, boolean fallback) {
        RequestFuture<AbsXml> request = new RequestFuture<>();
        getDetail(sourceKey, urlid, fallback, request);
        return request;
    }

    private void getDetail(String sourceKey, String urlid, boolean fallback,
                           final RequestFuture<AbsXml> request) {
        final long startedAt = System.currentTimeMillis();
        LOG.trace("detail", sourceKey, null, "开始", "method=detailContent id=" + safe(urlid) + " fallback=" + fallback);
        if (TextUtils.isEmpty(urlid)) {
            postDetailError(request, sourceKey, "推送或详情地址为空");
            return;
        }
        if (urlid.startsWith("push://")) {
            try {
                urlid = decodePushUrl(urlid);
            } catch (Exception e) {
                postDetailError(request, sourceKey, "推送地址编码无效");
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
            postDetailError(request, sourceKey, sourceBean == null ? "推送站点已失效，请检查接口配置后重试" : "推送地址为空");
            return;
        }
        if (isPushFallback(sourceKey, sourceBean)) {
            trace("detail", sourceBean, "结束", "push-fallback elapsedMs=" + (System.currentTimeMillis() - startedAt));
            AbsXml data = createPushDetail(urlid, PUSH_FALLBACK);
            data.sourceKey = sourceKey;
            request.complete(data);
            return;
        }
        trace("detail", sourceBean, "开始", "type=" + sourceBean.getType() + " id=" + safe(id));
        int type = sourceBean.getType();
        if (usesSpider(sourceBean)) {
            Future<?> task = SOURCE_SCHEDULER.submit(sourceBean.getKey(), PRIORITY_HIGH, new Runnable() {
                @Override
                public void run() {
                    Future<String> future = submitSpiderCall(sourceBean.getKey(), new Callable<String>() {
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
                        postDetailResponse(request, json, sourceBean, id, false);
                    }
                }
            });
            request.onCancel(() -> task.cancel(true));
        } else if (type == 0 || type == 1|| type == 4) {
            String extend=sourceBean.getExt();
            extend=fallback ? getFixUrl(extend, 6) : getFixUrl(extend);

            OkGoHelper.GetRequest httpRequest = OkGoHelper.get(sourceBean.getApi())
                    .tag("detail")
                    .params("ac", type == 0 ? "videolist" : "detail")
                    .params("ids", id);
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                httpRequest.params("extend", extend);
            }
            httpRequest.execute(new OkGoHelper.StringCallback() {


                        @Override
                        public void onSuccess(String body) {
                            if (type == 0) {
                                String xml = body;
                                trace("detail", sourceBean, "原始返回 detailContent", xml);
                                postDetailResponse(request, xml, sourceBean, id, true);
                            } else {
                                String json = body;
                                trace("detail", sourceBean, "原始返回 detailContent", json);
                                postDetailResponse(request, json, sourceBean, id, false);
                            }
                            trace("detail", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("detail", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postDetailResponse(request, "", sourceBean, id, false);
                        }
                    });
        } else {
            AbsXml data = new AbsXml();
            data.sourceKey = sourceKey;
            request.complete(data);
        }
    }

    private void postDetailError(RequestFuture<AbsXml> request, String sourceKey, String message) {
        AbsXml data = new AbsXml();
        data.sourceKey = sourceKey;
        data.msg = message;
        request.complete(data);
    }

    private void postDetailResponse(RequestFuture<AbsXml> request, String text, SourceBean source,
                                    String id, boolean xmlFormat) {
        AbsXml data = xmlFormat ? xml(null, RESULT_DETAIL, text, source.getKey())
                : json(null, RESULT_DETAIL, text, source.getKey());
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
        SOURCE_SCHEDULER.submit(source.getKey(), PRIORITY_HIGH, () -> {
            // 调用方已取消/超时就别再跑 checkPush 的推送解析网络请求。
            if (!request.isCancelled()) {
                request.complete(resolvePushDetails ? checkPush(resolved) : resolved);
            }
        });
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

    public CompletableFuture<JSONObject> action(String sourceKey, String action) {
        RequestFuture<JSONObject> request = new RequestFuture<>();
        action(sourceKey, action, request);
        return request;
    }

    private void action(String sourceKey, String action,
                        final RequestFuture<JSONObject> request) {
        LOG.trace("action", sourceKey, null, "开始", "action=" + safe(action));
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null || action == null) {
            request.complete(null);
            return;
        }
        if (usesSpider(sourceBean)) {
            Future<?> task = SOURCE_SCHEDULER.submit(sourceKey, PRIORITY_HIGH, new Runnable() {
                @Override
                public void run() {
                    // 直跑改内层 executor+租约+超时：action 挂住不再堵死
                    // 调度工人，超时放弃后僵尸真停前同源不放行下一个。
                    Future<String> call = submitSpiderCall(sourceKey, () -> {
                        Spider sp = ApiConfig.get().getCSP(sourceBean);
                        return sp.action(action);
                    });
                    try {
                        String json = call.get(30, TimeUnit.SECONDS);
                        trace("action", sourceBean, "原始返回 action", json);
                        request.complete(TextUtils.isEmpty(json) ? null : new JSONObject(json));
                    } catch (TimeoutException e) {
                        call.cancel(true);
                        trace("action", sourceBean, "异常", "timeout");
                        request.complete(null);
                    } catch (InterruptedException e) {
                        call.cancel(true);
                        Thread.currentThread().interrupt();
                        request.complete(null);
                    } catch (Throwable th) {
                        Throwable cause = th instanceof ExecutionException && th.getCause() != null
                                ? th.getCause() : th;
                        trace("action", sourceBean, "异常", cause.getClass().getSimpleName() + ":" + safe(cause.getMessage()));
                        LOG.e("SourceViewModel", cause);
                        request.complete(null);
                    }
                }
            }, () -> request.complete(null));
            request.onCancel(() -> task.cancel(true));
        } else {
            request.complete(null);
        }
    }

    // searchContent
    public CompletableFuture<AbsXml> getDetailFallbackSearch(String sourceKey, String wd,
                                                             String searchToken) {
        return getDetailFallbackSearch(sourceKey, wd, searchToken, false);
    }

    /** urgent=true 是用户正等着的详情回退快搜，提级 NORMAL，不排在整轮搜索后面。 */
    public CompletableFuture<AbsXml> getDetailFallbackSearch(String sourceKey, String wd,
                                                             String searchToken, boolean urgent) {
        return getDetailFallbackSearch(sourceKey, wd, searchToken, urgent, 1);
    }

    /** pg 为搜索页码（1 起）：爬虫走三参 searchContent，T0/T1/T4 带 pg 参数。 */
    public CompletableFuture<AbsXml> getDetailFallbackSearch(String sourceKey, String wd,
                                                             String searchToken, boolean urgent, int pg) {
        RequestFuture<AbsXml> request = new RequestFuture<>();
        getSearch(sourceKey, wd, searchToken, request, "detail_fallback_search",
                urgent ? PRIORITY_NORMAL : PRIORITY_LOW, Math.max(1, pg));
        return request;
    }

    private void getSearch(String sourceKey, String wd, String searchToken,
                           RequestFuture<AbsXml> request, String requestTag, int priority, int pg) {
        final long startedAt = System.currentTimeMillis();
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        if (sourceBean == null) {
            postEmptySearchResult(request, sourceKey, searchToken);
            return;
        }
        int type = sourceBean.getType();
        trace("search", sourceBean, "开始", "method=searchContent wd=" + safe(wd) + " quick=false requestTag=" + requestTag);
        if (usesSpider(sourceBean)) {
            // 同步调用进同一调度（同源串行/跨源并行/低优先级），调用方等结果；
            // 内层 executor+租约+25s 超时（与网关 SearchTimeoutMs 对齐）：
            // 搜索挂住不再堵死调度工人和调用方线程，超时放弃后僵尸真停
            // 前同源不放行下一个。搜索作用域标记在真正跑 spider 的内层
            // 线程上打，登记才对得上。
            runSearchSync(sourceKey, priority, () -> {
                Future<String> call = submitSpiderCall(sourceKey, () -> {
                    String previousScope = Spider.beginSearchScope(sourceKey);
                    try {
                        Spider sp = ApiConfig.get().getCSP(sourceBean);
                        return sp.searchContent(wd, false, String.valueOf(pg));
                    } finally {
                        Spider.endSearchScope(previousScope);
                    }
                });
                try {
                    String search = call.get(25, TimeUnit.SECONDS);
                    trace("search", sourceBean, "原始返回 searchContent", search);
                    json(request, RESULT_SEARCH,
                            TextUtils.isEmpty(search) ? "" : search,
                            sourceBean.getKey(), searchToken);
                } catch (TimeoutException e) {
                    call.cancel(true);
                    LOG.i("echo--getSearch-timeout--" + sourceKey);
                    json(request, RESULT_SEARCH, "", sourceBean.getKey(), searchToken);
                } catch (InterruptedException e) {
                    call.cancel(true);
                    Thread.currentThread().interrupt();
                    json(request, RESULT_SEARCH, "", sourceBean.getKey(), searchToken);
                } catch (Throwable th) {
                    LOG.e("SourceViewModel", th);
                    json(request, RESULT_SEARCH, "", sourceBean.getKey(), searchToken);
                }
            }, () -> postEmptySearchResult(request, sourceKey, searchToken));
        } else if (type == 0 || type == 1) {
            OkGoHelper.get(sourceBean.getApi())
                    .params("wd", wd)
                    .params("pg", String.valueOf(pg))
                    .params(type == 1 ? "ac" : null, type == 1 ? "detail" : null)
                    .tag(requestTag + "|" + sourceKey)
                    .execute(new OkGoHelper.StringCallback() {

                        @Override
                        public void onSuccess(String body) {
                            if (type == 0) {
                                String xml = body;
                                trace("search", sourceBean, "原始返回 searchContent", xml);
                                xml(request, RESULT_SEARCH, xml, sourceBean.getKey(), searchToken);
                            } else {
                                String json = body;
                                trace("search", sourceBean, "原始返回 searchContent", json);
                                json(request, RESULT_SEARCH, json, sourceBean.getKey(), searchToken);
                            }
                            trace("search", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        }

                        @Override
                        public void onError(int code) {
                            trace("search", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                            postEmptySearchResult(request, sourceBean.getKey(), searchToken);
                        }
                    });
        }else if (type == 4) {
            final String searchWd = wd;
            httpPrepareThreadPool.execute(new Runnable() {
                @Override
                public void run() {
            String extend=sourceBean.getExt();
            extend=getFixUrlDirect(extend);
            OkGoHelper.GetRequest httpRequest = OkGoHelper.get(sourceBean.getApi())
                    .tag(requestTag + "|" + sourceKey)
                    .params("wd", searchWd)
                    .params("pg", String.valueOf(pg))
                    .params("ac" ,"detail")
                    .params("quick" ,"false");
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                httpRequest.params("extend", extend);
            }
            httpRequest.execute(new OkGoHelper.StringCallback() {

                    @Override
                    public void onSuccess(String body) {
                            String json = body;
                            trace("search", sourceBean, "原始返回 searchContent", json);
                            json(request, RESULT_SEARCH, json, sourceBean.getKey(), searchToken);
                            trace("search", sourceBean, "解析完成", "elapsedMs=" + (System.currentTimeMillis() - startedAt));
                    }

                    @Override
                    public void onError(int code) {
                        LOG.i("echo-t4 search-onError");
                        trace("search", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        postEmptySearchResult(request, sourceBean.getKey(), searchToken);
                    }
                });
                }
            });
        } else {
            postEmptySearchResult(request, sourceBean.getKey(), searchToken);
        }
    }
    // playerContent
    public CompletableFuture<JSONObject> getPlay(String sourceKey, String playFlag,
                                                 String progressKey, String url, String subtitleKey) {
        RequestFuture<JSONObject> request = new RequestFuture<>();
        getPlay(sourceKey, playFlag, progressKey, url, subtitleKey, request);
        return request;
    }

    private void getPlay(String sourceKey, String playFlag, String progressKey, String url,
                         String subtitleKey, final RequestFuture<JSONObject> request) {
        final long startedAt = System.currentTimeMillis();
        if (!resolvePushDetails && url != null && url.startsWith("push://")) {
            try {
                JSONObject redirect = new JSONObject();
                redirect.put("url", url);
                redirect.put("parse", 0);
                redirect.put("flag", playFlag);
                postPlayResult(request, redirect);
            } catch (JSONException e) {
                postPlayResult(request, null);
            }
            return;
        }
        SourceBean sourceBean = ApiConfig.get().getSource(sourceKey);
        LOG.trace("play", sourceKey, null, "开始", "method=playerContent flag=" + safe(playFlag) + " url=" + safe(url));
        boolean pushFallback = isPushFallback(sourceKey, sourceBean);
        PushUrl pushUrl = pushFallback ? parsePushUrl(url) : createPushUrl(url);
        String requestUrl = pushUrl.url;
        if (pushFallback) {
            trace("play", sourceBean, "结束", "push-fallback elapsedMs=" + (System.currentTimeMillis() - startedAt));
            postPlayResult(request, createPushPlayResult(url, pushUrl, progressKey, subtitleKey, playFlag));
            return;
        }
        if (sourceBean == null) {
            postPlayResult(request, null);
            return;
        }
        JSONObject pushFallbackResult = sourceBean.isPush() && isDirectPushVideo(requestUrl)
                ? createDirectPlayResult(url, pushUrl, progressKey, subtitleKey, playFlag) : null;
        int type = sourceBean.getType();
        if (usesSpider(sourceBean)) {
            Future<?> task = SOURCE_SCHEDULER.submit(sourceBean.getKey(), PRIORITY_HIGH, new Runnable() {
                @Override
                public void run() {
                    Future<String> future = submitSpiderCall(sourceBean.getKey(), new Callable<String>() {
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
                                postPlayResult(request, createDirectPlayResult(url, pushUrl, progressKey, subtitleKey, playFlag));
                            } else {
                                postPlayResult(request, result);
                            }
                            trace("play", sourceBean, "解析结果", "json=" + result.toString() + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } else {
                            postPlayResult(request, pushFallbackResult);
                        }
                    } catch (TimeoutException e) {
                        // 如果超时了，处理超时逻辑
                        LOG.i("echo--getPlay--timeout");
                        future.cancel(true);
                        postPlayResult(request, pushFallbackResult);
                    } catch (Exception e) {
                        // 捕获其他异常
                        LOG.i("echo--getPlay--error: " + e.getMessage());
                            trace("play", sourceBean, "异常", e.getClass().getSimpleName() + ":" + safe(e.getMessage()) + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        postPlayResult(request, pushFallbackResult);
                    } finally {
                    }
                }
            });
            request.onCancel(() -> task.cancel(true));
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
                postPlayResult(request, result);
            } catch (Throwable th) {
                LOG.e("SourceViewModel", th);
                postPlayResult(request, pushFallbackResult);
            }
        } else if (type == 4) {
            String extend=sourceBean.getExt();
            extend=getFixUrl(extend);

            OkGoHelper.GetRequest httpRequest = OkGoHelper.get(sourceBean.getApi())
                    .tag("play")
                    .params("play", requestUrl)
                    .params("flag" ,playFlag);
            // 当 extend 不为空且非空字符串时添加参数
            if (extend != null && !extend.isEmpty()) {
                httpRequest.params("extend", extend);
            }
            httpRequest.execute(new OkGoHelper.StringCallback() {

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
                            postPlayResult(request, result);
                            trace("play", sourceBean, "解析结果", result.toString() + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        } catch (Throwable th) {
                            LOG.e("SourceViewModel", th);
                            postPlayResult(request, pushFallbackResult);
                        }
                    }

                    @Override
                    public void onError(int code) {
                        trace("play", sourceBean, "异常", "http=" + code + " elapsedMs=" + (System.currentTimeMillis() - startedAt));
                        postPlayResult(request, pushFallbackResult);
                    }
                });
        }else {
            postPlayResult(request, pushFallbackResult);
        }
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

    // 旧版靠 playRequestSeq + 主线程 setValue 丢同实例的过期播放结果；
    // 现在每次 getPlay 一份 future，旧结果完成不了新请求，序号守卫整删。
    private void postPlayResult(RequestFuture<JSONObject> request, JSONObject result) {
        request.complete(result);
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

    private AbsSortXml sortJson(String json) {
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

    // XML 源解析走手写 XmlPullParser（XmlSourceParser），不再用反射库：
    // 未知元素忽略、空 int 记 0、畸形保留已读部分，语义见该类注释。
    private AbsSortXml sortXml(String xml) {
        try {
            return XmlSourceParser.parseSort(xml);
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
                        if (urlInfo.urls == null) urlInfo.urls = "";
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
            // 直跑也要进租约+内层超时：外层 checkPush 15s 放弃后僵尸
            // 不能和同源下一个请求并发跑同一 spider。直跑不经调度器
            // 排队，租约被僵尸占着时直接放弃这次推送解析。
            if (SPIDER_LEASE.isHeld(source.getKey())) {
                throw new IllegalStateException("push source busy: " + source.getKey());
            }
            final SourceBean pushSource = source;
            Future<String> call = submitSpiderCall(pushSource.getKey(),
                    () -> ApiConfig.get().getCSP(pushSource).detailContent(ids));
            String detailJson;
            try {
                detailJson = call.get(15, TimeUnit.SECONDS);
            } catch (TimeoutException e) {
                call.cancel(true);
                throw e;
            }
            data = json(null, RESULT_DETAIL, detailJson, source.getKey());
        } else if (source.getType() == 0 || source.getType() == 1 || source.getType() == 4) {
            OkGoHelper.GetRequest request = OkGoHelper.get(source.getApi())
                    .params("ac", source.getType() == 0 ? "videolist" : "detail")
                    .params("ids", url);
            if (!TextUtils.isEmpty(source.getExt())) request.params("extend", getFixUrlDirect(source.getExt()));
            try (okhttp3.Response response = request.execute()) {
                okhttp3.ResponseBody responseBody = response.body();
                String body = responseBody == null ? "" : responseBody.string();
                data = source.getType() == 0 ? xml(null, RESULT_DETAIL, body, source.getKey())
                    : json(null, RESULT_DETAIL, body, source.getKey());
            }
        }
        } catch (Exception e) {
            if (!containsHttpPushUrl(url)) throw e;
        }
        if (!hasPlayableDetail(data) && containsHttpPushUrl(url)) return createPushDetail(url, PUSH_FALLBACK);
        return data;
    }
    private AbsXml xml(RequestFuture<AbsXml> request, int requestKind, String xml, String sourceKey) {
        return xml(request, requestKind, xml, sourceKey, "");
    }

    private AbsXml xml(RequestFuture<AbsXml> request, int requestKind, String xml,
                       String sourceKey, String searchToken) {
        try {
            AbsXml data = XmlSourceParser.parseList(xml);
            if (data == null) {
                throw new IllegalStateException("XML parse failed");
            }
            absXml(data, sourceKey, searchToken);
            trace("parse", ApiConfig.get().getSource(sourceKey), "XML解析结果", summarizeXml(data));
            if (request != null) {
                if (requestKind == RESULT_DETAIL) {
                    data = checkPush(data);
                }
                request.complete(data);
            }
            return data;
        } catch (Exception e) {
            LOG.trace("parse", sourceKey, null, "XML解析异常", e.getClass().getSimpleName() + ":" + safe(e.getMessage()));
            if (request != null && requestKind == RESULT_SEARCH) {
                postEmptySearchResult(request, sourceKey, searchToken);
            } else if (request != null) {
                if (requestKind == RESULT_DETAIL) {
                    AbsXml data = new AbsXml();
                    data.sourceKey = sourceKey;
                    request.complete(data);
                } else {
                    request.complete(null);
                }
            }
            return null;
        }
    }

    private AbsXml json(RequestFuture<AbsXml> request, int requestKind, String json, String sourceKey) {
        return json(request, requestKind, json, sourceKey, "");
    }

    private AbsXml json(RequestFuture<AbsXml> request, int requestKind, String json,
                        String sourceKey, String searchToken) {
        try {
            AbsJson absJson = gson.fromJson(json, new TypeToken<AbsJson>() {
            }.getType());
            AbsXml data = absJson.toAbsXml();
            absXml(data, sourceKey, searchToken);
            trace("parse", ApiConfig.get().getSource(sourceKey), "JSON解析结果", summarizeXml(data));
            if (request != null) {
                if (requestKind == RESULT_DETAIL) {
                    data = checkPush(data);
                }
                request.complete(data);
            }
            return data;
        } catch (Exception e) {
            LOG.trace("parse", sourceKey, null, "JSON解析异常", e.getClass().getSimpleName() + ":" + safe(e.getMessage()));
            if (request != null && requestKind == RESULT_SEARCH) {
                postEmptySearchResult(request, sourceKey, searchToken);
            } else if (request != null) {
                if (requestKind == RESULT_DETAIL) {
                    AbsXml data = new AbsXml();
                    data.sourceKey = sourceKey;
                    request.complete(data);
                } else {
                    request.complete(null);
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

    private void postEmptySearchResult(RequestFuture<AbsXml> request, String sourceKey,
                                       String searchToken) {
        AbsXml data = new AbsXml();
        data.sourceKey = sourceKey;
        data.searchToken = searchToken;
        if (request != null) {
            // 旧版搜索结果切主线程 setValue 是为了让多源回包按到达序进
            // LiveData；现在完成顺序即 await 恢复顺序（界面层在主线程
            // 协程里收，谁先回谁先显），不再绕主线程 Handler。
            request.complete(data);
        }
    }
}
