@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.EmptyState
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.anim.verticalEdgeFade

import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.ErrorOutline

import androidx.compose.material.icons.Icons

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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

/** 列表滚到离底还有这么多项时开始加载下一页 */
private const val LOAD_MORE_AHEAD = 1

/** 网格/列表底部的留白，避开底部导航 */
private val ListBottomPadding = 100.dp

/** 列表本体：按站源/用户样式排版 */
@Composable
internal fun HomeItemList(
    state: HomeUiState,
    onLoadMore: () -> Unit,
    onItemTap: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit,
) {
    // 站源在接口里声明了 style（rect/oval/list）时按它排版；用户手动切过就听用户的
    val effectiveStyle = state.effectiveStyle
    // 比例始终按源声明的走（手动切只换排版），条目自己带 style 时按条目
    val posterRatio = state.sourceStyle?.ratio?.takeIf { it > 0f } ?: POSTER_RATIO
    val oval = state.sourceStyle?.type.equals("oval", true)
    // 网格不随分类销毁：切换加载中旧内容原样留着，新数据直接落位并回顶部，不硬切闪屏
    var shownTypeId by remember { mutableStateOf(state.selectedTypeId) }
    LaunchedEffect(state.selectedTypeId, state.listSwitching) {
        if (!state.listSwitching) shownTypeId = state.selectedTypeId
    }
    // 每层（分类/文件夹）各自记滚动位置：进文件夹再返回、切分类再切回，
    // 都回到刚才看的地方，不再一律回顶部
    val scrollPositions = remember { HashMap<String, Pair<Int, Int>>() }
    key(effectiveStyle, posterRatio, oval) {
        // 所有样式都走网格（列表样式在宽屏上并排多列），滚动位置统一读网格
        val gridState = rememberLazyGridState()
        com.github.tvbox.osc.mobile.ui.adaptive.NavigationScrollToTop(gridState)
        var previousTypeId by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(shownTypeId, state.items.isEmpty()) {
            val previous = previousTypeId
            if (previous != null && previous != shownTypeId) {
                // 切层这一刻网格还停在上一层的位置，先记下再恢复本层
                val position = gridState.firstVisibleItemIndex to
                    gridState.firstVisibleItemScrollOffset
                if (position.first > 0 || position.second > 0) {
                    scrollPositions[previous] = position
                } else {
                    scrollPositions.remove(previous)
                }
                previousTypeId = shownTypeId
            } else if (previous == null) {
                previousTypeId = shownTypeId
            }
            if (state.items.isEmpty()) return@LaunchedEffect
            val saved = scrollPositions[shownTypeId]
            if (saved != null) {
                gridState.scrollToItem(
                    saved.first.coerceAtMost(state.items.lastIndex),
                    saved.second,
                )
            } else if (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0) {
                gridState.scrollToItem(0)
            }
        }
        ContentByStyle(
            state = state,
            style = effectiveStyle,
            posterRatio = posterRatio,
            oval = oval,
            onLoadMore = onLoadMore,
            gridState = gridState,
            onItemTap = onItemTap,
            onItemLongPress = onItemLongPress,
        )
    }
}

@Composable
private fun ContentByStyle(
    state: HomeUiState,
    style: ListDisplayStyle,
    posterRatio: Float,
    oval: Boolean,
    onLoadMore: () -> Unit,
    gridState: LazyGridState,
    onItemTap: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit,
) {
    when (style) {
        ListDisplayStyle.Grid -> PosterGrid(
            state = state,
            isLarge = false,
            ratio = posterRatio,
            oval = oval,
            onLoadMore = onLoadMore,
            gridState = gridState,
            onItemTap = onItemTap,
            onItemLongPress = onItemLongPress,
        )

        ListDisplayStyle.LargeGrid -> PosterGrid(
            state = state,
            isLarge = true,
            ratio = posterRatio,
            oval = oval,
            onLoadMore = onLoadMore,
            gridState = gridState,
            onItemTap = onItemTap,
            onItemLongPress = onItemLongPress,
        )

        ListDisplayStyle.Banner -> BannerGrid(state, onLoadMore = onLoadMore, gridState = gridState, onItemTap = onItemTap, onItemLongPress = onItemLongPress)
        ListDisplayStyle.List -> CardList(state, onLoadMore = onLoadMore, gridState = gridState) { item ->
            ListCard(item, onClick = { onItemTap(item) }, onLongClick = { onItemLongPress(item) })
        }

        ListDisplayStyle.List2 -> CardList(state, onLoadMore = onLoadMore, gridState = gridState) { item ->
            CompactCard(item, onClick = { onItemTap(item) }, onLongClick = { onItemLongPress(item) })
        }

        ListDisplayStyle.TextList -> CardList(state, onLoadMore = onLoadMore, gridState = gridState, minCardWidth = 300.dp) { item ->
            TextListCard(item, onClick = { onItemTap(item) }, onLongClick = { onItemLongPress(item) })
        }

        ListDisplayStyle.Card -> CardList(state, onLoadMore = onLoadMore, gridState = gridState) { item ->
            LargeCard(
                item,
                modifier = Modifier.padding(bottom = 16.dp),
                onClick = { onItemTap(item) },
                onLongClick = { onItemLongPress(item) },
            )
        }
    }
}

@Composable
private fun PosterGrid(
    state: HomeUiState,
    isLarge: Boolean,
    ratio: Float,
    oval: Boolean,
    onLoadMore: () -> Unit,
    gridState: LazyGridState,
    onItemTap: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit,
) {
    LoadMoreEffect(
        state = state,
        lastVisibleIndex = { gridState.lastVisibleIndex() },
        onLoadMore = onLoadMore,
    )
    val itemKeys = remember(state.items) { uniqueKeysOf(state.items) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    // 按实际可用宽度算列数：横屏/平板自动加列，侧边导航让出的宽度不算
    val columns = gridColumns(
        screenWidthDp = listWidthDp(maxWidth),
        style = if (isLarge) ListDisplayStyle.LargeGrid else ListDisplayStyle.Grid,
        isWide = ratio > 1.2f,
    )
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize().verticalEdgeFade(gridState.canScrollBackward, gridState.canScrollForward),
        contentPadding = PaddingValues(top = PosterGridTopPadding, bottom = bottomNavClearance(ListBottomPadding, ignoreVisibility = true)),
        horizontalArrangement = Arrangement.spacedBy(PosterGridSpacing),
        verticalArrangement = Arrangement.spacedBy(PosterGridSpacing),
    ) {
        gridItemsIndexed(state.items, key = { index, _ -> itemKeys[index] }) { index, item ->
            val itemOval = item.style?.type.equals("oval", true) ||
                (item.style == null && oval)
            RefreshEntrance(index, columns, gridState, Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)) {
                PosterCard(
                    item,
                    // oval holder 始终按 1:1 裁切，不能沿用海报比例导致椭圆。
                    ratio = if (itemOval) 1f else item.style?.ratio?.takeIf { it > 0f } ?: ratio,
                    oval = itemOval,
                    onClick = { onItemTap(item) },
                    onLongClick = { onItemLongPress(item) },
                )
            }
        }
        if (state.loadingMore) {
            item(span = { GridItemSpan(maxLineSpan) }) { LoadingMoreRow() }
        }
    }
    }
}

@Composable
private fun BannerGrid(
    state: HomeUiState,
    onLoadMore: () -> Unit,
    gridState: LazyGridState,
    onItemTap: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit,
) {
    LoadMoreEffect(
        state = state,
        lastVisibleIndex = { gridState.lastVisibleIndex() },
        onLoadMore = onLoadMore,
    )
    val itemKeys = remember(state.items) { uniqueKeysOf(state.items) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val columns = gridColumns(listWidthDp(maxWidth), ListDisplayStyle.Banner)
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize().verticalEdgeFade(gridState.canScrollBackward, gridState.canScrollForward),
        contentPadding = PaddingValues(top = PosterGridTopPadding, bottom = bottomNavClearance(ListBottomPadding, ignoreVisibility = true)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        gridItemsIndexed(state.items, key = { index, _ -> itemKeys[index] }) { index, item ->
            RefreshEntrance(index, columns, gridState, Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)) {
                BannerCard(item, onClick = { onItemTap(item) }, onLongClick = { onItemLongPress(item) })
            }
        }
        if (state.loadingMore) {
            item(span = { GridItemSpan(maxLineSpan) }) { LoadingMoreRow() }
        }
    }
    }
}

@Composable
private fun CardList(
    state: HomeUiState,
    onLoadMore: () -> Unit,
    gridState: LazyGridState,
    /** 单列卡片在宽屏上的最小卡宽：放得下两张就并排，竖屏手机保持单列 */
    minCardWidth: androidx.compose.ui.unit.Dp = 340.dp,
    itemContent: @Composable (VodItem) -> Unit,
) {
    LoadMoreEffect(
        state = state,
        lastVisibleIndex = { gridState.lastVisibleIndex() },
        onLoadMore = onLoadMore,
    )
    val itemKeys = remember(state.items) { uniqueKeysOf(state.items) }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val inner = maxWidth
        val columns = if (maxWidth < 600.dp) 1 else com.github.tvbox.osc.mobile.ui.adaptive.adaptiveColumns(inner, minCardWidth, 12.dp, max = 4)
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize().verticalEdgeFade(gridState.canScrollBackward, gridState.canScrollForward),
            contentPadding = PaddingValues(top = PosterGridTopPadding, bottom = bottomNavClearance(ListBottomPadding, ignoreVisibility = true)),
            horizontalArrangement = Arrangement.spacedBy(PosterGridSpacing),
        ) {
            gridItemsIndexed(state.items, key = { index, _ -> itemKeys[index] }) { index, item ->
                RefreshEntrance(index, columns, gridState, Modifier.animateItem(fadeInSpec = null, placementSpec = null, fadeOutSpec = null)) { itemContent(item) }
            }
            if (state.loadingMore) {
                item(span = { GridItemSpan(maxLineSpan) }) { LoadingMoreRow() }
            }
        }
    }
}

/** 网格列数用的「屏宽」：首页外层已有左右 16 边距，列数按整屏宽算 */
private fun listWidthDp(maxWidth: androidx.compose.ui.unit.Dp): Int =
    (maxWidth.value + 32f).toInt()

@Composable
private fun LoadingMoreRow() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        com.github.tvbox.osc.mobile.ui.AppLoading(inline = true)
    }
}

/** 滚动到接近末尾时请求下一页 */
@Composable
private fun LoadMoreEffect(
    state: HomeUiState,
    lastVisibleIndex: () -> Int,
    onLoadMore: () -> Unit,
) {
    // 分类切换时即使条数和 hasMore 恰好相同，也要重新检查当前滚动位置。
    LaunchedEffect(state.selectedTypeId, state.items.size, state.hasMore) {
        snapshotFlow { lastVisibleIndex() }
            .distinctUntilChanged()
            .collect { last ->
                if (last >= 0 && last >= state.items.size - 1 - LOAD_MORE_AHEAD) onLoadMore()
            }
    }
}

private fun LazyGridState.lastVisibleIndex(): Int =
    layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1

private fun VodItem.keyOf(): String = id.ifEmpty { name + pic }

/**
 * 站源列表可能出现完全相同的条目（站源聚合常见），key 重复会崩 LazyList —— 重复项附序号去重。
 * 照搜索页写法一次 O(n) 预计算全部 key；旧写法每个 item 全表扫描是 O(n²)。
 */
private fun uniqueKeysOf(items: List<VodItem>): List<String> {
    val seen = HashMap<String, Int>()
    return items.map { item ->
        val base = item.keyOf()
        val n = seen.getOrDefault(base, 0)
        seen[base] = n + 1
        if (n == 0) base else "$base#$n"
    }
}

private fun gridColumns(
    screenWidthDp: Int,
    style: ListDisplayStyle,
    isWide: Boolean = false,
): Int {
    val available = screenWidthDp - 32
    // 源给了横图比例时按宽卡片排，手机上两列才不会挤成小横条
    if (isWide && (style == ListDisplayStyle.Grid || style == ListDisplayStyle.LargeGrid)) {
        return when {
            available >= 1200 -> 4
            available >= 760 -> 3
            else -> 2
        }
    }
    return when (style) {
        ListDisplayStyle.Grid -> com.github.tvbox.osc.mobile.ui.adaptive.standardPosterColumns(available)

        ListDisplayStyle.LargeGrid -> when {
            available >= 1000 -> 6
            available >= 800 -> 5
            available >= 600 -> 4
            available >= 400 -> 3
            else -> 2
        }

        ListDisplayStyle.Banner -> when {
            screenWidthDp >= 1200 -> 5
            screenWidthDp >= 900 -> 4
            screenWidthDp >= 700 -> 3
            else -> 2
        }

        else -> 1
    }
}

@Composable
internal fun ErrorBody(
    message: String,
    onRetry: () -> Unit,
    onSwitchSite: () -> Unit,
    onOpenApi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        EmptyState(
            icon = Icons.Rounded.ErrorOutline,
            title = "接口加载失败",
            message = message.ifBlank { null },
            error = true,
            primaryActionLabel = "重试",
            onPrimaryAction = onRetry,
            actions = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onSwitchSite) { Text("切换站源") }
                    OutlinedButton(onClick = onOpenApi) { Text("切换接口") }
                }
            },
        )
    }
}


/** 刷新结束时按行淡入上浮；没在播脉冲时不挂图层原样放内容
 *  （冷启动首帧/回前台少一整屏离屏图层重画，见 RefreshFeedback.pulsing） */
@Composable
private fun RefreshEntrance(index: Int, columns: Int, grid: LazyGridState, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val feedback = LocalRefreshPulse.current
    if (feedback == null || !feedback.pulsing) {
        Box(modifier, propagateMinConstraints = true) { content() }
        return
    }
    Box(modifier.refreshEntrance(feedback.pulse, index, columns, grid), propagateMinConstraints = true) { content() }
}
