package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.data.HawkKeys

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs
import com.orhanobut.hawk.Hawk

/**
 * 设置 → 播放设置 → 播放参数：总开关 + 每一行独立开关，自由选择显示哪些。
 * 改动即时生效，正在播放的画面左上角参数块随之增减。
 */
@Composable
fun PlaybackParamsSettingScreen(onBack: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var fontSize by remember { mutableIntStateOf(Hawk.get<Int>(HawkKeys.OSD_FONT, 12).coerceIn(8, 24)) }

    SettingsPage(title = "播放参数", onBack = onBack) {
        SettingsGroup(
            footer = "播放时在画面左上角显示选中的参数，控件显隐时都显示；" +
                "播放器「更多设置 → 屏显」里也能开关总开关。码率优先轨道声明值，无声明时分片实测兜底。",
        ) {
            SettingsSwitchRow(
                title = "显示播放参数",
                subtitle = "总开关，关掉整块不显示，逐行选择保留",
                checked = PlaybackPrefs.paramsOsdOn.also { tick },
                onCheckedChange = {
                    PlaybackPrefs.paramsOsdOn = it
                    tick++
                },
                divider = false,
            )
        }

        SettingsGroup("显示哪些行") {
            val rows = PlaybackPrefs.ParamRow.entries
            rows.forEachIndexed { index, row ->
                SettingsSwitchRow(
                    title = row.label,
                    checked = PlaybackPrefs.paramRowVisible(row).also { tick },
                    onCheckedChange = {
                        PlaybackPrefs.setParamRowVisible(row, it)
                        tick++
                    },
                    divider = index != rows.lastIndex,
                )
            }
        }

        SettingsGroup("字号", footer = "与播放器「更多设置 → 屏显」的字号共用，下次打开播放器生效。") {
            SettingsBlock(divider = false) {
                SettingsSlider(
                    title = "参数字号",
                    valueLabel = "$fontSize",
                    value = fontSize.toFloat(),
                    onValueChange = {
                        fontSize = ((it / 2).toInt() * 2).coerceIn(8, 24)
                        Hawk.put(HawkKeys.OSD_FONT, fontSize)
                    },
                    range = 8f..24f,
                    steps = 7,
                )
            }
        }
    }
}
