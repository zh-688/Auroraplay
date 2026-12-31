package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature

import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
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

// ---------------------------------------------------------------- 手势

@Composable
internal fun GestureLayer(
    session: PlayerSession,
    enabled: Boolean,
    fullscreen: Boolean,
    onToggleControls: () -> Unit,
    onHud: (GestureHud) -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onToggleFullscreen: () -> Unit,
) {
    val context = LocalContext.current
    val audio = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val brightness = rememberPlayerBrightness()

    Box(
        Modifier
            .fillMaxSize()
            // 长按临时倍速：放在最前并在 Initial pass 观察/消费，
            // 触发后吃掉事件，避免和点按、拖动快进互相干扰
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var boosted = false
                    var distance = 0f
                    var lastPos = down.position
                    val slop = viewConfiguration.touchSlop
                    while (true) {
                        val event = if (boosted) {
                            awaitPointerEvent(PointerEventPass.Initial)
                        } else {
                            // 鼠标/手指按住完全不动不会产生 move 事件，必须靠超时推进判定
                            withTimeoutOrNull(100L) { awaitPointerEvent(PointerEventPass.Initial) }
                        }
                        if (event == null) {
                            if (SystemClock.uptimeMillis() - down.uptimeMillis >= 500L) {
                                boosted = true
                                session.applyBoost(true)
                            }
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            if (event.changes.all { !it.pressed }) break
                            continue
                        }
                        if (!change.pressed) {
                            if (boosted) {
                                change.consume()
                                session.applyBoost(false)
                            }
                            break
                        }
                        distance += (change.position - lastPos).getDistance()
                        lastPos = change.position
                        if (boosted) {
                            change.consume()
                        } else {
                            // 事件被控件自己的长按气泡消费了：这次按在按钮上，不加速
                            if (change.isConsumed) break
                            if (distance > slop) break
                            if (change.uptimeMillis - down.uptimeMillis >= 500L) {
                                boosted = true
                                session.applyBoost(true)
                            }
                        }
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onTap = { onToggleControls() },
                    onDoubleTap = { offset ->
                        // 双击模式 1：左三分之一快退、右三分之一快进，中间播放/暂停
                        val third = size.width / 3f
                        when {
                            PlaybackPrefs.doubleTap == 1 && offset.x < third -> {
                                session.skipBack()
                                onHud(GestureHud(seekBackIcon(), "后退 ${PlaybackPrefs.seekStep} 秒", -1f))
                            }
                            PlaybackPrefs.doubleTap == 1 && offset.x > size.width - third -> {
                                session.skipForward()
                                onHud(GestureHud(seekForwardIcon(), "前进 ${PlaybackPrefs.seekStep} 秒", -1f))
                            }
                            else -> session.togglePlay()
                        }
                    },
                )
            }
            .pointerInput(enabled, fullscreen, brightness) {
                if (!enabled) return@pointerInput
                var mode = 0 // 1 进度 2 亮度 3 音量 4 全屏
                var start = Offset.Zero
                var startPosition = 0L
                var totalDrag = Offset.Zero
                var startLevel = 0f
                var level = 0f
                var seekTarget = 0L
                var lastAppliedLevel = Float.NaN
                var lastAppliedVolume = -1
                var lastHudPercent = -1
                // 顶部死区：全屏下拉状态栏的起手在顶边内，整段拖动不判亮度/音量/退全屏
                val topDeadPx = 24.dp.toPx()
                // 左右滑动调进度的参考宽度：按 dp 距离映射，全屏/详情小窗手感一致
                val seekReferencePx = 800.dp.toPx()
                detectDragGestures(
                    onDragStart = { offset ->
                        mode = 0
                        start = offset
                        startPosition = session.position
                        totalDrag = Offset.Zero
                        seekTarget = startPosition
                        lastAppliedLevel = Float.NaN
                        lastAppliedVolume = -1
                        lastHudPercent = -1
                        startLevel = when {
                            offset.x < size.width / 3f -> brightness.gestureStart
                            offset.x > size.width * 2 / 3f -> {
                                val max = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1
                                (audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0) / max.toFloat()
                            }
                            else -> 0f
                        }
                        level = startLevel
                    },
                    onDragEnd = {
                        when (mode) {
                            1 -> onSeekCommit(seekTarget)
                            2 -> brightness.set(level.coerceIn(0.02f, 1f))
                            3 -> applyVolume(audio, level)
                        }
                        totalDrag = Offset.Zero
                        startLevel = 0f
                        level = 0f
                        seekTarget = 0L
                        lastAppliedLevel = Float.NaN
                        lastAppliedVolume = -1
                        lastHudPercent = -1
                        mode = 0
                    },
                    onDragCancel = {
                        totalDrag = Offset.Zero
                        startLevel = 0f
                        level = 0f
                        seekTarget = 0L
                        lastAppliedLevel = Float.NaN
                        lastAppliedVolume = -1
                        lastHudPercent = -1
                        mode = 0
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        if (start.x < 40f || start.x > size.width - 40f || start.y < topDeadPx) return@detectDragGestures
                        totalDrag += drag
                        if (mode == 0) {
                            val dx = change.position.x - start.x
                            val dy = change.position.y - start.y
                            mode = when {
                                abs(dx) > abs(dy) * 3 && abs(dx) > 12f ->
                                    if (PlaybackPrefs.gestureSeek) 1 else 0
                                abs(dy) > abs(dx) * 3 && abs(dy) > 12f ->
                                    when {
                                        change.position.x < size.width / 3f -> if (PlaybackPrefs.gestureLevel) 2 else 0
                                        change.position.x > size.width * 2 / 3f -> if (PlaybackPrefs.gestureLevel) 3 else 0
                                        else -> 4
                                    }
                                else -> 0
                            }
                        }
                        when (mode) {
                            1 -> {
                                val total = session.duration.coerceAtLeast(1L)
                                // 滑满参考宽 800dp 对应的时长：总时长 1/10，下限 45 秒、上限 180 秒。
                                // 以前滑满播放器宽度 = 整个总时长，45 分钟片滑 1/4 屏（200dp）
                                // 就跳 11 分 15 秒、滑 40dp 跳 2 分 15 秒；现在同例分别约 45 秒、9 秒。
                                // 按 dp 距离而非容器宽度占比，详情页小窗和全屏手感一致。
                                val spanMs = (total / 10).coerceIn(45_000L, 180_000L)
                                    .coerceAtMost(total)
                                val deltaMs = (totalDrag.x / seekReferencePx * spanMs).toLong()
                                seekTarget = if (session.duration <= 0L) {
                                    startPosition
                                } else {
                                    (startPosition + deltaMs).coerceIn(0L, total)
                                }
                                level = seekTarget.toFloat() / total
                                onSeekPreview(seekTarget)
                                onHud(
                                    GestureHud(
                                        Icons.Rounded.PlayArrow,
                                        "${formatTime(startPosition)} → ${formatTime(seekTarget)}",
                                        level,
                                    ),
                                )
                            }

                            2 -> {
                                level = (startLevel - totalDrag.y / size.height).coerceIn(0f, 1f)
                                val percent = (level * 100).roundToInt()
                                if (lastAppliedLevel.isNaN() || abs(level - lastAppliedLevel) >= 0.005f) {
                                    brightness.set(level.coerceIn(0.02f, 1f))
                                    lastAppliedLevel = level
                                }
                                if (percent != lastHudPercent) {
                                    onHud(GestureHud(Icons.Rounded.BrightnessHigh, "亮度 ${percent}%", level))
                                    lastHudPercent = percent
                                }
                            }

                            3 -> {
                                level = (startLevel - totalDrag.y / size.height).coerceIn(0f, 1f)
                                val percent = (level * 100).roundToInt()
                                val max = audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 1
                                val target = (level * max).roundToInt()
                                if (target != lastAppliedVolume) {
                                    applyVolume(audio, level)
                                    lastAppliedVolume = target
                                }
                                if (percent != lastHudPercent) {
                                    onHud(GestureHud(Icons.Rounded.VolumeUp, "音量 ${percent}%", level))
                                    lastHudPercent = percent
                                }
                            }

                            4 -> {
                                val dy = change.position.y - start.y
                                if (abs(dy) > size.height * 0.08f) {
                                    onToggleFullscreen()
                                    mode = 0
                                }
                            }
                        }
                    },
                )
            },
    )
}

private fun applyVolume(audio: AudioManager?, value: Float) {
    audio ?: return
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    val target = (value * max).roundToInt().coerceIn(0, max)
    audio.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
}

@Composable
internal fun GestureHudView(hud: GestureHud) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(bottom = 40.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(AppRadius.Md))
                .background(Color.Black.copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = AppAlpha.BorderFaint), RoundedCornerShape(AppRadius.Md))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(hud.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(hud.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            // progress < 0：一次性提示（双击快进快退），不画进度条
            if (hud.progress >= 0f) {
            Spacer(Modifier.width(10.dp))
            Canvas(Modifier.width(72.dp).height(4.dp)) {
                drawLine(
                    Color.White.copy(alpha = 0.24f),
                    Offset(0f, size.height / 2f),
                    Offset(size.width, size.height / 2f),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    Color.White,
                    Offset(0f, size.height / 2f),
                    Offset(size.width * hud.progress.coerceIn(0f, 1f), size.height / 2f),
                    strokeWidth = size.height,
                    cap = StrokeCap.Round,
                )
            }
            }
        }
    }
}
