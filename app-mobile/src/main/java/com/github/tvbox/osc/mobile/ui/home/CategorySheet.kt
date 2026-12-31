package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppChip
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.appChipGeometry

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.anim.AppBottomSheet
import com.github.tvbox.osc.mobile.data.CategoryItem

/** 分类超过 5 个时从分类栏下拉打开的全部分类 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategorySheet(
    classes: List<CategoryItem>,
    selectedTypeId: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismiss = onDismiss) { close ->
        val scheme = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth()) {
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = minOf(420.dp, com.github.tvbox.osc.mobile.ui.adaptive.adaptiveSheetHeight(0.6f, 0.62f)))
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            ) {
                // 横向间距跟分类列间距设置；纵向不另加：格子外层行高含行间距，行间空隙即设置值
                val spacing = LocalThemeConfig.current.homeCategorySpacingDp.dp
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
                    classes.forEach { item ->
                        CategoryCell(
                            item = item,
                            selected = item.id == selectedTypeId,
                            width = cellWidth,
                            modifier = Modifier.align(Alignment.CenterVertically),
                            onClick = { close { onPick(item.id) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCell(
    item: CategoryItem,
    selected: Boolean,
    width: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val chip = appChipGeometry()
    // 与首页分类 chip 同一套几何：外层至少行高触摸、内层至少视觉高；
    // 长分类名两行时内层随文字长高，不截断成一行
    Box(
        modifier
            .width(width)
            .heightIn(min = chip.touchHeight)
            .clip(RoundedCornerShape(chip.radius))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = chip.height)
                .clip(RoundedCornerShape(chip.radius))
                .background(if (selected) scheme.primaryContainer else scheme.surface)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = RoundedCornerShape(chip.radius),
                )
                .padding(horizontal = AppChip.HorizontalPadding, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = item.name,
                fontSize = AppType.Body,
                // 与首页 chip 一致裁掉字体上下边距，文字上下留白不比首页多一截
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) scheme.primary else scheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
