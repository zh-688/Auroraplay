package com.github.tvbox.osc.player;

import android.content.Context;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.common.util.Clock;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.exoplayer.RenderersFactory;
import androidx.media3.exoplayer.analytics.DefaultAnalyticsCollector;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;
import androidx.media3.exoplayer.trackselection.MappingTrackSelector;
import androidx.media3.exoplayer.trackselection.TrackSelection;
import androidx.media3.exoplayer.trackselection.TrackSelectionArray;
import androidx.media3.exoplayer.trackselection.TrackSelector;
import androidx.media3.exoplayer.upstream.Allocator;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;

import com.github.tvbox.osc.player.exo.ExoMediaSourceHelper;
import com.github.tvbox.osc.player.exo.MobileDecodeTrackSelector;
import com.github.tvbox.osc.player.exo.MobileMediaCodecSelector;
import com.github.tvbox.osc.player.exo.MobilePlaybackDiagnostics;
import com.github.tvbox.osc.player.exo.MobileRenderersFactory;
import com.github.tvbox.osc.player.exo.PlaybackDownloadSpeed;
import com.github.tvbox.osc.util.AudioTrackMemory;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.Settings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 拾光播放器：一层直用官方 Media3 ExoPlayer（大工程 2）。
 *
 * <p>旧三层包装已合并删除：doikki AbstractPlayer（抽象接口）+
 * ExoMediaPlayer（Media3 适配）+ core ExoPlayer（缓冲/轨道/字幕定制）
 * 现在是这一个类。状态机事件仍经 {@link PlayerEventListener} 回给
 * MyVideoView；界面层需要 Media3 本体时走 {@link #getExoPlayer()}，
 * 字幕引擎直接绑定 Media3 Player 接口，不再经抽象层转手。
 *
 * <p>行为与合并前逐项一致：切集复用内部实例、最低码率锁定、手动
 * 切轨接续、缓冲设置指纹重建、内嵌字幕延时、PGS 外挂、HLS 误判
 * 重试、软硬解档位、诊断/OSD 数据全部保留原实现。
 */
public class MobileExoPlayer implements Player.Listener {

    /** 视频/音频开始渲染 */
    public static final int MEDIA_INFO_RENDERING_START = 3;
    /** 缓冲开始 */
    public static final int MEDIA_INFO_BUFFERING_START = 701;
    /** 缓冲结束 */
    public static final int MEDIA_INFO_BUFFERING_END = 702;
    /** 视频旋转信息 */
    public static final int MEDIA_INFO_VIDEO_ROTATION_CHANGED = 10001;

    /** 播放器事件回调（MyVideoView 状态机） */
    protected PlayerEventListener mPlayerEventListener;

    private volatile long mStartPosition;
    private volatile boolean mStartPositionApplied;
    private boolean mIsLive;

    public interface PlayerEventListener {
        void onError();

        void onCompletion();

        void onInfo(int what, int extra);

        void onPrepared();

        void onVideoSizeChanged(int width, int height);
    }

    public void setPlayerEventListener(PlayerEventListener playerEventListener) {
        this.mPlayerEventListener = playerEventListener;
    }

    /** 设置当前数据源准备完成后的起始播放位置，prepare 前应用。 */
    public void setStartPosition(long position) {
        mStartPosition = Math.max(0, position);
        mStartPositionApplied = false;
    }

    protected final long getStartPosition() {
        return mStartPosition;
    }

    protected final void markStartPositionApplied() {
        mStartPositionApplied = true;
    }

    public final boolean isStartPositionApplied() {
        return mStartPositionApplied;
    }

    /** 当前请求的直播标志，在初始化播放器前设置。 */
    public void setLive(boolean live) {
        mIsLive = live;
    }

    public boolean isLive() {
        return mIsLive;
    }

    /** Media3 本体；initPlayer 前为 null。界面/字幕/后台直用它。 */
    @Nullable
    public ExoPlayer getExoPlayer() {
        return mInternalPlayer;
    }

    public MobileExoPlayer(Context context) {
        mAppContext = context.getApplicationContext();
        mMediaSourceHelper = ExoMediaSourceHelper.getInstance(context);
        setLoadControl(new ManualSwitchLoadControl(buildLoadControl(), this));
        setRenderersFactory(buildRenderersFactory(context));
        builtSettingsFingerprint = settingsFingerprint();
        LOG.i("echo-exo-default-load-control");
        memory = AudioTrackMemory.getInstance(context);
    }


    protected Context mAppContext;
    protected ExoPlayer mInternalPlayer;
    protected MediaSource mMediaSource;
    // 官方 MergingMediaSource 不暴露主源（蜂蜜专有 getPrimarySource），自己记一份。
    private MediaSource mPrimaryMediaSource;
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
    private final MobilePlaybackDiagnostics mDiagnostics = new MobilePlaybackDiagnostics();
    private String mExternalPgsUri;
    private boolean mSelectExternalPgs;


    /**
     * 初始化/复用播放器。已有实例时不释放重建，只停掉旧源并逐项重置状态
     * （见 {@link #resetForReuse()}），切集/换线只换 MediaSource；
     * 真正释放只在 {@link #release()}（退出详情）发生。
     * 注意解码器本身在 stop 时就已随渲染器停用释放，复用省的是播放器
     * 内部线程、轨道选择器、加载控制与分析器等对象的重建，不是解码器常驻。
     */
    private void initInternalPlayer() {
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
            mRenderersFactory = new MobileRenderersFactory(mAppContext, mDiagnostics)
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
        // 停旧源并清空队列；渲染面先摘掉，MyVideoView 随后重建渲染层重新绑定。
        mInternalPlayer.stop();
        mInternalPlayer.clearMediaItems();
        mInternalPlayer.setVideoSurface(null);
        // 轨道：override/禁用/偏好全清，最低码率重新锁定，手动目标与待生效清除。
        resetSelectorState();
        // 播放参数回默认：倍速 1（会话层 PREPARED 时重设）、不循环、不随机、音量满
        // （MyVideoView.setOptions 紧接着按静音状态重设音量与循环）。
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
        mMediaSource = null;
        mPrimaryMediaSource = null;
        currentPlayPath = null;
        currentHeaders = null;
        resetRenderingState();
        mOnRenderedFirstFrameListener = null;
        // playWhenReady 回到初始策略（默认自动播放）。
        setOptions();
    }

    /**
     * 只释放内部 ExoPlayer、保留本对象与选择器/加载控制等字段，
     * 供子类在缓冲等建实例时才生效的设置变更后重建内部实例。
     * 下一次 initPlayer 走新建路径并重置选择器状态。
     */
    protected final void releaseInternalPlayerForRebuild() {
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

    /** 供 core 渲染器工厂共用诊断计数（按轨实测码率）。 */
    protected final MobilePlaybackDiagnostics diagnostics() {
        return mDiagnostics;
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
     *
     * 只算 keys 里可见的行：隐藏行不取格式、不算实测码率、不拼诊断快照。
     * video/audio 是调用方已取好的实际轨格式快照（可为 null 表示无此轨），
     * 与会话层单轨声明判断共用同一份，不重复 actualTrackFormat 扫描。
     */
    public final Map<String, String> getPlaybackParams(Set<String> keys, Format video, Format audio) {
        Map<String, String> info = new java.util.LinkedHashMap<>();
        if (keys.contains("resolution") && video != null && video.width > 0 && video.height > 0) {
            info.put("resolution", video.width + "×" + video.height);
        }
        if (keys.contains("frame_rate")) {
            if (video != null && video.frameRate > 0) {
                info.put("frame_rate", trimNumber(video.frameRate) + " fps");
            } else {
                int fps = mDiagnostics.renderedFps();
                info.put("frame_rate", fps > 0 ? fps + " fps（实测）" : "未知");
            }
        }
        if (keys.contains("bitrate")) {
            int bitrate = video == null ? 0 : (video.bitrate > 0 ? video.bitrate : video.averageBitrate);
            if (bitrate > 0) {
                info.put("bitrate", String.format(java.util.Locale.ROOT, "%.2f Mbps", bitrate / 1_000_000d));
            } else {
                long measured = mDiagnostics.measuredBitrateBps();
                info.put("bitrate", measured > 0
                        ? String.format(java.util.Locale.ROOT, "%.2f Mbps（实测）", measured / 1_000_000d)
                        : "未知");
            }
        }
        if (keys.contains("video_bitrate")) {
            long measuredVideoBitrate = mDiagnostics.measuredTrackBitrateBps(C.TRACK_TYPE_VIDEO);
            if (measuredVideoBitrate > 0) {
                info.put("video_bitrate", measuredBitrateLabel(measuredVideoBitrate));
            }
        }
        if (keys.contains("audio_bitrate")) {
            long measuredAudioBitrate = mDiagnostics.measuredTrackBitrateBps(C.TRACK_TYPE_AUDIO);
            if (measuredAudioBitrate > 0) {
                info.put("audio_bitrate", measuredBitrateLabel(measuredAudioBitrate));
            }
        }
        if (keys.contains("video_codec") && video != null) info.put("video_codec", codecLabel(video));
        if (audio != null && (keys.contains("audio_codec") || keys.contains("audio_spec"))) {
            if (keys.contains("audio_codec")) info.put("audio_codec", codecLabel(audio));
            if (keys.contains("audio_spec")) {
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
        }
        if (keys.contains("decode_mode") || keys.contains("video_decoder")
                || keys.contains("audio_decoder") || keys.contains("dropped")
                || keys.contains("render_fps") || keys.contains("color")) {
            Map<String, String> diag = mDiagnostics.snapshot(mInternalPlayer);
            if (keys.contains("decode_mode")) putIfPresent(info, "decode_mode", diag.get("视频解码方式"));
            if (keys.contains("video_decoder")) {
                putIfPresent(info, "video_decoder",
                        formatDecoder(diag.get("视频解码方式"), diag.get("视频解码器")));
            }
            if (keys.contains("audio_decoder")) {
                putIfPresent(info, "audio_decoder",
                        formatDecoder(diag.get("音频解码方式"), diag.get("音频解码器")));
            }
            if (keys.contains("dropped")) putIfPresent(info, "dropped", diag.get("视频丢帧"));
            if (keys.contains("render_fps")) putIfPresent(info, "render_fps", diag.get("采样区间渲染帧率"));
            if (keys.contains("color")) putIfPresent(info, "color", diag.get("色彩信息"));
        }
        if (mInternalPlayer != null && (keys.contains("buffered") || keys.contains("state"))) {
            if (keys.contains("buffered")) {
                long bufferedMs = Math.max(0L, mInternalPlayer.getTotalBufferedDuration());
                info.put("buffered", String.format(java.util.Locale.ROOT, "%.1f 秒", bufferedMs / 1000d));
            }
            if (keys.contains("state")) {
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
        }
        return info;
    }

    /** 只算指定行，格式现取；单行查询（如解码方式）走这里 */
    public final Map<String, String> getPlaybackParams(Set<String> keys) {
        boolean needVideo = keys.contains("resolution") || keys.contains("frame_rate")
                || keys.contains("bitrate") || keys.contains("video_codec");
        boolean needAudio = keys.contains("audio_codec") || keys.contains("audio_spec");
        return getPlaybackParams(keys,
                needVideo ? actualTrackFormat(C.TRACK_TYPE_VIDEO) : null,
                needAudio ? actualTrackFormat(C.TRACK_TYPE_AUDIO) : null);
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

    private void setDataSourceInternal(String path, Map<String, String> headers) {
        currentPlayPath = path;
        currentHeaders = copyHeaders(headers);
        mRetriedAsHls = false;
        mRetriedVideoSoftware = false;
        mDiagnostics.reset();
        mExternalPgsUri = null;
        mSelectExternalPgs = false;
        resetRenderingState();
        mMediaSource = mMediaSourceHelper.getPlaybackSource(path, copyHeaders(currentHeaders));
        mPrimaryMediaSource = mMediaSource;
        PlaybackEventLog.log("设置播放源");
    }

    /** 音频解码模式，诊断报告用 */
    public String describeAudioDecodeMode() {
        return mAudioDecodeMode == MobileDecodeTrackSelector.PLATFORM ? "系统" : "自动";
    }

    public void start() {
        if (mInternalPlayer == null)
            return;
        mInternalPlayer.setPlayWhenReady(true);
    }

    public void pause() {
        if (mInternalPlayer == null)
            return;
        mInternalPlayer.setPlayWhenReady(false);
    }

    public void stop() {
        if (mInternalPlayer == null)
            return;
        mInternalPlayer.stop();
    }

    public void prepareAsync() {
        if (mInternalPlayer == null || mMediaSource == null) return;
        if (mSpeedPlaybackParameters != null) {
            mInternalPlayer.setPlaybackParameters(mSpeedPlaybackParameters);
        }
        mIsPreparing = true;
        resetRenderingState();
        prepareResolvedSource();
    }

    private void prepareResolvedSource() {
        if (mInternalPlayer == null || mMediaSource == null) return;
        StartupTiming.mark(StartupTiming.Stage.PREPARE);
        mInternalPlayer.setMediaSource(mMediaSource, isLive() ? C.TIME_UNSET : getStartPosition());
        markStartPositionApplied();
        mInternalPlayer.prepare();
    }

    public void reset() {
        resetRenderingState();
        if (mInternalPlayer != null) {
            mInternalPlayer.stop();
            mInternalPlayer.clearMediaItems();
            mIsPreparing = false;
            mRetriedAsHls = false;
        }
    }

    public boolean keepRenderViewOnReset() {
        return true;
    }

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

    public boolean isSeekable() {
        if (isLive()) return false;
        // Preserve initial VOD resume/preload before the source reports its timeline.
        return mInternalPlayer == null || mIsPreparing
                || mInternalPlayer.getCurrentTimeline().isEmpty()
                || mInternalPlayer.isCurrentMediaItemSeekable();
    }

    public void seekTo(long time) {
        if (mInternalPlayer == null || !isSeekable())
            return;
        mInternalPlayer.seekTo(time);
    }

    /** 真释放（退出详情时调用）；切集走 initPlayer 复用，不经过这里。 */
    public void release() {
        releaseInternalPlayerForRebuild();
        mMediaSource = null;
        mPrimaryMediaSource = null;
        currentPlayPath = null;
        currentHeaders = null;
        mExternalPgsUri = null;
        mSelectExternalPgs = false;
        mRetriedAsHls = false;
        mRetriedVideoSoftware = false;
        mDiagnostics.reset();
    }

    public long getCurrentPosition() {
        if (mInternalPlayer == null)
            return 0;
        return mInternalPlayer.getCurrentPosition();
    }

    public long getDuration() {
        if (mInternalPlayer == null)
            return 0;
        return mInternalPlayer.getDuration();
    }

    public int getBufferedPercentage() {
        return mInternalPlayer == null ? 0 : mInternalPlayer.getBufferedPercentage();
    }

    public void setSurface(Surface surface) {
        if (mInternalPlayer != null) {
            mInternalPlayer.setVideoSurface(surface);
        }
    }

    public void setDisplay(SurfaceHolder holder) {
        if (holder == null)
            setSurface(null);
        else
            setSurface(holder.getSurface());
    }

    public void setVolume(float leftVolume, float rightVolume) {
        if (mInternalPlayer != null)
            mInternalPlayer.setVolume((leftVolume + rightVolume) / 2);
    }

    public void setLooping(boolean isLooping) {
        if (mInternalPlayer != null)
            mInternalPlayer.setRepeatMode(isLooping ? Player.REPEAT_MODE_ALL : Player.REPEAT_MODE_OFF);
    }

    public void setOptions() {
        mInternalPlayer.setPlayWhenReady(mPlayWhenPrepared);
    }

    public void setSpeed(float speed) {
        PlaybackParameters playbackParameters = new PlaybackParameters(speed);
        mSpeedPlaybackParameters = playbackParameters;
        if (mInternalPlayer != null) {
            mInternalPlayer.setPlaybackParameters(playbackParameters);
        }
    }

    public float getSpeed() {
        if (mSpeedPlaybackParameters != null) {
            return mSpeedPlaybackParameters.speed;
        }
        return 1f;
    }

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
    public void onPositionDiscontinuity(Player.PositionInfo oldPosition,
                                        Player.PositionInfo newPosition, int reason) {
        // 内嵌字幕正延时靠推迟派发：seek 后旧位置排队的 cue 不能再落到画面上，
        // 清掉待派发并按新位置当前 cue 重新派发（延时照常生效）。
        if (internalSubtitleDelayUs > 0) {
            cueDispatchGeneration++;
            cueHandler.removeCallbacksAndMessages(null);
            if (mInternalPlayer != null) dispatchCues(mInternalPlayer.getCurrentCues().cues);
        }
    }

    @Override
    public void onTracksChanged(Tracks tracks) {
        if (!tracks.getGroups().isEmpty()) {
            StartupTiming.mark(StartupTiming.Stage.TRACKS);
        }
        if (mSelectExternalPgs && trackSelector != null) {
            outer:
            for (Tracks.Group group : tracks.getGroups()) {
                for (int i = 0; i < group.length; i++) {
                    if ("外挂 PGS".equals(group.getTrackFormat(i).label)) {
                        mSelectExternalPgs = false;
                        trackSelector.setParameters(trackSelector.buildUponParameters()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(new TrackSelectionOverride(group.getMediaTrackGroup(), i)));
                        break outer;
                    }
                }
            }
        }
        maybeNotifyRenderingStart();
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
        // 不打播放地址：签名链接的 query 里带令牌，进日志即泄漏
        Log.e("Tvbox-runtime", "echo-Exo player error", error);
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
        Log.i("Tvbox-runtime", "echo-Exo retry as HLS");
        mDiagnostics.onHlsRetry();
        mMediaSource = mMediaSourceHelper.getHlsMediaSource(currentPlayPath, copyHeaders(currentHeaders));
        mPrimaryMediaSource = mMediaSource;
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

    private MediaSource unwrapMediaSource(@Nullable MediaSource source) {
        return source instanceof MergingMediaSource ? mPrimaryMediaSource : source;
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


    // 解码/缓冲设置键名、默认值、范围在注册表 Settings 登记（PLAYBACK 组）。


    private static AudioTrackMemory memory;
    private volatile long internalSubtitleDelayUs;
    /** 内嵌字幕延时调度（官方 Media3 无 setTextOffsetMs，靠推迟 cue 派发实现正延时）。 */
    private final android.os.Handler cueHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());
    private volatile long cueDispatchGeneration;
    private OnCuesListener onCuesListener;
    private boolean defaultSubtitleTrackSelected;
    private boolean defaultSubtitleTrackSelectionClosed;
    /** 字幕监听只随内部实例加一次；复用时重复 add 会导致 cues/默认字幕重复触发。 */
    private boolean cuesListenerAdded;
    /**
     * 建内部实例时才生效的设置指纹（缓冲策略）：实例复用后这些
     * 设置在设置页改完、回详情切集时必须仍能生效（此前每集新建天然生效），
     * 指纹变了就只重建内部 ExoPlayer，其余情况复用。解码档位是动态的，
     * 每次 initPlayer 按 Prefs 重设，不进指纹。
     */
    private String builtSettingsFingerprint;


    /** buildLoadControl 读到的全部 Prefs 输入，任一变化都要重建。 */
    private static String settingsFingerprint() {
        return Settings.BUFFER_START_MS.get() + "/"
                + Settings.BUFFER_REBUFFER_MS.get() + "/"
                + Settings.BUFFER_FORWARD_MS.get() + "/"
                + Settings.BUFFER_BACK_MS.get() + "/"
                + Settings.BUFFER_MEMORY_MB.get() + "/"
                + Settings.BUFFER_PRIORITY.get() + "/"
                + Settings.BUFFER_FORWARD_CUSTOM.get() + "/"
                + Settings.BUFFER_FORWARD_MIN_MS.get() + "/"
                + Settings.BUFFER_FORWARD_MAX_MS.get();
    }

    public void initPlayer() {
        setDecodeModes(Settings.AUDIO_DECODE.get(),
                Settings.VIDEO_DECODE.get());
        String fingerprint = settingsFingerprint();
        if (!fingerprint.equals(builtSettingsFingerprint)) {
            builtSettingsFingerprint = fingerprint;
            setLoadControl(new ManualSwitchLoadControl(buildLoadControl(), this));
            setRenderersFactory(buildRenderersFactory(mAppContext));
            releaseInternalPlayerForRebuild();
            cuesListenerAdded = false;
        }
        // 内部实例不存在（首次/真释放后）时 super 会新建，监听必须重新加。
        if (mInternalPlayer == null) cuesListenerAdded = false;
        initInternalPlayer();
        if (cuesListenerAdded) return;
        cuesListenerAdded = true;
        mInternalPlayer.addListener(new Player.Listener() {
            @Override
            public void onTracksChanged(Tracks tracks) {
                loadDefaultSubtitleTrackBeforeReady();
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_READY) {
                    defaultSubtitleTrackSelectionClosed = true;
                }
            }

            @Override
            public void onCues(CueGroup cueGroup) {
                dispatchCues(cueGroup.cues);
            }
        });
        LOG.i("echo-exo-cues-listener-ready");
    }

    public void setDataSource(String path, Map<String, String> headers) {
        defaultSubtitleTrackSelected = false;
        defaultSubtitleTrackSelectionClosed = false;
        setDataSourceInternal(path, headers);
    }

    /** 缓冲参数全部由用户在设置里调（起播/重缓冲/向前/已播保留/内存上限）。 */
    private static DefaultLoadControl buildLoadControl() {
        DefaultLoadControl.Builder builder = new DefaultLoadControl.Builder();
        int start = Settings.BUFFER_START_MS.get();
        int rebuffer = Settings.BUFFER_REBUFFER_MS.get();
        int forward = Settings.BUFFER_FORWARD_MS.get();
        int back = Settings.BUFFER_BACK_MS.get();
        int min;
        int max;
        if (Settings.BUFFER_FORWARD_CUSTOM.get()) {
            // 手填上下限：下限 1~300 秒、上限 2~600 秒且大于下限；
            // 下限还须不小于起播/重缓冲（Media3 断言），不够自动抬到两者较大值。
            min = Settings.BUFFER_FORWARD_MIN_MS.get();
            min = Math.max(min, Math.max(start, rebuffer));
            max = Settings.BUFFER_FORWARD_MAX_MS.get();
            max = Math.max(max, min + 1_000);
        } else {
            min = Math.max(forward / 2, Math.max(start, rebuffer));
            max = Math.max(forward, min);
        }
        builder.setBufferDurationsMs(min, max, start, rebuffer)
                .setBackBuffer(back, true);
        // 内存占用上限（0 不限）；与时间上限同时生效。
        // 优先级：0 时间优先——未攒够最低缓冲时长（向前缓冲下限）前不因内存停，
        // 攒够后时间/内存谁先到停谁；1 内存优先——内存到顶立即停，哪怕时长没攒够。
        int memoryMb = sanitizedBufferMemoryMb();
        if (memoryMb > 0) {
            builder.setTargetBufferBytes(memoryMb * 1024 * 1024);
            builder.setPrioritizeTimeOverSizeThresholds(
                    Settings.BUFFER_PRIORITY.get() == 0);
        }
        return builder.build();
    }

    /**
     * 内存上限档位校验：注册表该键无范围钳制，备份恢复/手改可写入任意值，
     * 直接乘 1024*1024 会溢出成负数喂给 setTargetBufferBytes。只认设置页
     * 档位（与 PlaybackPrefs.bufferMemoryMb 同口径），其余按不限处理。
     */
    private static int sanitizedBufferMemoryMb() {
        int memoryMb = Settings.BUFFER_MEMORY_MB.get();
        switch (memoryMb) {
            case 32:
            case 64:
            case 128:
            case 256:
            case 512:
                return memoryMb;
            default:
                return 0;
        }
    }

    /** 内存上限字节（0 不限），取用户设置。 */
    private static int effectiveMemoryCapBytes() {
        return sanitizedBufferMemoryMb() * 1024 * 1024;
    }


    /**
     * 手动切轨待生效期间临时放宽向前缓冲上限。
     *
     * <p>非独立分片 HLS 切轨要重下与上一片重叠的分片；向前缓冲上限小（如 5~10 秒）、
     * 分片长时，每次恢复下载上一片起点都已被读过，Media3 会一直强制保持旧轨，
     * 手动切轨永不生效（拖进度清空队列才切换）。待生效时允许继续下载到
     * {@link #PENDING_SWITCH_MAX_BUFFER_US}，队列长到上一片起点位于已读位置之后，
     * 重叠切换即可完成；目标轨分片进队列后待生效清除，恢复用户缓冲设置。
     * 其余加载决策全部委托原策略，不改变起播/重缓冲/已播保留。
     */
    private static final class ManualSwitchLoadControl implements LoadControl {
        private static final long PENDING_SWITCH_MAX_BUFFER_US = 45_000_000L;

        private final DefaultLoadControl delegate;
        private final MobileExoPlayer owner;

        ManualSwitchLoadControl(DefaultLoadControl delegate, MobileExoPlayer owner) {
            this.delegate = delegate;
            this.owner = owner;
        }

        @Override
        public boolean shouldContinueLoading(Parameters parameters) {
            // 切轨放宽不突破内存上限：已分配字节到顶就交回原策略（内存优先/时间优先语义不变）
            int memoryCapBytes = effectiveMemoryCapBytes();
            boolean underMemoryCap = memoryCapBytes <= 0
                    || delegate.getAllocator(parameters.playerId).getTotalBytesAllocated()
                            < memoryCapBytes;
            if (underMemoryCap
                    && parameters.bufferedDurationUs < PENDING_SWITCH_MAX_BUFFER_US
                    && owner.trackSelector instanceof MobileDecodeTrackSelector
                    && ((MobileDecodeTrackSelector) owner.trackSelector)
                            .isManualSwitchPending()) {
                return true;
            }
            return delegate.shouldContinueLoading(parameters);
        }

        @Override
        public void onPrepared(PlayerId playerId) {
            delegate.onPrepared(playerId);
        }

        @Override
        public void onTracksSelected(
                Parameters parameters,
                TrackGroupArray trackGroups,
                ExoTrackSelection[] trackSelections) {
            delegate.onTracksSelected(parameters, trackGroups, trackSelections);
        }

        @Override
        public void onStopped(PlayerId playerId) {
            delegate.onStopped(playerId);
        }

        @Override
        public void onReleased(PlayerId playerId) {
            delegate.onReleased(playerId);
        }

        @Override
        public Allocator getAllocator(PlayerId playerId) {
            return delegate.getAllocator(playerId);
        }

        @Override
        public long getBackBufferDurationUs(PlayerId playerId) {
            return delegate.getBackBufferDurationUs(playerId);
        }

        @Override
        public boolean retainBackBufferFromKeyframe(PlayerId playerId) {
            return delegate.retainBackBufferFromKeyframe(playerId);
        }

        @Override
        public boolean shouldStartPlayback(Parameters parameters) {
            return delegate.shouldStartPlayback(parameters);
        }
    }


    private RenderersFactory buildRenderersFactory(Context context) {
        DefaultRenderersFactory factory = new MobileRenderersFactory(context, diagnostics()) {
            @Override
            protected AudioSink buildAudioSink(
                    Context context,
                    boolean enableFloatOutput,
                    boolean enableAudioOutputPlaybackParameters) {
                return new DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParameters)
                        .setAudioProcessors(new AudioProcessor[]{AudioCapture.createProcessor()})
                        .build();
            }
        };
        return factory
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(mediaCodecSelector())
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF);
    }

    public TrackInfo getTrackInfo() {
        TrackInfo data = new TrackInfo();
        MappingTrackSelector.MappedTrackInfo mappedInfo = trackSelector.getCurrentMappedTrackInfo();
        if (mappedInfo == null) return data;

        List<Integer> rendererOrder = new ArrayList<>();
        for (int i = 0; i < mappedInfo.getRendererCount(); i++) rendererOrder.add(i);
        MobileDecodeTrackSelector decodeSelector = trackSelector instanceof MobileDecodeTrackSelector
                ? (MobileDecodeTrackSelector) trackSelector : null;
        if (decodeSelector != null) rendererOrder.sort((a, b) -> Boolean.compare(
                decodeSelector.prefersRenderer(mappedInfo.getRendererName(b), mappedInfo.getRendererType(b)),
                decodeSelector.prefersRenderer(mappedInfo.getRendererName(a), mappedInfo.getRendererType(a))));
        Set<TrackGroup> seen = new HashSet<>();
        for (int rendererIndex : rendererOrder) {
            int type = mappedInfo.getRendererType(rendererIndex);
            if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_VIDEO && type != C.TRACK_TYPE_TEXT) continue;
            if (decodeSelector != null && type != C.TRACK_TYPE_TEXT
                    && !decodeSelector.allowsRenderer(mappedInfo.getRendererName(rendererIndex), type)) continue;

            TrackGroupArray groups = mappedInfo.getTrackGroups(rendererIndex);
            for (int groupIndex = 0; groupIndex < groups.length; groupIndex++) {
                TrackGroup group = groups.get(groupIndex);
                if (!seen.add(group)) continue;
                for (int trackIndex = 0; trackIndex < group.length; trackIndex++) {
                    Format fmt = group.getFormat(trackIndex);
                    if (type == C.TRACK_TYPE_TEXT && isUndeclaredClosedCaptionTrack(fmt)) continue;
                    if (mappedInfo.getTrackSupport(rendererIndex, groupIndex, trackIndex) < C.FORMAT_EXCEEDS_CAPABILITIES) continue;
                    String language = getLanguage(fmt);
                    String detail = type == C.TRACK_TYPE_VIDEO ? getVideoName(fmt) : getName(fmt);
                    TrackInfoBean bean = new TrackInfoBean();
                    bean.language = language;
                    bean.name = buildDisplayName(type == C.TRACK_TYPE_AUDIO ? "\u97f3\u8f68" : type == C.TRACK_TYPE_VIDEO ? "\u89c6\u8f68" : "\u5b57\u5e55",
                            type == C.TRACK_TYPE_AUDIO ? data.getAudio().size() + 1 : type == C.TRACK_TYPE_VIDEO ? data.getVideo().size() + 1 : data.getSubtitle().size() + 1,
                            language, detail);
                    bean.renderId = rendererIndex;
                    bean.trackGroupId = groupIndex;
                    bean.trackId = trackIndex;
                    bean.groupIndex = groupIndex;
                    bean.index = trackIndex;
                    bean.selected = isActualTrackSelected(rendererIndex, group, trackIndex, type, fmt);
                    bean.bitmapSubtitle = type == C.TRACK_TYPE_TEXT && isBitmapSubtitle(fmt);
                    bean.bitrate = fmt.bitrate > 0 ? fmt.bitrate : fmt.averageBitrate;

                    if (type == C.TRACK_TYPE_AUDIO) {
                        data.addAudio(bean);
                    } else if (type == C.TRACK_TYPE_VIDEO) {
                        data.addVideo(bean);
                    } else {
                        data.addSubtitle(bean);
                    }
                }
            }
        }
        return data;
    }

    public void setTrack(int groupIndex, int trackIndex, String playKey) {
        MappingTrackSelector.MappedTrackInfo mappedInfo = trackSelector.getCurrentMappedTrackInfo();
        setTrack(findAudioRendererIndex(mappedInfo), groupIndex, trackIndex, playKey);
    }

    public void setTrack(TrackInfoBean track, String playKey) {
        setTrack(track, playKey, false);
    }

    /**
     * @param manualVideoSelection true 仅当用户在视轨菜单手动选轨；
     *        默认字幕/音轨记忆等程序选择传 false，不解除最低码率锁定。
     * @return 是否成功应用选择
     */
    public boolean setTrack(TrackInfoBean track, String playKey, boolean manualVideoSelection) {
        if (track == null) return false;
        return setTrack(track.renderId, track.trackGroupId, track.trackId, playKey, manualVideoSelection);
    }

    /** 同集重载（软硬解/DV 等）保留已手动解锁状态：新播放器默认锁定，这里显式解除。 */
    public void unlockLowestVideoBitrate() {
        if (trackSelector instanceof MobileDecodeTrackSelector) {
            ((MobileDecodeTrackSelector) trackSelector).unlockLowestVideoBitrate();
        }
    }

    /** 同集重载恢复手动目标视轨；描述只存会话内存，不落盘。 */
    public void restoreManualVideoTrack(
            MobileDecodeTrackSelector.ManualVideoTrackDescriptor descriptor) {
        if (trackSelector instanceof MobileDecodeTrackSelector) {
            ((MobileDecodeTrackSelector) trackSelector).restoreManualVideoTrack(descriptor);
        }
    }

    public MobileDecodeTrackSelector.ManualVideoTrackDescriptor getManualVideoTrackDescriptor() {
        if (trackSelector instanceof MobileDecodeTrackSelector) {
            return ((MobileDecodeTrackSelector) trackSelector).getManualVideoTrackDescriptor();
        }
        return null;
    }

    private boolean setTrack(int rendererIndex, int groupIndex, int trackIndex, String playKey) {
        return setTrack(rendererIndex, groupIndex, trackIndex, playKey, false);
    }

    private boolean setTrack(int rendererIndex, int groupIndex, int trackIndex, String playKey,
                             boolean manualVideoSelection) {
        try {
            MappingTrackSelector.MappedTrackInfo mappedInfo = trackSelector.getCurrentMappedTrackInfo();
            if (mappedInfo == null) {
                LOG.i("echo-setTrack: MappedTrackInfo is null");
                return false;
            }
            if (rendererIndex == C.INDEX_UNSET || rendererIndex < 0 || rendererIndex >= mappedInfo.getRendererCount()) {
                LOG.i("echo-setTrack: No renderer found");
                return false;
            }

            TrackGroupArray groups = mappedInfo.getTrackGroups(rendererIndex);
            if (!isTrackIndexValid(groups, groupIndex, trackIndex)) {
                LOG.i("echo-setTrack: Invalid track index - group:" + groupIndex + ", track:" + trackIndex);
                return false;
            }
            if (manualVideoSelection
                    && mappedInfo.getRendererType(rendererIndex) == C.TRACK_TYPE_VIDEO
                    && trackSelector instanceof MobileDecodeTrackSelector) {
                MobileDecodeTrackSelector selector =
                        (MobileDecodeTrackSelector) trackSelector;
                TrackGroup group = groups.get(groupIndex);
                TrackSelection currentSelection = null;
                if (mInternalPlayer != null) {
                    TrackSelectionArray selections =
                            mInternalPlayer.getCurrentTrackSelections();
                    if (rendererIndex < selections.length) {
                        currentSelection = selections.get(rendererIndex);
                    }
                }
                Format actualFormat =
                        mInternalPlayer == null ? null : actualTrackFormat(C.TRACK_TYPE_VIDEO);
                // 同一自适应 selection 内只改后续分片目标：不换 selection、
                // 不 invalidate、不 seek，已缓冲旧轨播完再接目标轨。
                if (selector.selectManualVideoTrack(
                        currentSelection, group, trackIndex, actualFormat)) {
                    return true;
                }
                // 上次 override 回退后目标仍在原正常视频组：清 override 重建
                // 扩展 selection，这一次重置，之后手动切轨即可接续。
                if (selector.clearManualFallbackOverride(group, trackIndex)) {
                    return true;
                }
                // 目标在其它组/不支持等不在当前 selection 内：走下方 override 回退，
                // 这一次会重置缓冲；先记住目标供同集重载恢复。
                selector.markManualVideoTrack(group, trackIndex);
            }
            DefaultTrackSelector.Parameters.Builder builder = trackSelector.buildUponParameters();
            builder.setRendererDisabled(rendererIndex, false);
            // 只清本渲染器的旧式覆盖；现代覆盖由 setOverrideForType 按同类型替换，
            // 选音轨/字幕不会清掉已手动选的视轨覆盖，反之亦然。
            builder.clearSelectionOverrides(rendererIndex);
            builder.setOverrideForType(new TrackSelectionOverride(groups.get(groupIndex), trackIndex));
            trackSelector.setParameters(builder.build());

            if (manualVideoSelection
                    && mappedInfo.getRendererType(rendererIndex) == C.TRACK_TYPE_VIDEO) {
                unlockLowestVideoBitrate();
            }
            if (mappedInfo.getRendererType(rendererIndex) == C.TRACK_TYPE_AUDIO && !playKey.isEmpty()) {
                memory.save(playKey, groupIndex, trackIndex);
            }
            return true;
        } catch (Exception e) {
            LOG.i("echo-setTrack error: " + e.getMessage());
            return false;
        }
    }

    public void loadDefaultSubtitleTrack() {
        if (defaultSubtitleTrackSelected) return;
        TrackInfo trackInfo = getTrackInfo();
        List<TrackInfoBean> subtitles = trackInfo.getSubtitle();
        if (subtitles.isEmpty()) return;

        defaultSubtitleTrackSelected = true;
        TrackInfoBean target = subtitles.get(0);
        for (TrackInfoBean subtitle : subtitles) {
            if ("国语".equals(subtitle.language)) {
                target = subtitle;
                break;
            }
        }
        setTrack(target, "");
    }

    private void loadDefaultSubtitleTrackBeforeReady() {
        if (defaultSubtitleTrackSelectionClosed) return;
        loadDefaultSubtitleTrack();
    }

    public void setOnCuesListener(OnCuesListener listener) {
        cueDispatchGeneration++;
        cueHandler.removeCallbacksAndMessages(null);
        onCuesListener = listener;
        if (listener != null && mInternalPlayer != null) {
            dispatchCues(mInternalPlayer.getCurrentCues().cues);
        }
    }

    /**
     * 内嵌字幕延时：官方 Media3 没有蜂蜜的 setTextOffsetMs，正延时（推迟显示）
     * 靠推迟 cue 派发实现；负延时（提前显示）需要渲染器内部提前取 cue，
     * 官方接口做不到，内嵌字幕按 0 处理（外挂字幕延时不受影响，仍可正负调）。
     */
    public void setInternalSubtitleDelay(int milliseconds) {
        internalSubtitleDelayUs = milliseconds * 1000L;
        cueDispatchGeneration++;
        cueHandler.removeCallbacksAndMessages(null);
        if (mInternalPlayer != null) dispatchCues(mInternalPlayer.getCurrentCues().cues);
    }

    private void dispatchCues(List<Cue> cues) {
        OnCuesListener listener = onCuesListener;
        if (listener == null) return;
        long delayMs = internalSubtitleDelayUs / 1000;
        if (delayMs <= 0) {
            listener.onCues(cues);
            return;
        }
        long generation = cueDispatchGeneration;
        cueHandler.postDelayed(() -> {
            if (generation == cueDispatchGeneration && onCuesListener == listener) {
                listener.onCues(cues);
            }
        }, delayMs);
    }

    private int findAudioRendererIndex(MappingTrackSelector.MappedTrackInfo mappedInfo) {
        if (mappedInfo == null) return C.INDEX_UNSET;
        int fallback = C.INDEX_UNSET;
        for (int i = 0; i < mappedInfo.getRendererCount(); i++) {
            if (mappedInfo.getRendererType(i) == C.TRACK_TYPE_AUDIO && mappedInfo.getTrackGroups(i).length > 0) {
                if (fallback == C.INDEX_UNSET) fallback = i;
                if (mInternalPlayer != null && mInternalPlayer.getCurrentTrackSelections().get(i) != null) return i;
            }
        }
        return fallback;
    }

    private boolean isTrackIndexValid(TrackGroupArray groups, int groupIndex, int trackIndex) {
        if (groupIndex < 0 || groupIndex >= groups.length) return false;
        TrackGroup group = groups.get(groupIndex);
        return trackIndex >= 0 && trackIndex < group.length;
    }

    private boolean isBitmapSubtitle(Format format) {
        if (format == null || format.sampleMimeType == null) return false;
        String originalMime = MimeTypes.APPLICATION_MEDIA3_CUES.equals(format.sampleMimeType)
                ? format.codecs : format.sampleMimeType;
        if (originalMime == null) return false;
        String mimeType = originalMime.toLowerCase(java.util.Locale.ROOT);
        return mimeType.contains("pgs") || mimeType.contains("dvb") || mimeType.contains("vobsub");
    }

    private boolean isUndeclaredClosedCaptionTrack(Format format) {
        if (format == null || format.accessibilityChannel != Format.NO_VALUE) return false;
        return MimeTypes.APPLICATION_CEA608.equals(format.sampleMimeType)
                || MimeTypes.APPLICATION_CEA708.equals(format.sampleMimeType);
    }

    /**
     * 是否为当前实际播放的那条轨。手动切轨接续时，selection 的目标已经是新轨，
     * 但已缓冲旧轨还在播；菜单高亮必须认渲染器实际格式（getVideoFormat/getAudioFormat），
     * 不能认后续分片目标。实际格式还没出来时才退回 selection 目标。
     */
    private boolean isActualTrackSelected(
            int rendererIndex, TrackGroup group, int trackIndex, int trackType, Format format) {
        if (mInternalPlayer == null) return false;
        TrackSelectionArray selections = mInternalPlayer.getCurrentTrackSelections();
        TrackSelection selection = rendererIndex >= 0 && rendererIndex < selections.length
                ? selections.get(rendererIndex) : null;
        int preferredIndex = selection instanceof ExoTrackSelection
                && selection.getTrackGroup() == group
                ? ((ExoTrackSelection) selection).getSelectedIndexInTrackGroup()
                : C.INDEX_UNSET;
        Format actualFormat = actualRendererFormat(trackType);
        if (actualFormat != null && (trackType == C.TRACK_TYPE_VIDEO
                || trackType == C.TRACK_TYPE_AUDIO)) {
            // 组内评分取最高分一条，保证只亮一条；实际格式与候选字段不逐项相等。
            int best = MobileDecodeTrackSelector.bestActualTrackIndex(
                    group, actualFormat, preferredIndex);
            if (best != C.INDEX_UNSET) return best == trackIndex;
        }
        if (selection == null || selection.getTrackGroup() != group) return false;
        if (selection instanceof ExoTrackSelection) {
            return ((ExoTrackSelection) selection).getSelectedIndexInTrackGroup() == trackIndex;
        }
        return selection.length() == 1 && selection.getIndexInTrackGroup(0) == trackIndex;
    }

    /** 同上，按格式判断：只认实际在播格式，不认后续分片目标/自适应整组。 */
    private boolean isCurrentTrackSelected(Format format, int trackType) {
        if (mInternalPlayer == null || trackSelector == null) return false;
        Format actualFormat = actualRendererFormat(trackType);
        if (actualFormat != null) {
            // 与菜单高亮同一识别：组内最高分一条才算实际轨，实测标注只挂它。
            MappingTrackSelector.MappedTrackInfo mapped = trackSelector.getCurrentMappedTrackInfo();
            if (mapped != null) {
                for (int r = 0; r < mapped.getRendererCount(); r++) {
                    if (mapped.getRendererType(r) != trackType) continue;
                    TrackGroupArray groups = mapped.getTrackGroups(r);
                    for (int g = 0; g < groups.length; g++) {
                        TrackGroup group = groups.get(g);
                        int best = MobileDecodeTrackSelector.bestActualTrackIndex(
                                group, actualFormat, C.INDEX_UNSET);
                        if (best != C.INDEX_UNSET && group.getFormat(best) == format) {
                            return true;
                        }
                    }
                }
                return false;
            }
            return MobileDecodeTrackSelector.matchesActualFormat(format, actualFormat);
        }
        MappingTrackSelector.MappedTrackInfo mappedInfo = trackSelector.getCurrentMappedTrackInfo();
        if (mappedInfo == null) return false;
        TrackSelectionArray selections = mInternalPlayer.getCurrentTrackSelections();
        for (int i = 0; i < selections.length && i < mappedInfo.getRendererCount(); i++) {
            if (mappedInfo.getRendererType(i) != trackType) continue;
            TrackSelection selection = selections.get(i);
            if (selection instanceof ExoTrackSelection
                    && MobileDecodeTrackSelector.matchesActualFormat(
                            format, ((ExoTrackSelection) selection).getSelectedFormat())) {
                return true;
            }
        }
        return false;
    }

    private Format actualRendererFormat(int trackType) {
        // 与 OSD 码率同源：downstream 正在读的分片所属轨优先。
        // 同分辨率仅码率不同的变体切换时 getVideoFormat() 不更新，
        // 只认它高亮会停在初始轨；actualTrackFormat 已处理兜底。
        return actualTrackFormat(trackType);
    }

    private static final Map<String, String> LANG_MAP = new HashMap<>();

    static {
        LANG_MAP.put("zh", "\u56fd\u8bed");
        LANG_MAP.put("zh-cn", "\u56fd\u8bed");
        LANG_MAP.put("cmn", "\u56fd\u8bed");
        LANG_MAP.put("chi", "\u56fd\u8bed");
        LANG_MAP.put("zho", "\u56fd\u8bed");
        LANG_MAP.put("chs", "\u56fd\u8bed");
        LANG_MAP.put("yue", "\u7ca4\u8bed");
        LANG_MAP.put("zh-hk", "\u7ca4\u8bed");
        LANG_MAP.put("zh-yue", "\u7ca4\u8bed");
        LANG_MAP.put("en", "\u82f1\u8bed");
        LANG_MAP.put("en-us", "\u82f1\u8bed");
        LANG_MAP.put("eng", "\u82f1\u8bed");
        LANG_MAP.put("ja", "\u65e5\u8bed");
        LANG_MAP.put("jpn", "\u65e5\u8bed");
        LANG_MAP.put("ko", "\u97e9\u8bed");
        LANG_MAP.put("kor", "\u97e9\u8bed");
        LANG_MAP.put("th", "\u6cf0\u8bed");
        LANG_MAP.put("tha", "\u6cf0\u8bed");
    }

    private String getLanguage(Format fmt) {
        String language = matchLanguage(fmt.language);
        if (!language.isEmpty()) {
            return language;
        }
        return matchLanguage((fmt.label == null ? "" : fmt.label) + " "
                + (fmt.id == null ? "" : fmt.id) + " "
                + (fmt.codecs == null ? "" : fmt.codecs));
    }

    private String matchLanguage(String text) {
        if (text == null) return "";
        String value = text.toLowerCase();
        String mapped = LANG_MAP.get(value);
        if (mapped != null) return mapped;
        if (value.contains("yue") || value.contains("cantonese") || value.contains("\u7ca4") || value.contains("\u5e7f\u4e1c")) {
            return "\u7ca4\u8bed";
        }
        if (value.contains("zh") || value.contains("chi") || value.contains("zho") || value.contains("chs")
                || value.contains("cht") || value.contains("cmn") || value.contains("\u4e2d")
                || value.contains("\u56fd\u8bed") || value.contains("\u666e\u901a\u8bdd")) {
            return "\u56fd\u8bed";
        }
        if (value.contains("en") || value.contains("eng") || value.contains("english") || value.contains("\u82f1")) {
            return "\u82f1\u8bed";
        }
        if (value.contains("ja") || value.contains("jpn") || value.contains("japanese") || value.contains("\u65e5")) {
            return "\u65e5\u8bed";
        }
        if (value.contains("ko") || value.contains("kor") || value.contains("korean") || value.contains("\u97e9")) {
            return "\u97e9\u8bed";
        }
        if (value.contains("tha") || value.contains("thai") || value.contains("th")) {
            return "\u6cf0\u8bed";
        }
        return "";
    }

    private String getName(Format fmt) {
        String channelLabel;
        if (fmt.channelCount <= 0) {
            channelLabel = "";
        } else if (fmt.channelCount == 1) {
            channelLabel = "\u5355\u58f0\u9053";
        } else if (fmt.channelCount == 2) {
            channelLabel = "\u7acb\u4f53\u58f0";
        } else {
            channelLabel = fmt.channelCount + " \u58f0\u9053";
        }

        String codec = shortCodecLabel(fmt);
        StringBuilder builder = new StringBuilder();
        appendPart(builder, fmt.label);
        appendPart(builder, codec);
        appendPart(builder, channelLabel);
        appendPart(builder, bitrateLabel(fmt));
        return builder.toString();
    }

    private String getVideoName(Format fmt) {
        StringBuilder builder = new StringBuilder();
        appendPart(builder, fmt.label);
        if (fmt.width > 0 && fmt.height > 0) {
            appendPart(builder, fmt.width + "x" + fmt.height);
        }
        appendPart(builder, shortCodecLabel(fmt));
        appendPart(builder, videoBitrateLabel(fmt));
        return builder.toString();
    }

    /** 视轨码率：声明值优先；无声明时当前选中轨用分片实测兜底并标注。 */
    private String videoBitrateLabel(Format fmt) {
        String declared = bitrateLabel(fmt);
        if (!declared.isEmpty()) return declared;
        if (!isCurrentTrackSelected(fmt, C.TRACK_TYPE_VIDEO)) return "";
        long measured = measuredBitrateBps();
        if (measured <= 0) return "";
        return measured >= 1_000_000
                ? String.format(java.util.Locale.ROOT, "%.2f Mbps（实测）", measured / 1_000_000d)
                : (measured / 1000) + " Kbps（实测）";
    }

    private static String bitrateLabel(Format fmt) {
        int bitrate = fmt.bitrate > 0 ? fmt.bitrate : fmt.averageBitrate;
        if (bitrate <= 0) return "";
        return bitrate >= 1_000_000
                ? String.format(java.util.Locale.ROOT, "%.2f Mbps", bitrate / 1_000_000d)
                : (bitrate / 1000) + " Kbps";
    }

    private String buildDisplayName(String prefix, int number, String language, String detail) {
        StringBuilder builder = new StringBuilder(prefix).append(number);
        if (language != null && !language.isEmpty()) {
            builder.append(" - ").append(language);
        }
        if (detail != null && !detail.isEmpty()) {
            builder.append(" ").append(detail);
        }
        return builder.toString();
    }

    private void appendPart(StringBuilder builder, String value) {
        if (value == null) return;
        String part = value.trim();
        if (part.isEmpty() || "und".equalsIgnoreCase(part) || "\u672a\u77e5".equals(part)) return;
        if (builder.length() > 0) {
            builder.append(" / ");
        }
        builder.append(part);
    }

    public interface OnCuesListener {
        void onCues(List<Cue> cues);
    }
}
