package com.github.tvbox.osc.player.exo;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;

import java.nio.ByteBuffer;

/**
 * 按轨实测码率计数器：累加送进解码器的压缩样本字节与 pts 跨度，累计平均。
 * 数的是抽取器拆出的样本本身，不含容器包装开销，所以视频+音频实测
 * 略低于总码率声明是正常口径，不是估算。只读计数，不碰解码与选轨。
 *
 * 重置时机：换集/复用（诊断 reset）、渲染器停用、downstream 轨格式变化
 * （手动切轨接续时新轨分片被读到）、样本格式变化、pts 大幅跳变（seek）。
 * 切轨后跨度不足 1 秒返回 0，调用方显示未知，之后是新轨实测。
 */
public final class TrackBitrateMeter {
    private long totalBytes;
    private long minPtsUs = Long.MAX_VALUE;
    private long maxPtsUs = Long.MIN_VALUE;
    @Nullable private String formatKey;
    @Nullable private Format lastFormat;
    @Nullable private String lastFormatKey;

    public synchronized void reset() {
        totalBytes = 0;
        minPtsUs = Long.MAX_VALUE;
        maxPtsUs = Long.MIN_VALUE;
        formatKey = null;
    }

    /** 样本送进解码器前调用（渲染器钩子，播放线程）。 */
    public synchronized void onSample(@Nullable ByteBuffer data, long timeUs,
                                      @Nullable Format format) {
        if (data == null || timeUs == C.TIME_UNSET) return;
        int bytes = data.remaining();
        if (bytes <= 0) return;
        // Format 不可变且同轨复用同一对象：身份没变就复用上次指纹，
        // 不再每样本拼字符串。换对象才重算，判定语义不变。
        String key;
        if (format == lastFormat) {
            key = lastFormatKey;
        } else {
            key = formatKey(format);
            lastFormat = format;
            lastFormatKey = key;
        }
        if (key != null && formatKey != null && !key.equals(formatKey)) {
            resetLocked();
        }
        if (key != null) formatKey = key;
        // seek 跳变：回退超过 B 帧重排范围（1 秒）或前跳超过正常帧间隔（5 秒），
        // 旧样本与新位置无关，清掉重数，避免串旧值。
        if (maxPtsUs != Long.MIN_VALUE
                && (timeUs + 1_000_000L < maxPtsUs || timeUs > maxPtsUs + 5_000_000L)) {
            resetLocked();
            if (key != null) formatKey = key;
        }
        totalBytes += bytes;
        if (timeUs < minPtsUs) minPtsUs = timeUs;
        if (timeUs > maxPtsUs) maxPtsUs = timeUs;
    }

    private void resetLocked() {
        totalBytes = 0;
        minPtsUs = Long.MAX_VALUE;
        maxPtsUs = Long.MIN_VALUE;
        formatKey = null;
    }

    /** 累计平均码率 bps；pts 跨度不足 1 秒返回 0（未知）。末帧时长不计入跨度。 */
    public synchronized long bitrateBps() {
        if (maxPtsUs == Long.MIN_VALUE) return 0;
        long spanUs = maxPtsUs - minPtsUs;
        if (spanUs < 1_000_000L) return 0;
        return totalBytes * 8_000_000L / spanUs;
    }

    /** 轨格式指纹：变体切换时 id/码率/分辨率任一变化即视为换轨。 */
    @Nullable
    public static String formatKey(@Nullable Format format) {
        if (format == null) return null;
        return format.id + "|" + format.sampleMimeType + "|" + format.codecs
                + "|" + format.width + "x" + format.height
                + "|" + format.channelCount + "|" + format.sampleRate
                + "|" + (format.bitrate > 0 ? format.bitrate : format.averageBitrate);
    }
}
