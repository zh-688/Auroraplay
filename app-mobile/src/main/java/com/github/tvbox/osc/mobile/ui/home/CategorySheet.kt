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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        val scrollState = rememberScrollState()
        val chip = appChipGeometry()
        val density = LocalDensity.current
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "全部分类",
                fontSize = AppType.Title,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
            )
            BoxWithConstraints(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = minOf(420.dp, com.github.tvbox.osc.mobile.ui.adaptive.adaptiveSheetHeight(0.6f, 0.62f)))
                    .verticalScroll(scrollState)
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
            ) {
                // 横向间距跟分类列间距设置；纵向不另加：格子外层行高含行间距，行间空隙即设置值
                val spacing = LocalThemeConfig.current.homeCategorySpacingDp.dp
                val columns = ((maxWidth + spacing) / 108.dp).toInt().coerceIn(2, 5)
                // 打开就滚到选中分类所在行（行高=芯片触摸高），不用自己翻找
                LaunchedEffect(selectedTypeId, columns) {
                    val index = classes.indexOfFirst { it.id == selectedTypeId }
                    if (index >= 0 && columns > 0) {
                        val rowHeightPx = with(density) { chip.touchHeight.roundToPx() }
                        scrollState.scrollTo((index / columns) * rowHeightPx)
                    }
                }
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
    // 与筛选展开/站源标签共用 AppChoiceChip；长分类名两行不截断成一行，
    // 内层随文字长高（heightIn min 视觉高）
    com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
        label = item.name,
        selected = selected,
        onClick = onClick,
        modifier = modifier.width(width),
        fillWidth = true,
        maxLines = 2,
    )
}
