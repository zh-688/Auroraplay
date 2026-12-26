package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs

/**
 * 设置 → 播放设置 → 播放界面按钮：开关显隐 + 按住手柄拖动。
 * 按全屏六区（左上/右上/左中/右中/左下/右下）小标题分组，拖过小标题即换区，
 * 播放界面对应位置按组内顺序显示（左中/右中是两侧竖列）；非全屏保持原排布，只受开关和顺序影响。
 */
@Composable
fun ChromeButtonSettingScreen(onBack: () -> Unit) {
    var order by remember { mutableStateOf(PlaybackPrefs.chromeOrder()) }
    var zones by remember {
        mutableStateOf(PlaybackPrefs.ChromeButton.entries.associateWith { PlaybackPrefs.chromeZone(it) })
    }
    var hiddenTick by remember { mutableIntStateOf(0) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragStartCenterY by remember { mutableFloatStateOf(0f) }
    var dragStartTopY by remember { mutableFloatStateOf(0f) }
    // 每个小标题/空区提示/按钮行在窗口中的纵向范围，拖动时按手指位置判定落点
    val bounds = remember { mutableMapOf<String, ClosedFloatingPointRange<Float>>() }

    fun zoneOf(button: PlaybackPrefs.ChromeButton) = zones[button] ?: button.defaultZone

    fun move(button: PlaybackPrefs.ChromeButton, targetZone: PlaybackPrefs.ChromeZone, before: PlaybackPrefs.ChromeButton?) {
        if (before == button) return
        val nextOrder = order.toMutableList()
        nextOrder.remove(button)
        val insertAt = when {
            before != null -> nextOrder.indexOf(before).coerceAtLeast(0)
            else -> nextOrder.size
        }
        nextOrder.add(insertAt, button)
        order = nextOrder
        zones = zones + (button to targetZone)
        PlaybackPrefs.setChromeOrder(nextOrder)
        PlaybackPrefs.setChromeZone(button, targetZone)
    }

    fun onDragTo(button: PlaybackPrefs.ChromeButton, pointerY: Float) {
        // 落在某个按钮行上：插到它前面并换成它所在的区；落在行下半部则插到它后面
        for (other in order) {
            if (other == button) continue
            val range = bounds["btn:" + other.key] ?: continue
            if (pointerY in range) {
                val after = pointerY > (range.start + range.endInclusive) / 2f
                if (after) {
                    val zoneButtons = order.filter { zoneOf(it) == zoneOf(other) }
                    val idx = zoneButtons.indexOf(other)
                    val nextInZone = zoneButtons.getOrNull(idx + 1)
                    if (nextInZone == button) return
                    move(button, zoneOf(other), nextInZone)
                } else {
                    move(button, zoneOf(other), other)
                }
                return
            }
        }
        // 落在小标题或空区提示上：进该区（小标题=区首，空区=该区唯一位置）
        for (zone in PlaybackPrefs.ChromeZone.entries) {
            val header = bounds["zone:" + zone.key]
            if (header != null && pointerY in header) {
                val firstInZone = order.firstOrNull { zoneOf(it) == zone && it != button }
                if (firstInZone != null) move(button, zone, firstInZone) else move(button, zone, null)
                return
            }
            val empty = bounds["empty:" + zone.key]
            if (empty != null && pointerY in empty) {
                move(button, zone, null)
                return
            }
        }
    }

    SettingsPage(title = "播放界面按钮", onBack = onBack) {
        SettingsGroup {
            SettingsSwitchRow(
                title = "文字按钮",
                subtitle = "选项按钮显示文字不显示图标，经典与影院共用；播放/暂停、上下集仍是图标",
                checked = PlaybackPrefs.chromeTextLabels.also { hiddenTick },
                onCheckedChange = {
                    PlaybackPrefs.chromeTextLabels = it
                    hiddenTick++
                },
                divider = false,
            )
        }
        PlaybackPrefs.ChromeZone.entries.forEach { zone ->
            val zoneButtons = order.filter { zoneOf(it) == zone }
            SettingsGroup(
                title = zone.label,
                footer = if (zone == PlaybackPrefs.ChromeZone.BOTTOM_RIGHT) {
                    "按住右侧手柄上下拖动：组内拖动调顺序，拖过小标题换到对应位置（左中/右中在屏幕两侧竖排），全屏经典与影院共用；" +
                        "非全屏保持原排布。上下集默认在中央、时钟/源站卡默认在原位，拖到其它区才挪走。" +
                        "关掉的按钮不再显示，返回、播放/暂停、进度条始终保留。"
                } else {
                    null
                },
            ) {
                // 小标题本身的落点范围由 SettingsGroup 渲染，这里用组内首行上方的一条感应带近似：
                // 空区时整组只有提示行，拖到提示行即进该区。
                if (zoneButtons.isEmpty()) {
                    Text(
                        "暂无按钮，拖一个到这里",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val top = coords.positionInWindow().y
                                bounds["empty:" + zone.key] = top..(top + coords.size.height)
                                bounds["zone:" + zone.key] = (top - 56f)..top
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
                zoneButtons.forEachIndexed { index, button ->
                  key(button.key) {
                    val dragging = draggingKey == button.key
                    val rowTranslation = if (dragging) {
                        val slotTop = bounds["btn:" + button.key]?.start ?: dragStartTopY
                        dragOffset - (slotTop - dragStartTopY)
                    } else {
                        0f
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (dragging) 1f else 0f)
                            .graphicsLayer { translationY = rowTranslation }
                            .onGloballyPositioned { coords ->
                                // positionInWindow 含 graphicsLayer 位移，减掉才是布局槽位
                                val top = coords.positionInWindow().y - rowTranslation
                                bounds["btn:" + button.key] = top..(top + coords.size.height)
                                if (index == 0) {
                                    bounds["zone:" + zone.key] = (top - 56f)..top
                                }
                            }
                            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            button.label,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = PlaybackPrefs.chromeVisible(button).also { hiddenTick },
                            onCheckedChange = {
                                PlaybackPrefs.setChromeVisible(button, it)
                                hiddenTick++
                            },
                            colors = settingsSwitchColors(),
                        )
                        Box(
                            Modifier
                                .size(40.dp)
                                .pointerInput(button.key) {
                                    detectDragGestures(
                                        onDragStart = {
                                            draggingKey = button.key
                                            dragOffset = 0f
                                            val range = bounds["btn:" + button.key]
                                            dragStartTopY = range?.start ?: 0f
                                            dragStartCenterY = range?.let { (it.start + it.endInclusive) / 2f } ?: 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragOffset += amount.y
                                            onDragTo(button, dragStartCenterY + dragOffset)
                                        },
                                        onDragEnd = {
                                            if (draggingKey == button.key) {
                                                draggingKey = null
                                                dragOffset = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            if (draggingKey == button.key) {
                                                draggingKey = null
                                                dragOffset = 0f
                                            }
                                        },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = "拖动排序或换区",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    if (index != zoneButtons.lastIndex) SettingsDivider()
                  }
                }
            }
        }
    }
}
