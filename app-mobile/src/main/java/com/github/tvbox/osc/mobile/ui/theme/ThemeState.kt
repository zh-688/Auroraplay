package com.github.tvbox.osc.mobile.ui.theme

import android.content.Context
import com.github.tvbox.osc.mobile.ui.navigation.NavigationIconEmbed
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.github.tvbox.osc.util.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) {
    LIGHT("浅色"),
    DARK("深色"),
    SYSTEM("跟随系统"),
}

/** 深色模式底色：标准深灰 / OLED 纯黑 */
enum class DarkStyle(val label: String) {
    STANDARD("深灰"),
    OLED("纯黑"),
}

enum class FontScale(val label: String, val factor: Float) {
    SMALL("小", 0.9f),
    NORMAL("标准", 1f),
    LARGE("大", 1.1f),
    XLARGE("特大", 1.2f),
}

/** 卡片圆角档位：按倍率缩放统一圆角阶梯（8/14/20/999），海报/卡片/底栏/设置分组共用 */
enum class CornerStyle(val label: String, val factor: Float) {
    SQUARE("紧凑", 0.5f),
    STANDARD("标准", 1f),
    ROUND("圆润", 1.5f),
    ;

    /** 设置里带具体倍率显示，如「紧凑 ×0.5」 */
    val labelWithFactor: String get() = label + " ×" + factor.toString().removeSuffix(".0")
}

/** 界面切换动画速度：按倍率缩放 AppMotion 时长，关闭 = 0 */
enum class MotionSpeed(val label: String, val factor: Float) {
    OFF("关闭", 0f),
    FAST("快速", 0.6f),
    NORMAL("标准", 1f),
    RELAXED("舒缓", 1.4f),
    ;

    /** 页面/弹窗中档时长（基准 260ms × 倍率），设置里标具体时间用。「系统」样式同此档 */
    val pageMillis: Int get() = (260 * factor).toInt()
    /** 微交互快档时长（基准 160ms × 倍率）：按压、选中色等小动作 */
    val microMillis: Int get() = (160 * factor).toInt()
    /** 底弹层慢档时长（基准 360ms × 倍率） */
    val sheetMillis: Int get() = (360 * factor).toInt()
    val labelWithTime: String get() = "$label ${pageMillis}ms"
}

/** 分场景页面转场样式；弹窗里一次列全，时长仍由 [MotionSpeed] 缩放 */
enum class SceneMotion(val label: String, val hint: String) {
    SYSTEM("系统", "仿系统转场：只轻移一小段加淡入。时长和下面三种一样，标准档 260ms，随界面切换速度缩放"),
    SLIDE("滑动", "整页左右滑动。标准档 260ms，随界面切换速度缩放"),
    FADE("纯淡入", "只淡入淡出，不位移。标准档 260ms，随界面切换速度缩放；底部导航选它时先淡出再淡入，会稍长一点"),
    SCALE_FADE("缩放淡入", "轻微缩放加淡入淡出。标准档 260ms，随界面切换速度缩放"),
    OFF("关闭", "直接切换，无动画"),
}

/** 居中弹窗进出样式；底弹层恒为上滑减速，关=全部直接出现/消失 */
enum class DialogMotion(val label: String, val hint: String) {
    SCALE_FADE("淡入放大", "淡入并从 96% 放大落位。标准档 260ms，随界面切换速度缩放；底弹层标准档 360ms"),
    FADE("纯淡入", "只淡入淡出，不缩放。标准档 260ms，随界面切换速度缩放；底弹层标准档 360ms"),
    OFF("关闭", "弹窗与底弹层直接出现/消失"),
}

/** 徽标/角标样式：高度/字号/内边距统一，只换外形 */
enum class BadgeStyle(val label: String) {
    PILL("胶囊"),
    RECT("圆角矩形"),
    TEXT("纯文字"),
}

/** 可单独选动画的场景 */
enum class MotionScene(val title: String, val subtitle: String) {
    SECONDARY("二级页", "搜索、收藏、历史等页面进出"),
    DETAIL("详情页", "进入和退出播放详情"),
    BOTTOM_NAV("底部导航", "首页、设置等标签切换"),
    SETTINGS("设置页", "设置子页面进出"),
}

/**
 * 各场景的转场样式。默认全部关闭：新装与恢复默认都是直接切换、无动画；
 * 已存的旧设置不迁移、不覆盖，想开动画在动效页逐项选。
 */
data class SceneMotionConfig(
    val secondary: SceneMotion = SceneMotion.OFF,
    val detail: SceneMotion = SceneMotion.OFF,
    val bottomNav: SceneMotion = SceneMotion.OFF,
    val settings: SceneMotion = SceneMotion.OFF,
) {
    operator fun get(scene: MotionScene): SceneMotion = when (scene) {
        MotionScene.SECONDARY -> secondary
        MotionScene.DETAIL -> detail
        MotionScene.BOTTOM_NAV -> bottomNav
        MotionScene.SETTINGS -> settings
    }

    fun with(scene: MotionScene, style: SceneMotion): SceneMotionConfig = when (scene) {
        MotionScene.SECONDARY -> copy(secondary = style)
        MotionScene.DETAIL -> copy(detail = style)
        MotionScene.BOTTOM_NAV -> copy(bottomNav = style)
        MotionScene.SETTINGS -> copy(settings = style)
    }
}

/** 主题与外观的全部设置 */
data class ThemeConfig(
    val mode: ThemeMode = ThemeMode.LIGHT,
    /** 强调色种子（ARGB），浅/深两套主色由它推导 */
    val accent: Int = AccentPresets.Default.argb,
    /** Android 12+ 跟随系统壁纸取色，开启时忽略 [accent] */
    val dynamicColor: Boolean = false,
    val darkStyle: DarkStyle = DarkStyle.STANDARD,
    /** 背景随强调色染色的强度 0..1 */
    val tint: Float = 0f,
    /** 旧四档字号，仅作旧存档/旧主题代码的迁移来源；现行控制是 [fontScalePercent] 滑杆 */
    val fontScale: FontScale = FontScale.NORMAL,
    /** 界面字号整体缩放 90%~110%（滑杆步进 1%），叠加在系统字号之上 */
    val fontScalePercent: Int = 100,
    /** 数字等宽：播放参数/时间/码率/流量/集号不跳动 */
    val tabularNumbers: Boolean = true,
    /** null 保留各布局原有字号；手动设置后所有详情文字片名使用同一字号。 */
    val detailTitleSizeSp: Int? = null,
    val homeCategorySpacingDp: Int = 6,
    val filterItemSpacingDp: Int = 6,
    /** 分类/筛选芯片视觉高；行高 = 芯片高 + 行间距（见 [chipRowGapDp]） */
    val chipHeightDp: Int = 32,
    /** 芯片行与行之间看得见的空隙；触摸区含上下各一半，行高随之增减 */
    val chipRowGapDp: Int = 6,
    val corner: CornerStyle = CornerStyle.STANDARD,
    /** 界面切换速度默认关闭：新装/恢复默认全无动画，老存档不迁移 */
    val motion: MotionSpeed = MotionSpeed.OFF,
    val sceneMotion: SceneMotionConfig = SceneMotionConfig(),
    val haptics: Boolean = true,
    /** 按压反馈：卡片/按钮按下 0.97 + 轻微变暗，松手回弹（替代强弱不一的 ripple） */
    val pressFeedback: Boolean = true,
    /** 经典底栏选中胶囊指示器滑动（自定义导航的指示器在导航设置里单独选，不双控） */
    val navIndicatorSlide: Boolean = true,
    /** 列表滚动边缘渐隐（首页/搜索/收藏历史/设置页） */
    val listEdgeFade: Boolean = true,
    /** 弹窗/底弹层动画默认关闭，与界面切换速度、四场景一并默认关 */
    val dialogMotion: DialogMotion = DialogMotion.OFF,
    val badgeStyle: BadgeStyle = BadgeStyle.PILL,
    /** 空/错误态统一模板（圆底图标+标题+说明+主按钮）；关=只显示文字 */
    val emptyStateTemplate: Boolean = true,
    val navLabels: Boolean = true,
    val navigation: NavigationConfig = NavigationConfig(),
    val navigationPresets: List<SavedNavigationPreset> = emptyList(),
    /** 设置页等模块保留各自品牌色；关闭后统一用强调色 */
    val brandColors: Boolean = true,
    /** 最近用过的自定义颜色，新的在前 */
    val customColors: List<Int> = emptyList(),
) {
    companion object {
        val FONT_SCALE_PERCENT_RANGE = 90..110
        val DETAIL_TITLE_SIZE_RANGE = 12..36
        val ITEM_SPACING_RANGE = 0..32
        val CHIP_HEIGHT_RANGE = 26..40
        val CHIP_ROW_GAP_RANGE = 0..16
    }
}

/** 现行字号倍率：只认百分比滑杆，旧四档不再参与计算（避免双控同一效果） */
val ThemeConfig.fontFactor: Float get() = fontScalePercent / 100f

/** 主题设置，JSON 存 Prefs；首次启动从旧的 darkTheme 开关迁移 */
object ThemeState {

    private const val KEY = "themeConfig"
    private const val LEGACY_DARK_KEY = "darkTheme"
    /** 默认强调色从琥珀换成钴蓝后的一次性迁移标记 */
    private const val ACCENT_MIGRATION_KEY = "themeAccentMigratedCobalt"
    private const val CHIP_SPACING_MIGRATION_KEY = "themeChipSpacingMigrated6"
    private const val CHIP_SPACING_4_MIGRATION_KEY = "themeChipSpacingMigrated4"
    private const val CHIP_SPACING_6_MIGRATION_KEY = "themeChipSpacingMigrated6b"
    const val MAX_CUSTOM_COLORS = 8

    private val _config = MutableStateFlow(load())
    val config: StateFlow<ThemeConfig> = _config.asStateFlow()
    private var persistedCode: String = ThemeCodec.encode(_config.value)

    /**
     * Activity 创建时写进资源配置的字体倍率（MainActivity.attachBaseContext）。
     * 弹窗/底部面板是独立窗口，密度取自资源配置，所以它们的字号在下次启动后才跟上。
     */
    @Volatile
    var appliedFontFactor: Float = 1f

    fun update(transform: (ThemeConfig) -> ThemeConfig) {
        _config.value = normalizeTheme(transform(_config.value))
        persistCurrent()
    }

    fun updateNavigation(transform: (NavigationConfig) -> NavigationConfig) =
        update { it.copy(navigation = transform(it.navigation)) }

    /** Slider frames are visible immediately; commit once when the interaction finishes. */
    fun previewNavigation(config: NavigationConfig) {
        _config.value = _config.value.copy(navigation = normalizeNavigation(config))
    }

    fun persistNavigation() = persistCurrent()

    fun resetNavigation() = update { it.copy(navigation = legacyNavigationConfig(it.navLabels)) }

    fun saveNavigationPreset(name: String): Boolean {
        val current = _config.value
        val presets = savedNavigationPresets(current.navigationPresets, name, current.navigation,
            java.util.UUID.randomUUID().toString()) ?: return false
        update { it.copy(navigationPresets = presets) }
        return true
    }

    fun deleteNavigationPreset(id: String) = update { theme ->
        theme.copy(navigationPresets = theme.navigationPresets.filterNot { it.id == id })
    }

    fun exportNavigationCode(context: Context): String =
        NavigationCodec.encode(NavigationIconEmbed.inline(context, _config.value.navigation))

    fun importNavigationCode(context: Context, code: String): Boolean {
        val navigation = NavigationCodec.decode(code) ?: return false
        update { it.copy(navigation = NavigationIconEmbed.materialize(context, navigation)) }
        return true
    }

    private fun persistCurrent() {
        val encoded = ThemeCodec.encode(_config.value)
        if (encoded != persistedCode && Prefs.put(KEY, encoded)) persistedCode = encoded
    }

    /** 选定强调色；[remember] 为 true 时记入最近自定义颜色 */
    fun setAccent(argb: Int, remember: Boolean = false) = update {
        it.copy(
            accent = argb,
            dynamicColor = false,
            customColors = if (remember) {
                (listOf(argb) + it.customColors).distinct().take(MAX_CUSTOM_COLORS)
            } else it.customColors,
        )
    }

    fun reset() = update { ThemeConfig(customColors = it.customColors, navigationPresets = it.navigationPresets, navigation = it.navigation) }

    fun exportCode(context: Context): String = ThemeCodec.encode(NavigationIconEmbed.inlineTheme(context, _config.value))

    /** 导入主题代码，格式不对返回 false；保留并合并本机的最近颜色和导航预设。 */
    fun importCode(context: Context, code: String): Boolean {
        val parsed = ThemeCodec.decode(code) ?: return false
        update { mergeImportedTheme(it, NavigationIconEmbed.materializeTheme(context, parsed)) }
        return true
    }

    private fun load(): ThemeConfig {
        Prefs.get<String>(KEY, null)?.let { saved ->
            ThemeCodec.decode(saved)?.let { return migrateChipSpacing6Once(migrateChipSpacing4Once(migrateChipSpacingOnce(migrateAccentOnce(it)))) }
        }
        // 新装用户直接用新默认值，标记为已迁移，以后手动改回旧值不会被改掉
        Prefs.put(ACCENT_MIGRATION_KEY, true)
        Prefs.put(CHIP_SPACING_MIGRATION_KEY, true)
        Prefs.put(CHIP_SPACING_4_MIGRATION_KEY, true)
        Prefs.put(CHIP_SPACING_6_MIGRATION_KEY, true)
        val legacyDark = Prefs.get<Boolean>(LEGACY_DARK_KEY, false) ?: false
        return ThemeConfig(mode = if (legacyDark) ThemeMode.DARK else ThemeMode.LIGHT)
    }

    /**
     * 老用户升级：分类/筛选项间距旧默认 8dp 只自动收紧到 6dp 一次（再由
     * [migrateChipSpacing4Once]、[migrateChipSpacing6Once] 接力到现行默认 6dp）；自己改过的值
     * （不等于 8）不动，之后再手动设回 8 也照常保留。
     */
    private fun migrateChipSpacingOnce(config: ThemeConfig): ThemeConfig {
        if (Prefs.get<Boolean>(CHIP_SPACING_MIGRATION_KEY, false) == true) return config
        val migrated = migrateLegacyDefaultChipSpacing(config)
        if (migrated != config) Prefs.put(KEY, ThemeCodec.encode(migrated))
        Prefs.put(CHIP_SPACING_MIGRATION_KEY, true)
        return migrated
    }

    /**
     * 老用户升级：间距旧默认 6dp 只自动收紧到 4dp 一次（再由下一段迁移放宽回 6dp）；
     * 自己改过的值（不等于 6）不动，之后再手动设回 6 也照常保留。
     */
    private fun migrateChipSpacing4Once(config: ThemeConfig): ThemeConfig {
        if (Prefs.get<Boolean>(CHIP_SPACING_4_MIGRATION_KEY, false) == true) return config
        val migrated = migrateChipSpacingDefault6To4(config)
        if (migrated != config) Prefs.put(KEY, ThemeCodec.encode(migrated))
        Prefs.put(CHIP_SPACING_4_MIGRATION_KEY, true)
        return migrated
    }

    /**
     * 芯片放大一轮：列间距上一版默认 4dp 只自动放宽到现行默认 6dp 一次；
     * 自己改过的值（不等于 4）不动，之后再手动设回 4 也照常保留。
     */
    private fun migrateChipSpacing6Once(config: ThemeConfig): ThemeConfig {
        if (Prefs.get<Boolean>(CHIP_SPACING_6_MIGRATION_KEY, false) == true) return config
        val migrated = migrateChipSpacingDefault4To6(config)
        if (migrated != config) Prefs.put(KEY, ThemeCodec.encode(migrated))
        Prefs.put(CHIP_SPACING_6_MIGRATION_KEY, true)
        return migrated
    }

    /** 老用户升级：旧默认琥珀只自动换成钴蓝一次，之后用户自己再选琥珀照常保留 */
    private fun migrateAccentOnce(config: ThemeConfig): ThemeConfig {
        if (Prefs.get<Boolean>(ACCENT_MIGRATION_KEY, false) == true) return config
        val migrated = migrateLegacyDefaultAccent(config)
        if (migrated != config) Prefs.put(KEY, ThemeCodec.encode(migrated))
        Prefs.put(ACCENT_MIGRATION_KEY, true)
        return migrated
    }
}

/** 历届默认强调色：琥珀（正式版）与星曜蓝（仅测试包），升级时换成当前默认的钴蓝 */
internal val LEGACY_DEFAULT_ACCENTS = setOf(AccentPresets.Amber.argb, 0xFF4B4ACF.toInt())

internal fun migrateLegacyDefaultAccent(config: ThemeConfig): ThemeConfig =
    if (config.accent in LEGACY_DEFAULT_ACCENTS) config.copy(accent = AccentPresets.Default.argb) else config

/** 间距旧默认 8dp → 6dp；非 8 的值视为用户自己设的，原样保留 */
internal fun migrateLegacyDefaultChipSpacing(config: ThemeConfig): ThemeConfig = config.copy(
    homeCategorySpacingDp = if (config.homeCategorySpacingDp == 8) 6 else config.homeCategorySpacingDp,
    filterItemSpacingDp = if (config.filterItemSpacingDp == 8) 6 else config.filterItemSpacingDp,
)

/** 间距上一版默认 6dp → 现行默认 4dp；非 6 的值视为用户自己设的，原样保留 */
internal fun migrateChipSpacingDefault6To4(config: ThemeConfig): ThemeConfig = config.copy(
    homeCategorySpacingDp = if (config.homeCategorySpacingDp == 6) 4 else config.homeCategorySpacingDp,
    filterItemSpacingDp = if (config.filterItemSpacingDp == 6) 4 else config.filterItemSpacingDp,
)

/** 列间距上一版默认 4dp → 现行默认 6dp；非 4 的值视为用户自己设的，原样保留 */
internal fun migrateChipSpacingDefault4To6(config: ThemeConfig): ThemeConfig = config.copy(
    homeCategorySpacingDp = if (config.homeCategorySpacingDp == 4) 6 else config.homeCategorySpacingDp,
    filterItemSpacingDp = if (config.filterItemSpacingDp == 4) 6 else config.filterItemSpacingDp,
)

/** Existing presets win ID/name conflicts; incoming presets fill remaining slots in their saved order. */
internal fun mergeImportedTheme(current: ThemeConfig, imported: ThemeConfig): ThemeConfig = imported.copy(
    customColors = (imported.customColors + current.customColors).distinct().take(ThemeState.MAX_CUSTOM_COLORS),
    navigationPresets = normalizeNavigationPresets(current.navigationPresets + imported.navigationPresets),
)

internal fun normalizeTheme(config: ThemeConfig): ThemeConfig = config.copy(
    tint = config.tint.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
    fontScalePercent = config.fontScalePercent.coerceIn(ThemeConfig.FONT_SCALE_PERCENT_RANGE),
    detailTitleSizeSp = config.detailTitleSizeSp?.coerceIn(ThemeConfig.DETAIL_TITLE_SIZE_RANGE),
    homeCategorySpacingDp = config.homeCategorySpacingDp.coerceIn(ThemeConfig.ITEM_SPACING_RANGE),
    filterItemSpacingDp = config.filterItemSpacingDp.coerceIn(ThemeConfig.ITEM_SPACING_RANGE),
    chipHeightDp = config.chipHeightDp.coerceIn(ThemeConfig.CHIP_HEIGHT_RANGE),
    chipRowGapDp = config.chipRowGapDp.coerceIn(ThemeConfig.CHIP_ROW_GAP_RANGE),
    navigation = normalizeNavigation(config.navigation),
    navigationPresets = normalizeNavigationPresets(config.navigationPresets),
    customColors = config.customColors.distinct().take(ThemeState.MAX_CUSTOM_COLORS),
)

/**
 * 主题代码编解码。手写 JSON 而不用 Gson 反射：反射建对象不走 Kotlin 默认值，
 * 旧代码/手改代码里缺的字段会变成 null；这里缺什么就回落默认值。
 */
internal object ThemeCodec {

    fun encode(config: ThemeConfig): String = JsonObject().apply {
        val c = normalizeTheme(config)
        addProperty("v", 2)
        addProperty("mode", c.mode.name)
        addProperty("accent", c.accent.toHexColor())
        addProperty("dynamicColor", c.dynamicColor)
        addProperty("darkStyle", c.darkStyle.name)
        addProperty("tint", c.tint)
        addProperty("fontScale", c.fontScale.name)
        addProperty("fontScalePercent", c.fontScalePercent)
        addProperty("tabularNumbers", c.tabularNumbers)
        c.detailTitleSizeSp?.let { addProperty("detailTitleSizeSp", it) }
        addProperty("homeCategorySpacingDp", c.homeCategorySpacingDp)
        addProperty("filterItemSpacingDp", c.filterItemSpacingDp)
        addProperty("chipHeightDp", c.chipHeightDp)
        addProperty("chipRowGapDp", c.chipRowGapDp)
        addProperty("corner", c.corner.name)
        addProperty("motion", c.motion.name)
        add("sceneMotion", JsonObject().apply {
            addProperty("secondary", c.sceneMotion.secondary.name)
            addProperty("detail", c.sceneMotion.detail.name)
            addProperty("bottomNav", c.sceneMotion.bottomNav.name)
            addProperty("settings", c.sceneMotion.settings.name)
        })
        addProperty("haptics", c.haptics)
        addProperty("pressFeedback", c.pressFeedback)
        addProperty("navIndicatorSlide", c.navIndicatorSlide)
        addProperty("listEdgeFade", c.listEdgeFade)
        addProperty("dialogMotion", c.dialogMotion.name)
        addProperty("badgeStyle", c.badgeStyle.name)
        addProperty("emptyStateTemplate", c.emptyStateTemplate)
        addProperty("navLabels", c.navLabels)
        add("navigation", NavigationCodec.encodeObject(c.navigation))
        add("navigationPresets", NavigationCodec.encodePresets(c.navigationPresets))
        addProperty("brandColors", c.brandColors)
        add("customColors", JsonArray().apply { c.customColors.forEach { add(it.toHexColor()) } })
    }.toString()

    /** 必须是带 accent 的 JSON 对象，否则视为无效（防止误粘贴任意文本） */
    fun decode(text: String): ThemeConfig? = runCatching {
        if (text.length > 524_288) return null
        val o = JsonParser.parseString(text.trim()).asJsonObject
        val accent = o.string("accent")?.let(::parseHexColor) ?: return null
        val d = ThemeConfig()
        // 旧主题代码里的 uiStyle 字段直接忽略：界面只剩经典一套，其余设置照常恢复
        val navLabels = o.bool("navLabels", d.navLabels)
        val legacyNavigation = legacyNavigationConfig(navLabels)
        normalizeTheme(ThemeConfig(
            mode = o.enumOf("mode", d.mode),
            accent = accent,
            dynamicColor = o.bool("dynamicColor", d.dynamicColor),
            darkStyle = o.enumOf("darkStyle", d.darkStyle),
            tint = (o.string("tint")?.toFloatOrNull() ?: d.tint).coerceIn(0f, 1f),
            fontScale = o.enumOf("fontScale", d.fontScale),
            // 新字段缺失（旧存档/旧主题代码）时从旧四档迁移：小90/标准100/大110/特大120 收进 90~110
            fontScalePercent = (o.string("fontScalePercent")?.toIntOrNull()
                ?: (o.enumOf("fontScale", d.fontScale).factor * 100).toInt())
                .coerceIn(ThemeConfig.FONT_SCALE_PERCENT_RANGE),
            tabularNumbers = o.bool("tabularNumbers", d.tabularNumbers),
            detailTitleSizeSp = o.string("detailTitleSizeSp")?.toIntOrNull()
                ?.coerceIn(ThemeConfig.DETAIL_TITLE_SIZE_RANGE),
            homeCategorySpacingDp = (o.string("homeCategorySpacingDp")?.toIntOrNull() ?: d.homeCategorySpacingDp)
                .coerceIn(ThemeConfig.ITEM_SPACING_RANGE),
            filterItemSpacingDp = (o.string("filterItemSpacingDp")?.toIntOrNull() ?: d.filterItemSpacingDp)
                .coerceIn(ThemeConfig.ITEM_SPACING_RANGE),
            chipHeightDp = (o.string("chipHeightDp")?.toIntOrNull() ?: d.chipHeightDp)
                .coerceIn(ThemeConfig.CHIP_HEIGHT_RANGE),
            chipRowGapDp = (o.string("chipRowGapDp")?.toIntOrNull() ?: d.chipRowGapDp)
                .coerceIn(ThemeConfig.CHIP_ROW_GAP_RANGE),
            corner = o.enumOf("corner", d.corner),
            motion = o.enumOf("motion", d.motion),
            sceneMotion = o.get("sceneMotion")?.takeIf { it.isJsonObject }?.asJsonObject?.let { s ->
                SceneMotionConfig(
                    secondary = s.enumOf("secondary", d.sceneMotion.secondary),
                    detail = s.enumOf("detail", d.sceneMotion.detail),
                    bottomNav = s.enumOf("bottomNav", d.sceneMotion.bottomNav),
                    settings = s.enumOf("settings", d.sceneMotion.settings),
                )
            } ?: d.sceneMotion,
            haptics = o.bool("haptics", d.haptics),
            pressFeedback = o.bool("pressFeedback", d.pressFeedback),
            navIndicatorSlide = o.bool("navIndicatorSlide", d.navIndicatorSlide),
            listEdgeFade = o.bool("listEdgeFade", d.listEdgeFade),
            dialogMotion = o.enumOf("dialogMotion", d.dialogMotion),
            badgeStyle = o.enumOf("badgeStyle", d.badgeStyle),
            emptyStateTemplate = o.bool("emptyStateTemplate", d.emptyStateTemplate),
            navLabels = navLabels,
            navigation = o.get("navigation")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.let { NavigationCodec.decodeObject(it, legacyNavigation) } ?: legacyNavigation,
            navigationPresets = NavigationCodec.decodePresets(o.get("navigationPresets")),
            brandColors = o.bool("brandColors", d.brandColors),
            customColors = o.get("customColors")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.mapNotNull { e -> e.takeIf { it.isJsonPrimitive }?.asString?.let(::parseHexColor) }
                ?.distinct()?.take(ThemeState.MAX_CUSTOM_COLORS)
                .orEmpty(),
        ))
    }.getOrNull()

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString

    private fun JsonObject.bool(key: String, fallback: Boolean): Boolean =
        when (string(key)?.lowercase()) {
            "true" -> true
            "false" -> false
            else -> fallback
        }

    private inline fun <reified E : Enum<E>> JsonObject.enumOf(key: String, fallback: E): E {
        val name = string(key) ?: return fallback
        return enumValues<E>().firstOrNull { it.name.equals(name, ignoreCase = true) } ?: fallback
    }
}

/** "#RRGGBB" / "RRGGBB" / "#AARRGGBB" → 不透明 ARGB；格式不对返回 null */
fun parseHexColor(text: String): Int? {
    val hex = text.trim().removePrefix("#")
    if (hex.length != 6 && hex.length != 8) return null
    val value = hex.toLongOrNull(16) ?: return null
    return value.toInt() or 0xFF000000.toInt()
}

fun Int.toHexColor(): String = "#%06X".format(this and 0xFFFFFF)
