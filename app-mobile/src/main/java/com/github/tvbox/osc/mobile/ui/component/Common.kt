package com.github.tvbox.osc.mobile.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 状态提示：统一走 EmptyState（圆底图标 + 标题 + 说明 + 操作） */
@Composable
fun StateHint(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    action: @Composable (() -> Unit)? = null,
) {
    com.github.tvbox.osc.mobile.ui.EmptyState(
        icon = Icons.Rounded.Info,
        title = title,
        modifier = modifier,
        message = detail,
        primaryActionLabel = primaryActionLabel,
        onPrimaryAction = onPrimaryAction,
        actions = action,
    )
}

/**
 * 徽标/角标统一：高 20dp、11sp SemiBold、横向内边距 8dp；
 * 外形由主题与外观 → 字号与间距「徽标样式」选（胶囊/圆角矩形/纯文字），
 * 纯文字时不画底、内边距归零。海报年份/备注、设置标签等共用。
 */
@androidx.compose.runtime.Composable
fun AppBadge(
    text: String,
    modifier: Modifier = Modifier,
    background: androidx.compose.ui.graphics.Color,
    foreground: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    val style = com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig.current.badgeStyle
    val shape = when (style) {
        com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.PILL ->
            androidx.compose.foundation.shape.RoundedCornerShape(
                com.github.tvbox.osc.mobile.ui.theme.AppRadius.Pill)
        com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.RECT ->
            androidx.compose.foundation.shape.RoundedCornerShape(
                com.github.tvbox.osc.mobile.ui.theme.AppRadius.Sm)
        com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.TEXT ->
            androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
    }
    androidx.compose.foundation.layout.Box(
        modifier
            .heightIn(min = com.github.tvbox.osc.mobile.ui.theme.AppBadge.Height)
            .clip(shape)
            .background(
                if (style == com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.TEXT) {
                    androidx.compose.ui.graphics.Color.Transparent
                } else {
                    background
                },
            )
            .padding(
                horizontal = if (style == com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.TEXT) {
                    0.dp
                } else {
                    com.github.tvbox.osc.mobile.ui.theme.AppBadge.HorizontalPadding
                },
                vertical = 2.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
      androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            androidx.compose.material3.Icon(
                icon,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(12.dp).padding(end = 3.dp),
            )
        }
        Text(
            text,
            color = foreground,
            fontSize = com.github.tvbox.osc.mobile.ui.theme.AppBadge.FontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = androidx.compose.ui.text.TextStyle(
                fontFeatureSettings = com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature()),
        )
      }
    }
}
