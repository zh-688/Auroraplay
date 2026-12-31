package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * 低成本修复 B 组合同：详情缓存未来时间不再永不过期、缓存落盘唯一 tmp +
 * 原子替换（并发不互踩、失败不丢旧缓存、trim 只删孤儿 tmp）、
 * 首页快照最新一份损坏时回退次新。编解码本身在 SnapshotDetailCacheCodecTest。
 */
class LowCostFixesBTest {

    private val minute = 60_000L
    private val now = 1_800_000_000_000L
    private val maxAge = 24 * 60 * minute

    // ------------------------------------------------------------ isFresh

    @Test fun detailFreshnessWindowIsClosedOpen() {
        assertTrue(DetailDiskCache.isFresh(now, now, maxAge))
        assertTrue(DetailDiskCache.isFresh(now - maxAge + 1, now, maxAge))
        assertFalse(DetailDiskCache.isFresh(now - maxAge, now, maxAge)) // 正好等于时长算过期
        assertFalse(DetailDiskCache.isFresh(now - maxAge - 1, now, maxAge))
    }

    @Test fun detailFutureTimestampExpiresBeyondClockTolerance() {
        val tolerance = DetailDiskCache.FUTURE_TOLERANCE_MS
        // 容忍偏差内（NTP 校时/手动微调）照常新鲜，边界含在内
        assertTrue(DetailDiskCache.isFresh(now + 1, now, maxAge))
        assertTrue(DetailDiskCache.isFresh(now + tolerance, now, maxAge))
        // 超过容忍偏差一律过期：改前 now-at 为负，这份缓存永不过期
        assertFalse(DetailDiskCache.isFresh(now + tolerance + 1, now, maxAge))
        assertFalse(DetailDiskCache.isFresh(now + 365L * 24 * 60 * minute, now, maxAge))
    }

    @Test fun detailFreshnessRejectsMissingTimeAndUnsetMaxAge() {
        assertFalse(DetailDiskCache.isFresh(0L, now, maxAge))
        assertFalse(DetailDiskCache.isFresh(-1L, now, maxAge))
        assertFalse(DetailDiskCache.isFresh(now, now, 0L))
        assertFalse(DetailDiskCache.isFresh(now + minute, now, 0L)) // 未来时间也不能绕过 0 时长
    }

    // ------------------------------------------------------------ 原子写

    private fun withTempDir(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("low-cost-fixes-b").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun atomicWriteCreatesAndReplacesWithoutLeavingTmp() = withTempDir { dir ->
        val target = File(dir, "a.json")
        CacheFileIo.writeAtomically(target, "first")
        assertEquals("first", target.readText())
        CacheFileIo.writeAtomically(target, "second-longer-content")
        assertEquals("second-longer-content", target.readText())
        CacheFileIo.writeAtomically(target, "x") // 短内容覆盖长内容不留尾巴
        assertEquals("x", target.readText())
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test fun atomicWriteConcurrentSameTargetKeepsOneWholeContent() = withTempDir { dir ->
        val target = File(dir, "same.json")
        val contents = (1..8).map { "content-$it-" + "y".repeat(it * 100) }
        val threads = contents.map { text ->
            Thread { repeat(10) { CacheFileIo.writeAtomically(target, text) } }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join() }
        // 唯一 tmp 名：谁最后替换谁生效，目标是某一份完整内容，不是拼凑的半截
        assertTrue(target.readText() in contents)
        assertTrue(dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test fun failedMoveKeepsOldTargetIntact() = withTempDir { dir ->
        val target = File(dir, "keep.json").apply { writeText("old-good") }
        try {
            CacheFileIo.moveReplacing(File(dir, "missing.tmp"), target)
            fail("源 tmp 不存在应抛 IOException")
        } catch (expected: IOException) {
            // 不先删 target：替换失败旧缓存原样还在
        }
        assertEquals("old-good", target.readText())
    }

    @Test fun orphanTmpOnlyWhenOldEnough() {
        val hour = CacheFileIo.ORPHAN_TMP_AGE_MS
        assertFalse(CacheFileIo.isOrphanTmp("a.json.1.tmp", now, now)) // 刚写的，在途
        assertFalse(CacheFileIo.isOrphanTmp("a.json.1.tmp", now - hour, now)) // 正好 1 小时不算孤儿
        assertTrue(CacheFileIo.isOrphanTmp("a.json.1.tmp", now - hour - 1, now))
        assertFalse(CacheFileIo.isOrphanTmp("a.json.1.tmp", now + minute, now)) // 未来 mtime 不删
        assertFalse(CacheFileIo.isOrphanTmp("a.json", now - hour - 1, now)) // 正式文件不走这条
    }

    // ------------------------------------------------------------ 快照回退

    @Test fun latestCandidatesFilterAndSortNewestFirst() = withTempDir { dir ->
        fun file(name: String, modifiedAgoMs: Long) = File(dir, name).apply {
            writeText("{}")
            setLastModified(now - modifiedAgoMs)
        }
        val newest = file("api_new.json", 1 * minute)
        val middle = file("api_mid.json", 2 * minute)
        val oldest = file("api_old.json", 3 * minute)
        file("other_new.json", 0) // 别的接口
        file("api_writing.json.123.tmp", 0) // 写一半的 tmp 不是候选
        val candidates = HomeSnapshotStore.latestCandidates(dir.listFiles().orEmpty().toList(), "api_")
        assertEquals(listOf(newest, middle, oldest), candidates)
    }

    @Test fun firstReadableFallsBackPastBrokenNewest() = withTempDir { dir ->
        val broken = File(dir, "api_new.json")
        val good = File(dir, "api_old.json")
        val tried = ArrayList<File>()
        val result = HomeSnapshotStore.firstReadable(listOf(broken, good)) { file ->
            tried += file
            if (file == broken) null else "snapshot"
        }
        assertEquals("snapshot", result)
        assertEquals(listOf(broken, good), tried)
    }

    @Test fun firstReadableStopsAtFirstSuccessAndHandlesAllBroken() = withTempDir { dir ->
        val a = File(dir, "a.json")
        val b = File(dir, "b.json")
        var calls = 0
        assertEquals("ok", HomeSnapshotStore.firstReadable(listOf(a, b)) { calls++; "ok" })
        assertEquals(1, calls) // 最新一份能读就不碰次新的
        assertNull(HomeSnapshotStore.firstReadable(listOf(a, b)) { null })
        assertNull(HomeSnapshotStore.firstReadable(emptyList<File>()) { "never" })
    }
}
