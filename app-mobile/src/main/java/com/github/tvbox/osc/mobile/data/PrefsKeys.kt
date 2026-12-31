package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.util.PrefsConfig

/**
 * Prefs 里的动态拼键与数据键（app-mobile 层）：按站源/剧集/字幕源分开记的
 * 记录与选择，不是固定设置项，不进设置注册表（[com.github.tvbox.osc.util.Settings]），
 * 恢复默认永不删。固定设置项一律去注册表登记，不要往这里加。
 *
 * 键名字符串与历史版本逐字一致，绝不能改名——改名等于记录丢失
 * （备份 v2 按数据键清单导出，恢复后也按旧键名读；新增数据键记得同步清单）。
 */
object PrefsKeys {

    /** 在线字幕按集选择记录（JSON：集键 → 已添加条目/当前条/模式），同集再播自动恢复。 */
    const val ONLINE_SUBTITLE_CHOICE = "mobile_online_subtitle_choice"

    /** 在线字幕源开关，按字幕源 key 分开记。 */
    fun subtitleSource(key: String): String = "subtitle_source_$key"

    /** 跳过片头秒数，按剧集/单集 key 分开记。 */
    fun skipIntro(key: String): String = "mobile_skip_intro_$key"

    /** 跳过片尾秒数，按剧集/单集 key 分开记。 */
    fun skipOutro(key: String): String = "mobile_skip_outro_$key"

    /** 首页列表展示样式，按站源 key 分开记。 */
    fun displayStyle(sourceKey: String): String = "t4ProDisplayStyle_$sourceKey"

    /** 首页分类筛选显隐，按站源 key 分开记。 */
    fun showFilters(sourceKey: String): String = "t4ProShowFilters_$sourceKey"

    /** 每个接口地址记住的首页站源；拼键只在 core 的 [PrefsConfig.apiHome] 定义。 */
    fun apiHome(md5: String): String = PrefsConfig.apiHome(md5)
}
