package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.bean.Movie
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryPagingTest {

    @Test fun hugePageCountIsCapped() {
        assertEquals(9_999, pageCountOf(Int.MAX_VALUE, 1, false))
    }

    @Test fun emptyPageEndsPaging() {
        assertEquals(2, pageCountOf(Int.MAX_VALUE, 2, true))
    }

    @Test fun normalPageCountIsKept() {
        assertEquals(3, pageCountOf(3, 2, false))
    }

    @Test fun pageBeyondReportedCountStaysAtCurrentPage() {
        assertEquals(3, pageCountOf(1, 3, false))
    }

    @Test fun unknownCountAllowsOneMoreRequestAfterEachNonemptyPage() {
        assertEquals(2, pageCountOf(0, 1, false))
        assertEquals(3, pageCountOf(0, 2, false))
        assertEquals(3, pageCountOf(-1, 2, false))
        assertEquals(3, pageCountOf(0, 3, true))
    }

    @Test fun explicitLastPageIsRespected() {
        assertEquals(1, pageCountOf(1, 1, false))
        assertEquals(2, pageCountOf(2, 2, false))
    }

    @Test fun unknownCountStopsAtTheSafetyLimit() {
        assertEquals(9_999, pageCountOf(0, 9_999, false))
    }

    @Test fun echoedPageStuckAtFirstStillAdvances() {
        assertEquals(2, loadedPageOf(1, 2))
    }

    @Test fun echoedPageAheadIsTrusted() {
        assertEquals(3, loadedPageOf(3, 2))
    }

    private fun video(id: String) = Movie.Video().apply { this.id = id }

    @Test fun snapshotFirstPageSurvivesLoadMoreMerge() {
        // 冷启动快照第一页 + 补的第二页合并保存，第一页不丢、顺序不变
        val merged = mergeCategoryVideos(
            listOf(video("1"), video("2")),
            listOf(video("3"), video("4")),
        )
        assertEquals(listOf("1", "2", "3", "4"), merged.map { it.id })
    }

    @Test fun mergeDedupesByIdAndKeepsEmptyIds() {
        val merged = mergeCategoryVideos(
            listOf(video("1"), video("")),
            listOf(video("1"), video(""), video("2")),
        )
        assertEquals(listOf("1", "", "", "2"), merged.map { it.id })
    }

    @Test fun mergeWithNoPreviousPageIsIncomingOnly() {
        assertEquals(
            listOf("3"),
            mergeCategoryVideos(emptyList(), listOf(video("3"))).map { it.id },
        )
    }
}
