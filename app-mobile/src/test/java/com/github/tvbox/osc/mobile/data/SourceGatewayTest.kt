package com.github.tvbox.osc.mobile.data

import java.util.concurrent.CompletableFuture
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 站源前台网关合同（runRequest）：分类/列表/详情/播放/搜索共用同一套
 * 超时/取消/旧结果口径——超时回 null 且连带取消 future，迟到结果完成
 * 不了已取消的 future、盖不到下一次请求；协程取消同样连带且原样抛；
 * null 是合法回包，发起同步抛/future 异常完成一律转 null 走各页面
 * 失败态，不闪退。超时数值与迁移前逐项一致。
 */
class SourceGatewayTest {

    @Test fun timeoutsMatchPreGatewayValues() {
        assertEquals(30_000L, SourceGateway.CategoriesTimeoutMs)
        assertEquals(30_000L, SourceGateway.ListTimeoutMs)
        assertEquals(30_000L, SourceGateway.DetailTimeoutMs)
        assertEquals(30_000L, SourceGateway.PlayTimeoutMs)
        assertEquals(25_000L, SourceGateway.SearchTimeoutMs)
    }

    @Test fun completedValueAndNullAreBothLegalResults() = runBlocking {
        assertEquals(
            "数据",
            SourceGateway.runRequest(1_000, null) { CompletableFuture.completedFuture("数据") },
        )
        assertNull(
            SourceGateway.runRequest<String?>(1_000, Dispatchers.IO) {
                CompletableFuture.completedFuture(null)
            },
        )
    }

    @Test fun timeoutReturnsNullCancelsFutureAndNextRequestIsUnaffected() = runBlocking {
        val slow = CompletableFuture<String>()
        val result = SourceGateway.runRequest(50, null) { slow }
        assertNull(result)
        assertTrue("超时必须连带取消站源 future", slow.isCancelled)
        assertFalse("迟到结果完成不了已取消的 future", slow.complete("超时后才到的旧数据"))
        // 下一次请求一份新 future，旧结果盖不到它
        val next = CompletableFuture<String>()
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            SourceGateway.runRequest(1_000, null) { next }
        }
        next.complete("新数据")
        assertEquals("新数据", job.await())
    }

    @Test fun coroutineCancellationCancelsFutureAndRejectsLateResult() = runBlocking {
        val future = CompletableFuture<String>()
        // dispatcher=null 在调用线程发起，UNDISPATCHED 下确定已挂起等 future，
        // 取消连带关系不依赖 IO 线程调度时机
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            SourceGateway.runRequest(10_000, null) { future }
        }
        job.cancelAndJoin()
        assertTrue("取消协程必须连带取消站源 future", future.isCancelled)
        assertFalse(future.complete("迟到旧数据"))
        assertTrue(job.isCancelled)
    }

    @Test fun failureBecomesNullNotCrash() = runBlocking {
        // future 异常完成（已完成/挂起后异常）与发起同步抛都转 null
        val alreadyFailed = CompletableFuture<String>()
        alreadyFailed.completeExceptionally(IllegalStateException("源挂了"))
        assertNull(SourceGateway.runRequest(1_000, null) { alreadyFailed })
        val pending = CompletableFuture<String>()
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            SourceGateway.runRequest(1_000, null) { pending }
        }
        pending.completeExceptionally(IllegalArgumentException("参数坏了"))
        assertNull(job.await())
        assertNull(
            SourceGateway.runRequest<String>(1_000, Dispatchers.IO) {
                throw IllegalStateException("发起就抛")
            },
        )
    }

    @Test fun cancellationIsNotSwallowedAsNull() = runBlocking {
        val future = CompletableFuture<String>()
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            SourceGateway.runRequest(10_000, null) { future }
        }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertTrue(future.isCancelled)
    }

    @Test fun externalFutureCancellationReturnsNullNotCoroutineCancellation() = runBlocking {
        // cancelList/cancelHome 显式掐旧 future：调用方协程没被取消，
        // 应按失败回 null 走收尾，不能误抛 CancellationException。
        val future = CompletableFuture<String>()
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            SourceGateway.runRequest(10_000, null) { future }
        }
        future.cancel(true)
        assertNull(job.await())
        assertFalse(job.isCancelled)
    }

    @Test fun timeoutDuringBlockingStartStillCancelsFuture() = runBlocking {
        // 发起同步阻塞（type4 等 extend）期间超时：future 迟到登记后
        // 也要被掐，不能留后台请求继续跑。
        val future = CompletableFuture<String>()
        val result = SourceGateway.runRequest(50, Dispatchers.IO) {
            Thread.sleep(200)
            future
        }
        assertNull(result)
        assertTrue("阻塞发起后超时必须连带取消 future", future.isCancelled)
    }

    @Test fun startRunsOnGivenDispatcher() = runBlocking {
        val callerThread = Thread.currentThread().name
        var startThread = ""
        val result = SourceGateway.runRequest(1_000, Dispatchers.IO) {
            startThread = Thread.currentThread().name
            CompletableFuture.completedFuture("ok")
        }
        assertEquals("ok", result)
        assertTrue("发起请求应在给定 dispatcher 上", startThread != callerThread)
    }
}
