package com.github.tvbox.osc.mobile.ui.library

import com.github.tvbox.osc.mobile.ui.anim.verticalEdgeFade

import com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.activity.compose.BackHandler
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained
import com.github.tvbox.osc.mobile.data.FavoriteItem
import com.github.tvbox.osc.mobile.data.HistoryItem
import com.github.tvbox.osc.mobile.data.LibraryViewModel
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.safeEndInset
import com.github.tvbox.osc.mobile.ui.adaptive.safeStartInset
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusTop
import com.github.tvbox.osc.mobile.ui.adaptive.standardPosterColumns
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel
import com.github.tvbox.osc.mobile.ui.settings.LibraryDisplayPrefs
import com.github.tvbox.osc.mobile.ui.settings.LibraryPosterRatio
import com.github.tvbox.osc.mobile.ui.settings.SettingsFormDialog
import com.github.tvbox.osc.mobile.ui.settings.SettingsTint
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay
import com.github.tvbox.osc.mobile.ui.wallpaper.LocalWallpaperBaseScheme
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBorder
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassFg
import com.github.tvbox.osc.mobile.ui.wallpaper.textColor
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText
import java.text.Collator
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sign

/*
 * 播放历史 / 我的收藏的「影院」版式：横屏、竖屏、平板、折叠屏都走这里，按窗口形状切两种主视觉。
 *
 * 一整页只有一条竖向滚动，从上到下：
 *   1. 主视觉（Hero）：整页铺一层焦点影片的海报氛围底（放大、强模糊、缓慢漂移），左边是大片名、
 *      看到第几集、进度、一颗大的「继续播放」；右边是带倒影、微微透视的海报叠层，后排是接下来几部，
 *      每 8 秒自动换一部，换片时海报叠层洗牌、整页氛围色一起换；点后排海报直接切过去，点前排就播放。
 *      往下滚时主视觉视差上移并淡出，顶栏渐渐长出底色。
 *   2. 横向货架：历史是「继续观看」宽卡（模糊海报做底 + 清晰海报 + 剩余时长 + 进度）；
 *      收藏是「片库」站源合集卡（三张海报扇形叠放），点了就按站源筛选。
 *   3. 工具条：筛选 / 排序 + 观看统计。
 *   4. 海报墙：按「今天 / 昨天 / 本周 / 近一个月 / 更早」分段，段头是大字日期。
 * 「管理」进入多选：海报右上角出勾选，底部浮出操作条（全选 / 删除），长按海报也能直接进入。
 * 顶栏的搜索按钮展开成输入框，按片名即时过滤；返回键先退出多选、再清空搜索。
 *
 * 竖屏（窗口高大于宽）：主视觉换成居中的「封面流」——当前那部海报居中、带倒影，前后两部向内侧倾斜
 * 露在两边，左右滑动或点两边的海报切换；片名、看到哪、进度、整行宽的主按钮在海报下面居中排开。
 * 工具条的筛选可横向滑动，统计挪到筛选下面一行；海报墙手机上三列、平板竖放按宽度加列。
 */

// ================================================================ 入口

@Composable
internal fun CinemaHistoryScreen(vm: LibraryViewModel, onOpenHistory: (HistoryItem) -> Unit, onOpenSetting: () -> Unit = {}) {
    val state by vm.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, vm) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.loadHistory()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.All) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var heroIndex by rememberSaveable { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var showWatchedStats by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<List<HistoryItem>>(emptyList()) }

    val all = remember(state.history) { state.history.sortedByDescending { it.updateTime }.distinctBy { it.key } }
    val watching = remember(all) { all.filter { it.inProgress } }
    // 主视觉先轮在看的，再补最近看过的
    val pool = remember(all, watching) { (watching + all.filterNot { it.inProgress }).take(HeroMax) }
    val heroAt = if (pool.isEmpty()) 0 else heroIndex.mod(pool.size)
    val searching = query.isNotBlank()
    val visible = remember(all, filter, query) { all.filter { filter.accept(it) && matches(it.vodInfo.name, query) } }
    val sections = remember(visible) { groupByDay(visible) { it.updateTime } }
    val heroVisible = LibraryDisplayPrefs.hero && pool.isNotEmpty() && !searching && filter == HistoryFilter.All && !editing
    // 数据晚到 / 清空搜索后主视觉才插到最前面：列表会按 key 停在原来那一项，这里拉回顶部让主视觉露出来
    var heroShown by rememberSaveable { mutableStateOf(heroVisible) }
    LaunchedEffect(heroVisible) {
        if (heroVisible && !heroShown) gridState.scrollToItem(0)
        heroShown = heroVisible
    }
    val toggle: (HistoryItem) -> Unit = { val k = it.key; selected = if (k in selected) selected - k else selected + k }
    val startEdit: (HistoryItem) -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        editing = true
        selected = setOf(it.key)
    }

    // 删掉的条目从选择里剔除；删空了自动退出管理
    LaunchedEffect(all) {
        val keys = all.mapTo(HashSet()) { it.key }
        selected = selected.filterTo(HashSet()) { it in keys }
        if (all.isEmpty()) editing = false
    }
    BackHandler(enabled = editing) { editing = false; selected = emptySet() }
    BackHandler(enabled = !editing && searching) { query = "" }

    CinemaScaffold(
        title = "播放历史",
        subtitle = when {
            editing -> if (selected.isEmpty()) "点选要删除的记录" else "已选 ${selected.size} 条记录"
            // 首进加载中别先说空话术，数据到了再决定空不空（与 isEmpty 同口径）
            all.isEmpty() && state.historyLoading -> "正在加载播放记录…"
            all.isEmpty() -> "看过的影片会按时间排在这里"
            else -> "${all.size} 条记录 · ${watching.size} 部在看"
        },
        ambient = if (!LibraryDisplayPrefs.ambient) null else if (heroVisible) pool[heroAt].vodInfo.pic else visible.firstOrNull()?.vodInfo?.pic,
        gridState = gridState,
        heroVisible = heroVisible,
        // 首进/切接口 loading 时不闪空状态，数据到了再决定空不空
        isEmpty = all.isEmpty() && !state.historyLoading,
        editing = editing,
        query = query,
        onQuery = { query = it },
        searchHint = "搜索看过的影片",
        onToggleEdit = { editing = !editing; selected = emptySet() },
        onClearAll = { confirmClear = true },
        selectedCount = selected.size,
        // 全选按可见 key 判定（筛选/搜索后已选里可能混着不可见项，按数量会误判）；
        // 全选只并入可见项、取消全选只移除可见项，不动不可见的已选
        allVisibleSelected = visible.isNotEmpty() && visible.all { it.key in selected },
        onSelectAll = {
            val visibleKeys = visible.mapTo(HashSet()) { it.key }
            selected = if (visibleKeys.isNotEmpty() && visibleKeys.all { it in selected }) {
                selected - visibleKeys
            } else {
                selected + visibleKeys
            }
        },
        onDeleteSelected = { pendingDelete = all.filter { it.key in selected } },
        onOpenSetting = onOpenSetting,
        empty = {
            Column(
                modifier = Modifier.horizontalSafePadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (LibraryDisplayPrefs.stats) {
                    // 无记录时没有筛选工具条，不再预留它的高度假装有：统计卡
                    // 直接贴在标题副标题下面（空状态顶距 topInset+4 之外只补
                    // 8dp），与有记录时内容从标题下自然开始的观感一致；
                    // 此前预留 54dp，副标题到卡约 65dp 空白（截图实证）。
                    Spacer(Modifier.height(8.dp))
                    StatStrip(listOf("累计观看" to formatWatched(state.totalWatchedMs)), expand = true, onClick = { showWatchedStats = true })
                    Spacer(Modifier.height(24.dp))
                } else {
                    Spacer(Modifier.height(EmptyTopReserve))
                }
                CinemaEmpty(Icons.Rounded.History, "还没有播放记录", "播放过的影片会出现在这里，\n下次一点就能从上次停下的地方接着看")
            }
        },
    ) { m ->
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(m.columns),
            modifier = Modifier.fillMaxSize().horizontalSafePadding()
                .verticalEdgeFade(gridState.canScrollBackward, gridState.canScrollForward),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = if (heroVisible) 0.dp else m.topInset + 4.dp, bottom = m.bottom),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (heroVisible) {
                item(key = "hero", span = FullSpan, contentType = "hero") {
                    CinemaHero(
                        m = m,
                        gridState = gridState,
                        pool = pool,
                        index = heroAt,
                        autoPlay = !editing && LibraryDisplayPrefs.heroAuto,
                        onIndex = { heroIndex = it },
                        keyOf = { it.key },
                        picOf = { it.vodInfo.pic },
                        nameOf = { it.vodInfo.name },
                        onOpenFront = { if (!editing) onOpenHistory(it) },
                        modifier = Modifier.bleed(16.dp),
                    ) { item ->
                        HistoryHeroInfo(item, m, watchedMs = state.watchedByVod[item.watchedKey] ?: 0L, onPlay = { onOpenHistory(item) }, onDelete = { pendingDelete = listOf(item) })
                    }
                }
            }
            if (LibraryDisplayPrefs.shelf && !searching && filter == HistoryFilter.All && watching.size >= 2) {
                item(key = "upnext", span = FullSpan, contentType = "shelf") {
                    Column(Modifier.bleed(16.dp)) {
                        SectionHeader("继续观看", "还没看完的", "${watching.size} 部", Modifier.padding(horizontal = m.gutter), top = 6.dp)
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(start = m.gutter, end = m.gutter, top = 2.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(if (m.compact) 12.dp else 16.dp),
                        ) {
                            items(watching, key = { "u:" + it.key }) { item ->
                                UpNextCard(item, m.compact, watchedMs = state.watchedByVod[item.watchedKey] ?: 0L, onClick = { if (editing) toggle(item) else onOpenHistory(item) })
                            }
                        }
                    }
                }
            }
            item(key = "toolbar", span = FullSpan, contentType = "toolbar") {
                val rawStats = remember(all, state.totalWatchedMs) {
                    val weekStart = System.currentTimeMillis() - 7 * 86_400_000L
                    val sourceCount = all.mapNotNull { it.sourceName?.takeIf { s -> s.isNotBlank() } }.distinct().size
                    listOfNotNull(
                        "本周看过" to "${all.count { it.updateTime >= weekStart }} 部",
                        "累计观看" to formatWatched(state.totalWatchedMs),
                        if (sourceCount > 0) "站源" to "$sourceCount 个" else null,
                    )
                }
                LibraryToolbar(m, top = if (heroVisible) 6.dp else 2.dp, stats = if (LibraryDisplayPrefs.stats) rawStats else emptyList(), showCompactStats = true, onStatsClick = { showWatchedStats = true }) {
                    SegmentRow(HistoryFilter.entries.map { it to "${it.label}  ${all.count(it.accept)}" }, filter, { filter = it })
                }
            }
            if (visible.isEmpty()) {
                item(key = "none", span = FullSpan) {
                    // 首进加载中不闪「没有记录」：与空状态同一占位高度，到了再换
                    if (all.isEmpty() && state.historyLoading) LibraryLoading()
                    else NoResults(if (searching) "没有找到「${query.trim()}」" else "这个筛选下没有记录")
                }
            }
            sections.forEach { section ->
                item(key = "h:" + section.label, span = FullSpan, contentType = "header") {
                    SectionHeader(section.label, section.hint, "${section.items.size} 部")
                }
                items(section.items, key = { "r:" + it.key }, contentType = { "poster" }) { item ->
                    val finished = item.hasProgress && !item.inProgress
                    PosterCard(
                        pic = item.vodInfo.pic,
                        name = item.vodInfo.name,
                        title = clean(item.vodInfo.name),
                        meta = listOfNotNull(item.watchedText?.let { clean(it) }, formatRelativeTime(item.updateTime)).joinToString(" · "),
                        subMeta = state.watchedByVod[item.watchedKey]?.takeIf { it > 0 }?.let { "看了 ${formatWatched(it)}" } ?: "",
                        // 同排卡片统一预留「看了多久」一行，有无账本不再一高一矮
                        reserveSubMeta = true,
                        posterRatio = m.posterRatio,
                        editing = editing,
                        selected = item.key in selected,
                        onClick = { if (editing) toggle(item) else onOpenHistory(item) },
                        onLongClick = { if (editing) toggle(item) else startEdit(item) },
                        // 条目不淡入淡出（与首页/搜索一致）：进页/回前台重拉时直接清晰落位，只留位移
                        modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = AppMotion.itemPlacementSpec(), fadeOutSpec = null),
                    ) {
                        if (finished) {
                            GlassBadge("已看完", Icons.Rounded.Check, Modifier.align(Alignment.TopStart).padding(8.dp))
                        } else if (item.hasProgress && item.progressRatio >= 0.01f) {
                            Box(
                                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(46.dp)
                                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.62f)))),
                            )
                            Row(
                                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.weight(1f)) {
                                    ProgressBar(item.progressRatio, MaterialTheme.colorScheme.primary, 3.5.dp, track = Color.White.copy(alpha = 0.28f))
                                }
                                Spacer(Modifier.width(8.dp))
                                Text("${(item.progressRatio * 100).toInt()}%", fontSize = AppType.Caption, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }

    ConfirmWide(
        visible = confirmClear,
        title = "清空播放历史",
        message = "当前接口的 ${all.size} 条记录都会删除，续播位置也一起清掉。此操作不能撤销。",
        confirm = "全部清空",
        onDismiss = { confirmClear = false },
        onConfirm = {
            confirmClear = false
            editing = false
            selected = emptySet()
            vm.clearHistory()
        },
    )
    WatchedStatsDialog(
        visible = showWatchedStats,
        totalMs = state.totalWatchedMs,
        rows = remember(all, state.watchedByVod) {
            all.map { clean(it.vodInfo.name) to (state.watchedByVod[it.watchedKey] ?: 0L) }
                .sortedByDescending { it.second }
        },
        onDismiss = { showWatchedStats = false },
        onClear = { vm.clearWatchStats() },
    )
    val targets = rememberRetained(pendingDelete.takeIf { it.isNotEmpty() })
    if (targets != null) {
        ConfirmWide(
            visible = pendingDelete.isNotEmpty(),
            title = if (targets.size == 1) "删除这条记录" else "删除 ${targets.size} 条记录",
            message = if (targets.size == 1) "「${clean(targets[0].vodInfo.name)}」的播放记录和续播位置会一起删除。"
            else "选中的 ${targets.size} 条播放记录和续播位置会一起删除。",
            confirm = "删除",
            onDismiss = { pendingDelete = emptyList() },
            onConfirm = {
                targets.forEach { vm.deleteHistory(it) }
                selected = selected - targets.mapTo(HashSet()) { it.key }
                pendingDelete = emptyList()
            },
        )
    }
}

@Composable
internal fun CinemaFavoriteScreen(vm: LibraryViewModel, onOpenItem: (VodItem) -> Unit, onOpenSetting: () -> Unit = {}) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadFavorites() }
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    var source by rememberSaveable { mutableStateOf<String?>(null) }
    var byName by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var heroIndex by rememberSaveable { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<List<FavoriteItem>>(emptyList()) }

    val all = remember(state.favorites) { state.favorites.sortedByDescending { it.updateTime } }
    val sources = remember(all) {
        all.groupBy { it.sourceLabel }.map { (name, items) -> SourceGroup(name, items) }.sortedByDescending { it.items.size }
    }
    // 筛选的站源被删光了就回到全部
    LaunchedEffect(sources) { if (source != null && sources.none { it.name == source }) source = null }
    val collator = remember { Collator.getInstance(Locale.CHINA) }
    val searching = query.isNotBlank()
    val visible = remember(all, source, byName, query) {
        all.filter { (source == null || it.sourceLabel == source) && matches(it.name, query) }
            .let { list -> if (byName) list.sortedWith(compareBy(collator) { f: FavoriteItem -> clean(f.name) }) else list }
    }
    val sections = remember(visible, byName) {
        if (byName) listOf(DaySection("", "", visible)) else groupByDay(visible) { it.updateTime }
    }
    val pool = remember(all) { all.take(HeroMax) }
    val freshKeys = remember(all) {
        val now = System.currentTimeMillis()
        all.take(3).filter { now - it.updateTime < 3 * 86_400_000L }.mapTo(HashSet()) { it.key }
    }
    val heroAt = if (pool.isEmpty()) 0 else heroIndex.mod(pool.size)
    val heroVisible = LibraryDisplayPrefs.hero && pool.isNotEmpty() && !searching && source == null && !editing
    // 数据晚到 / 清空搜索后主视觉才插到最前面：列表会按 key 停在原来那一项，这里拉回顶部让主视觉露出来
    var heroShown by rememberSaveable { mutableStateOf(heroVisible) }
    LaunchedEffect(heroVisible) {
        if (heroVisible && !heroShown) gridState.scrollToItem(0)
        heroShown = heroVisible
    }
    val open: (FavoriteItem) -> Unit = { onOpenItem(it.vodItem) }
    val toggle: (FavoriteItem) -> Unit = { val k = it.key; selected = if (k in selected) selected - k else selected + k }
    val startEdit: (FavoriteItem) -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        editing = true
        selected = setOf(it.key)
    }

    LaunchedEffect(all) {
        val keys = all.mapTo(HashSet()) { it.key }
        selected = selected.filterTo(HashSet()) { it in keys }
        if (all.isEmpty()) editing = false
    }
    BackHandler(enabled = editing) { editing = false; selected = emptySet() }
    BackHandler(enabled = !editing && searching) { query = "" }

    CinemaScaffold(
        title = "我的收藏",
        subtitle = when {
            editing -> if (selected.isEmpty()) "点选要移除的影片" else "已选 ${selected.size} 部"
            all.isEmpty() && state.favoritesLoading -> "正在加载收藏…"
            all.isEmpty() -> "在详情页点按爱心，喜欢的影片会出现在这里"
            else -> "${all.size} 部影片 · 来自 ${sources.size} 个站源"
        },
        ambient = if (!LibraryDisplayPrefs.ambient) null else if (heroVisible) pool[heroAt].pic else visible.firstOrNull()?.pic,
        gridState = gridState,
        heroVisible = heroVisible,
        isEmpty = all.isEmpty() && !state.favoritesLoading,
        editing = editing,
        query = query,
        onQuery = { query = it },
        searchHint = "搜索收藏的影片",
        onToggleEdit = { editing = !editing; selected = emptySet() },
        onClearAll = { confirmClear = true },
        selectedCount = selected.size,
        // 全选按可见 key 判定（筛选/搜索后已选里可能混着不可见项，按数量会误判）；
        // 全选只并入可见项、取消全选只移除可见项，不动不可见的已选
        allVisibleSelected = visible.isNotEmpty() && visible.all { it.key in selected },
        onSelectAll = {
            val visibleKeys = visible.mapTo(HashSet()) { it.key }
            selected = if (visibleKeys.isNotEmpty() && visibleKeys.all { it in selected }) {
                selected - visibleKeys
            } else {
                selected + visibleKeys
            }
        },
        onDeleteSelected = { pendingDelete = all.filter { it.key in selected } },
        onOpenSetting = onOpenSetting,
        empty = {
            // 与历史空状态同一逻辑：靠上并预留同高顶距，不整屏居中
            Column(
                modifier = Modifier.horizontalSafePadding().padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(EmptyTopReserve))
                CinemaEmpty(Icons.Rounded.FavoriteBorder, "还没有收藏", "在详情页点按爱心，\n喜欢的影片会收进这面海报墙")
            }
        },
    ) { m ->
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(m.columns),
            modifier = Modifier.fillMaxSize().horizontalSafePadding()
                .verticalEdgeFade(gridState.canScrollBackward, gridState.canScrollForward),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = if (heroVisible) 0.dp else m.topInset + 4.dp, bottom = m.bottom),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (heroVisible) {
                item(key = "hero", span = FullSpan, contentType = "hero") {
                    CinemaHero(
                        m = m,
                        gridState = gridState,
                        pool = pool,
                        index = heroAt,
                        autoPlay = !editing && LibraryDisplayPrefs.heroAuto,
                        onIndex = { heroIndex = it },
                        keyOf = { it.key },
                        picOf = { it.pic },
                        nameOf = { it.name },
                        onOpenFront = { if (!editing) open(it) },
                        modifier = Modifier.bleed(16.dp),
                    ) { item ->
                        FavoriteHeroInfo(item, all.size, m, onOpen = { open(item) }, onDelete = { pendingDelete = listOf(item) })
                    }
                }
            }
            if (LibraryDisplayPrefs.shelf && !searching && sources.size >= 2) {
                item(key = "sources", span = FullSpan, contentType = "shelf") {
                    Column(Modifier.bleed(16.dp)) {
                        SectionHeader("片库", "按站源浏览", "${sources.size} 个站源", Modifier.padding(horizontal = m.gutter), top = 6.dp)
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(start = m.gutter, end = m.gutter, top = 2.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item(key = "all") {
                                CollectionCard("全部收藏", all.size, all.take(3).map { it.pic }, source == null, m.compact) { source = null }
                            }
                            items(sources, key = { "s:" + it.name }) { g ->
                                CollectionCard(g.name, g.items.size, g.items.take(3).map { it.pic }, source == g.name, m.compact) {
                                    source = if (source == g.name) null else g.name
                                }
                            }
                        }
                    }
                }
            }
            item(key = "toolbar", span = FullSpan, contentType = "toolbar") {
                val rawStats = remember(all, sources) {
                    val monthStart = System.currentTimeMillis() - 30 * 86_400_000L
                    listOf(
                        "收藏" to "${all.size} 部",
                        "近 30 天新增" to "${all.count { it.updateTime >= monthStart }} 部",
                        "站源" to "${sources.count { it.name != "未知站源" }.coerceAtLeast(1)} 个",
                    )
                }
                LibraryToolbar(m, top = if (heroVisible) 6.dp else 2.dp, stats = if (LibraryDisplayPrefs.stats) rawStats else emptyList()) {
                    SegmentRow(listOf(false to "最近添加", true to "按名称"), byName, { byName = it })
                    source?.let { s ->
                        Spacer(Modifier.width(12.dp))
                        ClosableChip(s) { source = null }
                    }
                }
            }
            if (visible.isEmpty()) {
                item(key = "none", span = FullSpan) {
                    if (all.isEmpty() && state.favoritesLoading) LibraryLoading()
                    else NoResults(if (searching) "没有找到「${query.trim()}」" else "这个站源下没有收藏")
                }
            }
            sections.forEach { section ->
                if (section.label.isNotEmpty()) {
                    item(key = "h:" + section.label, span = FullSpan, contentType = "header") {
                        SectionHeader(section.label, section.hint, "${section.items.size} 部")
                    }
                }
                items(section.items, key = { it.key }, contentType = { "poster" }) { item ->
                    // 「新」只标最近加的三部（且在三天内），全是新的时不满屏都是角标
                    val fresh = item.key in freshKeys
                    PosterCard(
                        pic = item.pic,
                        name = item.name,
                        title = clean(item.name),
                        meta = listOfNotNull(item.knownSource, formatRelativeTime(item.updateTime)).joinToString(" · "),
                        posterRatio = m.posterRatio,
                        editing = editing,
                        selected = item.key in selected,
                        onClick = { if (editing) toggle(item) else open(item) },
                        onLongClick = { if (editing) toggle(item) else startEdit(item) },
                        // 条目不淡入淡出（与首页/搜索一致）：进页/回前台重拉时直接清晰落位，只留位移
                        modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = AppMotion.itemPlacementSpec(), fadeOutSpec = null),
                    ) {
                        if (fresh && !editing) AccentBadge("新", Modifier.align(Alignment.TopStart).padding(8.dp))
                    }
                }
            }
        }
    }

    ConfirmWide(
        visible = confirmClear,
        title = "清空收藏",
        message = "全部 ${all.size} 部收藏都会移除。此操作不能撤销。",
        confirm = "全部清空",
        onDismiss = { confirmClear = false },
        onConfirm = {
            confirmClear = false
            editing = false
            selected = emptySet()
            vm.clearFavorites()
        },
    )
    val targets = rememberRetained(pendingDelete.takeIf { it.isNotEmpty() })
    if (targets != null) {
        ConfirmWide(
            visible = pendingDelete.isNotEmpty(),
            title = if (targets.size == 1) "取消收藏" else "移除 ${targets.size} 部收藏",
            message = if (targets.size == 1) "把「${clean(targets[0].name)}」从收藏里移除？" else "选中的 ${targets.size} 部影片会从收藏里移除。",
            confirm = "移除",
            onDismiss = { pendingDelete = emptyList() },
            onConfirm = {
                targets.forEach { vm.deleteFavorite(it) }
                selected = selected - targets.mapTo(HashSet()) { it.key }
                pendingDelete = emptyList()
            },
        )
    }
}

// ================================================================ 骨架

private const val HeroMax = 6
private const val HeroIntervalMs = 8000
private val TopBarHeight = 64.dp
/** 历史（无统计卡时）/收藏空状态文案的共用顶距：靠上但不贴标题栏（此前 56dp 与统计卡预留同病，副标题下大片空白） */
private val EmptyTopReserve = 20.dp
private val FullSpan: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

/** 版式尺寸：按窗口高度定主视觉高度，矮屏（手机横放）走紧凑档 */
@Immutable
private data class CinemaMetrics(
    val topInset: Dp,
    val heroHeight: Dp,
    val gutter: Dp,
    val compact: Boolean,
    /** 主视觉够高：片名两行、显示简介和标签 */
    val tall: Boolean,
    /** 竖屏：封面流主视觉 + 居中信息 */
    val portrait: Boolean,
    /** 竖屏封面流的海报高度（横屏按 heroHeight 算） */
    val posterHeight: Dp,
    /** 海报墙列数：与首页同一规则（standardPosterColumns 按内容宽），边距 16、间距 12 全档一致 */
    val columns: Int,
    /** 海报墙比例（竖版/1.49/横版），顶栏按钮与设置同一状态 */
    val posterRatio: LibraryPosterRatio,
    val bottom: Dp,
)

@Composable
private fun CinemaScaffold(
    title: String,
    subtitle: String,
    ambient: String?,
    gridState: LazyGridState,
    heroVisible: Boolean,
    isEmpty: Boolean,
    editing: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    searchHint: String,
    onToggleEdit: () -> Unit,
    onClearAll: () -> Unit,
    selectedCount: Int,
    allVisibleSelected: Boolean,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onOpenSetting: (() -> Unit)? = null,
    empty: @Composable () -> Unit,
    content: @Composable (CinemaMetrics) -> Unit,
) {
    // 壁纸开着时与首页/设置同一张壁纸：不套原主题、不画实底、不叠海报氛围底；
    // 壁纸关着时整页自己画底，海报氛围底才有统一的底色可压
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val onWallpaper = wallpaper.isActive
    val themed: @Composable () -> Unit = {
        if (onWallpaper) CinemaScaffoldBody(title, subtitle, ambient, gridState, heroVisible, isEmpty, editing, query, onQuery, searchHint, onToggleEdit, onClearAll, selectedCount, allVisibleSelected, onSelectAll, onDeleteSelected, onOpenSetting, empty, content, onWallpaper = true)
        else BaseThemeOverlay {
            CinemaScaffoldBody(title, subtitle, ambient, gridState, heroVisible, isEmpty, editing, query, onQuery, searchHint, onToggleEdit, onClearAll, selectedCount, allVisibleSelected, onSelectAll, onDeleteSelected, onOpenSetting, empty, content, onWallpaper = false)
        }
    }
    themed()
}

@Composable
private fun CinemaScaffoldBody(
    title: String,
    subtitle: String,
    ambient: String?,
    gridState: LazyGridState,
    heroVisible: Boolean,
    isEmpty: Boolean,
    editing: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    searchHint: String,
    onToggleEdit: () -> Unit,
    onClearAll: () -> Unit,
    selectedCount: Int,
    allVisibleSelected: Boolean,
    onSelectAll: () -> Unit,
    onDeleteSelected: () -> Unit,
    onOpenSetting: (() -> Unit)?,
    empty: @Composable () -> Unit,
    content: @Composable (CinemaMetrics) -> Unit,
    onWallpaper: Boolean,
) {
    run {
        val scheme = MaterialTheme.colorScheme
        val density = LocalDensity.current
        val statusTop = stableStatusTop()
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        BoxWithConstraints(Modifier.fillMaxSize().background(if (onWallpaper) Color.Transparent else scheme.background)) {
            val topInset = statusTop + TopBarHeight
            val portrait = maxHeight > maxWidth
            // 海报墙内容宽：扣掉左右安全区和统一的 16 边距，与首页同一列数规则
            val gridContentWidth = (maxWidth - safeStartInset() - safeEndInset() - 32.dp).value.toInt().coerceAtLeast(0)
            // 比例越宽列数收得越多（手机竖版 3 列，1.49 与横版 2 列），卡片不至于太小；
            // 状态放骨架层，顶栏按钮切换即时重排，写回与设置同一键
            var posterRatio by remember { mutableStateOf(LibraryDisplayPrefs.posterRatio) }
            val posterColumns = when (posterRatio) {
                LibraryPosterRatio.Portrait -> standardPosterColumns(gridContentWidth)
                LibraryPosterRatio.Wide149 ->
                    maxOf(2, kotlin.math.round(standardPosterColumns(gridContentWidth) / 1.25f).toInt())
                LibraryPosterRatio.Landscape ->
                    maxOf(2, kotlin.math.round(standardPosterColumns(gridContentWidth) / 1.5f).toInt())
            }
            val m = remember(topInset, maxWidth, maxHeight, navBottom, gridContentWidth, posterColumns, posterRatio) {
                if (portrait) {
                    // 竖屏：手机三列海报墙；平板竖放海报更大、列更多
                    val narrow = maxWidth < 600.dp
                    val poster = minOf(maxWidth * (if (narrow) 0.50f else 0.40f) * 1.5f, (maxHeight - topInset) * 0.36f)
                        .coerceIn(180.dp, 480.dp)
                    CinemaMetrics(
                        topInset = topInset,
                        heroHeight = poster + 300.dp,
                        gutter = if (narrow) 16.dp else 32.dp,
                        compact = narrow,
                        tall = false,
                        portrait = true,
                        posterHeight = poster,
                        columns = posterColumns,
                        posterRatio = posterRatio,
                        bottom = navBottom + 112.dp,
                    )
                } else {
                    val hero = ((maxHeight - topInset) * 0.72f).coerceIn(250.dp, 540.dp)
                    val compact = hero < 340.dp || maxWidth < 760.dp
                    CinemaMetrics(
                        topInset = topInset,
                        heroHeight = hero,
                        gutter = if (compact) 24.dp else 40.dp,
                        compact = compact,
                        tall = hero >= 460.dp,
                        portrait = false,
                        posterHeight = hero * (if (compact) 0.74f else 0.72f),
                        columns = posterColumns,
                        posterRatio = posterRatio,
                        bottom = navBottom + 112.dp,
                    )
                }
            }
            val hero = m.heroHeight
            val thresholdPx = with(density) { if (heroVisible) (hero * 0.6f).toPx() else 56.dp.toPx() }
            val collapse = remember(gridState, thresholdPx) {
                derivedStateOf {
                    if (gridState.firstVisibleItemIndex > 0) 1f
                    else (gridState.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
                }
            }

            if (!onWallpaper) AmbientBackdrop(ambient, collapse, m.portrait)
            if (isEmpty) {
                // 空状态与有内容时同一顶距靠上（网格 contentPadding top = topInset + 4），
                // 不再整屏居中，也不预留不存在的工具条高度：统计卡/空文案
                // 直接从标题下开始，收藏同理，不一个靠上一个居中
                Box(Modifier.fillMaxSize().padding(top = topInset + 4.dp), contentAlignment = Alignment.TopCenter) { empty() }
            } else {
                content(m)
            }
            CinemaTopBar(
                title = title,
                subtitle = subtitle,
                collapse = collapse,
                editing = editing,
                showTools = !isEmpty,
                query = query,
                onQuery = onQuery,
                searchHint = searchHint,
                compact = m.compact,
                portrait = m.portrait,
                gutter = m.gutter,
                statusTop = statusTop,
                onToggleEdit = onToggleEdit,
                onClearAll = onClearAll,
                posterRatio = posterRatio,
                onCyclePosterRatio = {
                    val entries = LibraryPosterRatio.entries
                    posterRatio = entries[(posterRatio.ordinal + 1) % entries.size]
                    LibraryDisplayPrefs.posterRatio = posterRatio
                },
                onWallpaper = onWallpaper,
                onOpenSetting = onOpenSetting,
            )
            SelectionDock(
                visible = editing && !isEmpty,
                count = selectedCount,
                allVisibleSelected = allVisibleSelected,
                onSelectAll = onSelectAll,
                onDelete = onDeleteSelected,
            )
        }
    }
}

/** 氛围底：焦点影片的海报放大、强模糊、静态铺满整页，再压一层底色；换片时整页一起换色。
 * 不再无限漂移：整屏 80dp 模糊逐帧重绘在滚走/被详情盖住时也停不下来，纯耗电。 */
@Composable
private fun AmbientBackdrop(pic: String?, collapse: State<Float>, portrait: Boolean) {
    // 氛围关/无图：整层不画。否则下面的渐变与主题色光晕照样铺满，
    // 历史/收藏顶部会残留一层染色，和设置页的纯净底色不一致。
    if (pic.isNullOrBlank()) return
    val scheme = MaterialTheme.colorScheme
    val bg = scheme.background
    val accent = scheme.primary
    val dark = bg.luminance() < 0.4f
    // 氛围换图归速度总闸：关=直接换色；时长走中档，不再 900ms 长淡入
    // （进页时氛围底长时间半透明叠在实底上，整页像先模糊再清晰）
    Crossfade(targetState = pic, animationSpec = tween(AppMotion.Duration), label = "ambient") { url ->
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = rememberPicModel(url, sizePx = 120),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        // 原漂移中位缩放，静态定格
                        scaleX = 1.23f
                        scaleY = 1.23f
                        alpha = 1f
                    }
                    .blur(80.dp),
            )
        }
    }
    Box(
        Modifier.fillMaxSize().drawBehind {
            if (portrait) {
                // 竖屏：海报那一截透出氛围色，往下到片名处压暗托字，再到海报墙变成实底
                drawRect(bg.copy(alpha = if (dark) 0.32f else 0.24f))
                drawRect(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.30f),
                        0.18f to Color.Transparent,
                        0.40f to bg.copy(alpha = 0.40f),
                        0.62f to bg.copy(alpha = 0.86f),
                        0.80f to bg,
                        1f to bg,
                    ),
                )
            } else {
                // 底色整体压一层 + 左侧加重托住片名 + 往下渐变成实底托住海报墙
                drawRect(bg.copy(alpha = if (dark) 0.30f else 0.20f))
                drawRect(
                    Brush.horizontalGradient(
                        0f to bg.copy(alpha = if (dark) 0.70f else 0.74f),
                        0.42f to bg.copy(alpha = if (dark) 0.30f else 0.34f),
                        0.70f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.25f),
                        0.30f to Color.Transparent,
                        0.62f to bg.copy(alpha = 0.55f),
                        0.85f to bg.copy(alpha = 0.92f),
                        1f to bg,
                    ),
                )
            }
            drawRect(
                Brush.radialGradient(
                    listOf(accent.copy(alpha = if (dark) 0.14f else 0.08f), Color.Transparent),
                    center = if (portrait) Offset(size.width * 0.5f, size.height * 0.20f) else Offset(size.width * 0.80f, size.height * 0.16f),
                    radius = size.maxDimension * (if (portrait) 0.42f else 0.55f),
                ),
            )
            // 滚下去以后氛围底再暗一档，海报墙更清楚
            val c = collapse.value
            if (c > 0f) drawRect(bg.copy(alpha = 0.45f * c))
        },
    )
}

@Composable
private fun BoxScope.CinemaTopBar(
    title: String,
    subtitle: String,
    collapse: State<Float>,
    editing: Boolean,
    showTools: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    searchHint: String,
    compact: Boolean,
    portrait: Boolean,
    gutter: Dp,
    statusTop: Dp,
    onToggleEdit: () -> Unit,
    onClearAll: () -> Unit,
    posterRatio: LibraryPosterRatio,
    onCyclePosterRatio: () -> Unit,
    onWallpaper: Boolean = false,
    onOpenSetting: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val bg = scheme.background
    Box(
        Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .height(statusTop + TopBarHeight)
            .drawBehind {
                // 底色连状态栏那一截一起盖住，滚上去的海报不会从状态栏底下透出来。
                // 不画底部分隔线（下滑时那条横线不要，标题与内容重叠是既定版式）。
                // 壁纸激活时不画实底（bg 的 RGB 保留、alpha 拉回会整块盖住壁纸）
                val a = collapse.value
                if (a > 0f && !onWallpaper) drawRect(bg.copy(alpha = 0.97f * a))
            }
            .padding(top = statusTop),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(TopBarHeight)
                .horizontalSafePadding()
                .padding(start = gutter, end = gutter - 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            var searchOpen by rememberSaveable { mutableStateOf(query.isNotEmpty()) }
            val keyboard = LocalSoftwareKeyboardController.current
            // 搜索展开状态只在顶栏里，父级原先只按“有关键词”拦截返回：
            // 空关键词展开时返回直接落到根层切回首页，有关键词时也只是清空、输入框还开着。
            // 这里按展开状态拦截（与设置搜索一致），返回一次收起并清空，停留在本页；
            // 管理模式下搜索框不显示，不抢退出管理的返回。
            BackHandler(enabled = searchOpen && showTools && !editing) {
                searchOpen = false
                onQuery("")
                keyboard?.hide()
            }
            val searchWidth by animateDpAsState(
                if (searchOpen) (if (compact) 220.dp else 280.dp) else 44.dp,
                AppMotion.spec(),
                label = "searchW",
            )
            // 竖屏屏宽不够：搜索展开时收起标题，输入框占满中间
            val searchFills = portrait && searchOpen && showTools && !editing
            if (searchFills) {
                SearchPill(query, onQuery, searchHint, true, { searchOpen = it }, Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                PosterOrientationButton(posterRatio, onCyclePosterRatio)
                Spacer(Modifier.width(8.dp))
                LibraryPill("管理", onToggleEdit, LibraryPillStyle.Glass)
            } else {
                // 标题顶对齐状态栏下 12dp，与设置页一级标题同一距离（原两行块居中约 10dp）
                Column(Modifier.weight(1f).align(Alignment.Top).padding(top = 12.dp)) {
                    Text(title, fontSize = AppType.Display, fontWeight = FontWeight.SemiBold, color = scheme.onBackground, letterSpacing = (-0.3).sp, maxLines = 1)
                    AnimatedContent(
                        targetState = subtitle,
                        transitionSpec = { AppMotion.softFade() },
                        label = "subtitle",
                    ) { text ->
                        Text(text, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (showTools) {
                    AnimatedContent(
                        targetState = editing,
                        transitionSpec = { AppMotion.softFade() },
                        label = "topTools",
                    ) { edit ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (edit) {
                                LibraryPill("清空全部", onClearAll, LibraryPillStyle.DangerGhost)
                                Spacer(Modifier.width(8.dp))
                                LibraryPill("完成", onToggleEdit, LibraryPillStyle.Filled)
                            } else {
                                SearchPill(query, onQuery, searchHint, searchOpen, { searchOpen = it }, Modifier.width(searchWidth))
                                Spacer(Modifier.width(8.dp))
                                PosterOrientationButton(posterRatio, onCyclePosterRatio)
                                Spacer(Modifier.width(8.dp))
                                LibraryPill("管理", onToggleEdit, LibraryPillStyle.Glass)
                                if (onOpenSetting != null) {
                                    Spacer(Modifier.width(8.dp))
                                    GlassIconButton(Icons.Rounded.Settings, "历史与收藏设置", onOpenSetting)
                                }
                            }
                        }
                    }
                } else if (onOpenSetting != null) {
                    // 空历史没有搜索/管理，设置入口仍留着，方便先调版式
                    GlassIconButton(Icons.Rounded.Settings, "历史与收藏设置", onOpenSetting)
                }
            }
        }
    }
}

/** 多选时底部浮出的操作条 */
@Composable
private fun BoxScope.SelectionDock(visible: Boolean, count: Int, allVisibleSelected: Boolean, onSelectAll: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val buttonScale = libraryButtonScale()
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 92.dp),
        enter = slideInVertically(AppMotion.spec()) { it * 2 } + fadeIn(AppMotion.spec()),
        exit = slideOutVertically(AppMotion.spec()) { it * 2 } + fadeOut(AppMotion.spec()),
    ) {
        Row(
            Modifier
                .shadow(28.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.45f))
                .clip(CircleShape)
                .background(wallpaperGlassBrush(scheme.surfaceContainerHigh, buttonScale))
                .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle), buttonScale), CircleShape)
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(targetState = count, transitionSpec = { AppMotion.softFade() }, label = "dockCount") { c ->
                Text(
                    if (c == 0) "点选海报" else "已选 $c 项",
                    fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = scheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            LibraryPill(if (allVisibleSelected) "取消全选" else "全选", onSelectAll, LibraryPillStyle.Glass)
            Spacer(Modifier.width(4.dp))
            LibraryPill("删除", onDelete, LibraryPillStyle.Danger, enabled = count > 0)
        }
    }
}

// ================================================================ 主视觉

@Composable
private fun <T> CinemaHero(
    m: CinemaMetrics,
    gridState: LazyGridState,
    pool: List<T>,
    index: Int,
    autoPlay: Boolean,
    onIndex: (Int) -> Unit,
    keyOf: (T) -> String,
    picOf: (T) -> String?,
    nameOf: (T) -> String?,
    onOpenFront: (T) -> Unit,
    modifier: Modifier = Modifier,
    info: @Composable (T) -> Unit,
) {
    val density = LocalDensity.current
    val heroH = m.topInset + m.heroHeight
    val heroPx = with(density) { heroH.toPx() }
    val progress = remember { Animatable(0f) }
    val latestOnIndex by rememberUpdatedState(onIndex)
    // 自动轮换：圆点里的进度条走满就换下一部；管理模式下停住
    LaunchedEffect(index, autoPlay, pool.size, AppMotion.Duration) {
        // 速度关：主视觉不自动轮换，停在当前一张（手动滑动照常）
        if (!autoPlay || pool.size < 2 || AppMotion.speedOff) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(HeroIntervalMs, easing = LinearEasing))
        latestOnIndex((index + 1) % pool.size)
    }
    // 整块主视觉都能左右滑动换片（竖直方向照常滚动页面）
    val n = pool.size
    val swipe = modifier.heroSwipe { d -> if (n > 1) latestOnIndex(((index + d) % n + n) % n) }
    if (m.portrait) {
        PortraitHero(m, gridState, pool, index, progress, onIndex, keyOf, picOf, nameOf, onOpenFront, swipe, info)
    } else {
        LandscapeHero(m, gridState, heroH, heroPx, pool, index, progress, onIndex, keyOf, picOf, nameOf, onOpenFront, swipe, info)
    }
}

@Composable
private fun <T> LandscapeHero(
    m: CinemaMetrics,
    gridState: LazyGridState,
    heroH: Dp,
    heroPx: Float,
    pool: List<T>,
    index: Int,
    progress: Animatable<Float, AnimationVector1D>,
    onIndex: (Int) -> Unit,
    keyOf: (T) -> String,
    picOf: (T) -> String?,
    nameOf: (T) -> String?,
    onOpenFront: (T) -> Unit,
    modifier: Modifier,
    info: @Composable (T) -> Unit,
) {
    val posterH = m.posterHeight
    val reflection = posterH * (if (m.compact) 0.12f else 0.20f)
    Box(
        modifier
            .fillMaxWidth()
            .height(heroH)
            .clipToBounds(),
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // 视差：内容比页面滚得慢、在主视觉框里往下沉并淡出，框外的部分裁掉，不会压到下面的工具条
                    val off = if (gridState.firstVisibleItemIndex == 0) gridState.firstVisibleItemScrollOffset.toFloat() else heroPx
                    translationY = off * 0.45f
                    alpha = (1f - off / (heroPx * 0.62f)).coerceIn(0f, 1f)
                }
                .padding(start = m.gutter, end = m.gutter, top = m.topInset, bottom = if (m.compact) 4.dp else 12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // 轮换圆点和主按钮同一行、贴在文字区右下角，不再单独占一行高度
            Box(Modifier.weight(1f).padding(end = if (m.compact) 20.dp else 48.dp, bottom = reflection + 8.dp)) {
                AnimatedContent(
                    targetState = pool[index],
                    contentKey = { keyOf(it) },
                    transitionSpec = {
                        (fadeIn(AppMotion.spec()) + slideInVertically(AppMotion.spec()) { it / 12 }) togetherWith
                            fadeOut(AppMotion.microSpec())
                    },
                    label = "heroInfo",
                ) { item -> info(item) }
                if (pool.size > 1) {
                    Box(Modifier.align(Alignment.BottomEnd).height(if (m.compact) 44.dp else 54.dp), contentAlignment = Alignment.Center) {
                        HeroDots(pool.size, index, progress, onIndex)
                    }
                }
            }
            PosterStack(pool, index, keyOf, picOf, nameOf, posterH, reflection, onSelect = onIndex, onOpenFront = onOpenFront)
        }
    }
}

/**
 * 竖屏主视觉：上面是封面流（当前海报居中，前后两部向内侧倾斜露在两边，左右滑动切换），
 * 下面片名、进度、主按钮居中排开，最底下是轮换圆点。
 */
@Composable
private fun <T> PortraitHero(
    m: CinemaMetrics,
    gridState: LazyGridState,
    pool: List<T>,
    index: Int,
    progress: Animatable<Float, AnimationVector1D>,
    onIndex: (Int) -> Unit,
    keyOf: (T) -> String,
    picOf: (T) -> String?,
    nameOf: (T) -> String?,
    onOpenFront: (T) -> Unit,
    modifier: Modifier,
    info: @Composable (T) -> Unit,
) {
    var heroPx by remember { mutableIntStateOf(1) }
    val n = pool.size
    Box(
        modifier
            .fillMaxWidth()
            .onSizeChanged { heroPx = it.height.coerceAtLeast(1) }
            .clipToBounds(),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val off = if (gridState.firstVisibleItemIndex == 0) gridState.firstVisibleItemScrollOffset.toFloat() else heroPx.toFloat()
                    translationY = off * 0.45f
                    alpha = (1f - off / (heroPx * 0.62f)).coerceIn(0f, 1f)
                }
                .padding(top = m.topInset + 4.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            CoverFlow(
                pool = pool,
                index = index,
                keyOf = keyOf,
                picOf = picOf,
                nameOf = nameOf,
                posterHeight = m.posterHeight,
                reflection = m.posterHeight * 0.12f,
                onSelect = onIndex,
                onOpenFront = onOpenFront,
            )
            Spacer(Modifier.height(8.dp))
            // 只组合当前一张信息卡。旧写法把六张全组合+全测量、只画当前一张，
            // 每张里的 Eyebrow 脉冲等无限动画也跟着白跑五份。
            // 高度稳定靠「记住见过的最高一张」：当前卡底对齐，矮卡不顶动下面的网格；
            // 代价是首轮轮换到更高的一张时高度会长一次（之后不再动），换池子/版式重置。
            var reservedPx by remember(pool, m) { mutableIntStateOf(0) }
            val density = LocalDensity.current
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = m.gutter)
                    .heightIn(min = with(density) { reservedPx.toDp() }),
                contentAlignment = Alignment.BottomCenter,
            ) {
                key(keyOf(pool[index])) {
                    Box(Modifier.onSizeChanged { if (it.height > reservedPx) reservedPx = it.height }) {
                        info(pool[index])
                    }
                }
            }
            if (n > 1) {
                // 圆点触摸区已含上下留白，不再叠 spacer 把主视觉撑高
                HeroDots(n, index, progress, onIndex)
            }
        }
    }
}

/** 封面流关键帧：位置 -2（左侧隐藏）、-1（左）、0（居中）、1（右）、2（右侧隐藏） */
private val FlowX = floatArrayOf(-1.12f, -0.66f, 0f, 0.66f, 1.12f)
private val FlowScale = floatArrayOf(0.62f, 0.80f, 1f, 0.80f, 0.62f)
private val FlowAlpha = floatArrayOf(0f, 0.9f, 1f, 0.9f, 0f)
private val FlowRot = floatArrayOf(34f, 24f, 0f, -24f, -34f)
private val FlowDim = floatArrayOf(0.60f, 0.38f, 0f, 0.38f, 0.60f)

private fun flowLerp(p: Float, v: FloatArray): Float {
    val c = p.coerceIn(-2f, 2f) + 2f
    val i = c.toInt().coerceAtMost(3)
    val f = c - i
    return v[i] + (v[i + 1] - v[i]) * f
}

@Composable
private fun <T> CoverFlow(
    pool: List<T>,
    index: Int,
    keyOf: (T) -> String,
    picOf: (T) -> String?,
    nameOf: (T) -> String?,
    posterHeight: Dp,
    reflection: Dp,
    onSelect: (Int) -> Unit,
    onOpenFront: (T) -> Unit,
) {
    val n = pool.size
    val w = posterHeight * (2f / 3f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(posterHeight + 8.dp + reflection),
        contentAlignment = Alignment.TopCenter,
    ) {
        pool.forEachIndexed { i, item ->
            key(keyOf(item)) {
                val d = ((i - index) % n + n) % n
                val signed = if (d > n / 2) d - n else d
                val target = signed.coerceIn(-2, 2).toFloat()
                val pos = remember { Animatable(target) }
                LaunchedEffect(target) {
                    // 从一侧换到另一侧（转了一圈）：先从当前那侧淡出，再从另一侧进来，不从中间穿过
                    val cur = pos.value
                    if (cur * target < 0f && abs(target - cur) >= 1.5f) {
                        pos.animateTo(sign(cur) * 2f, AppMotion.spec())
                        pos.snapTo(sign(target) * 2f)
                    }
                    pos.animateTo(target, AppMotion.slowSpec())
                }
                val p = pos.value
                if (abs(p) < 1.995f || abs(target) < 2f) {
                    StackPoster(
                        pic = picOf(item),
                        name = nameOf(item),
                        width = w,
                        height = posterHeight,
                        reflection = reflection,
                        pos = pos,
                        flow = true,
                        onClick = { if (signed == 0) onOpenFront(item) else onSelect(i) },
                        modifier = Modifier.zIndex(-abs(p)),
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryHeroInfo(item: HistoryItem, m: CinemaMetrics, watchedMs: Long = 0L, onPlay: () -> Unit, onDelete: () -> Unit) {
    if (m.portrait) {
        HistoryHeroInfoPortrait(item, m, watchedMs, onPlay, onDelete)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    Column {
        Eyebrow(if (item.inProgress) "继续观看" else "最近看过", formatRelativeTime(item.updateTime), accent, pulse = item.inProgress)
        Spacer(Modifier.height(if (m.compact) 8.dp else 12.dp))
        HeroTitle(clean(item.vodInfo.name), m)
        item.watchedText?.let {
            Spacer(Modifier.height(if (m.compact) 4.dp else 8.dp))
            Text(
                clean(it),
                fontSize = if (m.compact) 15.sp else 18.sp, fontWeight = FontWeight.SemiBold,
                color = scheme.onBackground.copy(alpha = 0.88f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (watchedMs > 0) {
            Spacer(Modifier.height(if (m.compact) 4.dp else 6.dp))
            Text("看了 ${formatWatched(watchedMs)}", fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = accent, maxLines = 1)
        }
        if (m.tall) {
            val chips = listOfNotNull(
                item.sourceName?.takeIf { it.isNotBlank() },
                item.vodInfo.year.takeIf { it > 0 }?.toString(),
                item.vodInfo.area.meaningful()?.let { firstTags(it) },
                item.vodInfo.type.meaningful()?.let { firstTags(it) },
            )
            if (chips.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                MetaChips(chips)
            }
            Synopsis(item.vodInfo.des)
        }
        if (item.hasProgress) {
            Spacer(Modifier.height(if (m.compact) 10.dp else 18.dp))
            HeroProgress(item, m.compact)
        }
        Spacer(Modifier.height(if (m.compact) 12.dp else 22.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroPrimaryButton(Icons.Rounded.PlayArrow, if (item.inProgress) "继续播放" else "再看一遍", onPlay, m.compact)
            Spacer(Modifier.width(12.dp))
            GlassIconButton(Icons.Rounded.DeleteOutline, "删除这条记录", onDelete, size = if (m.compact) 44.dp else 54.dp)
        }
    }
}

@Composable
private fun FavoriteHeroInfo(item: FavoriteItem, total: Int, m: CinemaMetrics, onOpen: () -> Unit, onDelete: () -> Unit) {
    if (m.portrait) {
        FavoriteHeroInfoPortrait(item, total, m, onOpen, onDelete)
        return
    }
    val scheme = MaterialTheme.colorScheme
    Column {
        Eyebrow("最近收藏", "${formatRelativeTime(item.updateTime)}加入", scheme.primary, pulse = false)
        Spacer(Modifier.height(if (m.compact) 8.dp else 14.dp))
        // 收藏没有简介和进度可放：片名放大一号当海报字，下面一行收藏日期
        HeroTitle(clean(item.name), m, display = true)
        Spacer(Modifier.height(if (m.compact) 6.dp else 10.dp))
        Text(
            "收藏于 ${formatDay(item.updateTime)}",
            fontSize = if (m.compact) 14.sp else 17.sp, fontWeight = FontWeight.Medium,
            color = scheme.onBackground.copy(alpha = 0.78f), maxLines = 1,
        )
        Spacer(Modifier.height(if (m.compact) 8.dp else 16.dp))
        if (m.compact) {
            Text(
                listOfNotNull(item.knownSource, "共 $total 部收藏").joinToString(" · "),
                fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        } else {
            MetaChips(listOfNotNull(item.knownSource, "收藏夹 · 共 $total 部"))
        }
        Spacer(Modifier.height(if (m.compact) 12.dp else 26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HeroPrimaryButton(Icons.Rounded.PlayArrow, "查看详情", onOpen, m.compact)
            Spacer(Modifier.width(12.dp))
            GlassIconButton(Icons.Rounded.Favorite, "取消收藏", onDelete, size = if (m.compact) 44.dp else 54.dp, tint = HeartRed)
        }
    }
}

@Composable
private fun HistoryHeroInfoPortrait(item: HistoryItem, m: CinemaMetrics, watchedMs: Long = 0L, onPlay: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Eyebrow(if (item.inProgress) "继续观看" else "最近看过", formatRelativeTime(item.updateTime), accent, pulse = item.inProgress)
        Spacer(Modifier.height(8.dp))
        HeroTitle(clean(item.vodInfo.name), m)
        item.watchedText?.let {
            Spacer(Modifier.height(4.dp))
            Text(
                clean(it), fontSize = AppType.Title, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                color = scheme.onBackground.copy(alpha = 0.88f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val meta = listOfNotNull(
            item.sourceName?.takeIf { it.isNotBlank() },
            item.vodInfo.year.takeIf { it > 0 }?.toString(),
            item.vodInfo.area.meaningful()?.let { firstTags(it) },
            item.vodInfo.type.meaningful()?.let { firstTags(it) },
        )
        if (meta.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                meta.joinToString("  ·  "), fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            )
        }
        if (watchedMs > 0) {
            Spacer(Modifier.height(4.dp))
            Text("看了 ${formatWatched(watchedMs)}", fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = accent, maxLines = 1, textAlign = TextAlign.Center)
        }
        if (item.hasProgress) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(if (m.compact) 150.dp else 220.dp)) {
                    ProgressBar(item.progressRatio, accent, 4.dp, track = scheme.onBackground.copy(alpha = 0.14f))
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (item.progressRatio < 0.01f) "刚开始" else "${(item.progressRatio * 100).toInt()}%",
                    fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = scheme.onBackground,
                    style = TextStyle(fontFeatureSettings = tabularFontFeature()),
                )
                Text("  ·  ${remainText(item)}", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.widthIn(max = 440.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeroPrimaryButton(
                Icons.Rounded.PlayArrow, if (item.inProgress) "继续播放" else "再看一遍", onPlay, compact = false,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            GlassIconButton(Icons.Rounded.DeleteOutline, "删除这条记录", onDelete, size = 54.dp)
        }
    }
}

@Composable
private fun FavoriteHeroInfoPortrait(item: FavoriteItem, total: Int, m: CinemaMetrics, onOpen: () -> Unit, onDelete: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Eyebrow("最近收藏", "${formatRelativeTime(item.updateTime)}加入", scheme.primary, pulse = false)
        Spacer(Modifier.height(8.dp))
        HeroTitle(clean(item.name), m, display = true)
        Spacer(Modifier.height(4.dp))
        Text(
            listOfNotNull("收藏于 ${formatDay(item.updateTime)}", item.knownSource).joinToString("  ·  "),
            fontSize = AppType.Body, fontWeight = FontWeight.Medium, color = scheme.onBackground.copy(alpha = 0.75f),
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text("收藏夹 · 共 $total 部", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.widthIn(max = 440.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeroPrimaryButton(Icons.Rounded.PlayArrow, "查看详情", onOpen, compact = false, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(12.dp))
            GlassIconButton(Icons.Rounded.Favorite, "取消收藏", onDelete, size = 54.dp, tint = HeartRed)
        }
    }
}

@Composable
private fun HeroTitle(text: String, m: CinemaMetrics, display: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.4f
    val size = when {
        m.portrait && m.compact -> if (display) 34.sp else 30.sp
        m.portrait -> if (display) 44.sp else 38.sp
        m.compact -> if (display) 32.sp else 28.sp
        m.tall -> if (display) 60.sp else 46.sp
        else -> if (display) 48.sp else 38.sp
    }
    Text(
        text,
        fontSize = size,
        lineHeight = size * 1.1f,
        fontWeight = if (display) FontWeight.SemiBold else FontWeight.SemiBold,
        letterSpacing = if (display) (-1.6).sp else (-1).sp,
        color = scheme.onBackground,
        // 片名两行只在主视觉很高时给，不然会把简介和按钮顶出去；收藏信息少，高的时候就给两行
        maxLines = if (m.portrait || m.heroHeight >= 530.dp || (display && m.tall)) 2 else 1,
        textAlign = if (m.portrait) TextAlign.Center else TextAlign.Start,
        overflow = TextOverflow.Ellipsis,
        style = TextStyle(
            shadow = if (dark) androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 3f), 18f) else null,
        ),
    )
}

@Composable
private fun Synopsis(des: String?) {
    val text = clean(des).replace(Regex("\\s+"), " ")
    if (text.length < 8) return
    Spacer(Modifier.height(12.dp))
    Text(
        text,
        fontSize = AppType.Body, lineHeight = 21.sp,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.70f),
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 560.dp),
    )
}

@Composable
private fun HeroProgress(item: HistoryItem, compact: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(if (compact) 200.dp else 300.dp)) {
                ProgressBar(item.progressRatio, scheme.primary, if (compact) 4.dp else 6.dp, track = scheme.onBackground.copy(alpha = 0.14f))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                // 只看了几秒时写「刚开始」，比 0% 好看
                if (item.progressRatio < 0.01f) "刚开始" else "${(item.progressRatio * 100).toInt()}%",
                fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = scheme.onBackground,
                style = TextStyle(fontFeatureSettings = tabularFontFeature()),
            )
            if (compact) {
                Spacer(Modifier.width(8.dp))
                Text(remainText(item), fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
        if (!compact) {
            Spacer(Modifier.height(8.dp))
            Text(
                "${formatDuration(item.vodInfo.playPosition / 1000)} / ${formatDuration(item.vodInfo.totalDuration / 1000)}  ·  ${remainText(item)}",
                fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant,
                style = TextStyle(fontFeatureSettings = tabularFontFeature()),
            )
        }
    }
}

/** 轮换圆点：当前那颗拉长，里面的进度条走满就换下一部 */
@Composable
private fun HeroDots(count: Int, index: Int, progress: Animatable<Float, AnimationVector1D>, onSelect: (Int) -> Unit) {
    val on = MaterialTheme.colorScheme.onBackground
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i ->
            val active = i == index
            val w by animateDpAsState(if (active) 30.dp else 7.dp, AppMotion.spec(), label = "dotW")
            // 触摸区高 40dp（原 padding 后仅 23dp），圆点视觉尺寸不变、居中
            Box(
                Modifier
                    .height(40.dp)
                    .clip(CircleShape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onSelect(i) }
                    .padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(w)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(on.copy(alpha = if (active) 0.20f else 0.30f))
                        .drawBehind {
                            if (active) drawRect(on.copy(alpha = 0.92f), size = Size(size.width * progress.value, size.height))
                        },
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 海报叠层

/** 叠层关键帧：位置 -1（从左侧飞出）、0（前排）、1、2（后排）、3（隐藏在最后） */
private val StackX = floatArrayOf(-0.36f, 0f, 0.46f, 0.80f, 1.04f)
private val StackScale = floatArrayOf(1.05f, 1f, 0.84f, 0.70f, 0.60f)
private val StackAlpha = floatArrayOf(0f, 1f, 0.92f, 0.62f, 0f)
private val StackRot = floatArrayOf(8f, -4f, -12f, -16f, -18f)
private val StackDim = floatArrayOf(0f, 0f, 0.30f, 0.50f, 0.60f)

/** 叠层 / 封面流共用的海报：按 0 位移、1 缩放、2 透明、3 旋转、4 压暗 取表 */
private val StackTables = arrayOf(StackX, StackScale, StackAlpha, StackRot, StackDim)
private val FlowTables by lazy { arrayOf(FlowX, FlowScale, FlowAlpha, FlowRot, FlowDim) }

private fun stackLerp(p: Float, v: FloatArray): Float {
    val c = p.coerceIn(-1f, 3f) + 1f
    val i = c.toInt().coerceAtMost(3)
    val f = c - i
    return v[i] + (v[i + 1] - v[i]) * f
}

@Composable
private fun <T> PosterStack(
    pool: List<T>,
    index: Int,
    keyOf: (T) -> String,
    picOf: (T) -> String?,
    nameOf: (T) -> String?,
    posterHeight: Dp,
    reflection: Dp,
    onSelect: (Int) -> Unit,
    onOpenFront: (T) -> Unit,
) {
    val n = pool.size
    val w = posterHeight * (2f / 3f)
    val spread = when {
        n >= 3 -> 1.74f
        n == 2 -> 1.42f
        else -> 1f
    }
    Box(Modifier.width(w * spread).height(posterHeight + 8.dp + reflection)) {
        pool.forEachIndexed { i, item ->
            key(keyOf(item)) {
                val slot = ((i - index) % n + n) % n
                val target = slot.coerceAtMost(3).toFloat()
                val pos = remember { Animatable(target) }
                LaunchedEffect(target) {
                    // 前排换到最后时：先从左侧飞出淡掉，再从最后面悄悄回到队尾
                    if (pos.value < 0.5f && target >= 2f) {
                        pos.animateTo(-1f, AppMotion.spec())
                        pos.snapTo(3f)
                    }
                    pos.animateTo(target, AppMotion.slowSpec())
                }
                val p = pos.value
                if (p < 2.995f || target < 3f) {
                    StackPoster(
                        pic = picOf(item),
                        name = nameOf(item),
                        width = w,
                        height = posterHeight,
                        reflection = reflection,
                        pos = pos,
                        onClick = { if (slot == 0) onOpenFront(item) else onSelect(i) },
                        modifier = Modifier.zIndex(-p),
                    )
                }
            }
        }
    }
}

@Composable
private fun StackPoster(
    pic: String?,
    name: String?,
    width: Dp,
    height: Dp,
    reflection: Dp,
    pos: Animatable<Float, AnimationVector1D>,
    onClick: () -> Unit,
    modifier: Modifier,
    flow: Boolean = false,
) {
    val lerp: (Float, Int) -> Float = { p, k ->
        if (flow) flowLerp(p, FlowTables[k]) else stackLerp(p, StackTables[k])
    }
    val density = LocalDensity.current
    val wPx = with(density) { width.toPx() }
    val shape = themedShape(if (height > 280.dp) 22.dp else 16.dp)
    val pivotY = (height / (height + reflection + 8.dp)) * 0.5f
    Column(
        modifier
            .graphicsLayer {
                val p = pos.value
                translationX = lerp(p, 0) * wPx
                val s = lerp(p, 1)
                scaleX = s
                scaleY = s
                alpha = lerp(p, 2)
                rotationY = lerp(p, 3)
                cameraDistance = 18f * density.density
                transformOrigin = TransformOrigin(0.5f, pivotY)
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
    ) {
        Box(
            Modifier
                .width(width)
                .height(height)
                .shadow(30.dp, shape, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.6f))
                .clip(shape),
        ) {
            PosterImage(pic, name, Modifier.fillMaxSize())
            // 后排压暗 + 左上一道玻璃高光 + 细描边
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val d = lerp(pos.value, 4)
                    if (d > 0f) drawRect(Color.Black.copy(alpha = d))
                    drawRect(Brush.linearGradient(0f to Color.White.copy(alpha = 0.16f), 0.32f to Color.Transparent))
                },
            )
            Box(Modifier.fillMaxSize().border(AppStroke, Color.White.copy(alpha = AppAlpha.BorderFaint), shape))
        }
        Spacer(Modifier.height(8.dp))
        PosterReflection(pic, width, height, reflection, shape)
    }
}

/** 海报倒影：上下翻转，只露出靠近海报底边的一截，往下渐隐 */
@Composable
private fun PosterReflection(pic: String?, width: Dp, posterHeight: Dp, height: Dp, shape: Shape) {
    if (height <= 1.dp || pic.isNullOrBlank()) {
        Spacer(Modifier.height(height))
        return
    }
    Box(Modifier.width(width).height(height).clipToBounds()) {
        Box(
            Modifier
                .wrapContentHeight(Alignment.Top, unbounded = true)
                .width(width)
                .height(posterHeight)
                .graphicsLayer {
                    scaleY = -1f
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .drawWithContent {
                    drawContent()
                    val r = height.toPx()
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.30f)), startY = size.height - r, endY = size.height),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .clip(shape),
        ) {
            PosterImage(pic, null, Modifier.fillMaxSize())
        }
    }
}

// ================================================================ 货架

/** 「继续观看」宽卡：模糊海报做底，左边清晰海报，右边片名、看到哪、剩余时长、进度 */
@Composable
private fun UpNextCard(item: HistoryItem, compact: Boolean, watchedMs: Long = 0L, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val width = if (compact) 280.dp else 344.dp
    val shape = themedShape(AppRadius.Lg)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, AppMotion.microSpec(), label = "upNextPress")
    val pic = item.vodInfo.pic
    Box(
        Modifier
            .width(width)
            .aspectRatio(16f / 9f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = 0.42f))
            .clip(shape)
            .background(Color(0xFF16171C))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        if (!pic.isNullOrBlank()) {
            AsyncImage(
                model = rememberPicModel(pic, sizePx = 240),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -0.3f),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.35f; scaleY = 1.35f }
                    .blur(26.dp),
            )
        }
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Black.copy(alpha = 0.22f))))
                drawRect(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.55f)))
            },
        )
        Box(Modifier.fillMaxSize().border(AppStroke, Color.White.copy(alpha = AppAlpha.BorderFaint), shape))
        Row(Modifier.fillMaxSize().padding(12.dp)) {
            PosterImage(
                pic, item.vodInfo.name,
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(2f / 3f, matchHeightConstraintsFirst = true)
                    .shadow(10.dp, themedShape(AppRadius.Md))
                    .clip(themedShape(AppRadius.Md)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = 2.dp)) {
                Text(
                    clean(item.vodInfo.name),
                    color = Color.White, fontSize = if (compact) 15.sp else 17.sp, lineHeight = if (compact) 19.sp else 22.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                item.watchedText?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(clean(it), color = Color.White.copy(alpha = 0.78f), fontSize = AppType.BodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (watchedMs > 0) "看了${formatWatched(watchedMs)} · ${remainText(item)}" else remainText(item),
                        color = Color.White.copy(alpha = 0.88f), fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.PlayArrow, "播放", tint = Color.Black, modifier = Modifier.size(AppIcon.Sm))
                    }
                }
                Spacer(Modifier.height(8.dp))
                ProgressBar(item.progressRatio, accent, 4.dp, track = Color.White.copy(alpha = 0.22f))
            }
        }
    }
}

/** 站源合集卡：三张海报扇形叠放 + 站源名 + 部数，选中时描边染成强调色 */
@Composable
private fun CollectionCard(title: String, count: Int, pics: List<String>, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val shape = themedShape(AppRadius.Lg)
    val h = if (compact) 108.dp else 128.dp
    val colWallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val bg by animateColorAsState(
        when {
            selected -> accent.copy(alpha = 0.16f)
            colWallpaper.isActive -> if (colWallpaper.useLightText) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.12f)
            else -> scheme.surfaceContainer.copy(alpha = 0.58f)
        },
        AppMotion.microSpec(), label = "colBg",
    )
    val ring by animateColorAsState(if (selected) accent.copy(alpha = 0.85f) else glassEdge(), AppMotion.microSpec(), label = "colRing")
    Row(
        Modifier
            .height(h)
            .widthIn(min = if (compact) 196.dp else 228.dp)
            .clip(shape)
            .background(bg)
            .border(if (selected) 1.5.dp else 1.dp, ring, shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniFan(pics, h - 24.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.widthIn(max = 150.dp)) {
            Text(
                title, fontSize = AppType.Title, fontWeight = FontWeight.SemiBold,
                color = if (selected) accent else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text("$count 部", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
    }
}

@Composable
private fun MiniFan(pics: List<String>, height: Dp) {
    val w = height * (2f / 3f)
    val step = w * 0.34f
    val shown = pics.filter { it.isNotBlank() }.take(3)
    if (shown.isEmpty()) {
        PosterImage(null, null, Modifier.width(w).height(height).clip(themedShape(AppRadius.Sm)))
        return
    }
    Box(Modifier.width(w + step * (shown.size - 1)).height(height)) {
        for (j in shown.indices.reversed()) {
            val s = 1f - j * 0.12f
            Box(
                Modifier
                    .offset(x = step * j)
                    .width(w)
                    .height(height)
                    .graphicsLayer {
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(1f, 0.5f)
                    }
                    .shadow(6.dp, themedShape(AppRadius.Sm))
                    .clip(themedShape(AppRadius.Sm)),
            ) {
                PosterImage(shown[j], null, Modifier.fillMaxSize())
                if (j > 0) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f * j)))
            }
        }
    }
}

// ================================================================ 海报墙

@Composable
private fun PosterCard(
    pic: String?,
    name: String?,
    title: String,
    meta: String,
    subMeta: String = "",
    /** 预留 subMeta 行高（历史墙用）：同排有无该行都等高 */
    reserveSubMeta: Boolean = false,
    posterRatio: LibraryPosterRatio,
    editing: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        when {
            pressed -> 0.95f
            editing && selected -> 0.92f
            else -> 1f
        },
        AppMotion.microSpec(),
        label = "posterScale",
    )
    val ring by animateColorAsState(if (selected && editing) accent else Color.Transparent, AppMotion.microSpec(), label = "posterRing")
    // 与首页海报卡同一外观：比例三档（竖版 0.75 / 1.49 / 横版 16:9）；圆角随圆角风格，进度/时间信息行保留
    // PosterImage 是 ContentScale.Crop 居中裁切，只裁上下、不拉伸
    val shape = themedShape(AppRadius.Sm)
    Column(
        modifier.combinedClickable(interactionSource = interaction, indication = null, onClick = onClick, onLongClick = onLongClick),
    ) {
        // 画框/标题/元信息与首页、搜索网格共用 PosterKit；编辑缩放与选中圈是本卡特有
        com.github.tvbox.osc.mobile.ui.component.PosterFrame(
            ratio = posterRatio.ratio,
            shape = shape,
            scale = scale,
            borderWidth = if (selected && editing) 3.dp else 0.dp,
            borderColor = ring,
        ) {
            PosterImage(pic, name, Modifier.fillMaxSize())
            overlay()
            if (editing) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (selected) 0.12f else 0.34f)))
                CheckBadge(selected, Modifier.align(Alignment.TopEnd).padding(8.dp))
            }
        }
        com.github.tvbox.osc.mobile.ui.component.PosterTitle(title)
        com.github.tvbox.osc.mobile.ui.component.PosterMetaText(meta)
        if (subMeta.isNotBlank() || reserveSubMeta) {
            // 空占位用空格撑行高，纯空串会被量成 0 高
            com.github.tvbox.osc.mobile.ui.component.PosterMetaText(subMeta.ifBlank { " " }, accent = true)
        }
    }
}

@Composable
private fun CheckBadge(selected: Boolean, modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val bg by animateColorAsState(if (selected) accent else Color.Black.copy(alpha = 0.30f), AppMotion.microSpec(), label = "checkBg")
    Box(
        modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(bg)
            .border(AppStroke, Color.White.copy(alpha = if (selected) 0f else 0.9f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(AppIcon.Sm))
    }
}

@Composable
private fun GlassBadge(text: String, icon: ImageVector?, modifier: Modifier) {
    // 徽标走 AppBadge，外形随「徽标样式」设置，与海报年份角标同底色
    com.github.tvbox.osc.mobile.ui.component.AppBadge(
        text = text,
        modifier = modifier,
        background = Color.Black.copy(alpha = 0.54f),
        foreground = Color.White,
        icon = icon,
    )
}

@Composable
private fun AccentBadge(text: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    com.github.tvbox.osc.mobile.ui.component.AppBadge(
        text = text, modifier = modifier,
        background = scheme.primary, foreground = scheme.onPrimary,
    )
}

/**
 * 海报墙上方的工具条：横屏是「筛选 …… 统计」一行；竖屏筛选单独一行（放不下时可横向滑动），统计挪到下一行
 */
@Composable
private fun LibraryToolbar(
    m: CinemaMetrics,
    top: Dp,
    stats: List<Pair<String, String>>,
    showCompactStats: Boolean = false,
    onStatsClick: (() -> Unit)? = null,
    controls: @Composable RowScope.() -> Unit,
) {
    if (m.portrait || (m.compact && showCompactStats)) {
        Column(Modifier.fillMaxWidth().padding(top = top)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                content = controls,
            )
            if (stats.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                StatStrip(stats, expand = true, onClick = onStatsClick)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(top = top), verticalAlignment = Alignment.CenterVertically) {
            controls()
            Spacer(Modifier.weight(1f))
            if (!m.compact && stats.isNotEmpty()) StatStrip(stats, onClick = onStatsClick)
        }
    }
}

@Composable
// 段头在网格里，行距已有 12dp，上距只补 2dp：统计卡→「今天」、上一段海报→「昨天」都是 14dp，不再叠成 24dp
private fun SectionHeader(title: String, hint: String?, trailing: String?, modifier: Modifier = Modifier, top: Dp = 2.dp) {
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(top = top, bottom = 2.dp), verticalAlignment = Alignment.Bottom) {
        Text(
            title, fontSize = AppType.Display, fontWeight = FontWeight.SemiBold, color = scheme.onBackground, letterSpacing = (-0.3).sp,
            modifier = Modifier.alignByBaseline(),
        )
        if (!hint.isNullOrBlank()) {
            Spacer(Modifier.width(12.dp))
            Text(hint, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.alignByBaseline())
        }
        Spacer(Modifier.weight(1f))
        if (!trailing.isNullOrBlank()) {
            Text(trailing, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.alignByBaseline())
        }
    }
}

// ================================================================ 公共小件

private enum class HistoryFilter(val label: String, val accept: (HistoryItem) -> Boolean) {
    All("全部", { true }),
    Watching("在看", { it.inProgress }),
    Finished("看完", { it.hasProgress && it.progressRatio >= FinishedRatio }),
}

private const val FinishedRatio = 0.95f
private val HeartRed = Color(0xFFFF4D6D)

private class SourceGroup(val name: String, val items: List<FavoriteItem>)
private class DaySection<T>(val label: String, val hint: String, val items: List<T>)

private val HistoryItem.inProgress: Boolean get() = hasProgress && progressRatio < FinishedRatio
private val HistoryItem.key: String get() = "${vodInfo.sourceKey}:${vodInfo.id}"

/** 每部剧观看时长的账本钥匙，与 WatchTimeStore.vodKey 同式 */
private val HistoryItem.watchedKey: String get() = "${vodInfo.sourceKey}\u0000${vodInfo.id}"
private val FavoriteItem.key: String get() = "f:$apiUrl\u0000$sourceKey\u0000$vodId"
private val FavoriteItem.knownSource: String? get() = sourceName?.takeIf { it.isNotBlank() }
private val FavoriteItem.sourceLabel: String get() = knownSource ?: "未知站源"

private fun clean(text: String?): String = text.orEmpty()
    .replace(Regex("<[^>]*>"), "")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&nbsp;", " ")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&amp;", "&")
    .trim()

/** 站源返回的字段常有字面量 "null" / "未知"，这种不显示 */
private fun String?.meaningful(): String? = clean(this).takeIf { it.isNotEmpty() && it != "null" && it !in JunkTags }

private val JunkTags = setOf("未知", "其它", "其他", "全部")

/** 站源的类型 / 地区常是「电视,情,国产,都市,…」一长串，只留前两个有意义的 */
private fun firstTags(text: String): String? =
    text.split(',', '，', '/', '|', '、', ' ').map { it.trim() }.filter { it.isNotEmpty() && it !in JunkTags }
        .distinct().take(2).joinToString(" / ").ifEmpty { null }

private fun matches(name: String?, query: String): Boolean =
    query.isBlank() || clean(name).contains(query.trim(), ignoreCase = true)

private fun remainText(item: HistoryItem): String {
    val left = ((item.vodInfo.totalDuration - item.vodInfo.playPosition) / 60_000L).coerceAtLeast(0)
    return if (left > 0) "还剩 $left 分钟" else "即将看完"
}

/** 紧凑写法不带空格：「2小时19分」比「2 小时 19 分钟」短一截，统计卡三等分才放得下 */
private fun formatWatched(ms: Long): String {
    val minutes = ms.coerceAtLeast(0L) / 60_000L
    return when {
        ms <= 0L -> "0分钟"
        minutes == 0L -> "不足1分钟"
        minutes < 60 -> "${minutes}分钟"
        minutes % 60 == 0L -> "${minutes / 60}小时"
        else -> "${minutes / 60}小时${minutes % 60}分"
    }
}

@Composable
private fun glassEdge(): Color {
    val scheme = MaterialTheme.colorScheme
    return if (scheme.background.luminance() < 0.4f) Color.White.copy(alpha = AppAlpha.BorderFaint) else scheme.outlineVariant.copy(alpha = AppAlpha.Border)
}

/**
 * 左右滑动换片：只在横向位移先超过触摸阈值时接管，竖向拖动仍交给外层列表滚动；
 * 松手时横向滑过 40dp 才算一次（左滑下一部、右滑上一部）
 */
@Composable
private fun Modifier.heroSwipe(onStep: (Int) -> Unit): Modifier {
    val step by rememberUpdatedState(onStep)
    return pointerInput(Unit) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = {
                val threshold = 40.dp.toPx()
                if (total < -threshold) step(1) else if (total > threshold) step(-1)
            },
            onHorizontalDrag = { change, dx ->
                change.consume()
                total += dx
            },
        )
    }
}

/** 让整行内容伸出网格左右留白，铺到屏幕边（主视觉、横向货架用） */
private fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx()
    val width = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}

@Composable
private fun Eyebrow(text: String, trailing: String?, color: Color, pulse: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by transition.animateFloat(1f, 0.25f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulseA")
    // 速度关：呼吸点静止常亮
    val a = if (AppMotion.speedOff) 1f else pulseAlpha
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).graphicsLayer { alpha = if (pulse) a else 1f }.clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = color, letterSpacing = 1.5.sp, maxLines = 1)
        if (!trailing.isNullOrBlank()) {
            Text("  ·  $trailing", fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = scheme.onBackground.copy(alpha = 0.6f), maxLines = 1)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaChips(parts: List<String>) {
    val on = MaterialTheme.colorScheme.onBackground
    // 窄主视觉里 4 个胶囊单行会溢出裁掉最后一个，改自动换行
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        parts.filter { it.isNotBlank() }.take(4).forEach { part ->
            Text(
                part, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = on.copy(alpha = 0.86f), maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .widthIn(max = 180.dp)
                    .clip(CircleShape)
                    .background(on.copy(alpha = 0.08f))
                    .border(AppStroke, on.copy(alpha = AppAlpha.BorderFaint), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun StatStrip(stats: List<Pair<String, String>>, expand: Boolean = false, onClick: (() -> Unit)? = null) {
    val scheme = MaterialTheme.colorScheme
    val shape = themedShape(AppRadius.Lg)
    // 统计卡：数字在上、说明在下，竖线分隔。列宽按内容长短分，不再三等分——
    // 「2小时19分」这类长值多占宽，短的「2 部」让位；长值字号再降一档，双保险不截断。
    // 历史页整卡可点，弹窗列每部看了多久；收藏页不可点。
    Row(
        Modifier
            .then(if (expand) Modifier.fillMaxWidth() else Modifier)
            .clip(shape)
            .background(scheme.surfaceContainer)
            .border(AppStroke, glassEdge(), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stats.forEachIndexed { i, (label, value) ->
            if (i > 0) Box(Modifier.padding(horizontal = 10.dp).width(1.dp).height(32.dp).background(scheme.outlineVariant.copy(alpha = AppAlpha.Divider)))
            Column(if (expand) Modifier.weight(maxOf(1f, value.length / 3.5f)) else Modifier) {
                Text(
                    value, fontSize = when {
                        value.length <= 5 -> AppType.Headline
                        value.length <= 9 -> AppType.Title
                        else -> AppType.Body
                    },
                    fontWeight = FontWeight.SemiBold, color = scheme.onBackground, maxLines = 1,
                    softWrap = false,
                    style = TextStyle(fontFeatureSettings = tabularFontFeature()),
                )
                Text(label, fontSize = AppType.Caption, color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (onClick != null) {
            Icon(Icons.Rounded.ChevronRight, "查看每部观看时长", tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.padding(start = 4.dp).size(AppIcon.Md))
        }
    }
}

/** 点历史统计卡：每部剧实际看了多久，按时长从多到少；旧记录没分部账的显示「未记录」 */
@Composable
private fun WatchedStatsDialog(visible: Boolean, totalMs: Long, rows: List<Pair<String, Long>>, onDismiss: () -> Unit, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // 一键清空收进右上角小图标：点垃圾桶先变取消/确认两个小图标防误触，不再占底部整行；
    // 弹窗本身无底部按钮，点弹窗外/返回关闭。
    var confirmingClear by remember(visible) { mutableStateOf(false) }
    val hasStats = totalMs > 0L || rows.any { it.second > 0L }
    SettingsFormDialog(
        visible = visible,
        icon = Icons.Rounded.History,
        iconColor = SettingsTint.Orange,
        title = "观看时长",
        subtitle = "累计 ${formatWatched(totalMs)} · 按每部实际播放时间算，暂停和缓冲不算",
        confirmText = null,
        dismissText = null,
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        headerAction = if (!hasStats) null else {
            {
                if (!confirmingClear) {
                    WatchedStatsIconButton(
                        icon = Icons.Rounded.DeleteOutline,
                        description = "一键清空统计",
                        tint = scheme.error,
                        background = scheme.error.copy(alpha = 0.08f),
                        border = scheme.error.copy(alpha = 0.35f),
                        onClick = { confirmingClear = true },
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        WatchedStatsIconButton(
                            icon = Icons.Rounded.Close,
                            description = "取消清空",
                            tint = scheme.onSurfaceVariant,
                            background = scheme.onSurface.copy(alpha = 0.05f),
                            border = scheme.outlineVariant,
                            onClick = { confirmingClear = false },
                        )
                        WatchedStatsIconButton(
                            icon = Icons.Rounded.Check,
                            description = "确认清空统计",
                            tint = Color.White,
                            background = scheme.error,
                            border = scheme.error,
                            onClick = { confirmingClear = false; onClear() },
                        )
                    }
                }
            }
        },
    ) {
        if (rows.isEmpty()) {
            Text("还没有播放记录。", fontSize = AppType.Body, color = scheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEach { (name, ms) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            name.ifBlank { "未命名" },
                            fontSize = AppType.Body, color = scheme.onSurface, maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Text(
                            if (ms > 0) formatWatched(ms) else "未记录",
                            fontSize = AppType.Body, fontWeight = FontWeight.SemiBold,
                            color = if (ms > 0) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1, softWrap = false,
                            style = TextStyle(fontFeatureSettings = tabularFontFeature()),
                        )
                    }
                }
            }
            if (rows.any { it.second <= 0L }) {
                Text(
                    "「未记录」是分部记账上线前看的，只有总数、拆不到每部；再播一次就开始累计。",
                    fontSize = AppType.BodySmall, lineHeight = 17.sp, color = scheme.onSurfaceVariant,
                )
            }
        }
        if (confirmingClear) {
            Text(
                "确认清空？只清累计和每部的观看时长，播放历史和续播位置保留。点右上角对勾确认，叉号取消。",
                fontSize = AppType.BodySmall, lineHeight = 17.sp, color = scheme.error,
            )
        }
    }
}

/** 观看时长弹窗右上角小图标：可见圆钮 36dp，触摸区 44dp，波纹裁成圆形不出方框 */
@Composable
private fun WatchedStatsIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    background: Color,
    border: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(background).border(AppStroke, border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = tint, modifier = Modifier.size(AppIcon.Sm))
        }
    }
}

@Composable
private fun ProgressBar(ratio: Float, color: Color, height: Dp, track: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)) {
    val animated by animateFloatAsState(ratio.coerceIn(0f, 1f), AppMotion.slowSpec(), label = "libProgress")
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(track)) {
        if (animated > 0f) Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(RoundedCornerShape(height)).background(color))
    }
}

@Composable
private fun PosterImage(pic: String?, name: String?, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.background(LocalWallpaperBaseScheme.current?.surfaceContainerHigh ?: scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (!pic.isNullOrBlank()) {
            AsyncImage(
                model = rememberPicModel(pic),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Rounded.LiveTv, null, tint = scheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(AppIcon.Lg))
        }
    }
}

// 实心胶囊字色：壁纸 scheme 的 background 透明，须取不透明反色，否则字隐形
private fun filledFg(scheme: androidx.compose.material3.ColorScheme): Color =
    if (scheme.background.alpha == 0f) {
        if (scheme.onBackground.luminance() > 0.5f) Color.Black.copy(alpha = 0.87f) else Color.White
    } else scheme.background

/** 主操作：单色实心大胶囊（深色主题白底黑字，浅色主题黑底白字） */
@Composable
private fun HeroPrimaryButton(icon: ImageVector, text: String, onClick: () -> Unit, compact: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val buttonScale = libraryButtonScale()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, AppMotion.microSpec(), label = "heroBtn")
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(if (compact) 44.dp else 54.dp)
            .shadow(18.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(CircleShape)
            .background(scheme.onBackground.scaledAlpha(buttonScale))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(start = if (compact) 16.dp else 24.dp, end = if (compact) 20.dp else 28.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = filledFg(scheme), modifier = Modifier.size(if (compact) 22.dp else 27.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, fontSize = if (compact) 15.sp else 17.sp, fontWeight = FontWeight.SemiBold, color = filledFg(scheme), maxLines = 1)
    }
}

/** 历史/收藏按钮透明度倍率（界面透明度里单独一条，不跟弹窗/玻璃卡片走） */
@Composable
private fun libraryButtonScale(): Float {
    val scale by com.github.tvbox.osc.mobile.data.UiAlphaPrefs.buttonScale
        .collectAsStateWithLifecycle()
    return scale
}

private fun Color.scaledAlpha(scale: Float): Color =
    copy(alpha = (alpha * scale).coerceIn(0f, 1f))

@Composable
private fun GlassIconButton(icon: ImageVector, description: String, onClick: () -> Unit, size: Dp = 44.dp, tint: Color = Color.Unspecified) {
    val scheme = MaterialTheme.colorScheme
    val buttonScale = libraryButtonScale()
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(wallpaperGlassBrush(scheme.surfaceContainer.copy(alpha = 0.66f), buttonScale))
            .border(AppStroke, wallpaperGlassBorder(glassEdge(), buttonScale), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (tint == Color.Unspecified) wallpaperGlassFg(scheme.onSurface) else tint, modifier = Modifier.size(size * 0.46f))
    }
}

internal enum class LibraryPillStyle { Glass, Filled, Danger, DangerGhost }

@Composable
internal fun LibraryPill(text: String, onClick: () -> Unit, style: LibraryPillStyle, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val buttonScale = libraryButtonScale()
    val (bg, fg) = when (style) {
        LibraryPillStyle.Glass -> scheme.surfaceContainer.copy(alpha = 0.66f) to wallpaperGlassFg(scheme.onSurface)
        LibraryPillStyle.Filled -> scheme.onBackground.scaledAlpha(buttonScale) to if (scheme.background.alpha == 0f) {
            if (scheme.onBackground.luminance() > 0.5f) Color.Black.copy(alpha = 0.87f) else Color.White
        } else scheme.background
        LibraryPillStyle.Danger -> SettingsTint.Red.scaledAlpha(buttonScale) to Color.White
        LibraryPillStyle.DangerGhost -> SettingsTint.Red.copy(alpha = (0.12f * buttonScale).coerceIn(0f, 1f)) to SettingsTint.Red
    }
    Box(
        Modifier
            .height(44.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clip(CircleShape)
            .then(
                if (style == LibraryPillStyle.Glass) {
                    Modifier.background(wallpaperGlassBrush(bg, buttonScale)).border(AppStroke, wallpaperGlassBorder(glassEdge(), buttonScale), CircleShape)
                } else {
                    Modifier.background(bg)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

/**
 * 顶栏海报比例切换：圆钮与搜索同尺寸同玻璃，图标是当前比例方向（竖矩形/方矩形/横矩形），
 * 点按在竖版→1.49→横版间循环，与设置→历史与收藏「海报比例」同一状态。
 */
@Composable
private fun PosterOrientationButton(posterRatio: LibraryPosterRatio, onCycle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val buttonScale = libraryButtonScale()
    // 三档全不亮：边框/图标与搜索按钮同色，当前比例只靠图标形状区分，不用强调色圈
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(wallpaperGlassBrush(scheme.surfaceContainer.copy(alpha = 0.66f), buttonScale))
            .border(AppStroke, wallpaperGlassBorder(glassEdge(), buttonScale), CircleShape)
            .clickable(onClick = onCycle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            when (posterRatio) {
                LibraryPosterRatio.Portrait -> Icons.Rounded.CropPortrait
                LibraryPosterRatio.Wide149 -> Icons.Rounded.CropSquare
                LibraryPosterRatio.Landscape -> Icons.Rounded.CropLandscape
            },
            "海报比例${posterRatio.label}，点按切换",
            tint = wallpaperGlassFg(scheme.onSurface),
            modifier = Modifier.size(AppIcon.Sm),
        )
    }
}

/** 顶栏搜索：圆钮点开展开成输入框，按片名即时过滤 */
@Composable
private fun SearchPill(
    query: String,
    onQuery: (String) -> Unit,
    hint: String,
    open: Boolean,
    onOpen: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val buttonScale = libraryButtonScale()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(wallpaperGlassBrush(scheme.surfaceContainer.copy(alpha = 0.66f), buttonScale))
            .border(AppStroke, if (open) scheme.primary.copy(alpha = (0.6f * buttonScale).coerceIn(0f, 1f)) else wallpaperGlassBorder(glassEdge(), buttonScale), CircleShape)
            .clickable(enabled = !open) { onOpen(true) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(12.dp))
        Icon(Icons.Rounded.Search, "搜索", tint = wallpaperGlassFg(scheme.onSurface), modifier = Modifier.size(AppIcon.Sm))
        if (open) {
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = TextStyle(color = wallpaperGlassFg(scheme.onSurface), fontSize = AppType.Body),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(hint, fontSize = AppType.Body, color = scheme.onSurfaceVariant, maxLines = 1)
                        inner()
                    }
                },
            )
            Box(
                Modifier.size(40.dp).clip(CircleShape).clickable {
                    onQuery("")
                    onOpen(false)
                    keyboard?.hide()
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, "关闭搜索", tint = scheme.onSurfaceVariant, modifier = Modifier.size(AppIcon.Sm))
            }
            Spacer(Modifier.width(4.dp))
        }
    }
    LaunchedEffect(open) { if (open && query.isEmpty()) runCatching { focus.requestFocus() } }
}

@Composable
private fun <T> SegmentRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // 壁纸模式与首页分类胶囊同数值：壁纸 scheme 的 background/surface 是透明色，
    // 原写法选中底 onBackground 纯白、字色 background 透明，字直接隐形且整条发白洗白
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val hasWallpaper = wallpaper.isActive
    val lightText = wallpaper.useLightText
    val buttonScale = libraryButtonScale()
    val containerBg = if (hasWallpaper) {
        Brush.linearGradient(
            colorStops = arrayOf(
                0f to Color.White.copy(alpha = (0.22f * buttonScale).coerceIn(0f, 1f)),
                0.7f to if (lightText) {
                    Color.White.copy(alpha = (0.20f * buttonScale).coerceIn(0f, 1f))
                } else {
                    Color.White.copy(alpha = (0.12f * buttonScale).coerceIn(0f, 1f))
                },
            ),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    } else {
        val solid = scheme.surfaceContainer.copy(alpha = (0.66f * buttonScale).coerceIn(0f, 1f))
        Brush.linearGradient(listOf(solid, solid))
    }
    val containerBorder = if (hasWallpaper) {
        val base = if (lightText) 0.50f else 0.35f
        Color.White.copy(alpha = (base * buttonScale).coerceIn(0f, 1f))
    } else {
        glassEdge().scaledAlpha(buttonScale)
    }
    Row(
        Modifier
            .clip(CircleShape)
            .background(containerBg)
            .border(AppStroke, containerBorder, CircleShape)
            // 内圈 2dp + 选项触摸高 40dp = 容器 44dp，与同排胶囊/工具条等高
            .padding(2.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            val bgTarget = when {
                hasWallpaper && on -> if (lightText) {
                    Color.White.copy(alpha = (0.38f * buttonScale).coerceIn(0f, 1f))
                } else {
                    Color.Black.copy(alpha = (0.35f * buttonScale).coerceIn(0f, 1f))
                }
                on -> scheme.onBackground.scaledAlpha(buttonScale)
                else -> Color.Transparent
            }
            val fgTarget = when {
                hasWallpaper && on -> if (lightText) Color.Black.copy(alpha = 0.87f) else Color.White
                hasWallpaper -> wallpaper.textColor()
                on -> scheme.background
                else -> scheme.onSurfaceVariant
            }
            val bg by animateColorAsState(bgTarget, AppMotion.microSpec(), label = "seg")
            val fg by animateColorAsState(fgTarget, AppMotion.microSpec(), label = "segFg")
            // 选项触摸高 40dp（原文字+上下 8dp 仅约 33dp），文字居中、视觉胶囊随之等高
            Box(
                Modifier
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    fontSize = AppType.Body,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = fg,
                    // 壁纸白字加轻阴影，与分类胶囊一致，浅色区域也清晰
                    style = TextStyle(
                        shadow = if (hasWallpaper && lightText && !on) {
                            androidx.compose.ui.graphics.Shadow(
                                color = Color.Black.copy(alpha = 0.26f),
                                blurRadius = 1.5f,
                                offset = Offset(0f, 0.5f),
                            )
                        } else null,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ClosableChip(text: String, onClose: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val buttonScale = libraryButtonScale()
    Row(
        Modifier
            // 与同排 SegmentRow 容器等高 44dp（原 36dp 一高一矮、触摸区也偏小）
            .height(44.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = (0.14f * buttonScale).coerceIn(0f, 1f)))
            .border(AppStroke, accent.copy(alpha = (0.45f * buttonScale).coerceIn(0f, 1f)), CircleShape)
            .clickable(onClick = onClose)
            .padding(start = 12.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
        Spacer(Modifier.width(4.dp))
        Icon(Icons.Rounded.Close, "清除站源筛选", tint = accent, modifier = Modifier.size(AppIcon.Sm))
    }
}

@Composable
private fun NoResults(text: String) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.SearchOff, null, tint = scheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(12.dp))
        // 长搜索词居中截断，不贴边多行铺满
        Text(
            text, fontSize = AppType.Title, color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 首进加载占位：与 NoResults 同占位区，不先闪空文案 */
@Composable
private fun LibraryLoading() {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 64.dp),
        contentAlignment = Alignment.Center,
    ) {
        com.github.tvbox.osc.mobile.ui.AppLoading()
    }
}

@Composable
private fun CinemaEmpty(icon: ImageVector, title: String, message: String) {
    // 统一空状态模板（原 160dp 浮动大图标与全站不一致且来回动，已收口）
    com.github.tvbox.osc.mobile.ui.EmptyState(
        icon = icon,
        title = title,
        message = message,
        modifier = Modifier.widthIn(max = 480.dp).padding(bottom = 48.dp),
    )
}

@Composable
private fun ConfirmWide(visible: Boolean, title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    // 清空后条数立刻变 0，退出动画里文案保持关闭前那份
    val shownTitle = rememberRetained(if (visible) title else null) ?: title
    val shownMessage = rememberRetained(if (visible) message else null) ?: message
    SettingsFormDialog(
        visible = visible,
        icon = Icons.Rounded.DeleteOutline,
        iconColor = SettingsTint.Red,
        title = shownTitle,
        confirmText = confirm,
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    ) {
        Text(shownMessage, fontSize = AppType.Body, lineHeight = 21.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val DayLabels = arrayOf("今天", "昨天", "本周", "近一个月", "更早")
private val WeekNames = arrayOf("日", "一", "二", "三", "四", "五", "六")

private fun formatDay(ms: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return "${c.get(Calendar.MONTH) + 1}月${c.get(Calendar.DAY_OF_MONTH)}日 星期${WeekNames[c.get(Calendar.DAY_OF_WEEK) - 1]}"
}

private fun <T> groupByDay(items: List<T>, time: (T) -> Long): List<DaySection<T>> {
    val start = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val day = 86_400_000L
    val buckets = sortedMapOf<Int, MutableList<T>>()
    items.forEach {
        val t = time(it)
        val b = when {
            t >= start -> 0
            t >= start - day -> 1
            t >= start - 6 * day -> 2
            t >= start - 29 * day -> 3
            else -> 4
        }
        buckets.getOrPut(b) { mutableListOf() }.add(it)
    }
    return buckets.map { (b, list) ->
        val hint = when (b) {
            0 -> formatDay(start)
            1 -> formatDay(start - day)
            2 -> "近 7 天"
            3 -> "近 30 天"
            else -> "一个月以前"
        }
        DaySection(DayLabels[b], hint, list)
    }
}
