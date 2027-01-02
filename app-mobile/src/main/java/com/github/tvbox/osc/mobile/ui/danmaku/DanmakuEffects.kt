package com.github.tvbox.osc.mobile.ui.danmaku

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.settings.SettingsSlider
import com.github.tvbox.osc.mobile.ui.settings.SettingsSwitchRow
import com.github.tvbox.osc.mobile.ui.theme.AppType
import com.github.tvbox.osc.util.DanmuHelper
import kotlin.math.roundToInt

/**
 * 特效开关组。特效是引擎里正常的滚动弹幕，只是绘制时套了层皮肤，
 * 所以这里只有开关和密度，没有字号、速度那些参数——那些跟着普通弹幕走。
 * 控件走 SettingsKit，与设置页/播放器面板两面一致；[inset] 同
 * DanmakuDisplayControls：设置页在 SettingsBlock 里传 false。
 */
@Composable
internal fun DanmakuEffectsSettings(
    showReset: Boolean = false,
    onChanged: () -> Unit = {},
    inset: Boolean = true,
) {
    var enabled by remember { mutableStateOf(DanmuHelper.isEffectEnabled()) }
    var step by remember { mutableIntStateOf(DanmuHelper.getEffectStep()) }
    var heart by remember { mutableStateOf(DanmuHelper.effectHeart()) }
    var aurora by remember { mutableStateOf(DanmuHelper.effectAurora()) }
    var blossom by remember { mutableStateOf(DanmuHelper.effectBlossom()) }
    var badge by remember { mutableStateOf(DanmuHelper.effectBadge()) }
    var candy by remember { mutableStateOf(DanmuHelper.effectCandy()) }
    var sword by remember { mutableStateOf(DanmuHelper.effectSword()) }
    val scheme = MaterialTheme.colorScheme

    Column(Modifier.fillMaxWidth()) {
        Text(
            if (enabled) {
                "每 $step 条普通弹幕挑 1 条带皮肤，弹幕密的时候特效也跟着密。"
            } else {
                "特效已关闭，下面是开启后用的设置，可以先调好。"
            },
            fontSize = AppType.Caption,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = if (inset) 16.dp else 0.dp, top = 4.dp, bottom = 2.dp),
        )
        SettingsSwitchRow(title = "启用特效弹幕", checked = enabled, inset = inset, onCheckedChange = { value ->
            enabled = value
            DanmuHelper.setEffectEnabled(value)
            onChanged()
        })
        Column(Modifier.fillMaxWidth().padding(horizontal = if (inset) 16.dp else 0.dp)) {
            SettingsSlider(
                title = "特效密度",
                valueLabel = "1 / $step",
                value = step.toFloat(),
                range = 2f..12f,
                steps = 9,
                onValueChange = { step = it.roundToInt() },
                onValueChangeFinished = {
                    DanmuHelper.setEffectStep(step)
                    onChanged()
                },
                onReset = {
                    step = 4
                    DanmuHelper.setEffectStep(step)
                    onChanged()
                },
                canReset = step != 4,
            )
        }
        SettingsSwitchRow(title = "爱心跳动", checked = heart, inset = inset, onCheckedChange = { value ->
            heart = value
            DanmuHelper.setEffectHeart(value)
            onChanged()
        })
        SettingsSwitchRow(title = "臻彩流光", checked = aurora, inset = inset, onCheckedChange = { value ->
            aurora = value
            DanmuHelper.setEffectAurora(value)
            onChanged()
        })
        SettingsSwitchRow(title = "樱花飘落", checked = blossom, inset = inset, onCheckedChange = { value ->
            blossom = value
            DanmuHelper.setEffectBlossom(value)
            onChanged()
        })
        SettingsSwitchRow(title = "主演徽章", checked = badge, inset = inset, onCheckedChange = { value ->
            badge = value
            DanmuHelper.setEffectBadge(value)
            onChanged()
        })
        SettingsSwitchRow(title = "CP 糖果", checked = candy, inset = inset, onCheckedChange = { value ->
            candy = value
            DanmuHelper.setEffectCandy(value)
            onChanged()
        })
        SettingsSwitchRow(title = "剑匣流光", checked = sword, inset = inset, divider = false, onCheckedChange = { value ->
            sword = value
            DanmuHelper.setEffectSword(value)
            onChanged()
        })
        if (showReset) {
            TextButton(
                onClick = {
                    DanmuHelper.resetEffects()
                    enabled = DanmuHelper.isEffectEnabled()
                    step = DanmuHelper.getEffectStep()
                    heart = DanmuHelper.effectHeart()
                    aurora = DanmuHelper.effectAurora()
                    blossom = DanmuHelper.effectBlossom()
                    badge = DanmuHelper.effectBadge()
                    candy = DanmuHelper.effectCandy()
                    sword = DanmuHelper.effectSword()
                    onChanged()
                },
                modifier = Modifier.align(Alignment.End),
            ) { Text("恢复特效默认") }
        }
    }
}
