package com.github.tvbox.osc.player.exo;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.util.Log;
import android.os.SystemClock;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.DecoderReuseEvaluation;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.source.LoadEventInfo;
import androidx.media3.exoplayer.source.MediaLoadData;
import com.github.tvbox.osc.player.PlaybackEventLog;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Playback evidence without logging source URLs, cookies or request headers. */
public final class MobilePlaybackDiagnostics implements AnalyticsListener {
    private String videoDecoder = "等待初始化";
    private String audioDecoder = "等待初始化";
    private String videoDecodeMode = "等待初始化";
    private String audioDecodeMode = "等待初始化";
    private final Map<String, String> decodeModeCache = new HashMap<>();
    private String error = "";
    private String recovery = "";
    private String audioTrackInfo = "未识别到音轨";
    private int droppedFrames;
    private long offsetSampleCount;
    private long processingOffsetTotalUs;
    private long lastFrameStatsRealtimeMs;
    private long recentFrameWindowStartMs;
    private int windowStartRenderedCount;
    private int latestRenderedFps;
    @Nullable private Format videoFormat;
    /**
     * 渲染器正在读的分片所属轨格式（downstream 事件）。同编码同分辨率、仅码率不同的
     * HLS 变体切换时抽取器格式相等，getVideoFormat() 不再更新、会停在首片的初始轨；
     * downstream 按读指针推进，接续期间是旧轨、第一片新轨被读到才变新轨。
     */
    @Nullable private volatile Format downstreamVideoFormat;
    @Nullable private volatile Format downstreamAudioFormat;
    @Nullable private DecoderCounters videoDecoderCounters;
    @Nullable private DecoderCounters audioDecoderCounters;
    // Disabled 后 counters 保留供诊断快照，但实测码率不能再报已停用轨的旧值。
    private boolean videoRendererEnabled;
    private boolean audioRendererEnabled;
    private final TrackBitrateMeter videoBitrateMeter = new TrackBitrateMeter();
    private final TrackBitrateMeter audioBitrateMeter = new TrackBitrateMeter();
    private final long[] measuredBytes = new long[8];
    private final long[] measuredDurationMs = new long[8];
    private int measuredIndex;
    private int measuredCount;

    public void reset() {
        videoDecoder = audioDecoder = "等待初始化";
        videoDecodeMode = audioDecodeMode = "等待初始化";
        error = recovery = "";
        audioTrackInfo = "未识别到音轨";
        droppedFrames = 0;
        offsetSampleCount = 0;
        processingOffsetTotalUs = 0;
        lastFrameStatsRealtimeMs = 0;
        recentFrameWindowStartMs = 0;
        windowStartRenderedCount = 0;
        latestRenderedFps = 0;
        videoFormat = null;
        downstreamVideoFormat = null;
        downstreamAudioFormat = null;
        videoDecoderCounters = null;
        audioDecoderCounters = null;
        videoRendererEnabled = false;
        audioRendererEnabled = false;
        measuredIndex = 0;
        measuredCount = 0;
        videoBitrateMeter.reset();
        audioBitrateMeter.reset();
        PlaybackEventLog.clear();
    }

    @Override
    public void onDownstreamFormatChanged(EventTime eventTime, MediaLoadData mediaLoadData) {
        Format format = mediaLoadData.trackFormat;
        if (format == null) return;
        // HLS muxed variant 的 downstream 事件 trackType 是 wrapper 类型：
        // 音视频混流时是 AUDIO、无 CODECS 时是 DEFAULT，都不是 VIDEO。
        // 只按 trackType 存会永远存不到视频实际轨，所以再按格式本身判断：
        // variant 格式带分辨率/视频编码即视频轨，带声道/音频编码即音轨，
        // muxed 时同一份 variant 格式同时是两者的实际轨。
        if (mediaLoadData.trackType == C.TRACK_TYPE_VIDEO || hasVideo(format)) {
            // 手动切轨接续：新轨分片被读到即重置计数，旧轨已缓冲样本大半已入队，
            // 之后累计的是新轨；跨度不足 1 秒显示未知，不串旧值。
            if (downstreamVideoFormat != null && !java.util.Objects.equals(
                    TrackBitrateMeter.formatKey(downstreamVideoFormat),
                    TrackBitrateMeter.formatKey(format))) {
                videoBitrateMeter.reset();
            }
            downstreamVideoFormat = format;
        }
        if (mediaLoadData.trackType == C.TRACK_TYPE_AUDIO || hasAudio(format)) {
            if (downstreamAudioFormat != null && !java.util.Objects.equals(
                    TrackBitrateMeter.formatKey(downstreamAudioFormat),
                    TrackBitrateMeter.formatKey(format))) {
                audioBitrateMeter.reset();
            }
            downstreamAudioFormat = format;
        }
    }

    private static boolean hasVideo(Format format) {
        if (format.width > 0 && format.height > 0) return true;
        if (format.sampleMimeType != null && format.sampleMimeType.startsWith("video/")) {
            return true;
        }
        String codecs = format.codecs == null ? "" : format.codecs.toLowerCase(Locale.ROOT);
        return codecs.contains("avc") || codecs.contains("hev") || codecs.contains("hvc")
                || codecs.contains("vp09") || codecs.contains("vp9") || codecs.contains("av01");
    }

    private static boolean hasAudio(Format format) {
        if (format.channelCount > 0 || format.sampleRate > 0) return true;
        if (format.sampleMimeType != null && format.sampleMimeType.startsWith("audio/")) {
            return true;
        }
        String codecs = format.codecs == null ? "" : format.codecs.toLowerCase(Locale.ROOT);
        return codecs.contains("mp4a") || codecs.contains("ac-3") || codecs.contains("ec-3")
                || codecs.contains("opus") || codecs.contains("vorbis");
    }

    /** 正在读的分片所属轨格式；渐进式单文件无 downstream 事件时为 null，调用方退回渲染器格式。 */
    @Nullable
    public Format downstreamFormat(int trackType) {
        return trackType == C.TRACK_TYPE_VIDEO ? downstreamVideoFormat
                : trackType == C.TRACK_TYPE_AUDIO ? downstreamAudioFormat
                : null;
    }

    @Override
    public void onVideoEnabled(EventTime time, DecoderCounters counters) {
        videoDecoderCounters = counters;
        videoRendererEnabled = true;
        recentFrameWindowStartMs = SystemClock.elapsedRealtime();
        windowStartRenderedCount = counters.renderedOutputBufferCount;
        latestRenderedFps = -1;
    }

    @Override
    public void onVideoDisabled(EventTime time, DecoderCounters counters) {
        videoDecoderCounters = counters;
        videoRendererEnabled = false;
        videoBitrateMeter.reset();
    }

    @Override
    public void onAudioEnabled(EventTime time, DecoderCounters counters) {
        audioDecoderCounters = counters;
        audioRendererEnabled = true;
    }

    @Override
    public void onAudioDisabled(EventTime time, DecoderCounters counters) {
        audioDecoderCounters = counters;
        audioRendererEnabled = false;
        audioBitrateMeter.reset();
    }

    @Override
    public void onVideoCodecError(EventTime time, Exception error) {
        PlaybackEventLog.log("视频编解码器告警 " + error.getClass().getSimpleName());
        Log.w("Koreplay-codec", "video codec warning: " + error.getClass().getSimpleName());
    }

    @Override
    public void onVideoDecoderInitialized(EventTime time, String name, long at, long duration) {
        videoDecoder = name;
        videoDecodeMode = decodeMode(name);
        PlaybackEventLog.log("视频解码器初始化 " + videoDecodeMode + " " + name);
        Log.i("Koreplay-decoder", "video=" + name + " mode=" + videoDecodeMode);
    }

    @Override
    public void onVideoDecoderReleased(EventTime time, String name) {
        if (name != null && name.equals(videoDecoder)) {
            videoDecoder = "等待初始化";
            videoDecodeMode = "等待初始化";
        }
    }

    @Override
    public void onAudioDecoderInitialized(EventTime time, String name, long at, long duration) {
        audioDecoder = name;
        audioDecodeMode = decodeMode(name);
        PlaybackEventLog.log("音频解码器初始化 " + audioDecodeMode + " " + name);
        Log.i("Koreplay-decoder", "audio=" + name + " mode=" + audioDecodeMode);
    }

    @Override
    public void onAudioDecoderReleased(EventTime time, String name) {
        if (name != null && name.equals(audioDecoder)) {
            audioDecoder = "等待初始化";
            audioDecodeMode = "等待初始化";
        }
    }

    /**
     * 按实际初始化的 MediaCodec 判定软硬解，不看设置里的解码模式：
     * 系统可能因编码规格回退到 c2.android / omx.google 软件解码器，
     * 只显示设置会把这种慢播放误报成硬解。查不到的解码器不猜，显示未知。
     */
    private String decodeMode(String name) {
        if (name == null || name.isBlank()) return "未知";
        String cached = decodeModeCache.get(name);
        if (cached != null) return cached;
        String lower = name.toLowerCase(Locale.ROOT);
        String mode;
        if (lower.startsWith("c2.android.") || lower.startsWith("omx.google.")
                || lower.contains("ffmpeg") || lower.contains("software")) {
            mode = "软解";
        } else {
            mode = "未知";
            try {
                for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.ALL_CODECS).getCodecInfos()) {
                    if (info.isEncoder() || !matchesDecoder(info, name)) continue;
                    mode = info.isHardwareAccelerated() && !info.isSoftwareOnly() ? "硬解" : "软解";
                    break;
                }
            } catch (Throwable ignored) {
                // 查询失败保持未知，不能把未知解码器猜成硬解。
            }
        }
        decodeModeCache.put(name, mode);
        return mode;
    }

    private static boolean matchesDecoder(MediaCodecInfo info, String name) {
        // 别名解码器在系统列表里是独立条目（getName 为别名、getCanonicalName 为本名），
        // MediaCodecInfo 没有 getAliases()，按名字/本名匹配即可覆盖别名。
        if (name.equalsIgnoreCase(info.getName()) || name.equalsIgnoreCase(info.getCanonicalName())) {
            return true;
        }
        // 安全解码器名常带 .secure 后缀，系统列表里未必以同一名字出现。
        String base = name.toLowerCase(Locale.ROOT).endsWith(".secure")
                ? name.substring(0, name.length() - ".secure".length()) : null;
        return base != null && (base.equalsIgnoreCase(info.getName())
                || base.equalsIgnoreCase(info.getCanonicalName()));
    }

    @Override
    public void onVideoInputFormatChanged(EventTime time, Format format, @Nullable DecoderReuseEvaluation reuse) {
        videoFormat = format;
        PlaybackEventLog.log("视频流 " + describeFormat(format));
        Log.i("Koreplay-decoder", "videoFormat=" + Format.toLogString(format));
    }

    @Override
    public void onAudioInputFormatChanged(EventTime time, Format format, @Nullable DecoderReuseEvaluation reuse) {
        audioTrackInfo = describeFormat(format);
        PlaybackEventLog.log("音频流 " + audioTrackInfo);
    }

    @Override
    public void onAudioUnderrun(EventTime time, int bufferSize, long bufferSizeMs, long elapsedSinceLastFlushMs) {
        PlaybackEventLog.log("音频欠载（卡顿/无声的可能原因）");
    }

    @Override
    public void onDroppedVideoFrames(EventTime time, int count, long elapsed) {
        droppedFrames += count;
    }

    @Override
    public void onVideoFrameProcessingOffset(EventTime time, long totalProcessingOffsetUs, int frameCount) {
        if (frameCount <= 0) return;
        long now = SystemClock.elapsedRealtime();
        offsetSampleCount += frameCount;
        processingOffsetTotalUs += totalProcessingOffsetUs;
        lastFrameStatsRealtimeMs = now;
    }

    @Override
    public void onTracksChanged(EventTime time, Tracks tracks) {
        int audio = 0;
        StringBuilder audioDetail = new StringBuilder();
        int video = 0;
        int unsupportedAudio = 0;
        for (Tracks.Group group : tracks.getGroups()) {
            for (int i = 0; i < group.length; i++) {
                int support = group.getTrackSupport(i);
                Format format = group.getTrackFormat(i);
                if (group.getType() == C.TRACK_TYPE_AUDIO) {
                    audio++;
                    if (support == C.FORMAT_UNSUPPORTED_DRM || support == C.FORMAT_UNSUPPORTED_SUBTYPE
                            || support == C.FORMAT_UNSUPPORTED_TYPE) unsupportedAudio++;
                    if (audioDetail.length() > 0) audioDetail.append("；");
                    audioDetail.append(describeFormat(format));
                    if (support < C.FORMAT_HANDLED) {
                        audioDetail.append("（设备不支持").append(supportReason(support)).append('）');
                    } else if (support == C.FORMAT_EXCEEDS_CAPABILITIES) {
                        audioDetail.append("（能力受限）");
                    }
                } else if (group.getType() == C.TRACK_TYPE_VIDEO) {
                    video++;
                }
            }
        }
        PlaybackEventLog.log("轨道就绪：视频 " + video + " 条，音频 " + audio + " 条"
                + (unsupportedAudio > 0 ? "（其中 " + unsupportedAudio + " 条设备不支持）" : ""));
        if (audio > 0) {
            audioTrackInfo = audioDetail.toString();
        } else {
            audioTrackInfo = "未识别到音轨";
            PlaybackEventLog.log("警告：媒体中没有任何音轨");
        }
    }

    private static String supportReason(@C.FormatSupport int support) {
        switch (support) {
            case C.FORMAT_EXCEEDS_CAPABILITIES: return "：超出解码器能力";
            case C.FORMAT_UNSUPPORTED_DRM: return "：DRM 保护";
            case C.FORMAT_UNSUPPORTED_SUBTYPE: return "：无解码器";
            case C.FORMAT_UNSUPPORTED_TYPE: return "：渲染器不处理该类型";
            default: return "";
        }
    }

    @Override
    public void onPlayerError(EventTime time, PlaybackException failure) {
        error = failure.getErrorCodeName();
        PlaybackEventLog.log("播放错误 " + error);
        Throwable cause = failure.getCause();
        while (cause != null) {
            PlaybackEventLog.log("错误原因 " + cause.getClass().getSimpleName() + ": " + cause.getMessage());
            cause = cause.getCause();
        }
    }

    public void onHlsRetry() {
        PlaybackEventLog.log("容器解析失败，自动按 HLS 重试");
    }

    @Nullable public Format getVideoFormat() { return videoFormat; }

    @Override
    public void onLoadCompleted(EventTime time, LoadEventInfo loadEventInfo, MediaLoadData mediaLoadData) {
        if (mediaLoadData.dataType != C.DATA_TYPE_MEDIA) return;
        long durationMs = mediaLoadData.mediaEndTimeMs - mediaLoadData.mediaStartTimeMs;
        if (durationMs <= 0 || loadEventInfo.bytesLoaded <= 0) return;
        measuredBytes[measuredIndex] = loadEventInfo.bytesLoaded;
        measuredDurationMs[measuredIndex] = durationMs;
        measuredIndex = (measuredIndex + 1) % measuredBytes.length;
        if (measuredCount < measuredBytes.length) measuredCount++;
    }

    /** 实测渲染帧率（近 1 秒窗口），无样本返回 0。 */
    public int renderedFps() {
        DecoderCounters counters = videoDecoderCounters;
        if (counters == null) return 0;
        counters.ensureUpdated();
        long now = SystemClock.elapsedRealtime();
        long elapsed = now - recentFrameWindowStartMs;
        if (elapsed >= 1000) {
            int rendered = counters.renderedOutputBufferCount - windowStartRenderedCount;
            latestRenderedFps = (int) Math.round(rendered * 1000d / elapsed);
            windowStartRenderedCount = counters.renderedOutputBufferCount;
            recentFrameWindowStartMs = now;
        }
        return Math.max(0, latestRenderedFps);
    }

    /** 分片实测码率（字节÷媒体时长，近 8 片平均），无样本返回 0。 */
    public long measuredBitrateBps() {
        long bytes = 0;
        long durationMs = 0;
        for (int i = 0; i < measuredCount; i++) {
            bytes += measuredBytes[i];
            durationMs += measuredDurationMs[i];
        }
        return durationMs <= 0 ? 0 : bytes * 8000L / durationMs;
    }

    /**
     * 按轨实测码率：渲染器钩子累加压缩样本字节÷pts 跨度（TrackBitrateMeter），
     * 累计平均，跨度不足 1 秒或渲染器已停用返回 0，调用方显示未知。
     * 绝不拿总码率拆分估算；音频直通绕过解码队列时无样本，同样显示未知。
     */
    public long measuredTrackBitrateBps(int trackType) {
        if (trackType == C.TRACK_TYPE_VIDEO) {
            return videoRendererEnabled ? videoBitrateMeter.bitrateBps() : 0;
        }
        if (trackType == C.TRACK_TYPE_AUDIO) {
            return audioRendererEnabled ? audioBitrateMeter.bitrateBps() : 0;
        }
        return 0;
    }

    public TrackBitrateMeter videoBitrateMeter() { return videoBitrateMeter; }

    public TrackBitrateMeter audioBitrateMeter() { return audioBitrateMeter; }

    private static String describeFormat(Format format) {
        if (format == null) return "未知";
        StringBuilder builder = new StringBuilder();
        if (format.sampleMimeType != null) {
            String mime = format.sampleMimeType;
            builder.append(mime.startsWith("audio/") ? mime.substring(6) : mime.substring(mime.indexOf('/') + 1));
        }
        if (format.codecs != null) builder.append('/').append(format.codecs);
        if (format.channelCount > 0) builder.append('/').append(format.channelCount).append("声道");
        if (format.sampleRate > 0) builder.append('/').append(format.sampleRate).append("Hz");
        if (format.width > 0 && format.height > 0) builder.append('/').append(format.width).append('x').append(format.height);
        if (format.language != null && !"und".equals(format.language)) builder.append('/').append(format.language);
        if (format.label != null) builder.append("「").append(format.label).append("」");
        return builder.length() == 0 ? "未知" : builder.toString();
    }

    public Map<String, String> snapshot(@Nullable Player player) {
        Map<String, String> info = new LinkedHashMap<>();
        info.put("播放内核", "Media3 官方 1.11.2");
        info.put("视频解码方式", videoDecodeMode);
        info.put("视频解码器", videoDecoder);
        info.put("音频解码方式", audioDecodeMode);
        info.put("音频解码器", audioDecoder);
        info.put("音轨信息", audioTrackInfo);
        if (videoFormat != null) {
            info.put("视频编码", String.valueOf(videoFormat.sampleMimeType));
            if (videoFormat.codecs != null) info.put("编码配置", videoFormat.codecs);
            if (videoFormat.colorInfo != null) info.put("色彩信息", videoFormat.colorInfo.toString());
        }
        info.put("视频丢帧", String.valueOf(droppedFrames));
        if (offsetSampleCount > 0) {
            info.put("平均帧处理偏移", String.format(Locale.ROOT, "%.2f ms/frame",
                    processingOffsetTotalUs / (double) offsetSampleCount / 1000d));
            if (lastFrameStatsRealtimeMs > 0
                    && SystemClock.elapsedRealtime() - lastFrameStatsRealtimeMs > 3000) {
                info.put("帧处理回调", "超过 3 秒未更新");
            }
        }
        DecoderCounters counters = videoDecoderCounters;
        if (counters != null) {
            counters.ensureUpdated();
            long now = SystemClock.elapsedRealtime();
            long elapsed = now - recentFrameWindowStartMs;
            if (elapsed >= 1000) {
                int rendered = counters.renderedOutputBufferCount - windowStartRenderedCount;
                latestRenderedFps = (int) Math.round(rendered * 1000d / elapsed);
                windowStartRenderedCount = counters.renderedOutputBufferCount;
                recentFrameWindowStartMs = now;
            }
            info.put("解码器输入帧", String.valueOf(counters.queuedInputBufferCount));
            info.put("视频渲染帧数", String.valueOf(counters.renderedOutputBufferCount));
            info.put("采样区间渲染帧率", latestRenderedFps < 0 ? "采集中" : latestRenderedFps + " fps");
            info.put("解码器丢弃帧", String.valueOf(counters.droppedBufferCount));
            info.put("最大连续丢帧", String.valueOf(counters.maxConsecutiveDroppedBufferCount));
            if (counters.videoFrameProcessingOffsetCount > 0) {
                info.put("解码器平均处理偏移", String.format(Locale.ROOT, "%.2f ms/frame",
                        counters.totalVideoFrameProcessingOffsetUs
                                / (double) counters.videoFrameProcessingOffsetCount / 1000d));
            }
        }
        if (player != null) {
            info.put("播放位置", player.getCurrentPosition() + " ms");
            info.put("已缓冲时长", player.getTotalBufferedDuration() + " ms");
            info.put("播放器状态", playbackStateName(player.getPlaybackState())
                    + (player.isPlaying() ? " / 正在出流" : " / 未出流"));
            info.put("正在加载", String.valueOf(player.isLoading()));
        }
        if (!recovery.isEmpty()) info.put("解码恢复", recovery);
        if (!error.isEmpty()) info.put("最近错误", error);
        return info;
    }

    private static String playbackStateName(int state) {
        switch (state) {
            case Player.STATE_IDLE: return "IDLE";
            case Player.STATE_BUFFERING: return "BUFFERING";
            case Player.STATE_READY: return "READY";
            case Player.STATE_ENDED: return "ENDED";
            default: return "UNKNOWN(" + state + ")";
        }
    }

}
