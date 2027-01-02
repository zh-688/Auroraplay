package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.ui.anim.AppDialog
import com.github.tvbox.osc.mobile.ui.anim.AppDialogOptionShape
import com.github.tvbox.osc.mobile.ui.anim.appDialogWidth
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass
import com.github.tvbox.osc.mobile.data.ApiLine

/** 切换接口弹窗，对应 _ApiConfigSelectorDialog */
@Composable
fun ApiPickerDialog(
    visible: Boolean,
    lines: List<ApiLine>,
    activeUrl: String,
    onDismiss: () -> Unit,
    onManage: () -> Unit,
    onSwitch: (ApiLine) -> Unit,
) {
    AppDialog(visible = visible, onDismissRequest = onDismiss) {
        // scheme 在弹窗内取：AppDialog 已包 DialogGlassOverlay，壁纸下是玻璃文字色；
        // 在外面取会拿到页面/实底主题色，容器再铺 surface 就是白卡
        val scheme = MaterialTheme.colorScheme
        Surface(
            color = Color.Transparent,
            shape = RoundedCornerShape(AppRadius.Lg),
            shadowElevation = 6.dp,
            modifier = Modifier.appDialogWidth(),
        ) {
            Column(
                Modifier
                    .appDialogGlass(
                        solid = scheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(AppRadius.Lg),
                        borderFallback = scheme.outlineVariant,
                    )
                    // 上下留空对称：标题行 40dp，字形距顶约 19dp；末项圈距底 16dp
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Api,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(AppIcon.Md),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "切换接口",
                        fontSize = AppType.Headline,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = onManage, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "接口管理",
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcon.Sm),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (lines.isEmpty()) {
                    com.github.tvbox.osc.mobile.ui.EmptyState(
                        icon = Icons.Outlined.Api,
                        title = "暂无接口配置",
                        compact = true,
                        primaryActionLabel = "添加接口",
                        onPrimaryAction = onManage,
                        modifier = Modifier.padding(vertical = 20.dp),
                    )
                } else {
                    // 高度按条数定（行 52dp + 间距 6dp），上限 320dp 内滚动：
                    // 只给 heightIn(max) 时滚动列会撑到上限，条数少时底部一大片空白。
                    // 横屏再扣弹窗留白+标题行预留，列表底部不被裁出弹窗
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(
                                minOf(
                                    lines.size * 58 - 6,
                                    320,
                                    (com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().heightDp - 124)
                                        .coerceAtLeast(110),
                                ).dp,
                            )
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        lines.forEach { line ->
                            ApiPickerRow(
                                name = line.name,
                                selected = line.url == activeUrl,
                                onClick = { onSwitch(line) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ApiPickerRow(name: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(AppDialogOptionShape)
            // 照海报网格弹层：每项一圈粗亮描边，选中高亮底+主色字
            .background(if (selected) scheme.primaryContainer else scheme.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = AppDialogOptionShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) scheme.primary else scheme.surfaceVariant)
                .border(
                    width = 2.dp,
                    color = if (selected) scheme.primary else scheme.outline,
                    shape = CircleShape,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = name,
            fontSize = AppType.Title,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) scheme.primary else scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
