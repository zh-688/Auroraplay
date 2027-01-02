package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchSimilarityTest {

    private fun item(name: String) = VodItem(
        id = name, name = name, pic = "", note = "", year = 0,
        type = "", area = "", sourceKey = "s", tag = "",
    )

    @Test fun zeroMeansUnlimited() {
        val items = listOf(item("随便什么"), item("完全无关"))
        assertSame(items, SearchSimilarity.filter(items, "关键词", 0))
        assertTrue(SearchSimilarity.matches("关键词", "完全无关", 0))
    }

    @Test fun exactOnlyNormalizedEqual() {
        assertTrue(SearchSimilarity.matches("流浪地球", "流浪地球", 100))
        // 标点/空格/大小写归一后一致也算精确
        assertTrue(SearchSimilarity.matches("Hello World", "hello-world", 100))
        assertFalse(SearchSimilarity.matches("流浪地球", "流浪地球2", 100))
        assertFalse(SearchSimilarity.matches("流浪地球", "流浪地球·特别版", 100))
    }

    @Test fun containsScoresByCoverage() {
        // 标题包含关键词：覆盖率 4/7=57，50 过、60 不过
        assertTrue(SearchSimilarity.matches("流浪地球", "流浪地球特别版", 50))
        assertFalse(SearchSimilarity.matches("流浪地球", "流浪地球特别版", 60))
    }

    @Test fun digitsMustMatchForFuzzy() {
        // 数字不一致不走模糊，防止续集串台
        assertFalse(SearchSimilarity.matches("流浪地球2", "流浪地球3", 50))
        assertTrue(SearchSimilarity.matches("流浪地球2", "流浪地球2", 100))
    }

    @Test fun seasonWordingNormalized() {
        assertTrue(SearchSimilarity.matches("庆余年第二季", "庆余年 S02", 100))
        assertTrue(SearchSimilarity.matches("庆余年2", "庆余年 Season 2", 100))
    }

    @Test fun shortEnglishCoverage() {
        // 覆盖率 3/7=43 过 40；埋在长词里覆盖率 3/12=25 不过 50
        assertTrue(SearchSimilarity.matches("jur", "jur park", 40))
        assertFalse(SearchSimilarity.matches("jur", "jurassic park", 50))
    }

    @Test fun traditionalTitleMatchesSimplifiedKeyword() {
        assertTrue(SearchSimilarity.matches("庆余年", "慶餘年", 100))
    }

    @Test fun filterKeepsOrderAndDropsBelowThreshold() {
        val items = listOf(item("流浪地球"), item("无关标题"), item("流浪地球特别版"))
        val filtered = SearchSimilarity.filter(items, "流浪地球", 50)
        assertEquals(listOf("流浪地球", "流浪地球特别版"), filtered.map { it.name })
    }

    @Test fun scoreOfPinsExactCoverageAndDigitMismatch() {
        // id 找回挑最像的靠 scoreOf：完全一致 100、包含按覆盖率、数字串台 0
        assertEquals(100, SearchSimilarity.scoreOf("流浪地球", "流浪地球"))
        assertEquals(57, SearchSimilarity.scoreOf("流浪地球", "流浪地球特别版")) // 4/7
        assertEquals(0, SearchSimilarity.scoreOf("流浪地球2", "流浪地球3"))
        assertEquals(0, SearchSimilarity.scoreOf("流浪地球", ""))
    }

    @Test fun symbolOnlyKeywordAndOutOfRangeThresholdDoNotFilterAll() {
        // 纯符号关键词归一后为空：没有可比依据，不把结果全筛掉
        val items = listOf(item("随便什么"))
        assertTrue(SearchSimilarity.matches("!!!", "随便什么", 50))
        assertSame(items, SearchSimilarity.filter(items, "!!!", 50))
        // 阈值越界夹回 0..100：负数=不限，超 100 按精确
        assertTrue(SearchSimilarity.matches("关键词", "完全无关", -5))
        assertTrue(SearchSimilarity.matches("流浪地球", "流浪地球", 150))
        assertFalse(SearchSimilarity.matches("流浪地球", "流浪地球特别版", 150))
    }

    @Test fun numericTokenCutAndFullWidthNormalization() {
        // 搜 12 不命中 123（切在数字串中间），命中独立的 12
        assertFalse(SearchSimilarity.matches("12", "123", 50))
        assertTrue(SearchSimilarity.matches("12", "12 集", 50))
        // 全角经 NFKC 归一后与半角精确一致
        assertTrue(SearchSimilarity.matches("Ｈｅｌｌｏ", "hello", 100))
    }
}
