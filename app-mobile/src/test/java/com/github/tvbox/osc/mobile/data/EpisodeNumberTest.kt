package com.github.tvbox.osc.mobile.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** 集号识别合同：技术数字不当集号，季号与集号分开，坏自定义规则不拖垮预制规则。 */
class EpisodeNumberTest {

    @Before fun enablePresetsOnly() {
        setField(EpisodeNumber, "matchEnabledCache", true)
        setField(EpisodeRules, "orderedCache", EpisodeRules.presets)
    }

    @After fun clearCaches() {
        setField(EpisodeNumber, "matchEnabledCache", null)
        setField(EpisodeRules, "orderedCache", null)
    }

    private fun setField(target: Any, name: String, value: Any?) {
        target.javaClass.getDeclaredField(name).apply {
            isAccessible = true
            set(target, value)
        }
    }

    @Test fun seasonAndEpisodeAreParsedSeparately() {
        assertEquals(5, EpisodeNumber.parse("S02E05 1080p"))
        assertEquals(2, EpisodeNumber.season("S02E05 1080p"))
        assertEquals(5, EpisodeNumber.parse("第3季 第5集"))
        assertEquals(3, EpisodeNumber.season("第3季 第5集"))
        assertEquals(12, EpisodeNumber.parse("第十二集"))
        assertEquals(2, EpisodeNumber.season("第二季"))
    }

    @Test fun technicalNumbersAreNotEpisodeNumbers() {
        assertEquals(7, EpisodeNumber.parse("[2024] 剧名 07 4K H.265"))
        assertNull(EpisodeNumber.parse("2024 1080p"))
        assertNull(EpisodeNumber.parse("5.13GB"))
        assertEquals(5, EpisodeNumber.parse("05.mp4"))
        assertEquals(1, EpisodeNumber.parse("01-12"))
    }

    @Test fun bracketedEpisodeAndBracketNoiseAreDistinguished() {
        assertEquals(7, EpisodeNumber.parse("【07】标题"))
        assertEquals(7, EpisodeNumber.parse("[07] 标题"))
        assertEquals(3, EpisodeNumber.parse("[1080p] 第3集"))
        assertNull(EpisodeNumber.season("ABC-123"))
    }

    @Test fun customRulePreviewHandlesGroupsChineseAndBrokenRegex() {
        assertEquals(9, EpisodeNumber.test(EpisodeRule("x", "x", """Part\s*(\d+)"""), "Part 9"))
        assertEquals(12, EpisodeNumber.test(EpisodeRule("x", "x", """第([一二三四五六七八九十]+)回"""), "第十二回"))
        assertEquals(8, EpisodeNumber.test(EpisodeRule("x", "x", """\d+""", group = 0), "第8集"))
        assertNull(EpisodeNumber.test(EpisodeRule("x", "x", "["), "第8集"))
        assertNull(EpisodeNumber.test(EpisodeRule("x", "x", """(\d+)""", group = 3), "第8集"))
    }

    @Test fun labelFallsBackToSourceNameThenIndex() {
        assertEquals("第5集", EpisodeNumber.label("EP05", 0))
        assertEquals("正片", EpisodeNumber.label("正片", 0))
        assertEquals("第3集", EpisodeNumber.label(" ", 2))
        assertNull(EpisodeNumber.parse(null))
        assertNull(EpisodeNumber.parse(" "))
    }
}
