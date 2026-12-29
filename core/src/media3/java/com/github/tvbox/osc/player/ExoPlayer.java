package com.github.tvbox.osc.player;

import android.content.Context;
import android.util.Pair;

import com.github.tvbox.osc.util.AudioTrackMemory;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.LOG;
import androidx.media3.common.C;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.upstream.Allocator;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.RenderersFactory;
import androidx.media3.common.Tracks;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;
import androidx.media3.exoplayer.trackselection.MappingTrackSelector;
import androidx.media3.exoplayer.trackselection.TrackSelection;
import androidx.media3.exoplayer.trackselection.TrackSelectionArray;
import androidx.media3.common.MimeTypes;
import com.orhanobut.hawk.Hawk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

import xyz.doikki.videoplayer.exo.ExoMediaPlayer;
import xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector;
import xyz.doikki.videoplayer.exo.MobileRenderersFactory;

public class ExoPlayer extends ExoMediaPlayer {

    public static final String VIDEO_DECODE_KEY = "mobile_exo_video_decode";
    public static final String AUDIO_DECODE_KEY = "mobile_exo_audio_decode";
    public static final String BUFFER_START_KEY = "mobile_exo_buffer_start_ms";
    public static final String BUFFER_REBUFFER_KEY = "mobile_exo_buffer_rebuffer_ms";
    public static final String BUFFER_FORWARD_KEY = "mobile_exo_buffer_forward_ms";
    public static final String BUFFER_BACK_KEY = "mobile_exo_buffer_back_ms";
    public static final String BUFFER_MEMORY_KEY = "mobile_exo_buffer_memory_mb";
    public static final String BUFFER_PRIORITY_KEY = "mobile_exo_buffer_priority";
    public static final String BUFFER_FORWARD_CUSTOM_KEY = "mobile_exo_buffer_forward_custom";
    public static final String BUFFER_FORWARD_MIN_KEY = "mobile_exo_buffer_forward_min_ms";
    public static final String BUFFER_FORWARD_MAX_KEY = "mobile_exo_buffer_forward_max_ms";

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
     * 每次 initPlayer 按 Hawk 重设，不进指纹。
     */
    private String builtSettingsFingerprint;

    public ExoPlayer(Context context) {
        super(context);
        setLoadControl(new ManualSwitchLoadControl(buildLoadControl(), this));
        setRenderersFactory(buildRenderersFactory(context));
        builtSettingsFingerprint = settingsFingerprint();
        LOG.i("echo-exo-default-load-control");
        memory = AudioTrackMemory.getInstance(context);
    }

    /** buildLoadControl 读到的全部 Hawk 输入，任一变化都要重建。 */
    private static String settingsFingerprint() {
        return Hawk.get(HawkConfig.EXO_BUFFER_MODE, 0) + "/"
                + Hawk.get(BUFFER_START_KEY, 1_000) + "/"
                + Hawk.get(BUFFER_REBUFFER_KEY, 2_000) + "/"
                + Hawk.get(BUFFER_FORWARD_KEY, 50_000) + "/"
                + Hawk.get(BUFFER_BACK_KEY, 30_000) + "/"
                + Hawk.get(BUFFER_MEMORY_KEY, 0) + "/"
                + Hawk.get(BUFFER_PRIORITY_KEY, 0) + "/"
                + Hawk.get(BUFFER_FORWARD_CUSTOM_KEY, false) + "/"
                + Hawk.get(BUFFER_FORWARD_MIN_KEY, 25_000) + "/"
                + Hawk.get(BUFFER_FORWARD_MAX_KEY, 50_000);
    }

    @Override
    public void initPlayer() {
        com.github.tvbox.osc.security.ExecutionGuard.require("media3");
        setDecodeModes(Hawk.get(AUDIO_DECODE_KEY, MobileDecodeTrackSelector.AUTO),
                Hawk.get(VIDEO_DECODE_KEY, MobileDecodeTrackSelector.AUTO));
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
        super.initPlayer();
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

    @Override
    public void setDataSource(String path, Map<String, String> headers) {
        defaultSubtitleTrackSelected = false;
        defaultSubtitleTrackSelectionClosed = false;
        super.setDataSource(path, headers);
    }

    /** 缓冲策略（EXO_BUFFER_MODE）：0 标准，1 快速起播，2 流畅优先，3 自定义 */
    private static DefaultLoadControl buildLoadControl() {
        int mode = Hawk.get(HawkConfig.EXO_BUFFER_MODE, 0);
        DefaultLoadControl.Builder builder = new DefaultLoadControl.Builder();
        if (mode == 1) {
            builder.setBufferDurationsMs(15_000, DefaultLoadControl.DEFAULT_MAX_BUFFER_MS, 1_000, 2_000);
        } else if (mode == 2) {
            builder.setBufferDurationsMs(60_000, 180_000, 3_000, 6_000)
                    .setTargetBufferBytes(64 * 1024 * 1024);
        } else if (mode == 3) {
            int start = clamp(Hawk.get(BUFFER_START_KEY, 1_000), 500, 5_000);
            int rebuffer = clamp(Hawk.get(BUFFER_REBUFFER_KEY, 2_000), 500, 10_000);
            int forward = clamp(Hawk.get(BUFFER_FORWARD_KEY, 50_000), 10_000, 180_000);
            int back = clamp(Hawk.get(BUFFER_BACK_KEY, 30_000), 0, 60_000);
            int min;
            int max;
            if (Hawk.get(BUFFER_FORWARD_CUSTOM_KEY, false)) {
                // 自定义上下限：下限 1~300 秒、上限 2~600 秒且大于下限；
                // 下限还须不小于起播/重缓冲（Media3 断言），不够自动抬到两者较大值。
                min = clamp(Hawk.get(BUFFER_FORWARD_MIN_KEY, 25_000), 1_000, 300_000);
                min = Math.max(min, Math.max(start, rebuffer));
                max = clamp(Hawk.get(BUFFER_FORWARD_MAX_KEY, 50_000), 2_000, 600_000);
                max = Math.max(max, min + 1_000);
            } else {
                min = Math.max(forward / 2, Math.max(start, rebuffer));
                max = Math.max(forward, min);
            }
            builder.setBufferDurationsMs(min, max, start, rebuffer)
                    .setBackBuffer(back, true);
            // 内存占用上限（0 不限，保持原行为）；与时间上限同时生效。
            // 优先级：0 时间优先——未攒够最低缓冲时长（向前缓冲下限）前不因内存停，
            // 攒够后时间/内存谁先到停谁；1 内存优先——内存到顶立即停，哪怕时长没攒够。
            int memoryMb = Hawk.get(BUFFER_MEMORY_KEY, 0);
            if (memoryMb > 0) {
                builder.setTargetBufferBytes(memoryMb * 1024 * 1024);
                builder.setPrioritizeTimeOverSizeThresholds(
                        Hawk.get(BUFFER_PRIORITY_KEY, 0) == 0);
            }
        }
        return builder.build();
    }

    /** 当前策略的内存上限字节（0 不限）：流畅优先固定 64MB，自定义取用户设置。 */
    private static int effectiveMemoryCapBytes() {
        int mode = Hawk.get(HawkConfig.EXO_BUFFER_MODE, 0);
        if (mode == 2) return 64 * 1024 * 1024;
        if (mode == 3) return Hawk.get(BUFFER_MEMORY_KEY, 0) * 1024 * 1024;
        return 0;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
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
        private final ExoPlayer owner;

        ManualSwitchLoadControl(DefaultLoadControl delegate, ExoPlayer owner) {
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

    public void loadDefaultTrack(String playKey) {
        Pair<Integer, Integer> pair = memory.exoLoad(playKey);
        if (pair == null) return;

        MappingTrackSelector.MappedTrackInfo mappedInfo = trackSelector.getCurrentMappedTrackInfo();
        if (mappedInfo == null) return;

        int audioRendererIndex = findAudioRendererIndex(mappedInfo);
        if (audioRendererIndex == C.INDEX_UNSET) return;

        setTrack(audioRendererIndex, pair.first, pair.second, "");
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
