package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.util.Settings

/**
 * 播放历史 / 我的收藏「影院」版式的显示开关，默认全开（和原来一样）。
 * 历史与收藏共用同一套，关掉大海报就直接是海报墙。
 */
object LibraryDisplayPrefs {
    var hero: Boolean
        get() = Settings.LIBRARY_HERO.get()
        set(value) { Settings.LIBRARY_HERO.put(value) }
    var heroAuto: Boolean
        get() = Settings.LIBRARY_HERO_AUTO.get()
        set(value) { Settings.LIBRARY_HERO_AUTO.put(value) }
    var shelf: Boolean
        get() = Settings.LIBRARY_SHELF.get()
        set(value) { Settings.LIBRARY_SHELF.put(value) }
    var stats: Boolean
        get() = Settings.LIBRARY_STATS.get()
        set(value) { Settings.LIBRARY_STATS.put(value) }
    var ambient: Boolean
        get() = Settings.LIBRARY_AMBIENT.get()
        set(value) { Settings.LIBRARY_AMBIENT.put(value) }
    /**
     * 海报墙比例三档，默认竖版。新键存档位序号；旧横版开关只作迁移来源
     * （新键没写过时，旧开关开 = 横版），写入时两键同步，旧备份恢复也不丢。
     */
    var posterRatio: LibraryPosterRatio
        get() {
            val stored = Settings.LIBRARY_POSTER_RATIO.get()
            if (stored in LibraryPosterRatio.entries.indices) return LibraryPosterRatio.entries[stored]
            return if (Settings.LIBRARY_LANDSCAPE_POSTER.get()) {
                LibraryPosterRatio.Landscape
            } else {
                LibraryPosterRatio.Portrait
            }
        }
        set(value) {
            Settings.LIBRARY_POSTER_RATIO.put(value.ordinal)
            Settings.LIBRARY_LANDSCAPE_POSTER.put(value == LibraryPosterRatio.Landscape)
        }

    fun summary(): String {
        val on = listOf(hero, heroAuto, shelf, stats, ambient).count { it }
        return (if (on == 5) "全部开启" else "已开启 $on/5") + " · 海报" + posterRatio.label
    }
}

/** 海报墙比例：竖版 0.75 / 1.49（横版封面常用）/ 横版 16:9，居中裁切不拉伸 */
enum class LibraryPosterRatio(val ratio: Float, val label: String) {
    Portrait(0.75f, "竖版 0.75"),
    Wide149(1.49f, "1.49"),
    Landscape(16f / 9f, "横版 16:9"),
}

/** 设置 → 历史与收藏：大海报等版式功能逐个开关 */
@Composable
fun LibrarySettingScreen(onBack: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var showReset by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    SettingsPage(
        title = "历史与收藏",
        onBack = onBack,
        actions = { SettingsTopAction("恢复默认", onClick = { showReset = true }) },
    ) {
        SettingsResetConfirm(
            showReset, "恢复默认历史与收藏版式",
            "只恢复本页的大海报、自动轮播、海报比例、横向货架、观看统计和氛围背景；历史和收藏数据不受影响。",
            { showReset = false },
        ) {
            // 只写本页六项的注册表默认值，不整组删键：LIBRARY 组里还有本页外的历史合并等键
            LibraryDisplayPrefs.hero = true
            LibraryDisplayPrefs.heroAuto = true
            LibraryDisplayPrefs.posterRatio = LibraryPosterRatio.Portrait
            LibraryDisplayPrefs.shelf = true
            LibraryDisplayPrefs.stats = true
            LibraryDisplayPrefs.ambient = true
            tick++
            com.github.tvbox.osc.mobile.ui.AppToast.show(context, "已恢复默认")
        }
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
            SettingsBlock(
                title = "海报比例",
                hint = "海报墙的宽高比，居中裁切不拉伸，比例越宽列数越少；历史页顶栏按钮也可切换",
            ) {
                SettingsChoices(
                    LibraryPosterRatio.entries.map { it to it.label },
                    LibraryDisplayPrefs.posterRatio.also { tick },
                    { LibraryDisplayPrefs.posterRatio = it; tick++ },
                )
            }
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
