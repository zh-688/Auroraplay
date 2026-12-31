package com.github.tvbox.osc.mobile.data

import java.util.concurrent.CancellationException
import java.util.concurrent.CompletableFuture
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 站源请求取消/超时合同（awaitResult）：每请求一份 future，协程取消或超时
 * 连带取消 future，迟到结果完成不了已取消的 future、盖不到新请求；
 * null 是合法回包（分类/播放失败），异常解包到真实原因。
 */
class SourceFutureExtTest {

    @Test fun completedValueAndNullAreBothLegalResults() = runBlocking {
        assertEquals("数据", CompletableFuture.completedFuture("数据").awaitResult())
        assertNull(CompletableFuture.completedFuture<String?>(null).awaitResult())
        val pending = CompletableFuture<String?>()
        val job = async(start = CoroutineStart.UNDISPATCHED) { pending.awaitResult() }
        pending.complete(null)
        assertNull(job.await())
    }

    @Test fun failureUnwrapsToTheRealCause() = runBlocking { supervisorScope {
        val alreadyFailed = CompletableFuture<String>()
        alreadyFailed.completeExceptionally(IllegalStateException("源挂了"))
        try {
            alreadyFailed.awaitResult()
            fail("失败的 future 不该返回结果")
        } catch (expected: IllegalStateException) {
            assertEquals("源挂了", expected.message)
        }
        val pending = CompletableFuture<String>()
        val job = async(start = CoroutineStart.UNDISPATCHED) { pending.awaitResult() }
        pending.completeExceptionally(IllegalArgumentException("参数坏了"))
        try {
            job.await()
            fail("失败的 future 不该返回结果")
        } catch (expected: IllegalArgumentException) {
            assertEquals("参数坏了", expected.message)
        }
    } }

    @Test fun coroutineCancellationCancelsFutureAndRejectsLateResult() = runBlocking {
        val future = CompletableFuture<String>()
        val job = async(start = CoroutineStart.UNDISPATCHED) { future.awaitResult() }
        job.cancelAndJoin()
        assertTrue("取消协程必须连带取消站源 future", future.isCancelled)
        assertFalse("迟到结果完成不了已取消的 future", future.complete("迟到旧数据"))
        assertTrue(job.isCancelled)
    }

    @Test fun timeoutReturnsNullCancelsFutureAndNextRequestIsUnaffected() = runBlocking {
        val slow = CompletableFuture<String>()
        // 调用方统一 withTimeoutOrNull 包 awaitResult：超时回 null 走失败/留快照分支
        val result = withTimeoutOrNull(50) { slow.awaitResult() }
        assertNull(result)
        assertTrue("超时必须连带取消站源 future", slow.isCancelled)
        assertFalse(slow.complete("超时后才到的旧数据"))
        // 新请求一份新 future，旧结果盖不到它
        val next = CompletableFuture<String>()
        val job = async(start = CoroutineStart.UNDISPATCHED) { next.awaitResult() }
        next.complete("新数据")
        assertEquals("新数据", job.await())
    }

    @Test fun cancellingOneRequestDoesNotCancelAnother() = runBlocking {
        val first = CompletableFuture<String>()
        val second = CompletableFuture<String>()
        val firstJob = async(start = CoroutineStart.UNDISPATCHED) { first.awaitResult() }
        val secondJob = async(start = CoroutineStart.UNDISPATCHED) { second.awaitResult() }
        firstJob.cancelAndJoin()
        assertTrue(first.isCancelled)
        assertFalse(second.isCancelled)
        second.complete("第二份")
        assertEquals("第二份", secondJob.await())
    }

    @Test fun alreadyCancelledFutureThrowsCancellation() = runBlocking {
        val future = CompletableFuture<String>()
        future.cancel(true)
        try {
            future.awaitResult()
            fail("已取消的 future 不该返回结果")
        } catch (expected: CancellationException) {
            // 取消原样抛，不伪装成空结果
        }
    }
}
