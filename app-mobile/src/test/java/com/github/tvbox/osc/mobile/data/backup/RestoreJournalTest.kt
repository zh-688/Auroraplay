package com.github.tvbox.osc.mobile.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 恢复 journal 纯逻辑合同：启动判定（无 journal/暂存残留/重跑/隔离）、
 * meta 类别解析、后台写入闸门计数。IO 与整轮重跑在 androidTest 覆盖。
 */
class RestoreJournalTest {

    private fun decide(
        meta: Boolean, payload: Boolean, intact: Boolean = true,
        categoriesValid: Boolean = true, attempts: Int = 0,
    ) = RestoreJournalRules.decide(meta, payload, intact, categoriesValid, attempts)

    @Test fun noJournalMeansNothingToDo() {
        assertEquals(RestoreJournalDecision.NONE, decide(meta = false, payload = false))
    }

    @Test fun payloadWithoutMetaIsStagingResidueAndDiscarded() {
        // meta 最后落盘作提交标记：没 meta 说明还没开始改数据，丢弃不重跑。
        assertEquals(RestoreJournalDecision.DISCARD_STAGING, decide(meta = false, payload = true))
    }

    @Test fun committedJournalReruns() {
        assertEquals(RestoreJournalDecision.RERUN, decide(meta = true, payload = true))
        assertEquals(
            RestoreJournalDecision.RERUN,
            decide(meta = true, payload = true, attempts = RestoreJournalRules.MAX_ATTEMPTS - 1),
        )
    }

    @Test fun brokenJournalIsQuarantinedNotRetriedForever() {
        assertEquals(RestoreJournalDecision.QUARANTINE, decide(meta = true, payload = false))
        assertEquals(
            RestoreJournalDecision.QUARANTINE,
            decide(meta = true, payload = true, intact = false),
        )
        assertEquals(
            RestoreJournalDecision.QUARANTINE,
            decide(meta = true, payload = true, categoriesValid = false),
        )
        assertEquals(
            RestoreJournalDecision.QUARANTINE,
            decide(meta = true, payload = true, attempts = RestoreJournalRules.MAX_ATTEMPTS),
        )
        assertEquals(
            RestoreJournalDecision.QUARANTINE,
            decide(meta = true, payload = true, attempts = RestoreJournalRules.MAX_ATTEMPTS + 5),
        )
    }

    @Test fun parseCategoriesAcceptsKnownIdsAndDedupes() {
        assertEquals(
            setOf(BackupCategory.SETTINGS, BackupCategory.LIBRARY),
            RestoreJournalRules.parseCategories(listOf("settings", "library", "settings")),
        )
        assertEquals(
            BackupCategory.ALL,
            RestoreJournalRules.parseCategories(BackupCategory.entries.map { it.id }),
        )
    }

    @Test fun parseCategoriesRejectsEmptyAndUnknown() {
        assertNull(RestoreJournalRules.parseCategories(null))
        assertNull(RestoreJournalRules.parseCategories(emptyList()))
        assertNull(RestoreJournalRules.parseCategories(listOf("settings", "nope")))
    }

    @Test fun gateBlocksWritesWhileHeldAndReopensAfterRelease() {
        val gate = RestoreGateState()
        assertTrue(gate.allowsBackgroundWrite())
        gate.acquire()
        assertFalse(gate.allowsBackgroundWrite())
        gate.release()
        assertTrue(gate.allowsBackgroundWrite())
    }

    @Test fun gateNestsStartupHoldAndRestoreBody() {
        val gate = RestoreGateState()
        gate.acquire() // 启动预关
        gate.acquire() // 恢复本体
        gate.release() // 恢复本体结束，启动预关还在
        assertFalse(gate.allowsBackgroundWrite())
        gate.release()
        assertTrue(gate.allowsBackgroundWrite())
    }

    @Test fun gateReleaseBelowZeroDoesNotGoNegative() {
        val gate = RestoreGateState()
        gate.release()
        gate.acquire()
        assertFalse(gate.allowsBackgroundWrite())
        gate.release()
        assertTrue(gate.allowsBackgroundWrite())
    }

    @Test fun latchedGateNeverReopens() {
        // 恢复完成等进程重启的窗口期：release 也不开闸，旧进度盖不回来。
        val gate = RestoreGateState()
        gate.acquire()
        gate.latchClosed()
        gate.release()
        assertTrue(gate.isClosed)
        assertFalse(gate.allowsBackgroundWrite())
    }
}
