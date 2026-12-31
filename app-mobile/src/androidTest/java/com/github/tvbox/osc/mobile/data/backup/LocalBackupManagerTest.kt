package com.github.tvbox.osc.mobile.data.backup

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tvbox.osc.cache.PlayProgress
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.cache.VodRecord
import com.github.tvbox.osc.data.AppDataBase
import com.github.tvbox.osc.mobile.ui.theme.NavGlass
import com.github.tvbox.osc.mobile.ui.theme.NavLayout
import com.github.tvbox.osc.mobile.ui.theme.NavigationConfig
import com.github.tvbox.osc.mobile.ui.theme.SavedNavigationPreset
import com.github.tvbox.osc.mobile.ui.theme.ThemeCodec
import com.github.tvbox.osc.mobile.ui.theme.ThemeConfig
import com.github.tvbox.osc.util.Prefs
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** 每个用例使用独立 Room 库、偏好名称空间和文件目录，不替换应用的真实数据。 */
class LocalBackupManagerTest {
    private val target = InstrumentationRegistry.getInstrumentation().targetContext
    private val namespace = "backup-test-${UUID.randomUUID()}"
    private val preferences = linkedMapOf<String, SharedPreferences>()
    private lateinit var root: File
    private lateinit var isolated: Context
    private lateinit var database: AppDataBase
    private lateinit var store: BackupStore
    private var failCommitOnce = false

    private val localUri = "clan://localhost/ext/local_configs"
    private val apiUrl = "$localUri/pkg/source.json"

    @Before fun setUp() {
        root = File(target.cacheDir, namespace).apply { mkdirs() }
        isolated = object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun getCacheDir() = File(root, "cache").apply { mkdirs() }
            override fun getFilesDir() = File(root, "files").apply { mkdirs() }
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = preference(name)
        }
        database = Room.inMemoryDatabaseBuilder(isolated, AppDataBase::class.java).allowMainThreadQueries().build()
        Prefs.init(isolated)
        store = storeAt(root)
        seed("original", 1)
    }

    @After fun tearDown() {
        database.close()
        preferences.keys.toList().forEach { target.deleteSharedPreferences("$namespace-$it") }
        root.deleteRecursively()
    }

    private fun storeAt(base: File, withLocalConfigs: Boolean = true, externalRoot: File = base) = BackupStore(
        isolated, database, File(base, "files"), File(base, "scripts"),
        localConfigsDir = if (withLocalConfigs) File(base, "ext/local_configs") else null,
        localConfigMetaDir = File(base, "meta"), hostLocalDir = File(base, "hostlocal"),
        externalStorageRoot = externalRoot, journalDir = File(base, "journal"),
    )

    @Test fun typedDtoRoundTripsSettingsInterfacesRowsAndAssets() {
        val archive = archive()
        val exported = LocalBackupManager.exportToFile(store, archive)
        assertEquals(1, exported.records)
        assertEquals(1, exported.collections)
        assertEquals(1, exported.progressEntries)
        // 字体/壁纸/导航图标/站源/host_local/本地配置各 1；.tmp 与非托管 keep.txt 不进备份
        assertEquals(6, exported.files)
        assertEquals(exported, LocalBackupManager.inspectFile(store, archive))

        // 全面改动当前状态后恢复，应整轮回到备份状态
        preference(Prefs.NAME).edit().clear().commit()
        preference("watch_time").edit().clear().commit()
        preference("audio_track_prefs").edit().clear().commit()
        seed("changed", 2)
        File(store.filesDir, "wallpaper_cache/extra.jpg").writeText("extra")
        File(store.scriptsDir, "extra.py").writeText("extra")
        File(store.filesDir, "nav_icons/a.png").delete()
        LocalBackupManager.restoreFile(store, archive)

        assertSeed("original", 1)
        assertFalse(File(store.filesDir, "wallpaper_cache/extra.jpg").exists())
        assertFalse(File(store.scriptsDir, "extra.py").exists())
        assertEquals("keep", File(store.scriptsDir, "keep.txt").readText()) // 非托管文件不动
        assertTrue(File(store.filesDir, "nav_icons/a.png").isFile)
        assertEquals("{\"token\":\"x\"}", File(store.hostLocalDir, "x.json").readText())
        assertFalse(File(store.hostLocalDir, "x.json.tmp").exists())
        assertEquals("original", File(store.localConfigsDir, "pkg/source.json").readText())
        // SAF 授权元数据不转移：恢复后清空，包变普通副本
        assertTrue(store.localConfigMetaDir.listFiles().orEmpty().isEmpty())
        assertEquals(true, Prefs.get<Boolean>("mobile_auto_pip"))
        assertEquals(1.5f, Prefs.get<Float>("play_speed"))
        assertEquals(apiUrl, Prefs.get<String>("api_url"))
        assertEquals(listOf(apiUrl, "https://example.test/"), Prefs.get<List<String>>("api_history"))
        assertEquals(listOf("线路\t$apiUrl"), Prefs.get<List<String>>("api_line_list"))
        assertEquals(12, Prefs.get<Int>("mobile_skip_intro_abc"))
        assertEquals(false, Prefs.get<Boolean>("subtitle_source_x"))
        assertEquals("home1", Prefs.get<String>("api_home_deadbeef"))
        assertEquals(123L, preference("watch_time").getLong("total_watched_ms:$apiUrl", 0))
        assertEquals(45L, preference("watch_time").getLong("vod_watched_ms:$apiUrl\u0000src\u0000original", 0))
        assertEquals(1, preference("audio_track_prefs").getInt("k_exo_group", -1))
        assertEquals(2, preference("audio_track_prefs").getInt("k_exo_track", -1))
    }

    @Test fun librarySwitchesAndThemeMarkersRoundTripAndOldBackupKeepsCurrent() {
        // 历史与收藏只开观看统计，其余关；主题迁移标记已完成
        listOf("library_hero", "library_hero_auto", "library_shelf", "library_ambient")
            .forEach { Prefs.put(it, false) }
        Prefs.put("library_stats", true)
        Prefs.put("themeChipSpacingMigrated6b", true)
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        // 导出逐键写全：关掉的开关与没存过的默认开关都显式在备份里
        ZipFile(archive).use { zip ->
            val json = JSONObject(String(zip.getInputStream(zip.getEntry("backup.json")).readBytes(), Charsets.UTF_8))
            val settings = json.getJSONObject("settings")
            assertEquals(false, settings.getBoolean("library_hero"))
            assertEquals(true, settings.getBoolean("library_stats"))
            assertEquals(true, settings.getBoolean("mobile_auto_next")) // 没存过也写默认值
            assertEquals(true, json.getJSONObject("data").getBoolean("themeChipSpacingMigrated6b"))
        }
        // 全翻转后恢复，应整轮回到备份状态
        listOf("library_hero", "library_hero_auto", "library_shelf", "library_ambient")
            .forEach { Prefs.put(it, true) }
        Prefs.put("library_stats", false)
        Prefs.put("themeChipSpacingMigrated6b", false)
        LocalBackupManager.restoreFile(store, archive)
        listOf("library_hero", "library_hero_auto", "library_shelf", "library_ambient")
            .forEach { assertEquals(false, Prefs.get<Boolean>(it)) }
        assertEquals(true, Prefs.get<Boolean>("library_stats"))
        assertEquals(true, Prefs.get<Boolean>("themeChipSpacingMigrated6b"))

        // 旧备份没覆盖到的普通设置：恢复保留当前值，不被默认值冲成全开
        rewriteBackupJson(archive) { it.getJSONObject("settings").remove("library_hero") }
        LocalBackupManager.restoreFile(store, archive)
        assertEquals(false, Prefs.get<Boolean>("library_hero"))
    }

    @Test fun inspectDoesNotChangeCurrentData() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        seed("current", 9)
        val before = preferenceSnapshot()
        LocalBackupManager.inspectFile(store, archive)
        assertSeed("current", 9)
        assertEquals(before, preferenceSnapshot())
    }

    @Test fun navigationAndThemeSurviveRoundTrip() {
        val navigation = NavigationConfig(enabled = true, layout = NavLayout.SPLIT,
            glass = NavGlass(refraction = .83f, dispersion = .05f), darkGlass = NavGlass(transmission = .23f),
            order = listOf("home", "ext:sample", "settings"), hidden = setOf("ext:later"),
            overflow = setOf("settings"), startupKey = "last")
        val theme = ThemeConfig(navigation = navigation,
            navigationPresets = listOf(SavedNavigationPreset("my-glass", "我的夜间玻璃", navigation)))
        assertTrue(Prefs.put("themeConfig", ThemeCodec.encode(theme)))
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        assertTrue(Prefs.put("themeConfig", ThemeCodec.encode(ThemeConfig())))
        LocalBackupManager.restoreFile(store, archive)
        assertEquals(theme, ThemeCodec.decode(Prefs.get("themeConfig")))
    }

    @Test fun oldV1BackupIsRejectedWithClearMessageAndNoChanges() {
        val archive = archive()
        ZipOutputStream(archive.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("""{"format":"koreplay.mobile.backup","version":1}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("snapshot.json")); zip.write("{}".toByteArray()); zip.closeEntry()
        }
        seed("current", 9)
        val before = preferenceSnapshot()
        val error = expectFailure { LocalBackupManager.restoreFile(store, archive) }
        assertTrue(error.message.orEmpty().contains("旧版备份"))
        assertSeed("current", 9)
        assertEquals(before, preferenceSnapshot())
    }

    @Test fun newerVersionAndTruncatedArchiveAreRejected() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        rewriteBackupJson(archive) { it.put("version", 999) }
        assertRejectedWithoutChanges(archive)

        LocalBackupManager.exportToFile(store, archive)
        archive.writeBytes(archive.readBytes().dropLast(24).toByteArray())
        assertRejectedWithoutChanges(archive)
    }

    @Test fun invalidRowsAndWrongSettingTypeAreRejectedBeforeWriting() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        rewriteBackupJson(archive) { json ->
            val records = json.getJSONArray("records")
            records.put(JSONObject(records.getJSONObject(0).toString())) // 主键重复
        }
        assertRejectedWithoutChanges(archive)

        LocalBackupManager.exportToFile(store, archive)
        rewriteBackupJson(archive) { json ->
            json.getJSONObject("settings").put("mobile_auto_pip", "not-a-boolean")
        }
        assertRejectedWithoutChanges(archive)
    }

    @Test fun unknownAndStateSettingKeysAreIgnoredNotRejected() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        rewriteBackupJson(archive) { json ->
            json.getJSONObject("settings").put("future_setting_xyz", true)
            json.getJSONObject("settings").put("navigationLastTab", "library")
            json.getJSONObject("data").put("future_data_xyz", "x")
        }
        assertTrue(Prefs.put("navigationLastTab", "settings"))
        LocalBackupManager.restoreFile(store, archive)
        assertEquals("settings", Prefs.get<String>("navigationLastTab")) // STATE 保留当前值
        assertFalse(preference(Prefs.NAME).contains("future_setting_xyz"))
        assertFalse(preference(Prefs.NAME).contains("future_data_xyz"))
    }

    @Test fun preservedAndUnknownKeysSurviveRestoreCacheKeysAreCleared() {
        assertTrue(Prefs.put("wallpaper_library_device_id", "device-1"))
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        assertTrue(Prefs.put("wallpaper_library_device_id", "device-2"))
        assertTrue(Prefs.put("some_future_key", "keep-me"))
        assertTrue(Prefs.put("cache_spider_tmp", "stale"))
        assertTrue(Prefs.put("mobile_auto_pip", false))
        LocalBackupManager.restoreFile(store, archive)
        assertEquals("device-2", Prefs.get<String>("wallpaper_library_device_id"))
        assertEquals("keep-me", Prefs.get<String>("some_future_key"))
        assertFalse(preference(Prefs.NAME).contains("cache_spider_tmp"))
        assertEquals(true, Prefs.get<Boolean>("mobile_auto_pip"))
    }

    @Test fun preferenceCommitFailureRollsBackDatabasePrefsAndFiles() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        seed("current", 9)
        val before = preferenceSnapshot()
        failCommitOnce = true
        expectFailure { LocalBackupManager.restoreFile(store, archive) }
        assertSeed("current", 9)
        assertEquals(before, preferenceSnapshot())
        val leftovers = listOf(store.filesDir, store.scriptsDir, root, File(root, "ext"))
            .flatMap { it.listFiles().orEmpty().toList() }.filter { it.name.startsWith(".backup-") }
        assertTrue(leftovers.isEmpty())
    }

    @Test fun restoredPathsExpandToNewDirectories() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        val movedRoot = File(root, "moved").apply { mkdirs() }
        val moved = storeAt(movedRoot, externalRoot = root)
        LocalBackupManager.restoreFile(moved, archive)
        val wallpaper = File(moved.filesDir, "wallpaper_cache/local.jpg")
        assertEquals(wallpaper.absolutePath, Prefs.get<String>("wallpaperLocalPath"))
        assertTrue(wallpaper.isFile)
        assertEquals("file:" + File(moved.filesDir, "danmaku_fonts/local.ttf").absolutePath,
            Prefs.get<String>("danmu_font"))
        assertTrue(Prefs.get<String>("koreplay_local_script_sources").contains(moved.scriptsDir.absolutePath))
        assertTrue(File(moved.scriptsDir, "local.js").isFile)
        assertTrue(File(moved.filesDir, "nav_icons/a.png").isFile)
        // 本地配置 clan 前缀跟着新目录走：接口、历史、观看时长一起改
        val movedApi = "clan://localhost/moved/ext/local_configs/pkg/source.json"
        assertEquals(movedApi, Prefs.get<String>("api_url"))
        assertEquals(1, database.vodRecordDao.getCount(movedApi))
        assertEquals(123L, preference("watch_time").getLong("total_watched_ms:$movedApi", 0))
    }

    @Test fun backupWithoutLocalConfigsKeepsCurrentPackagesAndMetadata() {
        val noLocal = storeAt(root, withLocalConfigs = false)
        val archive = archive()
        LocalBackupManager.exportToFile(noLocal, archive)
        // 导出未捕获本地配置组，恢复不能清掉当前包与授权元数据
        LocalBackupManager.restoreFile(store, archive)
        assertEquals("original", File(store.localConfigsDir, "pkg/source.json").readText())
        assertTrue(File(store.localConfigMetaDir, "pkg.json").isFile)
    }

    @Test fun partialBackupOnlyWritesSelectedCategories() {
        val archive = archive()
        val exported = LocalBackupManager.exportToFile(
            store, archive, setOf(BackupCategory.SETTINGS, BackupCategory.LIBRARY))
        assertEquals(listOf(BackupCategory.SETTINGS, BackupCategory.LIBRARY), exported.categories)
        assertEquals(1, exported.records)
        assertEquals(1, exported.files) // 只剩弹幕字体，壁纸/导航图标/站源/本地配置都不进备份
        assertFalse(exported.needsAllFilesAccess)
        ZipFile(archive).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            assertEquals(listOf("backup.json", "assets/fonts/local.ttf"), names)
            val json = JSONObject(String(zip.getInputStream(zip.getEntry("backup.json")).readBytes(), Charsets.UTF_8))
            val categories = json.getJSONArray("categories")
            assertEquals(listOf("settings", "library"),
                (0 until categories.length()).map { categories.getString(it) })
            assertTrue(json.getJSONObject("settings").has("mobile_auto_pip"))
            assertFalse(json.getJSONObject("data").has("api_url")) // 接口没勾，不写入
            assertFalse(json.getJSONObject("data").has("wallpaperLocalPath"))
            assertEquals(1, json.getJSONArray("records").length())
        }
        assertEquals(exported, LocalBackupManager.inspectFile(store, archive))
    }

    @Test fun partialRestoreOnlyTouchesSelectedCategories() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        seed("changed", 2)
        File(store.filesDir, "nav_icons/a.png").delete()
        // 只恢复历史收藏 + 主题壁纸导航：设置、接口站源保持当前状态
        val restored = LocalBackupManager.restoreFile(
            store, archive, setOf(BackupCategory.LIBRARY, BackupCategory.APPEARANCE))
        assertEquals(listOf(BackupCategory.LIBRARY, BackupCategory.APPEARANCE), restored.categories)
        assertEquals(1, restored.records)
        assertEquals("original", database.vodRecordDao.allRows.single().vodId)
        assertEquals("original", File(store.filesDir, "wallpaper_cache/local.jpg").readText())
        assertTrue(File(store.filesDir, "nav_icons/a.png").isFile)
        assertEquals(45L, preference("watch_time").getLong("vod_watched_ms:$apiUrl\u0000src\u0000original", 0))
        assertFalse(preference("watch_time").contains("vod_watched_ms:$apiUrl\u0000src\u0000changed"))
        // 没勾的分类一概不动
        assertEquals(false, Prefs.get<Boolean>("mobile_auto_pip"))
        assertEquals(2f, Prefs.get<Float>("play_speed"))
        assertEquals("changed", File(store.filesDir, "danmaku_fonts/local.ttf").readText())
        assertEquals("changed", File(store.scriptsDir, "local.js").readText())
        assertEquals("changed", File(store.localConfigsDir, "pkg/source.json").readText())
        assertTrue(File(store.localConfigMetaDir, "pkg.json").isFile) // 授权元数据也没被清
    }

    @Test fun partialBackupRestoresOnlyItsCategories() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive, setOf(BackupCategory.SOURCES))
        seed("changed", 2)
        Prefs.put("api_url", "https://changed.test/")
        val summary = LocalBackupManager.inspectFile(store, archive)
        assertEquals(listOf(BackupCategory.SOURCES), summary.categories) // 恢复只显示备份里有的
        assertEquals(0, summary.records)
        LocalBackupManager.restoreFile(store, archive) // 默认全选 = 备份里有的那一类
        assertEquals(apiUrl, Prefs.get<String>("api_url"))
        assertEquals("original", File(store.scriptsDir, "local.js").readText())
        assertEquals("original", File(store.localConfigsDir, "pkg/source.json").readText())
        // 设置与历史保持当前状态
        assertEquals(false, Prefs.get<Boolean>("mobile_auto_pip"))
        assertEquals("changed", database.vodRecordDao.allRows.single().vodId)
    }

    @Test fun oldV2BackupWithoutCategoriesIsInferredFromContent() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        rewriteBackupJson(archive) { it.remove("categories") }
        // 种子数据四类都有内容，推断应四类齐全且可正常恢复
        assertEquals(BackupCategory.entries.toList(), LocalBackupManager.inspectFile(store, archive).categories)
        seed("changed", 2)
        LocalBackupManager.restoreFile(store, archive, setOf(BackupCategory.SETTINGS))
        assertEquals(true, Prefs.get<Boolean>("mobile_auto_pip"))
        assertEquals("changed", database.vodRecordDao.allRows.single().vodId)

        // 旧备份里历史类完全没内容：不显示那一类，硬要恢复那一类明确拒绝且不动数据
        LocalBackupManager.exportToFile(store, archive)
        rewriteBackupJson(archive) { json ->
            json.remove("categories")
            json.put("records", org.json.JSONArray())
            json.put("collections", org.json.JSONArray())
            json.put("progress", org.json.JSONArray())
            json.put("watchTime", JSONObject())
            json.put("audioTracks", JSONObject())
            json.getJSONObject("data").remove("mobile_skip_intro_abc")
        }
        val inferred = LocalBackupManager.inspectFile(store, archive).categories
        assertFalse(BackupCategory.LIBRARY in inferred)
        assertTrue(BackupCategory.SOURCES in inferred)
        val before = preferenceSnapshot()
        expectFailure { LocalBackupManager.restoreFile(store, archive, setOf(BackupCategory.LIBRARY)) }
        assertEquals(before, preferenceSnapshot())
    }

    @Test fun emptyCategorySelectionIsRejected() {
        val archive = archive()
        expectFailure { LocalBackupManager.exportToFile(store, archive, emptySet()) }
        LocalBackupManager.exportToFile(store, archive)
        seed("current", 9)
        val before = preferenceSnapshot()
        expectFailure { LocalBackupManager.restoreFile(store, archive, emptySet()) }
        assertSeed("current", 9)
        assertEquals(before, preferenceSnapshot())
    }

    @Test fun partialRestoreFailureRollsBackOnlySelectedCategories() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        seed("changed", 2)
        val before = preferenceSnapshot()
        failCommitOnce = true // 历史类的观看时长写入失败，整轮回滚
        expectFailure { LocalBackupManager.restoreFile(store, archive, setOf(BackupCategory.LIBRARY)) }
        assertSeed("changed", 2)
        assertEquals(before, preferenceSnapshot())
        assertEquals("changed", File(store.scriptsDir, "local.js").readText())
        assertEquals("changed", File(store.filesDir, "wallpaper_cache/local.jpg").readText())
    }

    private fun seed(value: String, id: Int) {
        database.runInTransaction {
            database.vodRecordDao.deleteAllRows()
            database.vodCollectDao.deleteAllRows()
            database.playProgressDao.deleteAllRows()
            database.vodRecordDao.insert(VodRecord().apply {
                apiUrl = this@LocalBackupManagerTest.apiUrl; sourceKey = "src"; vodId = value
                updateTime = 1234; name = value; pic = "https://img.test/$value.jpg"
            })
            database.vodCollectDao.insert(VodCollect().apply {
                apiUrl = this@LocalBackupManagerTest.apiUrl; sourceKey = "src"; vodId = value
                updateTime = 1234; name = value; pic = ""
            })
            database.playProgressDao.save(PlayProgress().apply {
                key = "vod-progress:seed"; positionMs = id.toLong(); updateTime = 1234
            })
        }
        Prefs.put("mobile_auto_pip", value == "original")
        Prefs.put("play_speed", if (value == "original") 1.5f else 2f)
        Prefs.put("danmu_font", "file:" + File(store.filesDir, "danmaku_fonts/local.ttf").absolutePath)
        Prefs.put("api_url", apiUrl)
        Prefs.put("api_history", arrayListOf(apiUrl, "https://example.test/"))
        Prefs.put("api_line_list", arrayListOf("线路\t$apiUrl"))
        Prefs.put("api_home_deadbeef", "home1")
        Prefs.put("mobile_skip_intro_abc", 12)
        Prefs.put("subtitle_source_x", false)
        Prefs.put("wallpaperLocalPath", File(store.filesDir, "wallpaper_cache/local.jpg").absolutePath)
        Prefs.put("wallpaperHistory",
            """[{"id":"1","type":0,"path":"${File(store.filesDir, "wallpaper_cache/local.jpg").absolutePath}"}]""")
        Prefs.put("koreplay_local_script_sources",
            """[{"id":"1","name":"x","key":"k","path":"${File(store.scriptsDir, "local.js").absolutePath}","type":"py"}]""")
        preference("watch_time").edit()
            .putLong("total_watched_ms:$apiUrl", 123)
            .putLong("vod_watched_ms:$apiUrl\u0000src\u0000$value", 45).commit()
        preference("audio_track_prefs").edit().putInt("k_exo_group", 1).putInt("k_exo_track", 2).commit()
        mapOf(
            "danmaku_fonts/local.ttf" to value, "wallpaper_cache/local.jpg" to value, "nav_icons/a.png" to value,
        ).forEach { (path, content) ->
            File(store.filesDir, path).apply { parentFile?.mkdirs(); writeText(content) }
        }
        File(store.scriptsDir, "local.js").apply { parentFile?.mkdirs(); writeText(value) }
        File(store.scriptsDir, "keep.txt").apply { parentFile?.mkdirs(); writeText("keep") }
        File(store.hostLocalDir, "x.json").apply { parentFile?.mkdirs(); writeText("{\"token\":\"x\"}") }
        File(store.hostLocalDir, "x.json.tmp").writeText("half-written")
        File(store.localConfigsDir, "pkg/source.json").apply { parentFile?.mkdirs(); writeText(value) }
        File(store.localConfigMetaDir, "pkg.json").apply { parentFile?.mkdirs(); writeText("{}") }
    }

    private fun assertSeed(value: String, id: Int) {
        assertEquals(value, database.vodRecordDao.allRows.single().vodId)
        assertEquals(value, database.vodCollectDao.allRows.single().name)
        assertEquals(id.toLong(), database.playProgressDao.get("vod-progress:seed").positionMs)
        assertEquals(value, File(store.filesDir, "wallpaper_cache/local.jpg").readText())
        assertEquals(value, File(store.filesDir, "danmaku_fonts/local.ttf").readText())
        assertEquals(value, File(store.scriptsDir, "local.js").readText())
    }

    private fun preference(name: String): SharedPreferences = preferences.getOrPut(name) {
        val real = target.getSharedPreferences("$namespace-$name", Context.MODE_PRIVATE)
        object : SharedPreferences by real {
            override fun edit(): SharedPreferences.Editor {
                val edit = real.edit()
                return object : SharedPreferences.Editor by edit {
                    override fun commit(): Boolean {
                        val committed = edit.commit()
                        if (failCommitOnce && name == "watch_time") {
                            failCommitOnce = false
                            return false
                        }
                        return committed
                    }
                    override fun clear(): SharedPreferences.Editor { edit.clear(); return this }
                    override fun putString(key: String?, value: String?): SharedPreferences.Editor { edit.putString(key, value); return this }
                    override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor { edit.putBoolean(key, value); return this }
                    override fun putInt(key: String?, value: Int): SharedPreferences.Editor { edit.putInt(key, value); return this }
                    override fun putLong(key: String?, value: Long): SharedPreferences.Editor { edit.putLong(key, value); return this }
                    override fun putFloat(key: String?, value: Float): SharedPreferences.Editor { edit.putFloat(key, value); return this }
                    override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor { edit.putStringSet(key, values); return this }
                }
            }
        }
    }

    @Test fun restoreLeavesNoJournalAndPendingJournalRerunsOnRecovery() {
        val archive = archive()
        LocalBackupManager.exportToFile(store, archive)
        // 正常恢复完成删 journal，不残留。
        LocalBackupManager.restoreFile(store, archive)
        assertFalse(store.journalDir.exists())
        assertEquals(
            LocalBackupManager.RestoreRecovery.NONE,
            LocalBackupManager.recoverPendingRestore(store),
        )
        // 模拟恢复中途被杀：journal 已提交、数据改了一半（这里整份改掉），
        // 启动重跑应整轮回到备份状态并删 journal。
        RestoreJournal.write(store.journalDir, archive, BackupCategory.ALL)
        seed("changed", 2)
        assertEquals(
            LocalBackupManager.RestoreRecovery.RECOVERED,
            LocalBackupManager.recoverPendingRestore(store),
        )
        assertSeed("original", 1)
        assertFalse(store.journalDir.exists())
    }

    @Test fun stagingResidueWithoutMetaIsDiscardedWithoutTouchingData() {
        // meta 没落盘 = 还没开始改数据：启动只丢暂存，现有数据不动。
        store.journalDir.mkdirs()
        RestoreJournal.payloadFile(store.journalDir).writeBytes(byteArrayOf(1, 2, 3))
        seed("current", 9)
        assertEquals(
            LocalBackupManager.RestoreRecovery.DISCARDED_STAGING,
            LocalBackupManager.recoverPendingRestore(store),
        )
        assertSeed("current", 9)
        assertFalse(store.journalDir.exists())
    }

    private fun preferenceSnapshot() = preferences.mapValues { it.value.all.toMap() }
    private fun archive() = File(root, "snapshot.shiguangbackup")

    private fun assertRejectedWithoutChanges(archive: File) {
        seed("current", 9)
        val before = preferenceSnapshot()
        expectFailure { LocalBackupManager.inspectFile(store, archive) }
        expectFailure { LocalBackupManager.restoreFile(store, archive) }
        assertSeed("current", 9)
        assertEquals(before, preferenceSnapshot())
    }

    private fun expectFailure(action: () -> Unit): IOException {
        try { action() } catch (error: IOException) { return error }
        throw AssertionError("Expected backup validation failure")
    }

    private fun rewriteBackupJson(file: File, transform: (JSONObject) -> Unit) {
        val contents = linkedMapOf<String, ByteArray>()
        ZipFile(file).use { zip ->
            zip.entries().asSequence().forEach { entry -> contents[entry.name] = zip.getInputStream(entry).use { it.readBytes() } }
        }
        val json = JSONObject(String(contents.getValue("backup.json"), Charsets.UTF_8))
        transform(json)
        contents["backup.json"] = json.toString().toByteArray(Charsets.UTF_8)
        ZipOutputStream(file.outputStream()).use { zip ->
            contents.forEach { (name, bytes) -> zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry() }
        }
    }
}

