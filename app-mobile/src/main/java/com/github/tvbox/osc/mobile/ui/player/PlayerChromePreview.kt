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

/** 底部左侧影片快照卡 */
@Composable
internal fun DetailSnapshotCard(title: String, episode: String, meta: String, fontSize: Int = ChromeFontSizes.DEFAULT_SP) {    Row(
        Modifier
            .widthIn(max = 300.dp)
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(AppRadius.Lg))
            .background(Brush.linearGradient(listOf(Color(0x331F252C), Color(0x22101317))))
            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(AppRadius.Lg))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color(0x1AFFFFFF))
                .border(1.dp, Color(0x1AFFFFFF), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Movie,
                contentDescription = null,
                tint = Color(0xDBFFFFFF),
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = if (episode.isBlank()) title else "$title · $episode",
                color = Color(0xF5FFFFFF),
                fontSize = (fontSize * 12.4f / ChromeFontSizes.DEFAULT_SP).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.15).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = Color(0xADFFFFFF),
                    fontSize = (fontSize * 9.8f / ChromeFontSizes.DEFAULT_SP).sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * 设置 → 播放界面按钮 的边距实时预览：不手绘复制品，直接用全屏同款组件
 * （DockIcon 选项按钮、HeaderInfoCluster 电池时钟、TimeLabel）与真实状态
 * （五区顺序/显隐含左中/右中竖栏、文字按钮开关、播放参数位置/字号/总开关、八项边距），
 * 拖滑杆时与全屏界面读同一份 PlaybackPrefs 同步移动，不会与实际排版漂移。
 * 预览框按真实 dp 摆：顶部/底部选项文字中心距框上/下边 = 上/下中心距离，
 * 标题/选项/电池/参数的可见边缘距框边 = 各自边距设置。
 */
@Composable
internal fun ChromeMarginPreview() {
    val topCenter = PlaybackPrefs.chromeTopCenterDistanceDp
    val bottomCenter = PlaybackPrefs.chromeBottomCenterDistanceDp
    val optionPad = chromeOptionContainerPad(compact = true)
    val headerInfoAtTop = PlaybackPrefs.chromeVisible(PlaybackPrefs.ChromeButton.HEADER_INFO) &&
        PlaybackPrefs.chromeZone(PlaybackPrefs.ChromeButton.HEADER_INFO) ==
        PlaybackPrefs.ChromeZone.TOP_RIGHT
    val clock = rememberClock()
    val battery = rememberBatteryLevel()
    fun zoneButtons(zone: PlaybackPrefs.ChromeZone) =
        PlaybackPrefs.chromeZoneButtons(zone).filter { PlaybackPrefs.chromeVisible(it) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(196.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF2A3138),
                    0.5f to Color(0xFF14181D),
                    1f to Color(0xFF232A31),
                ),
            ),
    ) {
        // 播放参数：真实位置角/字号/边距，上角锚点走独立上边距（不再随上中心距离）、
        // 下角随下中心距离避开进度行，总开关关着时淡显，方便关着也能调边距
        val paramsPosition = PlaybackPrefs.paramsOsdPosition(PlaybackPrefs.ParamsSurface.FULLSCREEN)
        val paramsRight = paramsPosition == PlaybackPrefs.ParamsOsdPosition.TOP_RIGHT ||
            paramsPosition == PlaybackPrefs.ParamsOsdPosition.BOTTOM_RIGHT
        val paramsBottom = paramsPosition == PlaybackPrefs.ParamsOsdPosition.BOTTOM_LEFT ||
            paramsPosition == PlaybackPrefs.ParamsOsdPosition.BOTTOM_RIGHT
        val paramsFont = (PlaybackPrefs.paramsFontSize(PlaybackPrefs.ParamsSurface.FULLSCREEN) - 1)
            .coerceAtLeast(8)
        val paramsAlpha = if (PlaybackPrefs.paramsOsdOn) 1f else 0.35f
        Column(
            Modifier
                .align(
                    when {
                        paramsBottom && paramsRight -> Alignment.BottomEnd
                        paramsBottom -> Alignment.BottomStart
                        paramsRight -> Alignment.TopEnd
                        else -> Alignment.TopStart
                    },
                )
                .padding(
                    start = PlaybackPrefs.chromeParamsMarginDp.dp,
                    end = PlaybackPrefs.chromeParamsMarginDp.dp,
                    top = PlaybackPrefs.chromeParamsTopMarginDp.dp,
                    bottom = (bottomCenter + 38).dp,
                ),
            horizontalAlignment = if (paramsRight) Alignment.End else Alignment.Start,
        ) {
            listOf("分辨率" to "1920×1080", "码率" to "8.0 Mbps", "网速" to "2.0 MB/s")
                .forEach { (label, value) ->
                    Row {
                        Text(
                            text = label,
                            color = Color.White.copy(alpha = 0.65f * paramsAlpha),
                            fontSize = paramsFont.sp,
                            lineHeight = (paramsFont + 5).sp,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(shadow = textShadow()),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = value,
                            color = Color.White.copy(alpha = paramsAlpha),
                            fontSize = paramsFont.sp,
                            lineHeight = (paramsFont + 5).sp,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(shadow = textShadow()),
                        )
                    }
                }
        }
        // 顶栏：与全屏同构（标题+副行 / 右上区 / 电池簇）。选项/电池按上中心距离
        // 平移（净 offset = 上中心距离 - 10dp）；标题列另按标题上边距补偿，
        // 标题顶距框顶 = 标题上边距，不随上中心距离。
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .offset(y = (topCenter - 10).dp)
                .padding(
                    start = PlaybackPrefs.chromeTitleMarginDp.dp,
                    end = if (headerInfoAtTop) PlaybackPrefs.chromeBatteryMarginDp.dp else optionPad,
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Column(
                Modifier.weight(1f).offset(
                    y = ChromeMargins.titleTopOffsetDp(
                        PlaybackPrefs.chromeTitleTopMarginDp, topCenter,
                    ).dp,
                ),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "标题示例",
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
                Text(
                    text = "1920×1080",
                    color = Color.White.copy(alpha = 0.64f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 3.dp),
                    style = TextStyle(shadow = textShadow(0x80000000)),
                )
            }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier.offset(y = (-10).dp).padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                zoneButtons(PlaybackPrefs.ChromeZone.TOP_RIGHT)
                    .filter { it != PlaybackPrefs.ChromeButton.HEADER_INFO }
                    .take(3)
                    .forEach { button ->
                        DockIcon(chromePreviewIcon(button), button.label, compact = true, fontSize = PlaybackPrefs.chromeFontSize(button)) {}
                    }
            }
            if (headerInfoAtTop) {
                Spacer(Modifier.width(10.dp))
                // 电池中心对齐选项文字中心、时间左对齐，与全屏同一偏移
                HeaderInfoCluster(clock = clock, battery = battery, modifier = Modifier.offset(y = 3.dp), fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.HEADER_INFO))
            }
        }
        // 底栏：进度行 + 左下/右下区，整块按下中心距离平移，
        // 选项行高 40dp 贴框底时中心 20dp，offset 后中心距框底 = 下中心距离
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .offset(y = (-(bottomCenter - 20)).dp)
                .padding(start = optionPad, end = optionPad),
        ) {
            Row(
                Modifier.padding(
                    horizontal = if (PlaybackPrefs.chromeTextLabels) 8.dp else 12.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimeLabel("12:34", compact = true)
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(2.6.dp)
                        .background(Color(0x3DFFFFFF), RoundedCornerShape(AppRadius.Pill)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.35f)
                            .fillMaxHeight()
                            .background(Color.White, RoundedCornerShape(AppRadius.Pill)),
                    )
                }
                Spacer(Modifier.width(10.dp))
                TimeLabel("45:00", compact = true)
            }
            Spacer(Modifier.height(1.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    zoneButtons(PlaybackPrefs.ChromeZone.BOTTOM_LEFT)
                        .filter { it != PlaybackPrefs.ChromeButton.SIDE_TRANSPORT }
                        .take(2)
                        .forEach { button ->
                            DockIcon(chromePreviewIcon(button), button.label, compact = true, fontSize = PlaybackPrefs.chromeFontSize(button)) {}
                        }
                }
                Spacer(Modifier.weight(1f))
                Row(
                    Modifier.padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    zoneButtons(PlaybackPrefs.ChromeZone.BOTTOM_RIGHT)
                        .take(4)
                        .forEach { button ->
                            DockIcon(chromePreviewIcon(button), button.label, compact = true, fontSize = PlaybackPrefs.chromeFontSize(button)) {}
                        }
                }
            }
        }
        // 左中/右中竖栏：与全屏同构（两侧居中竖列、间距 6dp、容器边距扣
        // 内缩同底栏、宽上限 140dp）；预览高有限只画前 3 个，全屏可竖滑看全
        listOf(
            PlaybackPrefs.ChromeZone.MID_LEFT to Alignment.CenterStart,
            PlaybackPrefs.ChromeZone.MID_RIGHT to Alignment.CenterEnd,
        ).forEach { (zone, alignment) ->
            val buttons = zoneButtons(zone).take(3)
            if (buttons.isNotEmpty()) {
                Column(
                    Modifier
                        .align(alignment)
                        .padding(start = optionPad, end = optionPad)
                        .widthIn(max = 140.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    buttons.forEach { button ->
                        when (button) {
                            PlaybackPrefs.ChromeButton.HEADER_INFO ->
                                HeaderInfoCluster(clock = clock, battery = battery, fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.HEADER_INFO))
                            PlaybackPrefs.ChromeButton.SIDE_TRANSPORT -> {
                                DockIcon(Icons.Rounded.SkipPrevious, "上一集", compact = true, fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.SIDE_TRANSPORT)) {}
                                DockIcon(Icons.Rounded.SkipNext, "下一集", compact = true, fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.SIDE_TRANSPORT)) {}
                            }
                            PlaybackPrefs.ChromeButton.SNAPSHOT ->
                                DetailSnapshotCard(title = "标题示例", episode = "", meta = "", fontSize = PlaybackPrefs.chromeFontSize(PlaybackPrefs.ChromeButton.SNAPSHOT))
                            else ->
                                DockIcon(chromePreviewIcon(button), button.label, compact = true, fontSize = PlaybackPrefs.chromeFontSize(button)) {}
                        }
                    }
                }
            }
        }
    }
}

/** 预览里选项按钮的图标，与全屏 ClassicZoneButton 同款（文字模式下不显示） */
private fun chromePreviewIcon(button: PlaybackPrefs.ChromeButton): ImageVector = when (button) {
    PlaybackPrefs.ChromeButton.URL -> Icons.Rounded.Link
    PlaybackPrefs.ChromeButton.PARSE -> Icons.AutoMirrored.Rounded.AltRoute
    PlaybackPrefs.ChromeButton.ENGINE -> Icons.Rounded.SurroundSound
    PlaybackPrefs.ChromeButton.DECODE -> Icons.Rounded.Memory
    PlaybackPrefs.ChromeButton.PARAMS -> Icons.Rounded.Info
    PlaybackPrefs.ChromeButton.PIP -> Icons.Rounded.PictureInPicture
    PlaybackPrefs.ChromeButton.DANMAKU_SETTINGS -> Icons.Rounded.Subtitles
    PlaybackPrefs.ChromeButton.DANMAKU_DELAY -> Icons.Rounded.Timer
    PlaybackPrefs.ChromeButton.DANMAKU_SEARCH -> Icons.Rounded.ManageSearch
    PlaybackPrefs.ChromeButton.FULLSCREEN -> Icons.Rounded.CloseFullscreen
    PlaybackPrefs.ChromeButton.EPISODES -> Icons.Rounded.FormatListBulleted
    PlaybackPrefs.ChromeButton.SKIP_INTRO -> Icons.Rounded.NorthEast
    PlaybackPrefs.ChromeButton.SKIP_OUTRO -> Icons.Rounded.SouthEast
    PlaybackPrefs.ChromeButton.SPEED -> Icons.Rounded.Speed
    PlaybackPrefs.ChromeButton.SCALE -> Icons.Rounded.AspectRatio
    PlaybackPrefs.ChromeButton.LOCK -> Icons.Rounded.LockOpen
    PlaybackPrefs.ChromeButton.SCREENSHOT -> Icons.Rounded.PhotoCamera
    PlaybackPrefs.ChromeButton.ROTATE -> Icons.Rounded.ScreenRotation
    PlaybackPrefs.ChromeButton.SIDE_TRANSPORT -> Icons.Rounded.SkipNext
    PlaybackPrefs.ChromeButton.SNAPSHOT -> Icons.Rounded.Movie
    PlaybackPrefs.ChromeButton.VIDEO_TRACK -> Icons.Rounded.VideoSettings
    PlaybackPrefs.ChromeButton.AUDIO_TRACK -> Icons.Rounded.Audiotrack
    PlaybackPrefs.ChromeButton.SUBTITLE -> Icons.Rounded.ClosedCaption
    else -> Icons.Rounded.Tune
}
