package com.github.tvbox.osc.mobile.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 播放器控件的小面板组件。
 * ProMenuPopover：贴着触发按钮的最小弹出菜单（倍速/画面/切换播放器这类单项选择），深色 0xF014171B、圆角 18，一行一项，宽度适应内容。
 * ProSettingRow/ProSettingSlider：弹幕设置面板的开关行和滑条行。
 */

/** 播放弹窗统一深色玻璃外壳（大面板/小菜单/影院菜单共用）：暖金选中，与拾光图标同系 */
internal val PlayerGlassBg = Color(0xE61B1916)
internal val PlayerGlassEdge = Color(0x24FFFFFF)
internal val PlayerGlassSelected = Color(0xFFF0B860)
internal val PlayerGlassRadius = 18.dp
internal val PlayerPanelRadius = 22.dp
internal val PlayerGlassBrush = Brush.verticalGradient(
    listOf(Color(0xF226221C), Color(0xE6151310)),
)

/**
 * 最小弹出菜单：不占满屏、不带遮罩，点空白处关闭，采用深色、圆角 18。
 * 横屏全屏屏高只有 360dp：菜单限高可滚动，选项多且屏够宽时排两列，避免一列竖条顶出屏幕。
 */
@Composable
internal fun ProMenuPopover(
    alignment: Alignment,
    offsetY: Dp,
    items: List<ProOption>,
    onDismiss: () -> Unit,
    visible: Boolean = true,
    /** 菜单标题（如「视轨」）；null 不显示，倍速/画面保持原样 */
    title: String? = null,
    /** 宽菜单：轨道名长，加宽并单列，文字换行不截断 */
    wide: Boolean = false,
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val screenH = configuration.screenHeightDp.dp
    val screenW = configuration.screenWidthDp.dp
    // 菜单底边留 offsetY 的空间，顶上再留 24dp，超出的部分内部滚动
    val maxMenuH = (screenH - 112.dp).coerceAtLeast(160.dp)
    val twoColumns = !wide && items.size > 5 && screenW >= 420.dp

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = null,
                    onClick = onDismiss,
                ),
        )
        androidx.compose.animation.AnimatedVisibility(
            visible = visible,
            enter = com.github.tvbox.osc.mobile.ui.anim.AppMotion.scrimEnter(),
            exit = com.github.tvbox.osc.mobile.ui.anim.AppMotion.scrimExit(),
            modifier = Modifier.align(alignment),
        ) {
        val cinema = PlaybackPrefs.iosPanels()
        Column(
            Modifier
                .offset(y = offsetY)
                .padding(horizontal = 16.dp)
                .widthIn(
                    min = if (wide) minOf(300.dp, screenW - 32.dp) else if (cinema) 188.dp else 168.dp,
                    max = if (wide) minOf(380.dp, screenW - 32.dp) else 232.dp,
                )
                .heightIn(max = maxMenuH)
                .shadow(20.dp, RoundedCornerShape(PlayerGlassRadius), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(PlayerGlassRadius))
                .background(PlayerGlassBrush)
                .border(0.5.dp, PlayerGlassEdge, RoundedCornerShape(PlayerGlassRadius))
                .verticalScroll(rememberScrollState())
                .padding(6.dp),
        ) {
            if (title != null) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${items.size} 项",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(0.5.dp).background(Color.White.copy(alpha = 0.08f)))
                Spacer(Modifier.height(4.dp))
            }
            if (twoColumns) {
                items.chunked(2).forEach { rowItems ->
                    Row(Modifier.fillMaxWidth()) {
                        rowItems.forEach { item ->
                            ProMenuCell(item, modifier = Modifier.weight(1f))
                        }
                        repeat(2 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else {
                items.forEach { item -> ProMenuCell(item) }
            }
        }
        }
    }
}

@Composable
private fun ProMenuCell(item: ProOption, modifier: Modifier = Modifier) {
    val cinema = PlaybackPrefs.iosPanels()
    val selectedColor = PlayerGlassSelected
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (item.selected) selectedColor.copy(alpha = 0.13f) else Color.Transparent)
            .clickable { item.onClick() }
            .padding(start = 12.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item.icon?.let { icon ->
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (item.selected) selectedColor else Color(0xC2FFFFFF),
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = if (item.selected) selectedColor else Color.White.copy(alpha = 0.92f),
                fontSize = 14.sp,
                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = 19.sp,
            )
            if (!item.detail.isNullOrBlank()) {
                Text(
                    text = item.detail,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        if (item.selected) {
            Spacer(Modifier.width(6.dp))
            Icon(
                if (cinema) Icons.Rounded.Check else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = selectedColor,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 菜单项：icon 可空（倍速/画面这类纯文字选项不配图标） */
internal data class ProOption(
    val title: String,
    val selected: Boolean,
    val onClick: () -> Unit,
    val icon: ImageVector? = null,
    /** 副标题（如语言），显示在标题下一行 */
    val detail: String? = null,
)

/** 设置面板里的开关行 */
@Composable
internal fun ProSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    if (com.github.tvbox.osc.mobile.ui.theme.isModernUi()) {
        val palette = com.github.tvbox.osc.mobile.ui.modern.modernPalette()
        Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, color = palette.label, fontSize = 16.sp, modifier = Modifier.weight(1f))
            com.github.tvbox.osc.mobile.ui.modern.ModernSwitch(checked = checked, onCheckedChange = onChange)
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

/**
 * 设置面板里的滑条行：标签（含当前值）+ 重置，下面是粗轨道滑条。
 * trackHeight 10、滑块半径 6。
 * 拖动全程连续无档位吸附，onChange 实时预览，onCommit 松手/点按才提交。
 */
@Composable
internal fun ProSettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    onReset: () -> Unit,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val modern = com.github.tvbox.osc.mobile.ui.theme.isModernUi()
    val palette = com.github.tvbox.osc.mobile.ui.modern.modernPalette()
    val modernTrack = palette.fillStrong
    val modernAccent = palette.accent
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (modern) {
                // 现代：标题在左、当前值在右（次要色），「重置」是小胶囊
                Text(label, color = palette.label, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(valueLabel, color = palette.secondary, fontSize = 14.sp, modifier = Modifier.padding(end = 10.dp))
                Text(
                    "重置",
                    color = palette.accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(palette.accentSoft)
                        .clickable(onClick = onReset)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            } else {
                Text(
                    text = "$label $valueLabel",
                    color = scheme.onSurface,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.height(28.dp),
                ) {
                    Text("重置", color = scheme.primary, fontSize = 12.sp)
                }
            }
        }
        val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
        Canvas(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = 6.dp)
                .height(36.dp)
                .testTag("proSettingSliderTrack")
                .pointerInput(range) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var latest = value
                        var dragging = false
                        val slop = viewConfiguration.touchSlop
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            // 面板滚动已经接管这次手势，滑条让路
                            if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                            if (!change.pressed) {
                                val moved = (change.position - down.position).getDistance()
                                if (dragging) {
                                    onCommit(latest)
                                } else if (moved <= slop) {
                                    latest = fractionToValue(change.position.x / size.width, range)
                                    onChange(latest)
                                    onCommit(latest)
                                }
                                return@awaitEachGesture
                            }
                            if (!dragging) {
                                val dx = abs(change.position.x - down.position.x)
                                val dy = abs(change.position.y - down.position.y)
                                // 只有横向领先才归滑条，竖直方向留给滚动
                                if (dx <= slop || dx <= dy) continue
                                dragging = true
                            }
                            change.consume()
                            latest = fractionToValue(change.position.x / size.width, range)
                            onChange(latest)
                        }
                        if (dragging) onCommit(latest)
                    }
                },
        ) {
            val centerY = size.height / 2f
            if (modern) {
                // iOS 滑条：4 的细轨 + 带投影的白色圆钮
                val track = 4.dp.toPx()
                val knob = 12.dp.toPx()
                val x = (size.width * fraction).coerceIn(knob, size.width - knob)
                drawLine(modernTrack, Offset(0f, centerY), Offset(size.width, centerY), track, StrokeCap.Round)
                drawLine(modernAccent, Offset(0f, centerY), Offset(x, centerY), track, StrokeCap.Round)
                drawCircle(Color.Black.copy(alpha = 0.14f), knob + 1.dp.toPx(), Offset(x, centerY + 1.5.dp.toPx()))
                drawCircle(Color.White, knob, Offset(x, centerY))
                return@Canvas
            }
            val track = 10.dp.toPx()
            val radius = 6.dp.toPx()
            drawLine(
                color = scheme.inverseOnSurface,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = track,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = scheme.primary,
                start = Offset(0f, centerY),
                end = Offset(size.width * fraction, centerY),
                strokeWidth = track,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = scheme.primary,
                radius = radius,
                center = Offset((size.width * fraction).coerceIn(radius, size.width - radius), centerY),
            )
        }
    }
}

private fun fractionToValue(fraction: Float, range: ClosedFloatingPointRange<Float>): Float {
    val f = fraction.coerceIn(0f, 1f)
    return range.start + f * (range.endInclusive - range.start)
}
