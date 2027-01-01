package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPagingTest {

    private fun item(id: String) = VodItem(
        id = id, name = id, pic = "", note = "", year = 0,
        type = "", area = "", sourceKey = "s", tag = "",
    )

    @Test fun mergeAppendsFreshItemsInOrder() {
        val merged = SearchViewModel.mergeSearchPage(
            listOf(item("1"), item("2")),
            listOf(item("2"), item("3")),
        )
        assertEquals(listOf("1", "2", "3"), merged.map { it.id })
    }

    @Test fun mergeRepeatedPageReturnsSameList() {
        val existing = listOf(item("1"), item("2"))
        assertSame(existing, SearchViewModel.mergeSearchPage(existing, listOf(item("1"), item("2"))))
        assertSame(existing, SearchViewModel.mergeSearchPage(existing, emptyList()))
    }

    @Test fun hasMoreRespectsReportedPageCount() {
        val base = SourceSearchEntry("s", "源", loading = false, items = listOf(item("1")))
        assertTrue(base.copy(page = 1, pageCount = 3).hasMore)
        assertFalse(base.copy(page = 3, pageCount = 3).hasMore)
        assertFalse(base.copy(page = 1, pageCount = 1).hasMore)
    }

    @Test fun hasMoreProbesWhenPageCountUnknown() {
        val entry = SourceSearchEntry(
            "s", "源", loading = false, items = listOf(item("1")), page = 2, pageCount = 0,
        )
        assertTrue(entry.hasMore)
        // 相似度筛空（items 空、rawItems 非空）仍可翻页找；原始也空才到底
        assertTrue(entry.copy(items = emptyList()).hasMore)
        assertFalse(entry.copy(items = emptyList(), rawItems = emptyList()).hasMore)
    }
}
