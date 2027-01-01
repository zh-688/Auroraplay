package com.github.tvbox.osc.mobile.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 边距拆分迁移合同（第 4 批）：旧单值中心距离播种上/下中心与参数上边距，
 * 拆分当下几何不变；越界旧值夹回新范围。
 */
class ChromeMarginsTest {

    @Test fun legacyCenterSeedsBothCentersUnchanged() {
        assertEquals(20, ChromeMargins.seedCenterDp(20))
        assertEquals(12, ChromeMargins.seedCenterDp(12))
        assertEquals(36, ChromeMargins.seedCenterDp(36))
        assertEquals(12, ChromeMargins.seedCenterDp(0))
        assertEquals(36, ChromeMargins.seedCenterDp(99))
    }

    @Test fun legacyCenterSeedsParamsTopAtOldAnchor() {
        // 旧锚点 = 旧中心 + 34：默认中心 20 → 54，旧排版中心 23 → 57
        assertEquals(54, ChromeMargins.seedParamsTopMarginDp(20))
        assertEquals(57, ChromeMargins.seedParamsTopMarginDp(23))
        assertEquals(46, ChromeMargins.seedParamsTopMarginDp(12))
        assertEquals(70, ChromeMargins.seedParamsTopMarginDp(36))
        // 越界旧值先夹中心到 12..36，再加 34，参数锚点随中心一起夹回
        assertEquals(46, ChromeMargins.seedParamsTopMarginDp(0))
        assertEquals(70, ChromeMargins.seedParamsTopMarginDp(99))
    }

    @Test fun topCenterSeedsTitleTopAtOldPosition() {
        // 旧排版标题顶约在上中心上方 10dp：默认中心 20 → 10，拆分当下标题不动
        assertEquals(10, ChromeMargins.seedTitleTopMarginDp(20))
        assertEquals(2, ChromeMargins.seedTitleTopMarginDp(12))
        assertEquals(26, ChromeMargins.seedTitleTopMarginDp(36))
        assertEquals(2, ChromeMargins.seedTitleTopMarginDp(0))
        assertEquals(26, ChromeMargins.seedTitleTopMarginDp(99))
    }

    @Test fun titleTopOffsetCancelsTopCenterMovement() {
        // 标题上边距定住时，上中心怎么变，补偿位移反向抵消，标题顶不变
        assertEquals(0, ChromeMargins.titleTopOffsetDp(10, 20))
        assertEquals(-10, ChromeMargins.titleTopOffsetDp(10, 30))
        assertEquals(8, ChromeMargins.titleTopOffsetDp(10, 12))
        // 只改标题上边距：位移差多少标题就挪多少
        assertEquals(10, ChromeMargins.titleTopOffsetDp(20, 20))
        assertEquals(-10, ChromeMargins.titleTopOffsetDp(0, 20))
    }

    @Test fun defaultsMatchRegistrySeedValues() {
        assertEquals(20, ChromeMargins.CENTER_DEFAULT_DP)
        assertEquals(54, ChromeMargins.PARAMS_TOP_DEFAULT_DP)
        assertEquals(10, ChromeMargins.TITLE_TOP_DEFAULT_DP)
        assertEquals(
            ChromeMargins.TITLE_TOP_DEFAULT_DP,
            ChromeMargins.seedTitleTopMarginDp(ChromeMargins.CENTER_DEFAULT_DP),
        )
        assertEquals(
            ChromeMargins.PARAMS_TOP_DEFAULT_DP,
            ChromeMargins.seedParamsTopMarginDp(ChromeMargins.CENTER_DEFAULT_DP),
        )
    }
}
