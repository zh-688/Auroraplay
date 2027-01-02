package com.github.tvbox.osc.player.danmu;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;

import com.github.tvbox.osc.api.DanmakuApi;
import com.github.tvbox.osc.bean.Danmu;
import com.github.tvbox.osc.player.MyVideoView;
import com.github.tvbox.osc.util.DanmuHelper;
import com.github.tvbox.osc.util.LOG;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;


/**
 * 弹幕控制入口（逐帧引擎）：加载、解析在后台一次做完（整集，不再分批），交给
 * {@link FrameDanmakuView}；时钟由弹幕层自己跟着播放器走，这里不需要等起播再 prepare。
 */
public class FrameDanmuController {

    public interface LoadCallback {
        void onFailed();

        /** 解析完成后的实际条数，壳层用它弹“已加载 N 条弹幕”。 */
        default void onLoaded(int count) {
        }
    }

    /** danmaku 地址是否为 WS 实时弹幕：ws:// 或 wss://，允许 danmaku: 前缀 */
    public static boolean isWsDanmakuUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        String trimmed = url.trim();
        if (trimmed.startsWith("danmaku:")) {
            trimmed = trimmed.substring("danmaku:".length()).trim();
        }
        return trimmed.startsWith("ws://") || trimmed.startsWith("wss://");
    }

    private final MyVideoView videoView;
    private final DanmuStateListener listener;
    private final FrameDanmakuView view;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AtomicInteger loadSeq = new AtomicInteger();
    private ExecutorService executor;
    /** 当前加载的取消令牌 + 任务：切集/关闭时取消 HTTP 调用并中断任务，
     *  单线程池不再被旧集的同步请求堵住约 40 秒排队。 */
    private volatile LoadToken loadToken;
    private volatile Future<?> loadFuture;

    private static final class LoadToken implements Parser.CancelChecker {
        private volatile boolean cancelled;
        private volatile okhttp3.Call call;

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public void registerCall(okhttp3.Call call) {
            this.call = call;
            if (cancelled) call.cancel();
        }

        void cancel() {
            cancelled = true;
            okhttp3.Call current = call;
            if (current != null) current.cancel();
        }
    }

    private void cancelLoad() {
        LoadToken token = loadToken;
        if (token != null) token.cancel();
        Future<?> future = loadFuture;
        if (future != null) future.cancel(true);
    }
    private String danmuText = "";
    private String danmuTitle = "";
    private String danmuEpisode = "";
    private boolean liveMode;
    private volatile long timeOffsetMs;
    /** 弹幕开着但还没加载（关掉再打开、加载被关闭打断）：下一次 startIfReady 补上 */
    private boolean pendingLoad;
    /**
     * 最近一次成功解析的弹幕与它对应的原文：关掉再打开直接复用，
     * 不重复下载+解析整集。check 换原文/reset 时失效。
     */
    private FrameComments loadedComments;
    private String loadedText = "";
    /** 解析时生效的显示类型开关掩码：FrameComments.build 已按开关过滤，
     *  开关变了复用旧结果会让新开关不生效（关掉再打开也不行），必须重载。 */
    private int loadedShowMask = -1;
    private int pendingShowMask = -1;

    private static int showMask() {
        return (DanmuHelper.isShowScroll() ? 1 : 0)
                | (DanmuHelper.isShowBottom() ? 2 : 0)
                | (DanmuHelper.isShowTop() ? 4 : 0)
                | (DanmuHelper.isShowReverse() ? 8 : 0);
    }

    private boolean canReuseLoaded() {
        return loadedComments != null && danmuText.equals(loadedText)
                && loadedShowMask == showMask();
    }

    private LoadCallback loadCallback;
    public volatile int lastDanmakuCount;
    public volatile int liveDanmakuCount;

    public FrameDanmuController(MyVideoView videoView, DanmuStateListener listener, FrameDanmakuView view) {
        this.videoView = videoView;
        this.listener = listener;
        this.view = view;
        view.setPlaybackSource(new FrameDanmakuView.PlaybackSource() {
            @Override
            public long positionMs() {
                return videoView == null ? 0L : Math.max(0L, videoView.getCurrentPosition() + (liveMode ? 0L : timeOffsetMs));
            }

            @Override
            public boolean isPlaying() {
                return videoView != null && videoView.isPlaying()
                        && videoView.getCurrentPlayState() != MyVideoView.STATE_BUFFERING;
            }

            @Override
            public float speed() {
                return videoView == null ? 1f : videoView.getSpeed();
            }
        });
        if (videoView != null) {
            videoView.setDanmuSeekListener(view::notifySeek);
            videoView.setDanmuPlaybackListener(new MyVideoView.DanmuPlaybackListener() {
                @Override
                public void onDanmuPlay() {
                    view.notifyPlay();
                }

                @Override
                public void onDanmuPause() {
                    view.notifyPause();
                }

                @Override
                public void onDanmuSpeed(float speed) {
                    view.notifySpeed(speed);
                }

                @Override
                public void onDanmuRelease() {
                    view.notifyPause();
                }
            });
        }
        view.setConfig(FrameConfig.fromSettings());
        view.setVisibility(View.GONE);
    }

    // ------------------------------------------------------------------ 加载

    public void check(String danmu, String title, String episode) {
        check(danmu, title, episode, null);
    }

    public void check(String danmu, String title, String episode, LoadCallback callback) {
        DanmakuApi.cancel();
        cancelLoad();
        loadSeq.incrementAndGet();
        loadCallback = callback;
        danmuText = TextUtils.isEmpty(danmu) ? "" : danmu.trim();
        danmuTitle = TextUtils.isEmpty(title) ? "" : title;
        danmuEpisode = TextUtils.isEmpty(episode) ? "" : episode;
        liveMode = isWsDanmakuUrl(danmuText);
        liveDanmakuCount = 0;
        pendingLoad = false;
        if (!danmuText.equals(loadedText)) {
            loadedComments = null;
            loadedText = "";
        }
        view.clearContent();
        view.setConfig(FrameConfig.fromSettings());
        boolean hasDanmu = !TextUtils.isEmpty(danmuText);
        if (listener != null) listener.setHasDanmu(hasDanmu);
        if (!hasDanmu || !DanmuHelper.isOpen()) {
            view.setVisibility(View.GONE);
            return;
        }
        if (liveMode) {
            view.setLiveMode();
            view.setVisibility(View.VISIBLE);
            return;
        }
        if (canReuseLoaded()) {
            view.setConfig(FrameConfig.fromSettings());
            view.setComments(loadedComments);
            view.setVisibility(View.VISIBLE);
            LoadCallback pending = loadCallback;
            loadCallback = null;
            if (pending != null) pending.onLoaded(loadedComments.size);
            return;
        }
        load(danmuText);
    }

    private void load(String danmu) {
        if (TextUtils.isEmpty(danmu)) return;
        pendingLoad = false;
        pendingShowMask = showMask();
        cancelLoad();
        final int seq = loadSeq.incrementAndGet();
        if (executor == null || executor.isShutdown()) executor = Executors.newSingleThreadExecutor();
        LOG.i("echo-danmu(frame) load title: " + danmuTitle + ", episode: " + danmuEpisode
                + ", source: " + summary(danmu));
        final LoadToken token = new LoadToken();
        loadToken = token;
        final Parser.CancelChecker cancel = new Parser.CancelChecker() {
            @Override
            public boolean isCancelled() {
                return token.isCancelled() || seq != loadSeq.get();
            }

            @Override
            public void registerCall(okhttp3.Call call) {
                token.registerCall(call);
            }
        };
        loadFuture = executor.submit(() -> {
            FrameComments data;
            int sourceCount = 0;
            try {
                String content = Parser.loadSource(danmu, cancel);
                if (cancel.isCancelled()) return;
                Danmu parsed = Danmu.fromXml(content, 0, cancel::isCancelled);
                if (cancel.isCancelled()) return;
                sourceCount = parsed.getData().size();
                data = FrameComments.build(parsed.getData(), cancel);
            } catch (Throwable th) {
                LOG.e("echo-danmu(frame) parse error: " + th.getMessage());
                data = FrameComments.empty();
            }
            if (cancel.isCancelled()) return;
            final FrameComments result = data;
            final int resultSourceCount = sourceCount;
            main.post(() -> onLoaded(seq, result, resultSourceCount));
        });
    }

    private void onLoaded(int seq, FrameComments data, int sourceCount) {
        if (seq != loadSeq.get()) return;
        lastDanmakuCount = data.size;
        LOG.i("echo-danmu(frame) parsed count: " + data.size);
        LoadCallback callback = loadCallback;
        loadCallback = null;
        if (data.size <= 0) {
            view.setVisibility(View.GONE);
            if (callback != null) {
                if (sourceCount > 0) callback.onLoaded(0);
                else callback.onFailed();
            }
            return;
        }
        // 先留存解析结果：加载期间被关掉时重开直接复用，不再整集重下；
        // 回调照常通知（上层据此知道这条弹幕是好的）
        loadedComments = data;
        loadedText = danmuText;
        loadedShowMask = pendingShowMask;
        if (!DanmuHelper.isOpen()) {
            pendingLoad = true;
            if (callback != null) callback.onLoaded(data.size);
            return;
        }
        view.setConfig(FrameConfig.fromSettings());
        view.setComments(data);
        view.setVisibility(View.VISIBLE);
        if (callback != null) callback.onLoaded(data.size);
    }

    public void startIfReady() {
        if (pendingLoad && !liveMode && !TextUtils.isEmpty(danmuText) && DanmuHelper.isOpen()) {
            if (canReuseLoaded()) {
                pendingLoad = false;
                view.setConfig(FrameConfig.fromSettings());
                view.setComments(loadedComments);
                view.setVisibility(View.VISIBLE);
            } else {
                load(danmuText);
            }
        }
        view.notifyPlay();
    }

    // ------------------------------------------------------------------ 实时弹幕

    public void addLiveDanmaku(String content, int mode, int color, float fontSize) {
        if (!liveMode || !DanmuHelper.isOpen()) return;
        String text = content == null ? "" : content.trim();
        if (text.isEmpty()) return;
        int type;
        switch (mode) {
            case 4: type = FrameComments.TYPE_BOTTOM; break;
            case 5: type = FrameComments.TYPE_TOP; break;
            case 6: type = FrameComments.TYPE_REVERSE; break;
            case 7: return; // 简报里没有高级弹幕的运动参数
            default: type = FrameComments.TYPE_SCROLL; break;
        }
        if (type == FrameComments.TYPE_BOTTOM && !DanmuHelper.isShowBottom()) return;
        if (type == FrameComments.TYPE_TOP && !DanmuHelper.isShowTop()) return;
        if (type == FrameComments.TYPE_SCROLL && !DanmuHelper.isShowScroll()) return;
        if (type == FrameComments.TYPE_REVERSE && !DanmuHelper.isShowReverse()) return;
        int argb = 0xFF000000 | (color == 0 ? 0xFFFFFF : (color & 0xFFFFFF));
        view.addLive(text, type, argb, fontSize > 0 ? fontSize : 25f);
        liveDanmakuCount++;
        if (view.getVisibility() != View.VISIBLE) view.setVisibility(View.VISIBLE);
    }

    public void setTimeOffset(long offsetMs) {
        timeOffsetMs = offsetMs;
        long positionMs = videoView == null ? 0L
                : Math.max(0L, videoView.getCurrentPosition() + (liveMode ? 0L : offsetMs));
        view.notifySeek(positionMs);
    }

    // ------------------------------------------------------------------ 设置

    public void applySettings(boolean reload) {
        if (!DanmuHelper.isOpen()) {
            close();
            if (listener != null) listener.setHasDanmu(!TextUtils.isEmpty(danmuText));
            return;
        }
        view.setConfig(FrameConfig.fromSettings());
        if (reload && !liveMode && !TextUtils.isEmpty(danmuText)) {
            loadedComments = null;
            loadedText = "";
            load(danmuText);
        }
    }

    public void applyStyleSettings() {
        view.setConfig(FrameConfig.fromSettings());
    }

    public void applyLiveSettings(int maxLine, float speed, float alpha, float scale, int stroke, int margin) {
        view.setConfig(FrameConfig.of(maxLine, speed, alpha, scale, stroke, margin));
    }

    // ------------------------------------------------------------------ 开关与释放

    public boolean toggle() {
        boolean next = !DanmuHelper.isOpen();
        DanmuHelper.setOpen(next);
        if (next) {
            if (TextUtils.isEmpty(danmuText)) return true;
            view.setConfig(FrameConfig.fromSettings());
            if (liveMode) {
                view.setLiveMode();
                view.setVisibility(View.VISIBLE);
            } else if (canReuseLoaded()) {
                // 关掉再打开：复用已解析内容，不重复请求弹幕接口
                pendingLoad = false;
                view.setComments(loadedComments);
                view.setVisibility(View.VISIBLE);
            } else {
                load(danmuText);
            }
        } else {
            close();
        }
        return next;
    }

    private void close() {
        DanmakuApi.cancel();
        cancelLoad();
        loadSeq.incrementAndGet();
        // 在途加载的回调一并作废：不清的话下一次加载完成会误触发旧回调
        // （旧集的失败回滚/成功提示串到新一轮）
        loadCallback = null;
        pendingLoad = !TextUtils.isEmpty(danmuText) && !liveMode;
        view.clearContent();
        view.setVisibility(View.GONE);
    }

    public void reset() {
        DanmakuApi.cancel();
        cancelLoad();
        loadSeq.incrementAndGet();
        danmuText = "";
        danmuTitle = "";
        danmuEpisode = "";
        liveMode = false;
        pendingLoad = false;
        loadCallback = null;
        loadedComments = null;
        loadedText = "";
        liveDanmakuCount = 0;
        if (listener != null) listener.setHasDanmu(false);
        view.clearContent();
        view.setVisibility(View.GONE);
    }

    public void destroy() {
        reset();
        if (videoView != null) {
            videoView.setDanmuSeekListener(null);
            videoView.setDanmuPlaybackListener(null);
        }
        view.setPlaybackSource(null);
        view.release();
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private static String summary(String danmu) {
        if (danmu.startsWith("http") || danmu.startsWith("file")) {
            int query = danmu.indexOf('?');
            return query >= 0 ? danmu.substring(0, query) : danmu;
        }
        return "inline xml length=" + danmu.length();
    }
}
