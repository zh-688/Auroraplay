package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.AppToast

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuStyleEditor
import com.github.tvbox.osc.mobile.ui.danmaku.danmakuStyleSubtitle
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuEffectsSettings
import com.github.tvbox.osc.mobile.ui.danmaku.rememberDanmakuStyleState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** 弹幕的二级页：枢纽页只放分组入口，细项都在各自页面里（同播放设置） */
private enum class DanmakuSection { Hub, Style, Effects, Service }

/** 设置 → 弹幕：枢纽（外观 / 播放与提示 / 服务）+ 二级页；原播放设置里的弹幕提示、逐帧引擎、集号匹配一并收进来，不再两处重复 */
@Composable
fun DanmakuStyleSettingScreen(onBack: () -> Unit, onOpenEpisodeRules: () -> Unit = {}) {
    val state = rememberDanmakuStyleState()
    var section by remember { mutableStateOf(DanmakuSection.Hub) }
    // 枢纽页滚动位置上提到这一层：进二级页再返回不回顶部（同播放设置）
    val hubScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    var danmakuToast by remember { mutableStateOf(com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.danmakuToast) }
    var frameDanmaku by remember { mutableStateOf(DanmuHelper.useFrameEngine()) }
    androidx.activity.compose.BackHandler(enabled = section != DanmakuSection.Hub) {
        section = DanmakuSection.Hub
    }

    when (section) {
        DanmakuSection.Hub -> SettingsPage(
            title = "弹幕",
            onBack = onBack,
            scrollState = hubScrollState,
        ) {
            SettingsGroup("外观") {
                SettingsRow(
                    title = "弹幕样式",
                    icon = Icons.Rounded.TextFields,
                    iconColor = SettingsTint.Pink,
                    subtitle = danmakuStyleSubtitle(),
                    onClick = { section = DanmakuSection.Style },
                )
                SettingsRow(
                    title = "特效弹幕",
                    icon = Icons.Rounded.AutoAwesome,
                    iconColor = SettingsTint.Purple,
                    subtitle = if (DanmuHelper.isEffectEnabled()) {
                        "已开启 · 每${DanmuHelper.getEffectStep()}条挑1条带皮肤"
                    } else {
                        "已关闭"
                    },
                    onClick = { section = DanmakuSection.Effects },
                    divider = false,
                )
            }
            SettingsGroup("播放与提示") {
                SettingsSwitchRow(
                    title = "弹幕提示",
                    icon = Icons.Rounded.Subtitles,
                    iconColor = SettingsTint.Pink,
                    subtitle = "关闭后弹幕加载、搜索、自动匹配、连接等提示都不再弹出",
                    checked = danmakuToast,
                    onCheckedChange = {
                        danmakuToast = it
                        com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.danmakuToast = it
                    },
                )
                SettingsSwitchRow(
                    title = "逐帧弹幕引擎",
                    subtitle = "跟随屏幕刷新逐帧绘制，高刷屏更顺滑；关闭改用旧引擎，下次打开播放器生效",
                    checked = frameDanmaku,
                    onCheckedChange = {
                        frameDanmaku = it
                        DanmuHelper.setFrameEngine(it)
                    },
                )
                SettingsRow(
                    title = "集号匹配规则",
                    icon = Icons.Rounded.Tag,
                    iconColor = SettingsTint.Indigo,
                    subtitle = "自定义正则 + 预制规则 + 自动兜底，弹幕自动匹配靠它认集号",
                    onClick = onOpenEpisodeRules,
                    divider = false,
                )
            }
            SettingsGroup("服务") {
                SettingsRow(
                    title = "弹幕服务",
                    icon = Icons.Rounded.Link,
                    iconColor = SettingsTint.Blue,
                    subtitle = (if (DanmakuServiceConfig.danmakuShellAvailable) "壳子已填写" else "壳子未配置") +
                        " · LogVar ${LogvarSources.load().size} 个地址",
                    onClick = { section = DanmakuSection.Service },
                    divider = false,
                )
            }
        }

        DanmakuSection.Style -> SettingsPage(
            title = "弹幕样式",
            onBack = { section = DanmakuSection.Hub },
            intro = "配色、色池、渐变、字体和描边；正在播放的弹幕下次重绘时生效，播放器弹幕面板里也能改。",
            actions = { SettingsTopAction("恢复默认", onClick = { state.reset() }) },
        ) {
        SettingsGroup {
            SettingsBlock(divider = false) {
                DanmakuStyleEditor(state, showReset = false)
            }
        }
        }

        DanmakuSection.Effects -> SettingsPage(
            title = "特效弹幕",
            onBack = { section = DanmakuSection.Hub },
        ) {
        SettingsGroup("特效弹幕", footer = "特效就是普通的滚动弹幕，只是多了层皮肤：轨道、字号、速度和透明度都跟其他弹幕一致，按条数抽取。徽章用详情页已经缓存的演员头像。") {
            SettingsBlock(divider = false) {
                DanmakuEffectsSettings(showReset = true)
            }
        }
        }

        DanmakuSection.Service -> SettingsPage(
            title = "弹幕服务",
            onBack = { section = DanmakuSection.Hub },
        ) {
            DanmakuShellGroup()
            LogvarSourceManager()
        }
    }
}

/** 壳子弹幕地址：离开页面时自动保存，「测试连接」前也先保存 */
@Composable
private fun DanmakuShellGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var value by rememberSaveable { mutableStateOf(DanmakuServiceConfig.danmakuShellBase) }
    var testing by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(value)

    fun save(): Boolean {
        val text = latest.trim()
        if (text.isNotEmpty() && !text.startsWith("http://") && !text.startsWith("https://")) {
            AppToast.show(context, "服务地址要以 http:// 或 https:// 开头")
            return false
        }
        DanmakuServiceConfig.danmakuShellBase = text
        return true
    }
    DisposableEffect(Unit) { onDispose { save() } }

    SettingsGroup("壳子弹幕（作者非公开版）", footer = "仅适用于作者非公开版的弹幕服务，不兼容 LogVar。LogVar 地址请在下方「LogVar 弹幕地址」中添加。留空表示不启用此服务。") {
        SettingsRow(
            title = "壳子弹幕地址",
            subtitle = "作者非公开版专用，此处不填写 LogVar 地址",
            icon = Icons.Rounded.Subtitles,
            iconColor = SettingsTint.Pink,
            trailing = {
                if (value.isNotBlank()) SettingsBadge("已填写") else SettingsBadge("未配置", color = scheme.onSurfaceVariant)
            },
        )
        SettingsBlock(divider = false) {
            SettingsTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = "http://",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (testing) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = settingsAccent())
                    Spacer(Modifier.width(8.dp))
                    Text("测试中…", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
                } else {
                    SettingsTopAction("测试连接", enabled = value.isNotBlank(), onClick = {
                        if (save()) {
                            testing = true
                            scope.launch {
                                val ok = pingShell(DanmakuServiceConfig.danmakuShellBase)
                                testing = false
                                AppToast.show(context, if (ok) "壳子弹幕服务连接正常" else "壳子弹幕服务连接失败")
                            }
                        }
                    })
                }
            }
        }
    }
}

/** 壳子弹幕没有 /health，直接探测一次搜索请求，HTTP 通即算可用 */
private suspend fun pingShell(base: String): Boolean = withContext(Dispatchers.IO) {
    if (base.isBlank()) return@withContext false
    try {
        val connection = URL("${base.trimEnd('/')}/search?source=爱&key=test").openConnection() as HttpURLConnection
        connection.connectTimeout = 5000
        connection.readTimeout = 5000
        connection.requestMethod = "GET"
        val ok = connection.responseCode in 200..499
        connection.disconnect()
        ok
    } catch (e: Exception) {
        false
    }
}
