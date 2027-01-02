package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.anim.ClearDialogDim

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.BatteryManager
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.AltRoute
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.VideoSettings
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PictureInPicture
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay30
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.github.tvbox.osc.mobile.data.Episode
import com.github.tvbox.osc.mobile.data.PlaySource
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel
import com.github.tvbox.osc.util.PlayerHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import com.github.tvbox.osc.player.MyVideoView

// ---------------------------------------------------------------- 屏显

/**
 * 播放参数 OSD（紫映式）：纯文字，逐行开关与显示位置（四角）在设置 → 播放设置 → 播放参数，
 * 播放界面底部「参数」按钮开关总开关。锚定所选角落固定不随菜单栏显隐移动，
 * 无背景遮罩，靠文字阴影保证亮画面下可读。
 */
@Composable
internal fun PlaybackParamsOsd(
    session: PlayerSession,
    safeInsets: WindowInsets,
    fullscreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val surface = if (fullscreen) PlaybackPrefs.ParamsSurface.FULLSCREEN
        else PlaybackPrefs.ParamsSurface.INLINE
    // 不限行数：开启的行全部显示，一路排到最低部，重叠遮挡底栏/进度条可接受（Aurora 定）。
    val rows = session.playbackParamRows(surface)
    if (rows.isEmpty()) return
    val fontSize = (PlaybackPrefs.paramsFontSize(surface) - 1).coerceAtLeast(8)
    val config = LocalConfiguration.current
    // 上角锚点走独立的播放参数上边距（默认 54 = 旧锚点，不再随上中心距离平移）；
    // 下角锚点随下中心距离同步平移（旧排版中心 23dp 时下角 92+补高）：
    // 底栏下移、参数跟着下移不压底栏。详情（非全屏）锚点不变。
    val bottomCenterDelta = if (fullscreen) PlaybackPrefs.chromeBottomCenterDistanceDp - 23 else 0
    val topAnchor = if (fullscreen) PlaybackPrefs.chromeParamsTopMarginDp else 47
    val compactOsd = config.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT ||
        config.screenWidthDp < 840
    val bottomAnchor = if (fullscreen) {
        92 + bottomCenterDelta + if (PlaybackPrefs.chromeTextLabels) {
            if (compactOsd) 3 else 1
        } else {
            if (compactOsd) 6 else 5
        }
    } else 42
    // 横屏向右扩展到屏宽 62%（封顶 560dp），长行尽量完整；竖屏贴满可用宽
    val maxWidth = if (config.screenWidthDp > config.screenHeightDp) {
        minOf(560.dp, (config.screenWidthDp * 0.62f).dp)
    } else {
        (config.screenWidthDp - 24).dp
    }
    // 四角固定锚点：菜单栏唤出/消失都不动。
    // 上角默认紧贴标题副行下方（上边距默认 54），可独立调；详情标题块底 44dp，锚点 47dp。
    // 左/右缘全屏走播放参数边距设置（默认 16，不让横屏左侧挖孔），详情 12dp。
    // 下角避开底栏与进度条：锚点随下中心距离与底栏同步平移；详情底行 36dp，锚点距底 42dp。
    // 右对齐时整块与文字都靠右。
    // 不内部滚动（滚动会吃点击，溢出重叠可接受）。
    val position = PlaybackPrefs.paramsOsdPosition(surface)
    val alignRight = position == PlaybackPrefs.ParamsOsdPosition.TOP_RIGHT ||
        position == PlaybackPrefs.ParamsOsdPosition.BOTTOM_RIGHT
    val alignBottom = position == PlaybackPrefs.ParamsOsdPosition.BOTTOM_LEFT ||
        position == PlaybackPrefs.ParamsOsdPosition.BOTTOM_RIGHT
    Column(
        modifier
            // 只让纵向安全区（竖屏挖孔在顶）；横向不让，不被横屏左侧挖孔推远
            .windowInsetsPadding(safeInsets.only(WindowInsetsSides.Vertical))
            .padding(
                start = if (fullscreen) PlaybackPrefs.chromeParamsMarginDp.dp else 12.dp,
                top = if (alignBottom) {
                    if (fullscreen) PlaybackPrefs.chromeParamsMarginDp.dp else 16.dp
                } else topAnchor.dp,
                end = if (fullscreen) PlaybackPrefs.chromeParamsMarginDp.dp else 12.dp,
                bottom = if (alignBottom) bottomAnchor.dp else 0.dp,
            )
            .widthIn(max = maxWidth),
        horizontalAlignment = if (alignRight) Alignment.End else Alignment.Start,
    ) {
        rows.forEach { (label, value) ->
            Row {
                Text(
                    text = label,
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize + 5).sp,
                    maxLines = 1,
                    softWrap = false,
                    style = TextStyle(shadow = textShadow()),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value,
                    color = Color.White,
                    fontSize = fontSize.sp,
                    lineHeight = (fontSize + 5).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (alignRight) TextAlign.End else TextAlign.Start,
                    // 播放参数数值（码率/流量/网速等）等宽，跳动不晃；字号仍走独立设置
                    style = TextStyle(shadow = textShadow(), fontFeatureSettings = tabularFontFeature()),
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
    }
}

@Composable
internal fun OsdCorners(session: PlayerSession, safeInsets: WindowInsets) {
    val size = session.osdFontSize.sp
    // 时间项关着（包括四项全关）就不起每秒时钟；开着也只在前台醒（见 rememberClock）
    val clock = rememberClock(withSeconds = true, enabled = session.osdTime)
    val pad = 16.dp
    // 四项各选角落（更多设置 → 屏显逐项设置）；同角多项按标题/时间/进度/网速
    // 固定顺序堆叠，右角整块与文字都右对齐。默认即原四角分散布局。
    val enabled = mapOf(
        PlaybackPrefs.OsdItem.TITLE to session.osdTitle,
        PlaybackPrefs.OsdItem.TIME to session.osdTime,
        PlaybackPrefs.OsdItem.PROGRESS to session.osdProgress,
        PlaybackPrefs.OsdItem.SPEED to session.osdSpeed,
    )
    Box(Modifier.fillMaxSize().windowInsetsPadding(safeInsets.only(WindowInsetsSides.Vertical)).clipToBounds().padding(pad)) {
        PlaybackPrefs.OsdCorner.entries.forEach { corner ->
            val items = PlaybackPrefs.OsdItem.entries.filter {
                enabled[it] == true && PlaybackPrefs.osdItemCorner(it) == corner
            }
            if (items.isEmpty()) return@forEach
            val alignRight = corner == PlaybackPrefs.OsdCorner.TOP_RIGHT ||
                corner == PlaybackPrefs.OsdCorner.BOTTOM_RIGHT
            val textAlign = if (alignRight) TextAlign.End else TextAlign.Start
            Column(
                Modifier
                    .align(
                        when (corner) {
                            PlaybackPrefs.OsdCorner.TOP_LEFT -> Alignment.TopStart
                            PlaybackPrefs.OsdCorner.TOP_RIGHT -> Alignment.TopEnd
                            PlaybackPrefs.OsdCorner.BOTTOM_LEFT -> Alignment.BottomStart
                            PlaybackPrefs.OsdCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
                        }
                    )
                    .widthIn(max = 480.dp)
                    .clipToBounds(),
                horizontalAlignment = if (alignRight) Alignment.End else Alignment.Start,
            ) {
                items.forEach { item ->
                    when (item) {
                        PlaybackPrefs.OsdItem.TITLE -> {
                            Text(
                                text = osdDisplayTitle(session.title),
                                color = Color.White,
                                fontSize = size,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = textAlign,
                            )
                            if (session.videoSizeText.isNotBlank()) {
                                Text(
                                    text = session.videoSizeText,
                                    color = Color.White,
                                    fontSize = (session.osdFontSize - 1).coerceAtLeast(8).sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = textAlign,
                                )
                            }
                        }
                        PlaybackPrefs.OsdItem.TIME -> Text(
                            text = clock,
                            color = Color.White,
                            fontSize = size,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = textAlign,
                            style = TextStyle(fontFeatureSettings = tabularFontFeature()),
                        )
                        PlaybackPrefs.OsdItem.PROGRESS -> Text(
                            text = "${formatTime(session.position)}/${formatTime(session.duration)}",
                            color = Color.White,
                            fontSize = size,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = textAlign,
                            style = TextStyle(fontFeatureSettings = tabularFontFeature()),
                        )
                        PlaybackPrefs.OsdItem.SPEED -> Text(
                            text = formatOsdSpeed(session.tcpSpeed),
                            color = Color.White,
                            fontSize = size,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = textAlign,
                            style = TextStyle(fontFeatureSettings = tabularFontFeature()),
                        )
                    }
                }
            }
        }
    }
}

/** 部分电影源将相同文件名同时作为片名和集名，只在屏显中去掉重复部分。 */
private fun osdDisplayTitle(title: String): String {
    val name = title.substringBefore(" · ").trim()
    val episode = title.substringAfter(" · ", "").trim()
    return if (episode.equals(name, ignoreCase = true)) name else title.trim()
}

// ---------------------------------------------------------------- 工具

@Composable
internal fun rememberClock(withSeconds: Boolean = false, enabled: Boolean = true): String {
    var text by remember { mutableStateOf("") }
    // 切后台停醒：组合还挂着但界面看不见，每秒/每分钟醒一次纯属空转；
    // 回前台 effect 重启立刻刷新，不停在旧时间。小窗期间仍 STARTED，照常走。
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var lifecycleStarted by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> lifecycleStarted = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> lifecycleStarted = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(withSeconds, enabled, lifecycleStarted) {
        if (!enabled || !lifecycleStarted) return@LaunchedEffect
        val format = SimpleDateFormat(if (withSeconds) "HH:mm:ss" else "HH:mm", Locale.getDefault())
        while (true) {
            val now = System.currentTimeMillis()
            text = format.format(Date(now))
            // 对齐到下一秒/下一分钟再醒：不带秒的时钟以前每秒醒一次只为显示 HH:mm，
            // 现在每分钟醒一次；带秒的也从半秒一醒降到一秒一醒且不跳秒。
            val period = if (withSeconds) 1_000L else 60_000L
            delay(period - now % period + 20L)
        }
    }
    return text
}

@Composable
internal fun rememberBatteryLevel(): Int {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(-1) }
    // 与时钟同门控：切后台停醒，回前台立刻重读
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var lifecycleStarted by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_START -> lifecycleStarted = true
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> lifecycleStarted = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(lifecycleStarted) {
        if (!lifecycleStarted) return@LaunchedEffect
        while (true) {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val raw = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (raw >= 0 && scale > 0) level = raw * 100 / scale
            delay(60_000)
        }
    }
    // 未知保留 -1，显示层画「--」；回 0 会误报没电
    return level
}

/** 快退/快进图标跟随设置里的步长 */
internal fun seekBackIcon(): ImageVector = when (PlaybackPrefs.seekStep) {
    5 -> Icons.Rounded.Replay5
    30 -> Icons.Rounded.Replay30
    10 -> Icons.Rounded.Replay10
    else -> Icons.Rounded.FastRewind
}

internal fun seekForwardIcon(): ImageVector = when (PlaybackPrefs.seekStep) {
    5 -> Icons.Rounded.Forward5
    30 -> Icons.Rounded.Forward30
    10 -> Icons.Rounded.Forward10
    else -> Icons.Rounded.FastForward
}

internal fun formatTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val total = (ms / 1000).toInt()
    val hour = total / 3600
    val minute = (total % 3600) / 60
    val second = total % 60
    return if (hour > 0) "%d:%02d:%02d".format(hour, minute, second) else "%02d:%02d".format(minute, second)
}

internal fun formatSpeedLabel(value: Float): String =
    if (value == 1f) "1x" else if (value == value.toInt().toFloat()) "${value.toInt()}x" else "${value}x"

private val SpeedUnits = listOf("B/s", "KB/s", "MB/s", "GB/s")

/** 屏显网速：无空格，<1 两位小数、<10 一位、其余取整；0 显示 0B/s */
internal fun formatOsdSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0L) return "0B/s"
    var speed = bytesPerSecond.toFloat()
    var unit = 0
    while (speed >= 1024f && unit < SpeedUnits.lastIndex) {
        speed /= 1024f
        unit++
    }
    val text = when {
        speed < 1f -> "%.2f".format(speed)
        speed < 10f -> "%.1f".format(speed)
        else -> "%.0f".format(speed)
    }
    return "$text${SpeedUnits[unit]}"
}

private val TrafficUnits = listOf("B", "KB", "MB", "GB", "TB")

/** 本次流量：实际下载字节格式化，<10 两位小数、<100 一位、其余取整；0 显示 0B */
internal fun formatTrafficBytes(bytes: Long): String {
    if (bytes <= 0L) return "0B"
    var value = bytes.toFloat()
    var unit = 0
    while (value >= 1024f && unit < TrafficUnits.lastIndex) {
        value /= 1024f
        unit++
    }
    val text = when {
        value < 10f -> "%.2f".format(value)
        value < 100f -> "%.1f".format(value)
        else -> "%.0f".format(value)
    }
    return "$text${TrafficUnits[unit]}"
}
