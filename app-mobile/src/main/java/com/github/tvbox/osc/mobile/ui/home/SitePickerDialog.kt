package com.github.tvbox.osc.mobile.ui.home

import androidx.compose.material.icons.rounded.Source

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppChip
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.appChipGeometry

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.AppMotion

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.AppDialog
import com.github.tvbox.osc.mobile.ui.anim.AppDialogOptionShape
import com.github.tvbox.osc.mobile.ui.anim.appDialogWidth
import com.github.tvbox.osc.mobile.ui.anim.rememberOpenEpoch
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.github.tvbox.osc.mobile.data.LocalScriptSourceStore
import com.github.tvbox.osc.mobile.data.SiteFilter
import com.github.tvbox.osc.mobile.data.SiteItem
import com.github.tvbox.osc.mobile.ui.component.rememberReorderableLazyListState
import com.github.tvbox.osc.mobile.ui.component.reorderDragHandle
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Settings


/** 站源弹窗：搜索 + TAG 归类 + 单列/双列切换；自定义本地站源额外支持管理排序、置顶与删除。 */
@Composable
fun SitePickerDialog(
    visible: Boolean,
    sites: List<SiteItem>,
    activeKey: String,
    canManage: Boolean = false,
    onPick: (String) -> Unit,
    onReorder: (List<String>) -> Unit = {},
    onPin: (String) -> Unit = {},
    onDelete: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val epoch = rememberOpenEpoch(visible)
    var keyword by remember(epoch) { mutableStateOf("") }
    var gridMode by remember { mutableStateOf(Prefs.get(Settings.SOURCE_DIALOG_GRID_MODE)) }
    var manageMode by remember(epoch, canManage) { mutableStateOf(false) }
    var actionSite by remember(epoch) { mutableStateOf<SiteItem?>(null) }
    var deletingSite by remember(epoch) { mutableStateOf<SiteItem?>(null) }

    val tags = remember(sites) { SiteFilter.tags(sites) }
    // 标签记忆只在它存在于当前接口时才沿用；换接口后旧标签不在新接口里会过滤出
    // 0 个站源导致弹窗空白，此时回退"全部"
    var tag by remember(tags) {
        val saved = Prefs.get(Settings.SOURCE_DIALOG_SELECTED_TAG).orEmpty()
        mutableStateOf(if (saved.isEmpty() || saved in tags) saved else "")
    }
    val shown = remember(sites, tag, keyword) { SiteFilter.apply(sites, tag, keyword) }
    val canDrag = manageMode && keyword.isBlank() && tag.isEmpty()
    val firstSiteKey = sites.firstOrNull()?.key.orEmpty()

    // 不包 BaseThemeOverlay：那会把主题顶回实底，弹窗成白卡；
    // scheme 取页面壁纸配色（文字色对），弹窗内再取 DialogGlassOverlay 的玻璃配色
    val scheme = MaterialTheme.colorScheme
    val chip = appChipGeometry()
    run {
        AppDialog(visible = visible, onDismissRequest = onDismiss) {
            val dialogScheme = MaterialTheme.colorScheme
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(AppRadius.Lg),
                shadowElevation = 6.dp,
                // 宽度与切换接口弹窗统一（左右 24dp、上限 400dp）；横屏三列放宽到 480dp
                modifier = Modifier.appDialogWidth(
                    max = if (com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().landscape) 480.dp else 400.dp,
                ),
            ) {
                Column(
                    Modifier
                        .appDialogGlass(
                            solid = dialogScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(AppRadius.Lg),
                            borderFallback = dialogScheme.outlineVariant,
                        )
                        .padding(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 不用 Material3 TextField：它内部最小高 56dp，压到 44dp 时
                        // 占位/输入文字上下被裁（截图「搜索源」只剩中间一条）。
                        // 自定义 44dp 框 + BasicTextField 居中，文字完整显示。
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(AppRadius.Md))
                                .background(dialogScheme.surfaceVariant)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = dialogScheme.onSurfaceVariant,
                                modifier = Modifier.size(AppIcon.Sm),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (keyword.isEmpty()) {
                                    Text(
                                        "搜索源...",
                                        fontSize = AppType.Body,
                                        lineHeight = 18.sp,
                                        color = dialogScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = keyword,
                                    onValueChange = { keyword = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = AppType.Body,
                                        lineHeight = 18.sp,
                                        color = dialogScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(dialogScheme.primary),
                                )
                            }
                        }
                        if (!manageMode) {
                            Spacer(Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    gridMode = !gridMode
                                    Prefs.put(Settings.SOURCE_DIALOG_GRID_MODE, gridMode)
                                },
                                modifier = Modifier.size(44.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = dialogScheme.surfaceVariant,
                                    contentColor = dialogScheme.primary,
                                ),
                            ) {
                                Icon(
                                    if (gridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                    contentDescription = if (gridMode) "切换单列" else "切换双列",
                                )
                            }
                        }
                        if (canManage) {
                            Spacer(Modifier.width(8.dp))
                            if (manageMode) {
                                Box(
                                    Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(AppRadius.Md))
                                        .background(dialogScheme.primary)
                                        .clickable { manageMode = false }
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = dialogScheme.onPrimary,
                                            modifier = Modifier.size(AppIcon.Sm),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            "完成",
                                            fontSize = AppType.BodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = dialogScheme.onPrimary,
                                        )
                                    }
                                }
                            } else {
                                IconButton(
                                    onClick = { manageMode = true },
                                    modifier = Modifier.size(44.dp),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = dialogScheme.surfaceVariant,
                                        contentColor = dialogScheme.primary,
                                    ),
                                ) {
                                    Icon(
                                        Icons.Rounded.Tune,
                                        contentDescription = "管理站源顺序与删除",
                                    )
                                }
                            }
                        }
                    }

                    if (tags.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(chip.touchHeight),
                            horizontalArrangement = Arrangement.spacedBy(LocalThemeConfig.current.filterItemSpacingDp.dp),
                        ) {
                            item {
                                TagChip(
                                    text = "全部",
                                    selected = tag.isEmpty(),
                                    onClick = {
                                        tag = ""
                                        Prefs.put(Settings.SOURCE_DIALOG_SELECTED_TAG, "")
                                    },
                                )
                            }
                            itemsIndexed(tags, key = { index, item -> "$item#$index" }) { _, item ->
                                TagChip(
                                    text = if (item == "ds" || item == "cat" || item == "hipy") item else "[$item]",
                                    selected = tag == item,
                                    onClick = {
                                        tag = item
                                        Prefs.put(Settings.SOURCE_DIALOG_SELECTED_TAG, item)
                                    },
                                )
                            }
                        }
                    }

                    if (manageMode) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.Sm))
                                .background(dialogScheme.surfaceVariant.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (canDrag) {
                                    "按住右侧手柄拖动排序，点图标置顶或删除"
                                } else {
                                    "筛选中暂不支持拖动，仍可置顶或删除"
                                },
                                fontSize = AppType.Caption,
                                color = dialogScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            if (!canDrag) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "清空筛选",
                                    fontSize = AppType.Caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = dialogScheme.primary,
                                    modifier = Modifier.clickable {
                                        keyword = ""
                                        tag = ""
                                        Prefs.put(Settings.SOURCE_DIALOG_SELECTED_TAG, "")
                                    },
                                )
                            }
                        }
                    } else if (canManage && shown.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "长按站源可快捷置顶或删除，点右上角进入排序管理",
                            fontSize = AppType.Caption,
                            color = dialogScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    // 列表高度按条数定、上限内滚动：Lazy 填满可用高，只给上限时
                    // 条数少底部一大片空白（原写死 520dp 同理）
                    val landscape = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().landscape
                    val listHeight = when {
                        shown.isEmpty() -> 96.dp
                        manageMode -> (shown.size * 54 - 6).dp
                        gridMode -> (((shown.size + if (landscape) 2 else 1) / if (landscape) 3 else 2) * 58 - 8).dp
                        else -> (shown.size * 54 - 6).dp
                    }.coerceAtMost(minOf(380.dp, com.github.tvbox.osc.mobile.ui.adaptive.adaptiveSheetHeight(0.58f, 0.62f)))
                    Box(Modifier.fillMaxWidth().height(listHeight)) {
                    when {
                        shown.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            com.github.tvbox.osc.mobile.ui.EmptyState(
                                icon = Icons.Rounded.Source,
                                title = if (keyword.isBlank()) "暂无站源" else "未找到匹配的站源",
                                compact = true,
                            )
                        }

                        manageMode -> ManageableSiteList(
                            sites = shown,
                            activeKey = activeKey,
                            firstSiteKey = firstSiteKey,
                            canDrag = canDrag,
                            onReorder = onReorder,
                            onPin = onPin,
                            onRequestDelete = { deletingSite = it },
                        )

                        gridMode -> SiteGrid(
                            sites = shown,
                            activeKey = activeKey,
                            canManage = canManage,
                            onPick = onPick,
                            onLongPress = { actionSite = it },
                        )

                        else -> SiteList(
                            sites = shown,
                            activeKey = activeKey,
                            canManage = canManage,
                            onPick = onPick,
                            onLongPress = { actionSite = it },
                        )
                    }
                    }
                }
            }
        }

        val site = rememberRetained(actionSite)
        if (site != null) {
            val isFirst = site.key == firstSiteKey
            AppAlertDialog(
                visible = actionSite != null,
                onDismissRequest = { actionSite = null },
                containerColor = scheme.surface,
                title = {
                    Text(
                        text = site.name,
                        color = scheme.onSurface,
                        fontSize = AppType.Headline,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!isFirst) {
                            SiteQuickActionRow(
                                icon = Icons.Rounded.VerticalAlignTop,
                                label = "置顶到首位",
                                tint = scheme.primary,
                                onClick = {
                                    actionSite = null
                                    onPin(site.key)
                                },
                            )
                        }
                        SiteQuickActionRow(
                            icon = Icons.Rounded.Tune,
                            label = "进入排序与管理",
                            tint = scheme.onSurface,
                            onClick = {
                                actionSite = null
                                keyword = ""
                                tag = ""
                                Prefs.put(Settings.SOURCE_DIALOG_SELECTED_TAG, "")
                                manageMode = true
                            },
                        )
                        SiteQuickActionRow(
                            icon = Icons.Rounded.DeleteOutline,
                            label = "删除该站源",
                            tint = scheme.error,
                            onClick = {
                                actionSite = null
                                deletingSite = site
                            },
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { actionSite = null }) { Text("取消") }
                },
            )
        }

        val target = rememberRetained(deletingSite)
        if (target != null) {
            val isLocalScript = remember(target.key) { LocalScriptSourceStore.isLocalScriptByKey(target.key) }
            val isActive = target.key == activeKey
            val detail = buildString {
                append("确定删除「${target.name}」吗？")
                if (isLocalScript) {
                    append("\n本地托管的脚本文件也会一并移除，此操作不可恢复。")
                } else {
                    append("\n此操作不可恢复。")
                }
                if (isActive && sites.size > 1) {
                    append("\n删除当前站源后，将自动切换到相邻站源。")
                }
            }
            AppAlertDialog(
                visible = deletingSite != null,
                onDismissRequest = { deletingSite = null },
                containerColor = scheme.surface,
                title = { Text("删除自定义站源", color = scheme.onSurface) },
                text = { Text(detail, color = scheme.onSurfaceVariant, fontSize = AppType.Body) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            deletingSite = null
                            onDelete(target.key)
                        },
                    ) {
                        Text("删除", color = scheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { deletingSite = null }) { Text("取消") }
                },
            )
        }
    }
}

@Composable
private fun SiteQuickActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            // 快捷操作行同选择弹窗：每项一圈粗亮描边，不再横线分隔
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, RoundedCornerShape(AppRadius.Md))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(AppIcon.Sm))
        Spacer(Modifier.width(12.dp))
        Text(label, fontSize = AppType.Body, color = tint, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SiteList(
    sites: List<SiteItem>,
    activeKey: String,
    canManage: Boolean,
    onPick: (String) -> Unit,
    onLongPress: (SiteItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    LaunchedEffect(activeKey) {
        val index = sites.indexOfFirst { it.key == activeKey }
        if (index > 0) listState.scrollToItem(index - 1)
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(sites, key = { it.key }) { site ->
            val selected = site.key == activeKey
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(AppDialogOptionShape)
                    // 照海报网格弹层：每项一圈粗亮描边，选中高亮底+主色字
                    .background(if (selected) scheme.primaryContainer else scheme.surface)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) scheme.primary else scheme.outlineVariant,
                        shape = AppDialogOptionShape,
                    )
                    .combinedClickable(
                        onClick = { onPick(site.key) },
                        onLongClick = if (canManage) {
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPress(site)
                            }
                        } else null,
                    )
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = site.name,
                            fontSize = AppType.Title,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.SemiBold,
                            color = if (selected) scheme.primary else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (selected && canManage) {
                            Spacer(Modifier.width(4.dp))
                            ActiveSiteBadge()
                        }
                    }
                    if (!site.searchable) {
                        Text(
                            text = "不可搜索",
                            fontSize = AppType.Caption,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (!site.searchable) {
                    Icon(
                        Icons.Rounded.SearchOff,
                        contentDescription = "不可搜索",
                        tint = scheme.outline,
                        modifier = Modifier.size(AppIcon.Sm),
                    )
                } else if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "使用中",
                        tint = scheme.primary,
                        modifier = Modifier.size(AppIcon.Sm),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SiteGrid(
    sites: List<SiteItem>,
    activeKey: String,
    canManage: Boolean,
    onPick: (String) -> Unit,
    onLongPress: (SiteItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(activeKey) {
        val index = sites.indexOfFirst { it.key == activeKey }
        if (index > 1) gridState.scrollToItem(index - 1)
    }
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Fixed(if (com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().landscape) 3 else 2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        gridItems(sites, key = { it.key }) { site ->
            val selected = site.key == activeKey
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(AppDialogOptionShape)
                    .background(if (selected) scheme.primaryContainer else scheme.surface)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) scheme.primary else scheme.outlineVariant,
                        shape = AppDialogOptionShape,
                    )
                    .combinedClickable(
                        onClick = { onPick(site.key) },
                        onLongClick = if (canManage) {
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPress(site)
                            }
                        } else null,
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = site.name,
                        fontSize = AppType.Body,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.SemiBold,
                        color = if (selected) scheme.primary else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!site.searchable) {
                        Text(
                            text = "不可搜索",
                            fontSize = AppType.Caption,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (!site.searchable) {
                    Icon(
                        Icons.Rounded.SearchOff,
                        contentDescription = "不可搜索",
                        tint = scheme.outline,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ManageableSiteList(
    sites: List<SiteItem>,
    activeKey: String,
    firstSiteKey: String,
    canDrag: Boolean,
    onReorder: (List<String>) -> Unit,
    onPin: (String) -> Unit,
    onRequestDelete: (SiteItem) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(
        listState = listState,
        items = sites,
        keyOf = { it.key },
        onCommit = { reordered -> onReorder(reordered.map { it.key }) },
    )
    LaunchedEffect(Unit) {
        val index = sites.indexOfFirst { it.key == activeKey }
        if (index > 0) listState.scrollToItem(index - 1)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(reorderState.workingItems, key = { it.key }) { site ->
            val selected = site.key == activeKey
            val dragging = reorderState.isDragging(site.key)
            val isFirst = site.key == firstSiteKey
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!dragging) Modifier.animateItem(fadeInSpec = AppMotion.spec(), placementSpec = AppMotion.itemPlacementSpec(), fadeOutSpec = AppMotion.spec()) else Modifier)
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer {
                        if (dragging) {
                            translationY = reorderState.dragOffsetY
                            scaleX = 1.02f
                            scaleY = 1.02f
                            shadowElevation = 10f
                        }
                    }
                    .height(48.dp)
                    .clip(AppDialogOptionShape)
                    .background(
                        when {
                            dragging -> scheme.surfaceContainerHighest
                            selected -> scheme.primaryContainer
                            else -> scheme.surface
                        },
                    )
                    // 每项一圈粗亮描边：拖拽/选中主色粗圈，未选 outlineVariant 全亮圈
                    .border(
                        width = if (dragging || selected) 1.5.dp else 1.dp,
                        color = when {
                            dragging -> scheme.primary.copy(alpha = 0.85f)
                            selected -> scheme.primary
                            else -> scheme.outlineVariant
                        },
                        shape = AppDialogOptionShape,
                    )
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = site.name,
                            fontSize = AppType.Title,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.SemiBold,
                            color = if (selected) scheme.primary else scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (selected) {
                            Spacer(Modifier.width(4.dp))
                            ActiveSiteBadge()
                        }
                    }
                    if (!site.searchable) {
                        Text(
                            text = "不可搜索",
                            fontSize = AppType.Caption,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(
                    onClick = { onPin(site.key) },
                    enabled = !isFirst,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.VerticalAlignTop,
                        contentDescription = "置顶",
                        tint = if (isFirst) scheme.outline.copy(alpha = 0.35f) else scheme.primary,
                        modifier = Modifier.size(AppIcon.Sm),
                    )
                }
                IconButton(
                    onClick = { onRequestDelete(site) },
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "删除",
                        tint = scheme.error,
                        modifier = Modifier.size(AppIcon.Sm),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 44.dp)
                        .reorderDragHandle(reorderState, site.key, enabled = canDrag),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = "拖动排序",
                        tint = if (canDrag) scheme.onSurfaceVariant else scheme.outline.copy(alpha = 0.3f),
                        modifier = Modifier.size(AppIcon.Sm),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveSiteBadge() {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .clip(RoundedCornerShape(AppRadius.Sm))
            .background(scheme.primary.copy(alpha = 0.16f))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text(
            text = "当前",
            fontSize = AppType.Caption,
            fontWeight = FontWeight.SemiBold,
            color = scheme.primary,
        )
    }
}

@Composable
private fun TagChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val chip = appChipGeometry()
    // 与首页分类/筛选 chip 同一套几何：外层行高触摸、内层视觉框
    Box(
        Modifier
            .height(chip.touchHeight)
            .widthIn(max = AppChip.MaxWidth)
            .clip(RoundedCornerShape(chip.radius))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(chip.height)
                .clip(RoundedCornerShape(chip.radius))
                .background(if (selected) scheme.primaryContainer else scheme.surface)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = RoundedCornerShape(chip.radius),
                )
                .padding(horizontal = AppChip.HorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                fontSize = AppType.BodySmall,
                // 与首页 chip 一致裁掉字体上下边距，文字上下留白不比首页多一截
                style = androidx.compose.ui.text.TextStyle(
                    platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                ),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) scheme.primary else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
