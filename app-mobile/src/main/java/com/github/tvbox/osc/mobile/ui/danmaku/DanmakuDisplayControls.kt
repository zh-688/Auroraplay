package com.github.tvbox.osc.mobile.ui.danmaku

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.settings.SettingsSlider
import com.github.tvbox.osc.mobile.ui.settings.SettingsSwitchRow
import com.github.tvbox.osc.player.danmu.DanmuStyle
import kotlin.math.roundToInt

/**
 * 弹幕显示控件：设置页「弹幕 → 显示」和播放器弹幕设置面板共用同一套，
 * 控件走 SettingsKit（开关行/滑条/数值胶囊/重置钮与设置页其它项一致，
 * 不再用播放器面板的 Pro* 样式），范围、默认值、标签只定义一份，
 * 状态都落 DanmuHelper。随机色与渐变色互斥：打开一个自动关掉另一个。
 *
 * [inset]：设置页已在 SettingsBlock 的 16dp 内边距里，传 false；
 * 播放器面板没有外层内边距，传 true 由控件自己补齐，两面左缘对齐。
 */
@Composable
fun DanmakuColorSwitches(state: DanmakuStyleState, inset: Boolean = true) {
    SettingsSwitchRow(
        title = "随机彩色",
        checked = state.colorMode == DanmuStyle.COLOR_RANDOM,
        onCheckedChange = { value ->
            state.selectMode(
                if (value) DanmuStyle.COLOR_RANDOM else DanmuStyle.COLOR_ORIGINAL,
            )
        },
        inset = inset,
    )
    SettingsSwitchRow(
        title = "渐变彩色",
        checked = state.colorMode == DanmuStyle.COLOR_GRADIENT,
        onCheckedChange = { value ->
            state.selectMode(
                if (value) DanmuStyle.COLOR_GRADIENT else DanmuStyle.COLOR_ORIGINAL,
            )
        },
        divider = false,
        inset = inset,
    )
}

/**
 * 显示行数 / 字体大小 / 滚动时长 / 不透明度 / 描边五根滑条。
 * 范围与重置值与注册表默认值一致（Settings DANMAKU_DISPLAY 组）：
 * 行数 1–15 默认 3、字号 60%–200% 默认 80%、时长默认 150%、
 * 不透明度默认 90%、描边 0–8 默认 3。时长是引擎的滚动时长系数，
 * 越大滚得越慢，标签写「滚动时长」不写「速度」免得反着理解。
 * [onChange] 拖动中实时回调（播放器推引擎预览、设置页直接落盘刷新预览），
 * [onCommit] 松手/点按/重置后回调（播放器落盘）。
 */
@Composable
fun DanmakuDisplaySliders(
    lines: Int,
    scale: Float,
    speed: Float,
    alpha: Float,
    stroke: Int,
    onChange: (lines: Int, scale: Float, speed: Float, alpha: Float, stroke: Int) -> Unit,
    onCommit: () -> Unit,
    inset: Boolean = true,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = if (inset) 16.dp else 0.dp),
    ) {
        SettingsSlider(
            title = "显示行数",
            valueLabel = "$lines 行",
            value = lines.toFloat(),
            range = 1f..15f,
            steps = 13,
            onValueChange = { onChange(it.roundToInt(), scale, speed, alpha, stroke) },
            onValueChangeFinished = { onCommit() },
            onReset = {
                onChange(3, scale, speed, alpha, stroke)
                onCommit()
            },
            canReset = lines != 3,
            divider = true,
        )
        SettingsSlider(
            title = "字体大小",
            valueLabel = "${(scale * 100).roundToInt()}%",
            value = scale,
            range = 0.6f..2f,
            onValueChange = { onChange(lines, it, speed, alpha, stroke) },
            onValueChangeFinished = { onCommit() },
            onReset = {
                onChange(lines, 0.8f, speed, alpha, stroke)
                onCommit()
            },
            canReset = scale != 0.8f,
            divider = true,
        )
        SettingsSlider(
            title = "滚动时长",
            valueLabel = "${(speed * 100).roundToInt()}%",
            value = speed,
            range = 0.5f..2.5f,
            onValueChange = { onChange(lines, scale, it, alpha, stroke) },
            onValueChangeFinished = { onCommit() },
            onReset = {
                onChange(lines, scale, 1.5f, alpha, stroke)
                onCommit()
            },
            canReset = speed != 1.5f,
            divider = true,
        )
        SettingsSlider(
            title = "不透明度",
            valueLabel = "${(alpha * 100).roundToInt()}%",
            value = alpha,
            range = 0.1f..1f,
            onValueChange = { onChange(lines, scale, speed, it, stroke) },
            onValueChangeFinished = { onCommit() },
            onReset = {
                onChange(lines, scale, speed, 0.9f, stroke)
                onCommit()
            },
            canReset = alpha != 0.9f,
            divider = true,
        )
        SettingsSlider(
            title = "弹幕描边",
            valueLabel = stroke.toString(),
            value = stroke.toFloat(),
            range = 0f..8f,
            steps = 7,
            onValueChange = { onChange(lines, scale, speed, alpha, it.roundToInt()) },
            onValueChangeFinished = { onCommit() },
            onReset = {
                onChange(lines, scale, speed, alpha, 3)
                onCommit()
            },
            canReset = stroke != 3,
        )
    }
}
