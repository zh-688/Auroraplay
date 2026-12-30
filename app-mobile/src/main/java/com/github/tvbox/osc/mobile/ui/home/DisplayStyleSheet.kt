package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.data.ListDisplayStyle
import com.github.tvbox.osc.mobile.ui.anim.AppBottomSheet

/** 首页海报样式：全部样式一次列完，点选即生效，不再循环切换 */
@Composable
fun DisplayStyleSheet(
    selected: ListDisplayStyle,
    onPick: (ListDisplayStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    AppBottomSheet(onDismiss = onDismiss) { close ->
        val scheme = MaterialTheme.colorScheme
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "显示样式",
                fontSize = AppType.Title,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = com.github.tvbox.osc.mobile.ui.adaptive.adaptiveSheetHeight(0.6f, 0.62f))
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            ) {
                ListDisplayStyle.entries.forEach { style ->
                    val isSelected = style == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(AppRadius.Md))
                            .background(if (isSelected) scheme.primaryContainer else scheme.surface)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) scheme.primary else scheme.outlineVariant,
                                shape = RoundedCornerShape(AppRadius.Md),
                            )
                            .clickable { close { onPick(style) } }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            styleIcon(style),
                            contentDescription = null,
                            tint = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcon.Md),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = style.label,
                            fontSize = AppType.Title,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) scheme.primary else scheme.onSurface,
                        )
                        Spacer(Modifier.weight(1f))
                        if (isSelected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = "当前样式",
                                tint = scheme.primary,
                                modifier = Modifier.size(AppIcon.Sm),
                            )
                        }
                    }
                }
            }
        }
    }
}
