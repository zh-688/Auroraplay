package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页快照时间合同：不联网窗口（quiet，默认 30 分钟）内零流量、到自动换新
 * （keep，默认 24 小时）前留着后台静默换新、超过静默换屏、过期（expire）
 * 不再秒开。窗口左闭右开，正好等于时长算够旧；未来时间戳不算够新。
 */
class HomeSnapshotPolicyTest {

    private val minute = 60_000L
    private val quiet = 30 * minute
    private val keep = 24 * 60 * minute
    private val now = 1_800_000_000_000L

    @Test fun windowIsClosedOpenAndFutureIsNeverFresh() {
        assertTrue(HomeSnapshotPolicy.withinWindow(0, quiet))
        assertTrue(HomeSnapshotPolicy.withinWindow(quiet - 1, quiet))
        assertFalse(HomeSnapshotPolicy.withinWindow(quiet, quiet)) // 正好够旧
        assertFalse(HomeSnapshotPolicy.withinWindow(-1, quiet)) // 时间戳在未来
        assertFalse(HomeSnapshotPolicy.withinWindow(0, 0)) // quiet=0 不设零流量窗口
    }

    @Test fun seedingUsesSortsValidatedTimeAndTheStricterWindow() {
        fun seed(savedAt: Long, sortsAt: Long, q: Long = quiet, k: Long = keep) =
            HomeSnapshotPolicy.canSeedByAge(savedAt, sortsAt, now, q, k)

        assertTrue(seed(now - minute, now - minute))
        // 分类页换新续了 savedAt、但分类确认时间已过期：不许播种续命
        assertFalse(seed(now - minute, now - quiet))
        assertFalse(seed(now - minute, now - quiet - 1))
        assertTrue(seed(now - keep, now - quiet + 1))
        // 两个时长取更严：keep 调得比 quiet 还短时按 keep
        assertFalse(seed(now, now - 10 * minute, q = quiet, k = 10 * minute))
        assertTrue(seed(now, now - 10 * minute + 1, q = quiet, k = 10 * minute))
        // quiet=0 关掉不联网窗口：再新也联网确认
        assertFalse(seed(now, now, q = 0))
        // 没记过时间（老快照/没铺快照）不播种；未来时间戳不播种
        assertFalse(seed(0, now))
        assertFalse(seed(now, 0))
        assertFalse(seed(now, now + minute))
    }

    @Test fun recommendSeedingUsesRecommendTimeAndKeepWindow() {
        fun seed(rat: Long) = HomeSnapshotPolicy.canSeedRecommend(rat, now, keep)
        assertTrue(seed(now - minute))
        assertTrue(seed(now - keep + 1))
        // 超过自动换新时长（正好等于也算超）不播种，强制联网重拉推荐
        assertFalse(seed(now - keep))
        assertFalse(seed(now - keep - 1))
        // 老快照没记 recommendAt、未来时间戳：不播种
        assertFalse(seed(0))
        assertFalse(seed(now + minute))
    }

    @Test fun validatedAtOnlyAdvancesOnRealNetwork() {
        val previous = now - 2 * quiet
        // 播种来的不续，保持原确认时间
        assertEquals(previous, HomeSnapshotPolicy.validatedAtAfterHome(true, now, now, previous))
        // 命中进程内排序缓存记缓存当初联网时刻：旧缓存不续、窗口内反复命中也不往后推
        assertEquals(previous, HomeSnapshotPolicy.validatedAtAfterHome(false, previous, now, previous))
        assertEquals(now - minute, HomeSnapshotPolicy.validatedAtAfterHome(false, now - minute, now, previous))
        // 真联网（无缓存时刻）记现在
        assertEquals(now, HomeSnapshotPolicy.validatedAtAfterHome(false, 0, now, previous))
    }

    @Test fun entryModeKeepsRevalidatesOrLoadsFresh() {
        fun mode(
            fromSnapshot: Boolean = true, hasContent: Boolean = true, folderOpen: Boolean = false,
            categoryExists: Boolean = true, age: Long = minute, k: Long = keep,
        ) = HomeSnapshotPolicy.entryMode(fromSnapshot, hasContent, folderOpen, categoryExists, age, k)

        assertEquals(HomeEntryMode.Fresh, mode(fromSnapshot = false))
        assertEquals(HomeEntryMode.Fresh, mode(fromSnapshot = false, age = 0))
        // keep 窗口内原样留着（不联网/静默换新都在这一档，区别只在要不要后台拉）
        assertEquals(HomeEntryMode.KeepSnapshot, mode(age = 0))
        assertEquals(HomeEntryMode.KeepSnapshot, mode(age = quiet)) // 过 quiet 仍留着，只后台换新
        assertEquals(HomeEntryMode.KeepSnapshot, mode(age = keep - 1))
        // 超过 keep、分类没了、屏幕没内容、在文件夹里、时间戳在未来：静默再验证
        assertEquals(HomeEntryMode.RevalidateSnapshot, mode(age = keep))
        assertEquals(HomeEntryMode.RevalidateSnapshot, mode(categoryExists = false))
        assertEquals(HomeEntryMode.RevalidateSnapshot, mode(hasContent = false))
        assertEquals(HomeEntryMode.RevalidateSnapshot, mode(folderOpen = true))
        assertEquals(HomeEntryMode.RevalidateSnapshot, mode(age = -1))
    }

    @Test fun quietRefreshOnlyAfterQuietWindow() {
        assertFalse(HomeSnapshotPolicy.shouldRefreshQuietly(0, quiet))
        assertFalse(HomeSnapshotPolicy.shouldRefreshQuietly(quiet - 1, quiet))
        assertTrue(HomeSnapshotPolicy.shouldRefreshQuietly(quiet, quiet))
        assertTrue(HomeSnapshotPolicy.shouldRefreshQuietly(keep, quiet))
        // quiet=0：留着快照就后台换新（零流量窗口已关）
        assertTrue(HomeSnapshotPolicy.shouldRefreshQuietly(0, 0))
    }

    @Test fun expiryIsStrictlyOlderThanExpireWindow() {
        val expire = 30L * 24 * 60 * minute
        assertFalse(HomeSnapshotPolicy.isExpired(now, now, expire))
        assertFalse(HomeSnapshotPolicy.isExpired(now, now - expire, expire)) // 正好等于不算过期
        assertTrue(HomeSnapshotPolicy.isExpired(now, now - expire - 1, expire))
        assertFalse(HomeSnapshotPolicy.isExpired(now, now + minute, expire)) // 未来文件不删
    }
}
