package com.github.tvbox.osc.mobile.data

import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionException
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 等 core 站源请求的那一份 future 完成，suspend 直达，不再经 LiveData 观察者。
 *
 * 语义（与旧 awaitNext 对齐，逐条）：
 * - 同步完成（缓存命中、push 直连、spider 搜索同步返回）直接取值不挂起，
 *   不会像旧版那样要先注册观察者防丢回包；
 * - 协程取消/超时：连带 cancel future，core 侧已排队的 spider 任务随之
 *   取消，迟到结果完成不了已取消的 future，取消后不塞数据；
 * - 每请求一份 future，旧请求的结果盖不到新请求（调用方的
 *   requestId/token 守卫保留，管的是界面状态代次）；
 * - 结果为 null 是合法回包（分类/播放失败回 null），所以返回 T?。
 */
suspend fun <T> CompletableFuture<T>.awaitResult(): T? {
    currentCoroutineContext().ensureActive()
    if (isDone) {
        return try {
            get()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }
    return suspendCancellableCoroutine { cont ->
        whenComplete { value, error ->
            if (!cont.isActive) return@whenComplete
            if (error == null) {
                cont.resume(value)
            } else {
                cont.resumeWithException((error as? CompletionException)?.cause ?: error)
            }
        }
        cont.invokeOnCancellation { cancel(true) }
    }
}
