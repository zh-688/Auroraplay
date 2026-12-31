@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.EmptyState
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.anim.verticalEdgeFade
import com.github.tvbox.osc.mobile.ui.theme.AppType

import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.ErrorOutline

import androidx.compose.material.icons.Icons

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperSurface
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.data.CategoryItem
import com.github.tvbox.osc.mobile.data.HomeUiState
import com.github.tvbox.osc.mobile.data.ListDisplayStyle
import com.github.tvbox.osc.mobile.data.LoadPhase
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.ui.adaptive.bottomNavClearance
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusTop
import com.github.tvbox.osc.mobile.ui.adaptive.tabContentPadding
import com.github.tvbox.osc.mobile.ui.component.StateHint
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged

/** 内容区左右边距 */
private val ContentPadding = 16.dp

@Composable
fun HomeScreen(
    state: HomeUiState,
    onRetry: () -> Unit,
    onGoSettings: () -> Unit,
    onOpenApi: () -> Unit,
    onRefreshApi: () -> Unit,
    onOpenFolder: (VodItem) -> Unit,
    onFolderBack: () -> Unit,
    onOpenDetail: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit = {},
    onSelectCategory: (String) -> Unit,
    onSelectFilter: (String, String) -> Unit,
    onToggleFilters: () -> Unit,
    onSelectStyle: (ListDisplayStyle) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onSwitchSite: (String) -> Unit,
    onReorderSites: (List<String>) -> Unit = {},
    onPinSite: (String) -> Unit = {},
    onDeleteSite: (String, () -> Unit) -> Unit = { _, _ -> },
    onSearch: () -> Unit = {},
    onHistory: () -> Unit = {},
    onFavorite: () -> Unit = {},
    onCustomSource: () -> Unit = {},
    onSubPageChanged: (Boolean) -> Unit = {},
) {
    var showStylePicker by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var showSites by remember { mutableStateOf(false) }
    var showCategories by remember { mutableStateOf(false) }
    var showTopBar by remember { mutableStateOf(true) }
    val statusTop = stableStatusTop()
    // 顶栏整块高度：展开是状态栏 + 56dp，收起只剩状态栏高度，和页签栏之间不留缝。
    // 只动画顶栏本身的 56dp，状态栏这截在动画外相加：首帧 inset 未到时
    // statusTop 是 0，若把整块塞进动画，inset 到齐后差值会被 260ms 滑出来，
    // 首页刚进来顶部距离小、随后整体下移（2026-12-31 实证）。
    val topBarAnimated by animateDpAsState(
        targetValue = if (showTopBar) TopBarHeight else 0.dp,
        animationSpec = AppMotion.spec(),
        label = "topArea",
    )
    val topAreaHeight = statusTop + topBarAnimated

    Column(
        Modifier
            .fillMaxSize()
            .background(wallpaperSurface(scheme.background))
            // 横屏让出左侧导航栏与挖孔，背景仍铺满
            .tabContentPadding(ignoreVisibility = true),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(topAreaHeight)
                .clipToBounds(),
        ) {
            Box(Modifier.align(Alignment.BottomCenter)) {
                HomeTopBar(
                    sourceName = state.sourceName,
                    logoUrl = state.apiLogo,
                    onLogoClick = onOpenApi,
                    onLogoLongClick = onRefreshApi,
                    onTitleClick = { showSites = true },
                    onSearch = onSearch,
                        onHistory = onHistory,
                    onFavorite = onFavorite,
                    onCustomSource = onCustomSource,
                )
            }
        }
        val bodyModifier = Modifier
            .fillMaxWidth()
            .weight(1f)
        when (state.phase) {
            LoadPhase.Loading -> Box(bodyModifier, contentAlignment = Alignment.Center) {
                com.github.tvbox.osc.mobile.ui.AppLoading()
            }

            LoadPhase.NeedApi -> Box(bodyModifier, contentAlignment = Alignment.Center) {
                StateHint(
                    title = "还没有配置接口",
                    detail = "去设置里填入一个 TVBox 接口地址就能开始",
                    action = {
                        FilledTonalButton(onClick = onGoSettings) { Text("去设置") }
                    },
                )
            }

            LoadPhase.Error -> ErrorBody(
                message = state.message,
                onRetry = onRetry,
                onSwitchSite = { showSites = true },
                onOpenApi = onOpenApi,
                modifier = bodyModifier,
            )

            LoadPhase.Empty, LoadPhase.Ready -> HomeBody(
                state = state,
                modifier = bodyModifier,
                onSelectCategory = onSelectCategory,
                onSelectFilter = onSelectFilter,
                onToggleFilters = onToggleFilters,
                onCycleStyle = { showStylePicker = true },
                onLoadMore = onLoadMore,
                onRefresh = onRefresh,
                onOpenCategories = { showCategories = true },
                onOpenFolder = onOpenFolder,
                onFolderBack = onFolderBack,
                onOpenDetail = onOpenDetail,
                onItemLongPress = { item ->
                    // 长按卡片：震动 + 带片名跳搜索
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onItemLongPress(item)
                },
                onScroll = { _, delta ->
                    if (delta > 5) showTopBar = false
                    else if (delta < -5) showTopBar = true
                },
            )
        }
    }

    SitePickerDialog(
        visible = showSites,
        sites = state.sites,
        activeKey = state.sourceKey,
        canManage = state.canManageSites,
        onPick = { key ->
            showSites = false
            onSwitchSite(key)
        },
        onReorder = onReorderSites,
        onPin = onPinSite,
        onDelete = { key -> onDeleteSite(key) { showSites = false } },
        onDismiss = { showSites = false },
    )

    if (showCategories) {
        CategorySheet(
            classes = state.classes,
            selectedTypeId = state.selectedTypeId,
            // 不在这里关弹窗：点选立即切分类，退出动画播完由 onDismiss 关闭
            onPick = { typeId ->
                if (typeId != state.selectedTypeId) onSelectCategory(typeId)
            },
            onDismiss = { showCategories = false },
        )
    }

    if (showStylePicker) {
        DisplayStyleSheet(
            selected = state.effectiveStyle,
            // 不在这里关弹窗：点选立即换样式，退出动画播完由 onDismiss 关闭
            onPick = { style -> onSelectStyle(style) },
            onDismiss = { showStylePicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeBody(
    state: HomeUiState,
    modifier: Modifier,
    onSelectCategory: (String) -> Unit,
    onSelectFilter: (String, String) -> Unit,
    onToggleFilters: () -> Unit,
    onCycleStyle: () -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onOpenCategories: () -> Unit,
    onScroll: (Boolean, Int) -> Unit,
    onOpenFolder: (VodItem) -> Unit,
    onFolderBack: () -> Unit,
    onOpenDetail: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    Column(modifier.padding(horizontal = ContentPadding)) {
        CategoryBar(
            classes = state.classes,
            selectedTypeId = state.selectedTypeId,
            displayStyle = state.effectiveStyle,
            showFilters = state.showFilters,
            hasFilters = state.filters.isNotEmpty(),
            canGoBack = state.canGoBack,
            onSelect = onSelectCategory,
            onBack = onFolderBack,
            onCycleStyle = onCycleStyle,
            onToggleFilters = onToggleFilters,
            onOpenPicker = onOpenCategories,
        )
        if (state.showFilters && state.filters.isNotEmpty()) {
            FilterBar(
                groups = state.filters,
                selected = state.selectedFilters,
                onSelect = onSelectFilter,
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            // 指示器至少转一会儿，结束后列表按行淡入：数据没变也看得出刷新过
            val refreshFeedback = rememberRefreshFeedback(state.refreshing)
            PullToRefreshBox(
                isRefreshing = state.refreshing || refreshFeedback.holding,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxSize()
                    .swipeToSwitchCategory(state.classes, state.selectedTypeId, onSelectCategory),
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalRefreshPulse provides refreshFeedback) {
                when {
                    state.listPhase == LoadPhase.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        com.github.tvbox.osc.mobile.ui.AppLoading()
                    }

                    state.listPhase == LoadPhase.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Rounded.ErrorOutline,
                            title = "加载失败",
                            message = state.listMessage.ifBlank { null },
                            error = true,
                            primaryActionLabel = "重试",
                            onPrimaryAction = onRefresh,
                        )
                    }

                    state.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Rounded.Movie,
                            title = "暂无数据",
                            message = "这个分类下暂时没有内容，换个分类或刷新试试",
                        ) {
                            TextButton(onClick = onRefresh) { Text("刷新", color = scheme.primary) }
                        }
                    }

                    else -> {
                        // 有缓存/筛选/刷新时旧网格原样留着不降不透明度（变淡后新数据
                        // 到时恢复亮度会闪）；没加载过的分类已在点选时清成加载态。
                        // 新数据直接落位不做条目
                        // 淡入——条目淡入叠封面交叉淡入会整屏透壁纸闪，只留封面一层
                        Box(Modifier.fillMaxSize()) {
                            HomeItemList(
                                state = state,
                                onLoadMore = onLoadMore,
                                onItemTap = onOpenDetail,
                                onItemLongPress = onItemLongPress,
                                onScroll = onScroll,
                            )
                        }
                    }
                }
                }
            }
        }
    }
}
