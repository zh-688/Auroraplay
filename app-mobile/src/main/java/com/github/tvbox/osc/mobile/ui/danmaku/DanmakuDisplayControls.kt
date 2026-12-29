package com.github.tvbox.osc.mobile.ui.danmaku

import androidx.compose.runtime.Composable
import com.github.tvbox.osc.mobile.ui.player.ProSettingSlider
import com.github.tvbox.osc.mobile.ui.player.ProSwitchRow
import com.github.tvbox.osc.player.danmu.DanmuStyle

/**
 * 弹幕显示控件：设置页「弹幕 → 显示」和播放器弹幕设置面板共用同一套，
 * 范围、默认值、标签只定义一份，状态都落 DanmuHelper。
 * 随机色与渐变色互斥：打开一个自动关掉另一个。
 */
@Composable
fun DanmakuColorSwitches(state: DanmakuStyleState) {
    ProSwitchRow(
        title = "随机彩色",
        checked = state.colorMode == DanmuStyle.COLOR_RANDOM,
    ) { value ->
        state.selectMode(
            if (value) DanmuStyle.COLOR_RANDOM else DanmuStyle.COLOR_ORIGINAL,
        )
    }
    ProSwitchRow(
        title = "渐变彩色",
        checked = state.colorMode == DanmuStyle.COLOR_GRADIENT,
    ) { value ->
        state.selectMode(
            if (value) DanmuStyle.COLOR_GRADIENT else DanmuStyle.COLOR_ORIGINAL,
        )
    }
}

/**
 * 显示行数 / 字体大小 / 速度 / 不透明度 / 描边五根滑条。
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
) {
    ProSettingSlider(
        label = "显示行数",
        value = lines.toFloat(),
        range = 1f..10f,
        valueLabel = "$lines 行",
        onReset = {
            onChange(6, scale, speed, alpha, stroke)
            onCommit()
        },
        onChange = { onChange(it.toInt(), scale, speed, alpha, stroke) },
        onCommit = { onCommit() },
    )
    ProSettingSlider(
        label = "字体大小",
        value = scale,
        range = 0.5f..2f,
        valueLabel = "${(scale * 100).toInt()}%",
        onReset = {
            onChange(lines, 1f, speed, alpha, stroke)
            onCommit()
        },
        onChange = { onChange(lines, it, speed, alpha, stroke) },
        onCommit = { onCommit() },
    )
    ProSettingSlider(
        label = "弹幕速度",
        value = speed,
        range = 0.5f..2.5f,
        valueLabel = "${(speed * 100).toInt()}%",
        onReset = {
            onChange(lines, scale, 1f, alpha, stroke)
            onCommit()
        },
        onChange = { onChange(lines, scale, it, alpha, stroke) },
        onCommit = { onCommit() },
    )
    ProSettingSlider(
        label = "不透明度",
        value = alpha,
        range = 0.1f..1f,
        valueLabel = "${(alpha * 100).toInt()}%",
        onReset = {
            onChange(lines, scale, speed, 1f, stroke)
            onCommit()
        },
        onChange = { onChange(lines, scale, speed, it, stroke) },
        onCommit = { onCommit() },
    )
    ProSettingSlider(
        label = "弹幕描边",
        value = stroke.toFloat(),
        range = 0f..7f,
        valueLabel = stroke.toString(),
        onReset = {
            onChange(lines, scale, speed, alpha, 0)
            onCommit()
        },
        onChange = { onChange(lines, scale, speed, alpha, it.toInt()) },
        onCommit = { onCommit() },
    )
}
