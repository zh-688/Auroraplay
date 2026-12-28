package com.github.tvbox.osc.mobile.ui.search

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.data.HawkKeys

import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMerge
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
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
import com.github.tvbox.osc.mobile.ui.anim.AppBottomSheet
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass
import com.github.tvbox.osc.mobile.data.SearchUiState
import com.github.tvbox.osc.mobile.data.SearchViewModel
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.data.visibleSources
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import com.orhanobut.hawk.Hawk

/** 搜索页尺寸与首页海报网格同一档：边距 16 / 间距 12；列表卡圆角基准 12（随圆角风格缩放） */
private val SafeSpace = 16.dp
private val CardSpace = 12.dp
private val MdRadius = 12.dp
// 历史词单个 chip 最大宽，超长片名省略
private val HistoryChipMaxWidth = 220.dp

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
    val state by vm.state.collectAsState()
    val scheme = MaterialTheme.colorScheme
    // 按窗口宽高比判横屏：平板横放、折叠屏展开后的横向窗口都算
    val isLandscape = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().landscape
    var showFilterSheet by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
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

    // 联想浮层显示时返回先收浮层，不直接退出搜索页（与筛选面板同一写法）
    androidx.activity.compose.BackHandler(
        enabled = state.showSuggestions && (state.suggestionsLoading || state.suggestions.isNotEmpty()),
    ) { vm.hideSuggestions() }

    Box(Modifier.fillMaxSize().background(scheme.background)) {
        Column(Modifier.fillMaxSize().horizontalSafePadding()) {
            SearchTopBar(
                state = state,
                isLandscape = isLandscape,
                focusRequester = focusRequester,
                onBack = onBack,
                onInput = vm::onInput,
                onSubmit = { vm.hideSuggestions(); vm.search() },
                onClear = vm::clearInput,
                onOpenFilter = {
                    // 先收键盘清焦点再开弹层：顶栏输入框还占着焦点时 Dialog 窗口抢焦点，
                    // 输入法在两个窗口间反复切换，ime inset 振荡，弹层跟着快速闪跳
                    keyboard?.hide()
                    focusManager.clearFocus()
                    showFilterSheet = true
                },
                onToggleViewMode = vm::toggleResultViewMode,
            )
            Box(Modifier.fillMaxSize()) {
                when {
                    !state.hasKeyword -> HistoryView(state, vm, confirmClear = { confirmClearHistory = true })
                    isLandscape -> LandscapeResultsView(state, vm, onOpenItem)
                    else -> PortraitResultsView(state, vm, onOpenItem)
                }
                // 联想浮层淡入+微升起，不再硬切出现/消失（打字频繁，用微交互时长）
                androidx.compose.animation.AnimatedVisibility(
                    visible = state.showSuggestions &&
                        (state.suggestionsLoading || state.suggestions.isNotEmpty()),
                    enter = fadeIn(com.github.tvbox.osc.mobile.ui.anim.AppMotion.microSpec()) +
                        slideInVertically(com.github.tvbox.osc.mobile.ui.anim.AppMotion.microSpec()) { -it / 16 },
                    exit = fadeOut(com.github.tvbox.osc.mobile.ui.anim.AppMotion.microSpec()) +
                        slideOutVertically(com.github.tvbox.osc.mobile.ui.anim.AppMotion.microSpec()) { -it / 16 },
                ) {
                    SuggestionsOverlay(state, vm)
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
            containerColor = scheme.surface,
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
) {
    val scheme = MaterialTheme.colorScheme
    var sideBySide by remember { mutableStateOf(Hawk.get(HawkKeys.SEARCH_SIDE_BY_SIDE, false)) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(scheme.background)
            .statusBarsPadding()
            .height(56.dp)
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolbarIconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = scheme.onSurface, modifier = Modifier.size(22.dp))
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
                    fontSize = 16.sp,
                    color = scheme.onSurface,
                ),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        Box(
                            Modifier.fillMaxWidth().padding(end = 40.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.input.isEmpty()) {
                                Text(
                                    "搜索视频...",
                                    fontSize = 15.sp,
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
                                        modifier = Modifier.size(20.dp),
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
            Icon(Icons.Rounded.FilterList, contentDescription = "指定搜索源", tint = scheme.onSurface, modifier = Modifier.size(22.dp))
        }
        ToolbarIconButton(onClick = onSubmit) {
            Icon(Icons.Rounded.Search, contentDescription = "搜索", tint = scheme.onSurface, modifier = Modifier.size(22.dp))
        }
        if (state.hasKeyword && state.tabs.isNotEmpty()) {
            if (isLandscape) {
                ToolbarIconButton(
                    onClick = {
                        sideBySide = !sideBySide
                        Hawk.put(HawkKeys.SEARCH_SIDE_BY_SIDE, sideBySide)
                    },
                ) {
                    Icon(
                        if (sideBySide) Icons.Rounded.ViewAgenda else Icons.AutoMirrored.Rounded.ViewSidebar,
                        contentDescription = if (sideBySide) "切换到上下布局" else "切换到左右布局",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            ToolbarIconButton(onClick = onToggleViewMode) {
                Icon(
                    if (state.resultViewMode == 0) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = if (state.resultViewMode == 0) "切换到列表视图" else "切换到网格视图",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** 40dp 的方形工具栏图标按钮 */
@Composable
private fun ToolbarIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

// ---- 搜索建议浮层（贴顶栏下沿，底部圆角 16，限高 400） ----

@Composable
private fun SuggestionsOverlay(state: SearchUiState, vm: SearchViewModel) {
    if (!state.suggestionsLoading && state.suggestions.isEmpty()) return
    // 浮层与弹窗统一：壁纸同色玻璃罩压住下面的历史卡，字体随壁纸文字色
    DialogGlassOverlay {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
            ) { vm.hideSuggestions() },
    ) {
        Surface(
            color = androidx.compose.ui.graphics.Color.Transparent,
            shadowElevation = 8.dp,
            shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .appDialogGlass(
                    solid = scheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
                    borderFallback = scheme.outlineVariant,
                ),
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (state.suggestionsLoading && state.suggestions.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    }
                } else {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .heightIn(max = 400.dp),
                    ) {
                        state.suggestions.forEach { suggestion ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { vm.onSuggestionSelected(suggestion) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    suggestion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    Icons.AutoMirrored.Rounded.CallMerge,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.size(16.dp).rotate(-45f),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }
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
            shape = themedShape(18.dp),
            border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("搜索历史", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = confirmClear),
                    ) {
                        Icon(
                            Icons.Rounded.ClearAll,
                            contentDescription = "清空",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("清空", fontSize = 14.sp, color = scheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                HistoryChipWrap(history = state.history, onOpen = { vm.search(it) }, onDelete = { vm.deleteHistoryItem(it) })
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

/** 历史词 chips：竖屏 SearchText 样式（onInverseSurface 底、6dp 圆角），长按删除 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryChipWrap(history: List<String>, onOpen: (String) -> Unit, onDelete: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(CardSpace),
        verticalArrangement = Arrangement.spacedBy(CardSpace),
    ) {
        history.forEach { word ->
            Box(
                Modifier
                    .widthIn(max = HistoryChipMaxWidth)
                    .clip(RoundedCornerShape(6.dp))
                    .background(scheme.surfaceVariant)
                    .combinedClickable(onClick = { onOpen(word) }, onLongClick = { onDelete(word) })
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(word, fontSize = 14.sp, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// ---- 搜索结果（竖屏）：左 120dp 站源栏 + 右结果 ----

@Composable
private fun PortraitResultsView(state: SearchUiState, vm: SearchViewModel, onOpenItem: (VodItem) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (state.searching && state.aggregated.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = scheme.onSurfaceVariant)
        }
        return
    }
    if (state.tabs.isEmpty()) {
        EmptyResultsView("暂无搜索结果")
        return
    }
    Row(Modifier.fillMaxSize()) {
        SourceRail(state, vm, modifier = Modifier.width(120.dp))
        Box(Modifier.weight(1f)) {
            ResultsContent(state, vm, onOpenItem)
        }
    }
}

@Composable
private fun EmptyResultsView(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(icon = Icons.Rounded.SearchOff, title = message)
    }
}

/** 左侧站源列表：选中时显示左侧 3dp 主色条 */
@Composable
private fun SourceRail(state: SearchUiState, vm: SearchViewModel, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxHeight()
            .background(scheme.surfaceVariant.copy(alpha = 0.3f)),
    ) {
        LazyColumn {
            itemsIndexed(state.tabs) { index, (key, name) ->
                val selected = state.selectedTab == index
                val isAll = key == SearchViewModel.ALL_SOURCE
                val entry = if (isAll) null else state.entryOf(key)
                val loading = !isAll && entry?.loading == true
                val count = if (isAll) state.aggregated.size else entry?.items?.size ?: 0
                Column(
                    Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            if (selected) {
                                drawRect(
                                    color = scheme.primary,
                                    size = Size(3.dp.toPx(), size.height),
                                )
                            }
                        }
                        .background(if (selected) scheme.primaryContainer else Color.Transparent)
                        .clickable { vm.selectTab(index) },
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (isAll) {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = if (selected) scheme.onPrimaryContainer else scheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected || isAll) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (loading) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = scheme.primary)
                        }
                    }
                    if (count > 0) {
                        Text(
                            "$count 个结果",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) scheme.onPrimaryContainer.copy(alpha = 0.7f) else scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = if (isAll) 32.dp else 28.dp, bottom = 10.dp),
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

    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = scheme.onSurfaceVariant)
        }
        items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyState(
                icon = Icons.Rounded.SearchOff,
                title = "未找到相关视频",
                actions = { FilledTonalButton(onClick = { vm.search() }) { Text("重试") } },
            )
        }
        state.resultViewMode == 1 -> LazyColumn(
            contentPadding = PaddingValues(start = SafeSpace, end = SafeSpace, top = 12.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(CardSpace),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(items.size) { index ->
                val item = items[index]
                ResultListCard(item, onOpen = { onOpenItem(item) })
            }
        }
        else -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // 搜索结果专用列数：比首页档少一列（竖屏结果区被站源栏挤压，2列海报才够大；
            // 横屏结果区约580dp→3列，平板竖屏约680dp→4列，宽屏依次+1）
            val contentWidth = (maxWidth - SafeSpace * 2).value.toInt()
            val columns = (com.github.tvbox.osc.mobile.ui.adaptive.standardPosterColumns(contentWidth) - 1)
                .coerceAtLeast(2)
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                contentPadding = PaddingValues(start = SafeSpace, end = SafeSpace, top = 12.dp, bottom = 108.dp),
                horizontalArrangement = Arrangement.spacedBy(CardSpace),
                verticalArrangement = Arrangement.spacedBy(CardSpace),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items.size) { index ->
                    val item = items[index]
                    ResultGridCard(item, onOpen = { onOpenItem(item) })
                }
            }
        }
    }
}

/** 网格结果卡：与首页海报卡同一外观（0.75 图、圆角随风格、13sp 标题），年份/备注/文件夹标识保留 */
@Composable
private fun ResultGridCard(
    item: VodItem,
    onOpen: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(themedShape(8.dp))
                .background(scheme.surfaceVariant),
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
                    modifier = Modifier.size(20.dp).align(Alignment.Center),
                )
            }
            if (item.yearText.isNotBlank() || item.year > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x8A000000))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(item.yearText.ifBlank { "${item.year}" }, fontSize = 10.sp, color = Color.White)
                }
            }
            if (item.note.isNotEmpty()) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.87f))),
                        )
                        .padding(start = 6.dp, top = 12.dp, end = 6.dp, bottom = 4.dp),
                ) {
                    Text(
                        stripHtml(item.note),
                        fontSize = 11.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (item.isFolder) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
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
        Spacer(Modifier.height(6.dp))
        Text(
            stripHtml(item.name),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 列表结果卡：80x110 封面 + 标题/年份/备注 chip，两列排布 */
@Composable
private fun ResultListCard(
    item: VodItem,
    onOpen: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surfaceContainer,
        shape = themedShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(themedShape(12.dp))
            .clickable(onClick = onOpen),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Box(
                Modifier
                    .size(width = 80.dp, height = 110.dp)
                    .clip(themedShape(8.dp))
                    .background(scheme.surfaceVariant),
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
                            .clip(RoundedCornerShape(6.dp))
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
            Column {
                Text(
                    stripHtml(item.name),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.year > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text("${item.year}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                if (item.note.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(scheme.primaryContainer.copy(alpha = 0.5f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            stripHtml(item.note),
                            fontSize = 12.sp,
                            color = scheme.primary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

// ---- 搜索结果（横屏，上下布局）：顶部 80dp 站源 chips + 下方结果 ----

@Composable
private fun LandscapeResultsView(state: SearchUiState, vm: SearchViewModel, onOpenItem: (VodItem) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (state.searching && state.aggregated.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = scheme.onSurfaceVariant)
        }
        return
    }
    if (state.tabs.isEmpty()) {
        EmptyResultsView("暂无搜索结果")
        return
    }
    val sideBySide = Hawk.get(HawkKeys.SEARCH_SIDE_BY_SIDE, false)
    if (sideBySide) {
        Row(Modifier.fillMaxSize()) {
            SourceRail(state, vm, modifier = Modifier.width(120.dp))
            Box(Modifier.weight(1f)) { ResultsContent(state, vm, onOpenItem) }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(80.dp)
                .background(scheme.surfaceVariant.copy(alpha = 0.2f)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Source, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("站源", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text("${state.tabs.size}", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            LazyRow(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(CardSpace),
            ) {
                itemsIndexed(state.tabs) { index, (key, name) ->
                    val selected = state.selectedTab == index
                    val isAll = key == SearchViewModel.ALL_SOURCE
                    val entry = if (isAll) null else state.entryOf(key)
                    val loading = !isAll && entry?.loading == true
                    val count = if (isAll) state.aggregated.size else entry?.items?.size ?: 0
                    Row(
                        Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (selected) scheme.primaryContainer else scheme.surfaceVariant.copy(alpha = 0.3f),
                            )
                            .border(
                                if (selected) BorderStroke(2.dp, scheme.primary) else BorderStroke(0.dp, Color.Transparent),
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { vm.selectTab(index) }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (isAll) {
                            Icon(
                                Icons.Rounded.Layers,
                                contentDescription = null,
                                tint = if (selected) scheme.onPrimaryContainer else scheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected || isAll) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (loading) {
                            Spacer(Modifier.width(8.dp))
                            CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = scheme.primary)
                        } else if (count > 0) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "$count",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) scheme.onPrimaryContainer else scheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            ResultsContent(state, vm, onOpenItem)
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
            Spacer(Modifier.height(4.dp))
            // 全选 / 全不选：填充式，不再描边
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                FilledTonalButton(
                    onClick = onSelectAll,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("全选") }
                Spacer(Modifier.width(12.dp))
                FilledTonalButton(
                    onClick = onDeselectAll,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("全不选") }
            }
            Spacer(Modifier.height(12.dp))
            // 源过滤输入框
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.surfaceContainerHighest.copy(alpha = 0.5f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp).size(20.dp),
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
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                        decorationBox = { inner ->
                            Box(Modifier.fillMaxWidth()) {
                                Box(Modifier.fillMaxWidth().padding(end = if (query.isNotEmpty()) 32.dp else 0.dp)) { inner() }
                                if (query.isEmpty()) {
                                    Text(
                                        "请输入内容搜索",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                                    )
                                }
                                if (query.isNotEmpty()) {
                                    Icon(
                                        Icons.Rounded.Clear,
                                        contentDescription = "清空",
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .size(18.dp)
                                            .clickable { query = "" },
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
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(CardSpace),
                    verticalArrangement = Arrangement.spacedBy(CardSpace),
                    modifier = Modifier.height(
                        minOf(((filtered.size + 1) / 2) * 48 + 8, 420).dp,
                    ),
                ) {
                    items(filtered.size) { index ->
                        val (key, name, searchable) = filtered[index]
                        val enabled = searchable && key !in state.blockedSources
                        Row(
                            Modifier
                                .clip(themedShape(12.dp))
                                .background(scheme.surfaceContainerHighest.copy(alpha = 0.3f))
                                .border(1.dp, scheme.outlineVariant.copy(alpha = 0.1f), themedShape(12.dp))
                                .clickable(enabled = searchable) { onToggleSource(key) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CompactSwitch(
                                checked = enabled,
                                enabled = searchable,
                                onCheckedChange = { onToggleSource(key) },
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            // 底部：只搜默认源
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerHighest.copy(alpha = 0.3f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("只搜默认源", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (state.onlyDefaultSource) {
                            "当前只搜索: " + (ApiConfig.get().homeSourceBean?.name ?: "默认源")
                        } else {
                            "打开后将只搜索首页选择的源，不建议开启"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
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

/** 紧凑开关：36x20，M3 原生 Switch 无法缩小到该尺寸 */
@Composable
private fun CompactSwitch(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val track by animateColorAsState(
        if (checked) scheme.primary else scheme.surfaceVariant,
        animationSpec = AppMotion.microSpec(),
        label = "switchTrack",
    )
    val dotX by animateDpAsState(
        if (checked) 18.dp else 2.dp,
        animationSpec = AppMotion.microSpec(),
        label = "switchDot",
    )
    Box(
        Modifier
            .size(width = 36.dp, height = 20.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) track else scheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset(x = dotX)
                .size(16.dp)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(scheme.surface),
        )
    }
}
/** 去除 HTML 标签 */
private fun stripHtml(text: String): String = text.replace(Regex("<[^>]*>"), "")
