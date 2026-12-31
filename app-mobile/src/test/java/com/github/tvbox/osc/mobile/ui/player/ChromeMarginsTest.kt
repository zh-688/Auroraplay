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

    @Test fun defaultsMatchRegistrySeedValues() {
        assertEquals(20, ChromeMargins.CENTER_DEFAULT_DP)
        assertEquals(54, ChromeMargins.PARAMS_TOP_DEFAULT_DP)
        assertEquals(
            ChromeMargins.PARAMS_TOP_DEFAULT_DP,
            ChromeMargins.seedParamsTopMarginDp(ChromeMargins.CENTER_DEFAULT_DP),
        )
    }
}
