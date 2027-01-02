package com.github.tvbox.osc.util

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** 设置注册表完整性：键名不重复、默认值在范围内、恢复全部覆盖面不回退。 */
class SettingsRegistryTest {

    @Test
    fun keysAreUnique() {
        val keys = Settings.all().map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun defaultsWithinRangeAndType() {
        for (setting in Settings.all()) {
            val value = setting.defaultValue ?: continue
            assertTrue(
                "${setting.key} default type",
                setting.type.isInstance(value) ||
                    (value is List<*> && setting.type == List::class.java),
            )
            if (value is Number) {
                setting.min?.let { assertTrue("${setting.key} >= min", value.toDouble() >= it) }
                setting.max?.let { assertTrue("${setting.key} <= max", value.toDouble() <= it) }
            }
        }
    }

    @Test
    fun playRenderDefaultIsSurfaceView() {
        // 历史冲突：core 侧默认 0（TextureView）靠启动播种 1 盖住；
        // 注册表统一为 1（SurfaceView），与播放设置页和旧播种一致。
        assertEquals(1, Settings.PLAY_RENDER.defaultValue)
    }

    @Test
    fun byKeyByGroupAndResettableShareTheSameRegistry() {
        // 备份（byKey 查类型/分类）、各页恢复默认（byGroup）、恢复全部（resettable）
        // 与带类型入口读写共用 all() 这一份定义，不再各自拼清单。
        assertEquals(Settings.all().size, Settings.byKey().size)
        for (setting in Settings.all()) {
            assertEquals(setting, Settings.byKey()[setting.key])
            assertTrue(setting in Settings.byGroup(setting.group))
        }
        val grouped = Setting.Group.entries.flatMap { Settings.byGroup(it) }
        assertEquals(Settings.all().size, grouped.size)
        assertEquals(Settings.all().toSet(), grouped.toSet())
        assertEquals(
            Settings.all().filter { it.group.inResetAll }.toSet(),
            Settings.resettable().toSet(),
        )
        // 多组并查不重复（字幕样式+延时恢复默认走这条）
        val two = Settings.byGroup(Setting.Group.SUBTITLE_STYLE, Setting.Group.SUBTITLE_DELAY)
        assertEquals(two.size, two.toSet().size)
    }

    @Test
    fun resetAllCoversSettingGroupsButNotDataGroups() {
        val inResetAll = Settings.all().filter { it.group.inResetAll }
        // 播放/字幕/弹幕/外观/缓存/日志等设置组都在恢复全部内
        for (group in listOf(
            Setting.Group.PLAYBACK, Setting.Group.SUBTITLE_STYLE, Setting.Group.SUBTITLE_DELAY,
            Setting.Group.DANMAKU_STYLE, Setting.Group.DANMAKU_DISPLAY, Setting.Group.DANMAKU_EFFECTS,
            Setting.Group.APPEARANCE, Setting.Group.HOME_TOP, Setting.Group.LIBRARY,
            Setting.Group.BROWSE, Setting.Group.CACHE, Setting.Group.LOG,
        )) {
            assertTrue("$group in resetAll", inResetAll.any { it.group == group })
        }
        // 壁纸/服务地址/网络/状态不进恢复全部
        for (group in listOf(
            Setting.Group.WALLPAPER, Setting.Group.SERVICE,
            Setting.Group.NETWORK, Setting.Group.STATE,
        )) {
            assertTrue("$group not in resetAll", inResetAll.none { it.group == group })
        }
    }

    @Test
    fun chromeMarginSplitKeysRegisteredInPlaybackGroup() {
        // 上/下中心 + 参数上边距进注册表：备份导出、恢复默认、完整性校验自动覆盖；
        // 旧单值中心距离保留登记，旧备份恢复靠它播种。
        val byKey = Settings.byKey()
        for ((key, default) in listOf(
            "mobile_chrome_center_dp" to 20,
            "mobile_chrome_top_center_dp" to 20,
            "mobile_chrome_bottom_center_dp" to 20,
            "mobile_chrome_params_top_margin_dp" to 54,
            "mobile_chrome_title_top_margin_dp" to 10,
        )) {
            val setting = byKey[key]
            assertTrue("$key 已登记", setting != null)
            assertEquals(Setting.Group.PLAYBACK, setting!!.group)
            assertEquals(default, setting.defaultValue)
            assertTrue(setting in Settings.byGroup(Setting.Group.PLAYBACK))
            assertTrue(setting in Settings.resettable())
        }
        assertEquals(12.0, byKey.getValue("mobile_chrome_top_center_dp").min!!, 0.0)
        assertEquals(36.0, byKey.getValue("mobile_chrome_bottom_center_dp").max!!, 0.0)
        assertEquals(40.0, byKey.getValue("mobile_chrome_params_top_margin_dp").min!!, 0.0)
        assertEquals(88.0, byKey.getValue("mobile_chrome_params_top_margin_dp").max!!, 0.0)
        assertEquals(0.0, byKey.getValue("mobile_chrome_title_top_margin_dp").min!!, 0.0)
        assertEquals(40.0, byKey.getValue("mobile_chrome_title_top_margin_dp").max!!, 0.0)
    }

    @Test
    fun logvarSourcesRegisteredAsServiceStringOrNull() {
        // 漏登记补录：键名逐字不变，默认 null = 未设过（按旧单地址播种，与旧裸键读一致）；
        // SERVICE 组不进恢复全部，备份分类与旧数据键同为设置类。
        val setting = Settings.byKey()["mobile_logvar_sources"]
        assertTrue("mobile_logvar_sources 已登记", setting != null)
        assertEquals(Settings.DANMAKU_LOGVAR_SOURCES, setting)
        assertEquals(Setting.Group.SERVICE, setting!!.group)
        assertEquals(String::class.java, setting.type)
        assertNull(setting.defaultValue)
        assertTrue(setting in Settings.byGroup(Setting.Group.SERVICE))
        assertTrue(setting !in Settings.resettable())
    }

    @Test
    fun clampHandlesNaNAndInfinity() {
        // NaN 与任何数比较都是假，Math.max/min 夹不住：坏值回注册表默认值，
        // 不一路传到滑杆/播放参数；无范围的小数设置同理
        val ranged = Setting.floatNum("k", 1.5f, 0f, 2f, Setting.Group.PLAYBACK)
        assertEquals(1.5f, ranged.clamp(Float.NaN), 0f)
        assertEquals(2f, ranged.clamp(Float.POSITIVE_INFINITY), 0f)
        assertEquals(0f, ranged.clamp(Float.NEGATIVE_INFINITY), 0f)
        val unranged = Setting.floatNum("k", 0.25f, Setting.Group.PLAYBACK)
        assertEquals(0.25f, unranged.clamp(Float.NaN), 0f)
        assertEquals(0.5f, unranged.clamp(0.5f), 0f)
    }

    @Test
    fun subtitleDelaysClampToPlusMinusTenSeconds() {
        // 主/副字幕延时各自独立、绝对值语义，注册范围 ±10s：
        // 滑条/备份写进越界值也夹回范围内，默认 0
        for (setting in listOf(Settings.SUB_DELAY, Settings.SUB_SECONDARY_DELAY)) {
            assertEquals(0L, setting.defaultValue)
            assertEquals(Setting.Group.SUBTITLE_DELAY, setting.group)
            assertEquals(10_000L, setting.clamp(20_000L))
            assertEquals(-10_000L, setting.clamp(-20_000L))
            assertEquals(500L, setting.clamp(500L))
        }
        assertTrue(Settings.SUB_DELAY.key != Settings.SUB_SECONDARY_DELAY.key)
    }

    @Test
    fun productionCodeUsesTypedSettingEntryNotPrefsFacade() {
        // 守卫：注册表设置一律 Settings.X.get()/put(v)/delete()/isSet()，
        // 不许再写 Prefs.get(Settings.X) 旧门面形式（裸键数据读写不受影响）。
        val root = generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "settings.gradle").isFile && File(it, "core/src/main").isDirectory }
        if (root == null) {
            fail("找不到仓库根目录，守卫测试无法扫描生产源码")
            return
        }
        val legacy = Regex("""Prefs\.(get|put|delete|contains)\s*(<[^>]*>)?\s*\(\s*Settings\.""")
        val offenders = mutableListOf<String>()
        for (module in listOf("app-mobile", "core")) {
            File(root, "$module/src/main").walkTopDown()
                .filter { it.isFile && (it.extension == "kt" || it.extension == "java") }
                .forEach { file ->
                    file.readLines().forEachIndexed { index, line ->
                        if (legacy.containsMatchIn(line)) {
                            offenders += "${file.relativeTo(root).path}:${index + 1}: ${line.trim()}"
                        }
                    }
                }
        }
        assertTrue("仍有旧门面调用:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
