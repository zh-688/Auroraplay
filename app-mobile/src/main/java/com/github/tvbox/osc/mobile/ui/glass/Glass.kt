package com.github.tvbox.osc.mobile.ui.glass

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.theme.GlassBase
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBorder
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperDialogScrim
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * 毛玻璃容器：只做高斯模糊，成本低，适合大面积背景。
 */
@Composable
fun GlassSurface(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(AppRadius.Lg),
    radius: Dp = 24.dp,
    tint: Color = GlassBase.copy(alpha = 0.55f),
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .clip(shape)
            .hazeBlur(
                input = HazeInput.Backdrop(hazeState),
                style = HazeBlurStyle {
                    blurRadius(radius)
                    colorEffects(listOf(HazeColorEffect.tint(tint)))
                },
                performanceMode = HazePerformanceMode.Default,
            ),
        content = content,
    )
}

/**
 * 弹窗容器玻璃底（居中弹窗/底部弹层/菜单共用）：弹窗是独立 Window，Haze
 * 采样不到后面的壁纸，做不了真模糊，改半透明复合底跟壁纸同色——壁纸激活时
 * 先铺 [wallpaperDialogScrim] 半透明黑/白罩（明暗度可调，默认 82%）压住背后页面、只透壁纸色调，再叠页面
 * 玻璃面同数值的 [wallpaperGlassBrush] 渐变与 [wallpaperGlassBorder] 1dp
 * 细描边；文字走 DialogGlassOverlay 的壁纸文字色，不再是白色实底黑字。
 * 无壁纸时 scrim 与 brush 都回退 [solid] 全不透明，结果与原实底一致。
 * [solid] 按不透明色传入（surface / surfaceContainerHigh 等），仅无壁纸时用。
 */
@Composable
fun Modifier.appDialogGlass(solid: Color, shape: Shape, borderFallback: Color): Modifier {
    val brush = wallpaperGlassBrush(solid)
    val scrim = wallpaperDialogScrim(solid)
    val borderColor = wallpaperGlassBorder(borderFallback)
    return this
        .clip(shape)
        .background(scrim)
        .background(brush)
        .border(AppStroke, borderColor, shape)
}
