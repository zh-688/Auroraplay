package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.anim.verticalEdgeFade

import com.github.tvbox.osc.mobile.ui.anim.pressClickable

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon


import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import com.github.tvbox.osc.mobile.ui.adaptive.windowLayout
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusBarsPadding
import com.github.tvbox.osc.mobile.ui.adaptive.ReadableWidth
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.readableWidth
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import com.github.tvbox.osc.mobile.ui.theme.withTabularNumbers
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.wallpaper.LocalWallpaperBaseScheme
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperCardBorder
import kotlin.math.roundToInt

/*
 * 设置页统一组件：设置主页和所有二级配置页共用一套视觉。
 * 分组 = 小标题 + 圆角容器 + 缩进分隔线；行 = 色调图标块 + 标题/说明 + 右侧值/开关/箭头。
 *
 * 壁纸模式下 WallpaperBackground 会把 surface 系全部置透明、文字换成壁纸文字色，
 * 这里的组件都按两种底色设计：容器靠描边分层，强调色用 [settingsAccent]，
 * 未选中的块用半透明的 onSurface 叠色，壁纸上和实底上都看得见。
 */

/** 图标块配色，浅色、深色底上都够亮 */
object SettingsTint {
    val Blue = Color(0xFF3B82F6)
    val Red = Color(0xFFEF4444)
    val Orange = Color(0xFFF97316)
    val Teal = Color(0xFF14B8A6)
    val Green = Color(0xFF22C55E)
    val Pink = Color(0xFFEC4899)
    val Purple = Color(0xFF8B5CF6)
    val Indigo = Color(0xFF6366F1)
    val Amber = Color(0xFFF59E0B)
    val Slate = Color(0xFF64748B)
    val Gray = Color(0xFF8E8E93)
    val Brown = Color(0xFFA16207)
    val Cyan = Color(0xFF06B6D4)
}

/**
 * 当前内容是否直接铺在壁纸上：WallpaperBackground 内容层会提供原主题，
 * BaseThemeOverlay（弹窗、面板）里又清掉，所以弹窗里返回 false
 */
@Composable
fun settingsOnWallpaper(): Boolean = LocalWallpaperBaseScheme.current != null

/**
 * 设置页内部层级转场（枢纽 ↔ 二级分区）：归「设置页」场景，与设置子页面
 * 进出同一套样式/关闭；此前内部 when 硬切、只有外层页面有动画，覆盖不全。
 * 播动画时每层铺不透明底（同 MobileRoot 页面层），新层间隙不透旧层文字。
 * [hub] 是枢纽层标识：离开枢纽为前进、回到枢纽为返回。
 */
@Composable
fun <T> SettingsSectionTransition(
    section: T,
    hub: T,
    content: @Composable (T) -> Unit,
) {
    val offsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.roundToPx() }
    androidx.compose.animation.AnimatedContent(
        targetState = section,
        transitionSpec = {
            com.github.tvbox.osc.mobile.ui.anim.AppMotion.scene(
                com.github.tvbox.osc.mobile.ui.anim.AppMotion.sceneStyle(
                    com.github.tvbox.osc.mobile.ui.theme.MotionScene.SETTINGS,
                ),
                forward = initialState == hub,
                systemOffsetPx = offsetPx,
            )
        },
        label = "settingsSection",
    ) { current ->
        com.github.tvbox.osc.mobile.ui.wallpaper.TransitionBackdrop(
            com.github.tvbox.osc.mobile.ui.anim.AppMotion.sceneEnabled(
                com.github.tvbox.osc.mobile.ui.theme.MotionScene.SETTINGS,
            ),
        ) {
            content(current)
        }
    }
}

/** 选中态/文字按钮的强调色：壁纸上强调色可能和壁纸撞色，改用壁纸文字色 */
@Composable
fun settingsAccent(): Color =
    if (settingsOnWallpaper()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary

/** 壁纸上靠描边分层；实底和弹窗里不描边（与设置主页一致） */
@Composable
internal fun settingsBorder(): Color = if (settingsOnWallpaper()) wallpaperCardBorder() else Color.Transparent

/** 未选中块的底色：实底和壁纸上都是一层淡淡的叠色 */
@Composable
internal fun settingsIdleFill(): Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f)

/** 分组卡圆角随「卡片圆角」风格缩放（基准 16） */
@Composable
private fun groupShape() = themedShape(AppRadius.Md)

// ---------------------------------------------------------------- 页面骨架

/** 二级页顶栏：返回 + 标题 + 右侧操作 */
@Composable
fun SettingsTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .stableStatusBarsPadding()
            .height(56.dp)
            .padding(start = 4.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = scheme.onSurface)
        }
        Text(
            title,
            fontSize = AppType.Headline,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        actions()
    }
}

/** 顶栏右侧的文字操作（恢复默认、重置、保存） */
@Composable
fun SettingsTopAction(label: String, onClick: () -> Unit, enabled: Boolean = true, danger: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    TextButton(onClick = onClick, enabled = enabled) {
        Text(
            label,
            fontSize = AppType.Body,
            fontWeight = FontWeight.Medium,
            color = when {
                !enabled -> scheme.onSurface.copy(alpha = 0.38f)
                danger -> scheme.error
                else -> settingsAccent()
            },
        )
    }
}

/** 恢复默认统一确认：同名操作一律先弹窗写明范围，确认后由调用方提示 */
@Composable
fun SettingsResetConfirm(visible: Boolean, title: String, message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text("恢复", color = MaterialTheme.colorScheme.primary) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 顶栏右侧的图标操作 */
@Composable
fun SettingsTopIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface)
    }
}

/** 宽屏设置页的内容最大宽度：两栏各约 560dp */
internal val SettingsWideWidth = 1200.dp

/**
 * 横屏 / 平板上设置页走宽屏版式：窗口够宽（≥840dp）且是横向，或者本身就很宽（≥960dp，大平板竖放）
 */
@Composable
internal fun settingsWide(): Boolean {
    val layout = windowLayout()
    return layout.widthDp >= com.github.tvbox.osc.mobile.ui.theme.AppBreakpoint.Expanded && (layout.landscape || layout.widthDp >= com.github.tvbox.osc.mobile.ui.theme.AppBreakpoint.Large)
}

/**
 * 可滚动的二级配置页：顶栏 + 分组内容。背景由外层宿主提供（主题底色或壁纸），本身透明。
 * [intro] 是顶栏下的一句说明，可空。
 *
 * 宽屏（平板横放、折叠屏展开）有两种真正的横屏版式，竖屏手机上都和原来一样是单列：
 * - 给了 [aside]（预览、概览这类「看效果」的内容）：左栏固定放 aside，右栏是设置项，两边各自滚动，
 *   改参数时预览一直在眼前；
 * - 没给 aside 且 [columns] 为真：分组按原顺序排成左右两栏（先排满左栏再排右栏，两栏高度尽量拉平），
 *   分组标题不会和它的内容拆到两栏，组下的说明也跟着自己的组。
 * 竖屏时 aside 放在内容最上面；[stickyAside] 为真时竖屏 aside 固定在顶栏下常驻，
 * 只有下面的设置项滚动（实时预览这类边调边看的内容用）。
 */
@Composable
fun SettingsPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    intro: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    aside: (@Composable ColumnScope.() -> Unit)? = null,
    stickyAside: Boolean = false,
    columns: Boolean = true,
    // 调用方上提的滚动状态：进二级页再返回时保持位置；不传则页内自记
    scrollState: ScrollState? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val ownScrollState = rememberScrollState()
    val pageScrollState = scrollState ?: ownScrollState
    val wide = settingsWide()
    val maxWidth = if (wide) SettingsWideWidth else ReadableWidth
    // 有底部按钮时键盘高度由底部栏让出来，内容区再垫一次会把滚动区挤成 0
    val insets = if (bottomBar == null) Modifier.navigationBarsPadding().imePadding() else Modifier
    Column(modifier.fillMaxSize().horizontalSafePadding()) {
        // 顶栏与内容同宽居中：宽屏上返回/标题/操作不再贴屏幕两边、内容却缩在中间
        Box(Modifier.readableWidth(maxWidth)) {
            SettingsTopBar(title = title, onBack = onBack, actions = actions)
        }
        when {
            wide && aside != null -> Row(
                Modifier
                    .weight(1f)
                    .readableWidth(maxWidth)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    Modifier
                        .weight(0.44f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        // 小白条/键盘高度加进内容底部留白，滚动区铺满全屏，卡片能滚进小白条后面
                        .then(insets)
                        .padding(top = 4.dp, bottom = 28.dp),
                    content = aside,
                )
                Column(
                    Modifier
                        .weight(0.56f)
                        .fillMaxHeight()
                        .verticalEdgeFade(pageScrollState.canScrollBackward, pageScrollState.canScrollForward)
                        .verticalScroll(pageScrollState)
                        .then(insets)
                        .padding(bottom = 28.dp),
                ) {
                    if (intro != null) SettingsIntro(intro)
                    content()
                }
            }
            wide && columns -> Column(
                Modifier
                    .weight(1f)
                    .verticalEdgeFade(pageScrollState.canScrollBackward, pageScrollState.canScrollForward)
                        .verticalScroll(pageScrollState)
                    .then(insets)
                    .readableWidth(maxWidth)
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
            ) {
                if (intro != null) SettingsIntro(intro)
                val scope = this
                SettingsColumns(gap = 24.dp) { with(scope) { content() } }
            }
            else -> {
                // 常驻 aside：固定在顶栏下不随滚动，滑轨区单独滚动，预览不被遮挡
                if (stickyAside && aside != null) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .readableWidth(maxWidth)
                            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
                        content = aside,
                    )
                }
                Column(
                    Modifier
                        .weight(1f)
                        .verticalEdgeFade(pageScrollState.canScrollBackward, pageScrollState.canScrollForward)
                        .verticalScroll(pageScrollState)
                        .then(insets)
                        .readableWidth(maxWidth)
                        .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
                ) {
                    if (intro != null) SettingsIntro(intro)
                    if (aside != null && !stickyAside) aside()
                    content()
                }
            }
        }
        if (bottomBar != null) {
            Box(
                Modifier
                    .navigationBarsPadding()
                    .imePadding()
                    .readableWidth(if (wide) 720.dp else ReadableWidth)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) { bottomBar() }
        }
    }
}

/** 两栏排布里「要和下一块待在同一栏」（分组标题、页说明）/「要和上一块待在同一栏」（组下说明） */
private object KeepWithNext
private object KeepWithPrevious

/**
 * 按原顺序把子块分成左右两栏：先排左栏再排右栏，挑一个分界让两栏高度最接近；
 * 分界不会落在「标题 | 它的内容」或「内容 | 它的说明」之间。不量固有尺寸，子块里放什么布局都行。
 */
@Composable
private fun SettingsColumns(gap: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val width = constraints.maxWidth
        val columnWidth = ((width - gapPx) / 2).coerceAtLeast(0)
        val child = androidx.compose.ui.unit.Constraints(minWidth = columnWidth, maxWidth = columnWidth)
        val placeables = measurables.map { it.measure(child) }
        val kinds = measurables.map { it.layoutId }
        val heights = placeables.map { it.height }
        val total = heights.sum()
        var split = placeables.size
        var best = Int.MAX_VALUE
        var prefix = 0
        for (k in 0..placeables.size) {
            if (k > 0) prefix += heights[k - 1]
            val allowed = k == 0 || k == placeables.size ||
                (kinds[k - 1] !== KeepWithNext && kinds[k] !== KeepWithPrevious)
            if (!allowed) continue
            val score = maxOf(prefix, total - prefix)
            if (score < best) {
                best = score
                split = k
            }
        }
        val left = heights.take(split).sum()
        layout(width, maxOf(left, total - left)) {
            var y = 0
            for (i in 0 until split) { placeables[i].place(0, y); y += heights[i] }
            y = 0
            for (i in split until placeables.size) { placeables[i].place(columnWidth + gapPx, y); y += heights[i] }
        }
    }
}

/** 顶栏下的页面说明 */
@Composable
fun SettingsIntro(text: String) {
    Text(
        text,
        fontSize = AppType.BodySmall,
        lineHeight = 19.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.layoutId(KeepWithNext).padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 4.dp),
    )
}

// ---------------------------------------------------------------- 分组

/** 分组小标题，右侧可带一个操作（如「清空」） */
@Composable
fun SettingsGroupTitle(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier
            .layoutId(KeepWithNext)
            .fillMaxWidth()
            // 间距节奏：组名上方留白分开上一组，组名贴紧自己的卡片（标题与内容同组一眼可辨）
            .padding(start = 4.dp, end = 2.dp, top = 14.dp, bottom = 5.dp)
            .heightIn(min = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = AppType.TitleLetterSpacing,
            color = settingsAccent(),
            modifier = Modifier.weight(1f),
        )
        if (action != null) {
            Text(
                action,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Medium,
                color = settingsAccent(),
                modifier = Modifier
                    .clip(RoundedCornerShape(AppRadius.Sm))
                    .clickable(onClick = onAction)
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    // 触摸区仍是 44dp，但只按标题行高 22dp 占位：带操作的分组标题不再比不带的高一截
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity),
                        )
                        val height = 22.dp.roundToPx()
                        layout(placeable.width, height) {
                            placeable.placeRelative(0, (height - placeable.height) / 2)
                        }
                    },
            )
        }
    }
}

/** 分组容器：圆角块 + 壁纸描边；[footer] 是组下方的灰色说明 */
@Composable
fun SettingsGroup(
    title: String? = null,
    modifier: Modifier = Modifier,
    footer: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            SettingsGroupTitle(title, action = action, onAction = onAction)
        } else {
            Spacer(Modifier.height(12.dp))
        }
        SettingsSurface(content = content)
        if (footer != null) SettingsFootnote(footer)
    }
}

/** 一块圆角容器（分组和独立卡片共用的底） */
@Composable
fun SettingsSurface(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    val shape = groupShape()
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceContainer)
            .border(
                com.github.tvbox.osc.mobile.ui.theme.AppStroke,
                // 实底上也给一圈淡描边：卡片与页面底色接近时（浅色白卡/深色灰卡）边界仍清楚，
                // 不靠加深分隔线硬分；壁纸上用壁纸描边，选中用强调色
                when {
                    selected -> accent
                    settingsOnWallpaper() -> settingsBorder()
                    else -> scheme.outlineVariant.copy(alpha = AppAlpha.Border)
                },
                shape,
            )
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

/** 组下方的灰色说明 */
@Composable
fun SettingsFootnote(text: String) {
    Text(
        text,
        fontSize = AppType.BodySmall,
        lineHeight = 17.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.layoutId(KeepWithPrevious).padding(start = 4.dp, end = 4.dp, top = 8.dp),
    )
}

/** 组内分隔线：[inset] 从文字起点画起 */
@Composable
fun SettingsDivider(inset: Boolean = true, start: androidx.compose.ui.unit.Dp = 16.dp) {
    HorizontalDivider(
        thickness = AppStroke,
        // onSurface 叠色：浅色/深色/壁纸上对比一致；旧 outlineVariant*0.38 在白卡上几乎看不见，项与项糊在一起
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = AppAlpha.DividerOnSurface),
        modifier = Modifier.padding(start = if (inset) start else 0.dp),
    )
}

// ---------------------------------------------------------------- 行

/** 色调图标块（淡底同色图标）；关掉「保留模块品牌色」时统一用强调色 */
@Composable
fun SettingsIconTile(icon: ImageVector, color: Color, size: androidx.compose.ui.unit.Dp = 30.dp) {
    val tint = if (LocalThemeConfig.current.brandColors) color else MaterialTheme.colorScheme.primary
    // M3 色调容器：淡底 + 同色图标，替代整块实心彩色，少装饰、层级更轻
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.33f))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.62f))
    }
}

/**
 * 通用设置行。[onClick] 不为空且没有 [trailing] 时右侧显示箭头。
 * [divider] 画行下的缩进分隔线，组内最后一行传 false。
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconColor: Color = SettingsTint.Blue,
    subtitle: String? = null,
    value: String? = null,
    enabled: Boolean = true,
    divider: Boolean = true,
    titleColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    /** 已在 SettingsBlock 等带内边距容器里时传 false，不再叠一层 16dp */
    inset: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    // 值不能让标题没地方：窄屏按比例收，宽屏维持 180dp
    // 横屏时行宽受限于 720dp 阅读宽度，按行宽而不是屏宽算右侧值的宽度
    val valueMaxWidth = (minOf(LocalConfiguration.current.screenWidthDp, 720) * 0.32f).dp.coerceIn(96.dp, 180.dp)
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressClickable(enabled = enabled, pressedScale = 0.99f, onClick = onClick) else Modifier)
            .padding(start = if (!inset) 0.dp else if (icon != null) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.alpha(if (enabled) 1f else 0.45f)) { SettingsIconTile(icon, iconColor) }
            Spacer(Modifier.width(12.dp))
        }
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = if (subtitle.isNullOrBlank()) 48.dp else 54.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .alpha(if (enabled) 1f else 0.45f)
                    .padding(end = if (inset) 12.dp else 0.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        title,
                        fontSize = AppType.Title,
                        fontWeight = FontWeight.Medium,
                        color = if (titleColor == Color.Unspecified) scheme.onSurface else titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            subtitle,
                            fontSize = AppType.BodySmall,
                            lineHeight = 16.sp,
                            color = scheme.onSurfaceVariant,
                            // 长说明（如磁盘缓存）在窄屏要 5–6 行，3 行会把尾句截掉；正则类超长副标题仍有上限兜底
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!value.isNullOrBlank()) {
                    Text(
                        value,
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.widthIn(max = valueMaxWidth),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                when {
                    trailing != null -> trailing()
                    onClick != null -> Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.size(AppIcon.Sm),
                    )
                }
            }
            if (divider) {
                HorizontalDivider(
                    thickness = AppStroke,
                    color = scheme.onSurface.copy(alpha = AppAlpha.DividerOnSurface),
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

/** 开关行：整行可点 */
@Composable
fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconColor: Color = SettingsTint.Blue,
    subtitle: String? = null,
    enabled: Boolean = true,
    divider: Boolean = true,
    inset: Boolean = true,
) {
    SettingsRow(
        title = title,
        modifier = modifier,
        icon = icon,
        iconColor = iconColor,
        subtitle = subtitle,
        enabled = enabled,
        divider = divider,
        inset = inset,
        onClick = { onCheckedChange(!checked) },
        trailing = {
            Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, colors = settingsSwitchColors())
        },
    )
}

/** 壁纸上 surface 全透明，关闭态轨道补一层淡色，不然只剩一圈描边 */
@Composable
fun settingsSwitchColors(): androidx.compose.material3.SwitchColors {
    val scheme = MaterialTheme.colorScheme
    return if (settingsOnWallpaper()) {
        androidx.compose.material3.SwitchDefaults.colors(
            uncheckedTrackColor = scheme.onSurface.copy(alpha = 0.12f),
            uncheckedThumbColor = scheme.onSurface.copy(alpha = 0.7f),
            uncheckedBorderColor = scheme.onSurface.copy(alpha = 0.35f),
        )
    } else {
        androidx.compose.material3.SwitchDefaults.colors()
    }
}

/**
 * 组内的自由内容块（选项组、滑条、输入框、预览），带统一内边距。
 * [title]/[hint] 是块上方的小字标签。嵌套在另一块内时传 [horizontalInset] = false，
 * 否则两层 16dp 水平内边距叠加，内容比同组其他项多缩进一截。
 */
@Composable
fun SettingsBlock(
    modifier: Modifier = Modifier,
    title: String? = null,
    hint: String? = null,
    divider: Boolean = true,
    horizontalInset: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(
                horizontal = if (horizontalInset) 16.dp else 0.dp,
                vertical = 10.dp,
            ),
        ) {
            if (title != null) {
                // 块标题比行标题小一档加粗：同卡内多个块靠标题分段，不与页面/行标题抢层级
                Text(title, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            }
            if (hint != null) {
                Spacer(Modifier.height(2.dp))
                Text(hint, fontSize = AppType.BodySmall, lineHeight = 16.sp, color = scheme.onSurfaceVariant)
            }
            if (title != null || hint != null) Spacer(Modifier.height(6.dp))
            content()
        }
        if (divider) SettingsDivider()
    }
}

// ---------------------------------------------------------------- 控件

/** 数值胶囊：滑杆类统一的当前值样式（强调色浅底 + 等宽数字，拖动时数字不跳宽） */
@Composable
internal fun SettingsValuePill(label: String) {
    val accent = settingsAccent()
    Text(
        label,
        style = androidx.compose.ui.text.TextStyle(
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
        ).withTabularNumbers(),
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(AppRadius.Pill))
            .background(accent.copy(alpha = 0.12f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

/** 恢复默认小圆钮：与导航设置 NavRange 同一样式，不再每项占一行「恢复默认」文字 */
@Composable
internal fun SettingsResetButton(title: String, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(36.dp),
        colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(
            contentColor = scheme.onSurfaceVariant.copy(alpha = 0.75f),
            disabledContentColor = scheme.onSurfaceVariant.copy(alpha = 0.22f),
        ),
    ) {
        Icon(
            Icons.Rounded.RestartAlt,
            contentDescription = "恢复默认：$title",
            modifier = Modifier.size(AppIcon.Sm),
        )
    }
}

/**
 * 设置滑杆统一轨道：所有滑杆页共用这一处（步进滑杆 / 普通滑杆 / 导航 NavRange）。
 * 不画刻度点——步数多时一排点把轨道糊成麻点，数值看右侧胶囊、单步靠 − / +；
 * 轨道/拇指走强调色，未走部分用 onSurface 淡叠色，深浅/壁纸上都看得见。
 * 高度 38dp：比默认 48 紧凑，拇指竖条不被裁，拖动热区仍够手指。
 */
@Composable
internal fun SettingsSliderTrack(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onValueChange,
        valueRange = range,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        colors = SliderDefaults.colors(
            thumbColor = accent,
            activeTrackColor = accent,
            inactiveTrackColor = scheme.onSurface.copy(alpha = 0.12f),
            activeTickColor = Color.Transparent,
            inactiveTickColor = Color.Transparent,
        ),
        modifier = modifier.height(38.dp).semantics { contentDescription = title },
    )
}

/** − / + 单步圆钮：淡底围圈，与选项胶囊同一视觉语言 */
@Composable
private fun SettingsStepButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(36.dp)) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(settingsIdleFill())
                .border(
                    AppStroke,
                    if (settingsOnWallpaper()) settingsBorder() else scheme.outlineVariant.copy(alpha = AppAlpha.Border),
                    CircleShape,
                )
                .alpha(if (enabled) 1f else 0.35f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = description, tint = scheme.onSurface, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * 整数微调块：标题 + 数值胶囊 + 恢复钮一行，说明紧贴标题下，滑杆一行。
 * 一项约 104–120dp（旧版标题/说明/数值/滑杆四层约 170dp），一屏能看全一组。
 * [divider] 画块下分隔线，组内最后一项传 false。
 */
@Composable
fun SettingsStepper(
    title: String,
    value: Int,
    unit: String,
    range: IntRange,
    onValueChange: (Int) -> Unit,
    onReset: () -> Unit,
    canReset: Boolean,
    hint: String? = null,
    divider: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                SettingsValuePill("$value $unit")
                SettingsResetButton(title = title, enabled = canReset, onClick = onReset)
            }
            if (hint != null) {
                Text(
                    hint,
                    fontSize = AppType.BodySmall,
                    lineHeight = 16.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp, end = 36.dp),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp),
            ) {
                SettingsStepButton(
                    icon = Icons.Rounded.Remove,
                    description = "$title 减少 1 $unit",
                    enabled = value > range.first,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChange((value - 1).coerceIn(range))
                    },
                )
                SettingsSliderTrack(
                    title = title,
                    value = value.toFloat(),
                    onValueChange = { next ->
                        val rounded = next.roundToInt().coerceIn(range)
                        if (rounded != value) onValueChange(rounded)
                    },
                    range = range.first.toFloat()..range.last.toFloat(),
                    steps = (range.last - range.first - 1).coerceAtLeast(0),
                    modifier = Modifier.weight(1f),
                )
                SettingsStepButton(
                    icon = Icons.Rounded.Add,
                    description = "$title 增加 1 $unit",
                    enabled = value < range.last,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onValueChange((value + 1).coerceIn(range))
                    },
                )
            }
        }
        if (divider) SettingsDivider()
    }
}

/** 等宽分段选项（每行 [columns] 个，多了自动换行） */
@Composable
fun <T> SettingsChoices(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = options.size,
    enabled: Boolean = true,
) {
    val haptic = LocalHapticFeedback.current
    Column(modifier.alpha(if (enabled) 1f else 0.45f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.chunked(columns.coerceAtLeast(1)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (value, label) ->
                    SettingsChip(
                        label = label,
                        selected = value == selected,
                        enabled = enabled,
                        fillWidth = true,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (value != selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(value)
                        },
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * 单个选项胶囊：几何/选中态走共享 [com.github.tvbox.osc.mobile.ui.component.AppChoiceChip]
 * （芯片高/圆角随芯片设置，选中强调色浅底+粗亮描边+对勾），设置页只
 * 注入壁纸感知的强调色。等宽分段传 [fillWidth] 撑满格宽，横滑行不传。
 */
@Composable
fun SettingsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        fillWidth = fillWidth,
        tonal = true,
        accent = settingsAccent(),
        showCheck = true,
        enabled = enabled,
        leading = leading,
    )
}

/**
 * 滑条：标题 + 数值胶囊一行，说明（可选）紧贴其下，轨道与步进滑杆同一套。
 * [divider] 用于同块内多条滑杆之间分隔，最后一项不传。
 */
@Composable
fun SettingsSlider(
    title: String,
    valueLabel: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    hint: String? = null,
    divider: Boolean = false,
    onReset: (() -> Unit)? = null,
    canReset: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                SettingsValuePill(valueLabel)
                if (onReset != null) {
                    SettingsResetButton(title = title, enabled = canReset, onClick = onReset)
                }
            }
            if (hint != null) {
                Text(
                    hint,
                    fontSize = AppType.BodySmall,
                    lineHeight = 16.sp,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
            SettingsSliderTrack(
                title = title,
                value = value,
                onValueChange = onValueChange,
                range = range,
                steps = steps,
                onValueChangeFinished = onValueChangeFinished,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (divider) SettingsDivider(inset = false)
    }
}

/** 输入框：淡叠色底、无下划线，实底和壁纸上都可读 */
@Composable
fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    label: String? = null,
    supporting: String? = null,
    isError: Boolean = false,
    readOnly: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    textStyle: androidx.compose.ui.text.TextStyle? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    val fill = scheme.onSurface.copy(alpha = 0.06f)
    TextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = singleLine,
        enabled = enabled,
        readOnly = readOnly,
        isError = isError,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = textStyle ?: MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
        label = label?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        placeholder = { Text(placeholder, fontSize = AppType.Body, color = scheme.onSurfaceVariant.copy(alpha = 0.7f)) },
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        visualTransformation = visualTransformation,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fill,
            unfocusedContainerColor = fill,
            disabledContainerColor = fill,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
            errorContainerColor = fill,
            cursorColor = accent,
            focusedTextColor = scheme.onSurface,
            unfocusedTextColor = scheme.onSurface,
            focusedLeadingIconColor = scheme.onSurfaceVariant,
            unfocusedLeadingIconColor = scheme.onSurfaceVariant,
            focusedTrailingIconColor = scheme.onSurfaceVariant,
            unfocusedTrailingIconColor = scheme.onSurfaceVariant,
        ),
        shape = RoundedCornerShape(AppRadius.Md),
        modifier = modifier.fillMaxWidth(),
    )
}

/** 主按钮（保存、完成） */
@Composable
fun SettingsPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = RoundedCornerShape(AppRadius.Pill),
        modifier = modifier.fillMaxWidth().height(48.dp),
    ) {
        if (loading) {
            com.github.tvbox.osc.mobile.ui.AppLoading(inline = true, color = MaterialTheme.colorScheme.onPrimary)
        } else {
            if (icon != null) {
                Icon(icon, null, modifier = Modifier.size(AppIcon.Sm))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, fontSize = AppType.Title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 次按钮（清除、选择图片） */
@Composable
fun SettingsSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val color = if (danger) scheme.error else settingsAccent()
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(AppRadius.Pill),
        border = BorderStroke(1.dp, if (danger) scheme.error.copy(alpha = 0.6f) else scheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = modifier.height(48.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(AppIcon.Sm))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, fontSize = AppType.Title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** 小号胶囊标签（使用中、已禁用、PY） */
@Composable
fun SettingsBadge(text: String, modifier: Modifier = Modifier, color: Color = settingsAccent()) {
    com.github.tvbox.osc.mobile.ui.component.AppBadge(
        text = text,
        modifier = modifier,
        background = color.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha),
        foreground = color,
    )
}

/** 警示条（权限被关、不支持） */
@Composable
fun SettingsNotice(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.error.copy(alpha = 0.12f))
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.WarningAmber, null, tint = scheme.error, modifier = Modifier.size(AppIcon.Sm))
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            fontSize = AppType.BodySmall,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
        )
        if (action != null) {
            TextButton(onClick = onAction) { Text(action, color = scheme.error, fontSize = AppType.BodySmall) }
        }
    }
}

/** 空状态：统一走 EmptyState（圆底图标 + 标题 + 说明 + 主按钮），保留设置页的上下留白 */
@Composable
fun SettingsEmpty(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    com.github.tvbox.osc.mobile.ui.EmptyState(
        icon = icon,
        title = title,
        modifier = modifier.padding(vertical = 48.dp),
        message = detail,
        actions = if (action != null) {
            {
                Button(onClick = onAction, shape = RoundedCornerShape(AppRadius.Pill)) {
                    Text(action, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            null
        },
    )
}
