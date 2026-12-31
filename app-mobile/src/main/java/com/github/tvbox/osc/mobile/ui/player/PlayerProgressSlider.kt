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

// ---------------------------------------------------------------- 进度条

/**
 * 进度条：全屏/非全屏两套轨道参数，片头片尾区间画蓝色渐变带和边界线。
 */
@Composable
internal fun ProSlider(
    position: Long,
    duration: Long,
    buffered: Int,
    trackHeight: Dp,
    thumbRadius: Dp,
    bufferedColor: Color,
    inactiveColor: Color,
    introSec: Int = 0,
    outroSec: Int = 0,
    onDrag: (Float) -> Unit,
    onCommit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = duration.coerceAtLeast(1L)
    var localFraction by remember { mutableFloatStateOf(-1f) }
    val fraction = if (localFraction >= 0f) localFraction else (position.toFloat() / total).coerceIn(0f, 1f)
    val showSkip = duration > 0 && (introSec > 0 || outroSec > 0)
    // 有片头片尾标记时，轨道上方留 26dp 给时间胶囊，避免压住进度条
    val height = (thumbRadius * 2 + if (showSkip) 38.dp else 12.dp).coerceIn(28.dp, 56.dp)
    val introFraction = if (duration > 0) (introSec * 1000f / duration).coerceIn(0f, 1f) else 0f
    val outroStart = if (duration > 0) ((duration - outroSec * 1000f) / duration).coerceIn(0f, 1f) else 1f

    Box(modifier.fillMaxWidth().height(height).testTag("playerSeekBar")) {
        // 片头/片尾时间标签：占轨道上方的独立一档，按分数定位，首尾自动收边。
        // matchParentSize 撑满外层盒，标签区在顶、轨道贴底，互不重叠
        if (showSkip) {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.matchParentSize()) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                if (introSec > 0) {
                    val labelWidth = with(density) { 54.dp.toPx() }
                    val offsetDp = with(density) {
                        val maxOffset = (maxWidth.toPx() - labelWidth).coerceAtLeast(0f)
                        ((maxWidth.toPx() * introFraction - labelWidth / 2f)
                            .coerceIn(0f, maxOffset)).toDp()
                    }
                    SkipBoundaryLabel(
                        label = formatTime(introSec * 1000L),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = offsetDp),
                    )
                }
                if (outroSec > 0) {
                    val labelWidth = with(density) { 54.dp.toPx() }
                    val offsetDp = with(density) {
                        val maxOffset = (maxWidth.toPx() - labelWidth).coerceAtLeast(0f)
                        ((maxWidth.toPx() * outroStart - labelWidth / 2f)
                            .coerceIn(0f, maxOffset)).toDp()
                    }
                    SkipBoundaryLabel(
                        label = formatTime((duration - outroSec * 1000L).coerceAtLeast(0L)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset(x = offsetDp),
                    )
                }
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .height(thumbRadius * 2 + 12.dp)
                        .pointerInput(total) {
                            detectTapGestures { offset ->
                                val f = (offset.x / size.width).coerceIn(0f, 1f)
                                onCommit((total * f).toLong())
                            }
                        }
                        .pointerInput(total) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    localFraction = (offset.x / size.width).coerceIn(0f, 1f)
                                    onDrag(total * localFraction)
                                },
                                onDragEnd = {
                                    if (localFraction >= 0f) onCommit((total * localFraction).toLong())
                                    localFraction = -1f
                                },
                                onDragCancel = { localFraction = -1f },
                                onDrag = { change, _ ->
                                    val f = (change.position.x / size.width).coerceIn(0f, 1f)
                                    localFraction = f
                                    onDrag(total * f)
                                },
                            )
                        },
                ) {
                    val centerY = size.height / 2f
                    val track = trackHeight.toPx()
                    val radius = thumbRadius.toPx()
                    val laneHalf = (track / 2f) + 3.dp.toPx()

                    drawLine(inactiveColor, Offset(0f, centerY), Offset(size.width, centerY), track, StrokeCap.Round)
                    drawLine(
                        bufferedColor,
                        Offset(0f, centerY),
                        Offset(size.width * (buffered / 100f), centerY),
                        track,
                        StrokeCap.Round,
                    )
                    // 片头区间：蓝色渐变带
                    if (introSec > 0 && introFraction > 0f) {
                        drawSkipZone(0f, introFraction, centerY, laneHalf, Color(0x469AD7FF), Color(0x269AD7FF))
                        drawBoundary(introFraction, centerY, laneHalf, Color(0xFFBDE7FF))
                    }
                    // 片尾区间：白色渐变带
                    if (outroSec > 0 && outroStart < 1f) {
                        drawSkipZone(outroStart, 1f, centerY, laneHalf, Color(0x1EFFFFFF), Color(0x3AFFFFFF))
                        drawBoundary(outroStart, centerY, laneHalf, Color.White)
                    }
                    drawLine(
                        Color.White,
                        Offset(0f, centerY),
                        Offset(size.width * fraction, centerY),
                        track,
                        StrokeCap.Round,
                    )
                    drawCircle(
                        Color.White,
                        radius,
                        Offset(sliderThumbX(fraction, radius), centerY),
                    )
                }
            }
        } else {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.CenterStart)
                    .height(thumbRadius * 2 + 12.dp)
                    .pointerInput(total) {
                        detectTapGestures { offset ->
                            val f = (offset.x / size.width).coerceIn(0f, 1f)
                            onCommit((total * f).toLong())
                        }
                    }
                    .pointerInput(total) {
                        detectDragGestures(
                            onDragStart = { offset ->
                                localFraction = (offset.x / size.width).coerceIn(0f, 1f)
                                onDrag(total * localFraction)
                            },
                            onDragEnd = {
                                if (localFraction >= 0f) onCommit((total * localFraction).toLong())
                                localFraction = -1f
                            },
                            onDragCancel = { localFraction = -1f },
                            onDrag = { change, _ ->
                                val f = (change.position.x / size.width).coerceIn(0f, 1f)
                                localFraction = f
                                onDrag(total * f)
                            },
                        )
                    },
            ) {
                val centerY = size.height / 2f
                val track = trackHeight.toPx()
                val radius = thumbRadius.toPx()
                drawLine(inactiveColor, Offset(0f, centerY), Offset(size.width, centerY), track, StrokeCap.Round)
                drawLine(
                    bufferedColor,
                    Offset(0f, centerY),
                    Offset(size.width * (buffered / 100f), centerY),
                    track,
                    StrokeCap.Round,
                )
                drawLine(
                    Color.White,
                    Offset(0f, centerY),
                    Offset(size.width * fraction, centerY),
                    track,
                    StrokeCap.Round,
                )
                drawCircle(
                    Color.White,
                    radius,
                    Offset(sliderThumbX(fraction, radius), centerY),
                )
            }
        }
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.sliderThumbX(
    fraction: Float,
    radius: Float,
): Float {
    val width = size.width
    return if (width <= radius * 2f) width / 2f
    else (width * fraction).coerceIn(radius, width - radius)
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSkipZone(
    startFraction: Float,
    endFraction: Float,
    centerY: Float,
    laneHalf: Float,
    startColor: Color,
    endColor: Color,
) {
    val left = size.width * startFraction
    val right = size.width * endFraction
    if (right - left <= 1f) return
    val brush = Brush.horizontalGradient(listOf(startColor, endColor), left, right)
    drawRoundRect(
        brush = brush,
        topLeft = Offset(left, centerY - laneHalf),
        size = androidx.compose.ui.geometry.Size(right - left, laneHalf * 2),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
    )
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBoundary(
    fraction: Float,
    centerY: Float,
    laneHalf: Float,
    color: Color,
) {
    val x = size.width * fraction
    drawLine(color.copy(alpha = 0.28f), Offset(x, centerY - laneHalf - 2.dp.toPx()), Offset(x, centerY + laneHalf + 2.dp.toPx()), 5.dp.toPx())
    drawLine(color, Offset(x, centerY - laneHalf - 2.dp.toPx()), Offset(x, centerY + laneHalf + 2.dp.toPx()), 1.8.dp.toPx())
}

/** 轨道上方的片头/片尾时刻胶囊 */
@Composable
private fun SkipBoundaryLabel(
    label: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(AppRadius.Pill))
            .background(Color(0x660B0D10))
            .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(AppRadius.Pill))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
