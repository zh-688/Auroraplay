package com.github.tvbox.osc.mobile.ui.detail

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.activity.compose.BackHandler
import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusBarsPadding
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
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.data.VodLinkCategoryState
import com.github.tvbox.osc.mobile.ui.home.PosterCard
import com.github.tvbox.osc.mobile.ui.theme.SystemBarIconClaim
import com.github.tvbox.osc.mobile.ui.theme.isDarkTone
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperBackground
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 简介超链接的分类列表：
 * 只查当前站源的 categoryContent(tid, pg, extend)，不走关键词搜索。
 */
@Composable
fun VodLinkCategoryScreen(
    state: VodLinkCategoryState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenItem: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit = {},
) {
    // 本页盖在沉浸详情页之上，返回键和系统栏图标都要自己声明，否则会被详情页的处理吃掉。
    // 整页透壁纸（与首页/设置同一张）：系统栏图标随壁纸文字模式，无壁纸随主题底色；
    // 本页的 Page 级声明优先级高于壁纸层，必须给对值，不能再按主题 background 判。
    BackHandler { onBack() }
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val baseScheme = MaterialTheme.colorScheme
    SystemBarIconClaim(
        lightIcons = if (wallpaper.isActive) wallpaper.useLightText else baseScheme.background.isDarkTone(),
    )
    WallpaperBackground(Modifier.fillMaxSize()) {
        val scheme = MaterialTheme.colorScheme
        Column(Modifier.fillMaxSize().horizontalSafePadding()) {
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
                    text = state.title.ifBlank { "分类内容" },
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
                    // VM 用同一 message 字段带「空分类」与「加载失败」两种结果：
                    // 空分类不是错误，不套红色错误态（文案与 VodLinkCategoryViewModel 对齐）
                    val emptyCategory = state.message == "这个分类还没有内容"
                    com.github.tvbox.osc.mobile.ui.EmptyState(
                        icon = if (emptyCategory) Icons.Rounded.SearchOff else Icons.Rounded.ErrorOutline,
                        title = if (emptyCategory) state.message else "加载失败",
                        message = if (emptyCategory) null else state.message,
                        error = !emptyCategory,
                        primaryActionLabel = if (emptyCategory) "重新加载" else "重试",
                        onPrimaryAction = onRetry,
                    )
                }

                else -> LinkCategoryGrid(state, onLoadMore = onLoadMore, onOpenItem = onOpenItem, onItemLongPress = onItemLongPress)
            }
        }
    }
}

@Composable
private fun LinkCategoryGrid(
    state: VodLinkCategoryState,
    onLoadMore: () -> Unit,
    onOpenItem: (VodItem) -> Unit,
    onItemLongPress: (VodItem) -> Unit = {},
) {
    val gridState = rememberLazyGridState()
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val itemCount by rememberUpdatedState(state.items.size)
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .distinctUntilChanged()
            .collect { last -> if (last >= 0 && last >= itemCount - 6) currentOnLoadMore() }
    }
    // 与首页同一列数规则、边距 16、间距 12
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(com.github.tvbox.osc.mobile.ui.adaptive.standardPosterColumns((maxWidth - 32.dp).value.toInt())),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(state.items, key = { index, item -> "${item.sourceKey}#${item.id}#$index" }) { _, item ->
            PosterCard(
                item = item,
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
                    com.github.tvbox.osc.mobile.ui.AppLoading(inline = true)
                }
            }
        }
    }
    }
}
