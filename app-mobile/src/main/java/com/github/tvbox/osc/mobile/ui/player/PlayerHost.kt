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

/** 播放器控件自动隐藏延迟：3 秒 */
private const val HIDE_DELAY = 3000L

/** 手势期间显示的提示 */
internal data class GestureHud(val icon: ImageVector, val label: String, val progress: Float)

/**
 * 播放器宿主：内嵌和全屏共用同一个 [PlayerSession]。
 * 非全屏 = 图标行内按钮 + 悬浮中央键；
 * 全屏 = 单行头部（标题/操作条，右端紧凑时钟电量）、玻璃侧栏、进度行 + 影片快照卡 + dock 图标组，锁定时只留左下「已锁定」胶囊（几秒后自动收起，点屏幕唤出）。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun PlayerHost(
    session: PlayerSession,
    fullscreen: Boolean,
    poster: String,
    resolving: Boolean,
    canPlay: Boolean,
    sources: List<PlaySource>,
    sourceIndex: Int,
    episodes: List<Pair<Int, Episode>>,
    episodeIndex: Int,
    episodeName: String,
    title: String,
    meta: String,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleOrientation: () -> Unit,
    onSelectSource: (Int) -> Unit,
    onSelectEpisode: (Int) -> Unit,
    /** 多画质：选集面板播放源下面一行；空则不显示 */
    qualities: List<com.github.tvbox.osc.mobile.data.QualityItem> = emptyList(),
    qualityIndex: Int = 0,
    onSelectQuality: (Int) -> Unit = {},
    /** 选集倒序：与详情页共用 DetailViewModel 的状态 */
    reversed: Boolean = false,
    onToggleReversed: () -> Unit = {},
    onPipChanged: (Boolean) -> Unit = {},
    sheet: PlayerSheet = PlayerSheet.None,
    onOpenSheet: (PlayerSheet) -> Unit = {},
    showKey: String = "",
    /** 详情页竖屏播放器下缘；弹窗层从该位置开始，不遮挡视频。 */
    sheetAnchorTop: Dp? = null,
    /** 详情页竖屏：整块面板由页面本体平级接管，这里只剩贴着播放器的小浮层 */
    inlinePanels: Boolean = false,
    /** 退出保持期：全部控件 snap 藏匿，转屏画面里不带按钮（见 DetailScreen exitRotate） */
    chromeSuppressed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val started = session.playState != MyVideoView.STATE_IDLE
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var pip by remember { mutableStateOf(false) }
    var hud by remember { mutableStateOf<GestureHud?>(null) }
    var dragging by remember { mutableFloatStateOf(-1f) }
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val currentOnPrev by rememberUpdatedState(onPrev)
    val currentOnNext by rememberUpdatedState(onNext)

    DisposableEffect(session, session.backgroundPlayback) {
        if (session.backgroundPlayback) {
            BackgroundPlaybackService.enable(context, session, { currentOnPrev() }, { currentOnNext() })
        } else {
            BackgroundPlaybackService.disable(context, session)
        }
        onDispose {
            if (session.backgroundPlayback) BackgroundPlaybackService.disable(context, session)
        }
    }
    // 上下集可用性变了（选集加载完/切集）同步 MediaSession 可用动作，
    // 通知不再靠定时重建拾取这类变化
    LaunchedEffect(session, hasPrev, hasNext) {
        BackgroundPlaybackService.refreshIfActive(session)
    }
    // 画中画进出：系统栏由系统接管，界面只留视频。
    // PipController.inPip 由 Activity 回调即时更新（变化时重启这里，控件立刻收起）；
    // 轮询兜底多窗口等不回调的场景，但只在可能进出小窗时跑：已起播、前台
    // （小窗期间 Activity 仍 STARTED）、且在播或已在小窗。暂停在前台时进小窗
    // 只靠按钮，回调会重启这里立即核对；切后台（非小窗）系统不会再进小窗，
    // 停轮询，回前台时 effect 重启先核对一次再决定是否继续。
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
    val pipNow = PipController.inPip
    val playingNow = session.playing
    LaunchedEffect(activity, pipNow, started, lifecycleStarted, playingNow) {
        while (true) {
            val inPip = pipNow || activity?.isInPictureInPictureMode == true
            if (inPip != pip) {
                pip = inPip
                onPipChanged(inPip)
                session.onPipModeChanged(inPip)
                if (inPip) {
                    controls = false
                    locked = false
                }
            }
            if (!started || !lifecycleStarted || (!playingNow && !inPip)) break
            delay(1000)
        }
    }

    // 登记为当前画中画目标：小窗按钮、自动画中画都靠它
    val currentHasPrev by rememberUpdatedState(hasPrev)
    val currentHasNext by rememberUpdatedState(hasNext)
    val pipTarget = remember(session) {
        PipController.Target(
            aspect = { session.videoAspect },
            playing = { session.playing },
            hasPrev = { currentHasPrev },
            hasNext = { currentHasNext },
            onToggle = { session.togglePlay() },
            onPrev = { currentOnPrev() },
            onNext = { currentOnNext() },
            onSeekBack = { session.skipBack() },
            onSeekForward = { session.skipForward() },
            sourceView = { session.host },
        )
    }
    DisposableEffect(pipTarget) {
        PipController.register(pipTarget)
        onDispose { PipController.unregister(pipTarget) }
    }
    LaunchedEffect(pipTarget, session.playing, session.videoAspect, hasPrev, hasNext, started) {
        PipController.refresh()
    }

    val enterPip: () -> Unit = { PipController.enter(context) }

    // 退到后台：没开后台播放就暂停（小窗里 Activity 不会 STOP，照常播）
    DisposableEffect(lifecycle, session) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> session.onBackground()
                androidx.lifecycle.Lifecycle.Event.ON_START -> session.onForeground()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // 起播自动全屏：每次新起播出画面后进一次；用户退出全屏后同一集不再拉回去
    val currentFullscreen by rememberUpdatedState(fullscreen)
    var autoFullscreenToken by remember { mutableIntStateOf(-1) }
    LaunchedEffect(session.playToken, session.playState) {
        if (session.playState != MyVideoView.STATE_PLAYING || autoFullscreenToken == session.playToken) return@LaunchedEffect
        autoFullscreenToken = session.playToken
        if (PlaybackPrefs.autoFullscreen && !currentFullscreen && !pip) onToggleFullscreen()
    }


    LaunchedEffect(session.playing, controls, dragging, fullscreen, locked, pip) {
        // 只有全屏自动隐藏（暂停时也要）；详情小窗按钮常显，
        // 只靠点视频区域手动开关（GestureLayer onToggleControls），
        // 播放/暂停状态不影响。落回详情时下方形态落定 effect 会把
        // controls 置回 true 恢复常显。
        if (fullscreen && controls && !locked && dragging < 0f && !pip) {
            delay(HIDE_DELAY)
            controls = false
        }
    }
    // 锁定后的解锁入口（左栏锁键 + 左下胶囊）同控件一样自动收起，点屏幕再亮一次
    var lockUi by remember { mutableStateOf(false) }
    LaunchedEffect(locked) {
        if (locked) controls = false
        lockUi = locked
    }
    LaunchedEffect(locked, lockUi) {
        if (locked && lockUi) {
            delay(HIDE_DELAY)
            lockUi = false
        }
    }
    // 顶部提示自动消失，不再一直挂着
    LaunchedEffect(session.message) {
        if (session.message.isNotBlank()) {
            delay(2500)
            session.clearMessage()
        }
    }
    // 控件形态切换（全屏↔小窗）先藏后显，必须同步判定、不能靠 effect：
    // 上一版在 LaunchedEffect 里置 chromeSettling，effect 在首帧组合之后才跑，
    // 形态翻转+布局缩小那一帧控件仍按旧状态渲染，下一帧才开始 fadeOut 退出
    // 动画——退出动画会在小窗里把按钮完整渲染着淡出，就是她看到的「全屏
    // 按钮缩小到小窗然后消失」。改法：已落定形态记在 chromeSettledForm，
    // 与当前 fullscreen 不一致即本帧同步判定藏匿（组合阶段就生效，布局缩小
    // 前 alpha 已归零）；退出动画在藏匿期用 snap() 不渲染淡出过程。
    // 落定等待绑 AppMotion 时长（380/320 比例，覆盖 220ms 幕布），关动画时
    // 为 0，不再写死 380ms。
    var chromeSettledForm by remember { mutableStateOf(fullscreen) }
    var chromeSettling by remember { mutableStateOf(false) }
    val chromeFormMismatch = chromeSettledForm != fullscreen
    val chromeHidden = chromeSettling || chromeFormMismatch || chromeSuppressed
    // 暂停时 1s ticker 只为可见的进度/OSD 表面跑：控件（进度条）、播放参数、
    // 屏显标题/进度/网速（纯时间项靠自己的时钟，不需要 ticker）、迷你进度。
    // 详情小窗与全屏共用这一处判定；锁定/小窗/形态切换藏匿期都不算可见。
    val tickerUiVisible = started && !pip && !chromeHidden && (
        (controls && !locked) ||
            (!locked && PlaybackPrefs.paramsOsdOn) ||
            (!controls && !locked && (session.osdTitle || session.osdProgress || session.osdSpeed)) ||
            showPlayerMiniProgress(
                session.bottomProgress, fullscreen,
                controls && !locked && !chromeHidden, pip, session.duration,
            )
        )
    SideEffect { session.setUiRefreshVisible(tickerUiVisible) }
    DisposableEffect(session) {
        onDispose { session.setUiRefreshVisible(false) }
    }
    LaunchedEffect(fullscreen) {
        if (!fullscreen) locked = false
        if (!chromeFormMismatch) {
            // 快速进出又翻回已落定形态：清掉被取消的落定等待，免得一直藏着
            chromeSettling = false
            return@LaunchedEffect
        }
        chromeSettling = true
        delay(AppMotion.Duration * 380L / 320L)
        chromeSettledForm = fullscreen
        chromeSettling = false
        if (!locked) controls = true
    }
    LaunchedEffect(hud) {
        if (hud != null) {
            delay(900)
            hud = null
        }
    }

    val overlayInsets = if (fullscreen) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0)
    val statusTop = if (fullscreen) overlayInsets.asPaddingValues().calculateTopPadding()
        else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val playerTitle = title

    Box(
        modifier
            .background(Color.Black)
            .testTag(if (fullscreen) "playerFullscreen" else "playerInline"),
    ) {
        // Keep the cover behind the Android subtitle views, including bitmap cues.
        if (started && session.audioOnly) {
            AudioVisualLayer(
                poster = session.mediaPoster.ifBlank { poster },
                lyric = if (session.subtitleOn) "" else session.currentLyric,
                nextLyric = if (session.subtitleOn) "" else session.nextLyric,
            )
        }
        AndroidView(factory = { session.host }, modifier = Modifier.fillMaxSize())

        GestureLayer(
            session = session,
            enabled = started && !locked && !pip,
            fullscreen = fullscreen,
            onToggleControls = { controls = !controls },
            onHud = { hud = it },
            onSeekPreview = { dragging = it.toFloat() },
            onSeekCommit = {
                session.seekTo(it)
                dragging = -1f
            },
            onToggleFullscreen = onToggleFullscreen,
        )

        // 锁定时手势层停用，单独接点按来开关解锁入口
        if (locked && !pip) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { lockUi = !lockUi }
                    },
            )
        }

        // 起播准备期间用封面盖住渲染层：换剧/切集时旧帧不会露出来。
        // 排在手势层之后：手势层即使停用也占着命中的最上层，封面的播放键会点不到
        val preparing = session.playState == MyVideoView.STATE_PREPARING
        if (!started || preparing) {
            PosterLayer(
                poster = session.mediaPoster.ifBlank { poster },
                resolving = resolving || preparing,
                canPlay = canPlay,
                onPlay = onPlay,
            )
        }

        val chrome = remember { androidx.compose.animation.core.MutableTransitionState(false) }
        chrome.targetState = controls && !locked && !pip && !chromeHidden
        if (!chromeSuppressed) hud?.let { GestureHudView(it) }

        if (started) {
            AnimatedVisibility(visibleState = chrome, enter = fadeIn(AppMotion.spec()), exit = fadeOut(if (chromeHidden) snap() else AppMotion.spec())) {
                if (fullscreen) {
                    FullscreenChrome(
                        session = session,
                        statusTop = statusTop,
                        navBottom = navBottom,
                        dragging = dragging,
                        onDrag = { dragging = it },
                        onSeekCommit = {
                            session.seekTo(it)
                            dragging = -1f
                        },
                        title = playerTitle,
                        meta = meta,
                        episodeName = episodeName,
                        onPrev = onPrev,
                        onNext = onNext,
                        hasPrev = hasPrev,
                        hasNext = hasNext,
                        onToggleFullscreen = onToggleFullscreen,
                        onLock = { locked = true; controls = false },
                        onPip = enterPip,
                        onOpen = onOpenSheet,
                        onDanmakuSearch = { onOpenSheet(PlayerSheet.DanmakuSearch) },
                        onScreenshot = { session.screenshot() },
                        onRotate = onToggleOrientation,
                    )
                } else {
                    InlineChrome(
                        session = session,
                        dragging = dragging,
                        onDrag = { dragging = it },
                        onSeekCommit = {
                            session.seekTo(it)
                            dragging = -1f
                        },
                        title = playerTitle,
                        onPrev = onPrev,
                        onNext = onNext,
                        hasPrev = hasPrev,
                        hasNext = hasNext,
                        onToggleFullscreen = onToggleFullscreen,
                        onPip = enterPip,
                        onOpen = onOpenSheet,
                    )
                }
            }

            if (!controls && !locked && !pip && !chromeHidden) {
                OsdCorners(session = session, safeInsets = overlayInsets)
            }
            if (!locked && !pip && !chromeHidden) {
                PlaybackParamsOsd(
                    session = session,
                    safeInsets = overlayInsets,
                    fullscreen = fullscreen,
                    modifier = Modifier.align(
                        when (PlaybackPrefs.paramsOsdPosition(
                            if (fullscreen) PlaybackPrefs.ParamsSurface.FULLSCREEN
                            else PlaybackPrefs.ParamsSurface.INLINE
                        )) {
                            PlaybackPrefs.ParamsOsdPosition.TOP_LEFT -> Alignment.TopStart
                            PlaybackPrefs.ParamsOsdPosition.TOP_RIGHT -> Alignment.TopEnd
                            PlaybackPrefs.ParamsOsdPosition.BOTTOM_LEFT -> Alignment.BottomStart
                            PlaybackPrefs.ParamsOsdPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                        }
                    ),
                )
            }
            if (showPlayerMiniProgress(session.bottomProgress, fullscreen, controls && !locked && !chromeHidden, pip, session.duration)) {
                PlayerMiniProgress(
                    progress = session.position.toFloat() / session.duration,
                    buffered = session.buffered / 100f,
                    fullscreen = fullscreen,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            // 解锁入口和锁键同步显隐，淡出而不是硬切
            val unlock = {
                locked = false
                controls = true
            }
            AnimatedVisibility(
                visible = locked && lockUi && !pip && !chromeSuppressed,
                enter = fadeIn(AppMotion.microSpec()),
                exit = fadeOut(AppMotion.microSpec()),
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                LockPill(navBottom = navBottom, onClick = unlock)
            }
        }

        // 长按控件的标题气泡
        PeekTooltipOverlay()

        AnimatedVisibility(
            visible = session.message.isNotBlank() && !pip && !chromeSuppressed,
            enter = fadeIn(AppMotion.microSpec()),
            exit = fadeOut(AppMotion.microSpec()),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Text(
                text = session.message,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .padding(top = statusTop + 48.dp)
                    .clip(RoundedCornerShape(AppRadius.Sm))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }

    // 弹层要压在全屏播放器之上；两段式关闭：先收动画（统一 320ms）再卸载，
    // 卸载前不创建空容器，避免空容器挡住控件点击
    var sheetMounted by remember { mutableStateOf(false) }
    var sheetVisible by remember { mutableStateOf(false) }
    // 退出动画期间继续渲染最后一个非空弹层
    var shownSheet by remember { mutableStateOf(PlayerSheet.None) }
    // 页面接管整块面板后，这里只剩倍速、音轨这类贴着播放器的小浮层
    val hostSheet = if (inlinePanels && sheet.isPagePanel()) PlayerSheet.None else sheet
    LaunchedEffect(hostSheet) {
        if (hostSheet != PlayerSheet.None) {
            shownSheet = hostSheet
            if (!sheetMounted) {
                // 先以不可见挂载、下一帧再置 visible，AnimatedVisibility 才会播出现动画；
                // 同帧 mounted+visible 时大面板瞬间出现、消失却有动画，与小菜单淡入不一致
                sheetMounted = true
                sheetVisible = false
                androidx.compose.runtime.withFrameNanos { }
            }
            sheetVisible = true
        } else if (sheetMounted) {
            sheetVisible = false
            kotlinx.coroutines.delay(com.github.tvbox.osc.mobile.ui.anim.AppMotion.Duration.toLong())
            sheetMounted = false
            shownSheet = PlayerSheet.None
        }
    }
    if (sheetMounted) {
        // 面板打开时系统返回键先关面板，不退出详情页（退出动画期间不拦截）
        if (hostSheet != PlayerSheet.None) {
            BackHandler { onOpenSheet(PlayerSheet.None) }
        }
        val sheetContent: @Composable () -> Unit = {
            // 播放器全部弹层恢复实底主题，不使用壁纸配色
            com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay {
            PlayerSheets(
                sheet = shownSheet,
                session = session,
                fullscreen = fullscreen,
                sources = sources,
                sourceIndex = sourceIndex,
                episodes = episodes,
                episodeIndex = episodeIndex,
                onSelectSource = onSelectSource,
                onSelectEpisode = onSelectEpisode,
                qualities = qualities,
                qualityIndex = qualityIndex,
                onSelectQuality = onSelectQuality,
                reversed = reversed,
                onToggleReversed = onToggleReversed,
                onToggleFullscreen = onToggleFullscreen,
                onToggleLock = { locked = !locked },
                onToggleOrientation = onToggleOrientation,
                onOpenSheet = onOpenSheet,
                onDismiss = { onOpenSheet(PlayerSheet.None) },
                showKey = showKey,
                visible = sheetVisible,
                sheetAnchorTop = sheetAnchorTop.takeUnless { fullscreen },
            )
            }
        }
        if (sheetAnchorTop != null && !fullscreen) {
            Dialog(
                onDismissRequest = { onOpenSheet(PlayerSheet.None) },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false,
                ),
            ) {
            ClearDialogDim()
                Box(Modifier.fillMaxSize().zIndex(3f)) { sheetContent() }
            }
        } else {
            Box(Modifier.fillMaxSize().zIndex(3f)) { sheetContent() }
        }
    }
}

// ---------------------------------------------------------------- 封面

@Composable
private fun PosterLayer(poster: String, resolving: Boolean, canPlay: Boolean, onPlay: () -> Unit) {
    val cover = if (PlaybackPrefs.playerBackground) poster else ""
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (cover.isNotBlank()) {
            coil3.compose.AsyncImage(
                model = com.github.tvbox.osc.mobile.ui.image.rememberPicModel(cover),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.25f),
                            1f to Color.Black.copy(alpha = 0.45f),
                        ),
                    ),
            )
        }
        if (resolving) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.2.dp,
                modifier = Modifier.align(Alignment.Center).size(24.dp),
            )
        } else {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(58.dp)
                    .clickableNoRipple(enabled = canPlay, onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.PlayArrow,
                    contentDescription = "播放",
                    tint = if (canPlay) Color.White else Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

@Composable
private fun AudioVisualLayer(
    poster: String,
    lyric: String,
    nextLyric: String,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF101318)),
    ) {
        if (poster.isNotBlank()) {
            AsyncImage(
                model = rememberPicModel(poster),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.72f },
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.24f),
                        0.55f to Color.Black.copy(alpha = 0.42f),
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
            )
        }
        if (lyric.isNotBlank() || nextLyric.isNotBlank()) {
            Crossfade(
                targetState = lyric to nextLyric,
                animationSpec = AppMotion.microSpec(),
                label = "ktvLyrics",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 20.dp, end = 20.dp, bottom = 48.dp)
                    .clip(RoundedCornerShape(AppRadius.Md))
                    .background(Color.Black.copy(alpha = 0.34f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) { (active, upcoming) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (active.isNotBlank()) {
                        Text(
                            text = active,
                            color = Color(0xFFFFE56B),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = TextStyle(shadow = textShadow()),
                        )
                    }
                    if (upcoming.isNotBlank()) {
                        Text(
                            text = upcoming,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.padding(top = 3.dp),
                            style = TextStyle(shadow = textShadow()),
                        )
                    }
                }
            }
        }
    }
}

internal fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

internal fun Modifier.clickableNoRipple(enabled: Boolean = true, onClick: () -> Unit): Modifier =
    this.clickable(
        enabled = enabled,
        indication = null,
        interactionSource = MutableInteractionSource(),
        onClick = onClick,
    )
