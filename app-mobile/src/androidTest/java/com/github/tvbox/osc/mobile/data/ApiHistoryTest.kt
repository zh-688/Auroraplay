package com.github.tvbox.osc.mobile.data

import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.data.AppDataManager
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Settings
import com.github.tvbox.osc.util.PrefsConfig
import java.util.UUID
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApiHistoryTest {
    @Test fun switchingInterfacesIsolatesListResumeDeleteAndClear() {
        val id = UUID.randomUUID().toString()
        val a = "https://example.test/$id/a"
        val b = "https://example.test/$id/b"
        val dao = AppDataManager.get().vodRecordDao
        val oldApi = Prefs.get<String?>(PrefsConfig.API_URL, null)
        val oldMerge = Prefs.get<Boolean?>(Settings.HISTORY_MERGE.key, null)
        lateinit var vm: LibraryViewModel
        val main = InstrumentationRegistry.getInstrumentation()
        fun save(name: String, position: Long, source: String = "shared-site") {
            RoomDataManger.insertVodRecord(source, VodInfo().apply {
                this.id = "same-id"
                this.name = name
                playPosition = position
            })
        }
        fun select(api: String) = main.runOnMainSync {
            Prefs.put(PrefsConfig.API_URL, api)
            vm.loadHistory()
        }
        fun history(count: Int) = runBlocking {
            withTimeout(5_000) { vm.state.first { !it.historyLoading && it.history.size == count }.history }
        }
        try {
            Prefs.put(Settings.HISTORY_MERGE, true)
            Prefs.put(PrefsConfig.API_URL, a)
            save("同名影片", 10_000)
            Prefs.put(PrefsConfig.API_URL, b)
            save("同名影片", 25_000)
            save("另一部影片", 3_000, "second-site")
            main.runOnMainSync { vm = LibraryViewModel() }
            val rowsB = history(2)
            WatchTimeStore.addWatchedTime(a, 2_000L)
            WatchTimeStore.addWatchedTime(b, 6_000L)
            runBlocking { withTimeout(5_000) { vm.state.first { it.totalWatchedMs == 6_000L } } }
            select(a)
            runBlocking { withTimeout(5_000) { vm.state.first { it.totalWatchedMs == 2_000L } } }
            assertEquals(10_000L, history(1).single().vodInfo.playPosition)
            assertEquals(25_000L, rowsB.single { it.vodInfo.sourceKey == "shared-site" }.vodInfo.playPosition)
            main.runOnMainSync { vm.deleteHistory(rowsB.single { it.vodInfo.sourceKey == "shared-site" }) }
            select(b)
            assertEquals("另一部影片", history(1).single().vodInfo.name)
            assertNull(RoomDataManger.getVodInfo(b, "shared-site", "same-id"))
            main.runOnMainSync { vm.clearHistory() }
            history(0)
            assertEquals(0, dao.getCount(b))
            select(a)
            assertEquals(10_000L, history(1).single().vodInfo.playPosition)
            assertEquals(10_000L, RoomDataManger.getVodInfo("shared-site", "same-id").playPosition)
        } finally {
            main.runOnMainSync { vm.viewModelScope.cancel() }
            dao.deleteAll(a)
            dao.deleteAll(b)
            if (oldApi == null) Prefs.delete(PrefsConfig.API_URL) else Prefs.put(PrefsConfig.API_URL, oldApi)
            if (oldMerge == null) Prefs.delete(Settings.HISTORY_MERGE) else Prefs.put(Settings.HISTORY_MERGE, oldMerge)
        }
    }
}
