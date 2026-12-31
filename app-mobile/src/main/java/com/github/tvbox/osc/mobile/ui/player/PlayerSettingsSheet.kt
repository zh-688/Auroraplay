package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.ClipData
import android.content.ClipboardManager
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext

internal enum class SettingsPage { Root, Sleep, Url, Repeat, Skip, LongPressSpeed, BottomProgress, PlayerInfo, OsdPosition }

/**
 * 「更多设置」面板：子项在同一个面板里下钻，不再叠 alert。
 */
@Composable
internal fun PlayerSettingsPanel(
    session: PlayerSession,
    fullscreen: Boolean,
    onOpen: (PlayerSheet) -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleOrientation: () -> Unit,
    onDismiss: () -> Unit,
    maxPanelHeight: Dp? = null,
    anchorTop: Dp? = null,
    visible: Boolean = true,
    /** 面板互换淡出期间的旧面板不拦截返回键 */
    backEnabled: Boolean = true,
) {
    var page by remember { mutableStateOf(SettingsPage.Root) }
    // 屏显位置下钻页正在给哪一项选角
    var osdPositionItem by remember { mutableStateOf(PlaybackPrefs.OsdItem.TITLE) }
    val panelContext = LocalContext.current
    // targetSdk 33+ 通知运行时权限：开后台播放时申请；拒绝不拦后台播放，只是通知栏不显示媒体通知
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    val back: (() -> Unit)? = if (page == SettingsPage.Root) null else ({ page = SettingsPage.Root })
    // 系统返回先退回根页，不整层关面板；本 handler 在面板内层注册，优先于宿主的关面板 handler。
    // visible=false 是关闭动画期间，此时不拦截，返回键照常退出详情。
    BackHandler(enabled = visible && backEnabled && page != SettingsPage.Root) { page = SettingsPage.Root }

    // 子页下钻：与页面推入同一规范的方向性滑动
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            // 播放器面板内下钻归弹窗类：弹窗动画关时直接切换
            if (AppMotion.dialogOff) {
                androidx.compose.animation.ContentTransform(
                    androidx.compose.animation.EnterTransition.None,
                    androidx.compose.animation.ExitTransition.None,
                )
            } else if (targetState.ordinal > initialState.ordinal) {
                AppMotion.pageForward()
            } else {
                AppMotion.pageBackward()
            }
        },
        label = "settingsDrill",
    ) { current ->
        when (current) {
        SettingsPage.Root -> PlayerPanel(
            maxPanelHeight = maxPanelHeight,
            anchorTop = anchorTop,
            title = "更多设置",
            hideTitle = true,
            visible = visible,
            onDismiss = onDismiss,
        ) {
            PanelRow(
                title = "定时关闭",
                detail = if (session.sleepMinutes > 0) "${session.sleepMinutes} 分钟" else "未开启",
                icon = Icons.Rounded.HourglassTop,
            ) { page = SettingsPage.Sleep }
            PanelDivider()
            PanelRow("播放地址", icon = Icons.Rounded.Link) { page = SettingsPage.Url }
            PanelDivider()
            PanelRow("重载视频", icon = Icons.Rounded.Refresh) {
                session.reload()
                onDismiss()
            }

            PanelSection("快捷")
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (session.canMirror) PanelChip("左右翻转", session.mirrored) { session.toggleMirror() }
                if (session.canMirror) PanelChip("上下翻转", session.flipY) { session.toggleFlipY() }
                PanelChip("听视频", session.audioOnly) { session.toggleAudioOnly() }
                PanelChip("后台播放", session.backgroundPlayback) {
                    if (!session.backgroundPlayback &&
                        ContextCompat.checkSelfPermission(panelContext, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    session.toggleBackgroundPlayback()
                }
            }

            PanelRow("播放顺序", detail = session.repeat.label, icon = Icons.Rounded.Repeat) {
                page = SettingsPage.Repeat
            }
            PanelDivider()
            PanelRow("弹幕加载", icon = Icons.Rounded.CloudDownload) {
                onDismiss()
                onOpen(PlayerSheet.DanmakuSearch)
            }
            PanelDivider()
            PanelRow("弹幕设置", icon = Icons.Rounded.Settings) {
                onDismiss()
                onOpen(PlayerSheet.DanmakuSettings)
            }
            PanelDivider()
            PanelRow(
                title = "跳过片头片尾",
                detail = when {
                    session.skipIntro > 0 && session.skipOutro > 0 -> "${session.skipIntro}s / ${session.skipOutro}s"
                    session.skipIntro > 0 -> "${session.skipIntro}s"
                    session.skipOutro > 0 -> "${session.skipOutro}s"
                    else -> "未设置"
                },
                icon = Icons.Rounded.SkipNext,
            ) { page = SettingsPage.Skip }
            PanelDivider()
            PanelRow("长按倍速", detail = "${session.longPressSpeed}x", icon = Icons.Rounded.Speed) {
                page = SettingsPage.LongPressSpeed
            }

            PanelSection("屏显")
            // 每项一行：左开关、右位置，位置逐项单独选角；字号全局，单独一行不设位置。
            val osdRows = listOf(
                Triple(PlaybackPrefs.OsdItem.TIME, session.osdTime) { session.setOsd(time = !session.osdTime) },
                Triple(PlaybackPrefs.OsdItem.SPEED, session.osdSpeed) { session.setOsd(speed = !session.osdSpeed) },
                Triple(PlaybackPrefs.OsdItem.PROGRESS, session.osdProgress) { session.setOsd(progress = !session.osdProgress) },
                Triple(PlaybackPrefs.OsdItem.TITLE, session.osdTitle) { session.setOsd(title = !session.osdTitle) },
            )
            osdRows.forEach { (item, on, toggle) ->
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PanelChip(item.label, on) { toggle() }
                    Spacer(Modifier.weight(1f))
                    PanelChip(PlaybackPrefs.osdItemCorner(item).label, selected = false) {
                        osdPositionItem = item
                        page = SettingsPage.OsdPosition
                    }
                }
            }
            // 屏显字号滑轨（8-24，步进 1），与播放参数字号相互独立
            Column(Modifier.padding(horizontal = 8.dp)) {
                ProSettingSlider(
                    label = "屏显字号",
                    value = session.osdFontSize.toFloat(),
                    range = 8f..24f,
                    valueLabel = "${session.osdFontSize}",
                    onReset = { session.updateOsdFontSize(12) },
                    onChange = { session.updateOsdFontSize(kotlin.math.round(it).toInt()) },
                    onCommit = { session.updateOsdFontSize(kotlin.math.round(it).toInt()) },
                )
            }

            PanelRow(
                title = "迷你进度条展示",
                detail = when (session.bottomProgress) {
                    1 -> "仅全屏时隐藏"
                    2 -> "总是隐藏"
                    else -> "总是显示"
                },
                icon = Icons.Rounded.LinearScale,
            ) { page = SettingsPage.BottomProgress }

            PanelRow("音轨选择", detail = "${session.tracks(TrackKind.Audio).size} 条", icon = Icons.Rounded.Audiotrack) {
                onDismiss()
                onOpen(PlayerSheet.Audio)
            }
            PanelDivider()
            PanelRow("视轨选择", detail = "${session.tracks(TrackKind.Video).size} 条", icon = Icons.Rounded.VideoSettings) {
                onDismiss()
                onOpen(PlayerSheet.VideoTrack)
            }
            PanelDivider()
            PanelRow(
                title = "字幕选择",
                detail = if (session.subtitleOn) "已开启" else "关闭",
                icon = Icons.Rounded.Subtitles,
            ) {
                onDismiss()
                onOpen(PlayerSheet.Subtitle)
            }
            PanelDivider()
            PanelRow("字幕设置", detail = "字号、时间轴", icon = Icons.Rounded.TextFields) {
                onDismiss()
                onOpen(PlayerSheet.Subtitle)
            }
            PanelDivider()
            PanelRow("播放信息", icon = Icons.Rounded.Info) { page = SettingsPage.PlayerInfo }
            run {
                PanelDivider()
                PanelRow("播放与解码") { onDismiss(); onOpen(PlayerSheet.Engine) }
            }
        }

        SettingsPage.Sleep -> PlayerPanel("定时关闭", maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss) {
            val options = listOf(0 to "取消", 15 to "15 分钟", 30 to "30 分钟", 45 to "45 分钟", 60 to "60 分钟")
            options.forEachIndexed { index, (minutes, label) ->
                PanelRow(title = label, selected = session.sleepMinutes == minutes) {
                    session.setSleepTimer(minutes)
                    page = SettingsPage.Root
                }
                if (index != options.lastIndex) PanelDivider()
            }
        }

        SettingsPage.Url -> PlayerPanel("播放地址", subtitle = "点地址可复制", maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss) {
            val context = LocalContext.current
            val address = session.playerInfo().firstOrNull { it.first == "地址" }?.second.orEmpty()
            PanelInfo("影片", session.title)
            PanelDivider()
            CopyablePanelInfo("地址", address) {
                if (address.isNotBlank()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("播放地址", address))
                    AppToast.show(context, "播放地址已复制")
                }
            }
            val headers = session.requestHeaders()
            if (headers.isNotEmpty()) {
                PanelDivider()
                PanelInfo("请求头", "${headers.size} 项")
                headers.forEach { (key, value) -> PanelInfo(key, value) }
            }
        }

        SettingsPage.Repeat -> PlayerPanel("播放顺序", maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss) {
            RepeatMode.entries.forEachIndexed { index, mode ->
                PanelRow(title = mode.label, selected = session.repeat == mode) {
                    session.updateRepeat(mode)
                    page = SettingsPage.Root
                }
                if (index != RepeatMode.entries.lastIndex) PanelDivider()
            }
        }

        SettingsPage.Skip -> SkipPage(session = session, maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss)

        SettingsPage.LongPressSpeed -> PlayerPanel("长按倍速", maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss) {
            listOf(2f, 3f, 4f).forEachIndexed { index, value ->
                PanelRow(title = "${value.toInt()}.0x", selected = session.longPressSpeed == value) {
                    session.updateLongPressSpeed(value)
                    page = SettingsPage.Root
                }
                if (index != 2) PanelDivider()
            }
        }

        SettingsPage.BottomProgress -> PlayerPanel("迷你进度条展示", maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss) {
            listOf(0 to "总是显示", 1 to "仅全屏时隐藏", 2 to "总是隐藏")
                .forEachIndexed { index, (mode, label) ->
                    PanelRow(title = label, selected = session.bottomProgress == mode) {
                        session.updateBottomProgress(mode)
                        page = SettingsPage.Root
                    }
                    if (index != 2) PanelDivider()
                }
        }

        SettingsPage.OsdPosition -> PlayerPanel("${osdPositionItem.label}位置", maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss) {
            PlaybackPrefs.OsdCorner.entries.forEachIndexed { index, corner ->
                PanelRow(title = corner.label, selected = PlaybackPrefs.osdItemCorner(osdPositionItem) == corner) {
                    PlaybackPrefs.setOsdItemCorner(osdPositionItem, corner)
                    page = SettingsPage.Root
                }
                if (index != PlaybackPrefs.OsdCorner.entries.lastIndex) PanelDivider()
            }
        }

        SettingsPage.PlayerInfo -> PlayerPanel("播放信息", maxPanelHeight = maxPanelHeight, anchorTop = anchorTop, visible = visible, onBack = back, onDismiss = onDismiss) {
            session.playerInfo().forEach { (key, value) -> PanelInfo(key, value) }
            PanelSection("诊断")
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val context = LocalContext.current
                PanelChip("复制诊断报告", selected = false) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("诊断报告", session.diagnosticReport()))
                    AppToast.show(context, "诊断报告已复制，发给开发者即可")
                }
                PanelChip("分享诊断报告", selected = false) {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, session.diagnosticReport())
                    }
                    context.startActivity(Intent.createChooser(intent, "分享诊断报告"))
                }
            }
            Text(
                text = "报告只含设备与播放信息，复制后发给开发者",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, top = 4.dp),
            )
        }

    }
    }
}

@Composable
private fun SkipPage(
    session: PlayerSession,
    maxPanelHeight: Dp?,
    anchorTop: Dp?,
    onBack: (() -> Unit)?,
    onDismiss: () -> Unit,
    visible: Boolean = true,
) {
    var intro by remember { mutableStateOf(session.skipIntro) }
    var outro by remember { mutableStateOf(session.skipOutro) }
    val currentSeconds = (session.position / 1000).toInt()

    PlayerPanel(
        maxPanelHeight = maxPanelHeight,
        anchorTop = anchorTop,
        title = "跳过片头片尾",
        subtitle = "记住后本次播放自动跳过",
        visible = visible,
        onBack = onBack,
        onDismiss = onDismiss,
    ) {
        PanelSection("片头")
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0, 15, 30, 60, 90).forEach { value ->
                PanelChip(if (value == 0) "无" else "${value}s", intro == value) { intro = value }
            }
            PanelChip("当前 ${currentSeconds}s", selected = false) { intro = currentSeconds }
        }
        PanelSection("片尾")
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(0, 15, 30, 60, 90).forEach { value ->
                PanelChip(if (value == 0) "无" else "${value}s", outro == value) { outro = value }
            }
        }
        PanelSpacer(8)
        PanelRow(title = "保存", detail = "片头 ${intro}s · 片尾 ${outro}s") {
            session.setSkip(intro, outro)
        }
        Text(
            text = "片头到点自动跳转，片尾进区间自动停住",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, top = 4.dp),
        )
    }
}
