package com.github.tvbox.osc.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** 当前主题设置，供各模块读取圆角/品牌色/导航文字等开关 */
val LocalThemeConfig = staticCompositionLocalOf { ThemeConfig() }

/** 浅/深底色板：默认冷调白底与近黑底，OLED 换纯黑，染色时向强调色靠拢 */
private data class Neutrals(
    val canvas: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val line: Color,
    val text: Color,
    val textSub: Color,
    val textHint: Color,
)

private val LightNeutrals = Neutrals(Canvas, Surface, SurfaceAlt, Line, TextPrimary, TextSecondary, TextTertiary)
private val DarkNeutrals = Neutrals(NightCanvas, NightSurface, NightSurfaceAlt, NightLine, NightTextPrimary, NightTextSecondary, NightTextTertiary)
private val OledNeutrals = DarkNeutrals.copy(
    canvas = Color.Black,
    surface = Color(0xFF0B0B0E),
    surfaceAlt = Color(0xFF17171C),
    line = Color(0xFF24242C),
)

private fun Neutrals.tinted(toward: Color, amount: Float): Neutrals {
    if (amount <= 0f) return this
    return copy(
        canvas = lerp(canvas, toward, amount * 0.55f),
        surface = lerp(surface, toward, amount * 0.22f),
        surfaceAlt = lerp(surfaceAlt, toward, amount * 0.5f),
        line = lerp(line, toward, amount * 0.4f),
    )
}

private fun lightScheme(t: AccentTones, n: Neutrals): ColorScheme = lightColorScheme(
    primary = t.light,
    onPrimary = t.onLight,
    primaryContainer = t.lightContainer,
    onPrimaryContainer = t.onLightContainer,
    secondary = t.lightContainer,
    onSecondary = t.onLightContainer,
    secondaryContainer = t.lightContainer,
    onSecondaryContainer = t.onLightContainer,
    background = n.canvas,
    onBackground = n.text,
    surface = n.surface,
    onSurface = n.text,
    surfaceVariant = n.surfaceAlt,
    onSurfaceVariant = n.textSub,
    surfaceContainerLow = n.surface,
    surfaceContainer = n.surface,
    surfaceContainerHigh = n.surface,
    surfaceContainerHighest = n.surfaceAlt,
    outline = n.textHint,
    outlineVariant = n.line,
)

private fun darkScheme(t: AccentTones, n: Neutrals): ColorScheme = darkColorScheme(
    primary = t.dark,
    onPrimary = t.onDark,
    primaryContainer = t.darkContainer,
    onPrimaryContainer = t.onDarkContainer,
    secondary = t.darkContainer,
    onSecondary = t.onDarkContainer,
    secondaryContainer = t.darkContainer,
    onSecondaryContainer = t.onDarkContainer,
    background = n.canvas,
    onBackground = n.text,
    surface = n.surface,
    onSurface = n.text,
    surfaceVariant = n.surfaceAlt,
    onSurfaceVariant = n.textSub,
    surfaceContainerLow = n.surface,
    surfaceContainer = n.surface,
    surfaceContainerHigh = n.surfaceAlt,
    surfaceContainerHighest = n.surfaceAlt,
    outline = n.textHint,
    outlineVariant = n.line,
)

/** 当前设置下是否深色（跟随系统时读系统） */
@Composable
fun ThemeConfig.isDark(): Boolean = when (mode) {
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun KoreplayTheme(config: ThemeConfig = ThemeConfig(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = config.isDark()
    val dynamic = config.dynamicColor
    val tones = remember(config.accent, dynamic, context) {
        if (dynamic) {
            val l = dynamicLightColorScheme(context)
            val d = dynamicDarkColorScheme(context)
            AccentTones(
                light = l.primary, onLight = l.onPrimary,
                lightContainer = l.primaryContainer, onLightContainer = l.onPrimaryContainer,
                dark = d.primary, onDark = d.onPrimary,
                darkContainer = d.primaryContainer, onDarkContainer = d.onPrimaryContainer,
            )
        } else {
            accentTones(config.accent)
        }
    }
    val scheme = remember(tones, dark, config.darkStyle, config.tint) {
        if (dark) {
            val base = if (config.darkStyle == DarkStyle.OLED) OledNeutrals else DarkNeutrals
            darkScheme(tones, base.tinted(tones.darkContainer, config.tint))
        } else {
            lightScheme(tones, LightNeutrals.tinted(tones.lightContainer, config.tint))
        }
    }

    // 字号：资源配置里已带 Activity 创建时的倍率（MainActivity.attachBaseContext），
    // 这里只补上之后的改动，主窗口即时生效
    val density = adaptiveDensity(LocalDensity.current)
    val fontRatio = config.fontFactor / ThemeState.appliedFontFactor
    val themedDensity = remember(density, fontRatio) {
        if (fontRatio == 1f) density else Density(density.density, density.fontScale * fontRatio)
    }
    val systemHaptics = LocalHapticFeedback.current
    val haptics = if (config.haptics) systemHaptics else NoHaptics

    val shapes = remember(config.corner) { appShapes(config.corner) }
    MaterialTheme(colorScheme = scheme, typography = KoreplayTypography, shapes = shapes) {
        CompositionLocalProvider(
            LocalThemeConfig provides config,
            LocalAccentTones provides tones,
            LocalDensity provides themedDensity,
            LocalConfiguration provides adaptiveConfiguration(),
            LocalHapticFeedback provides haptics,
            content = content,
        )
    }
}

/**
 * 手机（短边 < 600dp）按短边 360dp 定密度：竖屏和原来 AutoSize 的观感一致，横屏宽度按比例放大到六百多 dp，
 * 不会再出现「横屏也只有 360dp 宽、控件放大三倍」。平板/折叠屏展开用系统原生密度。
 * 短边不随转屏变化，转屏前后控件大小一致。
 */
@Composable
private fun adaptiveDensity(base: Density): Density {
    val config = LocalConfiguration.current
    val scale = phoneScale(config)
    return remember(base, scale) {
        if (scale == 1f) base else Density(base.density * scale, base.fontScale)
    }
}

/** 系统短边 dp 换算到 360dp 的缩放比；大屏为 1 */
private fun phoneScale(config: android.content.res.Configuration): Float {
    val shortDp = config.smallestScreenWidthDp
    if (shortDp <= 0 || shortDp >= 600) return 1f
    return shortDp / 360f
}

/**
 * 页面里大量直接读 LocalConfiguration.screenWidthDp/screenHeightDp 排版：密度换算后这里同步换算，
 * 读到的就是与 Compose dp 一致的窗口尺寸。
 */
@Composable
private fun adaptiveConfiguration(): android.content.res.Configuration {
    val config = LocalConfiguration.current
    val scale = phoneScale(config)
    return remember(config, scale) {
        if (scale == 1f) {
            config
        } else {
            android.content.res.Configuration(config).apply {
                screenWidthDp = (config.screenWidthDp / scale).toInt()
                screenHeightDp = (config.screenHeightDp / scale).toInt()
                smallestScreenWidthDp = 360
                densityDpi = (config.densityDpi * scale).toInt()
            }
        }
    }
}

private object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/** 未自定义时保留各个详情布局的原始片名字号。 */
@Composable
@ReadOnlyComposable
fun detailTitleFontSize(defaultSp: Int): TextUnit =
    (LocalThemeConfig.current.detailTitleSizeSp ?: defaultSp).sp

/** 大标题换行时同步放大行高，默认布局继续继承原来的行高。 */
@Composable
@ReadOnlyComposable
fun detailTitleLineHeight(): TextUnit =
    LocalThemeConfig.current.detailTitleSizeSp?.let { (it * 1.3f).sp }
        ?: LocalTextStyle.current.lineHeight

/**
 * MaterialTheme shapes 与 [AppRadius] 阶梯对齐（C 组）：此前没设，M3 组件
 * （AlertDialog/BottomSheet/Chip/TextField/Card 等默认形状）走的是 M3 默认
 * 4/8/12/16/28，与自绘表面 8/14/20 两套圆角并存。
 * extraSmall/small/medium/large 随「卡片圆角」档缩放；extraLarge 是
 * M3 弹窗/底弹层默认形状，固定 [AppRadius.Lg]=20dp 不缩放，与自绘弹窗
 * [dialogShape] 同值（圆润档 ×1.5 到 30dp 太笨，28dp 已实测）。
 * 嵌套 MaterialTheme 只换 colorScheme 时必须把 shapes 一并透传
 * （shapes = MaterialTheme.shapes），否则内层又回 M3 默认。
 */
internal fun appShapes(corner: CornerStyle): Shapes {
    val f = corner.factor
    return Shapes(
        extraSmall = RoundedCornerShape(AppRadius.Sm * f / 2),
        small = RoundedCornerShape(AppRadius.Sm * f),
        medium = RoundedCornerShape(AppRadius.Md * f),
        large = RoundedCornerShape(AppRadius.Lg * f),
        extraLarge = RoundedCornerShape(AppRadius.Lg),
    )
}

/**
 * 按用户的圆角风格缩放的圆角形状，只给卡片/海报/底栏/设置分组用。
 * 弹窗/底弹层/播放器面板不走这里（固定 20dp，见 [dialogShape]）；
 * chip 圆角由高度推导、按钮胶囊，同样不缩放（见 [AppRadius] 语义表）。
 */
@Composable
@ReadOnlyComposable
fun themedShape(radius: Dp): RoundedCornerShape =
    RoundedCornerShape(radius * LocalThemeConfig.current.corner.factor)

/** 居中弹窗/播放器面板固定圆角 20dp，明确不随「卡片圆角」档缩放 */
fun dialogShape(): RoundedCornerShape = RoundedCornerShape(AppRadius.Lg)

/** 底部弹层顶部固定圆角 20dp，明确不随「卡片圆角」档缩放 */
fun dialogTopShape(): RoundedCornerShape =
    RoundedCornerShape(topStart = AppRadius.Lg, topEnd = AppRadius.Lg)
