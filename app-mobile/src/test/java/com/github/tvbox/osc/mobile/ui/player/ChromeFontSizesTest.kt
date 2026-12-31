package com.github.tvbox.osc.mobile.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeFontSizesTest {

    @Test
    fun defaultMatchesLegacyFixedSize() {
        assertEquals(13, ChromeFontSizes.DEFAULT_SP)
        assertEquals(13, ChromeFontSizes.effective(13, null))
    }

    @Test
    fun overrideWinsOverUnified() {
        assertEquals(16, ChromeFontSizes.effective(13, 16))
        assertEquals(11, ChromeFontSizes.effective(18, 11))
    }

    @Test
    fun clampBounds() {
        assertEquals(9, ChromeFontSizes.clamp(1))
        assertEquals(20, ChromeFontSizes.clamp(99))
        assertEquals(20, ChromeFontSizes.effective(99, null))
        assertEquals(9, ChromeFontSizes.effective(13, 1))
    }

    @Test
    fun parseSkipsBadEntriesAndClamps() {
        val parsed = ChromeFontSizes.parse("url=16, speed=11,bad,parse=x,=14,engine=99")
        assertEquals(mapOf("url" to 16, "speed" to 11, "engine" to 20), parsed)
    }

    @Test
    fun parseEmptyIsEmpty() {
        assertTrue(ChromeFontSizes.parse("").isEmpty())
    }

    @Test
    fun serializeRoundTripsSorted() {
        val raw = ChromeFontSizes.serialize(mapOf("speed" to 11, "url" to 16))
        assertEquals("speed=11,url=16", raw)
        assertEquals(mapOf("speed" to 11, "url" to 16), ChromeFontSizes.parse(raw))
    }

    @Test
    fun titleDefaultMatchesLegacyFixedSizes() {
        assertEquals(16, ChromeFontSizes.TITLE_DEFAULT_SP)
        assertEquals(14.5f, ChromeFontSizes.detailTitleSp(16), 0.001f)
        assertEquals(20f, ChromeFontSizes.titleLineHeightSp(16f), 0.001f)
    }

    @Test
    fun titleClampAndDetailScale() {
        assertEquals(12, ChromeFontSizes.clampTitle(1))
        assertEquals(24, ChromeFontSizes.clampTitle(99))
        assertEquals(21.75f, ChromeFontSizes.detailTitleSp(24), 0.001f)
        assertEquals(14.5f, ChromeFontSizes.detailTitleSp(99) * 16f / 24f, 0.001f)
    }

    @Test
    fun serializeKeepsOverrideEqualToUnified() {
        // 单独设过就一直算数：与统一相同也保留，之后改统一它不跟
        assertEquals("url=13", ChromeFontSizes.serialize(mapOf("url" to 13)))
    }
}
