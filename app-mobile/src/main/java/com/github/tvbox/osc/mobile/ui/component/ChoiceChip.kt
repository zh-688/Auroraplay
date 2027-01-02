package com.github.tvbox.osc.mobile.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.anim.pressClickable
import com.github.tvbox.osc.mobile.ui.anim.pressCombinedClickable
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppChip
import com.github.tvbox.osc.mobile.ui.theme.AppChipGeometry
import com.github.tvbox.osc.mobile.ui.theme.AppIcon
import com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppStroke
import com.github.tvbox.osc.mobile.ui.theme.AppType
import com.github.tvbox.osc.mobile.ui.theme.appChipGeometry
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import com.github.tvbox.osc.mobile.ui.wallpaper.textColor
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText

/**
 * 选择芯片的唯一实现：几何一律走 [appChipGeometry]（视觉高/行高/圆角随
 * 主题与外观 → 字号与间距的芯片设置），选中一律 SemiBold + 强调色 1.5dp
 * 描边，未选中 1dp outlineVariant。分类展开弹窗、筛选展开弹窗、站源标签、
 * 设置选项、播放面板小胶囊、弹幕小选项、导航预览开关共用，不再各写一份。
 *
 * [tonal] 为真时选中底是强调色浅底、未选中是 onSurface 淡叠色（设置页/
 * 面板/弹幕这类铺在实底卡片上的表面）；为假时选中 primaryContainer、
 * 未选中 surface 实底（弹窗/标签这类需要把底下内容挡住的表面）。
 * [geometry] 非 null 时用固定几何，不跟首页分类芯片设置走（播放面板胶囊
 * 与首页分类解耦：调分类芯片高/行距不改变面板）；null 仍走 [appChipGeometry]。
 * [fillWidth] 给等宽分段/网格格子用，内层撑满格宽；否则按内容宽，
 * 超长按 [AppChip.LongMaxWidth] 截断。字号默认 BodySmall，层级需要时
 * 调用方传（如导航预览开关 Caption），几何与选中态仍同一套。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AppChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = AppType.BodySmall,
    maxLines: Int = 1,
    fillWidth: Boolean = false,
    tonal: Boolean = false,
    accent: Color = Color.Unspecified,
    showCheck: Boolean = false,
    enabled: Boolean = true,
    geometry: AppChipGeometry? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val accentColor = if (accent == Color.Unspecified) scheme.primary else accent
    val chip = geometry ?: appChipGeometry()
    val shape = RoundedCornerShape(chip.radius)
    Box(
        modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = chip.touchHeight)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .then(
                if (onLongClick != null) {
                    Modifier.pressCombinedClickable(
                        onClick = { if (enabled) onClick() },
                        onLongClick = { if (enabled) onLongClick() },
                    )
                } else {
                    Modifier.pressClickable(enabled = enabled, onClick = onClick)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.widthIn(max = AppChip.LongMaxWidth))
                .heightIn(min = chip.height)
                .clip(shape)
                .background(
                    when {
                        tonal && selected -> accentColor.copy(alpha = AppSelectedAlpha)
                        tonal -> scheme.onSurface.copy(alpha = 0.05f)
                        selected -> scheme.primaryContainer
                        else -> scheme.surface
                    },
                )
                .border(
                    width = if (selected) 1.5.dp else AppStroke,
                    color = when {
                        selected -> accentColor
                        tonal -> scheme.outlineVariant.copy(alpha = AppAlpha.BorderStrong)
                        else -> scheme.outlineVariant
                    },
                    shape = shape,
                )
                .padding(horizontal = AppChip.HorizontalPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(6.dp))
            } else if (showCheck && selected) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = accentColor, modifier = Modifier.size(AppIcon.Sm))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                fontSize = fontSize,
                // 裁掉 CJK 字体上下边距，文字在芯片里上下留白对称
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = when {
                    selected -> accentColor
                    tonal -> scheme.onSurfaceVariant
                    else -> scheme.onSurface
                },
                textAlign = TextAlign.Center,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (trailing != null) {
                Spacer(Modifier.width(6.dp))
                trailing()
            }
        }
    }
}

/**
 * 首页分类/筛选行的玻璃芯片：壁纸下半透明果冻底、选中反色，浅色实底下
 * primaryContainer/surface，选中态颜色过渡不硬切。两行共用这一份，
 * 只差字号层级（分类 Title、筛选 BodySmall，调用方传）。
 */
@Composable
fun AppGlassChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    fontSize: TextUnit = AppType.BodySmall,
) {
    val scheme = MaterialTheme.colorScheme
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val hasWallpaper = wallpaper.isActive
    val chip = appChipGeometry()
    val shape = RoundedCornerShape(chip.radius)
    val isLight = scheme.surface.luminance() > 0.5f
    val useLightText = wallpaper.useLightText
    // 壁纸下选中 chip 反色（浅字模式=白玻璃黑字，深字模式=黑玻璃白字），未选中随文字模式
    val jellyBgTarget = when {
        hasWallpaper && selected ->
            if (useLightText) Color.White.copy(alpha = 0.38f) else Color.Black.copy(alpha = 0.35f)
        hasWallpaper ->
            if (useLightText) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.12f)
        selected -> scheme.primary.copy(alpha = AppSelectedAlpha)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val jellyBorderTarget = when {
        hasWallpaper && selected ->
            if (useLightText) Color.White.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.45f)
        hasWallpaper ->
            if (useLightText) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.35f)
        selected -> scheme.primary.copy(alpha = 0.65f)
        else -> Color.White.copy(alpha = 0.35f)
    }
    val topLightTarget = Color.White.copy(alpha = if (selected) 0.30f else 0.21f)
    val textColorTarget = when {
        hasWallpaper && selected -> if (useLightText) Color.Black.copy(alpha = 0.87f) else Color.White
        hasWallpaper -> wallpaper.textColor()
        selected -> scheme.onPrimaryContainer
        else -> scheme.onSurface
    }
    val jellyBg by animateColorAsState(jellyBgTarget, AppMotion.microSpec(), label = "chipBg")
    val jellyBorder by animateColorAsState(jellyBorderTarget, AppMotion.microSpec(), label = "chipBorder")
    val topLight by animateColorAsState(topLightTarget, AppMotion.microSpec(), label = "chipLight")
    val textColor by animateColorAsState(textColorTarget, AppMotion.microSpec(), label = "chipText")
    val lightBg by animateColorAsState(
        if (selected) scheme.primaryContainer else scheme.surface, AppMotion.microSpec(), label = "chipLightBg",
    )
    val lightBorder by animateColorAsState(
        if (selected) scheme.primary else scheme.outlineVariant, AppMotion.microSpec(), label = "chipLightBorder",
    )
    // 壁纸白字加轻阴影：浅色区域也清晰；仅白字时加
    val whiteTextShadow = hasWallpaper && (useLightText != selected)
    // 外层即行高承接触摸，内层是看得见的 chip
    Box(
        Modifier
            .height(chip.touchHeight)
            .clip(shape)
            .pressClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .height(chip.height)
                .widthIn(max = AppChip.MaxWidth)
                .clip(shape)
                .then(
                    if (!hasWallpaper && isLight) {
                        Modifier.background(lightBg)
                    } else {
                        Modifier.background(
                            Brush.linearGradient(
                                colorStops = arrayOf(0f to topLight, 0.7f to jellyBg),
                                start = Offset.Zero,
                                end = Offset.Infinite,
                            ),
                        )
                    },
                )
                .border(
                    width = AppStroke,
                    color = if (!hasWallpaper && isLight) lightBorder else jellyBorder,
                    shape = shape,
                )
                .padding(horizontal = AppChip.HorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name,
                fontSize = fontSize,
                style = TextStyle(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    shadow = if (whiteTextShadow) {
                        Shadow(
                            color = Color.Black.copy(alpha = 0.26f),
                            blurRadius = 1.5f,
                            offset = Offset(0f, 0.5f),
                        )
                    } else null,
                ),
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = textColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
