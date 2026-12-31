package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.bean.VodInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 历史续播定位合同：线路/集序变化时只认唯一集名，不猜同名集。 */
class HistoryResumeTest {

    private fun info(
        flag: String? = "line-a",
        index: Int = 1,
        name: String = "第2集",
        reversed: Boolean = false,
        position: Long = 12_345L,
    ) = VodInfo().apply {
        playFlag = flag
        playIndex = index
        watchedEpisodeName = name
        reverseSort = reversed
        playPosition = position
    }

    private fun source(flag: String, vararg names: String) =
        PlaySource(flag, names.map { Episode(it, "url-$it") })

    @Test fun exactLineAndEpisodeResumeWithPosition() {
        val resume = HistoryResume("api", info())
        assertEquals(1 to 1, resume.target(listOf(source("line-b", "第1集"), source("line-a", "第1集", "第2集"))))
        assertEquals(12_345L, resume.positionMs)
    }

    @Test fun reversedHistoryIndexMapsBackToOriginalEpisode() {
        val resume = HistoryResume("api", info(index = 0, name = "第3集", reversed = true))
        assertEquals(0 to 2, resume.target(listOf(source("line-a", "第1集", "第2集", "第3集"))))
    }

    @Test fun changedEpisodeOrderUsesUniqueEpisodeName() {
        val resume = HistoryResume("api", info(index = 0, name = "第2集"))
        assertEquals(0 to 1, resume.target(listOf(source("line-a", "第1集", "第2集", "第3集"))))
    }

    @Test fun duplicateOrMissingEpisodeIsNotGuessed() {
        val duplicate = HistoryResume("api", info(index = 9, name = "正片"))
        assertNull(duplicate.target(listOf(source("line-a", "正片", "正片"))))
        val missingLine = HistoryResume("api", info(flag = "gone"))
        assertNull(missingLine.target(listOf(source("line-a", "第1集", "第2集"))))
        val noNameOutOfRange = HistoryResume("api", info(index = 9, name = ""))
        assertNull(noNameOutOfRange.target(listOf(source("line-a", "第1集"))))
    }

    @Test fun blankFlagOnlyFallsBackWhenThereIsOneLineAndPositionIsClamped() {
        val one = HistoryResume("api", info(flag = "", index = 0, name = "第1集", position = -1))
        assertEquals(0 to 0, one.target(listOf(source("only", "第1集"))))
        assertEquals(0L, one.positionMs)
        val many = HistoryResume("api", info(flag = null, index = 0, name = "第1集"))
        assertNull(many.target(listOf(source("a", "第1集"), source("b", "第1集"))))
    }
}
