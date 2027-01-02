package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppRadius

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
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

/**
 * 播放器控件的小面板组件。
 * ProMenuPopover：贴着触发按钮的最小弹出菜单（倍速/画面/切换播放器这类单项选择），深色 0xF014171B、圆角 20，一行一项，宽度适应内容。
 * ProSettingRow/ProSettingSlider：弹幕设置面板的开关行和滑条行。
 */

/** 播放弹窗统一深色玻璃外壳（大面板/小菜单共用）：暖炭黑底 + 暖金选中，与拾光图标同系 */
internal val PlayerGlassBg = Color(0xE61B1916)
internal val PlayerGlassEdge = Color(0x24FFFFFF)
internal val PlayerGlassSelected = Color(0xFFF0B860)
// 面板/小菜单圆角与弹窗统一固定 20dp（原 18/22 两套），不随「卡片圆角」档缩放
internal val PlayerGlassRadius = AppRadius.Lg
internal val PlayerPanelRadius = AppRadius.Lg
internal val PlayerGlassBrush = Brush.verticalGradient(
    listOf(Color(0xF226221C), Color(0xE6151310)),
)

/**
 * 最小弹出菜单：不占满屏、不带遮罩，点空白处关闭，采用深色、圆角 20。
 * 横屏全屏屏高只有 360dp：菜单限高可滚动，选项多且屏够宽时排两列，避免一列竖条顶出屏幕。
 */
@Composable
internal fun ProMenuPopover(
    alignment: Alignment,
    offsetY: Dp,
    items: List<ProOption>,
    onDismiss: () -> Unit,
    visible: Boolean = true,
    /** 宽菜单：音轨/视轨，轨道名长，加宽单列、条目放大，文字换行不截断 */
    wide: Boolean = false,
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val screenH = configuration.screenHeightDp.dp
    val screenW = configuration.screenWidthDp.dp
    // 菜单底边留 offsetY 的空间，顶上再留 24dp，超出的部分内部滚动
    val maxMenuH = (screenH - 112.dp).coerceAtLeast(160.dp) // 容器内再夹一次，见下
    val twoColumns = !wide && items.size > 5 && screenW >= 420.dp

    // 不用 AnimatedVisibility：它会动画容器尺寸，底边对齐时高度从 0 长起，
    // 看起来先弹出底下一半、再出现上面一半。改成整块 graphicsLayer 纯淡入淡出，
    // 布局尺寸首帧就是完整的，进出同一套。
    // offsetY 必须加在 graphicsLayer 外层：offset 不改变测量尺寸，若写在图层内部，
    // 菜单上移的 80dp 会画到图层边界之外被裁掉，只露下半部分（2026-12-27 截图实证）
    val progress = remember { Animatable(0f) }
    val motion = com.github.tvbox.osc.mobile.ui.anim.AppMotion
    LaunchedEffect(visible) {
        // 小菜单归弹窗类：弹窗动画关时直接出现/消失
        if (motion.dialogOff) {
            progress.snapTo(if (visible) 1f else 0f)
        } else {
            progress.animateTo(if (visible) 1f else 0f, motion.spec())
        }
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val containerW = maxWidth; val containerH = maxHeight
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = null,
                    // 消失动画期间不吞点击，点选后立刻能操作播放器
                    enabled = visible,
                    onClick = onDismiss,
                ),
        )
        Box(
            Modifier
                .align(alignment)
                .offset(y = offsetY)
                .graphicsLayer { alpha = progress.value },
        ) {
        Column(
            Modifier
                .padding(horizontal = 16.dp)
                .widthIn(
                    min = minOf(if (wide) 320.dp else 168.dp, (containerW - 32.dp).coerceAtLeast(120.dp)),
                    max = minOf(if (wide) 400.dp else 232.dp, (containerW - 32.dp).coerceAtLeast(120.dp)),
                )
                .heightIn(max = minOf(maxMenuH, (containerH - 24.dp).coerceAtLeast(120.dp)))
                .shadow(20.dp, RoundedCornerShape(PlayerGlassRadius), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape(PlayerGlassRadius))
                .background(PlayerGlassBrush)
                .border(0.5.dp, PlayerGlassEdge, RoundedCornerShape(PlayerGlassRadius))
                .verticalScroll(rememberScrollState())
                .padding(if (wide) 7.dp else 6.dp),
        ) {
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
                items.forEach { item -> ProMenuCell(item, large = wide) }
            }
        }
        }
    }
}

@Composable
private fun ProMenuCell(item: ProOption, modifier: Modifier = Modifier, large: Boolean = false) {
    val selectedColor = PlayerGlassSelected
    Row(
        modifier
            .fillMaxWidth()
            // 每项一圈粗亮描边围住（照海报网格弹层），项间 4dp 间距圈不贴
            .padding(2.dp)
            .heightIn(min = if (large) 50.dp else 44.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(if (item.selected) selectedColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f))
            .border(
                width = if (item.selected) 1.5.dp else 1.dp,
                color = if (item.selected) selectedColor else Color.White.copy(alpha = AppAlpha.BorderSubtle),
                shape = RoundedCornerShape(AppRadius.Md),
            )
            .clickable(enabled = item.enabled) { item.onClick() }
            .padding(
                start = if (large) 14.dp else 12.dp,
                end = if (large) 12.dp else 10.dp,
                top = if (large) 10.dp else 9.dp,
                bottom = if (large) 10.dp else 9.dp,
            ),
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
                color = when {
                    !item.enabled -> Color.White.copy(alpha = 0.45f)
                    item.selected -> selectedColor
                    else -> Color.White.copy(alpha = 0.92f)
                },
                fontSize = if (large) 15.sp else 14.sp,
                fontWeight = if (item.selected) FontWeight.SemiBold else FontWeight.Normal,
                lineHeight = if (large) 20.sp else 19.sp,
            )
            if (!item.detail.isNullOrBlank()) {
                Text(
                    text = item.detail,
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = if (large) 12.sp else 11.5.sp,
                    lineHeight = if (large) 16.sp else 15.sp,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        if (item.selected) {
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = selectedColor,
                modifier = Modifier.size(if (large) 19.dp else 18.dp),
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
    /** false = 只展示不可点（如暂无音轨的空状态行） */
    val enabled: Boolean = true,
)

/** 设置面板里的开关行 */
@Composable
internal fun ProSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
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
 * trackHeight 10、滑块半径 8、触控高 44。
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
    // 紧凑档（字幕面板）：上下边距与轨道高各压一档，重置按钮触控补到 40dp
    compact: Boolean = false,
    resetLabel: String = "重置",
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = if (compact) 2.dp else 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "$label $valueLabel",
                color = scheme.onSurface,
                fontSize = 14.sp,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onReset,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.height(if (compact) 40.dp else 28.dp),
            ) {
                Text(resetLabel, color = scheme.primary, fontSize = 12.sp)
            }
        }
        val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
        Canvas(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, bottom = if (compact) 2.dp else 6.dp)
                .height(if (compact) 40.dp else 44.dp)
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
                                } else if (moved <= slop / 2f &&
                                    change.uptimeMillis - down.uptimeMillis <= 300L
                                ) {
                                    // 只有明确的短点按才跳到点按位置，
                                    // 上下滑动起手的小位移松手不改值
                                    latest = fractionToValue(change.position.x / size.width, range)
                                    onChange(latest)
                                    onCommit(latest)
                                }
                                return@awaitEachGesture
                            }
                            if (!dragging) {
                                val dx = abs(change.position.x - down.position.x)
                                val dy = abs(change.position.y - down.position.y)
                                // 竖直先占优：整段手势归面板滚动，滑条彻底让路，
                                // 不再等横向漂移把数值带走（面板到边滚不动时也一样）
                                if (dy > slop && dy >= dx) return@awaitEachGesture
                                // 横向明显占优（1.5 倍于竖直）才锁定拖动
                                if (dx <= slop || dx <= dy * 1.5f) continue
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
            val track = 10.dp.toPx()
            val radius = 8.dp.toPx()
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
