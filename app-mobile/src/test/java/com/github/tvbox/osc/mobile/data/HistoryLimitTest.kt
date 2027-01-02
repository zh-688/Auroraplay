package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.util.HistoryHelper
import org.junit.Assert.assertEquals
import org.junit.Test

/** 历史上限淘汰纯逻辑：0/负数=不限，超限只删超出部分。 */
class HistoryLimitTest {

    @Test fun unlimitedNeverTrims() {
        assertEquals(0, HistoryHelper.historyTrimCount(10_000, 0))
        assertEquals(0, HistoryHelper.historyTrimCount(10_000, -5))
    }

    @Test fun withinLimitKeepsAll() {
        assertEquals(0, HistoryHelper.historyTrimCount(0, 100))
        assertEquals(0, HistoryHelper.historyTrimCount(100, 100))
    }

    @Test fun overLimitTrimsOnlyExcess() {
        assertEquals(1, HistoryHelper.historyTrimCount(101, 100))
        assertEquals(700, HistoryHelper.historyTrimCount(1000, 300))
    }

    @Test fun normalizeClampsNegativeToUnlimited() {
        assertEquals(0, HistoryHelper.normalizeHistoryLimit(-1))
        assertEquals(0, HistoryHelper.normalizeHistoryLimit(0))
        assertEquals(500, HistoryHelper.normalizeHistoryLimit(500))
    }
}
