package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.data.OnlineSubtitles
import com.github.tvbox.osc.mobile.data.SubtitlePrefs
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import kotlin.math.abs
import kotlin.math.roundToInt

/** 设置页「字幕」入口副标题：在线源开启数 + 当前样式 */
fun subtitleSubtitle(): String =
    "在线源 " + OnlineSubtitles.sources.count { OnlineSubtitles.enabled(it) } +
        "/" + OnlineSubtitles.sources.size +
        " · 字号 " + SubtitlePrefs.size + " · " + SubtitlePrefs.colorLabel()

/**
 * 设置 → 字幕：在线字幕源、样式（字号/上移/颜色/描边）、主副延时。
 * 与播放器字幕面板共用同一状态源 [SubtitlePrefs]，两边改完同步；
 * 选哪条字幕、副字幕选条、在线搜索添加仍在播放器里（跟着当前视频走）。
 * 顶部粘性实时预览：主字幕在下、副字幕在上（85% 字号），边调边看。
 */
@Composable
fun SubtitleSettingScreen(onBack: () -> Unit) {
    SettingsPage(
        title = "字幕",
        onBack = onBack,
        actions = { SettingsTopAction("恢复默认", onClick = { SubtitlePrefs.resetStyleAndDelay() }) },
        aside = { SubtitlePreview() },
        stickyAside = true,
    ) {
        SettingsGroup(
            "在线字幕源",
            footer = "共 4 个可直接用的源，关掉的不参与搜索。搜索添加、选主/副字幕在播放器字幕面板里。",
        ) {
            OnlineSubtitles.sources.forEachIndexed { index, source ->
                var on by remember(source.key) { mutableStateOf(OnlineSubtitles.enabled(source)) }
                SettingsSwitchRow(
                    title = source.name,
                    subtitle = null,
                    checked = on,
                    onCheckedChange = {
                        on = it
                        OnlineSubtitles.setEnabled(source, it)
                    },
                    divider = index != OnlineSubtitles.sources.lastIndex,
                )
            }
        }
        SettingsGroup("样式", footer = "副字幕样式跟随主字幕，字号为主字幕的 85%，叠在主字幕上方。") {
            SettingsBlock {
                SettingsSlider(
                    title = "字幕字号",
                    valueLabel = SubtitlePrefs.size.toString(),
                    value = SubtitlePrefs.size.toFloat(),
                    range = 12f..72f,
                    steps = 59,
                    onValueChange = { SubtitlePrefs.setSize(it.roundToInt(), persist = false) },
                    onValueChangeFinished = { SubtitlePrefs.setSize(SubtitlePrefs.size) },
                )
                SettingsSlider(
                    title = "字幕上移",
                    valueLabel = "${SubtitlePrefs.offsetPercent}%",
                    value = SubtitlePrefs.offsetPercent.toFloat(),
                    range = 0f..60f,
                    steps = 59,
                    onValueChange = { SubtitlePrefs.setOffsetPercent(it.roundToInt(), persist = false) },
                    onValueChangeFinished = { SubtitlePrefs.setOffsetPercent(SubtitlePrefs.offsetPercent) },
                )
            }
            SettingsBlock(title = "颜色") {
                SettingsChoices(
                    options = listOf(0 to "白", 1 to "黄", 2 to "粉"),
                    selected = SubtitlePrefs.color,
                    onSelect = { SubtitlePrefs.setColor(it) },
                )
            }
            SettingsSwitchRow(
                title = "描边",
                subtitle = "文字加一圈深色描边，亮画面上更清楚",
                checked = SubtitlePrefs.stroke,
                onCheckedChange = { SubtitlePrefs.setStroke(it) },
                divider = false,
            )
        }
        SettingsGroup(
            "延时",
            footer = "正数延后、负数提前，步进 0.1 秒。这里改的是默认值，播放器里调完也会同步到这里；副字幕延时与主字幕分别控制。",
        ) {
            SettingsBlock(divider = false) {
                SettingsSlider(
                    title = "主字幕延时",
                    valueLabel = formatSubtitleDelay(SubtitlePrefs.delayMs),
                    value = SubtitlePrefs.delayMs / 1000f,
                    range = -10f..10f,
                    steps = 199,
                    onValueChange = { SubtitlePrefs.setDelayMs(delaySliderMs(it)) },
                )
                SettingsSlider(
                    title = "副字幕延时",
                    valueLabel = formatSubtitleDelay(SubtitlePrefs.secondaryDelayMs),
                    value = SubtitlePrefs.secondaryDelayMs / 1000f,
                    range = -10f..10f,
                    steps = 199,
                    onValueChange = { SubtitlePrefs.setSecondaryDelayMs(delaySliderMs(it)) },
                )
            }
        }
    }
}

private fun formatSubtitleDelay(ms: Long): String =
    if (ms == 0L) "0s" else "%+.1fs".format(ms / 1000f)

/** 延时滑条取值：步进 0.1s，零点附近吸附归零（与播放器面板同一规则） */
private fun delaySliderMs(valueSeconds: Float): Long {
    if (abs(valueSeconds) <= 0.12f) return 0L
    return (kotlin.math.round(valueSeconds * 10f).toLong() * 100L).coerceIn(-10_000L, 10_000L)
}

/** 粘性实时预览：深色画面上主/副字幕按当前字号、颜色、描边、上移实时画 */
@Composable
private fun SubtitlePreview() {
    val color = when (SubtitlePrefs.color) {
        1 -> Color(0xFFFFE873)
        2 -> Color(0xFFFFB6C1)
        else -> Color.White
    }
    // 预览字号封顶，免得 72 档把预览框撑爆；相对大小仍随滑条变化
    val mainSp = SubtitlePrefs.size.coerceIn(12, 40).sp
    val shadow = if (SubtitlePrefs.stroke) {
        Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 3f)
    } else {
        null
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            "实时预览",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(AppRadius.Md))
                .background(Brush.linearGradient(listOf(Color(0xFF2B3A55), Color(0xFF1A1F2B), Color(0xFF3B2B3F)))),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = 16.dp,
                    // 上移百分比按预览高折算：0% 贴底，60% 抬到近顶部
                    bottom = (4 + SubtitlePrefs.offsetPercent * 1.1f).dp,
                ),
            ) {
                Text(
                    "副字幕示例 Secondary subtitle",
                    color = color,
                    fontSize = (mainSp.value * 0.85f).sp,
                    textAlign = TextAlign.Center,
                    style = TextStyle(shadow = shadow),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "主字幕示例，拾光字幕样式预览",
                    color = color,
                    fontSize = mainSp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    style = TextStyle(shadow = shadow),
                )
            }
        }
    }
}
