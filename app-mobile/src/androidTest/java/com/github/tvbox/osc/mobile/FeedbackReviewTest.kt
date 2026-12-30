package com.github.tvbox.osc.mobile

import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.mobile.data.LibraryViewModel
import com.github.tvbox.osc.mobile.data.LocalScriptSourceStore
import com.github.tvbox.osc.mobile.ui.library.HistoryScreen
import com.github.tvbox.osc.mobile.ui.local.LocalConfig
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.UUID

class FeedbackReviewTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun sequentialPythonImportsKeepBothSourcesAndUpdateOnlyTheReselectedFile() {
        val root = File(context.cacheDir, "sources-${UUID.randomUUID()}")
        val filename = "review-${UUID.randomUUID()}.py"
        val first = File(root, "a/$filename")
        val second = File(root, "b/$filename")
        try {
            for ((index, file) in listOf(first, second).withIndex()) {
                file.parentFile!!.mkdirs()
                file.writeText("# source $index")
                assertEquals(1, LocalScriptSourceStore.importUris(context, listOf(Uri.fromFile(file))))
            }
            val rows = LocalScriptSourceStore.records().filter { File(it.path).name.startsWith(filename.removeSuffix(".py")) }
            assertEquals(2, rows.size)
            assertEquals(2, rows.map { it.key }.toSet().size)
            first.writeText("# updated")
            assertEquals(1, LocalScriptSourceStore.importUris(context, listOf(Uri.fromFile(first))))
            assertEquals(listOf("# updated", "# source 1"), rows.map { File(it.path).readText() })
            val catalog = JSONObject(requireNotNull(LocalConfig.fromApi(LocalScriptSourceStore.aggregateApi())).readText()).getJSONArray("sites")
            assertEquals(rows.map { it.key }.toSet(), (0 until catalog.length()).map { catalog.getJSONObject(it).getString("key") }.filter { k -> k in rows.map { it.key } }.toSet())
            assertEquals(2, LocalScriptSourceStore.records().count { File(it.path).name.startsWith(filename.removeSuffix(".py")) })
        } finally {
            LocalScriptSourceStore.records().filter { File(it.path).name.startsWith(filename.removeSuffix(".py")) }.forEach { LocalScriptSourceStore.deleteRecord(it.id) }
            root.deleteRecursively()
        }
    }

    @Test fun portraitHistoryCarouselKeepsActionRowAndFollowingContentAtTheSamePosition() {
        val source = "review-${UUID.randomUUID()}"
        val first = VodInfo().apply { id = "progress"; name = "带有很长片名以及多项资料的历史回归验证影片示例"; year = 2026; watchedEpisodeName = "第一集"; playPosition = 9000; totalDuration = 100000 }
        val second = VodInfo().apply { id = "plain"; name = "短片" }
        try {
            RoomDataManger.insertVodRecord(source, first)
            RoomDataManger.insertVodRecord(source, second)
            compose.activityRule.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            compose.mainClock.autoAdvance = false
            compose.setContent { MaterialTheme { HistoryScreen(ViewModelProvider(compose.activity)[LibraryViewModel::class.java], onOpenHistory = {}) } }
            compose.waitUntil(8000) { compose.mainClock.advanceTimeBy(32); compose.onAllNodesWithText("继续播放").fetchSemanticsNodes().isNotEmpty() }
            compose.mainClock.advanceTimeBy(600)
            val anchor = compose.onNode(hasText("继续播放") or hasText("再看一遍"))
            val before = anchor.fetchSemanticsNode().positionInRoot.y
            compose.mainClock.advanceTimeBy(9200)
            compose.onNodeWithText("再看一遍").assertExists()
            val after = anchor.fetchSemanticsNode().positionInRoot.y
            assertEquals("Changing slide metadata must not move the action row", before, after, 1f)
        } finally {
            RoomDataManger.deleteVodRecord(source, first)
            RoomDataManger.deleteVodRecord(source, second)
        }
    }
}
