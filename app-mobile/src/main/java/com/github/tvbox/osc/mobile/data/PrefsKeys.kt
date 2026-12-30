package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.util.PrefsConfig

/**
 * app-mobile 层 Prefs 存储键的单一定义处。
 *
 * 键名字符串与历史版本逐字一致，绝不能改名——改名等于用户设置丢失
 * （备份是整 Prefs 偏好文件导出，恢复后也按旧键名读）。
 * core 层的键在 [PrefsConfig]；与 core 共用的 api_home_ 前缀只在
 * [PrefsConfig.apiHome] 定义一份，这里转发，避免两处拼键漂移。
 * 已有本地常量体系（PlaybackPrefs、WallpaperStore 等）
 * 不搬进来，只收跨文件重复与裸字符串键。
 */
object PrefsKeys {
    // 缓存（CachePrefs 的 KEY_* 指向这里；MobileApp 启动时也读同一份）
    const val CACHE_IMAGE_MB = "kp_cache_image_mb"
    const val CACHE_VIDEO_MB = "kp_cache_video_mb"
    const val CACHE_VIDEO_DISK = "kp_cache_video_disk"

    // 搜索视图模式与并排样式（SearchViewModel、SearchScreen 共用）
    const val SEARCH_VIEW_MODE = "mobile_search_view_mode"
    const val SEARCH_SIDE_BY_SIDE = "mobile_search_side_by_side"

    // 详情选集网格与显示模式（旧键名，勿改；DetailViewModel 与测试共用）
    const val DETAIL_EPISODE_GRID = "detailEpisodeGrid"
    const val DETAIL_EPISODE_DISPLAY_MODE = "detailEpisodeDisplayMode"

    // 播放行为（PlaybackPrefs 的 KEY_* 指向这里，测试同读，避免裸键漂移）
    const val AUTO_NEXT = "mobile_auto_next"
    const val RESUME_PROGRESS = "mobile_resume_progress"
    const val AUTO_FULLSCREEN = "mobile_auto_fullscreen"
    const val GESTURE_LEVEL = "mobile_gesture_level"

    // 站源弹窗（SitePickerDialog 的网格/标签记忆）
    const val SOURCE_DIALOG_GRID_MODE = "sourceDialogGridMode"
    const val SOURCE_DIALOG_SELECTED_TAG = "sourceDialogSelectedTag"

    // 底部导航上次页签
    const val NAVIGATION_LAST_TAB = "navigationLastTab"

    // 资料库首页开关（LibrarySettingScreen）
    const val LIBRARY_HERO = "library_hero"
    const val LIBRARY_HERO_AUTO = "library_hero_auto"
    const val LIBRARY_SHELF = "library_shelf"
    const val LIBRARY_STATS = "library_stats"
    const val LIBRARY_AMBIENT = "library_ambient"
    const val LIBRARY_LANDSCAPE_POSTER = "library_landscape_poster"
    const val LIBRARY_POSTER_RATIO = "library_poster_ratio"

    // 字幕样式（PlayerSession）
    const val SUB_POS = "mobile_sub_pos"
    const val SUB_OFFSET_PERCENT = "mobile_sub_offset_percent"
    const val SUB_TEXT_SIZE = "mobile_sub_text_size"
    const val SUB_COLOR = "mobile_sub_color"
    const val SUB_STROKE = "mobile_sub_stroke"
    const val SUB_DELAY = "mobile_sub_delay"
    const val SUB_SECONDARY_DELAY = "mobile_sub_secondary_delay"

    // 后台播放（PlaybackPrefs 的 KEY_BG_PLAY 指向这里，PlayerSession 同读）
    const val BG_PLAY = "mobile_bg_play"

    // 播放参数 OSD（PlayerSession 与 PlaybackParamsSettingScreen 共用字号键）
    const val OSD_TIME = "mobile_osd_time"
    const val OSD_SPEED = "mobile_osd_speed"
    const val OSD_PROGRESS = "mobile_osd_progress"
    const val OSD_TITLE = "mobile_osd_title"
    const val OSD_FONT = "mobile_osd_font"
    const val BOTTOM_PROGRESS = "mobile_btm_progress"

    // 集号匹配总开关（EpisodeNumber 读、集号规则页写；关=整套集号识别停用）
    const val EPISODE_MATCH = "mobile_episode_match"

    // 字幕内容页自动定位当前句开关（SubtitleContentList 读写）
    const val SUB_CONTENT_AUTO_LOCATE = "mobile_sub_content_auto_locate"

    // 首页右上角按钮顺序/隐藏（HomeTopBarPrefs 读写，逗号分隔的 HomeTopAction.key）
    const val HOME_TOP_BAR_ORDER = "mobile_home_top_bar_order"
    const val HOME_TOP_BAR_HIDDEN = "mobile_home_top_bar_hidden"

    // 弹窗玻璃背景明暗度 0–1（DialogGlassPrefs 读写，默认 0.82）
    const val DIALOG_GLASS_ALPHA = "mobile_dialog_glass_alpha"

    // 界面透明度倍率 0–2（UiAlphaPrefs 读写，默认 1 = 原数值）：玻璃卡片 / 底部导航 / 历史收藏按钮
    const val UI_CARD_ALPHA = "mobile_ui_card_alpha"
    const val UI_NAV_ALPHA = "mobile_ui_nav_alpha"
    const val UI_BUTTON_ALPHA = "mobile_ui_button_alpha"

    // 播放模式 / 弹幕偏移 / 壳子弹幕地址
    const val PLAY_REPEAT = "mobile_play_repeat"
    const val DANMAKU_OFFSET = "mobile_danmaku_offset"
    const val DANMAKU_URL = "t4_danmaku_url"

    /** 在线字幕源开关，按字幕源 key 分开记。 */
    fun subtitleSource(key: String): String = "subtitle_source_$key"

    /** 在线字幕按集选择记录（JSON：集键 → 已添加条目/当前条/模式），同集再播自动恢复。 */
    const val ONLINE_SUBTITLE_CHOICE = "mobile_online_subtitle_choice"

    /** 跳过片头秒数，按剧集/单集 key 分开记。 */
    fun skipIntro(key: String): String = "mobile_skip_intro_$key"

    /** 跳过片尾秒数，按剧集/单集 key 分开记。 */
    fun skipOutro(key: String): String = "mobile_skip_outro_$key"

    /** 首页列表展示样式，按站源 key 分开记。 */
    fun displayStyle(sourceKey: String): String = "t4ProDisplayStyle_$sourceKey"

    /** 每个接口地址记住的首页站源；拼键只在 core 的 [PrefsConfig.apiHome] 定义。 */
    fun apiHome(md5: String): String = PrefsConfig.apiHome(md5)
}
