package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 每部观看账本淘汰纯逻辑：超上限淘汰最久没看的。
 * 接口总时长是独立累计键、不由分项求和，淘汰不扣总数（WatchTimeStore 侧保证，
 * 这里只验挑谁淘汰）。
 */
class WatchTimeEvictionTest {

    @Test fun atOrUnderCapEvictsNothing() {
        val perVod = mapOf("a" to 1_000L, "b" to 2_000L)
        val at = mapOf("a" to 100L, "b" to 200L)
        assertEquals(emptyList<String>(), watchTimeEvictions(perVod, at, cap = 2))
        assertEquals(emptyList<String>(), watchTimeEvictions(perVod, at, cap = 10))
        assertEquals(emptyList<String>(), watchTimeEvictions(emptyMap(), emptyMap(), cap = 1))
    }

    @Test fun evictsOldestWatchedFirst() {
        val perVod = mapOf("new" to 60_000L, "mid" to 60_000L, "old" to 60_000L)
        val at = mapOf("new" to 300L, "mid" to 200L, "old" to 100L)
        assertEquals(listOf("old"), watchTimeEvictions(perVod, at, cap = 2))
        assertEquals(listOf("old", "mid"), watchTimeEvictions(perVod, at, cap = 1))
    }

    @Test fun legacyEntriesWithoutTimestampAreOldestAndSmallestGoesFirst() {
        // 旧版本账没有最后观看时间：按最旧算，先于任何有时间的账淘汰；
        // 同为旧账时时长小的先走（试看几分钟的先于追完的整部）
        val perVod = mapOf("legacyBig" to 3_600_000L, "legacySmall" to 60_000L, "recent" to 60_000L)
        val at = mapOf("recent" to 100L)
        assertEquals(
            listOf("legacySmall", "legacyBig"),
            watchTimeEvictions(perVod, at, cap = 1),
        )
    }

    @Test fun tiesBreakByDurationThenKeyDeterministically() {
        val perVod = mapOf("b" to 5_000L, "a" to 5_000L, "c" to 1_000L)
        val at = mapOf("a" to 100L, "b" to 100L, "c" to 100L)
        assertEquals(listOf("c", "a"), watchTimeEvictions(perVod, at, cap = 1))
    }

    @Test fun protectedKeyIsNeverEvicted() {
        // 正在看的这部哪怕最旧、时长最小也不淘汰，名额从其他账里出
        val perVod = mapOf("watching" to 1_000L, "x" to 9_000L, "y" to 9_000L)
        val at = mapOf("watching" to 100L, "x" to 200L, "y" to 300L)
        assertEquals(
            listOf("x"),
            watchTimeEvictions(perVod, at, cap = 2, protectedKey = "watching"),
        )
        assertEquals(
            listOf("x", "y"),
            watchTimeEvictions(perVod, at, cap = 1, protectedKey = "watching"),
        )
    }

    @Test fun capIsCoercedToAtLeastOne() {
        val perVod = mapOf("a" to 1_000L, "b" to 2_000L)
        val at = mapOf("a" to 100L, "b" to 200L)
        // cap 传 0/负数也不清空账本：至少留最新的一条
        assertEquals(listOf("a"), watchTimeEvictions(perVod, at, cap = 0))
        assertEquals(listOf("a"), watchTimeEvictions(perVod, at, cap = -5))
    }

    @Test fun largeLedgerKeepsNewestCapEntries() {
        val perVod = (1..1_500).associate { "vod$it" to it * 1_000L }
        val at = (1..1_500).associate { "vod$it" to it.toLong() }
        val evicted = watchTimeEvictions(perVod, at, cap = 1_000)
        assertEquals(500, evicted.size)
        assertTrue("vod1500" !in evicted)
        assertTrue("vod501" !in evicted)
        assertTrue("vod500" in evicted)
    }
}
