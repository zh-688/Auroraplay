package com.github.tvbox.osc.mobile.ui.player

/**
 * 全屏播放边距的纯逻辑（第 4 批）：上下中心距离拆上/下、播放参数独立上边距后，
 * 旧单值「上下中心距离」如何播种新值。只做数值换算，不碰 Prefs/Compose，
 * [PlaybackPrefs] 负责读写与状态，备份恢复的旧键判定在 BackupRules。
 *
 * 几何基准（与拆分前逐项一致）：旧排版选项文字中心距边约 23dp；
 * 播放参数上角锚点 = 旧中心距离 + 34（中心 20 时 54，中心 23 时旧锚点 57）。
 */
internal object ChromeMargins {

    const val CENTER_MIN_DP = 12
    const val CENTER_MAX_DP = 36
    const val CENTER_DEFAULT_DP = 20

    const val PARAMS_TOP_MIN_DP = 40
    const val PARAMS_TOP_MAX_DP = 88
    const val PARAMS_TOP_DEFAULT_DP = 54

    const val TITLE_TOP_MIN_DP = 0
    const val TITLE_TOP_MAX_DP = 40
    const val TITLE_TOP_DEFAULT_DP = 10

    /** 旧中心距离 → 上/下中心距离：两边同值播种，拆分当下几何不变。 */
    fun seedCenterDp(legacyCenterDp: Int): Int =
        legacyCenterDp.coerceIn(CENTER_MIN_DP, CENTER_MAX_DP)

    /** 旧中心距离 → 播放参数上边距：旧锚点 = 旧中心 + 34，播种后参数位置不变。 */
    fun seedParamsTopMarginDp(legacyCenterDp: Int): Int =
        (seedCenterDp(legacyCenterDp) + 34).coerceIn(PARAMS_TOP_MIN_DP, PARAMS_TOP_MAX_DP)

    /** 当前上中心距离 → 标题上边距：旧排版标题顶约在上中心上方 10dp，播种后位置不变。 */
    fun seedTitleTopMarginDp(topCenterDp: Int): Int =
        (seedCenterDp(topCenterDp) - 10).coerceIn(TITLE_TOP_MIN_DP, TITLE_TOP_MAX_DP)

    /** 标题相对顶栏整行的补偿位移：上中心变化时反向抵消，标题只认自己的上边距。 */
    fun titleTopOffsetDp(titleTopMarginDp: Int, topCenterDp: Int): Int =
        titleTopMarginDp.coerceIn(TITLE_TOP_MIN_DP, TITLE_TOP_MAX_DP) -
            seedTitleTopMarginDp(topCenterDp)
}
