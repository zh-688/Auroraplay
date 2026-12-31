package com.github.tvbox.osc.player.exo;

import android.os.SystemClock;

import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;

import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 播放网速（字节/秒）：只数播放器 HTTP 数据源实际下载的字节，像紫映那样进程内计数，
 * 不读系统 TrafficStats——那会把本应用其它流量（封面、弹幕、源站请求）也算进来，
 * 个别 ROM 还不支持或冻结。缓存命中不走网络、不计数；缓冲满停下载时读数自然回落到 0。
 *
 * <p>HLS 分片是突发下载，瞬时采样忽高忽零，按近 3 秒滑动窗口平均。
 */
public final class PlaybackDownloadSpeed implements TransferListener {

    public static final PlaybackDownloadSpeed INSTANCE = new PlaybackDownloadSpeed();

    private static final long WINDOW_MS = 3000L;

    private final AtomicLong totalBytes = new AtomicLong();
    private final ArrayDeque<long[]> samples = new ArrayDeque<>();

    private PlaybackDownloadSpeed() {
    }

    @Override
    public void onTransferInitializing(DataSource source, DataSpec dataSpec, boolean isNetwork) {
    }

    @Override
    public void onTransferStart(DataSource source, DataSpec dataSpec, boolean isNetwork) {
    }

    @Override
    public void onBytesTransferred(DataSource source, DataSpec dataSpec, boolean isNetwork,
                                   int bytesTransferred) {
        if (isNetwork && bytesTransferred > 0) totalBytes.addAndGet(bytesTransferred);
    }

    @Override
    public void onTransferEnd(DataSource source, DataSpec dataSpec, boolean isNetwork) {
    }

    /** 进程内累计下载字节（只数网络，缓存命中不计）；本次播放流量用会话基线做差。 */
    public long totalBytes() {
        return totalBytes.get();
    }

    /** 近 3 秒平均下载速度（字节/秒）；采样不足或已停下载返回 0。 */
    public synchronized long bytesPerSecond() {
        long now = SystemClock.elapsedRealtime();
        long total = totalBytes.get();
        long[] last = samples.peekLast();
        if (last != null && now - last[0] > WINDOW_MS) {
            // 长时间没采样（切后台/停播），旧样本作废重新建基线，避免尖峰。
            samples.clear();
            last = null;
        }
        if (last == null || now > last[0]) {
            samples.addLast(new long[]{now, total});
        }
        while (samples.size() > 2 && now - samples.peekFirst()[0] > WINDOW_MS) {
            samples.removeFirst();
        }
        long[] first = samples.peekFirst();
        long elapsed = now - first[0];
        if (elapsed < 500L) return 0L;
        return Math.max(0L, (total - first[1]) * 1000L / elapsed);
    }
}
