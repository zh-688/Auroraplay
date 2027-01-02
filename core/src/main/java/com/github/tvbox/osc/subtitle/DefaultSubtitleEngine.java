/*
 *                       Copyright (C) of Avery
 *
 *                              _ooOoo_
 *                             o8888888o
 *                             88" . "88
 *                             (| -_- |)
 *                             O\  =  /O
 *                          ____/`- -'\____
 *                        .'  \\|     |//  `.
 *                       /  \\|||  :  |||//  \
 *                      /  _||||| -:- |||||-  \
 *                      |   | \\\  -  /// |   |
 *                      | \_|  ''\- -/''  |   |
 *                      \  .-\__  `-`  ___/-. /
 *                    ___`. .' /- -.- -\  `. . __
 *                 ."" '<  `.___\_<|>_/___.'  >'"".
 *                | | :  `- \`.;`\ _ /`;.`/ - ` : | |
 *                \  \ `-.   \_ __\ /__ _/   .-` /  /
 *           ======`-.____`-.___\_____/___.-`____.-'======
 *                              `=- -='
 *           ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
 *              Buddha bless, there will never be bug!!!
 */

package com.github.tvbox.osc.subtitle;

import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import androidx.annotation.Nullable;
import android.text.TextUtils;
import android.util.Log;

import com.github.tvbox.osc.base.App;
import com.github.tvbox.osc.subtitle.model.Subtitle;
import com.github.tvbox.osc.util.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import androidx.media3.common.Player;

/**
 * @author AveryZhong.
 */

public class DefaultSubtitleEngine implements SubtitleEngine {
    private static final String TAG = DefaultSubtitleEngine.class.getSimpleName();
    private static final int MSG_REFRESH = 0x888;
    private static final int REFRESH_INTERVAL = 100;

    private Handler mWorkHandler;
    @Nullable
    private List<Subtitle> mSubtitles;
    private int loadGeneration;
    private UIRenderTask mUIRenderTask;
    private Player mMediaPlayer;
    private OnSubtitlePreparedListener mOnSubtitlePreparedListener;
    private OnSubtitleChangeListener mOnSubtitleChangeListener;
    private boolean mergeSameTime;
    /**
     * 字幕延时（毫秒，正数延后）：绝对值语义。查找时用 position-delay
     * 对照原始时间轴，不改写每条字幕的时间——旧实现把传入的绝对值
     * 累加进时间戳，滑条每调一次就多叠一层，调回 0 也回不去；
     * 加载完成前调用旧实现直接丢弃，副字幕延时选完不生效。
     */
    private volatile int delayMs;
    /** 上次已通知的当前句，去重避免每拍 Html 解析+setText */
    private Subtitle lastNotifiedSubtitle;
    private boolean hasNotified;

    public DefaultSubtitleEngine() {

    }

    @Override
    public void bindToMediaPlayer(Player mediaPlayer) {
        mMediaPlayer = mediaPlayer;
    }

    @Override
    public void setSubtitlePath(final String path) {
        initWorkThread();
        reset();
        if (TextUtils.isEmpty(path)) {
            Log.w(TAG, "loadSubtitleFromRemote: path is null.");
            return;
        }

        final int generation = loadGeneration;
        SubtitleLoader.loadSubtitle(path, new SubtitleLoader.Callback() {
            @Override
            public void onSuccess(final SubtitleLoadSuccessResult subtitleLoadSuccessResult) {
                if (generation != loadGeneration) return;
                if (subtitleLoadSuccessResult == null
                        || subtitleLoadSuccessResult.timedTextObject == null
                        || subtitleLoadSuccessResult.timedTextObject.captions == null
                        || subtitleLoadSuccessResult.timedTextObject.captions.isEmpty()) {
                    // 空结果按失败通知上层回滚开关，不再静默假成功
                    notifyPreparedFailed();
                    return;
                }
                final TreeMap<Integer, Subtitle> captions = subtitleLoadSuccessResult.timedTextObject.captions;
                mSubtitles = buildSubtitles(captions);
                // 延时由上层在选条时以绝对值下发（delayMs 字段），
                // 加载前下发也保留，不再叠加旧版 subtitle_time_delay。
                notifyPrepared();

                String subtitlePath = subtitleLoadSuccessResult.subtitlePath;
                if (subtitlePath.startsWith("http://") || subtitlePath.startsWith("https://")) {
                    String subtitleFileCacheDir = App.getInstance().getCacheDir().getAbsolutePath() + "/zimu/";
                    File cacheDir = new File(subtitleFileCacheDir);
                    if (!cacheDir.exists()) {
                        cacheDir.mkdirs();
                    }
                    // 在线字幕落一份到 zimu 缓存目录（旧版还往 cache 表存路径，
                    // 但从来没人读，已随 blob 表一起删）。
                    // fileName 来自远程响应头/地址，只取文件名段，
                    // 防 ../ 把缓存写出 zimu 目录
                    String safeName = new File(subtitleLoadSuccessResult.fileName).getName();
                    if (!safeName.isEmpty()) {
                        String subtitleFile = subtitleFileCacheDir + safeName;
                        FileUtils.writeSimple(subtitleLoadSuccessResult.content.getBytes(), new File(subtitleFile));
                    }
                }
            }

            @Override
            public void onError(final Exception exception) {
                if (generation != loadGeneration) return;
                Log.e(TAG, "onError: " + exception.getMessage());
                notifyPreparedFailed();
            }
        });
    }

    public void setMergeSameTime(boolean mergeSameTime) {
        this.mergeSameTime = mergeSameTime;
    }

    private List<Subtitle> buildSubtitles(TreeMap<Integer, Subtitle> captions) {
        List<Subtitle> subtitles = new ArrayList<>();
        for (Subtitle subtitle : captions.values()) {
            if (mergeSameTime && !subtitles.isEmpty()) {
                Subtitle previous = subtitles.get(subtitles.size() - 1);
                if (previous.start.mseconds == subtitle.start.mseconds
                        && previous.end.mseconds == subtitle.end.mseconds) {
                    if (previous.lines == null) {
                        previous.lines = new ArrayList<>();
                        previous.lines.add(previous);
                    }
                    previous.lines.add(subtitle);
                    if (!TextUtils.isEmpty(subtitle.content)) {
                        if (!TextUtils.isEmpty(previous.content)) previous.content += "\n";
                        previous.content += subtitle.content;
                    }
                    continue;
                }
            }
            if (mergeSameTime) {
                subtitle.lines = new ArrayList<>();
                subtitle.lines.add(subtitle);
            }
            subtitles.add(subtitle);
        }
        return subtitles;
    }

    @Override
    public void setSubtitleDelay(Integer milliseconds) {
        // 绝对值：重复下发同一值无副作用，加载前下发在加载后照样生效。
        delayMs = milliseconds == null ? 0 : milliseconds;
        // 延时变了当前句可能立刻不同，下一拍强制重新通知
        hasNotified = false;
    }

    @Override
    public void reset() {
        loadGeneration++;
        stop();
        mSubtitles = null;
        mUIRenderTask = null;
        lastNotifiedSubtitle = null;
        hasNotified = false;
    }

    @Override
    public void start() {
        Log.d(TAG, "start: ");
        if (mMediaPlayer == null) {
            Log.w(TAG, "MediaPlayer is not bind, You must bind MediaPlayer to "
                    + SubtitleEngine.class.getSimpleName()
                    + " before start() method be called,"
                    + " you can do this by call " +
                    "bindToMediaPlayer(MediaPlayer mediaPlayer) method.");
            return;
        }
        stop();
        if (mWorkHandler != null) {
            mWorkHandler.sendEmptyMessageDelayed(MSG_REFRESH, REFRESH_INTERVAL);
        }

    }

    @Override
    public void pause() {
        stop();
    }

    @Override
    public void resume() {
        start();
    }

    @Override
    public void stop() {
        if (mWorkHandler != null) {
            mWorkHandler.removeMessages(MSG_REFRESH);
        }
    }

    @Override
    public void destroy() {
        Log.d(TAG, "destroy: ");
        stopWorkThread();
        reset();

    }

    private void initWorkThread() {
        stopWorkThread();
        mWorkHandler = new Handler(Looper.getMainLooper(), new Handler.Callback() {
            @Override
            public boolean handleMessage(final Message msg) {
                try {
                    long delay = REFRESH_INTERVAL;
                    if (mMediaPlayer != null) {
                        // 暂停拖动也要跟句：不只播放中才查。延时在查找位置上
                        // 扣除（正数延后出现），原始时间轴不改写。
                        long position = mMediaPlayer.getCurrentPosition();
                        Subtitle subtitle = SubtitleFinder.find(position - delayMs, mSubtitles);
                        if (!hasNotified || subtitle != lastNotifiedSubtitle) {
                            hasNotified = true;
                            lastNotifiedSubtitle = subtitle;
                            notifyRefreshUI(subtitle);
                        }
                        if (subtitle != null && mMediaPlayer.isPlaying()) {
                            // 下一拍最迟当前句结束（计延时），但封顶 250ms：
                            // 倍速/seek/暂停都要及时跟上，旧口径一等就是整句时长，
                            // 2 倍速时字幕多停一倍时间。最小值防 0/负数忙循环。
                            long untilEnd = subtitle.end.mseconds + delayMs - position;
                            delay = Math.max(REFRESH_INTERVAL, Math.min(untilEnd, 250L));
                        }
                    }
                    if (mWorkHandler != null) {
                        mWorkHandler.sendEmptyMessageDelayed(MSG_REFRESH, delay);
                    }
                } catch (Exception e) {
                    // ignored
                }
                return true;
            }
        });
    }

    private void stopWorkThread() {
        if (mWorkHandler != null) {
            mWorkHandler.removeCallbacksAndMessages(null);
            mWorkHandler = null;
        }
    }

    private void notifyRefreshUI(final Subtitle subtitle) {
        if (mUIRenderTask == null) {
            mUIRenderTask = new UIRenderTask(mOnSubtitleChangeListener);
        }
        mUIRenderTask.execute(subtitle);
    }

    private void notifyPreparedFailed() {
        if (mOnSubtitlePreparedListener != null) {
            mOnSubtitlePreparedListener.onSubtitlePrepared(null);
        }
    }

    private void notifyPrepared() {
        if (mOnSubtitlePreparedListener != null) {
            mOnSubtitlePreparedListener.onSubtitlePrepared(mSubtitles);
        }
    }

    @Override
    public void setOnSubtitlePreparedListener(final OnSubtitlePreparedListener listener) {
        mOnSubtitlePreparedListener = listener;
    }

    @Override
    public void setOnSubtitleChangeListener(final OnSubtitleChangeListener listener) {
        mOnSubtitleChangeListener = listener;
    }

}
