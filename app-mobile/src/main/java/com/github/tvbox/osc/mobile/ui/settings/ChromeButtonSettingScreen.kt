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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs
import kotlin.math.roundToInt

/** 设置 → 播放设置 → 播放界面按钮：开关显隐 + 按住手柄拖动排序，播放界面同行按钮按此顺序显示 */
@Composable
fun ChromeButtonSettingScreen(onBack: () -> Unit) {
    var order by remember { mutableStateOf(PlaybackPrefs.chromeOrder()) }
    var hiddenTick by remember { mutableIntStateOf(0) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(0f) }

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
        SettingsGroup(
            footer = "关掉的按钮在播放界面不再显示，经典与影院共用；返回、播放/暂停、进度条始终保留。" +
                "按住右侧手柄上下拖动排序，同一行里的按钮按这个顺序显示；锁定/截图等侧栏键位置固定，只受开关影响。",
        ) {
            order.forEachIndexed { index, button ->
                val dragging = draggingKey == button.key
                Row(
                    Modifier
                        .fillMaxWidth()
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                        .onSizeChanged { if (rowHeightPx == 0f) rowHeightPx = it.height.toFloat() }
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
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        if (rowHeightPx > 0f) {
                                            val from = order.indexOf(button)
                                            val target = (from + (dragOffset / rowHeightPx).roundToInt())
                                                .coerceIn(0, order.lastIndex)
                                            if (target != from) {
                                                val next = order.toMutableList()
                                                next.removeAt(from)
                                                next.add(target, button)
                                                order = next
                                                dragOffset -= (target - from) * rowHeightPx
                                                PlaybackPrefs.setChromeOrder(next)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        draggingKey = null
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        draggingKey = null
                                        dragOffset = 0f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.DragIndicator,
                            contentDescription = "拖动排序",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                if (index != order.lastIndex) SettingsDivider()
            }
        }
    }
}
