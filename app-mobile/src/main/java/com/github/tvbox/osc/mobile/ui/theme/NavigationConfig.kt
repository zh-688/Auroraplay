package com.github.tvbox.osc.mobile.ui.theme

enum class NavLayout(val label: String) { FLOATING("悬浮圆角"), CAPSULE("悬浮胶囊"), DOCKED("贴底通栏"), ISLANDS("分离按钮"), SPLIT("分体导航") }
enum class NavMaterial(val label: String) { SOLID("纯色"), TRANSLUCENT("半透明"), FROSTED("磨砂"), LIQUID("液态玻璃"), GRADIENT("渐变") }
enum class NavLabels(val label: String) { ALWAYS("始终显示"), SELECTED("仅选中显示"), NEVER("只显示图标") }
enum class NavIconStyle(val label: String) { ADAPTIVE("选中实心"), OUTLINED("始终线框"), FILLED("始终实心") }
enum class NavIndicator(val label: String) { LENS("滑动镜片"), PILL("胶囊"), CIRCLE("圆形"), LINE("下划线"), DOT("圆点"), NONE("仅颜色") }
enum class NavPosition(val label: String) { AUTO("自动适配"), BOTTOM("始终底部"), SIDE("宽屏侧栏") }
enum class NavAlignment(val label: String) { CENTER("居中"), START("靠左"), END("靠右") }
enum class NavColorMode(val label: String) { THEME("跟随主题"), WALLPAPER("跟随壁纸"), CUSTOM("自定义") }
enum class NavMotion(val label: String, val millis: Int?) {
    FOLLOW("跟随全局", null), OFF("关闭", 0), SOFT("轻柔", 360), STANDARD("标准", 260), LIVELY("活泼", 180)
    ;

    /** 设置里带具体时间显示；跟随全局的实际时长由界面切换速度决定，单独标 */
    val labelWithTime: String get() = millis?.let { "$label ${it}ms" } ?: label
}
enum class NavQuickAction(val label: String) { SEARCH("搜索"), HISTORY("历史"), FAVORITES("收藏") }

/**
 * 悬浮底栏怎么躲底部小白条（系统手势条）：
 * AVOID = 拾光原做法，底栏位置 = 小白条高度 + 底部悬浮距离，小白条显隐都不跳；
 * FIXED = 紫映做法，不算小白条高度，底栏恒悬在距屏幕底 [NAV_FIXED_BOTTOM_GAP_DP] 处。
 * 贴底通栏不适用（底色铺到最底、按钮在栏内让开）。
 */
enum class NavGestureBar(val label: String) { AVOID("让开小白条"), FIXED("固定悬空") }

const val NAV_FIXED_BOTTOM_GAP_DP = 14

data class NavGlass(
    val transmission: Float = 0.65f,
    val frost: Float = 0.45f,
    val tintStrength: Float = 0.2f,
    val refraction: Float = 0.55f,
    val thickness: Float = 0.45f,
    val edgeWidth: Float = 0.45f,
    val highlight: Float = 0.35f,
    val lightAngle: Int = 315,
    val edgeLight: Float = 0.45f,
    val dispersion: Float = 0.12f,
    val innerShadow: Float = 0.15f,
    val shadow: Float = 0.35f,
    val grain: Float = 0f,
)

/** Null colors inherit the current theme; opacity is deliberately stored separately. */
data class NavColors(
    val background: Int? = null,
    val gradientEnd: Int? = null,
    val selected: Int? = null,
    val inactive: Int? = null,
    val selectedLabel: Int? = null,
    val label: Int? = null,
    val indicator: Int? = null,
    val border: Int? = null,
)

data class NavItemOverride(val label: String = "", val icon: String = "")

/** Stable IDs survive plugin updates, localization and unavailable modules. */
data class NavigationConfig(
    val enabled: Boolean = false,
    val layout: NavLayout = NavLayout.CAPSULE,
    val material: NavMaterial = NavMaterial.LIQUID,
    val labels: NavLabels = NavLabels.ALWAYS,
    val iconStyle: NavIconStyle = NavIconStyle.ADAPTIVE,
    val indicator: NavIndicator = NavIndicator.LENS,
    val position: NavPosition = NavPosition.AUTO,
    val alignment: NavAlignment = NavAlignment.CENTER,
    val railOnRight: Boolean = false,
    val heightDp: Int = 60,
    val sideMarginDp: Int = 20,
    val bottomGapDp: Int = 8,
    val gestureBarMode: NavGestureBar = NavGestureBar.AVOID,
    val widthPercent: Int = 100,
    val maxWidthDp: Int = 560,
    val cornerDp: Int = 24,
    val railWidthDp: Int = 76,
    val iconSizeDp: Int = 22,
    val labelSizeSp: Int = 10,
    val labelGapDp: Int = 3,
    val itemGapDp: Int = 2,
    val horizontalLabels: Boolean = false,
    val expandSelected: Boolean = false,
    val boldSelected: Boolean = true,
    /**
     * 主栏最多放几个按钮（含「更多」）。0 = 自动：屏幕摆得下就全部直接显示，摆不下才收进「更多」。
     * 「更多」只在确实省出位置时出现，不会出现「更多」里只装一个、而它本来就放得下的情况。
     */
    val maxVisibleItems: Int = 0,
    val colorMode: NavColorMode = NavColorMode.THEME,
    val lightColors: NavColors = NavColors(),
    val darkColors: NavColors = NavColors(),
    val glass: NavGlass = NavGlass(),
    val darkGlass: NavGlass? = null,
    val gradientAngle: Int = 0,
    val borderWidthDp: Float = 0.6f,
    val indicatorOpacity: Float = 0.18f,
    val indicatorInsetDp: Int = 4,
    val indicatorBorder: Float = 0.4f,
    val autoContrast: Boolean = true,
    val motion: NavMotion = NavMotion.FOLLOW,
    val haptics: Boolean = true,
    val animateIcons: Boolean = true,
    val swipeToSwitch: Boolean = false,
    val hideOnScroll: Boolean = false,
    val reselectScrollTop: Boolean = false,
    val quickAction: NavQuickAction = NavQuickAction.SEARCH,
    /** Optional built-in destinations are opt-in, so upgrades preserve the existing bar. */
    val optionalItems: Set<String> = emptySet(),
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val overflow: Set<String> = emptySet(),
    val itemOverrides: Map<String, NavItemOverride> = emptyMap(),
    /** 启动页面只剩三选一："last" 上次主页面、"home" 首页、"settings" 设置。 */
    val startupKey: String = "home",
)

data class SavedNavigationPreset(val id: String, val name: String, val config: NavigationConfig)

const val MAX_NAVIGATION_PRESETS = 12
private const val MAX_NAVIGATION_ITEMS = 128
private val NavigationKey = Regex("[A-Za-z0-9][A-Za-z0-9_.:-]{0,95}")

/** Keep stored preferences portable while rejecting keys that cannot identify a destination. */
internal fun navigationKey(value: String): String? = value.trim().takeIf { NavigationKey.matches(it) }

private const val MAX_ICON_REF = 400_000

/** 图标引用：空串用模块图标，mod: 借用其它入口，img: 本地图片，data: 导出时内联的图片内容 */
internal fun navigationIconRef(value: String): String {
    val trimmed = value.trim().take(MAX_ICON_REF)
    return when {
        trimmed.startsWith("mod:") || trimmed.startsWith("img:") || trimmed.startsWith("data:") -> trimmed
        else -> navigationKey(trimmed)?.take(96).orEmpty()
    }
}

internal fun navigationName(value: String, limit: Int = 24): String {
    val cleaned = value.take(512).replace(Regex("[\\p{Cc}\\p{Cf}]"), " ")
        .replace(Regex("\\s+"), " ").trim()
    val end = cleaned.offsetByCodePoints(0, minOf(limit, cleaned.codePointCount(0, cleaned.length)))
    return cleaned.substring(0, end).trim()
}

private fun Float.unitOr(default: Float): Float = if (isFinite()) coerceIn(0f, 1f) else default

private fun NavGlass.normalized(): NavGlass {
    val defaults = NavGlass()
    return copy(
        transmission = transmission.unitOr(defaults.transmission),
        frost = frost.unitOr(defaults.frost),
        tintStrength = tintStrength.unitOr(defaults.tintStrength),
        refraction = refraction.unitOr(defaults.refraction),
        thickness = thickness.unitOr(defaults.thickness),
        edgeWidth = edgeWidth.unitOr(defaults.edgeWidth),
        highlight = highlight.unitOr(defaults.highlight),
        lightAngle = lightAngle.coerceIn(0, 360),
        edgeLight = edgeLight.unitOr(defaults.edgeLight),
        dispersion = dispersion.unitOr(defaults.dispersion),
        innerShadow = innerShadow.unitOr(defaults.innerShadow),
        shadow = shadow.unitOr(defaults.shadow),
        grain = grain.unitOr(defaults.grain),
    )
}

private fun NavColors.normalized(): NavColors = copy(
    background = background?.or(0xFF000000.toInt()),
    gradientEnd = gradientEnd?.or(0xFF000000.toInt()),
    selected = selected?.or(0xFF000000.toInt()),
    inactive = inactive?.or(0xFF000000.toInt()),
    selectedLabel = selectedLabel?.or(0xFF000000.toInt()),
    label = label?.or(0xFF000000.toInt()),
    indicator = indicator?.or(0xFF000000.toInt()),
    border = border?.or(0xFF000000.toInt()),
)

/** Every entry path (editor, theme import, backup and preset) uses the same bounds. */
fun normalizeNavigation(config: NavigationConfig): NavigationConfig {
    fun keys(values: Iterable<String>): List<String> = values.asSequence()
        .mapNotNull(::navigationKey).distinct().take(MAX_NAVIGATION_ITEMS).toList()
    val hidden = keys(config.hidden).filterNot { it == "home" || it == "settings" }.toSet()
    val overflow = keys(config.overflow).filterNot { it == "home" || it in hidden }.toSet()
    val defaults = NavigationConfig()
    return config.copy(
        heightDp = config.heightDp.coerceIn(48, 96),
        sideMarginDp = config.sideMarginDp.coerceIn(0, 64),
        bottomGapDp = config.bottomGapDp.coerceIn(0, 48),
        widthPercent = config.widthPercent.coerceIn(50, 100),
        maxWidthDp = config.maxWidthDp.coerceIn(240, 1200),
        cornerDp = config.cornerDp.coerceIn(0, 48),
        railWidthDp = config.railWidthDp.coerceIn(56, 120),
        iconSizeDp = config.iconSizeDp.coerceIn(16, 36),
        labelSizeSp = config.labelSizeSp.coerceIn(8, 18),
        labelGapDp = config.labelGapDp.coerceIn(0, 12),
        itemGapDp = config.itemGapDp.coerceIn(0, 24),
        maxVisibleItems = if (config.maxVisibleItems <= 0) 0 else config.maxVisibleItems.coerceIn(3, 7),
        lightColors = config.lightColors.normalized(),
        darkColors = config.darkColors.normalized(),
        glass = config.glass.normalized(),
        darkGlass = config.darkGlass?.normalized(),
        gradientAngle = config.gradientAngle.coerceIn(0, 360),
        borderWidthDp = config.borderWidthDp.takeIf { it.isFinite() }?.coerceIn(0f, 4f) ?: defaults.borderWidthDp,
        indicatorOpacity = config.indicatorOpacity.unitOr(defaults.indicatorOpacity),
        indicatorInsetDp = config.indicatorInsetDp.coerceIn(0, 16),
        indicatorBorder = config.indicatorBorder.takeIf { it.isFinite() }?.coerceIn(0f, 4f) ?: defaults.indicatorBorder,
        optionalItems = keys(config.optionalItems).toSet(),
        order = keys(config.order),
        hidden = hidden,
        overflow = overflow,
        itemOverrides = config.itemOverrides.entries.asSequence().mapNotNull { (key, value) ->
            navigationKey(key)?.let { id ->
                val item = NavItemOverride(navigationName(value.label, 16), navigationIconRef(value.icon))
                (id to item).takeUnless { item.label.isEmpty() && item.icon.isEmpty() }
            }
        }.distinctBy { it.first }.take(MAX_NAVIGATION_ITEMS).toMap(),
        // 旧值迁移：空串（原“跟随原设置”，实际一直进首页）和其它已删目的地一律归首页，
        // 备份/主题导入/预设都走这里，恢复后不会再出现第四个选项。
        startupKey = navigationKey(config.startupKey).takeIf { it == "last" || it == "home" || it == "settings" } ?: "home",
    )
}

/** Missing navigation data must preserve the user's pre-customization appearance. */
internal fun legacyNavigationConfig(labels: Boolean): NavigationConfig =
    NavigationConfig(
        enabled = false,
        layout = NavLayout.FLOATING,
        material = NavMaterial.FROSTED,
        labels = if (labels) NavLabels.ALWAYS else NavLabels.NEVER,
        heightDp = 56,
        sideMarginDp = 28,
        indicator = NavIndicator.NONE,
        glass = NavGlass(frost = 0.65f),
    )

internal fun normalizeNavigationPresets(presets: List<SavedNavigationPreset>): List<SavedNavigationPreset> =
    presets.asSequence().mapNotNull { preset ->
        val id = navigationKey(preset.id) ?: return@mapNotNull null
        val name = navigationName(preset.name).takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        SavedNavigationPreset(id, name, normalizeNavigation(preset.config))
    }.distinctBy { it.id }.distinctBy { it.name.lowercase(java.util.Locale.ROOT) }
        .take(MAX_NAVIGATION_PRESETS).toList()

/** Same-name saves replace that preset; a full library never silently drops another preset. */
internal fun savedNavigationPresets(
    presets: List<SavedNavigationPreset>,
    name: String,
    config: NavigationConfig,
    newId: String,
): List<SavedNavigationPreset>? {
    val cleanName = navigationName(name).takeIf { it.isNotEmpty() } ?: return null
    val current = normalizeNavigationPresets(presets)
    val previous = current.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
    if (previous == null && current.size >= MAX_NAVIGATION_PRESETS) return null
    val id = previous?.id ?: navigationKey(newId) ?: return null
    val updated = SavedNavigationPreset(id, cleanName, normalizeNavigation(config))
    return listOf(updated) + current.filterNot { it.id == id }
}
