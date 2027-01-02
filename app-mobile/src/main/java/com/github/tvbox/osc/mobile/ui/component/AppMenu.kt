package com.github.tvbox.osc.mobile.ui.component

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.MenuItemColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

/**
 * 全 App 统一的小下拉菜单（批次B）：五处 DropdownMenu 收口到这里，
 * 与播放器小菜单 ProMenuPopover 同一套数值语言——选中项 12dp 圆角
 * 底色块（主色 12% 透明，与选择弹窗 AppDialogOptionRow 选中底同值；
 * 播放器里是暖金 13%，非播放器面跟随主题主色）。
 * 容器与居中弹窗同款玻璃底（批次5补）：圆角 20dp、appDialogGlass
 * （半透明罩透壁纸 + 玻璃渐变 + 1dp 细描边，borderFallback
 * outlineVariant），壁纸下透出壁纸、无壁纸即实底，明暗都走
 * DialogGlassOverlay 壁纸文字色。
 * 底色由 modifier 的玻璃复合绘制，DropdownMenu 的 containerColor 必须
 * 透明，否则实底盖住玻璃（同 AppAlertDialog 的 Surface 透明写法）；
 * 阴影同理挪到玻璃 clip 外层手绘 8dp，DropdownMenu 自带 shadowElevation
 * 在 clip 内会被裁掉，故置 0 不重复画。
 * 动画仍是 M3 菜单自带的锚点展开+淡入：自绘 Popup 能对齐 AppMotion
 * 时长，但要重做锚点定位/贴边翻转/超高滚动，代价大于收益，保留。
 * 代价是玻璃底与阴影在 M3 展开动画层之外，容器先整块出现、条目再
 * 淡入缩放，关闭时容器随卸载消失；真机若觉突兀，再考虑给容器加
 * 同步淡入或自绘 Popup，本批不预先叠动画。
 */
@Composable
fun AppDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(AppRadius.Lg)
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismissRequest,
            modifier = modifier
                .shadow(8.dp, shape, clip = false)
                .appDialogGlass(
                    solid = scheme.surfaceContainerHigh,
                    shape = shape,
                    borderFallback = scheme.outlineVariant,
                ),
            shape = shape,
            containerColor = Color.Transparent,
            shadowElevation = 0.dp,
            content = content,
        )
    }
}

/**
 * 统一菜单项：每项一圈粗亮描边围住（照海报网格弹层），选中 1.5dp 主色圈+
 * 高亮底+文字变主色，未选 1dp outlineVariant 全亮圈+surface 底；
 * 项间 4dp 间距，圈与圈不贴。文字加粗与否由调用方在 text 里给。
 * [colors] 不传走 M3 默认，危险项（删除）等显式传色不受影响。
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
        text = {
            // 选中字体变主色；调用方 text 里写死的颜色不受影响
            CompositionLocalProvider(
                LocalContentColor provides if (selected) scheme.primary else scheme.onSurface,
            ) { text() }
        },
        onClick = onClick,
        modifier = modifier
            // 禁用项整项变淡：调用方写死的文字色与描边底色不随 enabled 变，
            // 不变淡看着和可点项一样（导航溢出菜单的暂不可用项）
            .alpha(if (enabled) 1f else 0.45f)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(if (selected) scheme.primaryContainer else scheme.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = RoundedCornerShape(AppRadius.Md),
            ),
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        enabled = enabled,
        colors = colors,
    )
}
