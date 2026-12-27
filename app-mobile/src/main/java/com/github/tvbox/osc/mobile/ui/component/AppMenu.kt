package com.github.tvbox.osc.mobile.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay

/**
 * 全 App 统一的小下拉菜单（批次B）：五处 DropdownMenu 收口到这里，
 * 与播放器小菜单 ProMenuPopover 同一套数值语言——圆角 18dp、容器内边距
 * 由 M3 菜单给、选中项 12dp 圆角底色块（主色 12% 透明，播放器里是暖金
 * 13%，非播放器面跟随主题主色）。容器 surfaceContainerHigh 与确认/表单
 * 弹窗同族，壁纸下经 BaseThemeOverlay 恢复原主题（原先只有两处手动包，
 * 其余三处在壁纸下会吃到透明化色板，现统一）。
 * 动画仍是 M3 菜单自带的锚点展开+淡入：自绘 Popup 能对齐 AppMotion
 * 时长，但要重做锚点定位/贴边翻转/超高滚动，代价大于收益，保留。
 */
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    BaseThemeOverlay {
        val scheme = MaterialTheme.colorScheme
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier.border(
                width = 0.5.dp,
                color = scheme.outlineVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(18.dp),
            ),
            shape = RoundedCornerShape(18.dp),
            containerColor = scheme.surfaceContainerHigh,
            shadowElevation = 8.dp,
            content = content,
        )
    }
}

/**
 * 统一菜单项：[selected] 时给 12dp 圆角底色块（左右各内缩 6dp，
 * 同 ProMenuPopover 容器 6dp 内边距+格子 12dp 圆角），文字加粗与否
 * 由调用方在 text 里给（选中项建议 SemiBold+主色）。[colors] 不传走
 * M3 默认，危险项（删除）等显式传色不受影响。
 */
@Composable
fun AppDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    colors: MenuItemColors = MenuDefaults.itemColors(),
) {
    val scheme = MaterialTheme.colorScheme
    DropdownMenuItem(
        text = text,
        onClick = onClick,
        modifier = if (selected) {
            modifier
                .padding(horizontal = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.primary.copy(alpha = 0.12f))
        } else {
            modifier
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        colors = colors,
    )
}
