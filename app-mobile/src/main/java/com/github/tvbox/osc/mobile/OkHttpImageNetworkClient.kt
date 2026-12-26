package com.github.tvbox.osc.mobile

import coil3.network.NetworkClient
import coil3.network.NetworkHeaders
import coil3.network.NetworkRequest
import coil3.network.NetworkResponse
import coil3.network.NetworkResponseBody
import com.github.tvbox.osc.util.OkGoHelper
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.Buffer

/**
 * 封面/壁纸等图片的网络层：走拾光自己的媒体 OkHttp 客户端（ItvClient），
 * 与播放共用代理规则、自定义 DNS/DoH 和媒体宽松证书口径，
 * 不再单独走 Ktor 引擎（以前封面不走代理、坏证书封面拉不到）。
 *
 * 为什么不用 coil-network-okhttp 官方包：它依赖 OkHttp 4.12，
 * 引入会把全 App 的 OkHttp 从 3.12 顶到 4.x，回归面是整个网络栈；
 * 这里只实现 coil-network-core 的 NetworkClient 接口，复用现有客户端，
 * OkHttp 版本不动。以后整体升 OkHttp 时可换回官方包删掉本文件。
 *
 * 客户端每次请求时现取：reloadDns/改代理后新建的客户端能立刻生效，
 * 不会抱着旧客户端不放。ItvClient 未初始化时退回默认客户端，再退回裸客户端。
 */
object OkHttpImageNetworkClient : NetworkClient {

    override suspend fun <T> executeRequest(
        request: NetworkRequest,
        block: suspend (response: NetworkResponse) -> T,
    ): T {
        val client = OkGoHelper.getItvClient()
            ?: OkGoHelper.getDefaultClient()
            ?: OkHttpClient()
        val call = client.newCall(request.toOkHttpRequest())
        val response = suspendCancellableCoroutine<Response> { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) {
                        continuation.resume(response)
                    } else {
                        response.close()
                    }
                }
            })
        }
        // block 内 Coil 会把 body 读完（写磁盘缓存/解码），返回后关响应；
        // 与官方 OkHttp 客户端的 executeRequest 语义一致。
        return response.use { block(it.toNetworkResponse()) }
    }

    private suspend fun NetworkRequest.toOkHttpRequest(): Request {
        val builder = Request.Builder().url(url)
        for ((name, values) in headers.asMap()) {
            for (value in values) {
                // 个别源给的头值带非法字符时跳过这一条，别让整张图挂掉
                runCatching { builder.addHeader(name, value) }
            }
        }
        val requestBody = body?.let { networkBody ->
            val buffer = Buffer()
            networkBody.writeTo(buffer)
            RequestBody.create(null, buffer.readByteArray())
        }
        // 图片请求只有 GET；带 body 时按原方法走，不带 body 的非 GET 按 GET 处理
        if (requestBody != null) builder.method(method, requestBody)
        return builder.build()
    }

    private fun Response.toNetworkResponse(): NetworkResponse {
        val headersBuilder = NetworkHeaders.Builder()
        val responseHeaders = headers()
        for (i in 0 until responseHeaders.size()) {
            headersBuilder.add(responseHeaders.name(i), responseHeaders.value(i))
        }
        return NetworkResponse(
            code = code(),
            requestMillis = sentRequestAtMillis(),
            responseMillis = receivedResponseAtMillis(),
            headers = headersBuilder.build(),
            body = body()?.source()?.let(::NetworkResponseBody),
            delegate = this,
        )
    }
}
