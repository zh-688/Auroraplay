package com.github.tvbox.osc.mobile

import com.github.tvbox.osc.util.OkGoHelper
import okhttp3.Call
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 封面/壁纸等图片的 Call 工厂：交给 Coil 官方 coil-network-okhttp 做请求/响应转换，
 * 但每次请求时现取拾光自己的媒体 OkHttp 客户端（ItvClient），
 * 与播放共用代理规则、自定义 DNS/DoH 和媒体宽松证书口径。
 *
 * 为什么不直接把某个 OkHttpClient 交给 Coil：官方工厂只在首次取图时
 * 解析一次客户端并缓存，reloadDns/改代理后新建的客户端不会生效；
 * 这里每次 newCall 现取，改完立刻生效。ItvClient 未初始化时退回默认客户端，
 * 再退回裸客户端。
 */
object OkHttpImageCallFactory : Call.Factory {

    // 封面专用超时：媒体客户端是 20s 连接/读、无总上限，一张挂掉的图能占着
    // Coil 调度位等满重试轮次。封面连接 8s、读 15s、整次 25s 封顶；
    // 派生客户端与媒体共用连接池/调度器/DNS/代理，只改超时。
    // 按基客户端身份缓存派生结果，reloadDns 换了基客户端自动重派生。
    @Volatile
    private var derived: Pair<OkHttpClient, OkHttpClient>? = null

    private fun imageClient(): OkHttpClient {
        val base = OkGoHelper.getItvClient()
            ?: OkGoHelper.getDefaultClient()
            ?: OkHttpClient()
        derived?.let { if (it.first === base) return it.second }
        val client = base.newBuilder()
            // 封面响应统一长缓存：不少图床给 no-store/短 max-age，Coil 磁盘缓存
            // 按服务器过期时间判失效，切接口回来同图也要重新下载跑流量；
            // 本地包封面多为长缓存所以没这问题。封面同地址内容不变，
            // 统一 30 天，过期由磁盘缓存上限 LRU 淘汰。
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                if (response.isSuccessful) {
                    response.newBuilder()
                        .header("Cache-Control", "public, max-age=2592000, immutable")
                        .removeHeader("Pragma")
                        .build()
                } else response
            }
            .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        derived = base to client
        return client
    }

    override fun newCall(request: Request): Call {
        return imageClient().newCall(request.withSanitizedHeaders())
    }

    /**
     * 个别源给的头值带非法字符时跳过这一条，别让整张图挂掉。
     * 用 addUnsafeNonAscii 保留非 ASCII 头值（与 Coil 官方转换一致），
     * 只丢真正过不了 OkHttp 校验的条目；全部合法时原请求直通不重建。
     */
    private fun Request.withSanitizedHeaders(): Request {
        val original = headers
        val builder = Headers.Builder()
        var dropped = false
        for (i in 0 until original.size) {
            val name = original.name(i)
            val value = original.value(i)
            val added = runCatching { builder.addUnsafeNonAscii(name, value) }.isSuccess
            if (!added) dropped = true
        }
        return if (dropped) newBuilder().headers(builder.build()).build() else this
    }
}
