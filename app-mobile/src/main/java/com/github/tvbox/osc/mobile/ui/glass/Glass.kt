package com.github.tvbox.osc.mobile.ui.glass

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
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
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass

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
 * 液态玻璃：折射驱动，边缘会弯折背景、带高光与色散。
 *
 * 深色底上的关键和浅色不同：玻璃要比背景**更暗**才有浮层感，
 * 所以 tint 用低透明度近黑，specular 和 ambientResponse 都要压住，否则整片发灰。
 *
 * minSdk 35 起折射着色器必跑；再手绘玻璃的上缘高光、渐变描边和底部压暗，
 * 观感仍是一块有厚度的玻璃。
 * 成本明显高于 [GlassSurface]，同屏控制在 1-2 个。
 */
@Composable
fun LiquidGlass(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(AppRadius.Lg),
    tint: Color = GlassBase.copy(alpha = 0.62f),
    specularIntensity: Float = 0.18f,
    chromaticAberration: Float = 0.12f,
    ambientResponse: Float = 0.18f,
    interactionSource: InteractionSource? = null,
    /** 浅色玻璃（白玻璃深图标）还是深色玻璃，决定手绘高光的强弱 */
    light: Boolean = tint.luminance() > 0.5f,
    content: @Composable BoxScope.() -> Unit,
) {
    val style = GlassStyle.regular.then {
        shape(shape)
        tint(tint)
        specularIntensity(specularIntensity)
        ambientResponse(ambientResponse)
        chromaticAberrationStrength(chromaticAberration)
        edgeShadow(Color.Black.copy(alpha = if (light) 0.10f else 0.22f))
    }
    val material = Modifier.hazeGlass(
        input = HazeInput.Backdrop(hazeState),
        style = style,
        performanceMode = HazePerformanceMode.Default,
        interactionSource = interactionSource,
    )
    Box(
        modifier = modifier
            .clip(shape)
            .then(material)
            .drawWithContent {
                drawContent()
                // 手绘玻璃感：上缘一道柔光、底部轻压暗、渐变描边（上亮下暗），两条路径都画，折射版上更立体
                val stroke = 1.dp.toPx()
                val outline = shape.createOutline(size, layoutDirection, this)
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (light) 0.42f else 0.14f),
                        0.42f to Color.Transparent,
                        1f to Color.Black.copy(alpha = if (light) 0.04f else 0.14f),
                    ),
                )
                drawOutline(
                    outline,
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (light) 0.85f else 0.32f),
                            Color.White.copy(alpha = if (light) 0.25f else 0.06f),
                        ),
                    ),
                    style = Stroke(width = stroke),
                )
            },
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
