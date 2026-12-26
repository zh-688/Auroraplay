package xyz.doikki.videoplayer.exo;

import android.content.Context;
import android.util.Pair;
import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.RendererCapabilities.AdaptiveSupport;
import androidx.media3.exoplayer.RendererCapabilities.Capabilities;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;
import androidx.media3.exoplayer.trackselection.ExoTrackSelection;

/** Independent audio/video preferences; platform MediaCodec only (no FFmpeg extension). */
public final class MobileDecodeTrackSelector extends DefaultTrackSelector {
    public static final int AUTO = 0;
    /** 视频硬解（只用硬件 MediaCodec）；旧存档的「系统解码」1 落到这里，语义一致。 */
    public static final int HARDWARE = 1;
    /** 视频软解（只用系统软件 MediaCodec，拾光不打包 FFmpeg）。 */
    public static final int SOFTWARE = 2;
    /** 音频旧档位名，值与 HARDWARE 相同，仅为兼容既有引用保留。 */
    public static final int PLATFORM = HARDWARE;

    private int audioMode;
    private int videoMode;

    /**
     * 新起播默认锁定最低码率视轨：未手动选视轨前不自适应升档，省流量。
     * 用户手动选任意视轨后由 {@link #unlockLowestVideoBitrate()} 解除；
     * 选择器随播放器新建，切集/换片自动回到锁定，同集重载由上层显式解锁保留。
     */
    private boolean lowestVideoBitrateLocked = true;

    /** Per-source renderer decision log for the diagnostic report; reset on decode-mode change. */
    private final StringBuilder rendererDecisions = new StringBuilder();

    public MobileDecodeTrackSelector(Context context) {
        super(context);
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

    /** 手动选视轨后解除最低码率锁定，并触发重新选轨让所选/自适应立即生效。 */
    public void unlockLowestVideoBitrate() {
        if (!lowestVideoBitrateLocked) return;
        lowestVideoBitrateLocked = false;
        invalidate(null);
    }

    public boolean isLowestVideoBitrateLocked() {
        return lowestVideoBitrateLocked;
    }

    /**
     * 只对视频选择强制最低码率：给 params 副本 setForceLowestBitrate(true)，
     * 音频/字幕仍用原 params，音轨不会被一起降到最低。
     * forceLowestBitrate 下 Media3 把视轨资格降为 FIXED 单轨，不再自适应升档；
     * 不支持的轨资格为 NO 被排除，实际选的是可支持轨里码率最低的一条。
     * 无声明码率（bitrate 为 NO_VALUE/0 且各轨相同）时码率比较打平，
     * 排序退化到 HDR/分辨率等 Media3 默认规则，不保证最低分辨率。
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
        Parameters effective = lowestVideoBitrateLocked
                ? params.buildUpon().setForceLowestBitrate(true).build()
                : params;
        return super.selectVideoTrack(
                mappedTrackInfo,
                rendererFormatSupports,
                mixedMimeTypeSupports,
                effective,
                selectedAudioLanguage);
    }

    @Override
    protected boolean isRendererAllowed(RendererCapabilities renderer, TrackGroup group) {
        recordDecision(renderer, group, "allowed");
        return true;
    }

    @Override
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
}
