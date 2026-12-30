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
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.material.icons.rounded.SmartDisplay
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import xyz.doikki.videoplayer.player.VideoView

/** 播放器控件自动隐藏延迟：3 秒 */
private const val HIDE_DELAY = 3000L

private val IconShadow = Color(0x80000000)
private val ActiveIconTint = PlayerGlassSelected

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
    val started = session.playState != VideoView.STATE_IDLE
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
        if (session.playState != VideoView.STATE_PLAYING || autoFullscreenToken == session.playToken) return@LaunchedEffect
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
        val preparing = session.playState == VideoView.STATE_PREPARING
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

// ---------------------------------------------------------------- 非全屏

@Composable
private fun InlineChrome(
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
                    fontSize = 14.5.sp,
                    lineHeight = 18.sp,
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
                        PlaybackPrefs.ChromeButton.URL -> ShadowIcon(Icons.Rounded.Link, "播放地址", 32.dp, 18.dp) { onOpen(PlayerSheet.Url) }
                        PlaybackPrefs.ChromeButton.PARSE -> if (session.canReparse) {
                            ShadowIcon(Icons.AutoMirrored.Rounded.AltRoute, "解析线路", 32.dp, 18.dp) { onOpen(PlayerSheet.Parse) }
                        }
                        PlaybackPrefs.ChromeButton.ENGINE -> ShadowIcon(
                            icon = Icons.Rounded.SurroundSound,
                            label = "播放与解码",
                            size = 32.dp,
                            iconSize = 18.dp,
                        ) { onOpen(PlayerSheet.Engine) }
                        PlaybackPrefs.ChromeButton.VIDEO_TRACK -> ShadowIcon(Icons.Rounded.VideoSettings, "视轨", 32.dp, 18.dp) { onOpen(PlayerSheet.VideoTrack) }
                        PlaybackPrefs.ChromeButton.AUDIO_TRACK -> ShadowIcon(Icons.Rounded.Audiotrack, "音轨", 32.dp, 18.dp) { onOpen(PlayerSheet.Audio) }
                        PlaybackPrefs.ChromeButton.SUBTITLE -> ShadowIcon(Icons.Rounded.ClosedCaption, "字幕", 32.dp, 18.dp) { onOpen(PlayerSheet.Subtitle) }
                        PlaybackPrefs.ChromeButton.SETTINGS -> ShadowIcon(Icons.Rounded.Tune, "高级设置", 32.dp, 18.dp) { onOpen(PlayerSheet.Settings) }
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
                Text("画中画", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = TextStyle(shadow = textShadow()))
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
                        tint = if (session.videoDecode ==
                            xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.SOFTWARE
                        ) Color(0xFF9CCFFF) else Color.White,
                    ) { session.toggleVideoDecode() }
                    PlaybackPrefs.ChromeButton.PARAMS -> ShadowIcon(
                        icon = Icons.Rounded.Info,
                        label = "播放参数",
                        size = 36.dp,
                        iconSize = 18.dp,
                        tint = if (PlaybackPrefs.paramsOsdOn) Color(0xFF9CCFFF) else Color.White,
                    ) { PlaybackPrefs.paramsOsdOn = !PlaybackPrefs.paramsOsdOn }
                    PlaybackPrefs.ChromeButton.DANMAKU_SETTINGS ->
                        ShadowIcon(Icons.Rounded.Subtitles, "弹幕设置", 36.dp, 18.dp) { onOpen(PlayerSheet.DanmakuSettings) }
                    PlaybackPrefs.ChromeButton.DANMAKU_DELAY -> ShadowIcon(
                        icon = Icons.Rounded.AvTimer,
                        label = "弹幕时延",
                        size = 36.dp,
                        iconSize = 18.dp,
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
    (session.playState == VideoView.STATE_BUFFERING || session.playState == VideoView.STATE_PREPARING) &&
        (session.position > 0L || session.duration > 0L)

// ---------------------------------------------------------------- 全屏

/**
 * 选项按钮容器边距：设置里的「选项按钮边距」指可见边缘（文字/图标）到屏幕边的距离，
 * 容器还要扣掉行内 2dp 与文字内边距 6dp（图标模式扣行内 2dp 与图标居中内缩 10/11dp）。
 * 边距调到比内缩还小时容器为 0，可见边缘停在内缩处（文字 8dp / 图标 12~13dp）。
 */
private fun chromeOptionContainerPad(compact: Boolean): Dp =
    (PlaybackPrefs.chromeOptionMarginDp -
        if (PlaybackPrefs.chromeTextLabels) 8 else if (compact) 12 else 13)
        .coerceAtLeast(0).dp

@Composable
private fun FullscreenChrome(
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
    // 上下中心距离：旧固定排版顶部/底部选项文字中心距上/下边约 23dp，
    // 设置值与 23 的差就是顶栏整行下移、底栏整块上移的量（标题/电池/进度随行走，
    // 电池中心与选项中心的对齐关系不变）。默认 20 即上下各往边靠 3dp。
    val centerDelta = (PlaybackPrefs.chromeCenterDistanceDp - 23).dp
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
                    // 上下位置由中心距离平移整行（见 centerDelta）。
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
                        .offset(y = centerDelta),
                    // 有副行时整行顶对齐，右侧选项与标题第一行同一水平线，不再按两行块居中
                    verticalAlignment = if (metaLine.isNotBlank()) Alignment.Top else Alignment.CenterVertically,
                ) {
                    // 退出全屏只保留底栏右下「退出」（ChromeButton.FULLSCREEN），顶栏不再重复放
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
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
                    // 中心距离平移整块底栏（进度行随行走，与选项的相对位置不变）
                    .offset(y = -centerDelta)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.42f),
                        ),
                    )
                    .padding(
                        // 选项可见边缘距左/右=选项按钮边距（默认16，容器扣内缩见
                        // chromeOptionContainerPad）；下边距补到旧排版文字中心23dp，
                        // 再由 centerDelta 平移到设置中心距离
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
            DockIcon(Icons.Rounded.Link, "播放地址", compact) { onOpen(PlayerSheet.Url) }
        PlaybackPrefs.ChromeButton.PARSE -> if (session.canReparse) {
            DockIcon(Icons.AutoMirrored.Rounded.AltRoute, "解析线路", compact) { onOpen(PlayerSheet.Parse) }
        }
        PlaybackPrefs.ChromeButton.ENGINE ->
            DockIcon(Icons.Rounded.SurroundSound, "播放与解码", compact) { onOpen(PlayerSheet.Engine) }
        PlaybackPrefs.ChromeButton.DECODE -> DockIcon(
            icon = Icons.Rounded.Memory,
            label = "解码 ${session.videoDecodeLabel()}",
            compact = compact,
            active = session.videoDecode ==
                xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.SOFTWARE,
        ) { session.toggleVideoDecode() }
        PlaybackPrefs.ChromeButton.PARAMS -> DockIcon(
            icon = Icons.Rounded.Info,
            label = "播放参数",
            compact = compact,
            active = PlaybackPrefs.paramsOsdOn,
        ) { PlaybackPrefs.paramsOsdOn = !PlaybackPrefs.paramsOsdOn }
        PlaybackPrefs.ChromeButton.SETTINGS ->
            DockIcon(Icons.Rounded.Tune, "高级设置", compact) { onOpen(PlayerSheet.Settings) }
        PlaybackPrefs.ChromeButton.PIP ->
            DockIcon(Icons.Rounded.PictureInPicture, "画中画", compact, onClick = onPip)
        PlaybackPrefs.ChromeButton.DANMAKU_TOGGLE -> OverlayCircleDm(
            danmakuOn = session.danmakuOn,
            size = if (compact) 40.dp else 44.dp,
            iconSize = if (compact) 19.dp else 21.dp,
            onClick = { session.toggleDanmaku() },
        )
        PlaybackPrefs.ChromeButton.DANMAKU_SETTINGS ->
            DockIcon(Icons.Rounded.Subtitles, "弹幕设置", compact) { onOpen(PlayerSheet.DanmakuSettings) }
        PlaybackPrefs.ChromeButton.DANMAKU_DELAY -> if (session.hasDanmaku) {
            DockIcon(
                icon = Icons.Rounded.Timer,
                label = "弹幕时延 ${session.formatDanmakuOffset(session.danmakuOffsetMs)}",
                compact = compact,
                active = session.danmakuOffsetMs != 0L,
            ) { onOpen(PlayerSheet.DanmakuDelay) }
        }
        PlaybackPrefs.ChromeButton.DANMAKU_SEARCH ->
            DockIcon(Icons.Rounded.ManageSearch, "弹幕搜索", compact, onClick = onDanmakuSearch)
        PlaybackPrefs.ChromeButton.FULLSCREEN ->
            DockIcon(Icons.Rounded.CloseFullscreen, "退出全屏", compact) { onToggleFullscreen() }
        PlaybackPrefs.ChromeButton.EPISODES ->
            DockIcon(Icons.Rounded.FormatListBulleted, "选集", compact) { onOpen(PlayerSheet.Episodes) }
        PlaybackPrefs.ChromeButton.SKIP_INTRO -> DockIcon(
            icon = Icons.Rounded.NorthEast,
            label = if (session.skipIntro > 0) "清除片头" else "设为片头",
            compact = compact,
            active = session.skipIntro > 0,
        ) {
            if (session.skipIntro > 0) session.setSkip(0, session.skipOutro)
            else session.setSkip((session.position / 1000L).toInt(), session.skipOutro)
        }
        PlaybackPrefs.ChromeButton.SKIP_OUTRO -> DockIcon(
            icon = Icons.Rounded.SouthEast,
            label = if (session.skipOutro > 0) "清除片尾" else "设为片尾",
            compact = compact,
            active = session.skipOutro > 0,
        ) {
            if (session.skipOutro > 0) session.setSkip(session.skipIntro, 0)
            else session.setSkip(session.skipIntro, ((session.duration - session.position) / 1000L).toInt())
        }
        PlaybackPrefs.ChromeButton.SPEED -> DockIcon(
            icon = Icons.Rounded.Speed,
            label = "倍速 ${formatSpeedLabel(session.speed)}",
            compact = compact,
        ) { onOpen(PlayerSheet.Speed) }
        PlaybackPrefs.ChromeButton.SCALE -> DockIcon(
            icon = Icons.Rounded.AspectRatio,
            label = "画面 ${PlayerHelper.getScaleName(session.scale)}",
            compact = compact,
        ) { onOpen(PlayerSheet.Scale) }
        PlaybackPrefs.ChromeButton.LOCK ->
            DockIcon(Icons.Rounded.LockOpen, "锁定控件", compact, onClick = onLock)
        PlaybackPrefs.ChromeButton.SCREENSHOT ->
            DockIcon(Icons.Rounded.PhotoCamera, "截图", compact, onClick = onScreenshot)
        PlaybackPrefs.ChromeButton.ROTATE ->
            DockIcon(Icons.Rounded.ScreenRotation, "切换全屏方向", compact, onClick = onRotate)
        PlaybackPrefs.ChromeButton.SIDE_TRANSPORT -> {
            DockIcon(
                icon = if (hasPrev) Icons.Rounded.SkipPrevious else seekBackIcon(),
                label = if (hasPrev) "上一集" else "后退 ${PlaybackPrefs.seekStep} 秒",
                compact = compact,
            ) { if (hasPrev) onPrev() else session.skipBack() }
            DockIcon(
                icon = if (hasNext) Icons.Rounded.SkipNext else seekForwardIcon(),
                label = if (hasNext) "下一集" else "前进 ${PlaybackPrefs.seekStep} 秒",
                compact = compact,
            ) { if (hasNext) onNext() else session.skipForward() }
        }
        PlaybackPrefs.ChromeButton.HEADER_INFO ->
            HeaderInfoCluster(clock = clock, battery = battery)
        PlaybackPrefs.ChromeButton.SNAPSHOT ->
            DetailSnapshotCard(title = title, episode = episodeName, meta = meta)
        PlaybackPrefs.ChromeButton.VIDEO_TRACK ->
            DockIcon(Icons.Rounded.VideoSettings, "视轨", compact) { onOpen(PlayerSheet.VideoTrack) }
        PlaybackPrefs.ChromeButton.AUDIO_TRACK ->
            DockIcon(Icons.Rounded.Audiotrack, "音轨", compact) { onOpen(PlayerSheet.Audio) }
        PlaybackPrefs.ChromeButton.SUBTITLE ->
            DockIcon(Icons.Rounded.ClosedCaption, "字幕", compact) { onOpen(PlayerSheet.Subtitle) }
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
private fun LockPill(navBottom: Dp, onClick: () -> Unit, modifier: Modifier = Modifier) {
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
        Text("已锁定", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, style = TextStyle(shadow = textShadow()))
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
            Text(PlaybackPrefs.chromeShortLabel(label), color = tint, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = TextStyle(shadow = textShadow()))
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
                fontSize = 13.sp,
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
private fun DockIcon(
    icon: ImageVector,
    label: String,
    compact: Boolean,
    active: Boolean = false,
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
                fontSize = 13.sp,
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

/** 底部左侧影片快照卡 */
@Composable
private fun DetailSnapshotCard(title: String, episode: String, meta: String) {    Row(
        Modifier
            .widthIn(max = 300.dp)
            .height(50.dp)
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
                fontSize = 12.4.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.15).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    color = Color(0xADFFFFFF),
                    fontSize = 9.8.sp,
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
 * （五区顺序/显隐、文字按钮开关、播放参数位置/字号/总开关、五项边距），
 * 拖滑杆时与全屏界面读同一份 PlaybackPrefs 同步移动，不会与实际排版漂移。
 * 预览框按真实 dp 摆：选项文字中心距框上/下边 = 上下中心距离，
 * 标题/选项/电池/参数的可见边缘距框边 = 各自边距设置。
 */
@Composable
internal fun ChromeMarginPreview() {
    val center = PlaybackPrefs.chromeCenterDistanceDp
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
        // 播放参数：真实位置角/字号/边距，锚点随中心距离同步（上角贴标题副行下、
        // 下角避开进度行），总开关关着时淡显，方便关着也能调边距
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
                    top = (center + 34).dp,
                    bottom = (center + 38).dp,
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
        // 顶栏：与全屏同构（标题+副行 / 右上区 / 电池簇）。全屏顶栏上边距 13dp
        // 再按中心距离相对旧基准 23dp 平移，净 offset = 中心距离 - 10dp；
        // 标题第一行与选项文字中心距框顶 = 中心距离，最小 12dp 时标题顶留 2dp 不被框裁。
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .offset(y = (center - 10).dp)
                .padding(
                    start = PlaybackPrefs.chromeTitleMarginDp.dp,
                    end = if (headerInfoAtTop) PlaybackPrefs.chromeBatteryMarginDp.dp else optionPad,
                ),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text(
                    text = "标题示例",
                    color = Color.White,
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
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
                        DockIcon(chromePreviewIcon(button), button.label, compact = true) {}
                    }
            }
            if (headerInfoAtTop) {
                Spacer(Modifier.width(10.dp))
                // 电池中心对齐选项文字中心、时间左对齐，与全屏同一偏移
                HeaderInfoCluster(clock = clock, battery = battery, modifier = Modifier.offset(y = 3.dp))
            }
        }
        // 底栏：进度行 + 左下/右下区，整块按中心距离平移，
        // 选项行高 40dp 贴框底时中心 20dp，offset 后中心距框底 = 中心距离
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .offset(y = (-(center - 20)).dp)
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
                            DockIcon(chromePreviewIcon(button), button.label, compact = true) {}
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
                            DockIcon(chromePreviewIcon(button), button.label, compact = true) {}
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

/**
 * 紧凑时钟电量簇（像紫映右上角）：电池框内含电量数字、时间在电池下方。
 * 不单独占一行，高度约 26dp 塞进标题行。网速在播放参数里单独显示，簇里不再重复。
 */
@Composable
private fun HeaderInfoCluster(clock: String, battery: Int, modifier: Modifier = Modifier) {
    // 时间与电池左侧对齐；电池右缘距屏幕边由头部容器右边距（电池右边距设置）决定，簇自身不再加边距
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier,
    ) {
        BatteryIndicator(level = battery)
        Text(
            text = clock,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 1.dp),
            style = TextStyle(shadow = textShadow()),
        )
    }
}

/** 自绘电池：电量数字在框内（不带百分号），填充为半透明电量条，低电量变红。框圆角固定 4dp：小尺寸图标不走圆角阶梯，8dp 会把 13.5dp 高的框两端变成半圆 */
@Composable
private fun BatteryIndicator(level: Int) {
    val isLow = level in 1..19
    val color = if (isLow) Color(0xFFFF453A) else Color.White
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 24.dp, height = 13.5.dp)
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
                fontSize = 9.sp,
                lineHeight = 10.5.sp,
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
private fun TimeLabel(text: String, compact: Boolean) {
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

/**
 * 分辨率显示：原样给出「宽×高」像素（如 1920×1080）；未知时显示「未知」。
 * 控件上用它替代画质分级，让用户看到真实像素。
 */
internal fun resolutionLabel(videoSizeText: String): String =
    videoSizeText.trim().ifBlank { "未知" }.replace('x', '×').replace('X', '×')

// ---------------------------------------------------------------- 进度条

/**
 * 进度条：全屏/非全屏两套轨道参数，片头片尾区间画蓝色渐变带和边界线。
 */
@Composable
private fun ProSlider(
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

// ---------------------------------------------------------------- 手势

@Composable
private fun GestureLayer(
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
private fun GestureHudView(hud: GestureHud) {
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
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(AppRadius.Md))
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

// ---------------------------------------------------------------- 屏显

/**
 * 播放参数 OSD（紫映式）：纯文字，逐行开关与显示位置（四角）在设置 → 播放设置 → 播放参数，
 * 播放界面底部「参数」按钮开关总开关。锚定所选角落固定不随菜单栏显隐移动，
 * 无背景遮罩，靠文字阴影保证亮画面下可读。
 */
@Composable
private fun PlaybackParamsOsd(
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
    // 锚点随上下中心距离同步平移（旧排版中心 23dp 时上角 57 / 下角 92+补高）：
    // 中心往边靠，顶栏上移、参数跟着上移不留空；底栏下移、参数跟着下移不压底栏。
    val centerDelta = if (fullscreen) PlaybackPrefs.chromeCenterDistanceDp - 23 else 0
    val topAnchor = if (fullscreen) 57 + centerDelta else 47
    val compactOsd = config.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT ||
        config.screenWidthDp < 840
    val bottomAnchor = if (fullscreen) {
        92 + centerDelta + if (PlaybackPrefs.chromeTextLabels) {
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
    // 上角紧贴标题副行下方（间距约 3dp），随中心距离与标题同步平移；详情标题块底 44dp，锚点 47dp。
    // 左/右缘全屏走播放参数边距设置（默认 16，不让横屏左侧挖孔），详情 12dp。
    // 下角避开底栏与进度条：锚点随中心距离与底栏同步平移；详情底行 36dp，锚点距底 42dp。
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
private fun OsdCorners(session: PlayerSession, safeInsets: WindowInsets) {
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
    return if (level < 0) 0 else level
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
