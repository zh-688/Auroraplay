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
}
