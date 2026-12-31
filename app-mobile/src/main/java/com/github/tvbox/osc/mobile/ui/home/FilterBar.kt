package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.anim.pressClickable

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppChip

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.data.FilterGroup
import com.github.tvbox.osc.mobile.data.FilterOption
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperSurface
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import com.github.tvbox.osc.mobile.ui.wallpaper.textColor
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** 选项超过这个数就在弹窗里选 */
private const val EXPAND_OPTION_THRESHOLD = 5

/** 最多显示这么多行，超出的部分靠上下滑动 */
private const val MAX_VISIBLE_ROWS = 4

/** 筛选栏：每行一组，组内横向滚动，组多时整栏内部滚动 */
@Composable
fun FilterBar(
    groups: List<FilterGroup>,
    selected: Map<String, String>,
    onSelect: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var sheetGroup by remember { mutableStateOf<FilterGroup?>(null) }
    // 横屏手机屏高只有三百多 dp：筛选最多露两行，其余进「更多」，列表才放得下
    val maxRows = if (com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().let { it.landscape && it.heightDp < 720 }) 2 else MAX_VISIBLE_ROWS
    val visibleRows = groups.size.coerceAtMost(maxRows)

    Column(modifier.fillMaxWidth().background(wallpaperSurface(scheme.background))) {
        LazyColumn(Modifier.height(AppChip.TouchHeight * visibleRows)) {
            // 源站可能返回重复的筛选 key（如 cate_id），key 必须带索引，否则 LazyColumn 直接崩
            itemsIndexed(groups, key = { index, group -> "${group.key}#$index" }) { index, group ->
                val canExpand = group.options.size > EXPAND_OPTION_THRESHOLD
                val rowState = rememberLazyListState()
                val selectedValue = selected[group.key].orEmpty()
                // 面板选完/点 chip 后把选中项滚到行中央
                var rowInit by remember { mutableStateOf(true) }
                LaunchedEffect(selectedValue, group.options.size) {
                    val index = group.options.indexOfFirst { it.value == selectedValue }
                    if (index < 0) return@LaunchedEffect
                    snapshotFlow { rowState.layoutInfo.totalItemsCount }.first { it > 0 }
                    if (rowInit) {
                        rowInit = false
                        centerLazyItem(rowState, index, animate = false)
                    } else {
                        centerLazyItem(rowState, index, animate = true)
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(AppChip.TouchHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (group.name.isNotEmpty()) {
                        Text(
                            text = group.name,
                            fontSize = AppType.Caption,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(min = 36.dp, max = 72.dp).padding(end = 8.dp),
                        )
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        LazyRow(
                            state = rowState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(end = if (canExpand) 40.dp else 0.dp),
                            horizontalArrangement = Arrangement.spacedBy(LocalThemeConfig.current.filterItemSpacingDp.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            itemsIndexed(
                                group.options,
                                key = { optionIndex, option -> "${option.name}\u0000${option.value}#$optionIndex" },
                            ) { _, option ->
                                FilterChip(
                                    name = option.name,
                                    selected = option.value == selected[group.key].orEmpty(),
                                    // 已选中再点一次取消这个筛选组（源没给「全部」也能取消）
                                    onClick = {
                                        if (option.value.isNotEmpty() && option.value == selected[group.key].orEmpty()) {
                                            onSelect(group.key, "")
                                        } else {
                                            onSelect(group.key, option.value)
                                        }
                                    },
                                )
                            }
                        }
                        if (canExpand) {
                            // 整块 40dp 宽 × 行高（触摸高 32dp）都可点，28dp 圆钮在行内垂直居中
                            Box(
                                Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .background(wallpaperSurface(scheme.background))
                                    .clickable(
                                        interactionSource = remember {
                                            androidx.compose.foundation.interaction.MutableInteractionSource()
                                        },
                                        indication = null,
                                    ) { sheetGroup = group }
                                    .padding(start = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(scheme.surfaceVariant),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "展开${group.name.ifEmpty { "筛选" }}",
                                        tint = scheme.primary,
                                        modifier = Modifier.size(AppIcon.Sm),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (groups.size > maxRows) {
            Text(
                text = "↕ 上下滑动查看更多筛选",
                fontSize = AppType.Caption,
                color = scheme.onSurface.copy(alpha = 0.45f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp),
            )
        }
    }

    sheetGroup?.let { group ->
        FilterGroupSheet(
            group = group,
            currentValue = selected[group.key].orEmpty(),
            // 不在这里关弹窗：点选立即生效，退出动画播完由 onDismiss 关闭
            onPick = { value ->
                onSelect(group.key, if (value.isNotEmpty() && value == selected[group.key].orEmpty()) "" else value)
            },
            onDismiss = { sheetGroup = null },
        )
    }
}

@Composable
internal fun FilterChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(AppChip.Radius)
    val isLight = scheme.surface.luminance() > 0.5f
    // 壁纸下走半透明果冻底+描边（同 CategoryBar 分类 chip）：浅色主题壁纸下
    // 原来 unselected 底是全透明，只剩描边浮在壁纸上，与分类 chip 不一致
    val wallpaper by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state
        .collectAsStateWithLifecycle()
    val hasWallpaper = wallpaper.isActive
    val useLightText = wallpaper.useLightText
    val jellyBg = when {
        hasWallpaper && selected ->
            if (useLightText) Color.White.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.35f)
        hasWallpaper ->
            if (useLightText) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.12f)
        selected -> scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val jellyBorder = when {
        hasWallpaper && selected ->
            if (useLightText) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.45f)
        hasWallpaper ->
            if (useLightText) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.35f)
        selected -> scheme.primary.copy(alpha = 0.55f)
        else -> Color.White.copy(alpha = 0.32f)
    }
    val topLight = Color.White.copy(alpha = if (selected) 0.32f else 0.2f)
    val textColor = when {
        hasWallpaper && selected -> if (useLightText) Color.Black.copy(alpha = 0.87f) else Color.White
        hasWallpaper -> wallpaper.textColor()
        selected -> scheme.onPrimaryContainer
        else -> scheme.onSurface
    }
    // 外层 32dp 即行高承接触摸，内层 28dp 是看得见的 chip（与分类 chip 共用 AppChip）。
    // 内层必须 contentAlignment=Center：原来整块 Box 没设居中（默认左上），
    // 文字就贴顶、下面空一大块。
    Box(
        Modifier
            .height(AppChip.TouchHeight)
            .clip(shape)
            .pressClickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(AppChip.Height)
                .widthIn(max = AppChip.MaxWidth)
                .clip(shape)
                .then(
                    if (!hasWallpaper && isLight) {
                        Modifier.background(if (selected) scheme.primaryContainer else scheme.surface)
                    } else {
                        Modifier.background(
                            Brush.linearGradient(
                                colorStops = arrayOf(0f to topLight, 0.7f to jellyBg),
                                start = Offset.Zero,
                                end = Offset.Infinite,
                            ),
                        )
                    },
                )
                .border(
                    width = com.github.tvbox.osc.mobile.ui.theme.AppStroke,
                    color = if (!hasWallpaper && isLight) {
                        if (selected) scheme.primary else scheme.outlineVariant
                    } else {
                        jellyBorder
                    },
                    shape = shape,
                )
                .padding(horizontal = AppChip.HorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name,
                fontSize = AppType.BodySmall,
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 单个筛选组的弹窗：流式排列，点中即选中并关闭 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterGroupSheet(
    group: FilterGroup,
    currentValue: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 壁纸模式下页面的 surface 是透明的：面板由 AppBottomSheet 恢复原主题实底
    com.github.tvbox.osc.mobile.ui.anim.AppBottomSheet(onDismiss = onDismiss) { close ->
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = group.name.ifEmpty { "筛选" },
                fontSize = AppType.Title,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            )
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            ) {
                // 横向间距 6dp；纵向不另加：格子外层 32dp 触摸高含上下各 2dp，行间可见空隙 4dp
                val spacing = 6.dp
                val columns = ((maxWidth + spacing) / 108.dp).toInt().coerceIn(2, 5)
                val density = LocalDensity.current
                val cellWidth = with(density) {
                    val gap = spacing.roundToPx()
                    val total = maxWidth.roundToPx()
                    ((total - gap * (columns - 1)) / columns).toDp()
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    group.options.forEach { option ->
                        FilterOptionCell(
                            option = option,
                            selected = option.value == currentValue,
                            width = cellWidth,
                            onClick = { close { onPick(option.value) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterOptionCell(
    option: FilterOption,
    selected: Boolean,
    width: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // 与首页筛选 chip 同一套：外层 32dp 触摸、内层 28dp 视觉框
    Box(
        Modifier
            .width(width)
            .height(AppChip.TouchHeight)
            .clip(RoundedCornerShape(AppChip.Radius))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(AppChip.Height)
                .clip(RoundedCornerShape(AppChip.Radius))
                .background(if (selected) scheme.primaryContainer else wallpaperSurface(scheme.surface))
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = RoundedCornerShape(AppChip.Radius),
                )
                .padding(horizontal = AppChip.HorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = option.name,
                fontSize = AppType.BodySmall,
                // 与首页 chip 一致裁掉字体上下边距，文字上下留白不比首页多一截
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
                color = if (selected) scheme.primary else scheme.onSurface,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
