package com.github.tvbox.osc.mobile.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import okhttp3.Call
import okhttp3.Response
import java.io.IOException

/**
 * 同步 OkHttp 调用的可取消版：协程取消时立即 cancel 掉 Call（释放连接/槽位），
 * 不等读超时。调用方仍放 IO 线程；[block] 里读响应体期间取消同样生效。
 * 取消以 [CancellationException] 抛出，调用方不要再用 runCatching 吞掉它。
 */
internal suspend fun <T> Call.executeCancellable(block: (Response) -> T): T {
    val context = currentCoroutineContext()
    if (!context.isActive) {
        cancel()
        throw CancellationException("call cancelled before execute")
    }
    val handle = context[Job]?.invokeOnCompletion { cause ->
        if (cause is CancellationException) cancel()
    }
    try {
        return execute().use(block)
    } catch (e: IOException) {
        // Call.cancel() 让阻塞中的 execute/读体抛 IOException("Canceled")，
        // 协程已取消时转成 CancellationException，别被上层当普通失败处理
        if (!context.isActive) throw CancellationException(e.message)
        throw e
    } finally {
        handle?.dispose()
    }
}
