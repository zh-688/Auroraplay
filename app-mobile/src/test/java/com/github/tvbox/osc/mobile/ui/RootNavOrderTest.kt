package com.github.tvbox.osc.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 底栏显示顺序与滑动方向合同（第 4 批从 MobileRoot 抽出，判定不变）。 */
class RootNavOrderTest {

    @Test fun unOrderedItemsKeepEntryOrderAfterOrderedOnes() {
        assertEquals(
            listOf("home", "settings", "history", "favorites"),
            navDisplayKeysOf(listOf("home", "settings", "history", "favorites"), emptyList()),
        )
        // 排过的按 order，没排过的按入口原顺序排在后面；重复 key 只留一份
        assertEquals(
            listOf("favorites", "home", "settings", "history"),
            navDisplayKeysOf(
                listOf("home", "settings", "history", "favorites", "home"),
                listOf("favorites", "home"),
            ),
        )
    }

    @Test fun forwardMeansTargetOnTheRight() {
        val keys = listOf("home", "history", "favorites", "settings")
        assertTrue(navForwardBetween(keys, "home", "settings"))
        assertTrue(navForwardBetween(keys, "history", "history"))
        assertFalse(navForwardBetween(keys, "settings", "home"))
        // 任一不在列里按前进（原内联判定）
        assertTrue(navForwardBetween(keys, "unknown", "home"))
        assertTrue(navForwardBetween(keys, "home", "unknown"))
    }
}
