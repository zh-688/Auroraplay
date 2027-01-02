package com.github.tvbox.osc.mobile.ui.detail

import com.github.tvbox.osc.mobile.ui.anim.pressCombinedClickable


import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.ClearDialogDim

import com.github.tvbox.osc.mobile.ui.AppToast

import com.github.tvbox.osc.mobile.ui.theme.detailTitleFontSize
import com.github.tvbox.osc.mobile.ui.theme.detailTitleLineHeight

import com.github.tvbox.osc.mobile.ui.player.rememberFullscreenRotation

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.zIndex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.StateFlow
import androidx.core.view.WindowCompat
import com.github.tvbox.osc.mobile.ui.player.DmOffIcon
import com.github.tvbox.osc.mobile.ui.player.DmOnIcon
import com.github.tvbox.osc.mobile.ui.player.PlayerHost
import com.github.tvbox.osc.mobile.ui.player.PlayerSheet
import com.github.tvbox.osc.mobile.ui.player.PlayerSheets
import com.github.tvbox.osc.mobile.ui.player.PlayerSession
import com.github.tvbox.osc.mobile.ui.player.EpisodeNameOverlay
import com.github.tvbox.osc.mobile.ui.player.LocalPlayerPanelInline
import com.github.tvbox.osc.mobile.ui.player.isPagePanel
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.Dp
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import com.github.tvbox.osc.mobile.ui.player.EpisodesPerPage
import com.github.tvbox.osc.mobile.ui.player.episodeRangeLabel
import com.github.tvbox.osc.mobile.ui.player.rememberEpisodePanelPaging
import com.github.tvbox.osc.mobile.ui.player.rememberSelectionRowState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.material.icons.rounded.ManageSearch
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.tvbox.osc.mobile.data.DetailInfo
import com.github.tvbox.osc.mobile.data.DetailUiState
import com.github.tvbox.osc.mobile.data.PlayRequest
import com.github.tvbox.osc.mobile.data.Episode
import com.github.tvbox.osc.mobile.data.EpisodeDisplayMode
import com.github.tvbox.osc.mobile.data.episodeLabel
import com.github.tvbox.osc.mobile.data.LoadPhase
import com.github.tvbox.osc.mobile.data.PlaySource
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel
import com.github.tvbox.osc.mobile.ui.image.rememberBackdropLightIcons
import com.github.tvbox.osc.mobile.ui.theme.SystemBarIconClaim
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText
import com.github.tvbox.osc.mobile.ui.wallpaper.secondaryTextColor
import com.github.tvbox.osc.mobile.ui.theme.isDarkTone
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.FlowRow
import com.github.tvbox.osc.mobile.ui.wallpaper.LocalWallpaperBaseScheme
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperBackground
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBorder
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush

/** 沉浸内容区配色：容器全透明贴海报，chips 只有微玻璃 */
private val ImmersiveColorScheme = androidx.compose.material3.darkColorScheme(
    background = Color.Transparent,
    surface = Color.Transparent,
    surfaceContainer = Color.Black.copy(alpha = 0.30f),
    surfaceContainerHighest = Color.Black.copy(alpha = 0.36f),
    surfaceContainerLow = Color.Black.copy(alpha = 0.24f),
    onSurface = Color.White,
    onSurfaceVariant = Color.White.copy(alpha = 0.72f),
    outline = Color.White.copy(alpha = 0.45f),
    outlineVariant = Color.White.copy(alpha = 0.16f),
    primaryContainer = Color.Black.copy(alpha = 0.36f),
    onPrimaryContainer = Color.White,
    primary = Color.White.copy(alpha = 0.92f),
)

/** 播放器下方那块区域的两种状态：页签内容 / 平级面板 */
private sealed interface DetailInlineSlot {
    data object Page : DetailInlineSlot
    data class Panel(val sheet: PlayerSheet) : DetailInlineSlot
    data object Intro : DetailInlineSlot
}

/** 平级面板的进出场：播放器面板整块从播放器下缘下滑落位、收回时上滑回下缘，
 * clipToBounds 把滑出槽位的那截裁掉，不压页签行/播放器；
 * 简介纯淡入淡出（滑动被否），不位移也就不会挤压壁纸取景 */
@Composable
private fun InlineDetailSlot(visible: Boolean, fade: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        // 详情内面板归弹窗/底弹层类：弹窗动画关时直接出现/消失
        enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None
            else if (fade) AppMotion.introFadeEnter() else AppMotion.inlineEnter(),
        exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None
            else if (fade) AppMotion.introFadeExit() else AppMotion.inlineExit(),
        modifier = Modifier.clipToBounds(),
    ) {
        content()
    }
}

/** 详情页：播放框和简介页签行固定，简介内容滚动 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    state: DetailUiState,
    showKey: String,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onSelectSource: (Int) -> Unit,
    onSelectQuality: (Int) -> Unit = {},
    onSelectEpisode: (Int) -> Unit,
    onPlay: (Int) -> Unit,
    onRefreshLive: (PlayRequest) -> Boolean = { false },
    /** 只预置画面不自动播（图文正文视频首帧） */
    onPrimeEpisode: (Int) -> Unit = {},
    onToggleReversed: () -> Unit,
    onToggleEpisodeLayout: () -> Unit,
    onToggleSummary: () -> Unit,
    onOpenVodLink: (VodLinkSpan) -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    /** 刷新详情：绕过缓存重新请求详情 */
    onRefreshDetail: () -> Unit = {},
    /** 刷新播放地址：只重新解析当前集播放地址，不拿详情 */
    onRefreshPlay: () -> Unit = {},
    /** 播放控制直接收集源状态，后台不依赖页面的生命周期收集与重组。 */
    playbackState: StateFlow<DetailUiState>? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    // 用户壁纸：有壁纸时海报沉浸背景让位
    val wallpaper by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state.collectAsStateWithLifecycle()
    val wallpaperActive = wallpaper.isActive
    // 「壁纸背景 → 沉浸式详情」开关用详情页封面当氛围背景，整页切玻璃深色风格
    val ambientUrls = if (com.github.tvbox.osc.mobile.ui.detail.DetailBackgroundPrefs.immersive) {
        listOfNotNull((state.effectiveInfo ?: state.info)?.pic?.takeIf { it.isNotBlank() })
    } else {
        emptyList()
    }
    val immersive = ambientUrls.isNotEmpty() && !wallpaperActive
    // 背景 12s 轮换，图标按当前这张取色
    var ambientIndex by remember(ambientUrls) { mutableIntStateOf(0) }
    LaunchedEffect(ambientUrls) {
        if (ambientUrls.size <= 1) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(12_000L)
            ambientIndex = (ambientIndex + 1) % ambientUrls.size
        }
    }
    val ambientUrl = ambientUrls.getOrElse(ambientIndex) { ambientUrls.firstOrNull().orEmpty() }
    // 状态栏那一条占背景图高度的比例：图标只叠在背景顶部这一带
    val screenConfig = LocalConfiguration.current
    val statusBandFraction = with(LocalDensity.current) {
        WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding().toPx() /
            screenConfig.screenHeightDp.dp.toPx().coerceAtLeast(1f)
    }
    // 导航栏图标跟随背景：壁纸=文字模式，沉浸=按顶部亮度取深浅，普通=主题基调。
    // 状态栏图标不在这里声明：详情页状态栏全黑由根层按目标路由驱动（见 MobileRoot），
    // 页面退出动画期间本页仍在组合里，在这里声明会让图标延迟到动画结束才恢复。
    val ambientLightIcons = rememberBackdropLightIcons(
        url = ambientUrl.takeIf { immersive },
        topFraction = statusBandFraction,
        screenAspect = screenConfig.screenWidthDp.toFloat() / screenConfig.screenHeightDp.coerceAtLeast(1),
        fallback = true,
        resetKey = ambientUrls,
    )
    SystemBarIconClaim(
        lightStatusIcons = null,
        lightNavigationIcons = when {
            wallpaperActive -> wallpaper.useLightText
            immersive -> ambientLightIcons
            else -> scheme.background.isDarkTone()
        },
    )
    val tabs = remember { listOf("简介") }
    var posterOpen by remember { mutableStateOf(false) }
    var fullscreen by remember { mutableStateOf(false) }
    // 画中画：进出由播放器回调，pip 中整页只留视频
    var pip by remember { mutableStateOf(false) }
    // 窗口形状提前读：全屏切换入口（图文/普通两条路径）都要用
    val layout = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout()
    // 退出保持期：竖屏详情进的横屏全屏，退出时先不缩回详情布局——旧路径点退出
    // 播放器先在横屏里瞬间缩小、分栏详情露出来，然后才转屏回竖、再重排一次，
    // 两次跳变就是不顺的来源。保持期内播放器仍铺满窗口、全屏控件与隐藏系统栏
    // 不变，明确请求竖屏让系统转屏动画带着整幅画面转；转到竖屏才落回详情
    // 布局。紫映退出靠独立窗口+系统动画天然如此，
    // 单窗口要自己保持这一段。横屏详情/平板进的全屏退出不转屏，不走保持期。
    var exitHold by remember { mutableStateOf(false) }
    // 退出转屏的起步开关：保持期先藏控件、等两帧画完才置 true 请求竖屏。
    // 旧思路只治落回小窗那一帧，但保持期里全屏控件一直画着，系统转屏动画
    // 带着整个窗口表面缩放旋转，按钮就在动画里随画面缩小——藏匿时序再准
    // 也治不了已经画进转屏画面的按钮。紫映退出时 hideControl 与缩布局同
    // 一调用完成，转屏画面里根本没有全屏按钮。拾光对应做法：点退出先
    // snap 藏掉全部控件（chromeSuppressed），等两帧确认藏匿帧已呈现，
    // 再请求方向，转屏画面只剩纯视频。
    var exitRotate by remember { mutableStateOf(false) }
    var enteredFromPortrait by remember { mutableStateOf(true) }
    fun setFullscreen(value: Boolean) {
        // 保持期转屏中忽略切换，等落回详情再响应
        if (exitHold) return
        if (value) {
            enteredFromPortrait = layout.portrait
            exitHold = false
        } else if (fullscreen && layout.landscape && enteredFromPortrait && !pip) {
            exitHold = true
        }
        fullscreen = value
    }
    // 转到竖屏即结束保持期；超时兜底（旋转锁定/系统不转时不能一直铺满）
    LaunchedEffect(exitHold, layout.portrait, pip) {
        if (exitHold && (layout.portrait || pip)) exitHold = false
    }
    LaunchedEffect(exitHold) {
        if (exitHold) {
            // 等藏匿帧真正呈现两帧，再放行方向请求（见 exitRotate 说明）。
            // 状态栏等滑入动画站稳再转屏的实验已回退：实测状态栏先冒出
            // 又消失、转屏还迟到，比落回时闪出更差，恢复 08abe43 行为。
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            exitRotate = true
            kotlinx.coroutines.delay(900)
            exitHold = false
        } else {
            exitRotate = false
        }
    }
    // 保持期的渲染判定必须同步：转回竖屏的第一帧若仍按 exitHold 渲染，
    // 全屏控件会被挤进竖屏窗口闪一下，下一帧 LaunchedEffect 清掉保持期才
    // 缩回小窗——她看到的「全屏按钮先出现在小窗里然后再显示」就是这一帧。
    // 方向已竖/进 PiP 时本帧就按落回详情渲染，状态清理由上面的 effect 随后做。
    val holdActive = exitHold && !layout.portrait && !pip
    // 播放器弹层：提升到这里，详情页 bar 的弹幕搜索按钮也能打开
    var playerSheet by remember { mutableStateOf(PlayerSheet.None) }

    val session = remember(context) { PlayerSession(context) }
    val currentState by rememberUpdatedState(state)
    val currentOnPlay by rememberUpdatedState(onPlay)
    val currentOnRefreshLive by rememberUpdatedState(onRefreshLive)
    fun latestPlaybackState() = playbackState?.value ?: currentState
    fun playEpisode(index: Int) {
        val latest = latestPlaybackState()
        currentOnPlay(index)
    }
    fun playAdjacentEpisode(offset: Int) {
        val latest = latestPlaybackState()
        val episodes = latest.visibleEpisodes
        val at = episodes.indexOfFirst { it.first == latest.episodeIndex }
        if (at >= 0) {
            val next = episodes.getOrNull(at + offset)
            if (next != null) {
                currentOnPlay(next.first)
            } else if (offset > 0 && session.repeat == com.github.tvbox.osc.mobile.ui.player.RepeatMode.Loop && episodes.size > 1) {
                val loopFirst = episodes.first().first
                currentOnPlay(loopFirst)
            }
        }
    }
    // 该协程随页面释放，但不会在 Activity STOP 时暂停；切集和播完续集均走这里。
    // 切换剧集先停止旧播放，再处理新请求，避免两个独立 effect 互相覆盖。
    LaunchedEffect(session, showKey, playbackState) {
        session.stopForSwitch()
        var lastRequest: com.github.tvbox.osc.mobile.data.PlayRequest? = null
        val states = playbackState ?: snapshotFlow { currentState }
        states.collect { latest ->
            session.updateEpisodeTitle(latest.currentEpisode?.name.orEmpty())
            val request = latest.inlinePlay
            if (request != lastRequest) {
                lastRequest = request
                if (request != null) {
                    session.play(request)
                }
            }
            session.onLiveResolutionState(latest.resolving, request)
        }
    }
    DisposableEffect(session) {
        onDispose {
            session.release()
        }
    }
    SideEffect {
        session.onRefreshLive = { active -> currentOnRefreshLive(active) }
        session.onCompleted = {
            // 手动切集正在解析时，旧流刚好播完不能再多跳一集。
            if (!latestPlaybackState().resolving) playAdjacentEpisode(1)
        }
    }

    val rotateFullscreen = rememberFullscreenRotation(fullscreen, session.videoAspect, exiting = exitHold, exitRotate = exitRotate)

    // 返回键由详情页自己收口：全屏先退全屏，再按一次才关详情（否则会被外层直接关页）
    // 退出保持期（转屏中）吞掉返回，等落回详情再响应，免得转一半关页
    BackHandler(enabled = true) {
        if (exitHold) Unit else if (fullscreen) setFullscreen(false) else onBack()
    }

    LaunchedEffect(state.message) {
        if (state.message.isNotBlank()) {
            AppToast.show(context, state.message)
        }
    }

    // 状态栏高度：视频从状态栏下方开始。用 IgnoringVisibility 取恒定高度：
    // 普通 statusBars inset 随系统栏显隐走 insets 动画（全屏 0 → 落回详情
    // 涨回状态栏高），占位 Spacer 和播放器 offsetY 跟着长高，小窗下方
    // 整块内容被推着向下滑动。恒定占位后落回时布局锚定不动，状态栏
    // 只在预留的黑条里淡入。全屏时内容在播放器下层，占位不露。
    val statusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()

    // 结构化图文详情：整页换成标题+内容块，不铺播放器
    val article = state.effectiveInfo?.article?.takeIf { it.isNotEmpty }
    var articleImage by remember { mutableStateOf<Pair<String, String>?>(null) }
    // 图文里选中的视频块：那块原地播（全程只有一个播放器实例，浮层按块的位置摆过去）
    var articleVideoKey by remember { mutableStateOf<String?>(null) }
    val articleVideoRects = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }

    fun playArticleVideo(block: com.github.tvbox.osc.mobile.data.DetailArticleBlock, autoplay: Boolean = true): Boolean {
        val target = block.mediaUrl
        if (target.isBlank()) return false
        fun findIndex(requireSource: Boolean): Int {
            state.sources.forEachIndexed { index, source ->
                if (requireSource && block.source.isNotEmpty() && source.flag != block.source) return@forEachIndexed
                if (source.episodes.any { it.url == target }) return index
            }
            return -1
        }
        val sourceIndex = findIndex(requireSource = true).takeIf { it >= 0 } ?: findIndex(requireSource = false)
        val episodeIndex = state.sources.getOrNull(sourceIndex)
            ?.episodes?.indexOfFirst { it.url == target } ?: -1
        if (sourceIndex < 0 || episodeIndex < 0) {
            // 源里没有这条集就按块自带的地址和请求头直接播
            if (block.headers.isEmpty() && target.isEmpty()) {
                if (autoplay) AppToast.show(context, "正文视频暂不可播放")
                return false
            }
            session.play(
                com.github.tvbox.osc.mobile.data.PlayRequest(
                    historyApi = state.info?.historyApi.orEmpty(),
                    title = block.title.ifBlank { state.info?.name.orEmpty() },
                    url = target,
                    headers = block.headers,
                    autoplay = autoplay,
                ),
            )
            articleVideoKey = com.github.tvbox.osc.mobile.ui.detail.articleVideoKey(block)
            return true
        }
        onSelectSource(sourceIndex)
        if (autoplay) onPlay(episodeIndex) else onPrimeEpisode(episodeIndex)
        articleVideoKey = com.github.tvbox.osc.mobile.ui.detail.articleVideoKey(block)
        return true
    }

    // 进图文页先把第一块正文视频预置成暂停画面（autoplay:false）
    LaunchedEffect(article) {
        if (article == null || articleVideoKey != null) return@LaunchedEffect
        val first = article.blocks.firstOrNull { it.type == "video" && it.mediaUrl.isNotBlank() } ?: return@LaunchedEffect
        playArticleVideo(first, autoplay = false)
    }


    if (article != null && !pip) {
        Box(Modifier.fillMaxSize().background(scheme.background)) {
            ArticleDetailPage(
                article = article,
                title = state.info?.name.orEmpty(),
                onBack = onBack,
                onOpenImage = { url, alt -> articleImage = url to alt },
                onPlayVideo = { playArticleVideo(it) },
                onOpenLink = onOpenVodLink,
                activeVideoKey = articleVideoKey.takeIf { !fullscreen && !holdActive },
                onVideoBounds = { key, rect -> articleVideoRects[key] = rect },
            )
        }
        // 全文只存在这一个播放器实例：全屏时铺满，否则浮在选中块的位置上（换块只挪位置不重挂）
        val rect = articleVideoKey?.let { articleVideoRects[it] }
        val playerVisible = fullscreen || holdActive || (articleVideoKey != null && rect != null)
        if (playerVisible) {
            val playerModifier = if (fullscreen || holdActive || rect == null) {
                Modifier.fillMaxSize().zIndex(3f)
            } else {
                val density = androidx.compose.ui.platform.LocalDensity.current
                with(density) {
                    Modifier
                        .offset { androidx.compose.ui.unit.IntOffset(rect.left.toInt(), rect.top.toInt()) }
                        .size(rect.width.toDp(), rect.height.toDp())
                        .zIndex(3f)
                }
            }
            PlayerHost(
                session = session,
                fullscreen = fullscreen || holdActive,
                chromeSuppressed = holdActive,
                poster = state.info?.pic.orEmpty(),
                resolving = state.resolving,
                canPlay = state.currentSource?.episodes.orEmpty().isNotEmpty(),
                sources = state.sources,
                sourceIndex = state.sourceIndex,
                episodes = state.visibleEpisodes,
                episodeIndex = state.episodeIndex,
                episodeName = state.currentEpisode?.name.orEmpty(),
                title = state.info?.name.orEmpty(),
                meta = "",
                hasPrev = false,
                hasNext = false,
                onPlay = { onPlay(state.episodeIndex.coerceAtLeast(0)) },
                onPrev = {},
                onNext = {},
                onToggleFullscreen = { setFullscreen(!fullscreen) },
                onToggleOrientation = rotateFullscreen,
                onSelectSource = onSelectSource,
                onSelectEpisode = { index -> onPlay(index) },
                qualities = state.qualities,
                qualityIndex = state.qualityIndex,
                onSelectQuality = onSelectQuality,
                reversed = state.reversed,
                onToggleReversed = onToggleReversed,
                onPipChanged = { pip = it },
                sheet = playerSheet,
                onOpenSheet = { playerSheet = it },
                showKey = showKey,
                modifier = playerModifier,
            )
        }
        articleImage?.let { (url, alt) ->
            ArticleImageViewer(url = url, alt = alt, onDismiss = { articleImage = null })
        }
        return
    }

    // 横屏（平板/折叠屏横放、手机横放未全屏）：左边播放器 + 正在播信息，右边页签内容
    val split = layout.split
    val startInset = com.github.tvbox.osc.mobile.ui.adaptive.safeStartInset()
    val endInset = com.github.tvbox.osc.mobile.ui.adaptive.safeEndInset()
    val usableWidth = layout.widthDp.dp - startInset - endInset
    // 播放器宽：最多占 58%，且 16:9 的高度放得进状态栏以下
    val playerWidth = if (split) {
        minOf(usableWidth * 0.58f, (layout.heightDp.dp - statusTop) * 16f / 9f).coerceAtLeast(240.dp)
    } else {
        0.dp
    }

    // 竖屏详情页：播放器下方那块区域在「页签 + 内容」和「面板」之间二选一
    val inlineHost = !fullscreen && !holdActive && !pip && !split && layout.portrait
    val inlineSlot = when {
        !inlineHost -> DetailInlineSlot.Page
        playerSheet.isPagePanel() -> DetailInlineSlot.Panel(playerSheet)
        state.summaryExpanded -> DetailInlineSlot.Intro
        else -> DetailInlineSlot.Page
    }
    // 收起动画期间继续渲染最后一块面板
    var shownInlineSlot by remember { mutableStateOf<DetailInlineSlot>(DetailInlineSlot.Page) }
    if (inlineSlot != DetailInlineSlot.Page) shownInlineSlot = inlineSlot
    // 系统返回键先关面板，不退出详情页
    BackHandler(enabled = inlineSlot != DetailInlineSlot.Page) {
        if (inlineSlot is DetailInlineSlot.Panel) playerSheet = PlayerSheet.None else onToggleSummary()
    }

    // BoxWithConstraints 而非 Box：全屏目标尺寸要读约束的精确宽高（见下方 playerTargetW），
    // screenWidthDp 是整数截断，换算回像素比窗口窄几像素，右缘会露出浅色详情页一条白线
    BoxWithConstraints(Modifier.fillMaxSize().background(if (immersive) Color(0xFF0D1014) else scheme.background)) {
        // 沉浸背景：开关模式用封面
        // 剧照 0.28 清晰层 + 0.74 模糊放大层 + 黑色遮罩组，12s 轮换、1800ms 淡入淡出
        if (immersive) {
            AmbientBackground(url = ambientUrl)
        }
        if (!pip) {
            Row(Modifier.fillMaxSize().padding(start = startInset, end = endInset)) {
            if (split) {
                // 左栏：播放器占位 + 正在播（播放器本体叠在占位上，切全屏不重建画面）
                Column(Modifier.width(playerWidth).fillMaxHeight()) {
                    Spacer(Modifier.fillMaxWidth().height(statusTop))
                    Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    LandscapeNowPlaying(state = state, immersive = immersive, playing = { session.playing }, modifier = Modifier.weight(1f))
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight()) {
                // 状态栏留白 + 播放器占位（16:9）；分栏时播放器在左栏，这里只留状态栏
                Spacer(Modifier.fillMaxWidth().height(statusTop))
                if (!split) Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                // 面板和页签内容是同一块区域的两种状态，面板压在页签上而不是浮在详情页上
                Box(Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                DetailTabRow(
                    tabs = tabs,
                    immersive = immersive,
                    selected = 0,
                    onSelect = {},
                    danmakuOn = session.danmakuOn,
                    onToggleDanmaku = { session.toggleDanmaku() },
                    onDanmakuSearch = { playerSheet = PlayerSheet.DanmakuSearch },
                    isFavorite = isFavorite,
                    onToggleFavorite = onToggleFavorite,
                    detailLoading = state.detailLoading,
                    resolving = state.resolving,
                    onRefreshDetail = onRefreshDetail,
                    onRefreshPlay = onRefreshPlay,
                )

            androidx.compose.material3.MaterialTheme(
                colorScheme = if (immersive) ImmersiveColorScheme else scheme,
                shapes = androidx.compose.material3.MaterialTheme.shapes,
            ) {
                // 可读文字主题：正文使用白色 94% 不透明度
                // 裸 Text/Icon 读 LocalContentColor（默认黑）而不是 colorScheme，
                // 沉浸时不补这层，没显式给色的文字在海报背景上就是黑的
                CompositionLocalProvider(
                    LocalContentColor provides
                        if (immersive) Color.White.copy(alpha = 0.94f) else LocalContentColor.current,
                ) {
                Box(Modifier.weight(1f)) {
                    when (state.phase) {
                    // 加载期不整片空白：已知海报/标题先渲染简介卡，下方加载指示，
                    // 完整数据到了切 IntroTab 原地填充（请求偶发慢几秒也不像卡死）。
                    LoadPhase.Loading -> Column(Modifier.fillMaxSize()) {
                        state.info?.let { info ->
                            IntroCard(
                                info = info,
                                ambientActive = immersive,
                                loading = true,
                                onToggle = {},
                                onShowPoster = { posterOpen = true },
                                modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
                            )
                        }
                        Box(
                            Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(12.dp))
                                Text("加载中", color = scheme.onSurfaceVariant)
                            }
                        }
                    }

                    LoadPhase.Error -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        com.github.tvbox.osc.mobile.ui.EmptyState(
                            icon = Icons.Rounded.ErrorOutline,
                            title = "加载失败",
                            message = state.message.ifBlank { null },
                            error = true,
                            primaryActionLabel = "重试",
                            onPrimaryAction = onRetry,
                        )
                    }

                    else -> Box(
                        Modifier
                            .fillMaxSize()
                            .clipToBounds(),
                    ) {
                        IntroTab(
                            state = state,
                            immersive = immersive,
                            playing = { session.playing },
                            onSelectSource = onSelectSource,
                            onSelectQuality = onSelectQuality,
                            onSelectEpisode = onSelectEpisode,
                            onPlay = ::playEpisode,
                            onToggleReversed = onToggleReversed,
                            onToggleEpisodeLayout = onToggleEpisodeLayout,
                            onToggleSummary = onToggleSummary,
                            onShowPoster = { posterOpen = true },
                            onOpenLink = onOpenVodLink,
                        )
                    }
                }
                }
            }
            } // MaterialTheme
                }
                if (inlineHost) {
                    InlineDetailSlot(visible = inlineSlot != DetailInlineSlot.Page, fade = shownInlineSlot is DetailInlineSlot.Intro) {
                        Box(Modifier.fillMaxSize()) {
                        // 内嵌面板不覆写实底：透根层壁纸，文字走壁纸配色；无壁纸回主题色
                        CompositionLocalProvider(LocalPlayerPanelInline provides true) {
                            // 面板↔简介互换淡入淡出；从页签进出走 InlineDetailSlot
                            // 的整块动画，这里不再叠一层淡入（双层 alpha 壁纸会先变淡）
                            AnimatedContent(
                                targetState = shownInlineSlot,
                                transitionSpec = {
                                    if (AppMotion.dialogOff ||
                                        initialState is DetailInlineSlot.Page ||
                                        targetState is DetailInlineSlot.Page
                                    ) {
                                        androidx.compose.animation.ContentTransform(
                                            androidx.compose.animation.EnterTransition.None,
                                            androidx.compose.animation.ExitTransition.None,
                                        )
                                    } else {
                                        AppMotion.softFade()
                                    }
                                },
                                label = "inlineSlotSwap",
                                modifier = Modifier.fillMaxSize(),
                            ) { shown ->
                            when (shown) {
                                is DetailInlineSlot.Panel -> PlayerSheets(
                                    sheet = shown.sheet,
                                    session = session,
                                    fullscreen = false,
                                    sources = state.sources,
                                    sourceIndex = state.sourceIndex,
                                    episodes = state.visibleEpisodes,
                                    episodeIndex = state.episodeIndex,
                                    onSelectSource = onSelectSource,
                                    onSelectEpisode = { index -> playEpisode(index) },
                                    qualities = state.qualities,
                                    qualityIndex = state.qualityIndex,
                                    onSelectQuality = onSelectQuality,
                                    reversed = state.reversed,
                                    onToggleReversed = onToggleReversed,
                                    onToggleFullscreen = { setFullscreen(!fullscreen) },
                                    onToggleLock = {},
                                    onToggleOrientation = rotateFullscreen,
                                    onOpenSheet = { playerSheet = it },
                                    onDismiss = { playerSheet = PlayerSheet.None },
                                    showKey = showKey,
                                )

                                DetailInlineSlot.Intro -> state.effectiveInfo?.let { info ->
                                    IntroDetailSheet(
                                        info = info,
                                        loading = state.detailLoading,
                                        onDismiss = onToggleSummary,
                                        onOpenLink = onOpenVodLink,
                                        inline = true,
                                    )
                                }

                                DetailInlineSlot.Page -> Unit
                            }
                            }
                        }
                        }
                    }
                }
                }
        }
        }
        }

        // 全屏切换目标 bounds：布局一步直达，SurfaceView 只 resize 一次
        val playerTargetX: Dp
        val playerTargetY: Dp
        val playerTargetW: Dp
        val playerTargetH: Dp
        when {
            fullscreen || pip || holdActive -> {
                playerTargetX = 0.dp; playerTargetY = 0.dp
                // 精确约束尺寸，不用 layout.widthDp/heightDp（整数 dp 截断，
                // 播放器比窗口窄几像素，右缘露出浅色详情页背景成一条全高白线）
                playerTargetW = maxWidth; playerTargetH = maxHeight
            }
            split -> {
                playerTargetX = startInset; playerTargetY = statusTop
                playerTargetW = playerWidth; playerTargetH = playerWidth * 9f / 16f
            }
            else -> {
                playerTargetX = startInset; playerTargetY = statusTop
                playerTargetW = usableWidth; playerTargetH = usableWidth * 9f / 16f
            }
        }
        PlayerHost(
            session = session,
            fullscreen = fullscreen || pip || holdActive,
            chromeSuppressed = holdActive,
            poster = state.effectiveInfo?.pic.orEmpty(),
            resolving = state.resolving,
            canPlay = state.currentSource?.episodes.orEmpty().isNotEmpty(),
            sources = state.sources,
            sourceIndex = state.sourceIndex,
            episodes = state.visibleEpisodes,
            episodeIndex = state.episodeIndex,
            episodeName = state.currentEpisode?.name.orEmpty(),
            title = state.effectiveInfo?.name.orEmpty(),
            meta = detailMeta(state),
            hasPrev = state.visibleEpisodes.indexOfFirst { it.first == state.episodeIndex } > 0,
            hasNext = state.visibleEpisodes.let { episodes ->
                val at = episodes.indexOfFirst { it.first == state.episodeIndex }
                at >= 0 && at < episodes.lastIndex
            },
            onPlay = { onPlay(state.episodeIndex.coerceAtLeast(0)) },
            onPrev = { playAdjacentEpisode(-1) },
            onNext = { playAdjacentEpisode(1) },
            onToggleFullscreen = { setFullscreen(!fullscreen) },
            onToggleOrientation = rotateFullscreen,
            onSelectSource = onSelectSource,
            onSelectEpisode = { index -> playEpisode(index) },
            qualities = state.qualities,
            qualityIndex = state.qualityIndex,
            onSelectQuality = onSelectQuality,
            reversed = state.reversed,
            onToggleReversed = onToggleReversed,
            onPipChanged = { pip = it },
            sheet = playerSheet,
            onOpenSheet = { playerSheet = it },
            showKey = showKey,
            sheetAnchorTop = if (inlineHost) {
                statusTop + LocalConfiguration.current.screenWidthDp.dp * 9f / 16f
            } else {
                null
            },
            inlinePanels = inlineHost,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = playerTargetX, y = playerTargetY)
                .size(playerTargetW, playerTargetH)
                .zIndex(2f),
        )
    }

    // 简介弹窗两段式关闭（同海报查看）：summaryExpanded 关掉后先播退出动画再卸载 Dialog
    var introMounted by remember { mutableStateOf(false) }
    var introVisible by remember { mutableStateOf(false) }
    val introOpen = state.summaryExpanded && !pip && !inlineHost && state.effectiveInfo != null
    LaunchedEffect(introOpen) {
        if (introOpen) {
            if (!introMounted) {
                // 先不可见挂载、下一帧再 visible，出现动画才播得出来
                introMounted = true
                introVisible = false
                androidx.compose.runtime.withFrameNanos { }
            }
            introVisible = true
        } else if (introMounted) {
            introVisible = false
            kotlinx.coroutines.delay(AppMotion.Duration.toLong())
            introMounted = false
        }
    }
    if (introMounted) {
        state.effectiveInfo?.let {
            // 非全屏：顶边贴住播放器底边，底边由弹窗的实际布局空间决定。
            val config = LocalConfiguration.current
            val playerBottom = statusTop + config.screenWidthDp.dp * 9f / 16f
            IntroDetailSheet(
                info = it,
                loading = state.detailLoading,
                onDismiss = onToggleSummary,
                onOpenLink = onOpenVodLink,
                // 分栏/横屏时播放器不在顶部整宽，简介面板按普通底部弹层显示
                anchorTop = if (fullscreen || split || layout.landscape) null else playerBottom,
                visible = introVisible,
            )
        }
    }

    // 海报查看：两段式关闭（先淡出再卸载 Dialog），进出统一淡入淡出
    var posterMounted by remember { mutableStateOf(false) }
    var posterVisible by remember { mutableStateOf(false) }
    LaunchedEffect(posterOpen, pip) {
        if (posterOpen && !pip) {
            if (!posterMounted) {
                // 同播放器弹层：先不可见挂载、下一帧再 visible，淡入才播得出来
                posterMounted = true
                posterVisible = false
                androidx.compose.runtime.withFrameNanos { }
            }
            posterVisible = true
        } else if (posterMounted) {
            posterVisible = false
            kotlinx.coroutines.delay(AppMotion.Duration.toLong())
            posterMounted = false
        }
    }
    if (posterMounted) {
        Dialog(
            onDismissRequest = { posterOpen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            ClearDialogDim()
            AnimatedVisibility(
                visible = posterVisible,
                enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None else AppMotion.scrimEnter(),
                exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None else AppMotion.scrimExit(),
            ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable { posterOpen = false },
                contentAlignment = Alignment.Center,
                ) {
                AsyncImage(
                    model = rememberPicModel(
                        state.effectiveInfo?.pic.orEmpty(),
                    ),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            }
        }
    }

}

@Composable
private fun IntroTab(
    state: DetailUiState,
    immersive: Boolean = false,
    /** 只给选集律动条读：播放状态变化时只重组律动条，不重组整页 */
    playing: () -> Boolean = { false },
    onSelectSource: (Int) -> Unit,
    onSelectQuality: (Int) -> Unit = {},
    onSelectEpisode: (Int) -> Unit,
    onPlay: (Int) -> Unit,
    onToggleReversed: () -> Unit,
    onToggleEpisodeLayout: () -> Unit,
    onToggleSummary: () -> Unit,
    onShowPoster: () -> Unit,
    onOpenLink: (VodLinkSpan) -> Unit = {},
) {
    val wallpaper by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state
        .collectAsStateWithLifecycle()
    val wallpaperActive = wallpaper.isActive
    val scope = rememberCoroutineScope()
    val pageState = rememberScrollState()
    // 只给定位副作用读（见 rememberEpisodePanelPaging 的 lambda），不在组合里读：
    // 页面滚动时 boundsInWindow 逐帧变，若用 by 委托在顶层读，每帧都会整块重组简介页。
    val visibleGridHeight = remember { mutableIntStateOf(0) }
    val gate = remember(pageState) { DetailScrollGate(pageState) }
    val baseInlineHeight = inlineEpisodeHeight()
    val landscapeWindow = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().landscape
    val rawEpisodes = state.currentSource?.episodes.orEmpty()
    val mode = state.episodeDisplayMode
    val paging = rememberEpisodePanelPaging(
        sourceIndex = state.sourceIndex,
        flag = state.currentSource?.flag,
        count = rawEpisodes.size,
        current = state.episodeIndex,
        reversed = state.reversed,
        displayMode = mode,
        identityKey = state.info?.id to state.info?.sourceKey,
        visibleHeight = { visibleGridHeight.intValue },
    )
    val pageItems = paging.items
    val compact = mode == EpisodeDisplayMode.SHORT
    val limitGapPx = with(LocalDensity.current) { ItemTopGap.toPx() }
    BoxWithConstraints(Modifier.fillMaxSize().testTag("detailIntroViewport")) {
        val viewportHeightPx = constraints.maxHeight
        // 横屏页签区很矮：选集视口不超过页签区高度，滚到限位后整块都在屏内
        val inlineHeight = if (landscapeWindow) minOf(baseInlineHeight, maxHeight) else baseInlineHeight
        // 只把简介高度计入外层的可滚动范围。播放源、合集头和选集视口
        // 在同一个内容面板里移动，但选集的高度/末行补白不增加外层范围。
        Layout(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(pageState, overscrollEffect = null)
                .onGloballyPositioned(gate::setContent),
            content = {
                Box(Modifier.fillMaxWidth()) {
                    state.effectiveInfo?.let { info ->
                        IntroCard(
                            info = info,
                            ambientActive = immersive,
                            loading = state.detailLoading,
                            onToggle = onToggleSummary,
                            onShowPoster = onShowPoster,
                            onOpenLink = onOpenLink,
                            // 沉浸分支的边距 LTRB(8,6,8,4)
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
                        )
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                    if (state.sources.isNotEmpty()) {
                        SourceSelector(
                            immersive = immersive,
                            sources = state.sources,
                            selected = state.sourceIndex,
                            onSelect = onSelectSource,
                            modifier = Modifier
                                .padding(start = 16.dp, end = 16.dp, top = ItemTopGap)
                                .onGloballyPositioned(gate::setLimit),
                        )
                    }
                    // 画质行：播放源下面一行，多画质才显示
                    if (state.qualities.size > 1) {
                        QualitySelector(
                            immersive = immersive,
                            qualities = state.qualities,
                            selected = state.qualityIndex,
                            onSelect = onSelectQuality,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = ItemTopGap),
                        )
                    }
                    EpisodeHeader(
                        immersive = immersive,
                        current = state.currentEpisode,
                        // 切到别的线路看时旧视频还在原线路播：合集头明说，不假装没在播
                        playingElsewhere = if (state.playingSourceIndex >= 0 &&
                            state.sourceIndex != state.playingSourceIndex
                        ) {
                            state.sources.getOrNull(state.playingSourceIndex)
                                ?.episodes?.getOrNull(state.playingEpisodeIndex)?.name
                        } else null,
                        playing = playing,
                        reversed = state.reversed,
                        mode = mode,
                        nextMode = mode.next(),
                        resolving = state.resolving,
                        onToggleReversed = onToggleReversed,
                        onToggleLayout = onToggleEpisodeLayout,
                        onLocate = {
                            if (paging.currentPosition >= 0) paging.jumpTo(paging.currentPosition)
                        },
                        modifier = Modifier
                            .padding(start = 16.dp, end = 8.dp, top = ItemTopGap)
                            .then(
                                if (state.sources.isEmpty()) {
                                    Modifier.onGloballyPositioned(gate::setLimit)
                                } else {
                                    Modifier
                                },
                            ),
                    )
                    if (rawEpisodes.size > EpisodesPerPage) {
                        EpisodeRangeBar(
                            pageCount = paging.pageCount,
                            selectedPage = paging.page,
                            totalCount = rawEpisodes.size,
                            reversed = state.reversed,
                            immersive = immersive,
                            wallpaperActive = wallpaperActive,
                            wallpaperUseLightText = wallpaper.useLightText,
                            onSelectPage = { paging.jumpTo(it * EpisodesPerPage) },
                            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                        )
                    }
                    // 合集下面这块单独滚，最后一行能滚到第一行的位置
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(inlineHeight)
                            .nestedScroll(gate.episodeConnection),
                    ) {
                        if (pageItems.isNotEmpty()) {
                            val episodeCellHeight = if (compact) EpisodeCellHeight else 46.dp
                            LazyVerticalGrid(
                                state = paging.grid,
                                columns = if (compact) GridCells.Adaptive(82.dp) else GridCells.Fixed(1),
                                modifier = Modifier.fillMaxSize().testTag("detailEpisodeViewport").onGloballyPositioned {
                                    // 详情页可裁掉网格下半截，定位时只计入实际露出的高度。
                                    // 无组合读者，逐帧写不触发重组；同值不写，省失效记账。
                                    val h = it.boundsInWindow().height.toInt()
                                    if (visibleGridHeight.intValue != h) visibleGridHeight.intValue = h
                                },
                                overscrollEffect = null,
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 4.dp,
                                    bottom = (inlineHeight - episodeCellHeight - 8.dp).coerceAtLeast(0.dp),
                                ),
                                horizontalArrangement = Arrangement.spacedBy(EpisodeSpacing),
                                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 4.dp),
                            ) {
                                items(pageItems, key = { it }) { index ->
                                    val episode = rawEpisodes[index]
                                    val selected = index == state.episodeIndex
                                    val pick = { onPlay(index) }
                                    val label = mode.episodeLabel(episode, index)
                                    EpisodeCell(
                                        episode = episode, index = index, label = label, selected = selected,
                                        compact = compact, wallpaperActive = wallpaperActive,
                                        wallpaperUseLightText = wallpaper.useLightText, onClick = pick,
                                    )
                                }
                            }
                        } else {
                            Box(
                                Modifier.fillMaxSize().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                // 空线路走统一空状态（原只有一行小字，空视口里像没加载完）
                                com.github.tvbox.osc.mobile.ui.EmptyState(
                                    icon = Icons.Rounded.PlayCircle,
                                    title = if (state.sources.isEmpty()) "暂无播放源" else "当前线路暂无剧集",
                                    message = if (state.sources.isEmpty()) null else "换一条线路试试",
                                    compact = true,
                                )
                            }
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val childConstraints = constraints.copy(minHeight = 0)
            val intro = measurables[0].measure(childConstraints)
            val panel = measurables[1].measure(childConstraints)
            // verticalScroll 的 maxValue 从测量结果得到，拖动、fling、
            // 程序化滚动都只能到「播放源」贴住页签，不靠事后回拉或列表下标对齐。
            layout(constraints.maxWidth, intro.height + limitGapPx.toInt() + viewportHeightPx) {
                intro.placeRelative(0, 0)
                panel.placeRelative(0, intro.height)
            }
        }
    }
}

@Composable
private fun DetailTabRow(
    tabs: List<String>,
    immersive: Boolean = false,
    modifier: Modifier = Modifier,
    selected: Int,
    onSelect: (Int) -> Unit,
    danmakuOn: Boolean,
    onToggleDanmaku: () -> Unit,
    onDanmakuSearch: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    detailLoading: Boolean = false,
    resolving: Boolean = false,
    /** 刷新详情：绕过缓存重新请求详情 */
    onRefreshDetail: () -> Unit = {},
    /** 刷新播放地址：只重新解析当前集播放地址，不拿详情 */
    onRefreshPlay: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            // 48dp：页签文字行与右侧按钮触摸区都给足 40dp（原 44/36，按钮偏小）
            .height(48.dp)
            .background(
                if (immersive) Brush.verticalGradient(
                    listOf(Color(0xE60E1116), Color(0x990E1116), Color(0x330E1116)),
                ) else Brush.verticalGradient(listOf(scheme.background, scheme.background)),
            )
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(tabs.size) { index ->
                val isSelected = index == selected
                Column(
                    Modifier
                        .testTag("detailTab$index")
                        // 只有一个页签时只是标题，不做点了没反应的死入口
                        .then(
                            if (tabs.size > 1) {
                                Modifier.selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(index) })
                            } else Modifier,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 文字在 40dp 行内居中，指示条贴 bar 底部（距底 4dp）
                    Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
                        // 两状态同字重：这台设备粗体 CJK 字形的垂直度量与常规体不同，
                        // 行高裁剪也压不平，唯有同字重才能保证基线一致；选中靠颜色+指示条区分
                        Text(
                            text = tabs[index],
                            fontSize = AppType.BodySmall,
                            maxLines = 1,
                            fontWeight = FontWeight.SemiBold,
                            color = if (immersive) {
                                if (isSelected) Color.White else Color.White.copy(alpha = 0.6f)
                            } else if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        Modifier
                            .padding(bottom = 4.dp)
                            .width(18.dp)
                            .height(2.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSelected) scheme.primary else Color.Transparent),
                    )
                }
            }
        }
        // 详情页 bar 右侧页面按钮：刷新详情/刷新播放地址/弹幕搜索/弹幕开关/收藏，
        // 显隐与顺序在设置 → 播放设置 → 详情页按钮里调。
        // 图标中心对齐页签文字中心（40dp 行），而不是整个 48dp bar
        Box(Modifier.height(40.dp)) {
            Row(
                Modifier.fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val iconTint = if (immersive) Color.White.copy(alpha = 0.8f) else scheme.onSurfaceVariant
                com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.detailPageButtons().forEach { button ->
                    when (button) {
                        com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.DetailPageButton.REFRESH_DETAIL ->
                            IconButton(
                                onClick = onRefreshDetail,
                                enabled = !detailLoading,
                                modifier = Modifier.size(40.dp),
                            ) {
                                if (detailLoading) {
                                    CircularProgressIndicator(
                                        color = scheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = "刷新详情",
                                        tint = iconTint,
                                        modifier = Modifier.size(AppIcon.Md),
                                    )
                                }
                            }
                        com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.DetailPageButton.REFRESH_PLAY ->
                            IconButton(
                                onClick = onRefreshPlay,
                                enabled = !resolving,
                                modifier = Modifier.size(40.dp),
                            ) {
                                if (resolving) {
                                    CircularProgressIndicator(
                                        color = scheme.primary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.RestartAlt,
                                        contentDescription = "刷新播放地址",
                                        tint = iconTint,
                                        modifier = Modifier.size(AppIcon.Md),
                                    )
                                }
                            }
                        com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.DetailPageButton.DANMAKU_SEARCH ->
                            IconButton(onClick = onDanmakuSearch, modifier = Modifier.size(40.dp)) {
                                Icon(
                                    Icons.Rounded.ManageSearch,
                                    contentDescription = "弹幕搜索",
                                    tint = iconTint,
                                    modifier = Modifier.size(AppIcon.Md),
                                )
                            }
                        com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.DetailPageButton.DANMAKU_TOGGLE ->
                            IconButton(onClick = onToggleDanmaku, modifier = Modifier.size(40.dp)) {
                                if (danmakuOn) {
                                    DmOnIcon(iconSize = 22.dp, tint = if (immersive) Color.White else scheme.primary, label = "关闭弹幕")
                                } else {
                                    DmOffIcon(iconSize = 22.dp, tint = iconTint, label = "开启弹幕")
                                }
                            }
                        com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.DetailPageButton.FAVORITE ->
                            IconButton(
                                onClick = onToggleFavorite,
                                enabled = !detailLoading,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = if (isFavorite) "取消收藏" else "收藏",
                                    tint = if (isFavorite) {
                                        com.github.tvbox.osc.mobile.ui.theme.AppFavoriteColor
                                    } else {
                                        // 与同排其它按钮同一 iconTint：沉浸深底上 onSurfaceVariant 太暗
                                        iconTint
                                    },
                                    modifier = Modifier.size(AppIcon.Md),
                                )
                            }
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroCard(
    info: DetailInfo,
    ambientActive: Boolean = false,
    loading: Boolean,
    onToggle: () -> Unit,
    onShowPoster: () -> Unit,
    onOpenLink: (VodLinkSpan) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val posterW = (140f * info.posterRatio).coerceIn(84f, 168f).dp
    val posterH = (posterW.value / info.posterRatio.coerceAtLeast(0.1f)).dp
    // 用户壁纸：直接贴上去（有壁纸时提前 return：
    // Padding(8,6,8,4)+Row[海报,元数据]，无卡片无底色无边框无海报水印）
    val wallpaperActive by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state
        .collectAsStateWithLifecycle()
    if (wallpaperActive.isActive) {
        val wallpaper = wallpaperActive
        val summaryW = summaryLines(info)
        val posterUrlW = info.pic.ifEmpty { null }
        Row(
            modifier
                .padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                Modifier
                    .size(width = posterW, height = posterH)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(Color.Black.copy(alpha = 0.18f))
                    // 无封面时不给死入口（点开是全黑查看器）
                    .clickable(enabled = posterUrlW != null, onClick = onShowPoster),
            ) {
                if (posterUrlW != null) {
                    AsyncImage(
                        model = rememberPicModel(posterUrlW),
                        contentDescription = info.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 140.dp)
                    .testTag("detailIntroInfo")
                    // 加载期 onToggle 是空操作，不给点了没反应的波纹
                    .clickable(enabled = !loading, onClick = onToggle),
            ) {
                Text(
                    text = info.name,
                    fontSize = detailTitleFontSize(16),
                    lineHeight = detailTitleLineHeight(),
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                if (info.sourceName.isNotBlank()) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(AppRadius.Sm))
                            .background(scheme.primaryContainer.copy(alpha = 0.5f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Source,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = info.sourceName,
                            fontSize = AppType.BodySmall,
                            color = scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                if (loading) {
                    listOf(1f, 1f, 0.62f).forEachIndexed { index, fraction ->
                        Box(
                            Modifier
                                .padding(top = if (index == 0) 2.dp else 8.dp)
                                .fillMaxWidth(fraction)
                                .height(11.dp)
                                .clip(RoundedCornerShape(AppRadius.Sm))
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.12f)),
                        )
                    }
                } else {
                    VodLinkText(
                        text = summaryW.joinToString("\n"),
                        fontSize = AppType.BodySmall,
                        lineHeight = 17.sp,
                        // 元数据摘要 = secondaryTextColor（壁纸模式比 outline 深得多）
                        color = wallpaper.secondaryTextColor(),
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        onOpenLink = onOpenLink,
                    )
                }
            }
        }
        return
    }
    val shape = RoundedCornerShape(AppRadius.Lg)
    // 沉浸模式：黑玻璃卡（black 0.24 + 白 0.08 边框）
    val immersiveCard = ambientActive
    val posterUrl = info.pic.ifEmpty { null }
    val summary = remember(info) { summaryLines(info) }
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (immersiveCard) Color.Transparent else scheme.surfaceContainerHighest.copy(alpha = 0.9f))
            .then(
                if (immersiveCard) Modifier
                else Modifier.border(AppStroke, scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle), shape),
            ),
    ) {
        if (posterUrl != null && !immersiveCard) {
            AsyncImage(
                model = rememberPicModel(posterUrl),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .alpha(0.24f),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                scheme.surface.copy(alpha = 0.94f),
                                scheme.surface.copy(alpha = 0.72f),
                                scheme.surface.copy(alpha = 0.34f),
                            ),
                            endX = 900f,
                        ),
                    ),
            )
        }
        Row(Modifier.padding(if (immersiveCard) 0.dp else 12.dp)) {
            Box(
                Modifier
                    .size(width = posterW, height = posterH)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(scheme.surfaceVariant)
                    .clickable(enabled = posterUrl != null, onClick = onShowPoster),
            ) {
                if (posterUrl != null) {
                    AsyncImage(
                        model = rememberPicModel(posterUrl),
                        contentDescription = info.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .heightIn(min = 140.dp)
                    .testTag("detailIntroInfo")
                    // 加载期 onToggle 是空操作，不给点了没反应的波纹
                    .clickable(enabled = !loading, onClick = onToggle),
            ) {
                run {
                    Text(
                        text = info.name,
                        fontSize = detailTitleFontSize(16),
                        lineHeight = detailTitleLineHeight(),
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (info.sourceName.isNotBlank()) {
                    // 沉浸时白玻璃白字，普通模式保持主色样式
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(AppRadius.Sm))
                            .background(
                                if (immersiveCard) Color.White.copy(alpha = 0.15f)
                                else scheme.primaryContainer.copy(alpha = 0.5f),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Source,
                            contentDescription = null,
                            tint = if (immersiveCard) Color.White else scheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = info.sourceName,
                            fontSize = AppType.BodySmall,
                            color = if (immersiveCard) Color.White else scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                if (loading) {
                    listOf(1f, 1f, 0.62f).forEachIndexed { index, fraction ->
                        Box(
                            Modifier
                                .padding(top = if (index == 0) 2.dp else 8.dp)
                                .fillMaxWidth(fraction)
                                .height(11.dp)
                                .clip(RoundedCornerShape(AppRadius.Sm))
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.12f)),
                        )
                    }
                } else {
                    VodLinkText(
                        text = summary.joinToString("\n"),
                        fontSize = AppType.BodySmall,
                        lineHeight = 17.sp,
                        color = if (immersiveCard) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.9f) else scheme.outline,
                        maxLines = 5,
                        style = if (immersiveCard) {
                            androidx.compose.ui.text.TextStyle(
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.8f),
                                    blurRadius = 12f,
                                ),
                            )
                        } else androidx.compose.ui.text.TextStyle.Default,
                        overflow = TextOverflow.Ellipsis,
                        onOpenLink = onOpenLink,
                    )
                }
            }
        }
    }
}

/**
 * 详情面板三形态统一壁纸：内嵌槽位叠在页签内容之上、锚定/全屏弹窗是独立 Window，
 * 三形态都在面板内复用 [WallpaperBackground] 铺同一壁纸盖住下层。无壁纸回主题底色，明暗走主题色。
 * 全屏时默认 70% 屏高，非全屏时从播放器底边铺到窗口底部；正文独立滚动。
 */
@Composable
private fun IntroDetailSheet(
    info: DetailInfo,
    loading: Boolean,
    onDismiss: () -> Unit,
    onOpenLink: (VodLinkSpan) -> Unit = {},
    anchorTop: Dp? = null,
    /** 与播放器平级：直接铺在播放器下方那块区域里，不弹窗、不遮罩、不圆角 */
    inline: Boolean = false,
    /** 非内嵌形态的进出动画开关：调用方两段式关闭时先置 false 播退出、再卸载 */
    visible: Boolean = true,
) {
    // onDismiss 是 toggle：退出动画期间再点空白/关闭/返回会把 summaryExpanded 重新打开，必须拦住
    val dismiss = { if (visible) onDismiss() }
    val scheme = MaterialTheme.colorScheme
    // 弹窗内 WallpaperBackground 需要原主题作底再派生壁纸配色（不是实底覆写）；
    // 当前已在壁纸配色下时取回原主题，无壁纸即当前主题。
    val baseScheme = LocalWallpaperBaseScheme.current ?: scheme
    val wallpaper by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state
        .collectAsStateWithLifecycle()
    // 弹窗导航栏图标跟随面板底：壁纸看文字深浅模式，无壁纸看主题底色明暗
    val navAppearanceLight = if (wallpaper.isActive) {
        !wallpaper.useLightText
    } else {
        !baseScheme.background.isDarkTone()
    }
    val sheetRadius = 16.dp
    // 面板空白处吃掉触点：内嵌别穿透到页签内容，弹窗别落到遮罩上误关
    val consumeClicks = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        onClick = {},
    )
    if (inline) {
        // 内嵌槽位是叠在页签内容之上的（InlineDetailSlot 覆盖同一区域），
        // 不能透根层壁纸：壁纸下 scheme.background 透明，下层简介/播放源/选集
        // 会透出来与详情文字重叠。与弹窗形态同一套：面板内铺 WallpaperBackground
        // 不透明壁纸层盖住下层；无壁纸时它回主题底色。alignToWindow 让壁纸按
        // 全屏取景与根层逐像素对齐，只按面板高度铺会重新 Crop、看起来换了张壁纸。
        MaterialTheme(colorScheme = baseScheme) {
            WallpaperBackground(Modifier.fillMaxSize(), alignToWindow = true) {
                Box(
                    Modifier.fillMaxSize().then(consumeClicks),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // 大屏内嵌内容限宽居中，手机宽度不到上限、不受影响
                    Column(
                        Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .testTag("detailIntroSheet"),
                    ) {
                        IntroDetailSheetContent(info, loading, onOpenLink)
                    }
                }
            }
        }
    } else if (anchorTop != null) {
        Dialog(
            onDismissRequest = dismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ClearDialogDim()
            DetailDialogNavBar(navAppearanceLight)
            Box(Modifier.fillMaxSize()) {
                // 遮罩透明不压暗（同大面板 afcef97），只保留点空白关闭
                Box(
                    Modifier.fillMaxSize().clickable(onClick = dismiss),
                )
                AnimatedVisibility(
                    visible = visible,
                    enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None else AppMotion.introFadeEnter(),
                    exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None else AppMotion.introFadeExit(),
                    modifier = Modifier.fillMaxSize().padding(top = anchorTop),
                ) {
                    MaterialTheme(colorScheme = baseScheme) {
                        WallpaperBackground(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(topStart = sheetRadius, topEnd = sheetRadius))
                                .testTag("detailIntroSheet"),
                            alignToWindow = true,
                        ) {
                            Box(
                                Modifier.fillMaxSize().then(consumeClicks),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                Column(
                                    Modifier
                                        .widthIn(max = 720.dp)
                                        .fillMaxWidth()
                                        .fillMaxHeight()
                                        .windowInsetsPadding(WindowInsets.navigationBars),
                                ) {
                                    IntroDetailSheetContent(info, loading, onOpenLink)
                                }
                            }
                        }
                    }
                }
            }
        }
    } else {
        // 与锚定形态同一套：Dialog + 纯淡入淡出、遮罩透明不压暗；
        // 不再用 ModalBottomSheet（Material 自带动画时长/遮罩与 AppMotion 对不上），
        // 代价是没有下拉拖拽关闭，点空白/返回照常。
        Dialog(
            onDismissRequest = dismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ClearDialogDim()
            DetailDialogNavBar(navAppearanceLight)
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier.fillMaxSize().clickable(onClick = dismiss),
                )
                AnimatedVisibility(
                    visible = visible,
                    enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None else AppMotion.introFadeEnter(),
                    exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None else AppMotion.introFadeExit(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    MaterialTheme(colorScheme = baseScheme) {
                        WallpaperBackground(
                            Modifier
                                .widthIn(max = 640.dp)
                                .fillMaxWidth()
                                .height(com.github.tvbox.osc.mobile.ui.adaptive.adaptiveSheetHeight(0.7f))
                                .clip(RoundedCornerShape(topStart = sheetRadius, topEnd = sheetRadius))
                                .testTag("detailIntroSheet"),
                            alignToWindow = true,
                        ) {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .then(consumeClicks)
                                    .windowInsetsPadding(WindowInsets.navigationBars),
                            ) {
                                IntroDetailSheetContent(info, loading, onOpenLink)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 详情弹窗独立 Window 的导航栏：透明底，图标深浅跟随面板底（壁纸文字模式/主题底色） */
@Composable
private fun DetailDialogNavBar(appearanceLight: Boolean) {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.let { window ->
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.isNavigationBarContrastEnforced = false
            WindowCompat.getInsetsController(window, window.decorView)
                .isAppearanceLightNavigationBars = appearanceLight
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.IntroDetailSheetContent(
    info: DetailInfo,
    loading: Boolean,
    onOpenLink: (VodLinkSpan) -> Unit,
) {
    // 壁纸下 onSurface/onSurfaceVariant/outlineVariant 已是壁纸文字色/次级色/描边色，
    // 无壁纸即主题色，三形态共用同一套取色、不写死明暗。
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "详情",
            fontSize = AppType.Headline,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            // 底部 32dp + 外层导航栏 inset（windowInsetsPadding），不再留 100dp 空白
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
    ) {
        Text(
            info.name,
            fontSize = AppType.Headline,
            lineHeight = 25.sp,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
        )
        val capsules = listOf(
            info.type,
            info.area,
            info.year.takeIf { it > 0 }?.toString().orEmpty(),
        ).filter { it.isNotBlank() }
        val rows = listOf(
            "备注" to info.remarks,
            "演职人员" to info.actor,
            "导演" to info.director,
        ).filter { it.second.isNotBlank() }
        if (capsules.isNotEmpty() || rows.isNotEmpty()) {
            // 元信息玻璃区：底/描边与首页分类胶囊同数值（wallpaperGlassBrush/Border），
            // 无壁纸回主题容器色+细描边；简介正文不进这张卡。
            val glassShape = RoundedCornerShape(AppRadius.Lg)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(glassShape)
                    .background(wallpaperGlassBrush(scheme.surfaceContainerLow))
                    .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant), glassShape)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (capsules.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        capsules.forEach { label ->
                            Box(
                                Modifier
                                    // 长类型串截断，不把胶囊撑出屏外
                                    .widthIn(max = 260.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(scheme.onSurface.copy(alpha = 0.08f))
                                    .border(AppStroke, scheme.outlineVariant, RoundedCornerShape(50))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    label,
                                    fontSize = AppType.BodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                if (rows.isNotEmpty()) {
                    Column(
                        Modifier.padding(top = if (capsules.isNotEmpty()) 12.dp else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rows.forEach { (label, value) ->
                            Row(Modifier.fillMaxWidth()) {
                                Text(
                                    label,
                                    fontSize = AppType.BodySmall,
                                    lineHeight = 20.sp,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.width(56.dp),
                                )
                                Box(Modifier.weight(1f)) {
                                    VodLinkText(
                                        text = stripHtml(value),
                                        fontSize = AppType.Body,
                                        lineHeight = 20.sp,
                                        color = scheme.onSurface,
                                        onOpenLink = onOpenLink,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // 简介：细分隔线 + 小标题，正文直接贴壁纸/底色，不加厚卡
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 20.dp)
                .height(1.dp)
                .background(scheme.outlineVariant),
        )
        Text(
            "简介",
            fontSize = AppType.Body,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
        )
        VodLinkText(
            text = if (loading) "正在加载简介…" else stripHtml(info.content).ifBlank { "暂无简介" },
            fontSize = AppType.Body,
            lineHeight = com.github.tvbox.osc.mobile.ui.theme.AppType.bodyLineHeight(
                com.github.tvbox.osc.mobile.ui.theme.AppType.Body),
            color = scheme.onSurfaceVariant,
            onOpenLink = onOpenLink,
        )
    }
}

@Composable
private fun SourceSelector(
    sources: List<PlaySource>,
    selected: Int,
    onSelect: (Int) -> Unit,
    immersive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Text(
            text = "播放源",
            fontSize = AppType.Body,
            fontWeight = FontWeight.Medium,
            color = if (immersive) Color.White else scheme.onSurface,
            style = if (immersive) androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 8f),
            ) else androidx.compose.ui.text.TextStyle.Default,
        )
        Spacer(Modifier.height(8.dp))
        // 与全站选择芯片同一套 AppChoiceChip（几何/选中态/长名截断），打开滚到选中
        LazyRow(
            state = rememberSelectionRowState(selected),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(sources.size) { index ->
                val source = sources[index]
                com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
                    label = source.flag.ifBlank { "线路${index + 1}" },
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    tonal = true,
                    trailing = if (source.episodes.isEmpty()) {
                        {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = "暂无剧集",
                                tint = scheme.error.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    } else null,
                )
            }
        }
    }
}

/**
 * 画质行：播放源下面一行，「画质」标题 + 横排 AppChoiceChip，选中高亮；
 * 点击直接换地址重播，不重新请求 spider。
 */
@Composable
private fun QualitySelector(
    qualities: List<com.github.tvbox.osc.mobile.data.QualityItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    immersive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        Text(
            text = "画质",
            fontSize = AppType.Body,
            fontWeight = FontWeight.Medium,
            color = if (immersive) Color.White else scheme.onSurface,
            style = if (immersive) androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 8f),
            ) else androidx.compose.ui.text.TextStyle.Default,
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(
            state = rememberSelectionRowState(selected),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(qualities.size) { index ->
                com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
                    label = qualities[index].name,
                    selected = index == selected,
                    onClick = { onSelect(index) },
                    tonal = true,
                )
            }
        }
    }
}

/** 选集格高度（触摸区不低于 40dp） */
private val EpisodeCellHeight = 40.dp

/** 选集格间距 */
private val EpisodeSpacing = 8.dp

/** 每行标题距上一块的留白 */
private val ItemTopGap = 16.dp

/** 合集视口高度：420 起，最多 560，屏高 55% */
@Composable
private fun inlineEpisodeHeight(): Dp {
    val screen = LocalConfiguration.current.screenHeightDp.dp
    return maxOf(420.dp, minOf(560.dp, screen * 0.55f))
}

/**
 * 详情页的滚动分工：外层最多滚到「播放源」贴住页签，
 * 合集下面那块是独立视口，它滚到顶再往下拉，位移还给外层。
 */
private class DetailScrollGate(
    private val pageState: ScrollState,
) {
    private var content: LayoutCoordinates? = null
    private var limit: LayoutCoordinates? = null

    fun setContent(coordinates: LayoutCoordinates) {
        content = coordinates
    }

    fun setLimit(coordinates: LayoutCoordinates) {
        limit = coordinates
    }

    /** 播放源块在内容中的真实偏移 - 当前外层滚动偏移。 */
    private fun remainPx(): Float {
        val content = content
        val limit = limit
        val sourceTop = if (content?.isAttached == true && limit?.isAttached == true) {
            content.localPositionOf(limit, Offset.Zero).y
        } else {
            pageState.maxValue.toFloat()
        }
        return (sourceTop - pageState.value).coerceAtLeast(0f)
    }

    val episodeConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            // 先让选集消费。只有到顶后的下拉余量才交给外层；向上到末行
            // 的余量在这里截断，不能被父 scrollable 拿去继续收起简介。
            if (available.y > 0f) scrollOuter(-available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
            Velocity(0f, available.y)
    }

    private fun scrollOuter(delta: Float): Float {
        // dispatchRawDelta 会绕过 nested scroll，因此这里仍然先裁剪。
        val allowed = delta.coerceIn(-pageState.value.toFloat(), remainPx())
        return pageState.dispatchRawDelta(allowed)
    }
}

/** 选集显示模式图标（详情页与播放器选集面板共用） */
internal fun EpisodeDisplayMode.icon() = when (this) {
    EpisodeDisplayMode.SHORT -> Icons.Rounded.GridView
    EpisodeDisplayMode.SOURCE -> Icons.Rounded.Subject
}

@Composable
private fun EpisodeHeader(
    current: Episode?,
    playingElsewhere: String? = null,
    playing: () -> Boolean = { false },
    reversed: Boolean,
    mode: EpisodeDisplayMode,
    nextMode: EpisodeDisplayMode,
    resolving: Boolean,
    immersive: Boolean = false,
    onToggleReversed: () -> Unit,
    onToggleLayout: () -> Unit,
    onLocate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val immersiveShadow = androidx.compose.ui.text.TextStyle(
        shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.8f), blurRadius = 8f),
    )
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("合集", fontSize = AppType.Body, color = if (immersive) Color.White else scheme.onSurface, style = if (immersive) immersiveShadow else androidx.compose.ui.text.TextStyle.Default)
        Spacer(Modifier.width(8.dp))
        Text(
            text = when {
                playingElsewhere != null ->
                    "${if (playing()) "正在播放" else "已暂停"}（原线路）：$playingElsewhere · 请选择本线路集数"
                current != null ->
                    "${if (playing()) "正在播放" else "已选"}：${current.name}"
                else -> "请选择集数"
            },
            fontSize = AppType.BodySmall,
            color = if (immersive) Color.White.copy(alpha = 0.85f) else scheme.onSurfaceVariant,
            style = if (immersive) immersiveShadow else androidx.compose.ui.text.TextStyle.Default,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (resolving) {
            CircularProgressIndicator(
                color = scheme.primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        IconButton(onClick = onToggleLayout, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = mode.icon(),
                contentDescription = "切换为${nextMode.label}",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(AppIcon.Sm),
            )
        }
        IconButton(onClick = onLocate, modifier = Modifier.size(40.dp)) {
            Icon(
                Icons.Rounded.MyLocation,
                contentDescription = "定位当前集",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(AppIcon.Sm),
            )
        }
        IconButton(onClick = onToggleReversed, modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = if (reversed) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                contentDescription = if (reversed) "切换为正序" else "切换为倒序",
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(AppIcon.Sm),
            )
        }
    }
}

@Composable
private fun EpisodeRangeBar(
    pageCount: Int,
    selectedPage: Int,
    totalCount: Int,
    reversed: Boolean,
    immersive: Boolean,
    wallpaperActive: Boolean,
    wallpaperUseLightText: Boolean,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val wallpaperBase = if (wallpaperUseLightText) Color.Black else Color.White
    LazyRow(
        modifier.fillMaxWidth().testTag("detailEpisodeRangeBar"),
        state = rememberSelectionRowState(selectedPage),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(pageCount) { index ->
            val label = episodeRangeLabel(index, totalCount, reversed)
            val selected = index == selectedPage
            val bg = when {
                wallpaperActive && selected -> wallpaperBase.copy(alpha = 0.28f)
                wallpaperActive -> wallpaperBase.copy(alpha = 0.12f)
                immersive && selected -> Color.White.copy(alpha = 0.24f)
                immersive -> Color.White.copy(alpha = 0.10f)
                selected -> scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
                else -> scheme.surfaceContainerHighest.copy(alpha = 0.45f)
            }
            val fg = when {
                immersive -> if (selected) Color.White else Color.White.copy(alpha = 0.78f)
                wallpaperActive -> scheme.onSurface
                selected -> scheme.primary
                else -> scheme.onSurfaceVariant
            }
            Box(
                Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(AppRadius.Md))
                    .background(bg)
                    .selectable(selected = selected, onClick = { onSelectPage(index) })
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = AppType.BodySmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeCell(
    episode: Episode,
    index: Int,
    label: String,
    selected: Boolean,
    compact: Boolean,
    wallpaperActive: Boolean,
    wallpaperUseLightText: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(AppRadius.Sm)
    val wallpaperContrastBase = if (wallpaperUseLightText) Color.Black else Color.White
    // 长按看完整集名
    var fullName by remember { mutableStateOf<String?>(null) }
    fullName?.let { EpisodeNameOverlay("第 ${index + 1} 集", it) { fullName = null } }
    Box(
        Modifier
            .fillMaxWidth()
            .height(if (compact) EpisodeCellHeight else 46.dp)
            .clip(shape)
            .background(
                when {
                    wallpaperActive && selected -> wallpaperContrastBase.copy(alpha = 0.28f)
                    wallpaperActive -> wallpaperContrastBase.copy(alpha = 0.12f)
                    selected -> scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
                    else -> scheme.surfaceContainerHighest.copy(alpha = 0.45f)
                },
            )
            .then(
                when {
                    wallpaperActive && selected -> Modifier.border(AppStroke, scheme.onSurface.copy(alpha = 0.92f), shape)
                    wallpaperActive -> Modifier
                    selected -> Modifier.border(AppStroke, scheme.primary, shape)
                    else -> Modifier
                },
            )
            .pressCombinedClickable(
                onClick = onClick,
                onLongClick = { fullName = episode.name.ifBlank { "第${index + 1}集" } },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = AppType.BodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (wallpaperActive) scheme.onSurface else if (selected) scheme.primary else scheme.onSurface,
            lineHeight = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            // 长集名截断不贴格子边
            modifier = Modifier.padding(horizontal = 8.dp),
            style = androidx.compose.ui.text.TextStyle(
                fontFeatureSettings = com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature()),
        )
    }
}

/** 头部简介：类型 · 年份 / 简介 / 演员 / 导演，用接口数据 */
internal fun summaryLines(info: DetailInfo): List<String> {
    val lines = ArrayList<String>(5)
    val head = listOfNotNull(
        info.type.takeIf { it.isNotBlank() },
        info.area.takeIf { it.isNotBlank() },
        info.year.takeIf { it > 0 }?.toString(),
    ).joinToString(" · ")
    if (head.isNotEmpty()) lines += head
    if (info.remarks.isNotBlank()) lines += "备注：${info.remarks}"
    if (info.actor.isNotBlank()) lines += "演员：${info.actor}"
    if (info.director.isNotBlank()) lines += "导演：${info.director}"
    lines += "简介：${stripHtml(info.content).ifBlank { "暂无简介" }}"
    return lines
}

/** 接口里的简介常带 HTML，简单压成纯文本 */
internal fun stripHtml(raw: String): String {
    if (raw.isBlank()) return ""
    // 全站同一口径：搜索标题/备注也走这一份。实体在去标签之后解，
    // &amp; 最后解，避免 &amp;lt; 被二次解成 <
    val noTags = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</p>"), "\n")
        .replace(Regex("<[^>]+>"), "")
    val decoded = Regex("&#(x[0-9a-fA-F]+|[0-9]+);").replace(noTags) { match ->
        val body = match.groupValues[1]
        val code = if (body.startsWith("x", ignoreCase = true)) {
            body.drop(1).toIntOrNull(16)
        } else {
            body.toIntOrNull()
        }
        code?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } ?: ""
    }
    return decoded
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&amp;", "&")
        .replace(Regex("[ \\t]{2,}"), " ")
        .replace(Regex("\\n{3,}"), "\n\n")
        .trim()
}

/** 播放器底部影片卡第二行：备注 / 导演 / 演员 */
/** 横屏左栏播放器下面的正在播：片名、当前集、线路与演职员，内容多时自己滚动 */
@Composable
private fun LandscapeNowPlaying(
    state: DetailUiState,
    immersive: Boolean,
    playing: () -> Boolean = { false },
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val info = state.effectiveInfo ?: state.info ?: return
    val primary = if (immersive) Color.White else scheme.onSurface
    val secondary = if (immersive) Color.White.copy(alpha = 0.72f) else scheme.onSurfaceVariant
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
    ) {
        Text(
            info.name,
            color = primary,
            fontSize = detailTitleFontSize(17),
            lineHeight = detailTitleLineHeight(),
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // 切线路后当前集为空但旧视频还在播：按实际在播的线路/集写，暂停不写正在播放
        val playingElsewhere = state.playingSourceIndex >= 0 &&
            state.sourceIndex != state.playingSourceIndex
        val episode = if (playingElsewhere) {
            state.sources.getOrNull(state.playingSourceIndex)
                ?.episodes?.getOrNull(state.playingEpisodeIndex)?.name.orEmpty()
        } else {
            state.currentEpisode?.name.orEmpty()
        }
        val sourceFlag = if (playingElsewhere) {
            state.sources.getOrNull(state.playingSourceIndex)?.flag
        } else {
            state.currentSource?.flag
        }
        val line = listOfNotNull(
            episode.takeIf { it.isNotBlank() }?.let {
                "${if (playing()) "正在播放" else "已暂停"} $it"
            },
            sourceFlag?.takeIf { it.isNotBlank() },
            info.year.takeIf { it > 0 }?.toString(),
            info.area.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (line.isNotBlank()) {
            Text(line, color = secondary, fontSize = AppType.BodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        val meta = detailMeta(state)
        if (meta.isNotBlank()) {
            Text(meta, color = secondary, fontSize = AppType.BodySmall, lineHeight = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun detailMeta(state: DetailUiState): String {
    val info = state.info ?: return ""
    return listOfNotNull(
        info.remarks.takeIf { it.isNotBlank() }?.let { "备注 $it" },
        info.director.takeIf { it.isNotBlank() }?.let { "导演 $it" },
        info.actor.takeIf { it.isNotBlank() }?.let { "演员 $it" },
    ).joinToString("  /  ")
}

/**
 * 沉浸背景：双层大图（清晰 0.28 + 模糊 24dp 0.74 放大 1.12），黑色遮罩组（8% 纯色 + 纵向/横向/径向渐变），换图 1800ms 交叉淡入（轮换在调用方）。
 */
@Composable
private fun AmbientBackground(url: String) {
    Box(Modifier.fillMaxSize()) {
        Crossfade(
            targetState = url,
            // 氛围换图交叉淡入归速度总闸：关=直接换图
            animationSpec = tween(AppMotion.scaledMillis(1800)),
            label = "ambient",
        ) { current ->
            // 背景降采样到 720px 解码：全屏铺+模糊+遮罩下看不出差别，
            // 原图全尺寸解码一张就是十几 MB，还跟海报本体抢内存缓存。
            // 同一张图两层：底层原图清晰 28%，
            // 上层模糊 24dp 74% 放大 1.12 浮在清晰层上（不是糊在黑底上），
            // 视觉上"看得清又柔和"就是这么来的
            Box(Modifier.fillMaxSize()) {
                AsyncImage(
                    model = rememberPicModel(current, sizePx = 720),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(0.28f),
                )
                AsyncImage(
                    model = rememberPicModel(current, sizePx = 720),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(24.dp)
                        .graphicsLayer {
                            scaleX = 1.12f
                            scaleY = 1.12f
                            alpha = 0.74f
                        },
                )
            }
        }
        // 遮罩组：纯黑8% + 纵向 2/8/16/26% + 横向 8/0/5% + 径向 primary 泛光
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.08f)))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.02f),
                        0.18f to Color.Black.copy(alpha = 0.08f),
                        0.56f to Color.Black.copy(alpha = 0.16f),
                        1.0f to Color.Black.copy(alpha = 0.26f),
                    ),
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.08f),
                        0.5f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.05f),
                    ),
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = 0.02f),
                        0.22f to MaterialTheme.colorScheme.primary.copy(alpha = 0.07f),
                        0.56f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.1f),
                    ),
                    center = androidx.compose.ui.geometry.Offset(0.5f, 0.09f),
                    radius = 1.66f,
                ),
            ),
        )
    }
}

