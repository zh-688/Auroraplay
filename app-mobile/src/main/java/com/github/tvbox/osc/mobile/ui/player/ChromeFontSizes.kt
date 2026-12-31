package com.github.tvbox.osc.mobile.ui.player

/**
 * 播放界面按钮字号的纯逻辑：一个统一字号 + 每按钮单独覆盖。
 * 没单独设过的按钮跟随统一字号；单独设过只影响该按钮，
 * 清除覆盖即回到统一字号。只做数值/串行换算，不碰 Prefs/Compose，
 * [PlaybackPrefs] 负责读写与状态。
 *
 * 默认 13sp 与加字号设置前的固定文字按钮字号一致，升级当下外观不变。
 * 范围 9~20：再大文字会顶满 40/44dp 按钮行高、挤占相邻按钮。
 */
internal object ChromeFontSizes {

    const val MIN_SP = 9
    const val MAX_SP = 20
    const val DEFAULT_SP = 13

    fun clamp(sizeSp: Int): Int = sizeSp.coerceIn(MIN_SP, MAX_SP)

    // 标题字号单独一档，不跟按钮统一字号走：全屏标题默认 16sp，
    // 详情小窗标题按 14.5/16 等比（改前两处固定值之比），升级外观不变。
    // 范围 12~24：再大标题行会顶满顶栏、挤压右侧选项。
    const val TITLE_MIN_SP = 12
    const val TITLE_MAX_SP = 24
    const val TITLE_DEFAULT_SP = 16

    fun clampTitle(sizeSp: Int): Int = sizeSp.coerceIn(TITLE_MIN_SP, TITLE_MAX_SP)

    /** 详情小窗标题字号：全屏标题字号按改前 14.5/16 等比 */
    fun detailTitleSp(titleSp: Int): Float = clampTitle(titleSp) * 14.5f / TITLE_DEFAULT_SP

    /** 标题行高：字号的 1.25 倍（改前 16sp/20sp、14.5sp/18sp 同比） */
    fun titleLineHeightSp(fontSp: Float): Float = fontSp * 1.25f

    /** 某按钮实际字号：有单独覆盖用覆盖，没有跟随统一字号 */
    fun effective(unifiedSp: Int, overrideSp: Int?): Int =
        clamp(overrideSp ?: unifiedSp)

    /** 解析覆盖表 "url=16,speed=11"；坏条目/未知键由调用方过滤，这里只认 key=整数 */
    fun parse(raw: String): Map<String, Int> =
        raw.split(",").mapNotNull { entry ->
            val parts = entry.split("=")
            if (parts.size != 2) return@mapNotNull null
            val key = parts[0].trim()
            val size = parts[1].trim().toIntOrNull() ?: return@mapNotNull null
            if (key.isBlank()) null else key to clamp(size)
        }.toMap()

    /** 覆盖表落盘串；单独设过就一直算数，哪怕当下与统一字号相同，改统一时它不跟 */
    fun serialize(overrides: Map<String, Int>): String =
        overrides.entries
            .sortedBy { it.key }
            .joinToString(",") { "${it.key}=${clamp(it.value)}" }
}
