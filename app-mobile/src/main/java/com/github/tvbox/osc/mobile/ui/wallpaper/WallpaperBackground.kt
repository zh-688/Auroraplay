package com.github.tvbox.osc.mobile.ui.wallpaper

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import com.github.tvbox.osc.mobile.ui.theme.SystemBarIconClaim
import com.github.tvbox.osc.mobile.ui.theme.SystemBarIconPriority
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/** 根层壁纸在窗口中的位置与像素尺寸，供面板形态按根层取景对齐 */
private class WallpaperRootFrame {
    val frame = mutableStateOf<Pair<IntOffset, IntSize>?>(null)
}

private val LocalWallpaperRootFrame = staticCompositionLocalOf<WallpaperRootFrame?> { null }

/**
 * 壁纸背景容器：未启用时使用普通主题底色；
 * 启用且有效时叠加壁纸层（不透明度/模糊）、深色遮罩和内容层。
 * 内容层的 MaterialTheme 覆写为壁纸配色：文字/图标深浅随 textMode 切换，卡片容器透明，描边使用 outlineVariant。
 * [hazeState] 传入时壁纸层注册为 Haze 源，使玻璃组件能采样壁纸。
 * [alignToWindow] 面板形态（只占窗口一部分）用：壁纸层按根层壁纸的实际像素
 * 尺寸铺、反向偏移面板相对根层的位置，取景与根层逐像素对齐。只按面板尺寸
 * 铺时 ContentScale.Crop 会按面板宽高比重新裁切，看起来像换了一张壁纸；
 * 按窗口尺寸换算 dp 再铺也会因窗口与根层实际尺寸不一致而错位（壁纸上移），
 * 所以这里全程像素：根层实测尺寸 + 面板相对根层的位置，不经 dp 换算。
 */
@Composable
fun WallpaperBackground(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    alignToWindow: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme

    if (!state.isActive) {
        Box(modifier.background(scheme.background), content = content)
        return
    }

    // 有壁纸时状态栏/导航栏图标深浅随文字模式
    SystemBarIconClaim(
        lightStatusIcons = state.useLightText,
        lightNavigationIcons = state.useLightText,
        priority = SystemBarIconPriority.Wallpaper,
    )

    // 根层（非对齐形态）把自己在窗口中的位置与像素尺寸登记给内容层，
    // 面板形态据此按根层取景对齐；对齐形态读祖先登记的那份
    val ownRootFrame = remember { WallpaperRootFrame() }
    val ancestorRootFrame = LocalWallpaperRootFrame.current
    val rootFrameState: MutableState<Pair<IntOffset, IntSize>?>? =
        if (alignToWindow) ancestorRootFrame?.frame else null
    // 面板在窗口中的位置：壁纸层反向偏移抵消。首帧位置未测得时只铺底色，
    // 不先按错误裁切闪一帧；位置只在 layout 阶段读，更新不触发内容重组，
    // measured 只翻一次，决定首帧之后才铺壁纸层
    val panelPosState = remember { mutableStateOf(IntOffset.Zero) }
    var measured by remember { mutableStateOf(false) }
    val containerSize = LocalWindowInfo.current.containerSize
    Box(
        modifier.then(
            (if (alignToWindow) Modifier.clipToBounds() else Modifier).onGloballyPositioned { coords ->
                val pos = coords.positionInWindow()
                val offset = IntOffset(pos.x.roundToInt(), pos.y.roundToInt())
                if (alignToWindow) {
                    if (panelPosState.value != offset) panelPosState.value = offset
                    if (!measured) measured = true
                } else {
                    val frame = offset to coords.size
                    if (ownRootFrame.frame.value != frame) ownRootFrame.frame.value = frame
                }
            },
        ),
    ) {
        if (!alignToWindow || measured) {
            // 壁纸层：对齐形态按根层实测像素尺寸铺并反向偏移面板相对根层
            // 的位置（无根层登记时退回窗口尺寸）；普通形态铺满自身。
            // 全程像素 layout，不经 dp 换算，避免窗口/根层尺寸差造成错位
            val layerModifier = if (alignToWindow) {
                Modifier.layout { measurable, _ ->
                    val root = rootFrameState?.value
                    val layerSize = root?.second ?: containerSize
                    val rootPos = root?.first ?: IntOffset.Zero
                    val placeable = measurable.measure(
                        Constraints.fixed(layerSize.width, layerSize.height),
                    )
                    layout(0, 0) {
                        val panelPos = panelPosState.value
                        placeable.place(rootPos.x - panelPos.x, rootPos.y - panelPos.y)
                    }
                }
            } else {
                Modifier.matchParentSize()
            }
            Box(layerModifier) {
                // 加载中/图片缺失时的底色兜底
                Box(Modifier.matchParentSize().background(scheme.background))
                Box(
                    Modifier
                        .matchParentSize()
                        .alpha(state.opacity)
                        .then(if (hazeState != null) Modifier.hazeSource(hazeState) else Modifier),
                ) {
                    // 壁纸一律不做交叉淡入：冷启动/回前台偶发重解码时，
                    // 半透明壁纸叠在画布色上整屏发虚，像先模糊再清晰；
                    // 解码好直接落图，换壁纸也是直接换（对齐形态同理，
                    // 否则进面板时壁纸先变淡再恢复，看起来像换了壁纸）。
                    WallpaperLayer(state, crossfadeMs = 0)
                }
                if (state.darkOverlay > 0f) {
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = state.darkOverlay)))
                }
            }
        } else {
            Box(Modifier.matchParentSize().background(scheme.background))
        }
        CompositionLocalProvider(
            LocalWallpaperRootFrame provides if (alignToWindow) ancestorRootFrame else ownRootFrame,
            LocalWallpaperBaseScheme provides scheme,
            LocalContentColor provides state.textColor(),
        ) {
            MaterialTheme(
                shapes = MaterialTheme.shapes,
                colorScheme = wallpaperScheme(
                    base = scheme,
                    text = state.textColor(),
                    secondary = state.secondaryTextColor(),
                    border = state.borderColor(),
                ),
            ) {
                content()
            }
        }
    }
}

/**
 * 页面转场的不透明底：根层壁纸只挂一份、页面本身透明，滑动/系统转场时
 * 新页卡片之间的透明间隙会透出旧页文字、两页重叠错位（真机截图实证）。
 * 真系统转场里每个窗口自带不透明底，旧页只在未被盖住的那条边露出来；
 * 这里给转场中的每一页铺一层与根层逐像素对齐的壁纸底（无壁纸回主题底色），
 * 效果同真窗口：新页盖住旧页，只剩位移露出的那条边。
 * [enabled] 为假（动画关）时原样透传，不多画一层、零开销。
 */
@Composable
fun TransitionBackdrop(
    enabled: Boolean,
    // 整页转场铺满；嵌在滚动区里的局部转场传 false，底只盖内容自身大小
    fill: Boolean = true,
    content: @Composable () -> Unit,
) {
    // 底作兄弟层垫在内容下、内容组合位置不随开关变化：在动效页里拨开关
    // 不会把当前页面状态重置回枢纽
    Box(if (fill) Modifier.fillMaxSize() else Modifier) {
        if (enabled) {
            // 同详情面板：先恢复原主题作底再派生壁纸配色，否则 scheme.background
            // 在壁纸配色下是透明的，底就不透明了
            val baseScheme = LocalWallpaperBaseScheme.current ?: MaterialTheme.colorScheme
            MaterialTheme(colorScheme = baseScheme, shapes = MaterialTheme.shapes) {
                WallpaperBackground(Modifier.matchParentSize(), alignToWindow = true) { }
            }
        }
        content()
    }
}

/** 当前壁纸图层：渐变色 / 本地文件 / 网络缓存文件（无缓存时回退在线加载）。 */
@Composable
internal fun WallpaperLayer(state: WallpaperState, fit: ContentScale = ContentScale.Crop, crossfadeMs: Int = 180) {
    when (state.type) {
        WallpaperType.GRADIENT -> Box(
            Modifier.fillMaxSize().drawBehind { drawRect(state.gradientBrush(size)) },
        )
        WallpaperType.LOCAL -> WallpaperImage(
            path = state.localPath,
            blur = state.blur,
            fit = fit,
            crossfadeMs = crossfadeMs,
        )
        WallpaperType.NETWORK -> {
            val cached = state.cachedNetworkPath
            if (cached.isNotEmpty() && remember(cached) { java.io.File(cached).exists() }) {
                WallpaperImage(path = cached, blur = state.blur, fit = fit, crossfadeMs = crossfadeMs)
            } else {
                NetworkWallpaperImage(url = state.networkUrl, blur = state.blur, fit = fit, crossfadeMs = crossfadeMs)
            }
        }
    }
}

@Composable
private fun WallpaperImage(path: String, blur: Float, fit: ContentScale = ContentScale.Crop, crossfadeMs: Int = 180) {
    val context = LocalContext.current
    val model = remember(path, context, crossfadeMs) {
        ImageRequest.Builder(context).data(java.io.File(path)).crossfade(crossfadeMs).build()
    }
    val imageModifier = if (blur > 0f) Modifier.fillMaxSize().blur(blur.dp) else Modifier.fillMaxSize()
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = fit,
        modifier = imageModifier,
    )
}

@Composable
private fun NetworkWallpaperImage(url: String, blur: Float, fit: ContentScale = ContentScale.Crop, crossfadeMs: Int = 180) {
    val context = LocalContext.current
    val model = remember(url, context, crossfadeMs) {
        val builder = ImageRequest.Builder(context).data(url).crossfade(crossfadeMs)
        val headers = WallpaperLibraryApi.getImageHeaders(url)
        builder.httpHeaders(
            NetworkHeaders.Builder().apply { headers.forEach { (k, v) -> set(k, v) } }.build(),
        )
        builder.build()
    }
    val imageModifier = if (blur > 0f) Modifier.fillMaxSize().blur(blur.dp) else Modifier.fillMaxSize()
    AsyncImage(
        model = model,
        contentDescription = null,
        contentScale = fit,
        modifier = imageModifier,
    )
}

/**
 * 壁纸主题覆写：内容区 surface 全系透明，卡片浮在壁纸上，靠 outlineVariant 细描边分层，文字/图标随深浅切换。
 * 弹窗/底弹层/菜单用 [DialogGlassOverlay] 跟壁纸同色玻璃（文字随壁纸文字色）；
 * 输入框等仍可用 [BaseThemeOverlay] 恢复原主题。
 */
private fun wallpaperScheme(
    base: ColorScheme,
    text: Color,
    secondary: Color,
    border: Color,
): ColorScheme {
    // 关键：用 base 色 copy(alpha=0) 而不是 Color.Transparent——Transparent 的 RGB 是纯黑，
    // 业务代码里大量 surface.copy(alpha=0.9f) 会泄出半透明黑块；保留原 RGB 则浅色主题
    // 下自动呈白玻璃，深色主题呈黑玻璃。
    return base.copy(
        background = base.background.copy(alpha = 0f),
        onBackground = text,
        onSurface = text,
        surfaceTint = Color.Transparent,
        surface = base.surface.copy(alpha = 0f),
        surfaceVariant = base.surfaceVariant.copy(alpha = 0f),
        surfaceContainerLow = base.surfaceContainerLow.copy(alpha = 0f),
        surfaceContainer = base.surfaceContainer.copy(alpha = 0f),
        surfaceContainerHigh = base.surfaceContainerHigh.copy(alpha = 0f),
        surfaceContainerHighest = base.surfaceContainerHighest.copy(alpha = 0f),
        onSurfaceVariant = secondary,
        outline = border,
        outlineVariant = border,
    )
}

/** 壁纸激活时保存的原主题（弹窗/输入框恢复实底用）；null=当前已在原主题 */
val LocalWallpaperBaseScheme = androidx.compose.runtime.staticCompositionLocalOf<ColorScheme?> { null }

/**
 * 恢复壁纸外的原主题：弹窗/输入框等需要主题文字可读的组件包这层；
 * 弹窗容器玻璃底在 overlay 内叠加（见 appDialogGlass），overlay 本身不画底。
 * 无壁纸时原样透传。
 */
@Composable
fun BaseThemeOverlay(content: @Composable () -> Unit) {
    val base = LocalWallpaperBaseScheme.current ?: run {
        content()
        return
    }
    CompositionLocalProvider(LocalWallpaperBaseScheme provides null) {
        MaterialTheme(colorScheme = base, shapes = MaterialTheme.shapes) {
            CompositionLocalProvider(LocalContentColor provides base.onSurface) {
                content()
            }
        }
    }
}

/**
 * 弹窗/底弹层/菜单的壁纸同色玻璃配色：壁纸激活时文字/次级文字/描边随壁纸
 * 文字模式（浅字壁纸→白字，深字壁纸→黑字），surface 全系改半透明黑/白玻璃，
 * 不再恢复浅色主题实底——容器底由 appDialogGlass 铺半透明罩让壁纸透出，
 * 弹窗颜色即壁纸颜色压暗/提亮一档。主色（选中/按钮）保留原主题。
 * 无壁纸时退回 [BaseThemeOverlay]，与原实底弹窗一致。
 * 内层再包 [BaseThemeOverlay] 时因 LocalWallpaperBaseScheme 已清零而透传，
 * 不会把玻璃配色顶回实底。
 */
@Composable
fun DialogGlassOverlay(content: @Composable () -> Unit) {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    if (!state.isActive) {
        BaseThemeOverlay(content)
        return
    }
    val base = LocalWallpaperBaseScheme.current ?: MaterialTheme.colorScheme
    val lightText = state.useLightText
    // 内层卡片/输入框底：浅字壁纸叠白玻璃、深字壁纸叠黑玻璃，半透明不发白
    val card = if (lightText) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
    val cardLow = if (lightText) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f)
    val scheme = base.copy(
        background = Color.Transparent,
        onBackground = state.textColor(),
        onSurface = state.textColor(),
        onSurfaceVariant = state.secondaryTextColor(),
        surfaceTint = Color.Transparent,
        surface = cardLow,
        surfaceVariant = card,
        surfaceContainerLow = cardLow,
        surfaceContainer = card,
        surfaceContainerHigh = card,
        surfaceContainerHighest = card,
        outline = state.borderColor(),
        outlineVariant = state.borderColor(),
    )
    CompositionLocalProvider(
        LocalWallpaperBaseScheme provides null,
        LocalContentColor provides state.textColor(),
    ) {
        MaterialTheme(colorScheme = scheme, shapes = MaterialTheme.shapes) { content() }
    }
}

/** 弹窗容器玻璃罩：壁纸激活时半透明黑（浅字）/白（深字），让背后壁纸透出同色；
 * 无壁纸回退 [fallback] 实色。不透明度由「主题与外观 → 弹窗背景」明暗度滑轨
 * 控制（DialogGlassPrefs，默认 0.82），弹窗/底部弹层/菜单共用一处生效；
 * 背景压暗已去掉，背后页面亮度只受这层罩影响。 */
@Composable
fun wallpaperDialogScrim(fallback: Color): Color {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    val alpha by com.github.tvbox.osc.mobile.data.DialogGlassPrefs.alpha
        .collectAsStateWithLifecycle()
    return if (state.isActive) {
        if (state.useLightText) Color.Black.copy(alpha = alpha) else Color.White.copy(alpha = alpha)
    } else fallback
}

// ──────── 取色辅助（供显式打补丁的组件使用） ────────

/** 页面级底色：有壁纸时透明 */
@Composable
fun wallpaperSurface(fallback: Color): Color {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    return if (state.isActive) Color.Transparent else fallback
}

/** 玻璃容器底：壁纸下与首页分类胶囊同数值（果冻渐变白22%→浅字20%/深字12%），
 * 避免 surfaceContainer.copy(alpha) 泄出原主题 RGB 发白洗白；无壁纸用 fallback 实色 */
@Composable
fun wallpaperGlassBrush(fallback: Color, scaleOverride: Float? = null): Brush {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    // 玻璃卡片透明度倍率（界面透明度设置，默认 1 = 原数值）；
    // scaleOverride 非空时改用它（历史/收藏按钮单独一条倍率，不跟卡片走）
    val cardScale by com.github.tvbox.osc.mobile.data.UiAlphaPrefs.cardScale.collectAsStateWithLifecycle()
    val scale = scaleOverride ?: cardScale
    return if (state.isActive) {
        Brush.linearGradient(
            colorStops = arrayOf(
                0f to Color.White.copy(alpha = (0.22f * scale).coerceIn(0f, 1f)),
                0.7f to if (state.useLightText) {
                    Color.White.copy(alpha = (0.20f * scale).coerceIn(0f, 1f))
                } else {
                    Color.White.copy(alpha = (0.12f * scale).coerceIn(0f, 1f))
                },
            ),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    } else {
        // 无壁纸：给了单独倍率的按钮面连实底 alpha 一起乘，滑轨照样有效
        val solid = if (scaleOverride != null) {
            fallback.copy(alpha = (fallback.alpha * scale).coerceIn(0f, 1f))
        } else fallback
        Brush.linearGradient(listOf(solid, solid))
    }
}

/** 玻璃容器描边：壁纸下白50%/35%，与分类胶囊一致 */
@Composable
fun wallpaperGlassBorder(fallback: Color, scaleOverride: Float? = null): Color {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    val scale = scaleOverride ?: 1f
    return if (state.isActive) {
        val base = if (state.useLightText) 0.50f else 0.35f
        Color.White.copy(alpha = (base * scale).coerceIn(0f, 1f))
    } else if (scaleOverride != null) {
        fallback.copy(alpha = (fallback.alpha * scale).coerceIn(0f, 1f))
    } else fallback
}

/** 玻璃容器前景：壁纸下用壁纸文字色，避免 onSurface 与发白底同色看不清 */
@Composable
fun wallpaperGlassFg(fallback: Color): Color {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    return if (state.isActive) state.textColor() else fallback
}

/** 卡片描边：有壁纸时按深浅切白/黑细边，无壁纸时无边 */
@Composable
fun wallpaperCardBorder(): Color {
    val state by WallpaperStore.state.collectAsStateWithLifecycle()
    return if (state.isActive) state.cardBorderColor() else Color.Transparent
}
