@file:OptIn(dev.chrisbanes.haze.ExperimentalHazeApi::class)

package com.github.tvbox.osc.mobile.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.ui.theme.NavGlass
import com.github.tvbox.osc.mobile.ui.theme.NavMaterial
import com.github.tvbox.osc.mobile.ui.theme.NavigationConfig
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.RefractionProfile
import dev.chrisbanes.haze.glass.hazeGlass
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Background only: no alpha, blur or shading is ever applied to the foreground icons and text. */
@Composable
internal fun NavGlassSurface(
    config: NavigationConfig,
    glass: NavGlass,
    hazeState: HazeState,
    background: Color,
    gradientEnd: Color,
    border: Color,
    light: Boolean,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    segmented: Boolean = false,
) {
    // 界面透明度「底部导航」倍率对自定义导航同样生效：在导航设置玻璃参数算出的
    // tintAlpha 之上再乘倍率（默认 100% 不变）。此前只乘默认底栏，用自定义导航时
    // 滑轨怎么拉都没变化，看着像和旧参数冲突，其实是根本没接上这条渲染路径。
    val navScale by com.github.tvbox.osc.mobile.data.UiAlphaPrefs.navScale.collectAsStateWithLifecycle()
    val tintAlpha = ((1f - glass.transmission * (1f - glass.tintStrength)) * navScale).coerceIn(0f, 1f)
    val tintColor = background.copy(alpha = tintAlpha)
    val radians = Math.toRadians(glass.lightAngle.toDouble())
    val lightX = cos(radians).toFloat()
    val lightY = sin(radians).toFloat()
    // Islands share one captured background. They use the lighter blur renderer, never one shader per item.
    val liquid = config.material == NavMaterial.LIQUID && !segmented
    val glassStyle = remember(glass, shape, tintColor, light) {
        GlassStyle.regular.then {
            shape(shape)
            optics(
                refractionStrength = glass.refraction,
                refractionHeightFraction = 0.05f + glass.thickness * 0.7f,
                refractionDisplacement = (glass.thickness * 40f).dp,
                refractionProfile = RefractionProfile.Edge((1f + glass.edgeWidth * 28f).dp),
                depth = if (glass.frost > 0f) 1f else 0f,
                blurRadius = (glass.frost * 36f).dp,
                refractionDetailIntensity = glass.refraction * glass.edgeLight,
            )
            tint(tintColor)
            specularIntensity(glass.highlight)
            specularExponent(8f + glass.thickness * 32f)
            lightPosition(BiasAlignment(lightX, lightY))
            ambientResponse(glass.edgeLight * 0.5f)
            edgeSoftness((0.1f + glass.edgeWidth * 2f).dp)
            edgeShadow(Color.Black.copy(alpha = glass.innerShadow * 0.55f))
            chromaticAberrationStrength(glass.dispersion)
            contrast(if (light) 0.04f else 0.08f)
            whitePoint(if (light) 0.04f else -0.08f)
        }
    }
    val material = when (config.material) {
        NavMaterial.SOLID -> Modifier.background(background.copy(alpha = (background.alpha * navScale).coerceIn(0f, 1f)))
        NavMaterial.GRADIENT -> Modifier.drawWithCache {
            val gradient = directionalGradient(background.copy(alpha = (background.alpha * navScale).coerceIn(0f, 1f)), gradientEnd.copy(alpha = (gradientEnd.alpha * navScale).coerceIn(0f, 1f)), config.gradientAngle, size.width, size.height)
            onDrawBehind { drawRect(gradient) }
        }
        NavMaterial.TRANSLUCENT -> Modifier.background(tintColor)
        NavMaterial.FROSTED, NavMaterial.LIQUID -> if (liquid) {
            Modifier.hazeGlass(
                input = HazeInput.Backdrop(hazeState),
                style = glassStyle,
                performanceMode = HazePerformanceMode.Default,
            )
        } else {
            Modifier.hazeBlur(
                input = HazeInput.Backdrop(hazeState),
                style = HazeBlurStyle {
                    // Explicitly enable the RenderScript fallback on Android 8–11.
                    blurEnabled(true)
                    blurRadius((glass.frost * 36f).dp)
                    noiseFactor(glass.grain * 0.18f)
                    colorEffects(listOf(HazeColorEffect.tint(tintColor)))
                    fallbackColorEffect(HazeColorEffect.tint(background.copy(alpha = maxOf(0.65f * navScale, tintAlpha).coerceIn(0f, 1f))))
                },
                performanceMode = HazePerformanceMode.Default,
            )
        }
    }
    Box(
        modifier.shadow((glass.shadow * 24f).dp, shape, clip = false,
            ambientColor = Color.Black.copy(alpha = glass.shadow * 0.35f),
            spotColor = Color.Black.copy(alpha = glass.shadow * 0.55f))
            .clip(shape)
            .then(material)
            .drawWithCache {
                val outline = shape.createOutline(size, layoutDirection, this)
                val edge = directionalGradient(
                    Color.White.copy(alpha = glass.edgeLight * if (light) 0.8f else 0.45f),
                    Color.Black.copy(alpha = glass.innerShadow * 0.4f),
                    glass.lightAngle, size.width, size.height,
                )
                val shine = directionalGradient(
                    Color.White.copy(alpha = glass.highlight * if (light) 0.22f else 0.12f),
                    Color.Transparent, glass.lightAngle, size.width, size.height,
                )
                val bottomShade = Brush.verticalGradient(listOf(Color.Transparent,
                    Color.Black.copy(alpha = glass.innerShadow * 0.22f)))
                val random = Random(7319)
                val grains = if (glass.grain > 0f) List((size.width * size.height / 130f).toInt().coerceIn(24, 1000)) {
                    Offset(random.nextFloat() * size.width, random.nextFloat() * size.height)
                } else emptyList()
                val dimensional = config.material == NavMaterial.LIQUID || config.material == NavMaterial.FROSTED
                onDrawWithContent {
                    drawContent()
                    if (dimensional) {
                        drawRect(shine)
                        drawRect(bottomShade)
                        drawOutline(outline, edge, style = Stroke((0.4f + glass.edgeWidth * 2f).dp.toPx()))
                        grains.forEachIndexed { index, point ->
                            drawCircle(if (index % 2 == 0) Color.White.copy(alpha = glass.grain * 0.16f)
                            else Color.Black.copy(alpha = glass.grain * 0.12f), 0.45.dp.toPx(), point)
                        }
                    }
                    if (config.borderWidthDp > 0f) {
                        drawOutline(outline, border, style = Stroke(config.borderWidthDp.dp.toPx()))
                    }
                }
            },
    )
}

private fun directionalGradient(start: Color, end: Color, angle: Int, width: Float, height: Float): Brush {
    val radians = Math.toRadians(angle.toDouble())
    val center = Offset(width / 2f, height / 2f)
    val direction = Offset(cos(radians).toFloat() * width / 2f, sin(radians).toFloat() * height / 2f)
    return Brush.linearGradient(listOf(start, end), center - direction, center + direction)
}
