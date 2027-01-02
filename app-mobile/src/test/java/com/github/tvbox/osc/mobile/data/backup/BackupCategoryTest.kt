package com.github.tvbox.osc.mobile.data.backup

import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份分类合同：每一项内容只属于一类，勾选分类整类替换、没勾选一概不动；
 * 旧 v2 备份（无分类字段）按实际内容推断可用分类。
 */
class BackupCategoryTest {

    @Test fun settingGroupsMapToExactlyOneCategory() {
        for (group in Setting.Group.values()) {
            val setting = Setting.bool("k", true, group)
            val expected = when (group) {
                Setting.Group.APPEARANCE, Setting.Group.WALLPAPER, Setting.Group.HOME_TOP ->
                    BackupCategory.APPEARANCE
                else -> BackupCategory.SETTINGS
            }
            assertEquals("$group", expected, BackupRules.settingCategory(setting))
        }
        // STATE 是状态不是设置：分类判定给 SETTINGS，但 keyCategory 返回 null，
        // 导出/推断都单独跳过它，不会进备份
        val registry = Settings.all().associateBy { it.key }
        assertNull(BackupRules.keyCategory("navigationLastTab", registry))
    }

    @Test fun dataKeysAndAssetsMapToExactlyOneCategory() {
        assertEquals(BackupCategory.SOURCES, BackupRules.dataCategory("api_url"))
        assertEquals(BackupCategory.SOURCES, BackupRules.dataCategory("api_home_某站"))
        assertEquals(BackupCategory.SOURCES, BackupRules.dataCategory("jsRuntime_某站"))
        assertEquals(BackupCategory.APPEARANCE, BackupRules.dataCategory("themeConfig"))
        assertEquals(BackupCategory.APPEARANCE, BackupRules.dataCategory("wallpaperHistory"))
        assertEquals(BackupCategory.LIBRARY, BackupRules.dataCategory("search_history"))
        assertEquals(BackupCategory.LIBRARY, BackupRules.dataCategory("mobile_skip_intro_某片"))
        assertEquals(BackupCategory.SETTINGS, BackupRules.dataCategory("episode_number_rules"))
        assertEquals(BackupCategory.SETTINGS, BackupRules.dataCategory("subtitle_source_某源"))
        assertNull(BackupRules.dataCategory("从来没登记过的键"))
        // 清单里每个数据键都必须有归属，否则勾选恢复时会漏掉它
        for (key in BackupRules.DATA_KEYS.keys) {
            assertTrue("$key 没有分类归属", BackupRules.dataCategory(key) != null)
        }
        for ((prefix, _) in BackupRules.DATA_PREFIXES) {
            assertTrue("$prefix 没有分类归属", BackupRules.dataCategory(prefix + "x") != null)
        }
        // 配套文件与引用它的键同类：站源文件/本地配置包/self.local 随接口，
        // 壁纸/导航图标随外观，弹幕字体随设置
        assertEquals(BackupCategory.SOURCES, BackupRules.assetCategory("sources/missav.py"))
        assertEquals(BackupCategory.SOURCES, BackupRules.assetCategory("sources/site.js"))
        assertEquals(BackupCategory.SOURCES, BackupRules.assetCategory("local_configs/包/api.json"))
        assertEquals(BackupCategory.SOURCES, BackupRules.assetCategory("host_local/data.json"))
        assertEquals(BackupCategory.APPEARANCE, BackupRules.assetCategory("wallpapers/a.jpg"))
        assertEquals(BackupCategory.APPEARANCE, BackupRules.assetCategory("nav_icons/a.png"))
        assertEquals(BackupCategory.SETTINGS, BackupRules.assetCategory("fonts/a.ttf"))
    }

    @Test fun oldBackupCategoriesAreInferredFromContent() {
        fun infer(
            settings: Set<String> = emptySet(), data: Set<String> = emptySet(),
            library: Boolean = false, assets: Set<String> = emptySet(), localConfigs: Boolean = false,
        ) = BackupRules.inferCategories(settings, data, library, assets, localConfigs)

        // 内容全空也至少给设置类，恢复入口不至于无类可选
        assertEquals(listOf(BackupCategory.SETTINGS), infer())
        assertEquals(listOf(BackupCategory.LIBRARY), infer(library = true))
        assertEquals(listOf(BackupCategory.SOURCES), infer(data = setOf("api_url")))
        assertEquals(listOf(BackupCategory.SOURCES), infer(localConfigs = true))
        assertEquals(listOf(BackupCategory.SOURCES), infer(assets = setOf("sources/a.py")))
        assertEquals(listOf(BackupCategory.APPEARANCE), infer(settings = setOf("wallpaperEnabled")))
        assertEquals(listOf(BackupCategory.SETTINGS), infer(settings = setOf("play_render")))
        // STATE/未知键不算内容，不凭空多出一类
        assertEquals(listOf(BackupCategory.SETTINGS), infer(settings = setOf("navigationLastTab", "未来键")))
        assertEquals(listOf(BackupCategory.SETTINGS), infer(data = setOf("未来数据键")))
        // 全量旧备份四类齐全，顺序固定为分类声明序
        assertEquals(
            BackupCategory.entries,
            infer(
                settings = setOf("play_render", "wallpaperEnabled"),
                data = setOf("api_url"), library = true,
            ),
        )
    }

    @Test fun unselectedCategoriesKeepEveryCurrentKeyOnRestore() {
        val current = mapOf<String, Any>(
            "api_url" to "https://接口", // SOURCES 数据键
            "play_render" to 1, // SETTINGS 注册表键
            "wallpaperEnabled" to true, // APPEARANCE 注册表键
            "search_history" to "编码列表", // LIBRARY 数据键
            "navigationLastTab" to "home", // STATE/保留键
            "future_unknown_key" to "x", // 本版本不认识
            "cache_站源临时" to "x",
            "kp_cache_站源临时" to "x",
            "mobile_detail_chrome_hidden" to "播种键现值", // 默认 null 播种键（SETTINGS）
            "mobile_sub_offset_percent" to 10, // 字幕上移播种语义（SETTINGS）
        )
        // 只恢复设置类、备份里只有 play_render
        val kept = BackupRules.preservedPrefs(current, setOf("play_render"), setOf(BackupCategory.SETTINGS))
        // 没勾选分类整类不动，连站源临时缓存都不清
        for (key in listOf(
            "api_url", "wallpaperEnabled", "search_history", "navigationLastTab",
            "future_unknown_key", "cache_站源临时", "kp_cache_站源临时",
        )) assertTrue("$key 应保留现值", key in kept)
        // 备份写了的键按备份值，不保留现值
        assertFalse("play_render" in kept)
        // 已勾选分类里播种键缺席是故意语义：清掉走旧键播种
        assertFalse("mobile_detail_chrome_hidden" in kept)
        assertFalse("mobile_sub_offset_percent" in kept)
    }

    @Test fun fullRestoreStillPreservesUnknownAndSeedingSemantics() {
        val current = mapOf<String, Any>(
            "api_url" to "https://接口",
            "play_render" to 1,
            "search_history" to "编码列表",
            "navigationLastTab" to "home",
            "wallpaper_library_device_id" to "设备",
            "future_unknown_key" to "x",
            "cache_站源临时" to "x",
            "mobile_detail_chrome_hidden" to "播种键现值",
        )
        // 全类恢复、备份一个键都没写（旧备份）：普通设置保留现值不冲回默认，
        // 数据键缺席整类替换清掉，站源临时缓存清掉，未知/保留键不动
        val kept = BackupRules.preservedPrefs(current, emptySet(), BackupCategory.ALL)
        assertTrue("play_render" in kept)
        assertTrue("navigationLastTab" in kept)
        assertTrue("wallpaper_library_device_id" in kept)
        assertTrue("future_unknown_key" in kept)
        assertFalse("api_url" in kept)
        assertFalse("search_history" in kept)
        assertFalse("cache_站源临时" in kept)
        assertFalse("mobile_detail_chrome_hidden" in kept)
    }

    @Test fun legacyCenterOnlyBackupClearsSplitMarginKeysForSeeding() {
        val current = mapOf<String, Any>(
            "mobile_chrome_center_dp" to 28,
            "mobile_chrome_top_center_dp" to 14,
            "mobile_chrome_bottom_center_dp" to 15,
            "mobile_chrome_params_top_margin_dp" to 60,
            "mobile_chrome_title_margin_dp" to 18,
        )
        // 旧备份只有旧单值中心距离：新键清掉、重启后按旧值播种，不保留当前拆分值
        val kept = BackupRules.preservedPrefs(
            current, setOf("mobile_chrome_center_dp"), setOf(BackupCategory.SETTINGS),
        )
        assertFalse("mobile_chrome_center_dp" in kept)
        assertFalse("mobile_chrome_top_center_dp" in kept)
        assertFalse("mobile_chrome_bottom_center_dp" in kept)
        assertFalse("mobile_chrome_params_top_margin_dp" in kept)
        // 其它普通设置旧备份没覆盖仍保留现值
        assertTrue("mobile_chrome_title_margin_dp" in kept)
        // 新备份三键齐全：按备份值写，不清、不保留现值
        val keptNew = BackupRules.preservedPrefs(
            current,
            setOf(
                "mobile_chrome_center_dp", "mobile_chrome_top_center_dp",
                "mobile_chrome_bottom_center_dp", "mobile_chrome_params_top_margin_dp",
            ),
            setOf(BackupCategory.SETTINGS),
        )
        assertFalse("mobile_chrome_top_center_dp" in keptNew)
        assertFalse("mobile_chrome_bottom_center_dp" in keptNew)
        assertFalse("mobile_chrome_params_top_margin_dp" in keptNew)
        // 没勾设置类：整类不动，新键保留现值
        val keptUnselected = BackupRules.preservedPrefs(
            current, setOf("mobile_chrome_center_dp"), setOf(BackupCategory.APPEARANCE),
        )
        assertTrue("mobile_chrome_top_center_dp" in keptUnselected)
        assertTrue("mobile_chrome_params_top_margin_dp" in keptUnselected)
    }

    @Test fun historyLimitIsSettingsCategoryAndSurvivesUnselectedRestore() {
        // 历史上限是 LIBRARY 组注册表设置：备份分类归设置类（不是历史数据类），
        // 没勾设置类时保留现值，勾了但旧备份没写也保留（不冲回不限/默认值）
        val registry = Settings.all().associateBy { it.key }
        assertEquals(
            BackupCategory.SETTINGS,
            BackupRules.keyCategory(Settings.HISTORY_LIMIT.key, registry),
        )
        val current = mapOf<String, Any>(Settings.HISTORY_LIMIT.key to 300)
        assertTrue(
            Settings.HISTORY_LIMIT.key in BackupRules.preservedPrefs(
                current, emptySet(), setOf(BackupCategory.LIBRARY),
            ),
        )
        assertTrue(
            Settings.HISTORY_LIMIT.key in BackupRules.preservedPrefs(
                current, emptySet(), setOf(BackupCategory.SETTINGS),
            ),
        )
        // 备份里写了就按备份值，不保留现值
        assertFalse(
            Settings.HISTORY_LIMIT.key in BackupRules.preservedPrefs(
                current, setOf(Settings.HISTORY_LIMIT.key), setOf(BackupCategory.SETTINGS),
            ),
        )
    }

    @Test fun dataPrefixKeysNeedExactPrefix() {
        // 前缀键必须整段前缀命中：api_homex 不是 api_home_ 的条目，
        // 不凭相近名字混进备份/分类；空后缀仍算该前缀的键
        assertEquals(BackupCategory.SOURCES, BackupRules.dataCategory("api_home_"))
        assertNull(BackupRules.dataCategory("api_homex"))
        assertNull(BackupRules.dataKind("api_homex"))
        assertEquals(BackupCategory.SETTINGS, BackupRules.dataCategory("subtitle_source_某源"))
        assertNull(BackupRules.dataCategory("subtitle_sourceX某源"))
    }
}
