package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.ui.local.LocalConfigImporter

/** Changes how the next file/folder selection is read; existing URLs stay untouched. */
@Composable
fun LocalConfigReadMode(
    mode: LocalConfigImporter.Mode,
    onModeChange: (LocalConfigImporter.Mode) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("本地读取方式", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(LocalConfigImporter.Mode.LINK to "关联原文件", LocalConfigImporter.Mode.COPY to "导入副本").forEach { (option, label) ->
                val selected = mode == option
                val color = (if (selected) scheme.primary else scheme.onSurfaceVariant).copy(alpha = if (enabled) 1f else 0.4f)
                Row(
                    Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(AppRadius.Md))
                        .background(if (selected) scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha) else scheme.surfaceContainerLow)
                        .border(AppStroke, if (selected) scheme.primary else scheme.outlineVariant, RoundedCornerShape(AppRadius.Md))
                        .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = { onModeChange(option) })
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null, tint = color, modifier = Modifier.size(AppIcon.Sm))
                    Spacer(Modifier.width(4.dp))
                    Text(label, modifier = Modifier.weight(1f, fill = false), color = color,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = AppType.BodySmall, letterSpacing = 0.sp))
                }
            }
        }
        Text(
            if (mode == LocalConfigImporter.Mode.LINK) "下次选择直接使用原文件及配套资源，不生成副本。"
            else "下次选择导入副本；长按首页左上角可从原文件更新。",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** Configuration entry actions share a row only when every complete label fits. */
@Composable
fun ConfigSourceActions(
    onPaste: () -> Unit,
    onLocal: () -> Unit,
    showLocal: Boolean = true,
    modifier: Modifier = Modifier,
    pasteEnabled: Boolean = true,
    localEnabled: Boolean = true,
) {
    val actions = buildList {
        add(ConfigSourceAction(Icons.Rounded.ContentPaste, "粘贴链接", pasteEnabled, onPaste))
        if (showLocal) add(ConfigSourceAction(Icons.Rounded.FolderOpen, "本地配置", localEnabled, onLocal))
    }
    val textStyle = MaterialTheme.typography.labelLarge.copy(
        fontSize = AppType.BodySmall,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.sp,
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val widestLabel = actions.maxOf { action ->
        measurer.measure(action.label, style = textStyle, softWrap = false, maxLines = 1).size.width
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gapPx = with(density) { 8.dp.roundToPx() }
        val paddingPx = with(density) { 4.dp.roundToPx() }
        val minimumTouchWidthPx = with(density) { 48.dp.roundToPx() }
        // Use the narrowest rounded column, and the same padding used by the actual tiles.
        val columnWidthPx = (constraints.maxWidth - gapPx * (actions.size - 1)) / actions.size
        val useColumns = columnWidthPx >= maxOf(minimumTouchWidthPx, widestLabel + paddingPx * 2)
        if (useColumns) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { action ->
                    ConfigSourceActionButton(action, textStyle, stacked = actions.size > 1, modifier = Modifier.weight(1f))
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.forEach { action ->
                    ConfigSourceActionButton(action, textStyle, stacked = false, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

private data class ConfigSourceAction(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun ConfigSourceActionButton(
    action: ConfigSourceAction,
    textStyle: TextStyle,
    stacked: Boolean,
    modifier: Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    val contentColor = accent.copy(alpha = if (action.enabled) 1f else 0.4f)
    val buttonModifier = modifier
        .heightIn(min = 64.dp)
        .clip(RoundedCornerShape(AppRadius.Md))
        .background(accent.copy(alpha = if (action.enabled) 0.10f else 0.04f))
        .clickable(enabled = action.enabled, role = Role.Button, onClick = action.onClick)
    if (stacked) {
        Column(
            buttonModifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(action.icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(AppIcon.Sm))
            Spacer(Modifier.height(4.dp))
            Text(action.label, modifier = Modifier.fillMaxWidth(), style = textStyle, color = contentColor, textAlign = TextAlign.Center)
        }
    } else {
        Row(
            buttonModifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(action.icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(AppIcon.Sm))
            Spacer(Modifier.width(12.dp))
            Text(action.label, modifier = Modifier.weight(1f), style = textStyle, color = contentColor)
        }
    }
}
