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

    @Test fun mergeDedupesWithinNextPageItself() {
        // 源同一页里重复 id（或与已有交错重复）：只进一次，保首次出现顺序
        val merged = SearchViewModel.mergeSearchPage(
            listOf(item("1")),
            listOf(item("2"), item("2"), item("1"), item("3"), item("2")),
        )
        assertEquals(listOf("1", "2", "3"), merged.map { it.id })
        // 已有为空时同样去重，不把整页重复原样塞进来
        assertEquals(
            listOf("a", "b"),
            SearchViewModel.mergeSearchPage(emptyList(), listOf(item("a"), item("a"), item("b")))
                .map { it.id },
        )
    }

    @Test fun failedPageKeepsRetryableState() {
        // 翻页失败/超时 loadMore 保持原 page/pageCount（不判到底）：
        // 保持后的条目必须仍 hasMore，下次滚到底重试同一页而不是跳页
        val before = SourceSearchEntry(
            "s", "源", loading = false, items = listOf(item("1")),
            page = 2, pageCount = 5,
        )
        assertTrue(before.copy(loadingMore = false).hasMore)
        // 总页数未知时失败同理：探页状态不被失败吃掉
        assertTrue(before.copy(pageCount = 0).hasMore)
        // 首轮就失败（原始结果为空）不算能翻：走失败重试入口，不是翻页
        assertFalse(before.copy(items = emptyList(), rawItems = emptyList(), failed = true).hasMore)
    }

    @Test fun exhaustedProbeStopsPaging() {
        // 探页拿到空页/整页重复后 loadMore 把 pageCount 收口到当前 page：
        // 收口后的条目必须 hasMore=false，不再无限探下一页
        val probing = SourceSearchEntry(
            "s", "源", loading = false, items = listOf(item("1"), item("2")),
            page = 3, pageCount = 0,
        )
        assertTrue(probing.hasMore)
        assertFalse(probing.copy(pageCount = probing.page).hasMore)
        // 整页重复的合并结果与原表同引用，是 loadMore 判 exhausted 的依据
        assertSame(
            probing.rawItems,
            SearchViewModel.mergeSearchPage(probing.rawItems, listOf(item("2"), item("1"))),
        )
    }
}
