package com.github.tvbox.osc.player.exo;

import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 视频软/硬解筛选：拾光不打包 FFmpeg，软解走系统软件 MediaCodec
 * （c2.android.* / omx.google.*），硬解只留硬件加速解码器。
 * 自动档不筛选，保持系统默认顺序（通常硬解优先、不支持时回退软解）。
 * 音频解码器不受影响。筛选为空时返回空列表，严格按用户选择，
 * 不偷偷换回另一种解码方式，界面上点回来即可。
 */
public final class MobileMediaCodecSelector implements MediaCodecSelector {

    private volatile int videoMode = MobileDecodeTrackSelector.AUTO;

    public void setVideoMode(int mode) {
        videoMode = mode == MobileDecodeTrackSelector.HARDWARE
                || mode == MobileDecodeTrackSelector.SOFTWARE
                ? mode : MobileDecodeTrackSelector.AUTO;
    }

    @Override
    public List<MediaCodecInfo> getDecoderInfos(
            String mimeType, boolean requiresSecureDecoder, boolean requiresTunnelingDecoder)
            throws MediaCodecUtil.DecoderQueryException {
        List<MediaCodecInfo> decoders = MediaCodecSelector.DEFAULT.getDecoderInfos(
                mimeType, requiresSecureDecoder, requiresTunnelingDecoder);
        int mode = videoMode;
        if (mode == MobileDecodeTrackSelector.AUTO || !MimeTypes.isVideo(mimeType)) {
            return decoders;
        }
        List<MediaCodecInfo> filtered = new ArrayList<>();
        for (MediaCodecInfo decoder : decoders) {
            if (mode == MobileDecodeTrackSelector.HARDWARE) {
                if (decoder.hardwareAccelerated && !decoder.softwareOnly) filtered.add(decoder);
            } else if (isSoftware(decoder)) {
                filtered.add(decoder);
            }
        }
        return filtered;
    }

    private static boolean isSoftware(MediaCodecInfo decoder) {
        return decoder.softwareOnly
                || decoder.name.startsWith("c2.android.")
                || decoder.name.startsWith("omx.google.");
    }
}
