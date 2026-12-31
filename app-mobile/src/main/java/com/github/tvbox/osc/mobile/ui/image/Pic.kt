package com.github.tvbox.osc.mobile.ui.image

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.size.Scale
import com.google.gson.JsonParser

/** 按域名补 Referer：豆瓣、腾讯、优酷这些图源都有防盗链 */
private fun autoReferer(url: String): String? {
    val lower = url.lowercase()
    return when {
        lower.contains("doubanio.com") || lower.contains("douban.com") -> "https://movie.douban.com/"
        lower.contains("qpic.cn") || lower.contains("v.qq.com") -> "https://v.qq.com/"
        lower.contains("ykimg.com") || lower.contains("youku.com") -> "https://www.youku.com/"
        lower.contains("iqiyipic.com") || lower.contains("iqiyi.com") -> "https://www.iqiyi.com/"
        lower.contains("mgtv.com") || lower.contains("hunantv.com") -> "https://www.mgtv.com/"
        lower.contains("sohucs.com") || lower.contains("sohu.com") -> "https://tv.sohu.com/"
        lower.contains("sinaimg.cn") || lower.contains("weibo.com") -> "https://weibo.com/"
        lower.contains("126.net") || lower.contains("163.com") -> "https://music.163.com/"
        lower.contains("hdslb.com") || lower.contains("bilibili.com") -> "https://www.bilibili.com/"
        else -> runCatching {
            val uri = Uri.parse(url)
            val host = uri.host
            if (host.isNullOrEmpty()) null else "${uri.scheme ?: "http"}://$host/"
        }.getOrNull()
    }
}

/** 解析 TVBox 图片地址，规则同 core 的 ImgUtil.getUrl；按已知标记切分，地址/头值里的 @ 不截断 */
private fun parse(rawInput: String): Pair<String, NetworkHeaders?> {
    val raw = rawInput.trim()
    if (raw.startsWith("data:")) return raw to null
    val markers = listOf("@Headers=", "@Cookie=", "@Referer=", "@User-Agent=")
    // 地址段 = 第一个已知标记之前；没有标记时整串就是地址（里面带 @ 也保留）
    val firstMarker = markers.map { raw.indexOf(it) }.filter { it >= 0 }.minOrNull()
    var url = if (firstMarker == null) raw else raw.substring(0, firstMarker)
    if (url.startsWith("//")) url = "https:$url"
    if (url.isEmpty()) return "" to null

    val builder = NetworkHeaders.Builder()
    var hasHeader = false
    var hasReferer = false

    // 标记段：值取到下一个已知标记之前，值里含 @ 不切断
    fun segment(marker: String): String? {
        val at = raw.indexOf(marker)
        if (at < 0) return null
        val from = at + marker.length
        val next = markers.map { raw.indexOf(it, from) }.filter { it >= 0 }.minOrNull() ?: raw.length
        return raw.substring(from, next).takeIf { it.isNotEmpty() }
    }

    segment("@Headers=")?.let { encoded ->
        runCatching { JsonParser.parseString(Uri.decode(encoded)).asJsonObject }
            .getOrNull()
            ?.entrySet()
            ?.forEach { (k, v) ->
                // 单条头值非字符串只丢单条，不连带丢掉 Referer
                val value = runCatching { v.asString }.getOrNull() ?: return@forEach
                builder.set(k, value)
                hasHeader = true
                if (k.equals("Referer", ignoreCase = true)) hasReferer = true
            }
    }

    segment("@Cookie=")?.let { builder.set("Cookie", it); hasHeader = true }
    segment("@User-Agent=")?.let { builder.set("User-Agent", it); hasHeader = true }
    segment("@Referer=")?.let { builder.set("Referer", it); hasHeader = true; hasReferer = true }

    // 地址没带 Referer 时按域名补一个，防盗链的图才拉得到
    if (!hasReferer) {
        autoReferer(url)?.let { builder.set("Referer", it); hasHeader = true }
    }

    return url to if (hasHeader) builder.build() else null
}

/**
 * 旧签名保持不动：已发布的插件按这个 ABI 调用，签名一变它们就得重发。
 * 封面不做交叉淡入：冷启动/回前台偶发从磁盘重解码时，180ms 半透明淡入
 * 叠在占位底（壁纸下是模糊壁纸）上，整屏看着先模糊再清晰；解码好直接
 * 清晰出现，占位底本身是实底，不会闪。内存命中本来就不淡入，滚动不变。
 */
@Composable
fun rememberPicModel(raw: String?, sizePx: Int? = null): ImageRequest? =
    rememberPicModelFade(raw, sizePx, 0)

/** 主题预览要自己定渐变时长 */
@Composable
fun rememberPicModelFade(raw: String?, sizePx: Int? = null, crossfadeMs: Int = 180): ImageRequest? {
    val context = LocalContext.current
    // 封面淡入归速度总闸：关=图片直接出现
    val fadeMs = com.github.tvbox.osc.mobile.ui.anim.AppMotion.scaledMillis(crossfadeMs)
    return remember(raw, sizePx, fadeMs, context) {
        if (raw.isNullOrBlank()) return@remember null
        val (url, headers) = parse(raw)
        if (url.isEmpty()) null
        else ImageRequest.Builder(context)
            .data(url)
            .apply { headers?.let { httpHeaders(it) } }
            // sizePx 用于动图 logo：容器虽小，但按较大分辨率解码，避免动图被压成单帧
            .apply { sizePx?.let { size(it) } }
            .crossfade(fadeMs)
            .build()
    }
}

/** 缩略取样请求：压到 [sidePx] 边长、等比缩放、关硬件位图，要读像素算背景亮度 */
fun picSampleRequest(context: Context, raw: String?, sidePx: Int): ImageRequest? {
    if (raw.isNullOrBlank()) return null
    val (url, headers) = parse(raw)
    if (url.isEmpty()) return null
    return ImageRequest.Builder(context)
        .data(url)
        .apply { headers?.let { httpHeaders(it) } }
        .size(sidePx)
        .scale(Scale.FIT)
        .allowHardware(false)
        .bitmapConfig(Bitmap.Config.ARGB_8888)
        .build()
}
