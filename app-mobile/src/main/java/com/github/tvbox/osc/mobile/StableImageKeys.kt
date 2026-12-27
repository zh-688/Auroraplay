package com.github.tvbox.osc.mobile

import coil3.intercept.Interceptor
import coil3.request.ImageResult

/**
 * 图片缓存键去掉「每次都变」的查询参数。
 *
 * 不少站源（七牛、OSS、COS、CDN 鉴权）给的海报地址带时间戳和签名，比如
 * `xxx.jpg?imageView2/2/w/400&sign=…&t=…`：同一张图每次接口返回的地址都不一样，
 * Coil 默认按完整地址做内存/磁盘缓存的键，结果冷启动快照里的图刚从磁盘读出来，
 * 接口一返回地址一变又全部重新下载，看起来就是「明明加载过还是很慢、页面又闪一遍」。
 *
 * 这里只改缓存的键，请求照样用原地址（签名照样带上）。为了不误伤用查询参数区分图片的接口，
 * 只处理路径以图片扩展名结尾的地址，且只去掉公认的时间戳 / 签名 / 过期参数。
 */
internal object StableImageKeys : Interceptor {

    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif")

    private val volatileNames = setOf(
        "t", "ts", "_t", "_", "time", "timestamp", "stamp",
        "sign", "signature", "sig", "token", "auth", "auth_key", "authkey", "access_token",
        "e", "expires", "expire", "expiry", "deadline", "keyname", "policy", "key-pair-id",
        "ossaccesskeyid", "q-sign-algorithm", "q-ak", "q-sign-time", "q-key-time", "q-header-list",
        "q-url-param-list", "q-signature", "hdnts", "wstime", "wssecret", "txtime", "txsecret", "rand", "random", "nonce",
    )
    private val volatilePrefixes = listOf("x-amz-", "x-oss-signature", "x-oss-expires", "x-oss-credential", "x-oss-date",
        "x-cos-security", "x-obs-", "x-goog-", "x-expires", "x-signature")

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        if (request.diskCacheKey != null || request.memoryCacheKey != null) return chain.proceed()
        val url = when (val data = request.data) {
            is String -> data
            is coil3.Uri -> data.toString()
            else -> null
        } ?: return chain.proceed()
        val key = stableKey(url) ?: return chain.proceed()
        return chain.withRequest(
            request.newBuilder().diskCacheKey(key).memoryCacheKey(key).build(),
        ).proceed()
    }

    /** 能稳定下来时返回新键；地址里没有可去掉的参数返回 null（照默认的来） */
    fun stableKey(url: String): String? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        val q = url.indexOf('?')
        if (q < 0) return null
        val hash = url.indexOf('#', q).let { if (it < 0) url.length else it }
        val path = url.substring(0, q)
        val last = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()
        if (last !in imageExt) return null
        val parts = url.substring(q + 1, hash).split('&').filter { it.isNotEmpty() }
        val kept = parts.filterNot { part ->
            val name = part.substringBefore('=').lowercase()
            // 七牛的处理指令（imageView2/…）没有等号，属于图片本身，保留
            part.contains('=') && (name in volatileNames || volatilePrefixes.any { name.startsWith(it) })
        }
        if (kept.size == parts.size) return null
        return if (kept.isEmpty()) path else path + "?" + kept.joinToString("&")
    }
}

/**
 * 网络图片失败自动重试：封面偶发拉不到（源站抖动、连接被重置、5xx/429），
 * 以前直接落占位图，要下拉刷新整页才出；现在同一请求隔 0.4s、1.2s 再试两次。
 * 只重试网络类失败，404/403 这类确定性错误不重试，免得白等；取消不重试。
 * 失败结果 Coil 本就不写内存/磁盘缓存，重试成功即正常入缓存。
 */
internal object ImageRetry : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = when (val data = chain.request.data) {
            is String -> data
            is coil3.Uri -> data.toString()
            else -> null
        }
        if (url == null || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            return chain.proceed()
        }
        var result = chain.proceed()
        for (waitMs in longArrayOf(400L, 1200L)) {
            val error = result as? coil3.request.ErrorResult ?: return result
            if (!retryable(error.throwable)) return result
            kotlinx.coroutines.delay(waitMs)
            result = chain.proceed()
        }
        return result
    }

    private fun retryable(t: Throwable): Boolean = when (t) {
        is kotlinx.coroutines.CancellationException -> false
        is coil3.network.HttpException -> t.response.code == 429 || t.response.code >= 500
        is java.io.IOException -> true
        else -> false
    }
}
