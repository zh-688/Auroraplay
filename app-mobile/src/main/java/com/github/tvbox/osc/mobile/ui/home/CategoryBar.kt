package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.anim.pressClickable

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppChip
import com.github.tvbox.osc.mobile.ui.theme.appChipGeometry

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.FilterAltOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.data.CategoryItem
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText
import com.github.tvbox.osc.mobile.ui.wallpaper.textColor
import com.github.tvbox.osc.mobile.ui.wallpaper.iconColor
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperSurface
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.data.ListDisplayStyle
import kotlinx.coroutines.flow.first

/** 分类栏：果冻质感页签 + 筛选/样式/分类弹窗三个入口 */
@Composable
fun CategoryBar(
    classes: List<CategoryItem>,
    selectedTypeId: String,
    displayStyle: ListDisplayStyle,
    showFilters: Boolean,
    hasFilters: Boolean,
    canGoBack: Boolean,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
    onCycleStyle: () -> Unit,
    onToggleFilters: () -> Unit,
    onOpenPicker: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val chip = appChipGeometry()
    // 壁纸模式：行底透明、图标切壁纸色
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val hasWallpaper = wallpaper.isActive
    val listState = rememberLazyListState()
    // 切页回来组合重建时直接就位（无动画）；选分类时把选中 chip 滚到行中央
    var firstLayout by remember { mutableStateOf(true) }

    LaunchedEffect(selectedTypeId, classes.size) {
        val index = classes.indexOfFirst { it.id == selectedTypeId }
        if (index < 0) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        if (firstLayout) {
            firstLayout = false
            listState.scrollToItem(index)
        } else {
            centerLazyItem(listState, index, animateRequested = true)
        }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .height(chip.touchHeight)
            .background(wallpaperSurface(scheme.background)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 从文件夹进来的，前面给一个返回上一层的箭头
        if (canGoBack) {
            BarIcon(
                icon = Icons.AutoMirrored.Rounded.ArrowBackIos,
                contentDescription = "返回上一级",
                tint = if (hasWallpaper) wallpaper.iconColor(isPrimary = false) else scheme.onSurfaceVariant,
                onClick = onBack,
                size = 18.dp,
            )
            Spacer(Modifier.width(4.dp))
        }
        // 芯片行铺满整行宽、从右侧按钮底板下面滑过（无渐变遮罩，滑到哪盖到哪）；
        // 底板是与芯片同高的实心胶囊浮在上层，按钮永远看得清。右侧不再留空白：
        // 底板宽 = 按钮个数 × 24dp，尾部内边距只多 4dp 间距，滑到底最后一个
        // 芯片正好停在底板左边不被盖。底板实色 surfaceVariant、图标走主题色，
        // 深浅色与壁纸下对比都成立（壁纸白字压浅底板会看不清，故不用壁纸色）。
        val plateButtonCount = (if (hasFilters) 1 else 0) + 1 + (if (classes.size > 5) 1 else 0)
        val plateWidth = ChipRowPlateSegmentWidth * plateButtonCount
        Box(
            Modifier
                .weight(1f)
                .height(chip.touchHeight),
        ) {
            LazyRow(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(end = plateWidth + 4.dp),
                horizontalArrangement = Arrangement.spacedBy(LocalThemeConfig.current.homeCategorySpacingDp.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 站源分类 id 可能重复（站源多分类同名），key 附索引防崩溃
                itemsIndexed(classes, key = { index, item -> "${item.id}#$index" }) { _, item ->
                    CategoryChip(
                        name = item.name,
                        selected = item.id == selectedTypeId,
                        onClick = { onSelect(item.id) },
                    )
                }
            }
            // 底板视觉与芯片同高居中，点击段保持整行高（上下透明可点）
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .height(chip.touchHeight),
            ) {
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .width(plateWidth)
                        .height(chip.height)
                        .clip(RoundedCornerShape(chip.height / 2))
                        .background(scheme.surfaceVariant),
                )
                Row(
                    Modifier.fillMaxHeight(),
                    verticalAlignment = Alignment.CenterVertically,
                    ) {
                    if (hasFilters) {
                        ChipRowPlateSegment(
                            icon = if (showFilters) Icons.Rounded.FilterAlt else Icons.Rounded.FilterAltOff,
                            contentDescription = if (showFilters) "隐藏筛选" else "显示筛选",
                            tint = if (showFilters) scheme.primary else scheme.onSurfaceVariant,
                            onClick = onToggleFilters,
                        )
                }
                ChipRowPlateSegment(
                    icon = styleIcon(displayStyle),
                    contentDescription = displayStyle.label,
                    tint = scheme.onSurfaceVariant,
                    onClick = onCycleStyle,
                )
                if (classes.size > 5) {
                    ChipRowPlateSegment(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "全部分类",
                        tint = scheme.onSurfaceVariant,
                        onClick = onOpenPicker,
                    )
                }
                }
            }
        }
    }
}

/** 芯片行右侧底板里每个按钮占的宽；底板高与芯片视觉高一致 */
internal val ChipRowPlateSegmentWidth = 24.dp

/**
 * 芯片行右侧实心底板上的一个按钮段：底色由外层胶囊/圆形底板给，
 * 这里只管 18dp 图标居中与点击（无水波纹，避免溢出底板形状）。
 * 分类行三按钮共用一条胶囊底板，筛选行展开钮是同高同色的圆形底板，
 * 两处都用这一段，尺寸/图标/点击手感一致。
 */
@Composable
internal fun ChipRowPlateSegment(
    icon: ImageVector,
    contentDescription: String?,
    tint: Color,
    onClick: () -> Unit,
    width: Dp = ChipRowPlateSegmentWidth,
) {
    Box(
        Modifier
            .width(width)
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun CategoryChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // 壁纸模式：分类 chip 使用半透明玻璃样式
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val hasWallpaper = wallpaper.isActive
    val chip = appChipGeometry()
    val shape = RoundedCornerShape(chip.radius)
    val isLight = scheme.surface.luminance() > 0.5f
    val useLightText = wallpaper.useLightText
    // 壁纸下选中 chip 反色（浅字模式=白玻璃黑字，深字模式=黑玻璃白字），未选中随文字模式
    val jellyBgTarget = when {
        hasWallpaper && selected ->
            if (useLightText) Color.White.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.35f)
        hasWallpaper ->
            if (useLightText) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.12f)
        selected -> scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val jellyBorderTarget = when {
        hasWallpaper && selected ->
            if (useLightText) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.45f)
        hasWallpaper ->
            if (useLightText) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.35f)
        selected -> scheme.primary.copy(alpha = 0.75f)
        else -> Color.White.copy(alpha = 0.35f)
    }
    val topLightTarget = Color.White.copy(alpha = if (selected) 0.28f else 0.22f)
    val textColorTarget = when {
        hasWallpaper && selected -> if (useLightText) Color.Black.copy(alpha = 0.87f) else Color.White
        hasWallpaper -> wallpaper.textColor()
        selected -> scheme.onPrimaryContainer
        else -> scheme.onSurface
    }
    // 选中态颜色过渡，不硬切
    val jellyBg by animateColorAsState(jellyBgTarget, AppMotion.microSpec(), label = "chipBg")
    val jellyBorder by animateColorAsState(jellyBorderTarget, AppMotion.microSpec(), label = "chipBorder")
    val topLight by animateColorAsState(topLightTarget, AppMotion.microSpec(), label = "chipLight")
    val textColor by animateColorAsState(textColorTarget, AppMotion.microSpec(), label = "chipText")
    val lightBg by animateColorAsState(
        if (selected) scheme.primaryContainer else scheme.surface, AppMotion.microSpec(), label = "chipLightBg",
    )
    val lightBorder by animateColorAsState(
        if (selected) scheme.primary else scheme.outlineVariant, AppMotion.microSpec(), label = "chipLightBorder",
    )
    // 壁纸白字加轻阴影：浅色区域也清晰；仅白字时加
    val whiteTextShadow = hasWallpaper && (useLightText != selected)
    // 外层即行高承接触摸，内层是看得见的 chip（与筛选 chip 共用一套几何）
    Box(
        Modifier
            .height(chip.touchHeight)
            .clip(shape)
            .pressClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(chip.height)
                .widthIn(max = AppChip.MaxWidth)
                .clip(shape)
                .then(
                    if (!hasWallpaper && isLight) {
                        Modifier.background(lightBg)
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
                        lightBorder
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
                fontSize = AppType.Title,
                // 裁掉 CJK 字体上下边距，使文字视觉大小与右侧 20dp 图标协调
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                    shadow = if (whiteTextShadow) {
                        androidx.compose.ui.graphics.Shadow(
                            color = Color.Black.copy(alpha = 0.26f),
                            blurRadius = 1.5f,
                            offset = Offset(0f, 0.5f),
                        )
                    } else null,
                ),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = textColor,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

fun styleIcon(style: ListDisplayStyle): ImageVector = when (style) {
    ListDisplayStyle.Grid -> Icons.Rounded.GridView
    ListDisplayStyle.LargeGrid -> Icons.Rounded.ViewModule
    ListDisplayStyle.Banner -> Icons.Rounded.Slideshow
    ListDisplayStyle.List -> Icons.AutoMirrored.Rounded.ViewList
    ListDisplayStyle.List2 -> Icons.Rounded.ViewAgenda
    ListDisplayStyle.TextList -> Icons.AutoMirrored.Rounded.FormatListBulleted
    ListDisplayStyle.Card -> Icons.Rounded.CropLandscape
}

/** 把 index 项滚到视口中央 */
internal suspend fun centerLazyItem(listState: androidx.compose.foundation.lazy.LazyListState, index: Int, animateRequested: Boolean) {
    // 分类/筛选居中滚动归速度总闸：关=直接落位
    val animate = animateRequested && !com.github.tvbox.osc.mobile.ui.anim.AppMotion.speedOff
    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    val viewport = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
    if (info != null && viewport > 0) {
        val delta = (info.offset + info.size / 2f) - viewport / 2f
        if (kotlin.math.abs(delta) < 1f) return
        if (animate) listState.animateScrollBy(delta) else listState.scrollBy(delta)
    } else {
        if (animate) listState.animateScrollToItem(index) else listState.scrollToItem(index)
    }
}
