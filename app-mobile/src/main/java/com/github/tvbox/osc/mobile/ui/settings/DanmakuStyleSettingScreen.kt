package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.AppToast

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Tune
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
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuColorSwitches
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuDisplaySliders
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuStylePreview
import com.github.tvbox.osc.mobile.ui.danmaku.rememberDanmakuStyleState
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import com.github.tvbox.osc.mobile.data.executeCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** 弹幕的二级页：枢纽页只放分组入口，细项都在各自页面里（同播放设置） */
private enum class DanmakuSection { Hub, Style, Effects, Display, Service }

/** 设置 → 弹幕：枢纽（外观 / 播放与提示 / 服务）+ 二级页；原播放设置里的弹幕提示、集号匹配一并收进来，不再两处重复 */
@Composable
fun DanmakuStyleSettingScreen(onBack: () -> Unit, onOpenEpisodeRules: () -> Unit = {}) {
    val state = rememberDanmakuStyleState()
    val context = LocalContext.current
    var section by remember { mutableStateOf(DanmakuSection.Hub) }
    // 枢纽页滚动位置上提到这一层：进二级页再返回不回顶部（同播放设置）
    val hubScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    var danmakuToast by remember { mutableStateOf(com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.danmakuToast) }
    var danmakuOn by remember { mutableStateOf(DanmuHelper.isOpen()) }
    var showResetHub by remember { mutableStateOf(false) }
    var showResetStyle by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = section != DanmakuSection.Hub) {
        section = DanmakuSection.Hub
    }

    SettingsResetConfirm(showResetHub, "恢复默认弹幕", "恢复弹幕样式、显示（行数/字号/速度/不透明度/描边）、特效、开关、提示和时延；服务地址和集号规则不受影响。", { showResetHub = false }) {
        // 显示组整组删键（含弹幕开关、提示、时延），特效走 DanmuHelper 顺带刷样式缓存
        Settings.resetGroups(Setting.Group.DANMAKU_DISPLAY)
        DanmuHelper.resetEffects()
        state.reset()
        danmakuOn = DanmuHelper.isOpen()
        danmakuToast = com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.danmakuToast
        AppToast.show(context, "已恢复弹幕默认")
    }
    SettingsResetConfirm(showResetStyle, "恢复默认弹幕样式", "只恢复配色、色池、渐变、字体和描边。", { showResetStyle = false }) {
        state.reset(); AppToast.show(context, "已恢复弹幕样式默认")
    }
    SettingsSectionTransition(section, DanmakuSection.Hub) { currentSection ->
    when (currentSection) {
        DanmakuSection.Hub -> SettingsPage(
            title = "弹幕",
            onBack = onBack,
            scrollState = hubScrollState,
            actions = { SettingsTopAction("恢复默认", onClick = { showResetHub = true }) },
        ) {
            SettingsGroup("开关与提示") {
                SettingsSwitchRow(
                    title = "弹幕开关",
                    icon = Icons.Rounded.Subtitles,
                    iconColor = SettingsTint.Teal,
                    subtitle = "播放时默认开/关弹幕，播放器里也能切换",
                    checked = danmakuOn,
                    onCheckedChange = {
                        danmakuOn = it
                        DanmuHelper.setOpen(it)
                    },
                )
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
                SettingsRow(
                    title = "集号匹配规则",
                    icon = Icons.Rounded.Tag,
                    iconColor = SettingsTint.Indigo,
                    subtitle = "自定义正则 + 预制规则 + 自动兜底，弹幕自动匹配靠它认集号",
                    onClick = onOpenEpisodeRules,
                    divider = false,
                )
            }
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
                )
                SettingsRow(
                    title = "弹幕显示",
                    icon = Icons.Rounded.Tune,
                    iconColor = SettingsTint.Teal,
                    subtitle = "${DanmuHelper.getMaxLine()} 行 · 字号 ${(DanmuHelper.getSizeScale() * 100).roundToInt()}% · 时长 ${(DanmuHelper.getSpeed() * 100).roundToInt()}%",
                    onClick = { section = DanmakuSection.Display },
                    divider = false,
                )
            }
            SettingsGroup("服务") {
                SettingsRow(
                    title = "弹幕服务",
                    icon = Icons.Rounded.Link,
                    iconColor = SettingsTint.Blue,
                    subtitle = (if (DanmakuServiceConfig.danmakuShellAvailable) "专用服务已填写" else "专用服务未配置") +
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
            actions = { SettingsTopAction("恢复默认", onClick = { showResetStyle = true }) },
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
                DanmakuEffectsSettings(showReset = true, inset = false)
            }
        }
        }

        DanmakuSection.Display -> DanmakuDisplayPage(state) { section = DanmakuSection.Hub }

        DanmakuSection.Service -> SettingsPage(
            title = "弹幕服务",
            onBack = { section = DanmakuSection.Hub },
        ) {
            DanmakuShellGroup()
            LogvarSourceManager()
        }
    }
    }
}

/** 作者专用弹幕服务地址：离开页面时自动保存，「测试连接」前也先保存 */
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
        if (value != text) value = text
        return true
    }
    DisposableEffect(Unit) { onDispose { save() } }

    SettingsGroup("作者专用弹幕服务", footer = "这是作者自用的弹幕服务地址，普通用户不用填，留空即可。它和 LogVar 不兼容，LogVar 地址在下方添加。") {
        SettingsRow(
            title = "服务地址",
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
                                AppToast.show(context, if (ok) "专用弹幕服务连接正常" else "专用弹幕服务连接失败")
                            }
                        }
                    })
                }
            }
        }
    }
}

/** 作者专用弹幕服务没有 /health，直接探测一次搜索请求，HTTP 通即算可用 */
private suspend fun pingShell(base: String): Boolean = withContext(Dispatchers.IO) {
    if (base.isBlank()) return@withContext false
    try {
        val url = base.trimEnd('/').toHttpUrlOrNull()?.newBuilder()
            ?.addPathSegment("search")
            ?.addQueryParameter("source", "爱")
            ?.addQueryParameter("key", "test")
            ?.build() ?: return@withContext false
        // 从默认客户端派生（代理/DNS 继承），5 秒超时，协程取消时断开
        val client = com.github.tvbox.osc.util.OkGoHelper.getDefaultClient().newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        client.newCall(okhttp3.Request.Builder().url(url).get().build())
            .executeCancellable { response -> response.code in 200..499 }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }
}

/**
 * 设置 → 弹幕 → 显示：播放器弹幕设置面板的显示项收进来（随机/渐变色、行数、
 * 字号、速度、不透明度、描边、时延），与播放器共用 DanmakuDisplayControls
 * 和 DanmuHelper 同一状态源。粘性预览边调边看（字号/不透明度/描边实时反映）。
 */
@Composable
private fun DanmakuDisplayPage(
    state: com.github.tvbox.osc.mobile.ui.danmaku.DanmakuStyleState,
    onBack: () -> Unit,
) {
    var lines by remember { mutableStateOf(DanmuHelper.getMaxLine()) }
    var scale by remember { mutableStateOf(DanmuHelper.getSizeScale()) }
    var speed by remember { mutableStateOf(DanmuHelper.getSpeed()) }
    var alpha by remember { mutableStateOf(DanmuHelper.getAlpha()) }
    var stroke by remember { mutableStateOf(DanmuHelper.getStroke()) }
    var offsetMinutes by remember {
        mutableStateOf(Settings.DANMAKU_OFFSET.get() / 60_000f)
    }

    fun commit() {
        DanmuHelper.setMaxLine(lines)
        DanmuHelper.setSizeScale(scale)
        DanmuHelper.setSpeed(speed)
        DanmuHelper.setAlpha(alpha)
        DanmuHelper.setStroke(stroke)
    }

    SettingsPage(
        title = "弹幕显示",
        onBack = onBack,
        intro = "与播放器弹幕设置面板同一套，改完两边同步；正在播放的弹幕下次重绘时生效。",
        aside = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "实时预览",
                    fontSize = AppType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
                DanmakuStylePreview(
                    state,
                    lines = lines,
                    scale = scale,
                    speed = speed,
                    alpha = alpha,
                    stroke = stroke.toFloat(),
                )
            }
        },
        stickyAside = true,
    ) {
        SettingsGroup("配色") {
            SettingsBlock(divider = false) {
                DanmakuColorSwitches(state, inset = false)
            }
        }
        SettingsGroup("显示") {
            SettingsBlock(divider = false) {
                DanmakuDisplaySliders(
                    lines = lines,
                    scale = scale,
                    speed = speed,
                    alpha = alpha,
                    stroke = stroke,
                    onChange = { l, sc, sp, a, st ->
                        lines = l; scale = sc; speed = sp; alpha = a; stroke = st
                        commit()
                    },
                    onCommit = { commit() },
                    inset = false,
                )
            }
        }
        SettingsGroup(
            "时延",
            footer = "整体平移弹幕时间，正值提前、负值延后；与播放器「弹幕时延」同一设置，下次装载弹幕时生效。",
        ) {
            SettingsBlock(divider = false) {
                SettingsSlider(
                    title = "弹幕时延",
                    valueLabel = formatDanmakuOffset(offsetMinutes),
                    value = offsetMinutes,
                    range = -120f..120f,
                    steps = 2399,
                    onValueChange = { offsetMinutes = it },
                    onValueChangeFinished = {
                        Settings.DANMAKU_OFFSET.put((offsetMinutes * 60_000f).toLong())
                    },
                )
            }
        }
    }
}

private fun formatDanmakuOffset(minutes: Float): String {
    val totalSeconds = kotlin.math.round(minutes * 60f).toInt()
    if (totalSeconds == 0) return "无"
    val absSeconds = kotlin.math.abs(totalSeconds)
    val label = if (absSeconds >= 60) {
        "${absSeconds / 60}分${if (absSeconds % 60 == 0) "" else "${absSeconds % 60}秒"}"
    } else {
        "${absSeconds}秒"
    }
    return if (totalSeconds > 0) "提前 $label" else "延后 $label"
}
