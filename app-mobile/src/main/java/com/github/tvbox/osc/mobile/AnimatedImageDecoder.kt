package com.github.tvbox.osc.mobile

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DecodeResult
import coil3.decode.Decoder
import coil3.decode.ImageSource
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.request.allowHardware
import coil3.size.Dimension
import coil3.size.Scale
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 动图封面解码（体积批自实现，替代 coil-gif 的 AnimatedImageDecoder）：
 * minSdk 35 恒有系统 ImageDecoder，GIF / 动图 WebP / 动图 HEIF 都由它解成
 * AnimatedImageDrawable，不再带 coil-gif 整包（其软件 GifDecoder/MovieDrawable
 * 在本机型上从未被用，注册的本来就是系统解码器这一条）。
 *
 * 适用判定照原库按文件头嗅探、不看服务器报的 mime（图床常把 GIF 报成
 * image/jpeg 之类）：GIF87a/89a、WebP 的 VP8X 动图标志位、HEIF 的
 * msf1/hevc/hevx 品牌。静态 WebP/HEIF 不接，仍走 Coil 本体静态解码
 * （采样/硬件位图/EXIF 口径不变）；单帧 GIF 也由 ImageDecoder 出静态图。
 */
internal class AnimatedImageDecoder(
    private val source: ImageSource,
    private val options: Options,
) : Decoder {

    override suspend fun decode(): DecodeResult {
        var sampleSize = 1
        // 有落盘文件（磁盘缓存/本地文件）直接按文件解，动图逐帧读不占内存；
        // 无文件（ByteArray/网络未落盘）读字节进 ByteBuffer，解码器自持。
        val file = source.fileOrNull()?.toFile()
        val decoderSource = if (file != null) {
            ImageDecoder.createSource(file)
        } else {
            ImageDecoder.createSource(ByteBuffer.wrap(source.source().readByteArray()))
        }
        val drawable = ImageDecoder.decodeDrawable(decoderSource) { decoder, info, _ ->
            sampleSize = computeSampleSize(info.size.width, info.size.height)
            if (sampleSize > 1) decoder.setTargetSampleSize(sampleSize)
            // 读像素的请求（取色采样 allowHardware=false）必须出软件帧，
            // 否则硬件位图画不进软件 Canvas；普通封面走硬件帧省内存带宽。
            decoder.allocator = if (options.allowHardware) {
                ImageDecoder.ALLOCATOR_HARDWARE
            } else {
                ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        if (drawable is AnimatedImageDrawable) {
            // 封面动图无限循环（与原 coil-gif 注册口径一致，不按文件内循环次数停）
            drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        }
        return DecodeResult(image = drawable.asImage(), isSampled = sampleSize > 1)
    }

    /**
     * 按请求尺寸算 2 的幂采样：采样后仍不小于目标尺寸（FIT 两边都够、
     * FILL 至少一边够满），避免大 GIF 按原尺寸逐帧解码吃内存；
     * 目标未定（Size.ORIGINAL）只封顶 4096 边（与 Coil 本体输出上限同口径）。
     */
    private fun computeSampleSize(srcWidth: Int, srcHeight: Int): Int {
        if (srcWidth <= 0 || srcHeight <= 0) return 1
        val dstWidth = (options.size.width as? Dimension.Pixels)?.px
        val dstHeight = (options.size.height as? Dimension.Pixels)?.px
        // 一边未定时按另一边等比推出目标，避免长条图只按一边采样过头
        val targetWidth = dstWidth ?: dstHeight?.let { max(1, (srcWidth.toDouble() * it / srcHeight).roundToInt()) }
        val targetHeight = dstHeight ?: dstWidth?.let { max(1, (srcHeight.toDouble() * it / srcWidth).roundToInt()) }
        var sample = 1
        while (true) {
            val next = sample * 2
            val sampledWidth = srcWidth / next
            val sampledHeight = srcHeight / next
            // 采样后任一边到 0 就停（极小绘制边界下 0 尺寸位图是旧 MovieDrawable 的崩溃点）
            if (sampledWidth < 1 || sampledHeight < 1) break
            // 当前采样下仍超 4096 封顶，必须再采一档（目标尺寸再大也封顶）
            val overCap = max(srcWidth, srcHeight) / sample > MAX_DIMENSION
            val fitsTarget = when {
                targetWidth == null || targetHeight == null -> false
                options.scale == Scale.FILL ->
                    sampledWidth >= targetWidth || sampledHeight >= targetHeight
                else ->
                    sampledWidth >= targetWidth && sampledHeight >= targetHeight
            }
            if (!overCap && !fitsTarget) break
            sample = next
        }
        return min(sample, max(1, max(srcWidth, srcHeight)))
    }

    internal class Factory : Decoder.Factory {
        override fun create(
            result: SourceFetchResult,
            options: Options,
            imageLoader: ImageLoader,
        ): Decoder? {
            if (!isApplicable(result)) return null
            return AnimatedImageDecoder(result.source, options)
        }

        private fun isApplicable(result: SourceFetchResult): Boolean {
            val header = try {
                result.source.source().peek().use { it.readByteArray(HEADER_BYTES) }
            } catch (e: Exception) {
                // 文件头都读不全（极短文件/流已坏）：退回 mime 判定，解码失败由 Coil 走错误占位
                return result.mimeType in ANIMATED_MIME_TYPES
            }
            return isGif(header) || isAnimatedWebP(header) || isAnimatedHeif(header)
        }

        private fun isGif(header: ByteArray): Boolean =
            header.startsWithAscii("GIF87a") || header.startsWithAscii("GIF89a")

        private fun isAnimatedWebP(header: ByteArray): Boolean =
            header.startsWithAscii("RIFF") &&
                header.hasAsciiAt(8, "WEBP") &&
                header.hasAsciiAt(12, "VP8X") &&
                header.size > 20 && (header[20].toInt() and 0x02) != 0

        private fun isAnimatedHeif(header: ByteArray): Boolean =
            header.hasAsciiAt(4, "ftyp") &&
                (header.hasAsciiAt(8, "msf1") ||
                    header.hasAsciiAt(8, "hevc") ||
                    header.hasAsciiAt(8, "hevx"))

        private fun ByteArray.startsWithAscii(text: String): Boolean = hasAsciiAt(0, text)

        private fun ByteArray.hasAsciiAt(offset: Int, text: String): Boolean {
            if (size < offset + text.length) return false
            for (i in text.indices) {
                if (this[offset + i] != text[i].code.toByte()) return false
            }
            return true
        }
    }

    private companion object {
        const val HEADER_BYTES = 32L
        const val MAX_DIMENSION = 4096
        val ANIMATED_MIME_TYPES = setOf("image/gif", "image/webp", "image/heif", "image/heic")
    }
}
