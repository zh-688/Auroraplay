package com.github.tvbox.osc.player.exo;

import android.content.Context;
import android.os.Handler;

import androidx.media3.common.C;
import androidx.media3.decoder.DecoderInputBuffer;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlaybackException;
import androidx.media3.exoplayer.Renderer;
import androidx.media3.exoplayer.audio.AudioRendererEventListener;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer;
import androidx.media3.exoplayer.video.VideoRendererEventListener;

import java.util.ArrayList;

/**
 * 官方 DefaultRenderersFactory + 按轨实测计数：视频/音频渲染器子类化，
 * 只在样本送进解码器前的钩子里只读计数，解码与选轨行为与官方一致。
 * 扩展渲染器模式非 OFF 时整段退回官方实现（工程现固定 OFF，软硬解
 * 都走系统 MediaCodec，同一选择器全覆盖）。
 */
public class MobileRenderersFactory extends DefaultRenderersFactory {
    private final MobilePlaybackDiagnostics diagnostics;

    public MobileRenderersFactory(Context context, MobilePlaybackDiagnostics diagnostics) {
        super(context);
        this.diagnostics = diagnostics;
    }

    @Override
    protected void buildVideoRenderers(
            Context context,
            @ExtensionRendererMode int extensionRendererMode,
            MediaCodecSelector mediaCodecSelector,
            boolean enableDecoderFallback,
            Handler eventHandler,
            VideoRendererEventListener eventListener,
            long allowedVideoJoiningTimeMs,
            ArrayList<Renderer> out) {
        if (extensionRendererMode != EXTENSION_RENDERER_MODE_OFF) {
            super.buildVideoRenderers(context, extensionRendererMode, mediaCodecSelector,
                    enableDecoderFallback, eventHandler, eventListener,
                    allowedVideoJoiningTimeMs, out);
            return;
        }
        // Builder 配置原样复刻官方工厂：选择器、加入时长、容错、事件监听、
        // 丢帧通知阈值；迟到丢弃阈值官方工厂默认传 TIME_UNSET（不丢），
        // 与 Builder 自身默认值不同，必须显式写回。
        MediaCodecVideoRenderer.Builder builder = new MediaCodecVideoRenderer.Builder(context)
                .setCodecAdapterFactory(getCodecAdapterFactory())
                .setMediaCodecSelector(mediaCodecSelector)
                .setAllowedJoiningTimeMs(allowedVideoJoiningTimeMs)
                .setEnableDecoderFallback(enableDecoderFallback)
                .setEventHandler(eventHandler)
                .setEventListener(eventListener)
                .setMaxDroppedFramesToNotify(MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY)
                .experimentalSetLateThresholdToDropDecoderInputUs(C.TIME_UNSET);
        out.add(new CountingVideoRenderer(builder, diagnostics.videoBitrateMeter()));
    }

    @Override
    protected void buildAudioRenderers(
            Context context,
            @ExtensionRendererMode int extensionRendererMode,
            MediaCodecSelector mediaCodecSelector,
            boolean enableDecoderFallback,
            AudioSink audioSink,
            Handler eventHandler,
            AudioRendererEventListener eventListener,
            ArrayList<Renderer> out) {
        if (extensionRendererMode != EXTENSION_RENDERER_MODE_OFF) {
            super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector,
                    enableDecoderFallback, audioSink, eventHandler, eventListener, out);
            return;
        }
        out.add(new CountingAudioRenderer(
                context, getCodecAdapterFactory(), mediaCodecSelector,
                enableDecoderFallback, eventHandler, eventListener, audioSink,
                diagnostics.audioBitrateMeter()));
    }

    private static final class CountingVideoRenderer extends MediaCodecVideoRenderer {
        private final TrackBitrateMeter meter;

        CountingVideoRenderer(Builder builder, TrackBitrateMeter meter) {
            super(builder);
            this.meter = meter;
        }

        @Override
        protected void onQueueInputBuffer(DecoderInputBuffer buffer)
                throws ExoPlaybackException {
            super.onQueueInputBuffer(buffer);
            if (!buffer.isEndOfStream()) {
                meter.onSample(buffer.data, buffer.timeUs, buffer.format);
            }
        }
    }

    private static final class CountingAudioRenderer extends MediaCodecAudioRenderer {
        private final TrackBitrateMeter meter;

        CountingAudioRenderer(
                Context context,
                androidx.media3.exoplayer.mediacodec.MediaCodecAdapter.Factory codecAdapterFactory,
                MediaCodecSelector mediaCodecSelector,
                boolean enableDecoderFallback,
                Handler eventHandler,
                AudioRendererEventListener eventListener,
                AudioSink audioSink,
                TrackBitrateMeter meter) {
            super(context, codecAdapterFactory, mediaCodecSelector,
                    enableDecoderFallback, eventHandler, eventListener, audioSink);
            this.meter = meter;
        }

        @Override
        protected void onQueueInputBuffer(DecoderInputBuffer buffer)
                throws ExoPlaybackException {
            super.onQueueInputBuffer(buffer);
            if (!buffer.isEndOfStream()) {
                meter.onSample(buffer.data, buffer.timeUs, buffer.format);
            }
        }
    }
}
