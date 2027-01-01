package com.github.tvbox.osc.mobile.data.backup

import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonPrimitive
import java.io.IOException

/**
 * 备份的纯逻辑合同（第 1 批关键合同测试抽取）：设置值类型编解码、数据键清单、
 * 分类归属、旧备份分类推断、恢复时保留键判定。不碰 Android/文件/数据库，
 * [LocalBackupManager] 只做 IO 与整轮替换，判定全部委托到这里，行为与抽取前一致。
 */
internal object BackupRules {

    enum class Kind { BOOL, INT, LONG, FLOAT, STRING, LIST }

    // 注册表里存的是 Java 装箱类型（Boolean.class 等）；Kotlin 的 Boolean::class.java
    // 是基本类型 boolean.class，拿来比永远对不上，开关/小数/长整数会被误判成字符串丢掉。
    fun kindOf(setting: Setting<*>): Kind = when (setting.type) {
        java.lang.Boolean::class.java -> Kind.BOOL; Integer::class.java -> Kind.INT
        java.lang.Long::class.java -> Kind.LONG; java.lang.Float::class.java -> Kind.FLOAT
        List::class.java -> Kind.LIST; else -> Kind.STRING
    }

    fun toJson(kind: Kind, raw: Any): JsonElement? = when (kind) {
        Kind.BOOL -> (raw as? Boolean)?.let(::JsonPrimitive)
        Kind.INT -> (raw as? Number)?.let { JsonPrimitive(it.toInt()) }
        Kind.LONG -> (raw as? Number)?.let { JsonPrimitive(it.toLong()) }
        Kind.FLOAT -> (raw as? Number)?.takeIf { it.toFloat().isFinite() }?.let { JsonPrimitive(it.toFloat()) }
        Kind.STRING -> (raw as? String)?.let(::JsonPrimitive)
        Kind.LIST -> Prefs.decodeListValue(raw)?.let { list -> JsonArray().apply { list.forEach { add(it) } } }
    }

    /** JSON -> 可直接写进 SharedPreferences 的值；类型不符明确拒绝。 */
    fun fromJson(kind: Kind, json: JsonElement, key: String): Any {
        val bad = IOException("备份中的设置或数据「$key」格式错误")
        val primitive = json.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
        return when (kind) {
            Kind.BOOL -> if (primitive?.isBoolean == true) primitive.asBoolean else throw bad
            Kind.INT -> primitive?.takeIf { it.isNumber }?.asString?.toIntOrNull() ?: throw bad
            Kind.LONG -> primitive?.takeIf { it.isNumber }?.asString?.toLongOrNull() ?: throw bad
            Kind.FLOAT -> primitive?.takeIf { it.isNumber }?.asFloat?.takeIf { it.isFinite() } ?: throw bad
            Kind.STRING -> if (primitive?.isString == true) primitive.asString else throw bad
            Kind.LIST -> {
                if (!json.isJsonArray || json.asJsonArray.size() > 100_000) throw bad
                Prefs.encodeListValue(json.asJsonArray.map {
                    if (!it.isJsonPrimitive || !it.asJsonPrimitive.isString) throw bad
                    it.asString
                })
            }
        }
    }

    /**
     * 恢复时保留当前值的键：没勾选分类的全部键（整类不动，含播种键）、STATE/迁移标记/
     * 壁纸库设备 ID、本版本不认识的未知键（未来版本新增的键不该被旧备份抹掉），以及
     * 已勾选分类里旧备份没覆盖到的普通设置——新备份逐键显式写全，缺席只可能是旧备份
     * 没写，保留当前值而不是冲回默认（历史与收藏开关全开就是这么来的）。已勾选分类里
     * 默认 null 的播种键与字幕上移缺席是故意语义，照常清掉走旧键播种；旧备份的边距
     * 新键（上/下中心、参数上边距）缺席同理清掉、按旧中心距离播种；已勾选分类的数据键
     * 缺席照常清掉（整类替换）。站源临时缓存键（cache_ 与 kp_cache_ 前缀）只在恢复接口与
     * 站源时清掉，没勾那一类就不动它们。
     */
    fun preservedPrefs(
        current: Map<String, Any>, backupKeys: Set<String>, selected: Set<BackupCategory>,
    ): Map<String, Any> {
        val registry = Settings.byKey()
        val seedingKeys = Settings.all().filter { it.defaultValue == null }.mapTo(HashSet()) { it.key }
        seedingKeys += "mobile_sub_offset_percent"
        // 边距拆分：旧备份只有旧单值中心距离、没有上/下中心与参数上边距时，
        // 新键不保留当前值，清掉后进程重启由 PlaybackPrefs 按旧值播种（几何与旧备份一致）；
        // 标题上边距同理：旧备份只有中心距离（旧单值或上中心）、没有标题上边距时清掉播种。
        // 新备份各键齐全照常写入，不受影响。
        if ("mobile_chrome_center_dp" in backupKeys) {
            seedingKeys += listOf(
                "mobile_chrome_top_center_dp", "mobile_chrome_bottom_center_dp",
                "mobile_chrome_params_top_margin_dp",
            ).filter { it !in backupKeys }
        }
        if (("mobile_chrome_center_dp" in backupKeys ||
                "mobile_chrome_top_center_dp" in backupKeys) &&
            "mobile_chrome_title_top_margin_dp" !in backupKeys
        ) {
            seedingKeys += "mobile_chrome_title_top_margin_dp"
        }
        return current.filterKeys { key ->
            val category = keyCategory(key, registry)
            key in PRESERVE_KEYS ||
                (category != null && category !in selected) ||
                (key in registry && key !in backupKeys && key !in seedingKeys) ||
                (key !in registry && dataKind(key) == null &&
                    !(BackupCategory.SOURCES in selected &&
                        (key.startsWith("cache_") || key.startsWith("kp_cache_"))))
        }
    }

    val PRESERVE_KEYS = setOf(
        "navigationLastTab", "darkTheme", "themeAccentMigratedCobalt",
        "themeChipSpacingMigrated6", "themeChipSpacingMigrated4", "themeChipSpacingMigrated6b",
        "wallpaper_library_device_id")

    // mobile_logvar_sources 已登记进注册表（SERVICE 组），这里保留一份：
    // 旧备份把它写在 data 里，恢复旧备份靠这份清单读回；新备份 settings/data 双写同值。
    val DATA_KEYS: Map<String, Kind> =
        listOf("api_url", "api_line_source", "home_api", "parse_default", "remote_tvbox_host", "themeConfig",
            "koreplay_local_script_sources", "mobile_online_subtitle_choice", "episode_number_rules",
            "mobile_logvar_sources", "wallpaperLocalPath", "wallpaperNetworkUrl", "wallpaperCachedNetworkPath",
            "wallpaperHistory").associateWith { Kind.STRING } +
        listOf("api_history", "api_line_list", "search_history", "navIconHistory").associateWith { Kind.LIST } +
        // 主题旧开关与一次性迁移标记：不带走的话，换设备恢复后迁移会对已迁移的主题再跑一遍
        // （手动选回的旧强调色/间距会被改掉）；旧备份缺这些键时靠 PRESERVE_KEYS 保留当前值。
        listOf("darkTheme", "themeAccentMigratedCobalt", "themeChipSpacingMigrated6",
            "themeChipSpacingMigrated4", "themeChipSpacingMigrated6b").associateWith { Kind.BOOL } +
        mapOf("disclaimerAcceptedVersion" to Kind.INT)
    val DATA_PREFIXES = listOf(
        "api_home_" to Kind.STRING, "jsRuntime_" to Kind.STRING, "subtitle_source_" to Kind.BOOL,
        "mobile_skip_intro_" to Kind.INT, "mobile_skip_outro_" to Kind.INT,
        "t4ProDisplayStyle_" to Kind.STRING, "t4ProShowFilters_" to Kind.BOOL,
    )

    fun dataKind(key: String): Kind? =
        DATA_KEYS[key] ?: DATA_PREFIXES.firstOrNull { key.startsWith(it.first) }?.second

    // ---- 分类归属（每项内容只属于一类，引用它的键与文件同类，免得恢复一半断引用） ----

    /** 注册表设置：外观/壁纸/首页入口归主题壁纸与导航，其余归播放与应用设置。 */
    fun settingCategory(setting: Setting<*>): BackupCategory = when (setting.group) {
        Setting.Group.APPEARANCE, Setting.Group.WALLPAPER, Setting.Group.HOME_TOP -> BackupCategory.APPEARANCE
        else -> BackupCategory.SETTINGS
    }

    val SOURCE_DATA_KEYS = setOf(
        "api_url", "api_line_source", "home_api", "parse_default", "remote_tvbox_host",
        "koreplay_local_script_sources", "api_history", "api_line_list")
    val APPEARANCE_DATA_KEYS = setOf(
        "themeConfig", "darkTheme", "themeAccentMigratedCobalt", "themeChipSpacingMigrated6",
        "themeChipSpacingMigrated4", "themeChipSpacingMigrated6b",
        "wallpaperLocalPath", "wallpaperNetworkUrl", "wallpaperCachedNetworkPath", "wallpaperHistory",
        "navIconHistory")
    val LIBRARY_DATA_KEYS = setOf("search_history", "mobile_online_subtitle_choice")

    /** 数据键归属；不在备份清单里的键返回 null。 */
    fun dataCategory(key: String): BackupCategory? = when {
        key in SOURCE_DATA_KEYS || key.startsWith("api_home_") || key.startsWith("jsRuntime_") ->
            BackupCategory.SOURCES
        key in APPEARANCE_DATA_KEYS -> BackupCategory.APPEARANCE
        key in LIBRARY_DATA_KEYS || key.startsWith("mobile_skip_intro_") || key.startsWith("mobile_skip_outro_") ->
            BackupCategory.LIBRARY
        dataKind(key) != null -> BackupCategory.SETTINGS // 集号规则、字幕源开关、弹幕源列表等
        else -> null
    }

    /** 主偏好里任意键的分类：注册表键按组、数据键按清单，其余（未知/状态键）null。 */
    fun keyCategory(key: String, registry: Map<String, Setting<*>>): BackupCategory? {
        val setting = registry[key]
        return when {
            setting == null -> dataCategory(key)
            setting.group == Setting.Group.STATE -> null
            else -> settingCategory(setting)
        }
    }

    /** 配套文件组归属：站源文件/本地配置包/self.local 同属接口与站源，字体随设置走。 */
    fun groupCategory(group: String): BackupCategory = when (group) {
        "sources", "local_configs", "host_local" -> BackupCategory.SOURCES
        "wallpapers", "nav_icons" -> BackupCategory.APPEARANCE
        else -> BackupCategory.SETTINGS // fonts
    }

    fun assetCategory(path: String): BackupCategory = groupCategory(path.substringBefore('/'))

    /**
     * 旧 v2 备份（无分类字段）按实际内容推断可用分类：某类只要有一样内容就算包含，
     * 完全没内容就不显示。旧备份是全量捕获，所以推断出的分类恢复时仍整类替换。
     * [hasLibraryRows] = 历史/收藏/进度/观看时长/音轨记忆任一非空（调用方判定）。
     */
    fun inferCategories(
        settingKeys: Set<String>, dataKeys: Set<String>, hasLibraryRows: Boolean,
        assetPaths: Set<String>, localConfigsCaptured: Boolean,
    ): List<BackupCategory> {
        val found = linkedSetOf<BackupCategory>()
        val registry = Settings.byKey()
        for (key in settingKeys) {
            val setting = registry[key] ?: continue
            if (setting.group != Setting.Group.STATE) found += settingCategory(setting)
        }
        for (key in dataKeys) dataCategory(key)?.let { found += it }
        for (path in assetPaths) found += assetCategory(path)
        if (localConfigsCaptured) found += BackupCategory.SOURCES
        if (hasLibraryRows) found += BackupCategory.LIBRARY
        // 内容全空的旧备份也至少给设置类，恢复入口不至于无类可选（整类替换为备份的空设置）。
        if (found.isEmpty()) found += BackupCategory.SETTINGS
        return BackupCategory.entries.filter { it in found }
    }
}

/** 启动时对恢复 journal 的处置判定，见 [RestoreJournalRules.decide]。 */
internal enum class RestoreJournalDecision { NONE, DISCARD_STAGING, RERUN, QUARANTINE }

/**
 * 恢复 journal 的纯判定：恢复开始改数据前，备份载荷与 meta（类别/校验/尝试次数）
 * 先落盘，meta 最后写入作提交标记。进程中途被杀后下次启动按此判定：
 * 没有 meta 说明还没开始改数据（载荷只是暂存残留），直接丢弃；
 * meta 在但载荷缺失/校验不过/类别无效，或自动重跑已达上限，隔离 journal
 * 不再自动重试（避免每次启动都失败或重启循环），提示用户手动重新恢复；
 * 其余情况整轮重跑恢复（整类替换本身幂等，混合态会被完整盖回备份状态）。
 */
internal object RestoreJournalRules {
    const val MAX_ATTEMPTS = 3

    fun decide(
        metaPresent: Boolean, payloadPresent: Boolean, payloadIntact: Boolean,
        categoriesValid: Boolean, attempts: Int,
    ): RestoreJournalDecision = when {
        !metaPresent && !payloadPresent -> RestoreJournalDecision.NONE
        !metaPresent -> RestoreJournalDecision.DISCARD_STAGING
        !payloadPresent || !payloadIntact || !categoriesValid -> RestoreJournalDecision.QUARANTINE
        attempts >= MAX_ATTEMPTS -> RestoreJournalDecision.QUARANTINE
        else -> RestoreJournalDecision.RERUN
    }

    /** meta 里存的类别 id 列表 -> 类别集合；空或含未知 id 视为无效（null）。 */
    fun parseCategories(ids: List<String>?): Set<BackupCategory>? {
        if (ids.isNullOrEmpty()) return null
        val parsed = ids.map { id -> BackupCategory.entries.firstOrNull { it.id == id } ?: return null }
        return parsed.toSet()
    }
}

/**
 * 恢复期间的后台写入闸门状态（纯计数逻辑，线程同步由调用方单例负责）：
 * 恢复/启动重跑期间关闸，历史 checkpoint、播放进度、观看时长等后台写入
 * 一律丢弃，防止旧进度盖回刚恢复的数据；可嵌套计数（启动预关 + 恢复本体），
 * [latchClosed] 后不再打开（恢复完成等进程重启的窗口期）。
 */
internal class RestoreGateState {
    private var depth = 0
    private var latched = false

    val isClosed: Boolean get() = latched || depth > 0

    fun acquire() { depth++ }

    fun release() { if (depth > 0) depth-- }

    fun latchClosed() { latched = true }

    fun allowsBackgroundWrite(): Boolean = !isClosed
}
