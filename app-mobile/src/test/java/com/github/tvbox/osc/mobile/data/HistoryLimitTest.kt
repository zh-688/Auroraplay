package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test fun smallestLimitAndDegenerateCounts() {
        // 上限 1：只留最新一条，其余全淘汰；条数异常为负也不删
        assertEquals(0, HistoryHelper.historyTrimCount(1, 1))
        assertEquals(99, HistoryHelper.historyTrimCount(100, 1))
        assertEquals(0, HistoryHelper.historyTrimCount(-5, 100))
        assertEquals(Int.MAX_VALUE, HistoryHelper.normalizeHistoryLimit(Int.MAX_VALUE))
    }

    @Test fun historyLimitSettingDefaultsUnlimitedAndClamps() {
        // 新键默认 0=不限（升级不删现有历史），范围 0..100000；
        // 旧档位键 history_num 只为旧备份兼容保留登记，两键不能串
        assertEquals(0, Settings.HISTORY_LIMIT.defaultValue)
        assertEquals(Setting.Group.LIBRARY, Settings.HISTORY_LIMIT.group)
        assertEquals(0, Settings.HISTORY_LIMIT.clamp(-1))
        assertEquals(100_000, Settings.HISTORY_LIMIT.clamp(100_001))
        assertTrue(Settings.HISTORY_LIMIT.key != Settings.HISTORY_NUM.key)
        assertTrue(Settings.HISTORY_LIMIT in Settings.all())
        assertTrue(Settings.HISTORY_NUM in Settings.all())
    }
}
