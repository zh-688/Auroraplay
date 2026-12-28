package xyz.doikki.videoplayer.exo;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.content.res.AssetFileDescriptor;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;

import androidx.annotation.Nullable;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaChapter;
import androidx.media3.common.MediaEdition;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.RenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.common.Tracks;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.exoplayer.analytics.DefaultAnalyticsCollector;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.trackselection.MappingTrackSelector;
import androidx.media3.exoplayer.trackselection.TrackSelector;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;
import androidx.media3.common.util.Clock;
import androidx.media3.exoplayer.util.EventLogger;
import androidx.media3.common.VideoSize;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import xyz.doikki.videoplayer.player.AbstractPlayer;
import xyz.doikki.videoplayer.player.PlaybackEventLog;
import xyz.doikki.videoplayer.player.StartupTiming;
import xyz.doikki.videoplayer.player.VideoViewManager;

public class ExoMediaPlayer extends AbstractPlayer implements Player.Listener {

    private static final ExecutorService ISO_PROBE_EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "exo-iso-probe");
        thread.setDaemon(true);
        return thread;
    });

    protected Context mAppContext;
    protected ExoPlayer mInternalPlayer;
    protected MediaSource mMediaSource;
    protected ExoMediaSourceHelper mMediaSourceHelper;

    private PlaybackParameters mSpeedPlaybackParameters;

    private boolean mIsPreparing;
    private boolean mPlayWhenPrepared = true;
    private boolean mRenderedFirstFrame;
    private boolean mRenderingStartSent;
    private Runnable mOnRenderedFirstFrameListener;

    private LoadControl mLoadControl;
    private RenderersFactory mRenderersFactory;
    protected TrackSelector mTrackSelector;

    protected DefaultTrackSelector trackSelector;

    protected String currentPlayPath;
    protected Map<String, String> currentHeaders;
    private boolean mRetriedAsHls;
    private boolean mRetriedVideoSoftware;
    private int mAudioDecodeMode;
    private int mVideoDecodeMode;
    /** 软/硬解筛选器，渲染器工厂共用同一实例，切换档位即时更新。 */
    private final MobileMediaCodecSelector mMediaCodecSelector = new MobileMediaCodecSelector();
    protected int dolbyVisionOutputPolicy;
    private final MobilePlaybackDiagnostics mDiagnostics = new MobilePlaybackDiagnostics();
    private String mExternalPgsUri;
    private boolean mSelectExternalPgs;
    private boolean mIsIsoSource;
    private boolean mIsoProbePending;
    private long mIsoProbeGeneration;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private boolean mRendererDecisionsLogged;

    public ExoMediaPlayer(Context context) {
        mAppContext = context.getApplicationContext();
        mMediaSourceHelper = ExoMediaSourceHelper.getInstance(context);
    }

    /**
     * 初始化/复用播放器。已有实例时不释放重建，只停掉旧源并逐项重置状态
     * （见 {@link #resetForReuse()}），切集/换线只换 MediaSource；
     * 真正释放只在 {@link #release()}（退出详情）发生。
     * 注意解码器本身在 stop 时就已随渲染器停用释放，复用省的是播放器
     * 内部线程、轨道选择器、加载控制与分析器等对象的重建，不是解码器常驻。
     */
    @Override
    public void initPlayer() {
        if (mInternalPlayer != null) {
            resetForReuse();
            return;
        }
        if (mLoadControl == null) {
            mLoadControl = new DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15_000, 30_000, 1_000, 3_000)
                    .setTargetBufferBytes(32 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .setBackBuffer(0, false)
                    .build();
        }
        if (mRenderersFactory == null) {
            mRenderersFactory = new DefaultRenderersFactory(mAppContext)
                    .setEnableDecoderFallback(true)
                    .setMediaCodecSelector(mMediaCodecSelector)
                    // 系统 MediaCodec 解码（软解走系统软件解码器，不打包 FFmpeg）。
                    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF);
        }
        if (mTrackSelector == null) {
            MobileDecodeTrackSelector selector = new MobileDecodeTrackSelector(mAppContext);
            selector.setDecodeModes(mAudioDecodeMode, mVideoDecodeMode);
            mTrackSelector = selector;
        }
        mInternalPlayer = new ExoPlayer.Builder(mAppContext, mRenderersFactory)
                .setTrackSelector(mTrackSelector)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(mAppContext))
                .setLoadControl(mLoadControl)
                .setBandwidthMeter(DefaultBandwidthMeter.getSingletonInstance(mAppContext))
                .setAnalyticsCollector(new DefaultAnalyticsCollector(Clock.DEFAULT))
                .build();
        // 选择器可能跨实例复用（释放后重建/缓冲设置变更重建），源状态必须清干净；
        // 全新选择器走这里也是无操作级别的默认值。
        resetSelectorState();
        setOptions();

        // 播放器日志（当开启日志且 mTrackSelector 为 MappingTrackSelector 时）
        if (VideoViewManager.getConfig().mIsEnableLog && mTrackSelector instanceof MappingTrackSelector) {
            mInternalPlayer.addAnalyticsListener(new EventLogger((MappingTrackSelector) mTrackSelector, "ExoPlayer"));
        }
        if(trackSelector == null)trackSelector=(DefaultTrackSelector)mTrackSelector;
        mInternalPlayer.addListener(this);
        mInternalPlayer.addAnalyticsListener(mDiagnostics);
    }

    /** 轨道选择器回到默认：清全部 override/禁用类型/语言偏好，并重新锁定最低码率。 */
    private void resetSelectorState() {
        if (mTrackSelector instanceof MobileDecodeTrackSelector) {
            ((MobileDecodeTrackSelector) mTrackSelector).resetForNewSource();
        } else if (mTrackSelector instanceof DefaultTrackSelector) {
            ((DefaultTrackSelector) mTrackSelector)
                    .setParameters(DefaultTrackSelector.Parameters.DEFAULT);
        }
    }

    /**
     * 复用同一 ExoPlayer 播新源前的显式重置，逐项对齐此前「每集新建实例」
     * 的初始状态。会话层随后重设的（倍速在 PREPARED、字幕绑定/延时、
     * 同集重载的手动轨恢复）不在此预设，只清回默认。
     */
    private void resetForReuse() {
        // ISO 探测作废，旧源的异步回调不得落到新源上。
        mIsoProbeGeneration++;
        mIsoProbePending = false;
        // 停旧源并清空队列；渲染面先摘掉，VideoView 随后重建渲染层重新绑定。
        mInternalPlayer.stop();
        mInternalPlayer.clearMediaItems();
        mInternalPlayer.setVideoSurface(null);
        // 轨道：override/禁用/偏好全清，最低码率重新锁定，手动目标与待生效清除。
        resetSelectorState();
        // 播放参数回默认：倍速 1（会话层 PREPARED 时重设）、不循环、不随机、音量满
        // （VideoView.setOptions 紧接着按静音状态重设音量与循环）。
        mSpeedPlaybackParameters = null;
        mInternalPlayer.setPlaybackParameters(PlaybackParameters.DEFAULT);
        mInternalPlayer.setRepeatMode(Player.REPEAT_MODE_OFF);
        mInternalPlayer.setShuffleModeEnabled(false);
        mInternalPlayer.setVolume(1f);
        // 本类源状态：与 setDataSource 的重置保持一致，提前清掉防旧源残留被误用。
        mIsPreparing = false;
        mRetriedAsHls = false;
        mRetriedVideoSoftware = false;
        mDiagnostics.reset();
        mExternalPgsUri = null;
        mSelectExternalPgs = false;
        mRendererDecisionsLogged = false;
        mMediaSource = null;
        currentPlayPath = null;
        currentHeaders = null;
        mIsIsoSource = false;
        resetRenderingState();
        mOnRenderedFirstFrameListener = null;
        // playWhenReady 回到初始策略（默认自动播放）。
        setOptions();
    }

    /**
     * 只释放内部 ExoPlayer、保留本对象与选择器/加载控制等字段，
     * 供子类在缓冲/DV 等建实例时才生效的设置变更后重建内部实例。
     * 下一次 initPlayer 走新建路径并重置选择器状态。
     */
    protected final void releaseInternalPlayerForRebuild() {
        mIsoProbeGeneration++;
        mIsoProbePending = false;
        if (mInternalPlayer != null) {
            mInternalPlayer.removeListener(this);
            mInternalPlayer.release();
            mInternalPlayer = null;
        }
        mIsPreparing = false;
        mSpeedPlaybackParameters = null;
        resetRenderingState();
        mOnRenderedFirstFrameListener = null;
    }

    public final void setDecodeModes(int audioMode, int videoMode) {
        mAudioDecodeMode = audioMode;
        mVideoDecodeMode = videoMode;
        mRetriedVideoSoftware = false;
        mMediaCodecSelector.setVideoMode(videoMode);
        if (mTrackSelector instanceof MobileDecodeTrackSelector) {
            ((MobileDecodeTrackSelector) mTrackSelector).setDecodeModes(audioMode, videoMode);
        }
    }

    /** 供 core 渲染器工厂共用软/硬解筛选器。 */
    public final MobileMediaCodecSelector mediaCodecSelector() {
        return mMediaCodecSelector;
    }

    public final Map<String, String> getPlaybackDiagnostics() { return mDiagnostics.snapshot(mInternalPlayer); }

    /**
     * 播放参数 OSD 用：当前选中轨道的格式与实时状态，键与移动端 ParamRow.key 对应。
     * 总码率优先轨道声明值；无声明（单清单源）用分片实测兜底并标注。
     * video_bitrate/audio_bitrate 只放按轨实测值并标注「（实测）」，不放声明值：
     * 分离声明优先由会话层保证，混流无分离声明时才读这里的实测兜底，
     * 无实测样本时不放该键（会话层显示未知）。
     */
    public final Map<String, String> getPlaybackParams() {
        Map<String, String> info = new java.util.LinkedHashMap<>();
        Format video = actualTrackFormat(C.TRACK_TYPE_VIDEO);
        Format audio = actualTrackFormat(C.TRACK_TYPE_AUDIO);
        if (video != null && video.width > 0 && video.height > 0) {
            info.put("resolution", video.width + "×" + video.height);
        }
        if (video != null && video.frameRate > 0) {
            info.put("frame_rate", trimNumber(video.frameRate) + " fps");
        } else {
            int fps = mDiagnostics.renderedFps();
            info.put("frame_rate", fps > 0 ? fps + " fps（实测）" : "未知");
        }
        int bitrate = video == null ? 0 : (video.bitrate > 0 ? video.bitrate : video.averageBitrate);
        if (bitrate > 0) {
            info.put("bitrate", String.format(java.util.Locale.ROOT, "%.2f Mbps", bitrate / 1_000_000d));
        } else {
            long measured = mDiagnostics.measuredBitrateBps();
            info.put("bitrate", measured > 0
                    ? String.format(java.util.Locale.ROOT, "%.2f Mbps（实测）", measured / 1_000_000d)
                    : "未知");
        }
        long measuredVideoBitrate = mDiagnostics.measuredTrackBitrateBps(C.TRACK_TYPE_VIDEO);
        if (measuredVideoBitrate > 0) {
            info.put("video_bitrate", measuredBitrateLabel(measuredVideoBitrate));
        }
        long measuredAudioBitrate = mDiagnostics.measuredTrackBitrateBps(C.TRACK_TYPE_AUDIO);
        if (measuredAudioBitrate > 0) {
            info.put("audio_bitrate", measuredBitrateLabel(measuredAudioBitrate));
        }
        if (video != null) info.put("video_codec", codecLabel(video));
        if (audio != null) {
            info.put("audio_codec", codecLabel(audio));
            StringBuilder spec = new StringBuilder();
            if (audio.channelCount > 0) spec.append(audio.channelCount).append(" 声道");
            if (audio.sampleRate > 0) {
                if (spec.length() > 0) spec.append(" · ");
                spec.append(audio.sampleRate).append(" Hz");
            }
            if (audio.language != null && !"und".equals(audio.language)) {
                if (spec.length() > 0) spec.append(" · ");
                spec.append(audio.language);
            }
            if (spec.length() > 0) info.put("audio_spec", spec.toString());
        }
        Map<String, String> diag = mDiagnostics.snapshot(mInternalPlayer);
        putIfPresent(info, "decode_mode", diag.get("视频解码方式"));
        putIfPresent(info, "video_decoder",
                formatDecoder(diag.get("视频解码方式"), diag.get("视频解码器")));
        putIfPresent(info, "audio_decoder",
                formatDecoder(diag.get("音频解码方式"), diag.get("音频解码器")));
        putIfPresent(info, "dropped", diag.get("视频丢帧"));
        putIfPresent(info, "render_fps", diag.get("采样区间渲染帧率"));
        putIfPresent(info, "color", diag.get("色彩信息"));
        if (mInternalPlayer != null) {
            long bufferedMs = Math.max(0L, mInternalPlayer.getTotalBufferedDuration());
            info.put("buffered", String.format(java.util.Locale.ROOT, "%.1f 秒", bufferedMs / 1000d));
            String state;
            switch (mInternalPlayer.getPlaybackState()) {
                case Player.STATE_BUFFERING: state = "缓冲中"; break;
                case Player.STATE_READY: state = mInternalPlayer.isPlaying() ? "播放中" : "已暂停"; break;
                case Player.STATE_ENDED: state = "已结束"; break;
                default: state = "空闲"; break;
            }
            if (mInternalPlayer.isLoading() && mInternalPlayer.getPlaybackState() == Player.STATE_READY) {
                state += " · 加载中";
            }
            info.put("state", state);
        }
        return info;
    }

    /**
     * 实际正在播的轨格式：优先 downstream（渲染器正在读的分片所属轨）。
     * 手动切轨接续时后续分片目标已是新轨，但已缓冲旧轨还在播，downstream
     * 读到第一片新轨才变；同编码同分辨率仅码率不同的变体切换时，
     * getVideoFormat() 因抽取器格式相等不再更新，会停在首片初始轨，
     * 所以它只能作渐进式单文件（无 downstream 事件）的兜底。
     * OSD 码率、视轨菜单高亮、实测标注共用这一份实际格式。
     */
    @Nullable
    public final Format actualTrackFormat(int trackType) {
        Format downstream = mDiagnostics.downstreamFormat(trackType);
        if (downstream != null) {
            Format mapped = findTrackFormat(trackType, downstream);
            return mapped != null ? mapped : downstream;
        }
        return selectedFormat(trackType);
    }

    /**
     * 播放参数认渲染器实际正在播的格式。手动切轨接续时后续分片目标已是新轨，
     * 但已缓冲旧轨还在播；用 Tracks.Group.isTrackSelected 会把自适应整组/目标轨
     * 误报成实际轨。实际格式还没出来时才退回 selection 目标。
     */
    @Nullable
    private Format selectedFormat(int trackType) {
        if (mInternalPlayer == null) return null;
        Format actual = trackType == C.TRACK_TYPE_VIDEO
                ? mInternalPlayer.getVideoFormat()
                : trackType == C.TRACK_TYPE_AUDIO
                        ? mInternalPlayer.getAudioFormat()
                        : null;
        if (actual != null) {
            // 渲染器格式可能不带声明码率/分辨率细节，尽量映射回轨道格式再展示。
            Format mapped = findTrackFormat(trackType, actual);
            return mapped != null ? mapped : actual;
        }
        androidx.media3.exoplayer.trackselection.TrackSelectionArray selections =
                mInternalPlayer.getCurrentTrackSelections();
        for (int i = 0; i < selections.length; i++) {
            androidx.media3.exoplayer.trackselection.TrackSelection selection =
                    selections.get(i);
            if (selection instanceof androidx.media3.exoplayer.trackselection.ExoTrackSelection
                    && selection.getTrackGroup().type == trackType) {
                return ((androidx.media3.exoplayer.trackselection.ExoTrackSelection) selection)
                        .getSelectedFormat();
            }
        }
        for (Tracks.Group group : mInternalPlayer.getCurrentTracks().getGroups()) {
            if (group.getType() != trackType) continue;
            for (int i = 0; i < group.length; i++) {
                if (group.isTrackSelected(i)) return group.getTrackFormat(i);
            }
        }
        return null;
    }

    @Nullable
    private Format findTrackFormat(int trackType, Format actual) {
        // 评分取最高分一条：实际格式与候选格式字段不逐项相等（见
        // MobileDecodeTrackSelector.actualMatchScore），逐项匹配会全部落空。
        Format best = null;
        int bestScore = Integer.MIN_VALUE;
        for (Tracks.Group group : mInternalPlayer.getCurrentTracks().getGroups()) {
            if (group.getType() != trackType) continue;
            for (int i = 0; i < group.length; i++) {
                Format candidate = group.getTrackFormat(i);
                int score = MobileDecodeTrackSelector.actualMatchScore(candidate, actual);
                if (score > bestScore) {
                    bestScore = score;
                    best = candidate;
                }
            }
        }
        return bestScore >= 150 ? best : null;
    }

    @Nullable
    private static String formatDecoder(@Nullable String mode, @Nullable String name) {
        if (name == null || name.isEmpty()) return null;
        if (mode == null || mode.isEmpty() || "等待初始化".equals(name)) return name;
        return mode + " · " + name;
    }

    private static void putIfPresent(Map<String, String> info, String key, @Nullable String value) {
        if (value != null && !value.isEmpty()) info.put(key, value);
    }

    /** 分片实测码率，供视轨名在无声明值时兜底（仅当前选中轨有样本）。 */
    protected final long measuredBitrateBps() { return mDiagnostics.measuredBitrateBps(); }

    /** 按轨实测码率标签，格式与会话层声明值一致：≥1 Mbps 两位小数 Mbps，其余整数 Kbps。 */
    private static String measuredBitrateLabel(long bitrateBps) {
        String value = bitrateBps >= 1_000_000L
                ? String.format(java.util.Locale.ROOT, "%.2f Mbps", bitrateBps / 1_000_000d)
                : (bitrateBps / 1000L) + " Kbps";
        return value + "（实测）";
    }

    protected final int renderedFps() { return mDiagnostics.renderedFps(); }

    private static String codecLabel(Format format) {
        String name = shortCodecLabel(format);
        return name.isEmpty() ? "未知" : name;
    }

    /** 编码短名：avc1.640028→AVC、mp4a.40.2→AAC，不带 profile 长串。 */
    public static String shortCodecLabel(Format format) {
        String raw = format.codecs != null && !format.codecs.isEmpty() ? format.codecs
                : format.sampleMimeType == null ? ""
                : format.sampleMimeType.substring(format.sampleMimeType.indexOf('/') + 1);
        String c = raw.trim().toLowerCase(java.util.Locale.ROOT);
        if (c.isEmpty()) return "";
        if (c.startsWith("avc")) return "AVC";
        if (c.startsWith("hev") || c.startsWith("hvc")) return "HEVC";
        if (c.startsWith("vp09") || c.startsWith("vp9")) return "VP9";
        if (c.startsWith("vp08") || c.startsWith("vp8")) return "VP8";
        if (c.startsWith("av01") || c.equals("av1")) return "AV1";
        if (c.startsWith("mp4a")) return "AAC";
        if (c.startsWith("ec-3") || c.startsWith("eac3")) return "E-AC3";
        if (c.startsWith("ac-3") || c.startsWith("ac3")) return "AC3";
        if (c.startsWith("mp4v")) return "MPEG-4";
        int dot = c.indexOf('.');
        return (dot > 0 ? c.substring(0, dot) : c).toUpperCase(java.util.Locale.ROOT);
    }

    private static String trimNumber(float value) {
        return value == Math.round(value)
                ? String.valueOf(Math.round(value))
                : String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    public final List<MediaChapter> getDiscChapters() {
        return mInternalPlayer == null ? Collections.emptyList() : mInternalPlayer.getCurrentMediaChapters();
    }

    public final List<MediaEdition> getDiscEditions() {
        return mInternalPlayer == null ? Collections.emptyList() : mInternalPlayer.getCurrentMediaEditions();
    }

    public final void selectDiscChapter(MediaChapter chapter) {
        if (mInternalPlayer != null) mInternalPlayer.selectChapter(chapter);
    }

    public final void selectDiscEdition(MediaEdition edition) {
        if (mInternalPlayer != null) mInternalPlayer.selectEdition(edition);
    }

    public void setTrackSelector(TrackSelector trackSelector) {
        mTrackSelector = trackSelector;
    }

    public void setRenderersFactory(RenderersFactory renderersFactory) {
        mRenderersFactory = renderersFactory;
    }

    public void setLoadControl(LoadControl loadControl) {
        mLoadControl = loadControl;
    }

    /** Initial preparation policy; ordinary players retain automatic playback. */
    protected final void setPlayWhenPrepared(boolean playWhenPrepared) {
        mPlayWhenPrepared = playWhenPrepared;
    }

    /** Register on the application thread; replays a frame already rendered for this source. */
    public final void setOnRenderedFirstFrameListener(Runnable listener) {
        mOnRenderedFirstFrameListener = listener;
        if (listener != null && mRenderedFirstFrame) listener.run();
    }

    public final boolean hasRenderedFirstFrame() {
        return mRenderedFirstFrame;
    }

    /** Audio-only media can be ready for playback without ever rendering a video frame. */
    public final boolean isAudioOnlyReady() {
        if (mInternalPlayer == null || mInternalPlayer.getPlaybackState() != Player.STATE_READY) return false;
        Tracks tracks = mInternalPlayer.getCurrentTracks();
        return tracks.isTypeSelected(C.TRACK_TYPE_AUDIO) && !tracks.containsType(C.TRACK_TYPE_VIDEO);
    }

    private void resetRenderingState() {
        mRenderedFirstFrame = false;
        mRenderingStartSent = false;
    }

    @Override
    public void setDataSource(String path, Map<String, String> headers) {
        Log.i("Tvbox-runtime","echo-setDataSource:"+path);
        currentPlayPath = path;
        currentHeaders = copyHeaders(headers);
        mRetriedAsHls = false;
        mRetriedVideoSoftware = false;
        mDiagnostics.reset();
        mExternalPgsUri = null;
        mSelectExternalPgs = false;
        mRendererDecisionsLogged = false;
        resetRenderingState();
        if (mTrackSelector instanceof MobileDecodeTrackSelector) {
            ((MobileDecodeTrackSelector) mTrackSelector).resetDecisionLog();
        }
        mIsoProbeGeneration++;
        mIsoProbePending = false;
        mMediaSource = mMediaSourceHelper.getPlaybackSource(path, copyHeaders(currentHeaders), dolbyVisionOutputPolicy);
        mIsIsoSource = mMediaSource instanceof androidx.media3.exoplayer.source.iso.IsoMediaSource;
        String container = mIsIsoSource ? "ISO/BDMV"
                : mMediaSourceHelper.shouldProbeForIso(path, currentHeaders) ? "原盘签名探测中" : "常规";
        PlaybackEventLog.log("设置播放源，容器类型 " + container);
    }

    /** 音频解码模式，诊断报告用 */
    public String describeAudioDecodeMode() {
        return mAudioDecodeMode == MobileDecodeTrackSelector.PLATFORM ? "系统" : "自动";
    }

    @Override
    public void setDataSource(AssetFileDescriptor fd) {
        // 不支持AssetFileDescriptor方式
    }

    @Override
    public void start() {
        if (mInternalPlayer == null)
            return;
        mInternalPlayer.setPlayWhenReady(true);
    }

    @Override
    public void pause() {
        if (mInternalPlayer == null)
            return;
        mInternalPlayer.setPlayWhenReady(false);
    }

    @Override
    public void stop() {
        if (mInternalPlayer == null)
            return;
        if (mIsoProbePending) {
            mIsoProbeGeneration++;
            mIsoProbePending = false;
            mIsPreparing = false;
        }
        mInternalPlayer.stop();
    }

    @Override
    public void prepareAsync() {
        if (mInternalPlayer == null || mMediaSource == null) return;
        if (mSpeedPlaybackParameters != null) {
            mInternalPlayer.setPlaybackParameters(mSpeedPlaybackParameters);
        }
        mIsPreparing = true;
        resetRenderingState();
        if (currentPlayPath != null
                && mMediaSourceHelper.shouldProbeForIso(currentPlayPath, currentHeaders)) {
            if (mIsoProbePending) return;
            mIsoProbePending = true;
            final long generation = ++mIsoProbeGeneration;
            final String path = currentPlayPath;
            final Map<String, String> headers = copyHeaders(currentHeaders);
            ISO_PROBE_EXECUTOR.execute(() -> {
                boolean isIso = mMediaSourceHelper.isIsoDiscImage(path, headers);
                mMainHandler.post(() -> {
                    if (generation != mIsoProbeGeneration || mInternalPlayer == null) return;
                    mIsoProbePending = false;
                    if (isIso) {
                        Map<String, String> isoHeaders = copyHeaders(headers);
                        isoHeaders.put(ExoMediaSourceHelper.HEADER_FORMAT, "iso");
                        mMediaSource = mMediaSourceHelper.getPlaybackSource(path, isoHeaders, dolbyVisionOutputPolicy);
                        if (mExternalPgsUri != null) {
                            mMediaSource = mMediaSourceHelper.withPgsSubtitle(
                                    mMediaSource, mExternalPgsUri, copyHeaders(headers));
                        }
                    }
                    mIsIsoSource = isIso;
                    PlaybackEventLog.log("原盘签名探测完成：" + (isIso ? "识别为 ISO/UDF" : "非 ISO，按常规容器播放"));
                    prepareResolvedSource();
                });
            });
            return;
        }
        prepareResolvedSource();
    }

    private void prepareResolvedSource() {
        if (mInternalPlayer == null || mMediaSource == null) return;
        StartupTiming.mark(StartupTiming.Stage.PREPARE);
        mInternalPlayer.setMediaSource(mMediaSource, isLive() ? C.TIME_UNSET : getStartPosition());
        markStartPositionApplied();
        mInternalPlayer.prepare();
    }

    @Override
    public void reset() {
        mIsoProbeGeneration++;
        mIsoProbePending = false;
        resetRenderingState();
        if (mInternalPlayer != null) {
            mInternalPlayer.stop();
            mInternalPlayer.clearMediaItems();
            mIsPreparing = false;
            mRetriedAsHls = false;
        }
    }

    @Override
    public boolean keepRenderViewOnReset() {
        return true;
    }

    @Override
    public boolean isPlaying() {
        if (mInternalPlayer == null)
            return false;
        int state = mInternalPlayer.getPlaybackState();
        switch (state) {
            case Player.STATE_BUFFERING:
            case Player.STATE_READY:
                return mInternalPlayer.getPlayWhenReady();
            case Player.STATE_IDLE:
            case Player.STATE_ENDED:
            default:
                return false;
        }
    }

    @Override
    public boolean isSeekable() {
        if (isLive()) return false;
        // Preserve initial VOD resume/preload before the source reports its timeline.
        return mInternalPlayer == null || mIsPreparing
                || mInternalPlayer.getCurrentTimeline().isEmpty()
                || mInternalPlayer.isCurrentMediaItemSeekable();
    }

    @Override
    public void seekTo(long time) {
        if (mInternalPlayer == null || !isSeekable())
            return;
        mInternalPlayer.seekTo(time);
    }

    /** 真释放（退出详情时调用）；切集走 initPlayer 复用，不经过这里。 */
    @Override
    public void release() {
        releaseInternalPlayerForRebuild();
        mMediaSource = null;
        currentPlayPath = null;
        currentHeaders = null;
        mExternalPgsUri = null;
        mSelectExternalPgs = false;
        mRetriedAsHls = false;
        mRetriedVideoSoftware = false;
        mDiagnostics.reset();
    }

    @Override
    public long getCurrentPosition() {
        if (mInternalPlayer == null)
            return 0;
        return mInternalPlayer.getCurrentPosition();
    }

    @Override
    public long getDuration() {
        if (mInternalPlayer == null)
            return 0;
        return mInternalPlayer.getDuration();
    }

    @Override
    public int getBufferedPercentage() {
        return mInternalPlayer == null ? 0 : mInternalPlayer.getBufferedPercentage();
    }

    @Override
    public void setSurface(Surface surface) {
        if (mInternalPlayer != null) {
            mInternalPlayer.setVideoSurface(surface);
        }
    }

    @Override
    public void setDisplay(SurfaceHolder holder) {
        if (holder == null)
            setSurface(null);
        else
            setSurface(holder.getSurface());
    }

    @Override
    public void setVolume(float leftVolume, float rightVolume) {
        if (mInternalPlayer != null)
            mInternalPlayer.setVolume((leftVolume + rightVolume) / 2);
    }

    @Override
    public void setLooping(boolean isLooping) {
        if (mInternalPlayer != null)
            mInternalPlayer.setRepeatMode(isLooping ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF);
    }

    @Override
    public void setOptions() {
        mInternalPlayer.setPlayWhenReady(mPlayWhenPrepared);
    }

    @Override
    public void setSpeed(float speed) {
        PlaybackParameters playbackParameters = new PlaybackParameters(speed);
        mSpeedPlaybackParameters = playbackParameters;
        if (mInternalPlayer != null) {
            mInternalPlayer.setPlaybackParameters(playbackParameters);
        }
    }

    @Override
    public float getSpeed() {
        if (mSpeedPlaybackParameters != null) {
            return mSpeedPlaybackParameters.speed;
        }
        return 1f;
    }

    @Override
    public long getTcpSpeed() {
        return PlaybackDownloadSpeed.INSTANCE.bytesPerSecond();
    }

    /** 进程内累计下载字节，与网速同源（只数播放器网络下载）；播放器未创建时也能读，供会话记基线。 */
    public static long downloadedBytesTotal() {
        return PlaybackDownloadSpeed.INSTANCE.totalBytes();
    }

    @Override
    public void onPlaybackStateChanged(int playbackState) {
        PlaybackEventLog.log("播放状态 " + playbackStateName(playbackState)
                + (mIsPreparing ? "（起播中）" : ""));
        if (playbackState == Player.STATE_READY) {
            StartupTiming.mark(StartupTiming.Stage.READY);
        }
        if (mIsPreparing) {
            if (playbackState == Player.STATE_READY) {
                mIsPreparing = false;
                if (mPlayerEventListener != null) mPlayerEventListener.onPrepared();
                maybeNotifyRenderingStart();
            }
            return;
        }
        if (mPlayerEventListener == null) return;
        switch (playbackState) {
            case Player.STATE_BUFFERING:
                mPlayerEventListener.onInfo(MEDIA_INFO_BUFFERING_START, getBufferedPercentage());
                break;
            case Player.STATE_READY:
                mPlayerEventListener.onInfo(MEDIA_INFO_BUFFERING_END, getBufferedPercentage());
                maybeNotifyRenderingStart();
                break;
            case Player.STATE_ENDED:
                mPlayerEventListener.onCompletion();
                break;
        }
    }

    @Override
    public void onRenderedFirstFrame() {
        StartupTiming.mark(StartupTiming.Stage.FIRST_FRAME);
        if (mInternalPlayer == null) return;
        if (!mRenderedFirstFrame) {
            mRenderedFirstFrame = true;
            Runnable listener = mOnRenderedFirstFrameListener;
            if (listener != null) listener.run();
        }
        maybeNotifyRenderingStart();
    }

    @Override
    public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
        if (playWhenReady) maybeNotifyRenderingStart();
    }

    @Override
    public void onTracksChanged(Tracks tracks) {
        if (!tracks.getGroups().isEmpty()) {
            StartupTiming.mark(StartupTiming.Stage.TRACKS);
        }
        if (mSelectExternalPgs && trackSelector != null) {
            for (Tracks.Group group : tracks.getGroups()) {
                for (int i = 0; i < group.length; i++) {
                    if ("外挂 PGS".equals(group.getTrackFormat(i).label)) {
                        mSelectExternalPgs = false;
                        trackSelector.setParameters(trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(new TrackSelectionOverride(group.getMediaTrackGroup(), i)));
                        break;
                    }
                }
            }
        }
        logRendererDecisionsOnce();
        maybeNotifyRenderingStart();
    }

    /** 轨道映射完成后的渲染器判定记录（去重，一次数据源只记一次），诊断报告用 */
    private void logRendererDecisionsOnce() {
        if (mRendererDecisionsLogged || !(mTrackSelector instanceof MobileDecodeTrackSelector)) return;
        mRendererDecisionsLogged = true;
        String decisions = ((MobileDecodeTrackSelector) mTrackSelector).describeRendererDecisions();
        if (!decisions.isEmpty()) {
            PlaybackEventLog.log("渲染器判定 " + decisions);
        }
    }

    private void maybeNotifyRenderingStart() {
        if (mRenderingStartSent || mIsPreparing || mInternalPlayer == null
                || !mInternalPlayer.getPlayWhenReady() || mPlayerEventListener == null) return;
        // Audio has no video first-frame callback. Keep its existing PLAYING notification,
        // but do not expose it through the video-only first-frame listener.
        if (mRenderedFirstFrame || isAudioOnlyReady()) {
            mRenderingStartSent = true;
            mPlayerEventListener.onInfo(MEDIA_INFO_RENDERING_START, 0);
        }
    }

    private static String playbackStateName(int state) {
        switch (state) {
            case Player.STATE_IDLE: return "IDLE";
            case Player.STATE_BUFFERING: return "缓冲中";
            case Player.STATE_READY: return "就绪";
            case Player.STATE_ENDED: return "播放结束";
            default: return "未知(" + state + ")";
        }
    }

    @Override
    public void onPlayerError(PlaybackException error) {
        Log.e("Tvbox-runtime", "echo-Exo player error: " + currentPlayPath, error);
        if (retryAsHls(error)) {
            PlaybackEventLog.log("进入错误处理：转 HLS 重试");
            return;
        }
        PlaybackEventLog.log("进入错误处理：无可用恢复，报错给用户");
        if (mPlayerEventListener != null) {
            mPlayerEventListener.onError();
        }
    }

    /** Adds a SUP track once; keeps the existing source headers and playback state. */
    public final void setExternalPgsSubtitle(String uri) {
        if (uri == null || uri.equals(mExternalPgsUri) || mInternalPlayer == null || mMediaSource == null) return;
        mExternalPgsUri = uri;
        mSelectExternalPgs = true;
        long position = isLive() ? C.TIME_UNSET : Math.max(0, mInternalPlayer.getCurrentPosition());
        mMediaSource = mMediaSourceHelper.withPgsSubtitle(mMediaSource, uri, copyHeaders(currentHeaders));
        mInternalPlayer.setMediaSource(mMediaSource, position);
        mInternalPlayer.prepare();
    }

    private boolean retryAsHls(PlaybackException error) {
        if (mRetriedAsHls || mInternalPlayer == null || currentPlayPath == null) {
            return false;
        }
        if (!isContainerParsingError(error)) {
            return false;
        }
        MediaSource primarySource = unwrapMediaSource(mMediaSource);
        if (!(primarySource instanceof ProgressiveMediaSource)
                || !mMediaSourceHelper.canRetryAsHls(currentPlayPath, currentHeaders)) return false;
        mRetriedAsHls = true;
        Log.i("Tvbox-runtime", "echo-Exo retry as HLS: " + currentPlayPath);
        mDiagnostics.onHlsRetry();
        mMediaSource = mMediaSourceHelper.getHlsMediaSource(currentPlayPath, copyHeaders(currentHeaders));
        if (mExternalPgsUri != null) mMediaSource = mMediaSourceHelper.withPgsSubtitle(
                mMediaSource, mExternalPgsUri, copyHeaders(currentHeaders));
        mIsPreparing = true;
        resetRenderingState();
        StartupTiming.mark(StartupTiming.Stage.PREPARE);
        mInternalPlayer.setMediaSource(mMediaSource, isLive() ? C.TIME_UNSET : getStartPosition());
        markStartPositionApplied();
        mInternalPlayer.prepare();
        // Preserve an explicitly paused preload when retrying a misidentified HLS source.
        return true;
    }

    private boolean isContainerParsingError(PlaybackException error) {
        int errorCode = error.errorCode;
        return errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED
                || errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED;
    }

    private static MediaSource unwrapMediaSource(@Nullable MediaSource source) {
        MediaSource current = source;
        while (current != null) {
            if (current instanceof MergingMediaSource) {
                current = ((MergingMediaSource) current).getPrimarySource();
            } else {
                break;
            }
        }
        return current;
    }

    private Map<String, String> copyHeaders(Map<String, String> headers) {
        return headers == null ? null : new HashMap<>(headers);
    }

    @Override
    public void onVideoSizeChanged(VideoSize videoSize) {
        if (mPlayerEventListener != null) {
            mPlayerEventListener.onVideoSizeChanged(videoSize.width, videoSize.height);
            if (videoSize.unappliedRotationDegrees > 0) {
                mPlayerEventListener.onInfo(MEDIA_INFO_VIDEO_ROTATION_CHANGED, videoSize.unappliedRotationDegrees);
            }
        }
    }
}
