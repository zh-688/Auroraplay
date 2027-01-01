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

private val ActiveIconTint = PlayerGlassSelected

// ---------------------------------------------------------------- 非全屏

@Composable
internal fun InlineChrome(
    session: PlayerSession,
    dragging: Float,
    onDrag: (Float) -> Unit,
    onSeekCommit: (Long) -> Unit,
    title: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    hasPrev: Boolean,
    hasNext: Boolean,
    onToggleFullscreen: () -> Unit,
    onPip: () -> Unit,
    onOpen: (PlayerSheet) -> Unit,
) {
    val shown = if (dragging >= 0f) dragging.toLong() else session.position
    // 小窗副行只显示真实分辨率：未起播/暂停在 00:00 时分辨率为空就不显示，
    // 不回退备注/导演/演员（那是详情简介卡和全屏快照卡的内容，顶栏出现看着像残留）
    val subtitle = session.videoSizeText

    // 操作条宽度按播放器自身宽度算：横屏分栏时播放器只占左栏，不能按屏宽
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val chromeWidth = maxWidth
        // 头部：纯图标玻璃按钮 + 标题 + 右上角操作条（无底衬，靠文字阴影保证可读）
        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(start = 12.dp, end = 14.dp, top = if (subtitle.isNotBlank()) 11.dp else 0.dp)
                .height(40.dp),
            // 有副行时顶对齐，右侧选项与标题第一行同一水平线
            verticalAlignment = if (subtitle.isNotBlank()) Alignment.Top else Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = ChromeFontSizes.detailTitleSp(PlaybackPrefs.chromeTitleFontSize).sp,
                    lineHeight = ChromeFontSizes.titleLineHeightSp(
                        ChromeFontSizes.detailTitleSp(PlaybackPrefs.chromeTitleFontSize)
                    ).sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.15).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(shadow = textShadow()),
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.66f),
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                        style = TextStyle(shadow = textShadow(0x80000000)),
                    )
                }
            }
            Row(
                Modifier
                    // 图标热区40dp居中；上移使图标中心对齐标题行中心（行高18sp）
                    .offset(y = if (subtitle.isNotBlank()) (-11).dp else 0.dp)
                    .widthIn(max = (chromeWidth * 0.52f).coerceIn(120.dp, 240.dp))
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlaybackPrefs.detailChromeOrdered(
                    listOf(
                        PlaybackPrefs.ChromeButton.URL, PlaybackPrefs.ChromeButton.PARSE,
                        PlaybackPrefs.ChromeButton.ENGINE, PlaybackPrefs.ChromeButton.VIDEO_TRACK,
                        PlaybackPrefs.ChromeButton.AUDIO_TRACK, PlaybackPrefs.ChromeButton.SUBTITLE,
                        PlaybackPrefs.ChromeButton.SETTINGS,
                    ),
                ).forEach { button ->
                    if (!PlaybackPrefs.detailChromeVisible(button)) return@forEach
                    when (button) {
                        PlaybackPrefs.ChromeButton.URL -> ShadowIcon(Icons.Rounded.Link, "播放地址", 32.dp, 18.dp, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Url) }
                        PlaybackPrefs.ChromeButton.PARSE -> if (session.canReparse) {
                            ShadowIcon(Icons.AutoMirrored.Rounded.AltRoute, "解析线路", 32.dp, 18.dp, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Parse) }
                        }
                        PlaybackPrefs.ChromeButton.ENGINE -> ShadowIcon(
                            icon = Icons.Rounded.SurroundSound,
                            label = "播放与解码",
                            size = 32.dp,
                            iconSize = 18.dp,
                        fontSize = PlaybackPrefs.chromeFontSize(button),
                        ) { onOpen(PlayerSheet.Engine) }
                        PlaybackPrefs.ChromeButton.VIDEO_TRACK -> ShadowIcon(Icons.Rounded.VideoSettings, "视轨", 32.dp, 18.dp, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.VideoTrack) }
                        PlaybackPrefs.ChromeButton.AUDIO_TRACK -> ShadowIcon(Icons.Rounded.Audiotrack, "音轨", 32.dp, 18.dp, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Audio) }
                        PlaybackPrefs.ChromeButton.SUBTITLE -> ShadowIcon(Icons.Rounded.ClosedCaption, "字幕", 32.dp, 18.dp, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Subtitle) }
                        PlaybackPrefs.ChromeButton.SETTINGS -> ShadowIcon(Icons.Rounded.Tune, "高级设置", 32.dp, 18.dp, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Settings) }
                        else -> Unit
                    }
                }
            }
        }

        InlineTransport(
            session = session,
            hasPrev = hasPrev,
            hasNext = hasNext,
            onPrev = onPrev,
            onNext = onNext,
        )

        // 画中画入口：非全屏中央右侧，按钮/图标尺寸为 38/22
        if (PlaybackPrefs.detailChromeVisible(PlaybackPrefs.ChromeButton.PIP)) Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
                .height(40.dp)
                .widthIn(min = 40.dp)
                .clickableNoRipple(onClick = onPip)
                .padding(horizontal = if (PlaybackPrefs.chromeTextLabels) 6.dp else 0.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (PlaybackPrefs.chromeTextLabels) {
                Text("画中画", color = Color.White, fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.PIP).sp, fontWeight = FontWeight.Bold, maxLines = 1, style = TextStyle(shadow = textShadow()))
            } else {
                Icon(
                    Icons.Rounded.PictureInPictureAlt,
                    contentDescription = "画中画",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimeLabel(formatTime(shown), compact = false)
            Spacer(Modifier.width(8.dp))
            ProSlider(
                position = shown,
                duration = session.duration,
                buffered = session.buffered,
                trackHeight = 2.2.dp,
                thumbRadius = 6.dp,
                bufferedColor = Color(0x47FFFFFF),
                inactiveColor = Color(0x1FFFFFFF),
                onDrag = onDrag,
                onCommit = onSeekCommit,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            TimeLabel(formatTime(session.duration), compact = false)
            Row(Modifier.widthIn(max = 184.dp).horizontalScroll(rememberScrollState())) {
            PlaybackPrefs.detailChromeOrdered(
                listOf(
                    PlaybackPrefs.ChromeButton.DECODE,
                    PlaybackPrefs.ChromeButton.PARAMS,
                    PlaybackPrefs.ChromeButton.DANMAKU_SETTINGS,
                    PlaybackPrefs.ChromeButton.DANMAKU_DELAY,
                    PlaybackPrefs.ChromeButton.FULLSCREEN,
                ),
            ).forEach { button ->
                if (!PlaybackPrefs.detailChromeVisible(button)) return@forEach
                Spacer(Modifier.width(10.dp))
                when (button) {
                    PlaybackPrefs.ChromeButton.DECODE -> ShadowIcon(
                        icon = Icons.Rounded.Memory,
                        label = "解码 ${session.videoDecodeLabel()}",
                        size = 36.dp,
                        iconSize = 18.dp,
                        fontSize = PlaybackPrefs.chromeFontSize(button),
                        tint = if (session.videoDecode ==
                            com.github.tvbox.osc.player.exo.MobileDecodeTrackSelector.SOFTWARE
                        ) Color(0xFF9CCFFF) else Color.White,
                    ) { session.toggleVideoDecode() }
                    PlaybackPrefs.ChromeButton.PARAMS -> ShadowIcon(
                        icon = Icons.Rounded.Info,
                        label = "播放参数",
                        size = 36.dp,
                        iconSize = 18.dp,
                        fontSize = PlaybackPrefs.chromeFontSize(button),
                        tint = if (PlaybackPrefs.paramsOsdOn) Color(0xFF9CCFFF) else Color.White,
                    ) { PlaybackPrefs.paramsOsdOn = !PlaybackPrefs.paramsOsdOn }
                    PlaybackPrefs.ChromeButton.DANMAKU_SETTINGS ->
                        ShadowIcon(Icons.Rounded.Subtitles, "弹幕设置", 36.dp, 18.dp, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.DanmakuSettings) }
                    PlaybackPrefs.ChromeButton.DANMAKU_DELAY -> ShadowIcon(
                        icon = Icons.Rounded.AvTimer,
                        label = "弹幕时延",
                        size = 36.dp,
                        iconSize = 18.dp,
                        fontSize = PlaybackPrefs.chromeFontSize(button),
                        tint = if (session.danmakuOffsetMs != 0L) Color(0xFF9CCFFF) else Color.White,
                    ) { onOpen(PlayerSheet.DanmakuDelay) }
                    PlaybackPrefs.ChromeButton.FULLSCREEN ->
                        ShadowIcon(Icons.Rounded.Fullscreen, "进入全屏", 36.dp, 18.dp) { onToggleFullscreen() }
                    else -> Unit
                }
            }
            }
        }
    }
}

/** 非全屏中央：悬浮两侧键 + 播放暂停 */
@Composable
private fun InlineTransport(
    session: PlayerSession,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (PlaybackPrefs.detailChromeVisible(PlaybackPrefs.ChromeButton.SIDE_TRANSPORT)) FloatCircle(
            icon = if (hasPrev) Icons.Rounded.SkipPrevious else seekBackIcon(),
            label = if (hasPrev) "上一集" else "后退 ${PlaybackPrefs.seekStep} 秒",
            enabled = hasPrev || session.duration > 0,
            size = 44.dp,
            iconSize = 22.dp,
        ) {
            if (hasPrev) onPrev() else session.skipBack()
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .peekTooltip(if (session.playing) "暂停" else "播放")
                .size(58.dp)
                .clickableNoRipple { session.togglePlay() },
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering(session)) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.2.dp,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Icon(
                    imageVector = if (session.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (session.playing) "暂停" else "播放",
                    tint = Color.White,
                    modifier = Modifier.size(if (session.playing) 34.dp else 36.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (PlaybackPrefs.detailChromeVisible(PlaybackPrefs.ChromeButton.SIDE_TRANSPORT)) FloatCircle(
            icon = if (hasNext) Icons.Rounded.SkipNext else seekForwardIcon(),
            label = if (hasNext) "下一集" else "前进 ${PlaybackPrefs.seekStep} 秒",
            enabled = hasNext || session.duration > 0,
            size = 44.dp,
            iconSize = 22.dp,
        ) {
            if (hasNext) onNext() else session.skipForward()
        }
    }
}

/** 播放中的二次缓冲（初始缓冲不转圈，交给封面层） */
internal fun isBuffering(session: PlayerSession): Boolean =
    (session.playState == MyVideoView.STATE_BUFFERING || session.playState == MyVideoView.STATE_PREPARING) &&
        (session.position > 0L || session.duration > 0L)

// ---------------------------------------------------------------- 全屏

/**
 * 选项按钮容器边距：设置里的「选项按钮边距」指可见边缘（文字/图标）到屏幕边的距离，
 * 容器还要扣掉行内 2dp 与文字内边距 6dp（图标模式扣行内 2dp 与图标居中内缩 10/11dp）。
 * 边距调到比内缩还小时容器为 0，可见边缘停在内缩处（文字 8dp / 图标 12~13dp）。
 */
internal fun chromeOptionContainerPad(compact: Boolean): Dp =
    (PlaybackPrefs.chromeOptionMarginDp -
        if (PlaybackPrefs.chromeTextLabels) 8 else if (compact) 12 else 13)
        .coerceAtLeast(0).dp

@Composable
internal fun FullscreenChrome(
    session: PlayerSession,
    statusTop: Dp,
    navBottom: Dp,
    dragging: Float,
    onDrag: (Float) -> Unit,
    onSeekCommit: (Long) -> Unit,
    title: String,
    meta: String,
    episodeName: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    hasPrev: Boolean,
    hasNext: Boolean,
    onToggleFullscreen: () -> Unit,
    onLock: () -> Unit,
    onPip: () -> Unit,
    onOpen: (PlayerSheet) -> Unit,
    onDanmakuSearch: () -> Unit,
    onScreenshot: () -> Unit,
    onRotate: () -> Unit,
) {
    val shown = if (dragging >= 0f) dragging.toLong() else session.position
    val clock = rememberClock()
    val battery = rememberBatteryLevel()
    val config = LocalConfiguration.current
    val compact = config.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT ||
        config.screenWidthDp < 840
    // 原排版骨架（标题行 / 中央 / 进度行+源站卡与 dock 行）入流排版，
    // 五区按钮嵌进原槽位：左上是标题不设按钮区、右上=标题行右侧、左下/右下=进度下方左右行，
    // 左中/右中=两侧竖栏。行内横滑+宽度上限，互不重叠。
    val zoneRow: @Composable (PlaybackPrefs.ChromeZone, Modifier, Set<PlaybackPrefs.ChromeButton>) -> Unit =
        { zone, modifier, exclude ->
            ClassicZoneRow(
                zone = zone, session = session, compact = compact,
                title = title, episodeName = episodeName, meta = meta, clock = clock, battery = battery,
                hasPrev = hasPrev, hasNext = hasNext, onPrev = onPrev, onNext = onNext,
                onToggleFullscreen = onToggleFullscreen, onLock = onLock, onPip = onPip, onOpen = onOpen,
                onDanmakuSearch = onDanmakuSearch, onScreenshot = onScreenshot, onRotate = onRotate,
                modifier = modifier, exclude = exclude,
            )
        }
    val zoneColumn: @Composable (PlaybackPrefs.ChromeZone, Modifier) -> Unit = { zone, modifier ->
        ClassicZoneColumn(
            zone = zone, session = session, compact = compact,
            title = title, episodeName = episodeName, meta = meta, clock = clock, battery = battery,
            hasPrev = hasPrev, hasNext = hasNext, onPrev = onPrev, onNext = onNext,
            onToggleFullscreen = onToggleFullscreen, onLock = onLock, onPip = onPip, onOpen = onOpen,
            onDanmakuSearch = onDanmakuSearch, onScreenshot = onScreenshot, onRotate = onRotate,
            modifier = modifier,
        )
    }
    // 时钟/电量不再单独占状态行：在右上时收进标题行右端的紧凑簇
    // （电池含百分比、时间在下）；拖到其它区才在那区渲染。
    val headerInfoAtTop = PlaybackPrefs.chromeVisible(PlaybackPrefs.ChromeButton.HEADER_INFO) &&
        PlaybackPrefs.chromeZone(PlaybackPrefs.ChromeButton.HEADER_INFO) ==
        PlaybackPrefs.ChromeZone.TOP_RIGHT
    // 上/下中心距离（分开控制）：旧固定排版顶部/底部选项文字中心距上/下边约 23dp，
    // 各自设置值与 23 的差就是顶栏整行下移、底栏整块上移的量（电池随顶栏走、标题另有上边距补偿、
    // 进度随底栏走，电池中心与选项中心的对齐关系不变）。默认各 20 即各往边靠 3dp。
    val topCenterDelta = (PlaybackPrefs.chromeTopCenterDistanceDp - 23).dp
    val bottomCenterDelta = (PlaybackPrefs.chromeBottomCenterDistanceDp - 23).dp
    val optionPad = chromeOptionContainerPad(compact)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // 集名不在顶栏重复显示（选集/详情里有），只留真实分辨率与倍速，
            // 与详情页同一来源（session.videoSizeText，随实际轨道更新）。
            val metaLine = listOfNotNull(
                session.videoSizeText.ifBlank { null },
                if (abs(session.speed - 1f) > 0.001f) formatSpeedLabel(session.speed) else null,
            ).joinToString("  ·  ")
            // 头部：标题行（标题 + 右上区 + 时钟电量簇）
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.30f),
                            1f to Color.Transparent,
                        ),
                    )
                    // 不加横向安全区：横屏挖孔在左侧，safeDrawing 会把标题推远约46dp。
                    // 边距走设置（播放界面按钮页滑杆）：标题左=标题左边距（默认16）；
                    // 有电池时电池右=电池右边距（默认16），无电池时右上选项可见边缘=选项按钮边距；
                    // 选项/电池上下位置由上中心距离平移整行（见 topCenterDelta）；
                    // 标题列另按标题上边距反向补偿，不随上中心距离。
                    // 挖孔在左侧中段、标题行在顶部，不重叠；两侧竖栏仍单独让挖孔。
                    .padding(
                        start = PlaybackPrefs.chromeTitleMarginDp.dp,
                        end = if (headerInfoAtTop) PlaybackPrefs.chromeBatteryMarginDp.dp else optionPad,
                        top = (statusTop - 4.dp).coerceAtLeast(0.dp) +
                            if (metaLine.isNotBlank()) 13.dp else if (compact) 3.dp else 1.dp,
                        bottom = 6.dp,
                    ),
            ) {
                Row(
                    Modifier.fillMaxWidth().height(if (compact) 40.dp else 44.dp)
                        .offset(y = topCenterDelta),
                    // 有副行时整行顶对齐，右侧选项与标题第一行同一水平线，不再按两行块居中
                    verticalAlignment = if (metaLine.isNotBlank()) Alignment.Top else Alignment.CenterVertically,
                ) {
                    // 退出全屏只保留底栏右下「退出」（ChromeButton.FULLSCREEN），顶栏不再重复放
                    Column(
                        Modifier.weight(1f).offset(
                            y = ChromeMargins.titleTopOffsetDp(
                                PlaybackPrefs.chromeTitleTopMarginDp,
                                PlaybackPrefs.chromeTopCenterDistanceDp,
                            ).dp,
                        ),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = PlaybackPrefs.chromeTitleFontSize.sp,
                            lineHeight = ChromeFontSizes.titleLineHeightSp(
                                PlaybackPrefs.chromeTitleFontSize.toFloat()
                            ).sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(shadow = textShadow(0xA6000000, 14f)),
                        )
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                color = Color.White.copy(alpha = 0.64f),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 3.dp),
                                style = TextStyle(shadow = textShadow(0x80000000)),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    zoneRow(
                        PlaybackPrefs.ChromeZone.TOP_RIGHT,
                        Modifier
                            // 按钮热区40/44dp、文字居中；上移使文字中心对齐标题行中心（行高20sp）
                            .offset(y = if (metaLine.isNotBlank()) (if (compact) (-10).dp else (-12).dp) else 0.dp)
                            .widthIn(max = (config.screenWidthDp * 0.50f).coerceIn(150f, 420f).dp),
                        setOf(PlaybackPrefs.ChromeButton.HEADER_INFO),
                    )
                    if (headerInfoAtTop) {
                        Spacer(Modifier.width(10.dp))
                        HeaderInfoCluster(
                            clock = clock, battery = battery,
                            fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.HEADER_INFO),
                            // 电池中心对齐左侧选项文字中心（不是顶部齐平）：有副行时选项文字中心在行顶下10dp、电池中心在簇顶下6.75dp，下移3dp；无副行时簇在行内居中、电池中心高出文字中心6dp，下移6dp
                            modifier = Modifier.offset(y = if (metaLine.isNotBlank()) 3.dp else 6.dp),
                        )
                    }
                }
            }

            // 中央
            Box(Modifier.weight(1f).fillMaxWidth()) {
                FullscreenTransport(
                    session = session,
                    hasPrev = hasPrev,
                    hasNext = hasNext,
                    onPrev = onPrev,
                    onNext = onNext,
                    compact = compact,
                )
            }

            // 底部：进度行 + 左下区（源站卡）/ 右下区（dock）
            Column(
                Modifier
                    .fillMaxWidth()
                    // 下中心距离平移整块底栏（进度行随行走，与选项的相对位置不变）
                    .offset(y = -bottomCenterDelta)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.42f),
                        ),
                    )
                    .padding(
                        // 选项可见边缘距左/右=选项按钮边距（默认16，容器扣内缩见
                        // chromeOptionContainerPad）；下边距补到旧排版文字中心23dp，
                        // 再由 bottomCenterDelta 平移到设置下中心距离
                        start = optionPad,
                        end = optionPad,
                        top = 2.dp,
                        bottom = navBottom + if (PlaybackPrefs.chromeTextLabels) {
                            if (compact) 3.dp else 1.dp
                        } else {
                            if (compact) 6.dp else 5.dp
                        },
                    ),
            ) {
                Row(
                    Modifier.padding(
                        horizontal = if (PlaybackPrefs.chromeTextLabels) 8.dp else if (compact) 12.dp else 13.dp,
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TimeLabel(formatTime(shown), compact = true)
                    Spacer(Modifier.width(10.dp))
                    ProSlider(
                        position = shown,
                        duration = session.duration,
                        buffered = session.buffered,
                        trackHeight = 2.6.dp,
                        thumbRadius = 3.8.dp,
                        bufferedColor = Color(0x8AFFFFFF),
                        inactiveColor = Color(0x3DFFFFFF),
                        introSec = session.skipIntro,
                        outroSec = session.skipOutro,
                        onDrag = onDrag,
                        onCommit = onSeekCommit,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(10.dp))
                    TimeLabel(formatTime(session.duration), compact = true)
                }
                Spacer(Modifier.height(1.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    // 上下集默认在中央三键（原位），拖到其它区才出现在那区
                    zoneRow(
                        PlaybackPrefs.ChromeZone.BOTTOM_LEFT,
                        Modifier.widthIn(max = (config.screenWidthDp * 0.44f).coerceIn(140f, 360f).dp),
                        setOf(PlaybackPrefs.ChromeButton.SIDE_TRANSPORT),
                    )
                    Spacer(Modifier.weight(1f))
                    zoneRow(
                        PlaybackPrefs.ChromeZone.BOTTOM_RIGHT,
                        Modifier.widthIn(max = (config.screenWidthDp * 0.52f).coerceIn(160f, 460f).dp),
                        emptySet(),
                    )
                }
            }
        }
        // 左中/右中：两侧竖栏无外圈，可见边缘距边=选项按钮边距（容器扣内缩同底栏）。
        // 挖孔侧在挖孔内侧再留该边距，不被挖孔挡。高度封顶不碰顶栏与底栏
        val railMaxHeight = (config.screenHeightDp - 230).coerceIn(90, 320).dp
        val railBars = WindowInsets.systemBars.asPaddingValues()
        val railCutout = WindowInsets.displayCutout.asPaddingValues()
        val railBase = optionPad
        val railLeft = maxOf(
            railBars.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
            railCutout.calculateLeftPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
        ) + railBase
        val railRight = maxOf(
            railBars.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
            railCutout.calculateRightPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
        ) + railBase
        zoneColumn(
            PlaybackPrefs.ChromeZone.MID_LEFT,
            Modifier.align(Alignment.CenterStart).padding(start = railLeft)
                .heightIn(max = railMaxHeight).widthIn(max = 140.dp),
        )
        zoneColumn(
            PlaybackPrefs.ChromeZone.MID_RIGHT,
            Modifier.align(Alignment.CenterEnd).padding(end = railRight)
                .heightIn(max = railMaxHeight).widthIn(max = 140.dp),
        )
    }
}


/** 经典全屏四角分区行：一区一行横滑，按钮按设置页组内顺序 */
@Composable
private fun ClassicZoneRow(
    zone: PlaybackPrefs.ChromeZone,
    session: PlayerSession,
    compact: Boolean,
    title: String,
    episodeName: String,
    meta: String,
    clock: String,
    battery: Int,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onLock: () -> Unit,
    onPip: () -> Unit,
    onOpen: (PlayerSheet) -> Unit,
    onDanmakuSearch: () -> Unit,
    onScreenshot: () -> Unit,
    onRotate: () -> Unit,
    modifier: Modifier = Modifier,
    exclude: Set<PlaybackPrefs.ChromeButton> = emptySet(),
) {
    val buttons = PlaybackPrefs.chromeZoneButtons(zone)
        .filter { PlaybackPrefs.chromeVisible(it) && it !in exclude }
    if (buttons.isEmpty()) return
    val anchorEnd = zone == PlaybackPrefs.ChromeZone.TOP_RIGHT ||
        zone == PlaybackPrefs.ChromeZone.BOTTOM_RIGHT
    Row(
        modifier.horizontalScroll(rememberScrollState(if (anchorEnd) Int.MAX_VALUE else 0))
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        buttons.forEach { button ->
            ClassicZoneButton(
                button = button, zone = zone, session = session, compact = compact,
                title = title, episodeName = episodeName, meta = meta, clock = clock, battery = battery,
                hasPrev = hasPrev, hasNext = hasNext, onPrev = onPrev, onNext = onNext,
                onToggleFullscreen = onToggleFullscreen, onLock = onLock, onPip = onPip, onOpen = onOpen,
                onDanmakuSearch = onDanmakuSearch, onScreenshot = onScreenshot, onRotate = onRotate,
            )
        }
    }
}

/** 经典全屏左中/右中分区列：屏幕两侧居中竖列，可竖滑，按钮按设置页组内顺序 */
@Composable
private fun ClassicZoneColumn(
    zone: PlaybackPrefs.ChromeZone,
    session: PlayerSession,
    compact: Boolean,
    title: String,
    episodeName: String,
    meta: String,
    clock: String,
    battery: Int,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onLock: () -> Unit,
    onPip: () -> Unit,
    onOpen: (PlayerSheet) -> Unit,
    onDanmakuSearch: () -> Unit,
    onScreenshot: () -> Unit,
    onRotate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val buttons = PlaybackPrefs.chromeZoneButtons(zone).filter { PlaybackPrefs.chromeVisible(it) }
    if (buttons.isEmpty()) return
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        buttons.forEach { button ->
            ClassicZoneButton(
                button = button, zone = zone, session = session, compact = compact,
                title = title, episodeName = episodeName, meta = meta, clock = clock, battery = battery,
                hasPrev = hasPrev, hasNext = hasNext, onPrev = onPrev, onNext = onNext,
                onToggleFullscreen = onToggleFullscreen, onLock = onLock, onPip = onPip, onOpen = onOpen,
                onDanmakuSearch = onDanmakuSearch, onScreenshot = onScreenshot, onRotate = onRotate,
            )
        }
    }
}

/** 经典样式下任意按钮的统一渲染，拖到哪区都长这样 */
@Composable
private fun ClassicZoneButton(
    button: PlaybackPrefs.ChromeButton,
    zone: PlaybackPrefs.ChromeZone,
    session: PlayerSession,
    compact: Boolean,
    title: String,
    episodeName: String,
    meta: String,
    clock: String,
    battery: Int,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onLock: () -> Unit,
    onPip: () -> Unit,
    onOpen: (PlayerSheet) -> Unit,
    onDanmakuSearch: () -> Unit,
    onScreenshot: () -> Unit,
    onRotate: () -> Unit,
) {
    when (button) {
        PlaybackPrefs.ChromeButton.URL ->
            DockIcon(Icons.Rounded.Link, "播放地址", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Url) }
        PlaybackPrefs.ChromeButton.PARSE -> if (session.canReparse) {
            DockIcon(Icons.AutoMirrored.Rounded.AltRoute, "解析线路", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Parse) }
        }
        PlaybackPrefs.ChromeButton.ENGINE ->
            DockIcon(Icons.Rounded.SurroundSound, "播放与解码", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Engine) }
        PlaybackPrefs.ChromeButton.DECODE -> DockIcon(
            icon = Icons.Rounded.Memory,
            label = "解码 ${session.videoDecodeLabel()}",
            compact = compact,
            fontSize = PlaybackPrefs.chromeFontSize(button),
            active = session.videoDecode ==
                com.github.tvbox.osc.player.exo.MobileDecodeTrackSelector.SOFTWARE,
        ) { session.toggleVideoDecode() }
        PlaybackPrefs.ChromeButton.PARAMS -> DockIcon(
            icon = Icons.Rounded.Info,
            label = "播放参数",
            compact = compact,
            fontSize = PlaybackPrefs.chromeFontSize(button),
            active = PlaybackPrefs.paramsOsdOn,
        ) { PlaybackPrefs.paramsOsdOn = !PlaybackPrefs.paramsOsdOn }
        PlaybackPrefs.ChromeButton.SETTINGS ->
            DockIcon(Icons.Rounded.Tune, "高级设置", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Settings) }
        PlaybackPrefs.ChromeButton.PIP ->
            DockIcon(Icons.Rounded.PictureInPicture, "画中画", compact, fontSize = PlaybackPrefs.chromeFontSize(button), onClick = onPip)
        PlaybackPrefs.ChromeButton.DANMAKU_TOGGLE -> OverlayCircleDm(
            danmakuOn = session.danmakuOn,
            size = if (compact) 40.dp else 44.dp,
            iconSize = if (compact) 19.dp else 21.dp,
            fontSize = PlaybackPrefs.chromeFontSize(button),
            onClick = { session.toggleDanmaku() },
        )
        PlaybackPrefs.ChromeButton.DANMAKU_SETTINGS ->
            DockIcon(Icons.Rounded.Subtitles, "弹幕设置", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.DanmakuSettings) }
        PlaybackPrefs.ChromeButton.DANMAKU_DELAY -> if (session.hasDanmaku) {
            DockIcon(
                icon = Icons.Rounded.Timer,
                label = "弹幕时延 ${session.formatDanmakuOffset(session.danmakuOffsetMs)}",
                compact = compact,
                fontSize = PlaybackPrefs.chromeFontSize(button),
                active = session.danmakuOffsetMs != 0L,
            ) { onOpen(PlayerSheet.DanmakuDelay) }
        }
        PlaybackPrefs.ChromeButton.DANMAKU_SEARCH ->
            DockIcon(Icons.Rounded.ManageSearch, "弹幕搜索", compact, fontSize = PlaybackPrefs.chromeFontSize(button), onClick = onDanmakuSearch)
        PlaybackPrefs.ChromeButton.FULLSCREEN ->
            DockIcon(Icons.Rounded.CloseFullscreen, "退出全屏", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onToggleFullscreen() }
        PlaybackPrefs.ChromeButton.EPISODES ->
            DockIcon(Icons.Rounded.FormatListBulleted, "选集", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Episodes) }
        PlaybackPrefs.ChromeButton.SKIP_INTRO -> DockIcon(
            icon = Icons.Rounded.NorthEast,
            label = if (session.skipIntro > 0) "清除片头" else "设为片头",
            compact = compact,
            fontSize = PlaybackPrefs.chromeFontSize(button),
            active = session.skipIntro > 0,
        ) {
            if (session.skipIntro > 0) session.setSkip(0, session.skipOutro)
            else session.setSkip((session.position / 1000L).toInt(), session.skipOutro)
        }
        PlaybackPrefs.ChromeButton.SKIP_OUTRO -> DockIcon(
            icon = Icons.Rounded.SouthEast,
            label = if (session.skipOutro > 0) "清除片尾" else "设为片尾",
            compact = compact,
            fontSize = PlaybackPrefs.chromeFontSize(button),
            active = session.skipOutro > 0,
        ) {
            if (session.skipOutro > 0) session.setSkip(session.skipIntro, 0)
            else session.setSkip(session.skipIntro, ((session.duration - session.position) / 1000L).toInt())
        }
        PlaybackPrefs.ChromeButton.SPEED -> DockIcon(
            icon = Icons.Rounded.Speed,
            label = "倍速 ${formatSpeedLabel(session.speed)}",
            compact = compact,
            fontSize = PlaybackPrefs.chromeFontSize(button),
        ) { onOpen(PlayerSheet.Speed) }
        PlaybackPrefs.ChromeButton.SCALE -> DockIcon(
            icon = Icons.Rounded.AspectRatio,
            label = "画面 ${PlayerHelper.getScaleName(session.scale)}",
            compact = compact,
            fontSize = PlaybackPrefs.chromeFontSize(button),
        ) { onOpen(PlayerSheet.Scale) }
        PlaybackPrefs.ChromeButton.LOCK ->
            DockIcon(Icons.Rounded.LockOpen, "锁定控件", compact, fontSize = PlaybackPrefs.chromeFontSize(button), onClick = onLock)
        PlaybackPrefs.ChromeButton.SCREENSHOT ->
            DockIcon(Icons.Rounded.PhotoCamera, "截图", compact, fontSize = PlaybackPrefs.chromeFontSize(button), onClick = onScreenshot)
        PlaybackPrefs.ChromeButton.ROTATE ->
            DockIcon(Icons.Rounded.ScreenRotation, "切换全屏方向", compact, fontSize = PlaybackPrefs.chromeFontSize(button), onClick = onRotate)
        PlaybackPrefs.ChromeButton.SIDE_TRANSPORT -> {
            DockIcon(
                icon = if (hasPrev) Icons.Rounded.SkipPrevious else seekBackIcon(),
                label = if (hasPrev) "上一集" else "后退 ${PlaybackPrefs.seekStep} 秒",
                compact = compact,
                fontSize = PlaybackPrefs.chromeFontSize(button),
            ) { if (hasPrev) onPrev() else session.skipBack() }
            DockIcon(
                icon = if (hasNext) Icons.Rounded.SkipNext else seekForwardIcon(),
                label = if (hasNext) "下一集" else "前进 ${PlaybackPrefs.seekStep} 秒",
                compact = compact,
                fontSize = PlaybackPrefs.chromeFontSize(button),
            ) { if (hasNext) onNext() else session.skipForward() }
        }
        PlaybackPrefs.ChromeButton.HEADER_INFO ->
            HeaderInfoCluster(clock = clock, battery = battery, fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.HEADER_INFO))
        PlaybackPrefs.ChromeButton.SNAPSHOT ->
            DetailSnapshotCard(title = title, episode = episodeName, meta = meta, fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.SNAPSHOT))
        PlaybackPrefs.ChromeButton.VIDEO_TRACK ->
            DockIcon(Icons.Rounded.VideoSettings, "视轨", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.VideoTrack) }
        PlaybackPrefs.ChromeButton.AUDIO_TRACK ->
            DockIcon(Icons.Rounded.Audiotrack, "音轨", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Audio) }
        PlaybackPrefs.ChromeButton.SUBTITLE ->
            DockIcon(Icons.Rounded.ClosedCaption, "字幕", compact, fontSize = PlaybackPrefs.chromeFontSize(button)) { onOpen(PlayerSheet.Subtitle) }
    }
}

/** 全屏中央三键：上下集/快退快进默认在中央（原位），拖到其它区后中央只剩主键 */
@Composable
private fun FullscreenTransport(
    session: PlayerSession,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    compact: Boolean,
) {
    val showSide = PlaybackPrefs.chromeVisible(PlaybackPrefs.ChromeButton.SIDE_TRANSPORT) &&
        PlaybackPrefs.chromeZone(PlaybackPrefs.ChromeButton.SIDE_TRANSPORT) ==
        PlaybackPrefs.ChromeZone.BOTTOM_LEFT
    Row(
        Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (showSide) Box(
            Modifier
                .size(if (hasPrev) 42.dp else 44.dp)
                .clickableNoRipple(enabled = hasPrev || session.duration > 0) {
                    if (hasPrev) onPrev() else session.skipBack()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (hasPrev) Icons.Rounded.SkipPrevious else seekBackIcon(),
                contentDescription = if (hasPrev) "上一集" else "后退 ${PlaybackPrefs.seekStep} 秒",
                tint = if (hasPrev || session.duration > 0) Color.White else Color(0x47FFFFFF),
                modifier = Modifier.size(if (hasPrev) 23.dp else 24.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .peekTooltip(if (session.playing) "暂停" else "播放")
                .size(58.dp)
                .clickableNoRipple { session.togglePlay() },
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering(session)) {
                CircularProgressIndicator(
                    color = Color(0xF5FFFFFF),
                    strokeWidth = 2.3.dp,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Icon(
                    imageVector = if (session.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (session.playing) "暂停" else "播放",
                    tint = Color.White,
                    modifier = Modifier.size(if (session.playing) 29.dp else 31.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (showSide) Box(
            Modifier
                .size(if (hasNext) 42.dp else 44.dp)
                .clickableNoRipple(enabled = hasNext || session.duration > 0) {
                    if (hasNext) onNext() else session.skipForward()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (hasNext) Icons.Rounded.SkipNext else seekForwardIcon(),
                contentDescription = if (hasNext) "下一集" else "前进 ${PlaybackPrefs.seekStep} 秒",
                tint = if (hasNext || session.duration > 0) Color.White else Color(0x47FFFFFF),
                modifier = Modifier.size(if (hasNext) 23.dp else 24.dp),
            )
        }
    }
}

/** 锁定态：左下角「已锁定」文字按钮（无外圈） */
@Composable
internal fun LockPill(navBottom: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(start = PlaybackPrefs.chromeOptionMarginDp.dp, end = PlaybackPrefs.chromeOptionMarginDp.dp, bottom = navBottom + 10.dp)
            .clickableNoRipple(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!PlaybackPrefs.chromeTextLabels) {
            Icon(Icons.Rounded.LockOpen, contentDescription = "解锁", tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text("已锁定", color = Color.White, fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.LOCK).sp, fontWeight = FontWeight.Bold, style = TextStyle(shadow = textShadow()))
    }
}

// ---------------------------------------------------------------- 部件

/** 带阴影的纯图标按钮，用于非全屏行内按钮 */
@Composable
private fun ShadowIcon(
    icon: ImageVector,
    label: String,
    size: Dp,
    iconSize: Dp,
    tint: Color = Color.White,
    fontSize: Int = ChromeFontSizes.DEFAULT_SP,
    onClick: () -> Unit,
) {
    val textMode = PlaybackPrefs.chromeTextLabels
    // 只留文字/图标，无外圈；热区保底 40dp
    val hot = maxOf(size, 40.dp)
    Box(
        Modifier
            .peekTooltip(label)
            .height(hot)
            .widthIn(min = hot)
            .clickableNoRipple(onClick = onClick)
            .padding(horizontal = if (textMode) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (textMode) {
            Text(PlaybackPrefs.chromeShortLabel(label), color = tint, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = TextStyle(shadow = textShadow()))
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(iconSize + 1.dp),
            )
        }
    }
}

/** 弹幕开关专用：图标使用 custom_icon 字体（dm_on / dm_off） */
@Composable
private fun OverlayCircleDm(
    danmakuOn: Boolean,
    size: Dp,
    iconSize: Dp,
    fontSize: Int = ChromeFontSizes.DEFAULT_SP,
    onClick: () -> Unit,
) {
    val textMode = PlaybackPrefs.chromeTextLabels
    val hot = maxOf(size, 40.dp)
    Box(
        Modifier
            .peekTooltip(if (danmakuOn) "关闭弹幕" else "开启弹幕")
            .height(hot)
            .widthIn(min = hot)
            .clickableNoRipple(onClick = onClick)
            .padding(horizontal = if (textMode) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (textMode) {
            Text(
                "弹幕",
                color = if (danmakuOn) ActiveIconTint else Color.White,
                fontSize = fontSize.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = TextStyle(shadow = textShadow()),
            )
        } else if (danmakuOn) {
            DmOnIcon(iconSize = iconSize + 1.dp, tint = ActiveIconTint)
        } else {
            DmOffIcon(iconSize = iconSize + 1.dp, tint = Color.White)
        }
    }
}

/** 非全屏悬浮键（无外圈） */
@Composable
private fun FloatCircle(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    size: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .peekTooltip(label)
            .size(size)
            .clickableNoRipple(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) Color.White else Color(0x57FFFFFF),
            modifier = Modifier.size(iconSize + 1.dp),
        )
    }
}

/** 底部 dock 按钮：无外圈只留文字/图标；active 时金色 */
@Composable
internal fun DockIcon(
    icon: ImageVector,
    label: String,
    compact: Boolean,
    active: Boolean = false,
    fontSize: Int = ChromeFontSizes.DEFAULT_SP,
    onClick: () -> Unit,
) {
    val size = if (compact) 40.dp else 44.dp
    val textMode = PlaybackPrefs.chromeTextLabels
    Box(
        Modifier
            .peekTooltip(label)
            .height(size)
            .widthIn(min = size)
            .clickableNoRipple(onClick = onClick)
            .padding(horizontal = if (textMode) 6.dp else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (textMode) {
            Text(
                PlaybackPrefs.chromeShortLabel(label),
                color = if (active) ActiveIconTint else Color(0xEBFFFFFF),
                fontSize = fontSize.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = TextStyle(shadow = textShadow()),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) ActiveIconTint else Color(0xEBFFFFFF),
                modifier = Modifier.size(if (compact) 20.dp else 22.dp),
            )
        }
    }
}

/**
 * 紧凑时钟电量簇（像紫映右上角）：电池框内含电量数字、时间在电池下方。
 * 不单独占一行，高度约 26dp 塞进标题行。网速在播放参数里单独显示，簇里不再重复。
 */
@Composable
internal fun HeaderInfoCluster(clock: String, battery: Int, modifier: Modifier = Modifier, fontSize: Int = ChromeFontSizes.DEFAULT_SP) {
    // 时间与电池左侧对齐；电池右缘距屏幕边由头部容器右边距（电池右边距设置）决定，簇自身不再加边距
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier,
    ) {
        BatteryIndicator(level = battery, fontSize = fontSize)
        Text(
            text = clock,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = (fontSize - 3.5f).coerceAtLeast(7f).sp,
            lineHeight = (fontSize - 2f).coerceAtLeast(8f).sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 1.dp),
            style = TextStyle(shadow = textShadow()),
        )
    }
}

/** 自绘电池：电量数字在框内（不带百分号），填充为半透明电量条，低电量变红。框圆角固定 4dp：小尺寸图标不走圆角阶梯，8dp 会把 13.5dp 高的框两端变成半圆 */
@Composable
private fun BatteryIndicator(level: Int, fontSize: Int = ChromeFontSizes.DEFAULT_SP) {
    val isLow = level in 1..19
    val color = if (isLow) Color(0xFFFF453A) else Color.White
    // 框随按钮字号等比缩放（默认 13 时 24×13.5dp 与原样一致），免得字大了顶出框
    val scale = fontSize / ChromeFontSizes.DEFAULT_SP.toFloat()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = (24f * scale).dp, height = (13.5f * scale).dp)
                .border(1.dp, color.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                .padding(1.5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(level.coerceIn(0, 100) / 100f)
                    .align(Alignment.CenterStart)
                    .background(color.copy(alpha = 0.45f), RoundedCornerShape(2.5.dp)),
            )
            Text(
                text = "$level",
                color = Color.White,
                fontSize = (fontSize - 4f).coerceAtLeast(7f).sp,
                lineHeight = (fontSize - 2.5f).coerceAtLeast(8f).sp,
                letterSpacing = 0.4.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                style = TextStyle(shadow = textShadow(0xCC000000, 6f)),
            )
        }
        // 电池头贴近框体（间距 1dp）、略宽略矮、透明度低于框线，
        // 读作电池的一部分而不是一条独立的白色竖线
        Box(
            Modifier
                .padding(start = 1.dp)
                .size(width = 2.5.dp, height = 6.dp)
                .background(color.copy(alpha = 0.7f), RoundedCornerShape(AppRadius.Pill)),
        )
    }
}

@Composable
internal fun TimeLabel(text: String, compact: Boolean) {
    Text(
        text = text,
        color = Color.White.copy(alpha = if (compact) 0.74f else 0.72f),
        fontSize = if (compact) 12.sp else 11.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        style = TextStyle(shadow = textShadow(0x99000000), fontFeatureSettings = tabularFontFeature()),
    )
}

internal fun textShadow(color: Long = 0x99000000, blur: Float = 10f): androidx.compose.ui.graphics.Shadow =
    androidx.compose.ui.graphics.Shadow(
        color = Color(color),
        offset = Offset(0f, 1f),
        blurRadius = blur,
    )
