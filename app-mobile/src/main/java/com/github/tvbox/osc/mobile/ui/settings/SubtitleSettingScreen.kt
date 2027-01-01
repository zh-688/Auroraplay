package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.AppName
import com.github.tvbox.osc.mobile.NoPy
import com.github.tvbox.osc.mobile.data.OnlineSubtitles
import com.github.tvbox.osc.mobile.data.SubtitlePrefs
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppType
import kotlin.math.roundToInt

/** 设置页「字幕」入口副标题：在线源开启数 + 当前样式 */
fun subtitleSubtitle(): String =
    if (NoPy) "字号 " + SubtitlePrefs.size + " · " + SubtitlePrefs.colorLabel()
    else "在线源 " + OnlineSubtitles.sources.count { OnlineSubtitles.enabled(it) } +
        "/" + OnlineSubtitles.sources.size +
        " · 字号 " + SubtitlePrefs.size + " · " + SubtitlePrefs.colorLabel()

/**
 * 设置 → 字幕：在线字幕源（折叠入口）、样式（字号/上移/颜色/描边）。
 * 与播放器字幕面板共用同一状态源 [SubtitlePrefs]，两边改完同步；
 * 主副延时只在播放器里调（跟着当前视频走），这里不放；
 * 选哪条字幕、副字幕选条、在线搜索添加也仍在播放器里。
 * 顶部粘性实时预览：主字幕在下、副字幕在上（85% 字号），边调边看。
 */
@Composable
fun SubtitleSettingScreen(onBack: () -> Unit) {
    var showReset by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    SettingsPage(
        title = "字幕",
        onBack = onBack,
        actions = { SettingsTopAction("恢复默认", onClick = { showReset = true }) },
        aside = { SubtitlePreview() },
        stickyAside = true,
    ) {
        var sourcesExpanded by remember { mutableStateOf(false) }
        var enabledKeys by remember {
            mutableStateOf(OnlineSubtitles.sources.filter { OnlineSubtitles.enabled(it) }.map { it.key }.toSet())
        }
        SettingsResetConfirm(showReset, "恢复默认字幕样式", "只恢复字号、上移、颜色和描边；在线字幕源开关和延时不受影响。", { showReset = false }) {
            SubtitlePrefs.resetStyle()
            com.github.tvbox.osc.mobile.ui.AppToast.show(context, "已恢复字幕默认")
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
                    divider = true,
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
        if (!NoPy) SettingsGroup(
            "字幕来源",
            footer = "关掉的源不参与搜索。搜索添加、选主/副字幕和延时在播放器字幕面板里调。",
        ) {
            val enabledNames = OnlineSubtitles.sources.filter { it.key in enabledKeys }.map { it.name }
            SettingsRow(
                title = "在线字幕源",
                subtitle = if (enabledNames.isEmpty()) "全部关闭" else enabledNames.joinToString(" · "),
                value = "已开启 " + enabledKeys.size + "/" + OnlineSubtitles.sources.size,
                divider = sourcesExpanded,
                onClick = { sourcesExpanded = !sourcesExpanded },
                trailing = {
                    Icon(
                        if (sourcesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (sourcesExpanded) "收起" else "展开",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
            if (sourcesExpanded) {
                OnlineSubtitles.sources.forEachIndexed { index, source ->
                    SettingsSwitchRow(
                        title = source.name,
                        subtitle = null,
                        checked = source.key in enabledKeys,
                        onCheckedChange = { on ->
                            enabledKeys = if (on) enabledKeys + source.key else enabledKeys - source.key
                            OnlineSubtitles.setEnabled(source, on)
                        },
                        divider = index != OnlineSubtitles.sources.lastIndex,
                    )
                }
            }
        }
    }
}

/** 粘性实时预览：深色画面上主/副字幕按当前字号、颜色、描边、上移实时画 */
@Composable
private fun SubtitlePreview() {
    val color = when (SubtitlePrefs.color) {
        1 -> Color(0xFFFFE873)
        2 -> Color(0xFFFFB6C1)
        else -> Color.White
    }
    // 预览字号封顶 40，免得 72 档把预览框撑爆；超过封顶时在预览里明说，
    // 不让 40~72 档看起来毫无变化、误以为滑条没生效
    val capped = SubtitlePrefs.size > 40
    val mainSp = SubtitlePrefs.size.coerceIn(12, 40).sp
    Column(Modifier.fillMaxWidth()) {
        Text(
            if (capped) "实时预览 · 字号 ${SubtitlePrefs.size}（预览封顶 40 显示）" else "实时预览",
            fontSize = AppType.Caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(RoundedCornerShape(AppRadius.Md))
                .background(Brush.linearGradient(listOf(Color(0xFF2B3A55), Color(0xFF1A1F2B), Color(0xFF3B2B3F)))),
            contentAlignment = Alignment.BottomCenter,
        ) {
            if (capped) {
                com.github.tvbox.osc.mobile.ui.component.AppBadge(
                    text = "实际 ${SubtitlePrefs.size} · 预览 40",
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                    background = Color.Black.copy(alpha = 0.54f),
                    foreground = Color.White,
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(
                    start = 16.dp,
                    end = 16.dp,
                    // 上移百分比按预览高折算：0% 贴底，60% 抬到近顶部
                    bottom = (4 + SubtitlePrefs.offsetPercent * 1.1f).dp,
                ),
            ) {
                PreviewSubtitleText(
                    "副字幕示例 Secondary subtitle",
                    color = color,
                    fontSize = (mainSp.value * 0.85f).sp,
                    fontWeight = FontWeight.Normal,
                    stroke = SubtitlePrefs.stroke,
                )
                Spacer(Modifier.height(4.dp))
                PreviewSubtitleText(
                    "主字幕示例，${AppName}字幕样式预览",
                    color = color,
                    fontSize = mainSp,
                    fontWeight = FontWeight.Medium,
                    stroke = SubtitlePrefs.stroke,
                )
            }
        }
    }
}

/**
 * 预览字幕文字：描边开时先在八个方向各垫一层黑字再画本体，
 * 形成一圈真描边。此前只用一层淡阴影，深色预览底上几乎看不出，
 * 开关像没生效；真实播放的外挂/内挂描边都是整圈黑边，预览与之对齐。
 */
@Composable
private fun PreviewSubtitleText(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    stroke: Boolean,
) {
    Box(contentAlignment = Alignment.Center) {
        if (stroke) {
            val d = (fontSize.value * 0.07f).coerceAtLeast(1f).dp
            listOf(
                -d to 0.dp, d to 0.dp, 0.dp to -d, 0.dp to d,
                -d to -d, d to -d, -d to d, d to d,
            ).forEach { (x, y) ->
                Text(
                    text,
                    color = Color.Black,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.offset(x = x, y = y),
                )
            }
        }
        Text(
            text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = TextAlign.Center,
        )
    }
}
