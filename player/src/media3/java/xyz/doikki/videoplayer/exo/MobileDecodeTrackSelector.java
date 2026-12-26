package xyz.doikki.videoplayer.exo;

import android.content.Context;
import androidx.media3.common.C;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.exoplayer.source.TrackGroupArray;
import androidx.media3.exoplayer.RendererCapabilities;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;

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
