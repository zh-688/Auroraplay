package xyz.doikki.videoplayer.exo;

import android.content.Context;
import android.os.SystemClock;
import android.util.Pair;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.util.Clock;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.RendererCapabilities.AdaptiveSupport;
import androidx.media3.exoplayer.RendererCapabilities.Capabilities;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.source.chunk.MediaChunk;
import androidx.media3.exoplayer.source.chunk.MediaChunkIterator;
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;
import androidx.media3.exoplayer.trackselection.TrackSelection;
import androidx.media3.exoplayer.upstream.BandwidthMeter;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Independent audio/video preferences; platform MediaCodec only (no FFmpeg extension).
 *
 * <p>视频从起播就使用同一个自适应选择对象：未手动选轨时只把后续分片目标定在最低码率轨，
 * 手动选轨时只改后续分片目标，不换 selection 对象、不 invalidate、不 seek，因此已下载的
 * 向前缓冲可以像自适应升档一样接续播放。缓冲超过 25 秒且手动升档时，只丢弃 25 秒后的
 * 低清尾巴；手动降档保留全部已缓冲内容。
 */
public final class MobileDecodeTrackSelector extends DefaultTrackSelector {
    public static final int AUTO = 0;
    /** 视频硬解（只用硬件 MediaCodec）；旧存档的「系统解码」1 落到这里，语义一致。 */
    public static final int HARDWARE = 1;
    /** 视频软解（只用系统软件 MediaCodec，拾光不打包 FFmpeg）。 */
    public static final int SOFTWARE = 2;
    /** 音频旧档位名，值与 HARDWARE 相同，仅为兼容既有引用保留。 */
    public static final int PLATFORM = HARDWARE;

    private final VideoTrackState videoState;
    private int audioMode;
    private int videoMode;

    /** Per-source renderer decision log for the diagnostic report; reset on decode-mode change. */
    private final StringBuilder rendererDecisions = new StringBuilder();

    public MobileDecodeTrackSelector(Context context) {
        this(context, new VideoTrackState());
    }

    private MobileDecodeTrackSelector(Context context, VideoTrackState videoState) {
        super(context, new ManualVideoTrackSelectionFactory(videoState));
        this.videoState = videoState;
    }

    public void setDecodeModes(int audioMode, int videoMode) {
        audioMode = audioMode == PLATFORM ? PLATFORM : AUTO;
        videoMode = videoMode == HARDWARE || videoMode == SOFTWARE ? videoMode : AUTO;
        if (this.audioMode == audioMode && this.videoMode == videoMode) return;
        this.audioMode = audioMode;
        this.videoMode = videoMode;
        rendererDecisions.setLength(0);
        // Keep manual track choices when the same group moves to another renderer.
        Parameters.Builder builder = buildUponParameters();
        MappedTrackInfo mapped = getCurrentMappedTrackInfo();
        if (mapped != null) {
            for (int i = 0; i < mapped.getRendererCount(); i++) {
                TrackGroupArray groups = mapped.getTrackGroups(i);
                SelectionOverride legacy = getParameters().getSelectionOverride(i, groups);
                if (legacy != null && legacy.groupIndex < groups.length) {
                    java.util.List<Integer> tracks = new java.util.ArrayList<>();
                    for (int track : legacy.tracks) tracks.add(track);
                    builder.setOverrideForType(new TrackSelectionOverride(groups.get(legacy.groupIndex), tracks));
                }
            }
        }
        setParameters(builder.clearSelectionOverrides());
        invalidate(null);
    }

    /**
     * 播放器实例复用时回到全新选择器状态：重新锁定最低码率、清手动目标与
     * 待生效标记、忘掉上一源的正常视频组与 adaptive 子集记录。
     * 解码档位（audioMode/videoMode）是设置不是源状态，不在此清，
     * 由 setDecodeModes 按当前设置重设。同集重载保留解锁走的是
     * 会话层在起播后显式 unlock/restore，不受此重置影响。
     */
    public void resetForNewSource() {
        videoState.reset();
        rendererDecisions.setLength(0);
        setParameters(Parameters.DEFAULT);
    }

    /**
     * 同集重载保留已手动解锁状态。若已有手动目标描述则继续按目标轨走，
     * 否则恢复标准自适应（仍只在原 adaptive 子集内选轨）。
     */
    public void unlockLowestVideoBitrate() {
        videoState.unlockAdaptive();
    }

    public boolean isLowestVideoBitrateLocked() {
        return videoState.isLocked();
    }

    /** 同集重载恢复手动目标轨；状态只在内存中，不落盘。 */
    public void restoreManualVideoTrack(@Nullable ManualVideoTrackDescriptor descriptor) {
        if (descriptor != null) videoState.selectManual(descriptor, true);
    }

    /**
     * 手动目标轨是否还没真正进入下载队列。
     *
     * <p>非独立分片的 HLS 切轨要重下与上一片重叠的分片；当向前缓冲上限小、
     * 分片又长时，每次恢复下载时上一片的起点都已被渲染器读过，
     * HlsChunkSource.shouldForceKeepCurrentTrackSelection 会一直强制保持旧轨，
     * 表现为手动切轨等多久都不变、拖进度（队列清空）才切换。
     * 待生效期间由加载控制临时放宽向前缓冲上限，让队列先长到
     * 上一片起点位于已读位置之后，Media3 自己的重叠切换就能完成；
     * 目标轨分片一进队列即清除，缓冲上限恢复用户设置。
     */
    public boolean isManualSwitchPending() {
        return videoState.isManualSwitchPending();
    }

    @Nullable
    public ManualVideoTrackDescriptor getManualVideoTrackDescriptor() {
        return videoState.manualDescriptor();
    }

    /**
     * 尝试在现有视频 selection 内接续手动选轨。成功时不改参数、不 invalidate、不 seek，
     * 已缓冲旧轨播完后后续分片才切到目标轨；点当前实际轨也走这里，不重置缓冲。
     *
     * @return true 表示已接续应用；false 表示目标不在当前 selection 内，需上层 override 回退
     */
    public boolean selectManualVideoTrack(
            @Nullable TrackSelection currentSelection,
            TrackGroup group,
            int trackIndex,
            @Nullable Format actualFormat) {
        if (group == null || trackIndex < 0 || trackIndex >= group.length) return false;
        ManualVideoTrackDescriptor descriptor =
                new ManualVideoTrackDescriptor(group, trackIndex);
        if (currentSelection != null
                && currentSelection.getTrackGroup() == group
                && currentSelection.indexOf(trackIndex) != C.INDEX_UNSET
                && (currentSelection instanceof ManualVideoTrackSelection
                        || (currentSelection.length() == 1
                                && currentSelection.getIndexInTrackGroup(0) == trackIndex)
                        || matchesActualFormat(group.getFormat(trackIndex), actualFormat))) {
            boolean alreadyActual =
                    matchesActualFormat(group.getFormat(trackIndex), actualFormat);
            videoState.selectManual(descriptor, !alreadyActual);
            return true;
        }
        return false;
    }

    /** override 回退时也记住手动目标，后续同集重载/清除 override 后仍按目标轨走。 */
    public void markManualVideoTrack(TrackGroup group, int trackIndex) {
        if (group == null || trackIndex < 0 || trackIndex >= group.length) return;
        // override 回退会重置队列并立即按目标轨下载，不需要待生效放宽。
        videoState.selectManual(new ManualVideoTrackDescriptor(group, trackIndex), false);
    }

    /**
     * 上一次因目标不在 selection 内走了 override；若这次目标仍在原正常视频组内，
     * 清掉 override 让选择器重建扩展 selection，之后手动切轨即可接续。
     * 这一次会重置缓冲（和 override 回退一样），但不会每次都重置。
     */
    public boolean clearManualFallbackOverride(TrackGroup group, int trackIndex) {
        if (group == null || trackIndex < 0 || trackIndex >= group.length) return false;
        if (!getParameters().overrides.containsKey(group)) return false;
        if (videoState.lastNormalVideoGroup() != group) return false;
        videoState.selectManual(new ManualVideoTrackDescriptor(group, trackIndex), false);
        setParameters(buildUponParameters().clearOverride(group));
        return true;
    }

    /**
     * 先让 Media3 按标准规则选出 adaptive 子集，再把同一组内可手动选择的轨
     * （支持等级至少 FORMAT_EXCEEDS_CAPABILITIES、非 trick-play）并入同一个 selection。
     * 这样 mixed mime / decoder support / constraints / 无码率声明而被标准 adaptive
     * 排除的同组轨，手动选择时也能接续；恢复自适应时仍只在原 adaptive 子集内选，
     * 不会因为扩展而跨 mime/解码器乱跳。目标在其它组或不支持时由上层 override 回退。
     */
    @Nullable
    @Override
    protected Pair<ExoTrackSelection.Definition, Integer> selectVideoTrack(
            MappedTrackInfo mappedTrackInfo,
            @Capabilities int[][][] rendererFormatSupports,
            @AdaptiveSupport int[] mixedMimeTypeSupports,
            Parameters params,
            @Nullable String selectedAudioLanguage)
            throws ExoPlaybackException {
        Pair<ExoTrackSelection.Definition, Integer> normal = super.selectVideoTrack(
                mappedTrackInfo,
                rendererFormatSupports,
                mixedMimeTypeSupports,
                params,
                selectedAudioLanguage);
        if (normal == null) return null;
        ExoTrackSelection.Definition definition = normal.first;
        int rendererIndex = normal.second;
        videoState.rememberNormalVideoSelection(definition.group, definition.tracks);

        TrackGroupArray groups = mappedTrackInfo.getTrackGroups(rendererIndex);
        int groupIndex = groups.indexOf(definition.group);
        if (groupIndex == C.INDEX_UNSET) return normal;
        LinkedHashSet<Integer> expanded = new LinkedHashSet<>();
        for (int track : definition.tracks) expanded.add(track);
        for (int i = 0; i < definition.group.length; i++) {
            Format format = definition.group.getFormat(i);
            if ((format.roleFlags & C.ROLE_FLAG_TRICK_PLAY) != 0) continue;
            int support = mappedInfoTrackSupport(mappedTrackInfo, rendererIndex, groupIndex, i);
            if (support >= C.FORMAT_EXCEEDS_CAPABILITIES) expanded.add(i);
        }
        if (expanded.size() == definition.tracks.length) return normal;
        int[] tracks = new int[expanded.size()];
        int pos = 0;
        for (int track : expanded) tracks[pos++] = track;
        return Pair.create(
                new ExoTrackSelection.Definition(definition.group, tracks, definition.type),
                rendererIndex);
    }

    private static int mappedInfoTrackSupport(
            MappedTrackInfo mappedTrackInfo, int rendererIndex, int groupIndex, int trackIndex) {
        try {
            return mappedTrackInfo.getTrackSupport(rendererIndex, groupIndex, trackIndex);
        } catch (RuntimeException ignored) {
            return C.FORMAT_UNSUPPORTED_TYPE;
        }
    }

    // 官方 DefaultTrackSelector 无此钩子（蜂蜜专有）；渲染器按列表顺序选，
    // 扩展渲染器已关、只剩 MediaCodec，此方法仅保留决策日志记录。
    protected boolean isRendererAllowed(RendererCapabilities renderer, TrackGroup group) {
        recordDecision(renderer, group, "allowed");
        return true;
    }

    protected boolean isPreferredRenderer(RendererCapabilities renderer, TrackGroup group, int support) {
        if (group.type != C.TRACK_TYPE_AUDIO && group.type != C.TRACK_TYPE_VIDEO) return false;
        if (renderer.getTrackType() != group.type) return false;
        int mode = group.type == C.TRACK_TYPE_VIDEO ? videoMode : audioMode;
        return shouldPreferRenderer(renderer.getName(), group.type, mode, support);
    }

    static boolean shouldPreferRenderer(String rendererName, int trackType, int mode, int support) {
        String suffix = trackType == C.TRACK_TYPE_VIDEO ? "VideoRenderer" : "AudioRenderer";
        return support == C.FORMAT_HANDLED && rendererName.equals("MediaCodec" + suffix);
    }

    /** Appends one line per renderer/group decision; supportsFormat is queried lazily. */
    private void recordDecision(RendererCapabilities renderer, TrackGroup group, String verdict) {
        if (rendererDecisions.length() > 4096) return;
        String mime = group.getFormat(0) != null ? group.getFormat(0).sampleMimeType : null;
        @C.FormatSupport int support = C.FORMAT_UNSUPPORTED_TYPE;
        try {
            int capabilities = renderer.supportsFormat(group.getFormat(0));
            support = RendererCapabilities.getFormatSupport(capabilities);
        } catch (Exception ignored) {
        }
        rendererDecisions.append(renderer.getName()).append('/')
                .append(mime != null ? mime : "unknown").append(':').append(verdict)
                .append("(support=").append(supportName(support)).append(") ");
    }

    private static String supportName(@C.FormatSupport int support) {
        switch (support) {
            case C.FORMAT_HANDLED: return "HANDLED";
            case C.FORMAT_EXCEEDS_CAPABILITIES: return "EXCEEDS";
            case C.FORMAT_UNSUPPORTED_DRM: return "DRM";
            case C.FORMAT_UNSUPPORTED_SUBTYPE: return "SUBTYPE";
            case C.FORMAT_UNSUPPORTED_TYPE: return "TYPE";
            default: return String.valueOf(support);
        }
    }

    /** Renderer decision log for the diagnostic report; empty when nothing was evaluated. */
    public String describeRendererDecisions() {
        return rendererDecisions.toString().trim();
    }

    /** Clears the decision log; called per playback source so the report stays current. */
    public void resetDecisionLog() {
        rendererDecisions.setLength(0);
    }

    public boolean prefersRenderer(String name, int type) {
        return name.startsWith("MediaCodec");
    }

    public boolean allowsRenderer(String name, int type) {
        return true;
    }

    /**
     * 候选轨格式与实际正在播的格式是否同一条。
     *
     * <p>实际格式可能来自 downstream 的 variant 格式（codecs 含音视频两串、
     * sampleMimeType 为空、码率是 BANDWIDTH 峰值）或渲染器抽取器格式
     * （codecs 是 SPS 串、码率只有 AVERAGE-BANDWIDTH 平均值），与菜单里
     * 派生出的候选格式字段并不逐项相等：id 可能不同、codecs 串不同、
     * 峰值/平均码率互换。旧的逐项相等匹配在 AV01 三轨上全部落空，
     * 表现为视轨未知、菜单不高亮。改成评分匹配，组内取最高分一条，
     * 保证只亮一条。
     */
    public static boolean matchesActualFormat(@Nullable Format candidate, @Nullable Format actual) {
        return actualMatchScore(candidate, actual) >= 150;
    }

    /** 组内与实际格式最匹配的轨序号；无可信匹配返回 INDEX_UNSET。 */
    public static int bestActualTrackIndex(
            @Nullable TrackGroup group, @Nullable Format actual, int preferredIndex) {
        if (group == null || actual == null || group.length == 0) return C.INDEX_UNSET;
        if (group.length == 1) return 0;
        int best = C.INDEX_UNSET;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < group.length; i++) {
            int score = actualMatchScore(group.getFormat(i), actual);
            // 同分辨率无码率声明等完全同分时，selection 当前目标作平局裁决。
            if (i == preferredIndex) score += 1;
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return bestScore >= 150 ? best : C.INDEX_UNSET;
    }

    /** 候选与实际的匹配分：id/分辨率/编码族/跨字段码率接近度/音频参数。 */
    public static int actualMatchScore(@Nullable Format candidate, @Nullable Format actual) {
        if (candidate == null || actual == null) return Integer.MIN_VALUE / 2;
        if (candidate == actual) return 10_000;
        int score = 0;
        boolean resolutionMismatch = candidate.width > 0 && candidate.height > 0
                && actual.width > 0 && actual.height > 0
                && (candidate.width != actual.width || candidate.height != actual.height);
        // 抽取器轨 id（如 "1"）会与 variant 序号 id 碰撞，分辨率对不上时不认 id。
        if (!resolutionMismatch && candidate.id != null && candidate.id.equals(actual.id)) {
            score += 1000;
        }
        if (candidate.equals(actual)) score += 1000;
        if (candidate.sampleMimeType != null
                && candidate.sampleMimeType.equals(actual.sampleMimeType)) {
            score += 100;
        }
        String candidateFamily = codecFamily(candidate);
        String actualFamily = codecFamily(actual);
        if (candidateFamily != null && candidateFamily.equals(actualFamily)) score += 80;
        if (candidate.width > 0 && candidate.height > 0
                && actual.width > 0 && actual.height > 0) {
            score += candidate.width == actual.width && candidate.height == actual.height
                    ? 300 : -300;
        }
        double bitrateRatio = closestBitrateRatio(candidate, actual);
        if (bitrateRatio > 0) {
            score += (int) Math.round(bitrateRatio * 200);
            if (bitrateRatio < 0.4) score -= 200;
        }
        if (candidate.frameRate > 0 && actual.frameRate > 0
                && Math.abs(candidate.frameRate - actual.frameRate) < 1f) {
            score += 20;
        }
        if (candidate.channelCount > 0 && actual.channelCount > 0) {
            score += candidate.channelCount == actual.channelCount ? 50 : -50;
        }
        if (candidate.sampleRate > 0 && actual.sampleRate > 0) {
            score += candidate.sampleRate == actual.sampleRate ? 50 : -50;
        }
        if (candidate.language != null && candidate.language.equals(actual.language)) {
            score += 30;
        }
        if (candidate.label != null && candidate.label.equals(actual.label)) score += 30;
        return score;
    }

    /** 峰值/平均/声明码率跨字段取最接近的一对，返回 min/max 比值；无码率返回 0。 */
    private static double closestBitrateRatio(Format candidate, Format actual) {
        int[] candidateBitrates = {candidate.bitrate, candidate.averageBitrate, candidate.peakBitrate};
        int[] actualBitrates = {actual.bitrate, actual.averageBitrate, actual.peakBitrate};
        double best = 0;
        for (int candidateBitrate : candidateBitrates) {
            if (candidateBitrate <= 0) continue;
            for (int actualBitrate : actualBitrates) {
                if (actualBitrate <= 0) continue;
                double ratio = (double) Math.min(candidateBitrate, actualBitrate)
                        / Math.max(candidateBitrate, actualBitrate);
                if (ratio > best) best = ratio;
            }
        }
        return best;
    }

    /** 编码族：avc1.640028 与 avc1.64001f 同族，variant 的 avc+mp4a 串也能认出视频族。 */
    @Nullable
    private static String codecFamily(Format format) {
        String codecs = format.codecs == null
                ? "" : format.codecs.toLowerCase(java.util.Locale.ROOT);
        String mime = format.sampleMimeType == null
                ? "" : format.sampleMimeType.toLowerCase(java.util.Locale.ROOT);
        String all = codecs + " " + mime;
        if (all.contains("avc")) return "avc";
        if (all.contains("hev") || all.contains("hvc")) return "hevc";
        if (all.contains("vp09") || all.contains("vp9")) return "vp9";
        if (all.contains("av01") || all.contains("/av1")) return "av1";
        if (all.contains("mp4a") || all.contains("aac")) return "aac";
        if (all.contains("ec-3") || all.contains("eac3")) return "eac3";
        if (all.contains("ac-3") || all.contains("ac3")) return "ac3";
        if (all.contains("opus")) return "opus";
        if (all.contains("vorbis")) return "vorbis";
        if (all.contains("flac")) return "flac";
        int slash = mime.indexOf('/');
        return slash >= 0 && slash + 1 < mime.length() ? mime.substring(slash + 1) : null;
    }

    static int effectiveBitrate(Format format) {
        if (format == null) return 0;
        if (format.bitrate > 0) return format.bitrate;
        return Math.max(0, format.averageBitrate);
    }

    /** 手动目标轨描述：同集重载时按组/序号/格式特征重新匹配，不落盘。 */
    public static final class ManualVideoTrackDescriptor {
        public final String groupId;
        public final int trackIndex;
        public final @Nullable String formatId;
        public final @Nullable String label;
        public final @Nullable String language;
        public final @Nullable String sampleMimeType;
        public final @Nullable String codecs;
        public final int bitrate;
        public final int averageBitrate;
        public final int width;
        public final int height;
        public final float frameRate;

        ManualVideoTrackDescriptor(TrackGroup group, int trackIndex) {
            Format format = group.getFormat(trackIndex);
            this.groupId = group.id;
            this.trackIndex = trackIndex;
            this.formatId = format.id;
            this.label = format.label;
            this.language = format.language;
            this.sampleMimeType = format.sampleMimeType;
            this.codecs = format.codecs;
            this.bitrate = format.bitrate;
            this.averageBitrate = format.averageBitrate;
            this.width = format.width;
            this.height = format.height;
            this.frameRate = format.frameRate;
        }

        int effectiveBitrate() {
            return bitrate > 0 ? bitrate : Math.max(0, averageBitrate);
        }
    }

    private enum VideoMode { LOCKED_LOWEST, MANUAL, ADAPTIVE }

    private static final class VideoTrackState {
        /** 待生效放宽的最长持续时间；目标轨一直下不来时不无限放宽缓冲。 */
        private static final long MANUAL_SWITCH_PENDING_TIMEOUT_MS = 120_000L;

        private VideoMode mode = VideoMode.LOCKED_LOWEST;
        private @Nullable ManualVideoTrackDescriptor manualDescriptor;
        private @Nullable TrackGroup lastNormalVideoGroup;
        private boolean manualSwitchPending;
        private long manualSwitchPendingSinceMs;
        private final Map<TrackGroup, int[]> adaptiveAllowedByGroup = new IdentityHashMap<>();

        synchronized void reset() {
            mode = VideoMode.LOCKED_LOWEST;
            manualDescriptor = null;
            lastNormalVideoGroup = null;
            manualSwitchPending = false;
            manualSwitchPendingSinceMs = 0L;
            adaptiveAllowedByGroup.clear();
        }

        synchronized void selectManual(ManualVideoTrackDescriptor descriptor, boolean pending) {
            mode = VideoMode.MANUAL;
            manualDescriptor = descriptor;
            manualSwitchPending = pending;
            manualSwitchPendingSinceMs = SystemClock.elapsedRealtime();
        }

        synchronized void clearManualSwitchPending() {
            manualSwitchPending = false;
        }

        synchronized boolean isManualSwitchPending() {
            if (!manualSwitchPending || mode != VideoMode.MANUAL) return false;
            if (SystemClock.elapsedRealtime() - manualSwitchPendingSinceMs
                    > MANUAL_SWITCH_PENDING_TIMEOUT_MS) {
                manualSwitchPending = false;
                return false;
            }
            return true;
        }

        synchronized void unlockAdaptive() {
            if (mode == VideoMode.LOCKED_LOWEST) mode = VideoMode.ADAPTIVE;
            manualSwitchPending = false;
        }

        synchronized boolean isLocked() {
            return mode == VideoMode.LOCKED_LOWEST;
        }

        synchronized @Nullable ManualVideoTrackDescriptor manualDescriptor() {
            return manualDescriptor;
        }

        synchronized Snapshot snapshot() {
            return new Snapshot(mode, manualDescriptor);
        }

        synchronized void rememberNormalVideoSelection(TrackGroup group, int[] tracks) {
            lastNormalVideoGroup = group;
            adaptiveAllowedByGroup.put(group, Arrays.copyOf(tracks, tracks.length));
        }

        synchronized @Nullable TrackGroup lastNormalVideoGroup() {
            return lastNormalVideoGroup;
        }

        synchronized int[] adaptiveAllowedTracks(TrackGroup group, int[] fallback) {
            int[] allowed = adaptiveAllowedByGroup.get(group);
            return allowed == null ? fallback : Arrays.copyOf(allowed, allowed.length);
        }

        static final class Snapshot {
            final VideoMode mode;
            final @Nullable ManualVideoTrackDescriptor descriptor;

            Snapshot(VideoMode mode, @Nullable ManualVideoTrackDescriptor descriptor) {
                this.mode = mode;
                this.descriptor = descriptor;
            }
        }
    }

    private static final class ManualVideoTrackSelectionFactory
            extends AdaptiveTrackSelection.Factory {
        private final VideoTrackState state;

        ManualVideoTrackSelectionFactory(VideoTrackState state) {
            this.state = state;
        }

        @Override
        protected AdaptiveTrackSelection createAdaptiveTrackSelection(
                TrackGroup group,
                int[] tracks,
                int type,
                BandwidthMeter bandwidthMeter,
                com.google.common.collect.ImmutableList<AdaptiveTrackSelection.AdaptationCheckpoint>
                        adaptationCheckpoints) {
            if (group.type != C.TRACK_TYPE_VIDEO) {
                return super.createAdaptiveTrackSelection(
                        group, tracks, type, bandwidthMeter, adaptationCheckpoints);
            }
            return new ManualVideoTrackSelection(
                    group,
                    tracks,
                    type,
                    bandwidthMeter,
                    adaptationCheckpoints,
                    state,
                    state.adaptiveAllowedTracks(group, tracks));
        }
    }

    /**
     * 视频专用自适应选择：锁定/手动时只决定后续分片目标，不换 selection 对象；
     * 已缓冲分片由 evaluateQueueSize 按自适应规则保留或只丢 25 秒后低清尾巴。
     */
    private static final class ManualVideoTrackSelection extends AdaptiveTrackSelection {
        private static final long RETAIN_AFTER_DISCARD_US =
                DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS * 1000L;
        private static final long QUALITY_INCREASE_MIN_BUFFER_US =
                DEFAULT_MIN_DURATION_FOR_QUALITY_INCREASE_MS * 1000L;
        private static final long QUALITY_DECREASE_MAX_BUFFER_US =
                DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS * 1000L;

        private final VideoTrackState state;
        private final BandwidthMeter bandwidthMeter;
        private final int[] adaptiveAllowedTracks;
        private float playbackSpeed = 1f;
        private int adaptiveIndex = C.INDEX_UNSET;
        private @C.SelectionReason int reason = C.SELECTION_REASON_INITIAL;

        ManualVideoTrackSelection(
                TrackGroup group,
                int[] tracks,
                int type,
                BandwidthMeter bandwidthMeter,
                List<AdaptationCheckpoint> adaptationCheckpoints,
                VideoTrackState state,
                int[] adaptiveAllowedTracks) {
            super(
                    group,
                    tracks,
                    type,
                    bandwidthMeter,
                    DEFAULT_MIN_DURATION_FOR_QUALITY_INCREASE_MS,
                    DEFAULT_MAX_DURATION_FOR_QUALITY_DECREASE_MS,
                    DEFAULT_MIN_DURATION_TO_RETAIN_AFTER_DISCARD_MS,
                    DEFAULT_MAX_WIDTH_TO_DISCARD,
                    DEFAULT_MAX_HEIGHT_TO_DISCARD,
                    DEFAULT_BANDWIDTH_FRACTION,
                    DEFAULT_BUFFERED_FRACTION_TO_LIVE_EDGE_FOR_QUALITY_INCREASE,
                    adaptationCheckpoints,
                    Clock.DEFAULT);
            this.state = state;
            this.bandwidthMeter = bandwidthMeter;
            this.adaptiveAllowedTracks = adaptiveAllowedTracks;
        }

        @Override
        public void onPlaybackSpeed(float playbackSpeed) {
            this.playbackSpeed = playbackSpeed > 0 ? playbackSpeed : 1f;
            super.onPlaybackSpeed(playbackSpeed);
        }

        @Override
        public void updateSelectedTrack(
                long playbackPositionUs,
                long bufferedDurationUs,
                long availableDurationUs,
                List<? extends MediaChunk> queue,
                MediaChunkIterator[] mediaChunkIterators) {
            VideoTrackState.Snapshot snapshot = state.snapshot();
            clearPendingIfTargetQueued(snapshot, queue);
            if (snapshot.mode == VideoMode.ADAPTIVE) {
                super.updateSelectedTrack(
                        playbackPositionUs,
                        bufferedDurationUs,
                        availableDurationUs,
                        queue,
                        mediaChunkIterators);
                adaptiveIndex = clampAdaptiveIndex(
                        super.getSelectedIndex(), bufferedDurationUs);
                reason = super.getSelectionReason();
            } else if (snapshot.mode == VideoMode.MANUAL
                    && matchedManualIndex(snapshot.descriptor) == C.INDEX_UNSET) {
                // 换线路后目标轨不在新组里：不重新锁最低，退回原 adaptive 子集。
                adaptiveIndex = updateAdaptiveIndex(bufferedDurationUs);
                reason = C.SELECTION_REASON_ADAPTIVE;
            } else {
                reason = snapshot.mode == VideoMode.MANUAL
                        ? C.SELECTION_REASON_MANUAL
                        : C.SELECTION_REASON_INITIAL;
            }
        }

        @Override
        public int getSelectedIndex() {
            VideoTrackState.Snapshot snapshot = state.snapshot();
            switch (snapshot.mode) {
                case LOCKED_LOWEST:
                    return lowestIndex();
                case MANUAL:
                    int manual = matchedManualIndex(snapshot.descriptor);
                    if (manual != C.INDEX_UNSET) return manual;
                    return adaptiveFallbackIndex();
                case ADAPTIVE:
                default:
                    return adaptiveFallbackIndex();
            }
        }

        @Override
        public @C.SelectionReason int getSelectionReason() {
            VideoTrackState.Snapshot snapshot = state.snapshot();
            if (snapshot.mode == VideoMode.MANUAL
                    && matchedManualIndex(snapshot.descriptor) != C.INDEX_UNSET) {
                return C.SELECTION_REASON_MANUAL;
            }
            if (snapshot.mode == VideoMode.LOCKED_LOWEST) {
                return C.SELECTION_REASON_INITIAL;
            }
            return reason;
        }

        @Override
        public int evaluateQueueSize(long playbackPositionUs, List<? extends MediaChunk> queue) {
            if (queue.isEmpty()) return 0;
            VideoTrackState.Snapshot snapshot = state.snapshot();
            clearPendingIfTargetQueued(snapshot, queue);
            if (snapshot.mode == VideoMode.LOCKED_LOWEST) return queue.size();
            int targetIndex;
            if (snapshot.mode == VideoMode.MANUAL) {
                targetIndex = matchedManualIndex(snapshot.descriptor);
                if (targetIndex == C.INDEX_UNSET) targetIndex = adaptiveFallbackIndex();
            } else {
                targetIndex = adaptiveFallbackIndex();
            }
            return discardLowQualityTail(playbackPositionUs, queue, getFormat(targetIndex));
        }

        @Override
        public boolean shouldCancelChunkLoad(
                long playbackPositionUs, androidx.media3.exoplayer.source.chunk.Chunk loadingChunk,
                List<? extends MediaChunk> queue) {
            // 接续播放：正在下载的旧轨分片不取消，下完播完后后续分片再切目标轨。
            return false;
        }

        /** 队列最后一片已是手动目标轨：切换已进入下载队列，结束待生效放宽。 */
        private void clearPendingIfTargetQueued(
                VideoTrackState.Snapshot snapshot, List<? extends MediaChunk> queue) {
            if (snapshot.mode != VideoMode.MANUAL || snapshot.descriptor == null
                    || queue.isEmpty() || !state.isManualSwitchPending()) {
                return;
            }
            Format lastChunkFormat = queue.get(queue.size() - 1).trackFormat;
            int best = bestActualTrackIndex(
                    group, lastChunkFormat, snapshot.descriptor.trackIndex);
            if (best == snapshot.descriptor.trackIndex) {
                state.clearManualSwitchPending();
            }
        }

        private int discardLowQualityTail(
                long playbackPositionUs, List<? extends MediaChunk> queue, Format idealFormat) {
            int queueSize = queue.size();
            MediaChunk lastChunk = queue.get(queueSize - 1);
            if (playoutDurationUs(lastChunk.startTimeUs - playbackPositionUs)
                    < RETAIN_AFTER_DISCARD_US) {
                return queueSize;
            }
            for (int i = 0; i < queueSize; i++) {
                MediaChunk chunk = queue.get(i);
                Format format = chunk.trackFormat;
                if (playoutDurationUs(chunk.startTimeUs - playbackPositionUs)
                                >= RETAIN_AFTER_DISCARD_US
                        && effectiveBitrate(format) > 0
                        && effectiveBitrate(format) < effectiveBitrate(idealFormat)
                        && format.height != Format.NO_VALUE
                        && format.height <= DEFAULT_MAX_HEIGHT_TO_DISCARD
                        && format.width != Format.NO_VALUE
                        && format.width <= DEFAULT_MAX_WIDTH_TO_DISCARD
                        && idealFormat.height != Format.NO_VALUE
                        && format.height < idealFormat.height) {
                    return i;
                }
            }
            return queueSize;
        }

        private long playoutDurationUs(long mediaDurationUs) {
            if (mediaDurationUs <= 0) return mediaDurationUs;
            return (long) (mediaDurationUs / playbackSpeed);
        }

        private int lowestIndex() {
            int best = C.INDEX_UNSET;
            for (int i = 0; i < length; i++) {
                if (isTrackExcluded(i, SystemClock.elapsedRealtime())) continue;
                if (best == C.INDEX_UNSET
                        || compareQualityAscending(getFormat(i), getFormat(best)) < 0) {
                    best = i;
                }
            }
            if (best != C.INDEX_UNSET) return best;
            best = 0;
            for (int i = 1; i < length; i++) {
                if (compareQualityAscending(getFormat(i), getFormat(best)) < 0) best = i;
            }
            return best;
        }

        private int matchedManualIndex(@Nullable ManualVideoTrackDescriptor descriptor) {
            if (descriptor == null) return C.INDEX_UNSET;
            int exact = C.INDEX_UNSET;
            if (Objects.equals(descriptor.groupId, group.id)) {
                int candidate = indexOf(descriptor.trackIndex);
                // 同组同序号但格式 ID 已变（换线路轨道顺序变化）时不硬套旧序号。
                if (candidate != C.INDEX_UNSET
                        && (descriptor.formatId == null
                                || descriptor.formatId.equals(getFormat(candidate).id))) {
                    exact = candidate;
                }
            }
            int matched = exact != C.INDEX_UNSET ? exact : nearestDescriptorIndex(descriptor);
            if (matched == C.INDEX_UNSET) return C.INDEX_UNSET;
            if (!isTrackExcluded(matched, SystemClock.elapsedRealtime())) return matched;
            // 目标轨加载失败被临时排除时，先用不高于目标的最高可用轨，不黑屏、不反复撞同一轨。
            int fallback = C.INDEX_UNSET;
            for (int i = 0; i < length; i++) {
                if (i == matched || isTrackExcluded(i, SystemClock.elapsedRealtime())) continue;
                if (compareQualityAscending(getFormat(i), getFormat(matched)) <= 0
                        && (fallback == C.INDEX_UNSET
                                || compareQualityAscending(getFormat(i), getFormat(fallback)) > 0)) {
                    fallback = i;
                }
            }
            return fallback != C.INDEX_UNSET ? fallback : lowestIndex();
        }

        private int nearestDescriptorIndex(ManualVideoTrackDescriptor descriptor) {
            int best = C.INDEX_UNSET;
            long bestScore = Long.MAX_VALUE;
            for (int i = 0; i < length; i++) {
                Format format = getFormat(i);
                long score = descriptorScore(descriptor, format);
                if (score < bestScore) {
                    bestScore = score;
                    best = i;
                }
            }
            // 完全对不上（换线路轨道规格全变）时不硬套，退回 adaptive 子集。
            return bestScore <= 1_000_000L ? best : C.INDEX_UNSET;
        }

        private static long descriptorScore(
                ManualVideoTrackDescriptor descriptor, Format format) {
            if (descriptor.formatId != null && descriptor.formatId.equals(format.id)) return 0;
            long score = 0;
            int descriptorBitrate = descriptor.effectiveBitrate();
            int formatBitrate = effectiveBitrate(format);
            if (descriptorBitrate > 0 && formatBitrate > 0) {
                score += Math.abs((long) descriptorBitrate - formatBitrate);
            } else if (descriptorBitrate > 0 || formatBitrate > 0) {
                score += 500_000L;
            }
            if (descriptor.width > 0 && format.width > 0) {
                score += Math.abs(descriptor.width - format.width) * 1000L;
            } else if (descriptor.width > 0 || format.width > 0) {
                score += 200_000L;
            }
            if (descriptor.height > 0 && format.height > 0) {
                score += Math.abs(descriptor.height - format.height) * 1000L;
            } else if (descriptor.height > 0 || format.height > 0) {
                score += 200_000L;
            }
            if (!Objects.equals(descriptor.codecs, format.codecs)) score += 100_000L;
            if (!Objects.equals(descriptor.sampleMimeType, format.sampleMimeType)) {
                score += 100_000L;
            }
            if (!Objects.equals(descriptor.label, format.label)) score += 10_000L;
            return score;
        }

        private int adaptiveFallbackIndex() {
            if (adaptiveIndex != C.INDEX_UNSET
                    && isAdaptiveAllowed(adaptiveIndex)
                    && !isTrackExcluded(adaptiveIndex, SystemClock.elapsedRealtime())) {
                return adaptiveIndex;
            }
            return idealAdaptiveIndex();
        }

        private int updateAdaptiveIndex(long bufferedDurationUs) {
            int ideal = idealAdaptiveIndex();
            if (adaptiveIndex == C.INDEX_UNSET
                    || !isAdaptiveAllowed(adaptiveIndex)
                    || isTrackExcluded(adaptiveIndex, SystemClock.elapsedRealtime())) {
                adaptiveIndex = ideal;
                return adaptiveIndex;
            }
            int qualityCompare = compareQualityAscending(
                    getFormat(ideal), getFormat(adaptiveIndex));
            if (qualityCompare > 0 && bufferedDurationUs < QUALITY_INCREASE_MIN_BUFFER_US) {
                return adaptiveIndex;
            }
            if (qualityCompare < 0 && bufferedDurationUs >= QUALITY_DECREASE_MAX_BUFFER_US) {
                return adaptiveIndex;
            }
            adaptiveIndex = ideal;
            return adaptiveIndex;
        }

        private int clampAdaptiveIndex(int superIndex, long bufferedDurationUs) {
            if (superIndex >= 0 && superIndex < length && isAdaptiveAllowed(superIndex)) {
                adaptiveIndex = superIndex;
                return adaptiveIndex;
            }
            return updateAdaptiveIndex(bufferedDurationUs);
        }

        private int idealAdaptiveIndex() {
            long estimate = bandwidthMeter == null ? 0 : bandwidthMeter.getBitrateEstimate();
            long effective = (long) (estimate * DEFAULT_BANDWIDTH_FRACTION / playbackSpeed);
            int best = C.INDEX_UNSET;
            int lowestAllowed = C.INDEX_UNSET;
            for (int i = 0; i < length; i++) {
                if (!isAdaptiveAllowed(i)
                        || isTrackExcluded(i, SystemClock.elapsedRealtime())) {
                    continue;
                }
                if (lowestAllowed == C.INDEX_UNSET
                        || compareQualityAscending(getFormat(i), getFormat(lowestAllowed)) < 0) {
                    lowestAllowed = i;
                }
                int bitrate = effectiveBitrate(getFormat(i));
                if ((bitrate <= 0 || bitrate <= effective)
                        && (best == C.INDEX_UNSET
                                || compareQualityAscending(getFormat(i), getFormat(best)) > 0)) {
                    best = i;
                }
            }
            if (best != C.INDEX_UNSET) return best;
            if (lowestAllowed != C.INDEX_UNSET) return lowestAllowed;
            return lowestIndex();
        }

        private boolean isAdaptiveAllowed(int selectionIndex) {
            if (selectionIndex < 0 || selectionIndex >= length) return false;
            int trackIndex = getIndexInTrackGroup(selectionIndex);
            for (int allowed : adaptiveAllowedTracks) {
                if (allowed == trackIndex) return true;
            }
            return false;
        }

        private static int compareQualityAscending(Format a, Format b) {
            int aBitrate = effectiveBitrate(a);
            int bBitrate = effectiveBitrate(b);
            if (aBitrate > 0 && bBitrate > 0 && aBitrate != bBitrate) {
                return Integer.compare(aBitrate, bBitrate);
            }
            int aPixels = pixelCount(a);
            int bPixels = pixelCount(b);
            if (aPixels != bPixels) return Integer.compare(aPixels, bPixels);
            if (aBitrate != bBitrate) {
                // 无声明码率时不把未知当最低，优先有声明且较低的一条。
                if (aBitrate <= 0) return 1;
                if (bBitrate <= 0) return -1;
                return Integer.compare(aBitrate, bBitrate);
            }
            return Float.compare(
                    a.frameRate > 0 ? a.frameRate : Float.MAX_VALUE,
                    b.frameRate > 0 ? b.frameRate : Float.MAX_VALUE);
        }

        private static int pixelCount(Format format) {
            if (format.width <= 0 || format.height <= 0) return Integer.MAX_VALUE;
            long pixels = (long) format.width * format.height;
            return pixels > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) pixels;
        }
    }
}
