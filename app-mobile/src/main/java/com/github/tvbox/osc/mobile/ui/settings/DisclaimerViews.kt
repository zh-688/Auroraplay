package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 免责声明的展示：设置页弹窗和首次启动条款页共用一套条款卡片。
 * 每条一张浅底卡片：左侧彩色小图标说明这条讲什么，标题 + 正文；最后是确认说明。
 */

/** 每条条款的图标和颜色，顺序和 [Disclaimer.clauses] 一致；条款多了用默认样式兜底 */
private val clauseLooks: List<Pair<ImageVector, Color>> = listOf(
    Icons.Rounded.Block to SettingsTint.Slate,
    Icons.Rounded.Hub to SettingsTint.Blue,
    Icons.Rounded.Person to SettingsTint.Orange,
    Icons.Rounded.Lock to SettingsTint.Purple,
    Icons.Rounded.Shield to SettingsTint.Teal,
    Icons.Rounded.Mail to SettingsTint.Pink,
)

/** 条款列表（不含外层滚动） */
@Composable
internal fun DisclaimerClauseList(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Disclaimer.clauses.forEachIndexed { index, (head, body) ->
            val (icon, color) = clauseLooks.getOrElse(index) { Icons.Rounded.Gavel to SettingsTint.Brown }
            DisclaimerClauseCard(index + 1, head, body, icon, color)
        }
        DisclaimerFooterNote()
    }
}

@Composable
private fun DisclaimerClauseCard(number: Int, head: String, body: String, icon: ImageVector, color: Color) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.onSurface.copy(alpha = 0.035f))
            .border(AppStroke, scheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(AppRadius.Md))
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(AppRadius.Sm)).background(color.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(AppIcon.Sm))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    number.toString().padStart(2, '0'),
                    fontSize = AppType.Caption,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = tabularFontFeature()),
                )
                Spacer(Modifier.width(8.dp))
                Text(head, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            }
            Spacer(Modifier.height(4.dp))
            Text(body, fontSize = AppType.BodySmall, lineHeight = 19.sp, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DisclaimerFooterNote() {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(accent.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.TaskAlt, contentDescription = null, tint = accent, modifier = Modifier.size(AppIcon.Sm))
        Spacer(Modifier.width(8.dp))
        Text(Disclaimer.FOOTER, fontSize = AppType.BodySmall, lineHeight = 18.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
    }
}

/** 设置页里的免责声明弹窗 */
@Composable
internal fun DisclaimerDialog(visible: Boolean, onDismiss: () -> Unit) {
    SettingsFormDialog(
        visible = visible,
        icon = Icons.Rounded.Gavel,
        iconColor = SettingsTint.Brown,
        title = Disclaimer.TITLE,
        subtitle = Disclaimer.LEAD,
        confirmText = "我知道了",
        dismissText = null,
        onConfirm = onDismiss,
        onDismiss = onDismiss,
    ) {
        DisclaimerClauseList()
    }
}

/** 首启条款页头部：盾牌徽标 + 标题 + 一句话 */
@Composable
internal fun DisclaimerBadgeHeader() {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(AppRadius.Lg))
            .background(accent.copy(alpha = 0.12f))
            .border(AppStroke, accent.copy(alpha = 0.18f), RoundedCornerShape(AppRadius.Lg)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Shield, contentDescription = null, tint = accent, modifier = Modifier.size(AppIcon.Lg))
    }
    Spacer(Modifier.height(16.dp))
    Text(Disclaimer.TITLE, fontSize = AppType.Display, fontWeight = FontWeight.SemiBold, color = scheme.onBackground)
    Spacer(Modifier.height(8.dp))
    Text(Disclaimer.LEAD, fontSize = AppType.Body, lineHeight = 20.sp, color = scheme.onSurfaceVariant)
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("${Disclaimer.clauses.size} 项条款", "约 1 分钟读完").forEach {
            Text(
                it,
                fontSize = AppType.Caption,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.onSurface.copy(alpha = 0.06f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}
