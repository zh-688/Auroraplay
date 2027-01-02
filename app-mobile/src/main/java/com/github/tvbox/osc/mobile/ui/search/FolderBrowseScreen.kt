package com.github.tvbox.osc.mobile.ui.search

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.data.FolderBrowseState
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.ui.home.POSTER_RATIO
import com.github.tvbox.osc.mobile.ui.home.PosterCard
import com.github.tvbox.osc.mobile.ui.home.PosterGridEdgePadding
import com.github.tvbox.osc.mobile.ui.home.PosterGridSpacing
import com.github.tvbox.osc.mobile.ui.home.PosterGridTopPadding
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 文件夹浏览页：按条目的站源拉分类列表，点文件夹再往下钻一层。
 * 入口是搜索结果等跨站源列表，所以不能挂在首页的分类页签上。
 */
@Composable
fun FolderBrowseScreen(
    state: FolderBrowseState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenItem: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(scheme.background).horizontalSafePadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .stableStatusBarsPadding()
                .height(56.dp)
                .padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(AppIcon.Md),
                )
            }
            Text(
                text = state.title,
                modifier = Modifier.weight(1f),
                fontSize = AppType.Headline,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                com.github.tvbox.osc.mobile.ui.AppLoading()
            }

            state.message.isNotEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // VM 同一 message 字段带空分类与真失败，按文案区分（与 VodLinkCategoryScreen 一致）
                val emptyCategory = state.message.contains("还没有内容")
                com.github.tvbox.osc.mobile.ui.EmptyState(
                    icon = if (emptyCategory) Icons.Rounded.FolderOpen else Icons.Rounded.ErrorOutline,
                    title = if (emptyCategory) "这个分类还没有内容" else "加载失败",
                    message = if (emptyCategory) null else state.message,
                    error = !emptyCategory,
                    primaryActionLabel = if (emptyCategory) "重新加载" else "重试",
                    onPrimaryAction = onRetry,
                )
            }

            else -> FolderGrid(state, onLoadMore = onLoadMore, onOpenItem = onOpenItem, onItemLongPress = onItemLongPress)
        }
    }
}

@Composable
private fun FolderGrid(
    state: FolderBrowseState,
    onLoadMore: () -> Unit,
    onOpenItem: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val gridState = rememberLazyGridState()
    // 每层记滚动位置：钻进去再返回回到刚才看的地方，不回顶部
    val scrollPositions = remember { HashMap<String, Pair<Int, Int>>() }
    var previousTitle by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.title, state.items.isEmpty()) {
        val previous = previousTitle
        if (previous != null && previous != state.title) {
            val position = gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
            if (position.first > 0 || position.second > 0) {
                scrollPositions[previous] = position
            } else {
                scrollPositions.remove(previous)
            }
            previousTitle = state.title
        } else if (previous == null) {
            previousTitle = state.title
        }
        if (state.items.isEmpty()) return@LaunchedEffect
        val saved = scrollPositions[state.title]
        if (saved != null) {
            gridState.scrollToItem(saved.first.coerceAtMost(state.items.lastIndex), saved.second)
        } else if (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0) {
            gridState.scrollToItem(0)
        }
    }
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val itemCount by rememberUpdatedState(state.items.size)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { last -> if (last >= 0 && last >= itemCount - 6) currentOnLoadMore() }
    }
    // 与首页/搜索同一列数规则与网格几何（边距 16、间距 12、顶距 8）
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(com.github.tvbox.osc.mobile.ui.adaptive.standardPosterColumns((maxWidth - PosterGridEdgePadding * 2).value.toInt())),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = PosterGridEdgePadding, end = PosterGridEdgePadding,
            top = PosterGridTopPadding, bottom = 40.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(PosterGridSpacing),
        verticalArrangement = Arrangement.spacedBy(PosterGridSpacing),
    ) {
        itemsIndexed(state.items, key = { index, item -> "${item.sourceKey}#${item.id}#$index" }) { _, item ->
            val oval = item.style?.type.equals("oval", true)
            PosterCard(
                item = item,
                ratio = if (oval) 1f else item.style?.ratio?.takeIf { it > 0f } ?: POSTER_RATIO,
                oval = oval,
                onClick = { onOpenItem(item) },
                onLongClick = { onItemLongPress(item) },
            )
        }
        if (state.loadingMore) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = scheme.primary)
                }
            }
        }
    }
    }
}
