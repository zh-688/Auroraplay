package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.data.HawkKeys

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.orhanobut.hawk.Hawk

/**
 * 播放历史 / 我的收藏「影院」版式的显示开关，默认全开（和原来一样）。
 * 历史与收藏共用同一套，关掉大海报就直接是海报墙。
 */
object LibraryDisplayPrefs {
    var hero: Boolean
        get() = Hawk.get(HawkKeys.LIBRARY_HERO, true)
        set(value) { Hawk.put(HawkKeys.LIBRARY_HERO, value) }
    var heroAuto: Boolean
        get() = Hawk.get(HawkKeys.LIBRARY_HERO_AUTO, true)
        set(value) { Hawk.put(HawkKeys.LIBRARY_HERO_AUTO, value) }
    var shelf: Boolean
        get() = Hawk.get(HawkKeys.LIBRARY_SHELF, true)
        set(value) { Hawk.put(HawkKeys.LIBRARY_SHELF, value) }
    var stats: Boolean
        get() = Hawk.get(HawkKeys.LIBRARY_STATS, true)
        set(value) { Hawk.put(HawkKeys.LIBRARY_STATS, value) }
    var ambient: Boolean
        get() = Hawk.get(HawkKeys.LIBRARY_AMBIENT, true)
        set(value) { Hawk.put(HawkKeys.LIBRARY_AMBIENT, value) }
    /** 海报墙横版海报（16:9 居中裁切），默认竖版 */
    var landscapePoster: Boolean
        get() = Hawk.get(HawkKeys.LIBRARY_LANDSCAPE_POSTER, false)
        set(value) { Hawk.put(HawkKeys.LIBRARY_LANDSCAPE_POSTER, value) }

    fun summary(): String {
        val on = listOf(hero, heroAuto, shelf, stats, ambient).count { it }
        return if (on == 5) "全部开启" else "已开启 $on/5"
    }
}

/** 设置 → 历史与收藏：大海报等版式功能逐个开关 */
@Composable
fun LibrarySettingScreen(onBack: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }

    SettingsPage(title = "历史与收藏", onBack = onBack) {
        SettingsGroup(
            "版式",
            footer = "播放历史和我的收藏共用这套开关。关掉大海报后，进页面直接是海报墙；" +
                "搜索、管理、删除不受影响。",
        ) {
            SettingsSwitchRow(
                title = "大海报主视觉",
                subtitle = "页面顶部的大海报、片名和继续播放按钮",
                checked = LibraryDisplayPrefs.hero.also { tick },
                onCheckedChange = { LibraryDisplayPrefs.hero = it; tick++ },
            )
            SettingsSwitchRow(
                title = "大海报自动轮播",
                subtitle = "每 8 秒自动换一部，关掉后手动滑动切换",
                checked = LibraryDisplayPrefs.heroAuto.also { tick },
                onCheckedChange = { LibraryDisplayPrefs.heroAuto = it; tick++ },
                enabled = LibraryDisplayPrefs.hero,
            )
            SettingsSwitchRow(
                title = "横版海报",
                subtitle = "海报墙改成 16:9 横版，居中裁切不拉伸，列数随之减少",
                checked = LibraryDisplayPrefs.landscapePoster.also { tick },
                onCheckedChange = { LibraryDisplayPrefs.landscapePoster = it; tick++ },
            )
            SettingsSwitchRow(
                title = "横向货架",
                subtitle = "历史的「继续观看」宽卡、收藏的「片库」站源合集",
                checked = LibraryDisplayPrefs.shelf.also { tick },
                onCheckedChange = { LibraryDisplayPrefs.shelf = it; tick++ },
                divider = false,
            )
        }
        SettingsGroup("信息与氛围") {
            SettingsSwitchRow(
                title = "观看统计",
                subtitle = "本周看过、累计观看等数字",
                checked = LibraryDisplayPrefs.stats.also { tick },
                onCheckedChange = { LibraryDisplayPrefs.stats = it; tick++ },
            )
            SettingsSwitchRow(
                title = "氛围背景",
                subtitle = "整页铺一层焦点海报的模糊氛围色",
                checked = LibraryDisplayPrefs.ambient.also { tick },
                onCheckedChange = { LibraryDisplayPrefs.ambient = it; tick++ },
                divider = false,
            )
        }
    }
}
