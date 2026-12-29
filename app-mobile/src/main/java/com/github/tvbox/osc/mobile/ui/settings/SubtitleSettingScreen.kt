package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.mobile.data.OnlineSubtitles

/** 设置页「字幕」入口副标题：已开启的在线字幕源数量 */
fun subtitleSubtitle(): String =
    "在线源 " + OnlineSubtitles.sources.count { OnlineSubtitles.enabled(it) } +
        "/" + OnlineSubtitles.sources.size

/**
 * 设置 → 字幕：在线字幕源开关（原在播放设置里，现独立成一级入口）。
 * 字幕样式、延时、副字幕在播放器字幕面板里调，跟着当前视频走，不在这里重复放。
 */
@Composable
fun SubtitleSettingScreen(onBack: () -> Unit) {
    SettingsPage(title = "字幕", onBack = onBack) {
        SettingsGroup(
            "在线字幕源",
            footer = "共 4 个可直接用的源，关掉的不参与搜索。字幕样式、延时和副字幕在播放器字幕面板里调。",
        ) {
            OnlineSubtitles.sources.forEachIndexed { index, source ->
                var on by remember(source.key) { mutableStateOf(OnlineSubtitles.enabled(source)) }
                SettingsSwitchRow(
                    title = source.name,
                    subtitle = null,
                    checked = on,
                    onCheckedChange = {
                        on = it
                        OnlineSubtitles.setEnabled(source, it)
                    },
                    divider = index != OnlineSubtitles.sources.lastIndex,
                )
            }
        }
    }
}
