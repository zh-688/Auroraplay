package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.AppDialogOptionRow
import com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs

/**
 * 设置 → 播放设置 → 播放参数：详情小窗与全屏两套，顶部切换设置哪一套；
 * 每套各自的字号 + 显示位置（四角）+ 每一行独立开关 + 按住手柄拖动排序，总开关共用。
 * 顺序与开关独立保存，改动即时生效，正在播放的画面参数块随之增减/换序/换角。
 * 拖拽交互与按钮排序页同一套：拖动中只显示落点线、松手落位，拖到上下边缘自动滚动。
 */
@Composable
fun PlaybackParamsSettingScreen(onBack: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    var surface by remember { mutableStateOf(PlaybackPrefs.ParamsSurface.INLINE) }
    var showPositionPicker by remember { mutableStateOf(false) }
    var order by remember(surface) { mutableStateOf(PlaybackPrefs.paramRowOrder(surface)) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var pointerY by remember { mutableFloatStateOf(0f) }
    var grabDelta by remember { mutableFloatStateOf(0f) }
    var dragStartSlotTop by remember { mutableFloatStateOf(0f) }
    var scrollAtDragStart by remember { mutableIntStateOf(0) }
    // 落点：dropBeforeKey 为空表示落到列表末尾
    var dropBeforeKey by remember { mutableStateOf<String?>(null) }
    var pageTop by remember { mutableFloatStateOf(0f) }
    var pageBottom by remember { mutableFloatStateOf(0f) }
    val bounds = remember { mutableMapOf<String, ClosedFloatingPointRange<Float>>() }
    var boundsScroll by remember { mutableIntStateOf(0) }
    val pageScrollState = rememberScrollState()
    val density = LocalDensity.current
    val edgeTopPx = with(density) { 124.dp.toPx() }
    val edgeBottomPx = with(density) { 84.dp.toPx() }

    fun move(row: PlaybackPrefs.ParamRow, before: PlaybackPrefs.ParamRow?) {
        if (before == row) return
        val nextOrder = order.toMutableList()
        nextOrder.remove(row)
        val insertAt = if (before != null) {
            nextOrder.indexOf(before).coerceAtLeast(0)
        } else {
            nextOrder.size
        }
        nextOrder.add(insertAt, row)
        order = nextOrder
        PlaybackPrefs.setParamRowOrder(surface, nextOrder)
    }

    /** 只算落点不落位：手指上方最近一行的下半部之后、或下一行之前 */
    fun updateDropTarget(row: PlaybackPrefs.ParamRow, fingerY: Float) {
        val y = fingerY + (pageScrollState.value - boundsScroll)
        for (other in order) {
            if (other == row) continue
            val range = bounds["row:" + other.key] ?: continue
            if (y < (range.start + range.endInclusive) / 2f) {
                dropBeforeKey = other.key
                return
            }
        }
        dropBeforeKey = null
    }

    fun endDrag(row: PlaybackPrefs.ParamRow, commit: Boolean) {
        if (commit) {
            val before = dropBeforeKey?.let { k -> order.firstOrNull { it.key == k } }
            val alreadyThere = when {
                before != null -> order.getOrNull(order.indexOf(row) + 1) == before
                else -> order.lastOrNull() == row
            }
            if (!alreadyThere) move(row, before)
        }
        draggingKey = null
        dropBeforeKey = null
    }

    // 拖到上下边缘自动滚动：手指不动、内容在指下走，每帧重算落点
    LaunchedEffect(draggingKey) {
        val key = draggingKey ?: return@LaunchedEffect
        val row = order.firstOrNull { it.key == key } ?: return@LaunchedEffect
        var lastFrame = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val dt = (now - lastFrame).coerceIn(1L, 50L)
            lastFrame = now
            val topEdge = pageTop + edgeTopPx
            val bottomEdge = pageBottom - edgeBottomPx
            val speed = when {
                pointerY < topEdge ->
                    -1.2f * ((topEdge - pointerY) / edgeTopPx).coerceIn(0.15f, 1f)
                pointerY > bottomEdge ->
                    1.2f * ((pointerY - bottomEdge) / edgeBottomPx).coerceIn(0.15f, 1f)
                else -> 0f
            }
            if (speed != 0f) {
                val consumed = pageScrollState.scrollBy(speed * dt)
                if (consumed != 0f) updateDropTarget(row, pointerY)
            }
        }
    }

    SettingsPage(
        title = "播放参数",
        onBack = onBack,
        // 单列排布拖动语义才连续，宽屏也不拆两栏
        columns = false,
        scrollState = pageScrollState,
        modifier = Modifier.onGloballyPositioned { coords ->
            pageTop = coords.positionInWindow().y
            pageBottom = pageTop + coords.size.height
        },
    ) {
        SettingsGroup(
            footer = "播放时在画面所选角落显示选中的参数，控件显隐时都显示；" +
                "播放界面底部「参数」按钮也能开关总开关。码率优先轨道声明值，无声明时分片实测兜底。" +
                "详情小窗与全屏的字号、位置、显示行和顺序各设各的，互不影响。",
        ) {
            SettingsBlock(title = "设置哪一套") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PlaybackPrefs.ParamsSurface.entries.forEach { item ->
                        SettingsChip(
                            label = item.label,
                            selected = surface == item,
                            onClick = { surface = item },
                            fillWidth = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            SettingsSwitchRow(
                title = "显示播放参数",
                subtitle = "总开关（详情与全屏共用），关掉整块不显示，逐行选择保留",
                checked = PlaybackPrefs.paramsOsdOn.also { tick },
                onCheckedChange = {
                    PlaybackPrefs.paramsOsdOn = it
                    tick++
                },
            )
            SettingsRow(
                title = "显示位置",
                subtitle = "${surface.label}参数块锚定的角落",
                value = PlaybackPrefs.paramsOsdPosition(surface).label.also { tick },
                onClick = { showPositionPicker = true },
                divider = false,
            )
        }

        SettingsGroup(
            title = "${surface.label}显示哪些行",
            footer = "按住右侧手柄上下拖动调顺序，拖到屏幕上下边缘会自动滚动，松手落位；" +
                "顺序和开关独立保存，关掉的行顺序也保留。播放设置里恢复默认会一并恢复默认顺序和默认开关。",
        ) {
            order.forEachIndexed { index, row ->
              key(row.key) {
                val dragging = draggingKey == row.key
                val showDropLineTop = draggingKey != null && !dragging && dropBeforeKey == row.key
                val showDropLineBottom = draggingKey != null && !dragging &&
                    dropBeforeKey == null && index == order.lastIndex
                val rowTranslation = if (dragging) {
                    val slotTop = dragStartSlotTop - (pageScrollState.value - scrollAtDragStart)
                    val slotHeight = bounds["row:" + row.key]
                        ?.let { it.endInclusive - it.start } ?: 0f
                    (pointerY - grabDelta) - (slotTop + slotHeight / 2f)
                } else {
                    0f
                }
                Column {
                    if (showDropLineTop) ParamDropLine()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (dragging) 2f else 0f)
                            .graphicsLayer {
                                translationY = rowTranslation
                                if (dragging) {
                                    shadowElevation = 14f
                                    shape = RoundedCornerShape(AppRadius.Md)
                                    clip = true
                                }
                            }
                            .background(
                                if (dragging) MaterialTheme.colorScheme.surface else Color.Transparent,
                                RoundedCornerShape(AppRadius.Md),
                            )
                            .onGloballyPositioned { coords ->
                                val top = coords.positionInWindow().y - rowTranslation
                                bounds["row:" + row.key] = top..(top + coords.size.height)
                                boundsScroll = pageScrollState.value
                            }
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f).clickable {
                                PlaybackPrefs.setParamRowVisible(
                                    surface, row, !PlaybackPrefs.paramRowVisible(surface, row),
                                )
                                tick++
                            }.padding(vertical = 4.dp),
                        ) {
                            Text(
                                row.label,
                                fontSize = AppType.Title,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Switch(
                            checked = PlaybackPrefs.paramRowVisible(surface, row).also { tick },
                            onCheckedChange = {
                                PlaybackPrefs.setParamRowVisible(surface, row, it)
                                tick++
                            },
                            colors = settingsSwitchColors(),
                        )
                        Box(
                            Modifier
                                .size(40.dp)
                                .onGloballyPositioned { coords ->
                                    val top = coords.positionInWindow().y
                                    bounds["handle:" + row.key] = top..(top + coords.size.height)
                                }
                                .pointerInput(row.key) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            draggingKey = row.key
                                            val handleTop = bounds["handle:" + row.key]?.start ?: 0f
                                            pointerY = handleTop + offset.y
                                            val range = bounds["row:" + row.key]
                                            dragStartSlotTop = range?.start ?: pointerY
                                            scrollAtDragStart = pageScrollState.value
                                            val center = range
                                                ?.let { (it.start + it.endInclusive) / 2f }
                                                ?: pointerY
                                            grabDelta = pointerY - center
                                            updateDropTarget(row, pointerY)
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val handleTop = bounds["handle:" + row.key]?.start
                                                ?: (pointerY - change.position.y)
                                            pointerY = handleTop + change.position.y
                                            updateDropTarget(row, pointerY)
                                        },
                                        onDragEnd = { endDrag(row, commit = true) },
                                        onDragCancel = { endDrag(row, commit = false) },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = "拖动排序",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(AppIcon.Md),
                            )
                        }
                    }
                    if (showDropLineBottom) ParamDropLine()
                }
                if (index != order.lastIndex) SettingsDivider()
              }
            }
        }

        SettingsGroup(
            "字号",
            footer = "${surface.label}参数字号，与另一套和「更多设置 → 屏显」字号互不影响，即时生效。",
        ) {
            SettingsBlock(divider = false) {
                val fontSize = PlaybackPrefs.paramsFontSize(surface).also { tick }
                SettingsSlider(
                    title = "参数字号",
                    valueLabel = "$fontSize",
                    value = fontSize.toFloat(),
                    onValueChange = {
                        PlaybackPrefs.setParamsFontSize(
                            surface,
                            kotlin.math.round(it).toInt().coerceIn(8, 24),
                        )
                        tick++
                    },
                    range = 8f..24f,
                    steps = 15,
                )
            }
        }
    }
    DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
        AppAlertDialog(
            visible = showPositionPicker,
            onDismissRequest = { showPositionPicker = false },
            title = { Text("${surface.label}显示位置", color = scheme.onSurface) },
            text = {
                Column {
                    // 同主题页：BaseThemeOverlay 内 settingsAccent() 即 primary，
                    // 共享行 primary 选中底/对勾与原逻辑同色，不额外撞壁纸
                    PlaybackPrefs.ParamsOsdPosition.entries.forEachIndexed { index, position ->
                        AppDialogOptionRow(
                            title = position.label,
                            selected = PlaybackPrefs.paramsOsdPosition(surface) == position,
                            divider = index != PlaybackPrefs.ParamsOsdPosition.entries.lastIndex,
                            onClick = {
                                PlaybackPrefs.setParamsOsdPosition(surface, position)
                                tick++
                                showPositionPicker = false
                            },
                        )
                    }
                }
            },
            confirmButton = {
                // 取消单按钮右下紧凑（AppAlertDialog 已右对齐），只收内边距不缩触控区
                TextButton(
                    onClick = { showPositionPicker = false },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) { Text("取消") }
            },
        )
    }
}

/** 拖动落点线（与按钮排序页一致） */
@Composable
private fun ParamDropLine() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 1.dp)
            .height(2.5.dp)
            .background(settingsAccent(), RoundedCornerShape(2.dp)),
    )
}
