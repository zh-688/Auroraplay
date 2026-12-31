package com.github.tvbox.osc.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
}
