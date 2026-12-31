package com.github.tvbox.osc.mobile.data.playback

import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SuperParseGateTest {

    private class CountingBackend(
        private val parsers: List<MobilePlayResolver.Parser>,
    ) : MobilePlayResolver.Backend {
        val activeSniff = AtomicInteger()
        val maxSniff = AtomicInteger()
        val activeJson = AtomicInteger()
        val maxJson = AtomicInteger()
        val challengeAllowed = AtomicInteger()

        override fun configuration() = MobilePlayResolver.Configuration(
            parsers = parsers,
            defaultParser = MobilePlayResolver.Parser(type = 4),
        )

        override fun proxyUrl(url: String): String = url

        override suspend fun sniff(
            url: String,
            headers: Map<String, String>,
            timeoutMs: Long,
            sourceKey: String,
            click: String,
        ): MobilePlayResolver.Result =
            sniff(url, headers, timeoutMs, sourceKey, click, allowInteractiveChallenge = true)

        override suspend fun sniff(
            url: String,
            headers: Map<String, String>,
            timeoutMs: Long,
            sourceKey: String,
            click: String,
            allowInteractiveChallenge: Boolean,
        ): MobilePlayResolver.Result {
            if (allowInteractiveChallenge) challengeAllowed.incrementAndGet()
            track(activeSniff, maxSniff)
            try {
                delay(80)
                throw IOException("sniff failed")
            } finally {
                activeSniff.decrementAndGet()
            }
        }

        override suspend fun json(url: String, headers: Map<String, String>): JSONObject {
            track(activeJson, maxJson)
            try {
                delay(80)
                throw IOException("json failed")
            } finally {
                activeJson.decrementAndGet()
            }
        }

        override suspend fun extension(
            parser: MobilePlayResolver.Parser,
            parsers: List<MobilePlayResolver.Parser>,
            flag: String,
            url: String,
        ): JSONObject? = null

        private fun track(active: AtomicInteger, max: AtomicInteger) {
            val now = active.incrementAndGet()
            max.accumulateAndGet(now) { a, b -> maxOf(a, b) }
        }
    }

    @Test fun superParseCapsConcurrentWebAndJsonAndSingleChallenge() = runBlocking {
        val parsers = buildList {
            repeat(6) { add(MobilePlayResolver.Parser("web$it", "https://web$it.example/?url=", 0)) }
            repeat(8) { add(MobilePlayResolver.Parser("json$it", "https://json$it.example/?url=", 1)) }
        }
        val backend = CountingBackend(parsers)
        try {
            MobilePlayResolver.resolve(
                JSONObject("""{"jx":1,"url":"https://video.example/watch"}"""),
                "site", "", "https://video.example/watch", emptyMap(), 5_000, backend,
            )
            fail("全部失败应抛错")
        } catch (expected: IOException) {
            // 全部候选失败，断言闸门上限。
        }
        assertTrue("网页活跃 ${backend.maxSniff.get()} 超过 2", backend.maxSniff.get() <= 2)
        assertTrue("JSON 活跃 ${backend.maxJson.get()} 超过 4", backend.maxJson.get() <= 4)
        assertEquals("验证弹窗资格只给一个嗅探", 1, backend.challengeAllowed.get())
    }

    @Test fun parseGateTracksMaxActive() = runBlocking {
        val gate = MobilePlayResolver.ParseGate(webPermits = 2, jsonPermits = 1)
        val jobs = List(5) {
            async {
                gate.web { delay(50) }
            }
        }
        jobs.forEach { it.await() }
        assertTrue(gate.maxActiveWeb.get() <= 2)
        assertEquals(2, gate.maxActiveWeb.get())
    }
}
