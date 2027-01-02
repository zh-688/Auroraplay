package com.github.tvbox.osc.mobile.ui.search

import com.github.tvbox.osc.mobile.ui.component.PosterNoteOverlay

import com.github.tvbox.osc.mobile.ui.anim.pressClickable

import com.github.tvbox.osc.mobile.ui.anim.verticalEdgeFade

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog

import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusBarsPadding
import androidx.compose.animation.animateColorAsState
import com.github.tvbox.osc.mobile.ui.EmptyState
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay
import com.github.tvbox.osc.mobile.ui.wallpaper.LocalWallpaperBaseScheme
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBorder
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassFg
import kotlinx.coroutines.delay
import com.github.tvbox.osc.mobile.ui.anim.AppBottomSheet
import com.github.tvbox.osc.mobile.data.SearchUiState
import com.github.tvbox.osc.mobile.data.SearchViewModel
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.data.visibleSources
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.home.POSTER_RATIO
import com.github.tvbox.osc.mobile.ui.home.PosterGridEdgePadding
import com.github.tvbox.osc.mobile.ui.home.PosterGridSpacing
import com.github.tvbox.osc.mobile.ui.home.PosterGridTopPadding
import com.github.tvbox.osc.util.Settings

/** 搜索页网格几何与首页/文件夹共用 PosterGrid*（边距 16 / 间距 12 / 顶距 8） */
private val SafeSpace = PosterGridEdgePadding
private val CardSpace = PosterGridSpacing
/** 顶栏图标按钮与相似度胶囊统一触摸高；按钮由 40 压到 36，省下的宽度给输入框 */
private val TopBarTouchHeight = 36.dp

/**
 * 搜索页：无关键词时展示搜索历史；
 * 搜索后左右分栏（左站源/右结果）。
 */
@Composable
fun SearchScreen(
    vm: SearchViewModel,
    onBack: () -> Unit,
    onOpenItem: (VodItem) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    // 按窗口宽高比判横屏：平板横放、折叠屏展开后的横向窗口都算
    val isLandscape = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().landscape
    var showFilterSheet by remember { mutableStateOf(false) }
    var pendingFilterSheet by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    // 键盘消失动画期间不开弹层：Dialog 窗口的 ime inset 随键盘收起逐帧变小，
    // 底弹层 windowInsetsPadding 跟着跳，观感就是闪几下。等 inset 归零再开；
    // 个别输入法 inset 不归零时，停稳 400ms 后兜底打开。
    LaunchedEffect(pendingFilterSheet, imeBottom) {
        if (pendingFilterSheet) {
            if (imeBottom == 0) {
                pendingFilterSheet = false
                showFilterSheet = true
            } else {
                delay(400)
                if (pendingFilterSheet) {
                    pendingFilterSheet = false
                    showFilterSheet = true
                }
            }
        }
    }
    // 横屏左右/上下布局状态提升到页面层，顶栏切换后结果区立刻生效（不再各读各的 Prefs）
    var sideBySide by remember { mutableStateOf(Settings.SEARCH_SIDE_BY_SIDE.get()) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    var showSimilarityDialog by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    LaunchedEffect(state.hasKeyword) {
        if (!state.hasKeyword) runCatching { focusRequester.requestFocus() }
    }

    // 搜索一发起就收键盘放焦点，结果直接可看可点；清空关键词才重新聚焦
    LaunchedEffect(state.searching) {
        if (state.searching) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }

    Box(Modifier.fillMaxSize().background(scheme.background)) {
        Column(Modifier.fillMaxSize().horizontalSafePadding()) {
            SearchTopBar(
                state = state,
                isLandscape = isLandscape,
                focusRequester = focusRequester,
                onBack = onBack,
                onInput = vm::onInput,
                onSubmit = {
                    // 空输入点搜索不装死：聚焦输入框弹键盘，等她打字
                    if (state.input.isBlank()) {
                        runCatching { focusRequester.requestFocus() }
                        keyboard?.show()
                    } else {
                        vm.search()
                    }
                },
                onClear = vm::clearInput,
                onOpenFilter = {
                    // 先收键盘清焦点再开弹层：顶栏输入框还占着焦点时 Dialog 窗口抢焦点，
                    // 输入法在两个窗口间反复切换，ime inset 振荡，弹层跟着快速闪跳
                    keyboard?.hide()
                    focusManager.clearFocus()
                    pendingFilterSheet = true
                },
                onToggleViewMode = vm::toggleResultViewMode,
                onOpenSimilarity = {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    showSimilarityDialog = true
                },
                sideBySide = sideBySide,
                onToggleSideBySide = {
                    sideBySide = !sideBySide
                    Settings.SEARCH_SIDE_BY_SIDE.put(sideBySide)
                },
            )
            Box(Modifier.fillMaxSize()) {
                when {
                    !state.hasKeyword -> HistoryView(state, vm, confirmClear = { confirmClearHistory = true })
                    isLandscape -> LandscapeResultsView(state, vm, onOpenItem, sideBySide) { showSimilarityDialog = true }
                    else -> PortraitResultsView(state, vm, onOpenItem) { showSimilarityDialog = true }
                }
            }
        }
    }

    if (showFilterSheet) {
        // 底弹层与弹窗统一：壁纸同色玻璃，字体随壁纸文字色
        DialogGlassOverlay {
            SourceFilterSheet(
                state = state,
                onDismiss = { showFilterSheet = false },
                onSelectAll = { vm.setAllSourcesBlocked(false) },
                onDeselectAll = { vm.setAllSourcesBlocked(true) },
                onToggleSource = vm::toggleSourceBlocked,
                onOnlyDefault = vm::setOnlyDefaultSource,
            )
        }
    }

    DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
        AppAlertDialog(
            visible = confirmClearHistory,
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("确定清空搜索历史？") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearHistory = false
                    vm.clearHistory()
                }) { Text("确定", color = scheme.primary) }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("取消") } },
        )
    }

    if (showSimilarityDialog) {
        DialogGlassOverlay {
            SimilarityDialog(
                initial = state.similarity,
                onDismiss = { showSimilarityDialog = false },
                onConfirm = { value ->
                    showSimilarityDialog = false
                    vm.setSimilarity(value)
                },
            )
        }
    }
}

/** 相似度筛选弹窗：滑杆 0-100，确定后对已返回结果即时重筛 */
@Composable
private fun SimilarityDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var value by remember(initial) { mutableStateOf(initial.toFloat()) }
    val percent = value.toInt()
    AppAlertDialog(
        visible = true,
        onDismissRequest = onDismiss,
        title = { Text("相似度") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "$percent%",
                    fontSize = AppType.Display,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "调整搜索结果的匹配宽松度，100为精确匹配，0为不限",
                    fontSize = AppType.BodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Slider(
                    value = value,
                    onValueChange = { value = it },
                    valueRange = 0f..100f,
                    steps = 99,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(percent) }) { Text("确定", color = scheme.primary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

// ---- 顶栏：返回 | 输入框（清空按钮）| 指定搜索源 | 搜索 | 视图切换 ----

@Composable
private fun SearchTopBar(
    state: SearchUiState,
    isLandscape: Boolean,
    focusRequester: FocusRequester,
    onBack: () -> Unit,
    onInput: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onOpenFilter: () -> Unit,
    onToggleViewMode: () -> Unit,
    onOpenSimilarity: () -> Unit,
    sideBySide: Boolean,
    onToggleSideBySide: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(scheme.background)
            .stableStatusBarsPadding()
            .height(56.dp)
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolbarIconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = scheme.onSurface, modifier = Modifier.size(AppIcon.Md))
        }
        Box(
            Modifier
                .weight(1f)
                .height(40.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = state.input,
                onValueChange = onInput,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = AppType.Title,
                    color = scheme.onSurface,
                ),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        Box(
                            Modifier.fillMaxWidth().padding(end = TopBarTouchHeight),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.input.isEmpty()) {
                                Text(
                                    "搜索视频...",
                                    fontSize = AppType.Title,
                                    color = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                )
                            }
                            inner()
                        }
                        if (state.input.isNotEmpty()) {
                            Box(Modifier.align(Alignment.CenterEnd)) {
                                ToolbarIconButton(onClick = onClear) {
                                    Icon(
                                        Icons.Rounded.Clear,
                                        contentDescription = "清空",
                                        tint = scheme.onSurface,
                                        modifier = Modifier.size(AppIcon.Sm),
                                    )
                                }
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        ToolbarIconButton(onClick = onOpenFilter) {
            Icon(Icons.Rounded.FilterList, contentDescription = "指定搜索源", tint = scheme.onSurface, modifier = Modifier.size(AppIcon.Md))
        }
        ToolbarIconButton(onClick = onSubmit) {
            // 搜索/续跑进行中转圈示意（已有结果时页面别处无指示，易误以为搜完了）；
            // 按钮仍可点：改词后点它开新一轮，同词重复点由 VM 去重
            if (state.searching) {
                com.github.tvbox.osc.mobile.ui.AppLoading(inline = true)
            } else {
                Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = scheme.onSurface, modifier = Modifier.size(AppIcon.Md))
            }
        }
        if (state.hasKeyword) {
            // 相似度二次筛选入口：不限 / 相似xx% / 精确，生效时主色描边
            val similarityActive = state.similarity > 0
            Box(
                Modifier
                    .height(TopBarTouchHeight)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .border(
                        if (similarityActive) 1.5.dp else AppStroke,
                        if (similarityActive) scheme.primary
                        else scheme.outlineVariant.copy(alpha = AppAlpha.BorderStrong),
                        RoundedCornerShape(AppRadius.Lg),
                    )
                    .clickable(onClick = onOpenSimilarity)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    when (state.similarity) {
                        0 -> "不限"
                        100 -> "精确"
                        else -> "相似${state.similarity}%"
                    },
                    fontSize = AppType.BodySmall,
                    fontWeight = if (similarityActive) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (similarityActive) scheme.primary else scheme.onSurface,
                    maxLines = 1,
                )
            }
        }
        if (state.hasKeyword && state.tabs.isNotEmpty()) {
            if (isLandscape) {
                ToolbarIconButton(onClick = onToggleSideBySide) {
                    Icon(
                        if (sideBySide) Icons.Rounded.ViewAgenda else Icons.AutoMirrored.Rounded.ViewSidebar,
                        contentDescription = if (sideBySide) "切换到上下布局" else "切换到左右布局",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(AppIcon.Md),
                    )
                }
            }
            ToolbarIconButton(onClick = onToggleViewMode) {
                Icon(
                    if (state.resultViewMode == 0) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = if (state.resultViewMode == 0) "切换到列表视图" else "切换到网格视图",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(AppIcon.Md),
                )
            }
        }
    }
}

/** 36dp 的方形工具栏图标按钮（与相似度胶囊同高，顶栏宽度优先给输入框） */
@Composable
private fun ToolbarIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(TopBarTouchHeight)
            .clip(RoundedCornerShape(AppRadius.Lg))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ---- 未搜索：只展示搜索历史 ----

@Composable
private fun HistoryView(state: SearchUiState, vm: SearchViewModel, confirmClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (state.history.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(icon = Icons.Rounded.SearchOff, title = "暂无搜索历史")
        }
        return
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(SafeSpace),
    ) {
        Surface(
            color = scheme.surfaceContainerHigh,
            shape = themedShape(AppRadius.Lg),
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = AppAlpha.BorderFaint)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("搜索历史", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        // 长按删单条没有可见入口，标题旁小字说明，不另占一行
                        Text("长按删除单条", fontSize = AppType.Caption, color = scheme.onSurfaceVariant.copy(alpha = 0.7f))
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = TopBarTouchHeight)
                            .clip(RoundedCornerShape(AppRadius.Lg))
                            .clickable(onClick = confirmClear)
                            .padding(horizontal = 8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ClearAll,
                            contentDescription = "清空",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcon.Sm),
                        )
                        Text("清空", fontSize = AppType.Body, color = scheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                HistoryChipWrap(history = state.history, onOpen = { vm.search(it) }, onDelete = { vm.deleteHistoryItem(it) })
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

/** 历史词 chips：与其它选择芯片共用 AppChoiceChip，长按删除 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryChipWrap(history: List<String>, onOpen: (String) -> Unit, onDelete: (String) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(CardSpace),
        verticalArrangement = Arrangement.spacedBy(CardSpace),
    ) {
        history.forEach { word ->
            com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
                label = word,
                selected = false,
                onClick = { onOpen(word) },
                tonal = true,
                onLongClick = { onDelete(word) },
            )
        }
    }
}

// ---- 搜索结果（竖屏）：左 120dp 站源栏 + 右结果 ----

@Composable
private fun PortraitResultsView(state: SearchUiState, vm: SearchViewModel, onOpenItem: (VodItem) -> Unit, onOpenSimilarity: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (state.searching && state.aggregated.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            com.github.tvbox.osc.mobile.ui.AppLoading()
        }
        return
    }
    if (state.tabs.isEmpty()) {
        EmptyResultsView("暂无搜索结果")
        return
    }
    Row(Modifier.fillMaxSize()) {
        SourceRail(state, vm, modifier = Modifier.width(108.dp))
        Box(Modifier.weight(1f)) {
            ResultsContent(state, vm, onOpenItem, onOpenSimilarity)
        }
    }
}

@Composable
private fun EmptyResultsView(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(icon = Icons.Rounded.SearchOff, title = message)
    }
}

/** 左侧站源列表：玻璃面板 + 胶囊条目，选中主色浅底描边，背景与页面壁纸统一 */
@Composable
private fun SourceRail(state: SearchUiState, vm: SearchViewModel, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val fg = wallpaperGlassFg(scheme.onSurface)
    Column(
        modifier
            .fillMaxHeight()
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
            .clip(RoundedCornerShape(AppRadius.Lg))
            .background(wallpaperGlassBrush(scheme.surfaceVariant.copy(alpha = 0.35f)))
            .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle)), RoundedCornerShape(AppRadius.Lg)),
    ) {
        LazyColumn(
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(state.tabs, key = { _, (key, _) -> key }) { index, (key, name) ->
                val selected = state.selectedTab == index
                val isAll = key == SearchViewModel.ALL_SOURCE
                val entry = if (isAll) null else state.entryOf(key)
                val count = if (isAll) state.aggregated.size else entry?.items?.size ?: 0
                val bg by animateColorAsState(
                    if (selected) scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha) else Color.Transparent,
                    animationSpec = AppMotion.microSpec(),
                    label = "sourceRailBg",
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.Md))
                        .background(bg)
                        .border(
                            if (selected) 1.5.dp else AppStroke,
                            if (selected) scheme.primary
                            else wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderStrong)),
                            RoundedCornerShape(AppRadius.Md),
                        )
                        .clickable { vm.selectTab(index) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isAll) {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(AppIcon.Sm),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            name,
                            fontSize = AppType.Body,
                            lineHeight = 18.sp,
                            fontWeight = if (selected || isAll) FontWeight.SemiBold else FontWeight.Normal,
                            // 选中字体变主色
                            color = if (selected) scheme.primary else fg,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (count > 0) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "$count 个结果",
                            style = MaterialTheme.typography.labelSmall,
                            color = fg.copy(alpha = 0.65f),
                            modifier = Modifier.padding(start = if (isAll) 20.dp else 0.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 右侧结果区：当前站源的网格/列表 */
@Composable
private fun ResultsContent(
    state: SearchUiState,
    vm: SearchViewModel,
    onOpenItem: (VodItem) -> Unit,
    onOpenSimilarity: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val tab = state.tabs.getOrNull(state.selectedTab)
    if (tab == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(icon = Icons.Rounded.Source, title = "请选择站源", compact = true)
        }
        return
    }
    val (key, name) = tab
    val isAll = key == SearchViewModel.ALL_SOURCE
    val items = if (isAll) state.aggregated else state.entryOf(key)?.items.orEmpty()
    val loading = !isAll && state.entryOf(key)?.loading == true
    val loadingMore = if (isAll) state.results.values.any { it.loadingMore } else state.entryOf(key)?.loadingMore == true
    // 滚近底部自动翻下一页；「全部」给每个还能翻的源各翻一页，单站源只翻自己
    val itemCount by rememberUpdatedState(items.size)
    val loadMoreKey by rememberUpdatedState(key)
    // 稳定 key：聚合结果陆续到达/插入时，已显示卡片不按下标错位重载封面
    val itemKeys = remember(items) {
        val seen = HashMap<String, Int>()
        items.map { item ->
            val base = item.sourceKey + "|" + item.id + "|" + item.name
            val n = seen.getOrDefault(base, 0)
            seen[base] = n + 1
            if (n == 0) base else base + "#" + n
        }
    }

    when {
        // 已有结果直接展示，不再被整区加载圈盖住；还没结果才转圈
        loading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            com.github.tvbox.osc.mobile.ui.AppLoading()
        }
        items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // 原始结果有、被相似度筛空：明说原因并直达调低入口，不误报「没搜到」。
            // 其他源还在搜时同样成立（本页签已筛空是事实），不因 searching 退回「未找到」
            val filteredOut = state.similarity > 0 &&
                if (isAll) state.results.values.any { it.rawItems.isNotEmpty() }
                else state.entryOf(key)?.rawItems?.isNotEmpty() == true
            // 无可用源 / 全源失败 / 单源失败 / 真无结果四种文案分开，不都报「未找到」
            val allFailed = !state.searching && state.results.isNotEmpty() &&
                state.results.values.all { it.failed }
            val thisFailed = !isAll && state.entryOf(key)?.failed == true
            when {
                filteredOut -> EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = if (state.similarity == 100) {
                        "暂无精确匹配结果，可降低相似度查看更多"
                    } else {
                        "暂无达到 ${state.similarity}% 相似度的结果，可降低相似度查看更多"
                    },
                    primaryActionLabel = "降低相似度",
                    onPrimaryAction = onOpenSimilarity,
                )
                state.noUsableSources -> EmptyState(
                    icon = Icons.Rounded.Source,
                    title = "没有可用的搜索源",
                    message = "检查「指定搜索源」设置，或换个接口再试",
                    error = true,
                )
                allFailed -> EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = "搜索失败",
                    message = "所有站源都没有返回，检查网络后重试",
                    error = true,
                    primaryActionLabel = "重试",
                    onPrimaryAction = { vm.search() },
                )
                thisFailed -> EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    title = "这个站源搜索失败",
                    // 其他源还在搜时同词重试被 VM 去重挡掉，按钮点了没反应：
                    // 此时只说明状态，搜完再给重试入口
                    message = if (state.searching) "其他站源还在搜索中" else "换个站源看看，或重试一次",
                    error = true,
                    primaryActionLabel = if (state.searching) null else "重试",
                    onPrimaryAction = if (state.searching) null else ({ vm.search() }),
                )
                else -> EmptyState(
                    icon = Icons.Rounded.SearchOff,
                    // 单站源页签空只代表这个源没有，不报成全局没搜到
                    title = if (isAll) "未找到相关视频" else "这个站源未找到相关视频",
                    message = when {
                        state.searching -> "其他站源还在搜索中"
                        isAll -> "换个关键词试试"
                        else -> "换个站源或关键词试试"
                    },
                )
            }
        }
        state.resultViewMode == 1 -> {
            // 滚动按页签 key 重置：切页签不带着上一个页签的滚动位置
            val resultListState = remember(key) { LazyListState() }
            LaunchedEffect(resultListState, key) {
                snapshotFlow { resultListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                    .distinctUntilChanged()
                    .collect { last ->
                        if (last >= 0 && last >= itemCount - 6) {
                            if (loadMoreKey == SearchViewModel.ALL_SOURCE) vm.loadMoreAll()
                            else vm.loadMore(loadMoreKey)
                        }
                    }
            }
            LazyColumn(
            state = resultListState,
            contentPadding = PaddingValues(
                start = PosterGridEdgePadding, end = PosterGridEdgePadding,
                top = PosterGridTopPadding, bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(PosterGridSpacing),
            modifier = Modifier.fillMaxSize()
                .verticalEdgeFade(resultListState.canScrollBackward, resultListState.canScrollForward),
        ) {
            items(items.size, key = { itemKeys[it] }) { index ->
                val item = items[index]
                ResultListCard(item, onOpen = { onOpenItem(item) }, modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = AppMotion.itemPlacementSpec(), fadeOutSpec = null))
            }
            if (loadingMore) {
                item(key = "search-loading-more") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        Text("加载中…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                }
            }
            }
        }
        else -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // 搜索结果专用列数：比首页档少一列（竖屏结果区被站源栏挤压，2列海报才够大；
            // 横屏结果区约580dp→3列，平板竖屏约680dp→4列，宽屏依次+1）
            val contentWidth = (maxWidth - PosterGridEdgePadding * 2).value.toInt()
            val columns = (com.github.tvbox.osc.mobile.ui.adaptive.standardPosterColumns(contentWidth) - 1)
                .coerceAtLeast(2)
            val resultGridState = remember(key) { LazyGridState() }
            LaunchedEffect(resultGridState, key) {
                snapshotFlow { resultGridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                    .distinctUntilChanged()
                    .collect { last ->
                        if (last >= 0 && last >= itemCount - 6) {
                            if (loadMoreKey == SearchViewModel.ALL_SOURCE) vm.loadMoreAll()
                            else vm.loadMore(loadMoreKey)
                        }
                    }
            }
            LazyVerticalGrid(
                state = resultGridState,
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(
                    start = PosterGridEdgePadding, end = PosterGridEdgePadding,
                    top = PosterGridTopPadding, bottom = 96.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(PosterGridSpacing),
                verticalArrangement = Arrangement.spacedBy(PosterGridSpacing),
                modifier = Modifier.fillMaxSize()
                    .verticalEdgeFade(resultGridState.canScrollBackward, resultGridState.canScrollForward),
            ) {
                items(items.size, key = { itemKeys[it] }) { index ->
                    val item = items[index]
                    ResultGridCard(item, onOpen = { onOpenItem(item) }, modifier = Modifier.animateItem(fadeInSpec = null, placementSpec = AppMotion.itemPlacementSpec(), fadeOutSpec = null))
                }
                if (loadingMore) {
                    item(key = "search-loading-more", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Text("加载中…", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** 网格结果卡：画框/年份角标/备注渐变/标题与首页、资料库共用 PosterKit，文件夹标识保留 */
@Composable
private fun ResultGridCard(
    item: VodItem,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .pressClickable(onClick = onOpen),
    ) {
        // 封面比例跟源声明的 style（横图/椭圆不再硬裁成竖版 0.75）
        val oval = item.style?.type.equals("oval", true)
        com.github.tvbox.osc.mobile.ui.component.PosterFrame(
            ratio = if (oval) 1f else item.style?.ratio?.takeIf { it > 0f } ?: POSTER_RATIO,
            shape = if (oval) CircleShape else com.github.tvbox.osc.mobile.ui.theme.themedShape(AppRadius.Sm),
        ) {
            if (item.pic.isNotEmpty()) {
                AsyncImage(
                    model = rememberPicModel(item.pic),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(AppIcon.Sm).align(Alignment.Center),
                )
            }
            if (item.yearText.isNotBlank() || item.year > 0) {
                com.github.tvbox.osc.mobile.ui.component.PosterYearBadge(
                    text = item.yearText.ifBlank { "${item.year}" },
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                )
            }
            if (item.note.isNotEmpty()) {
                PosterNoteOverlay(stripHtml(item.note))
            }
            if (item.isFolder) {
                // 文件夹角标放左上：右下是备注渐变，两者不再压盖
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(AppRadius.Sm))
                        .background(scheme.primary.copy(alpha = 0.9f))
                        .padding(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        com.github.tvbox.osc.mobile.ui.component.PosterTitle(stripHtml(item.name))
    }
}

/** 列表结果卡：玻璃卡底与左侧源栏同数值，76x102 封面 + 标题置顶、元信息胶囊贴底，右侧空间用满不留空 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultListCard(
    item: VodItem,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val fg = wallpaperGlassFg(scheme.onSurface)
    val meta = listOf(
        item.yearText.ifBlank { if (item.year > 0) "${item.year}" else "" },
        stripHtml(item.type),
        stripHtml(item.area),
    ).filter { it.isNotBlank() }.distinct()
    val note = stripHtml(item.note)
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(wallpaperGlassBrush(scheme.surfaceVariant.copy(alpha = 0.35f)))
            .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle)), RoundedCornerShape(AppRadius.Md))
            .clickable(onClick = onOpen),
    ) {
        // 封面宽固定 76，高按源 style 比例（竖版 102 与原来一致，横图变矮不硬裁）
        val coverRatio = item.style?.ratio?.takeIf { it > 0f } ?: POSTER_RATIO
        val coverHeight = (76f / coverRatio).coerceIn(48f, 102f).dp
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(width = 76.dp, height = coverHeight)
                    .clip(RoundedCornerShape(AppRadius.Sm))
                    .background(LocalWallpaperBaseScheme.current?.surfaceVariant ?: scheme.surfaceVariant),
            ) {
                if (item.pic.isNotEmpty()) {
                    AsyncImage(
                        model = rememberPicModel(item.pic),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                if (item.isFolder) {
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .clip(RoundedCornerShape(AppRadius.Sm))
                            .background(scheme.primary.copy(alpha = 0.9f))
                            .padding(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).height(coverHeight.coerceAtLeast(84.dp))) {
                Text(
                    stripHtml(item.name),
                    fontSize = AppType.Title,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = fg,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                if (meta.isNotEmpty() || note.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // 元信息/备注徽标走 AppBadge，外形随「徽标样式」设置，
                        // 不再手写圆角矩形与首页角标两套
                        meta.forEach { text ->
                            com.github.tvbox.osc.mobile.ui.component.AppBadge(
                                text = text,
                                // 长徽标限宽截断，不撑出卡片
                                modifier = Modifier.widthIn(max = 140.dp),
                                background = fg.copy(alpha = 0.10f),
                                foreground = fg.copy(alpha = 0.78f),
                            )
                        }
                        if (note.isNotEmpty()) {
                            com.github.tvbox.osc.mobile.ui.component.AppBadge(
                                text = note,
                                modifier = Modifier.widthIn(max = 180.dp),
                                background = scheme.primary.copy(
                                    alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha,
                                ),
                                foreground = scheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---- 搜索结果（横屏）：上下=顶部 80dp 站源 chips，左右=左侧 120dp 站源栏 ----
// 两种布局共用同一个 ResultsContent 调用点：切换只动画结果区的 start/top 边距，
// 结果网格/列表不销毁重建，封面不重载闪烁、滚动位置不丢；站源栏/顶栏随边距同步展开收起。

@Composable
private fun LandscapeResultsView(state: SearchUiState, vm: SearchViewModel, onOpenItem: (VodItem) -> Unit, sideBySide: Boolean, onOpenSimilarity: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (state.searching && state.aggregated.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            com.github.tvbox.osc.mobile.ui.AppLoading()
        }
        return
    }
    if (state.tabs.isEmpty()) {
        EmptyResultsView("暂无搜索结果")
        return
    }
    val railWidth by animateDpAsState(
        if (sideBySide) 120.dp else 0.dp,
        animationSpec = AppMotion.spec(),
        label = "searchRailWidth",
    )
    val topHeight by animateDpAsState(
        if (sideBySide) 0.dp else 80.dp,
        animationSpec = AppMotion.spec(),
        label = "searchTopHeight",
    )
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = railWidth, top = topHeight),
        ) {
            ResultsContent(state, vm, onOpenItem, onOpenSimilarity)
        }
        if (railWidth > 0.dp) {
            SourceRail(
                state,
                vm,
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .alpha((railWidth.value / 120f).coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(0.dp)),
            )
        }
        if (topHeight > 0.dp) {
            SourceTopBar(
                state,
                vm,
                modifier = Modifier
                    .height(topHeight)
                    .alpha((topHeight.value / 80f).coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(0.dp)),
            )
        }
    }
}

/** 顶部站源 chips（上下布局）：高度由外层动画给定，内容超出部分裁掉 */
@Composable
private fun SourceTopBar(state: SearchUiState, vm: SearchViewModel, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .background(wallpaperGlassBrush(scheme.surfaceVariant.copy(alpha = 0.2f))),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Source, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(AppIcon.Sm))
            Spacer(Modifier.width(8.dp))
            Text("站源", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            // tabs 第一位是「全部」，站源数要减掉它
            Text("${(state.tabs.size - 1).coerceAtLeast(0)} 个", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        LazyRow(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(CardSpace),
        ) {
            itemsIndexed(state.tabs, key = { _, (key, _) -> key }) { index, (key, name) ->
                val selected = state.selectedTab == index
                val isAll = key == SearchViewModel.ALL_SOURCE
                val entry = if (isAll) null else state.entryOf(key)
                val count = if (isAll) state.aggregated.size else entry?.items?.size ?: 0
                // 站源 tab 与其它选择芯片共用 AppChoiceChip（几何随芯片设置）
                com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
                    label = name,
                    selected = selected,
                    onClick = { vm.selectTab(index) },
                    leading = if (isAll) {
                        {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(AppIcon.Sm),
                            )
                        }
                    } else null,
                    trailing = if (count > 0) {
                        {
                            Text(
                                "$count",
                                fontSize = AppType.Caption,
                                color = scheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else null,
                )
            }
        }
    }
}

// ---- 指定搜索源弹窗：统一底弹层外壳（透明遮罩、无标题无叉），0.78 屏高贴底 ----

@Composable
private fun SourceFilterSheet(
    state: SearchUiState,
    onDismiss: () -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onToggleSource: (String) -> Unit,
    onOnlyDefault: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 弹层是壁纸玻璃底，内部控件统一走玻璃数值+壁纸文字色，不再用实色灰块/奶油按钮
    val fg = wallpaperGlassFg(scheme.onSurface)
    val muted = fg.copy(alpha = 0.62f)
    val configuration = LocalConfiguration.current
    val sheetHeight = configuration.screenHeightDp.dp * 0.78f
    var query by remember { mutableStateOf("") }
    val sources = remember(state.blockedSources) {
        ApiConfig.get().sourceBeanList.visibleSources().map { Triple(it.key, it.name, it.isSearchable()) }
    }
    val filtered = if (query.isBlank()) sources else sources.filter { it.second.contains(query, ignoreCase = true) }

    // 点空白/返回关闭（AppBottomSheet 自带），无下滑手势
    AppBottomSheet(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                // 高度随内容、上限 78% 屏高：写死全高时源少底部一大片空白
                .heightIn(max = sheetHeight),
        ) {
            // 全选 / 全不选：与左侧源栏同数值的玻璃胶囊，不再奶油实底大按钮
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                listOf("全选" to onSelectAll, "全不选" to onDeselectAll).forEachIndexed { index, (label, action) ->
                    if (index > 0) Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(AppRadius.Md))
                            .background(wallpaperGlassBrush(scheme.surfaceVariant.copy(alpha = 0.35f)))
                            .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle)), RoundedCornerShape(AppRadius.Md))
                            .clickable { action() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = fg)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // 源过滤输入框
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(AppRadius.Md))
                    .background(wallpaperGlassBrush(scheme.surfaceVariant.copy(alpha = 0.35f)))
                    .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle)), RoundedCornerShape(AppRadius.Md)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = muted,
                    modifier = Modifier.padding(start = 12.dp).size(18.dp),
                )
                Box(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = fg),
                        cursorBrush = SolidColor(scheme.primary),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth()) {
                                Box(Modifier.fillMaxWidth().padding(end = if (query.isNotEmpty()) 32.dp else 0.dp)) { inner() }
                                if (query.isEmpty()) {
                                    Text(
                                        "输入站源名称筛选",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = muted.copy(alpha = 0.55f),
                                    )
                                }
                                if (query.isNotEmpty()) {
                                    // 触摸区 32dp、图标仍 18dp（原只有图标本身 18dp 可点）
                                    Icon(
                                        Icons.Rounded.Clear,
                                        contentDescription = "清空",
                                        tint = muted,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .size(32.dp)
                                            .clickable { query = "" }
                                            .padding(7.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filtered.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (query.isEmpty()) "暂无站源" else "未找到匹配的站源",
                        style = MaterialTheme.typography.bodyMedium,
                        color = muted,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    // 可收缩：横屏弹层矮时网格让位，底部开关不被裁出屏外；
                    // 上限按行数算（行高 44 + 行距 8，底部内边距 12），源少不留大空白
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = minOf(((filtered.size + 1) / 2) * 52 + 4, 420).dp),
                ) {
                    // key 按源 key（重名 key 加序号防重复）：筛选增减时开关/底色
                    // 动画状态跟着源走，不串到同位置的另一个源
                    items(filtered.size, key = { index ->
                        val sourceKey = filtered[index].first
                        val occurrence = filtered.take(index).count { it.first == sourceKey }
                        if (occurrence == 0) sourceKey else "$sourceKey#$occurrence"
                    }) { index ->
                        val (key, name, searchable) = filtered[index]
                        val enabled = searchable && key !in state.blockedSources
                        // 选中主色浅底+主色描边（同左侧源栏），未选玻璃底，不再整片灰块
                        val chipBg by animateColorAsState(
                            if (enabled) scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha) else Color.Transparent,
                            animationSpec = AppMotion.microSpec(),
                            label = "sourceChipBg",
                        )
                        Row(
                            Modifier
                                // 行高至少 44dp 触摸区（开关 22 + 上下内边距原只有 38）
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(AppRadius.Md))
                                .background(wallpaperGlassBrush(scheme.surfaceVariant.copy(alpha = 0.35f)))
                                .background(chipBg)
                                .border(
                                    AppStroke,
                                    if (enabled) scheme.primary.copy(alpha = 0.45f)
                                    else wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle)),
                                    RoundedCornerShape(AppRadius.Md),
                                )
                                .clickable(enabled = searchable) { onToggleSource(key) }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompactSwitch(
                                checked = enabled,
                                enabled = searchable,
                                onCheckedChange = { onToggleSource(key) },
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (enabled) fg else muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            // 底部：只搜默认源，玻璃卡与上方控件同边距同圆角，不再整幅灰带
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    .clip(RoundedCornerShape(AppRadius.Md))
                    .background(wallpaperGlassBrush(scheme.surfaceVariant.copy(alpha = 0.35f)))
                    .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle)), RoundedCornerShape(AppRadius.Md))
                    // 整行可点切换，不只右侧 40x22 的小开关（开关自身点击会被它消费，不会双切）
                    .clickable { onOnlyDefault(!state.onlyDefaultSource) }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("只搜默认源", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = fg)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (state.onlyDefaultSource) {
                            "当前只搜索: " + (ApiConfig.get().homeSourceBean?.name ?: "默认源")
                        } else {
                            "打开后将只搜索首页选择的源，不建议开启"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(12.dp))
                CompactSwitch(
                    checked = state.onlyDefaultSource,
                    onCheckedChange = onOnlyDefault,
                )
            }
        }
    }
}

/** 紧凑开关：40x22，M3 原生 Switch 无法缩小到该尺寸。开=主色轨道+白圆点，关=半透明轨道+描边+灰圆点 */
@Composable
private fun CompactSwitch(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val fg = wallpaperGlassFg(scheme.onSurface)
    val track by animateColorAsState(
        if (checked) scheme.primary else fg.copy(alpha = 0.16f),
        animationSpec = AppMotion.microSpec(),
        label = "switchTrack",
    )
    val dotColor by animateColorAsState(
        if (checked) Color.White else fg.copy(alpha = 0.55f),
        animationSpec = AppMotion.microSpec(),
        label = "switchDotColor",
    )
    val dotX by animateDpAsState(
        if (checked) 20.dp else 2.dp,
        animationSpec = AppMotion.microSpec(),
        label = "switchDot",
    )
    Box(
        Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .size(width = 40.dp, height = 22.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(track)
            .border(
                AppStroke,
                if (checked) scheme.primary.copy(alpha = 0.6f) else fg.copy(alpha = 0.18f),
                RoundedCornerShape(AppRadius.Md),
            )
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = dotX)
                .size(18.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(dotColor),
        )
    }
}
/** 去除 HTML：与详情同一套口径（标签/实体都处理），单行展示再把换行压成空格 */
private fun stripHtml(text: String): String =
    com.github.tvbox.osc.mobile.ui.detail.stripHtml(text)
        .replace(Regex("\\s+"), " ")
        .trim()
