package com.github.tvbox.osc.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 设置注册表：全部设置项的键名、类型、默认值、数值范围、重置组只在这里登记一份。
 *
 * 键名字符串与历史版本逐字一致，绝不能改名——改名等于用户设置丢失
 * （备份 v2 按注册表逐键导出，恢复后也按旧键名读）。
 * 新增设置项先来这里登记，再用带类型入口 {@code Settings.X.get()} /
 * {@code Settings.X.put(value)} 读写；不要在调用点再写默认值，
 * 也不要另建键名常量。恢复默认按 {@link Setting.Group} 删键生成，
 * 不再手写键清单。
 *
 * 不进注册表的 Prefs 键是数据而非设置（接口/站源/历史/搜索记录/壁纸路径/
 * 主题与导航配置块/按集记录/动态拼键等），清单与理由见 PrefsConfig 与
 * PrefsKeys 的类注释。
 */
public final class Settings {

    private Settings() {
    }


    // ---- PLAYBACK ----
    /** 0 TextureView，1 SurfaceView（默认，MobileApp 播种与播放设置一致） */
    public static final Setting<Integer> PLAY_RENDER =
            Setting.integer("play_render", 1, 0, 1, Setting.Group.PLAYBACK);
    /** MyVideoView.SCREEN_SCALE_* */
    public static final Setting<Integer> PLAY_SCALE =
            Setting.integer("play_scale", 0, 0, 5, Setting.Group.PLAYBACK);
    /** 记住的倍速 */
    public static final Setting<Float> PLAY_SPEED =
            Setting.floatNum("play_speed", 1f, Setting.Group.PLAYBACK);
    /** 0 自动 1 硬解 2 软解 */
    public static final Setting<Integer> VIDEO_DECODE =
            Setting.integer("mobile_exo_video_decode", 0, 0, 2, Setting.Group.PLAYBACK);
    /** 0 自动 1 系统解码 */
    public static final Setting<Integer> AUDIO_DECODE =
            Setting.integer("mobile_exo_audio_decode", 0, 0, 1, Setting.Group.PLAYBACK);
    /** 起播攒够毫秒 */
    public static final Setting<Integer> BUFFER_START_MS =
            Setting.integer("mobile_exo_buffer_start_ms", 1000, 500, 5000, Setting.Group.PLAYBACK);
    /** 卡顿恢复毫秒 */
    public static final Setting<Integer> BUFFER_REBUFFER_MS =
            Setting.integer("mobile_exo_buffer_rebuffer_ms", 2000, 500, 10000, Setting.Group.PLAYBACK);
    /** 向前缓冲上限毫秒 */
    public static final Setting<Integer> BUFFER_FORWARD_MS =
            Setting.integer("mobile_exo_buffer_forward_ms", 30000, 10000, 180000, Setting.Group.PLAYBACK);
    /** 已播保留毫秒 */
    public static final Setting<Integer> BUFFER_BACK_MS =
            Setting.integer("mobile_exo_buffer_back_ms", 30000, 0, 60000, Setting.Group.PLAYBACK);
    /** 向前缓冲手填上下限 */
    public static final Setting<Boolean> BUFFER_FORWARD_CUSTOM =
            Setting.bool("mobile_exo_buffer_forward_custom", false, Setting.Group.PLAYBACK);
    /** 向前缓冲下限毫秒 */
    public static final Setting<Integer> BUFFER_FORWARD_MIN_MS =
            Setting.integer("mobile_exo_buffer_forward_min_ms", 15000, 1000, 300000, Setting.Group.PLAYBACK);
    /** 向前缓冲上限毫秒（手填） */
    public static final Setting<Integer> BUFFER_FORWARD_MAX_MS =
            Setting.integer("mobile_exo_buffer_forward_max_ms", 30000, 2000, 600000, Setting.Group.PLAYBACK);
    /** 内存上限 MB，0 不限；档位集合在 PlaybackPrefs 校验 */
    public static final Setting<Integer> BUFFER_MEMORY_MB =
            Setting.integer("mobile_exo_buffer_memory_mb", 0, Setting.Group.PLAYBACK);
    /** 0 时间优先 1 内存优先 */
    public static final Setting<Integer> BUFFER_PRIORITY =
            Setting.integer("mobile_exo_buffer_priority", 0, 0, 1, Setting.Group.PLAYBACK);
    /** 自动画中画 */
    public static final Setting<Boolean> AUTO_PIP =
            Setting.bool("mobile_auto_pip", false, Setting.Group.PLAYBACK);
    /** 画中画操作按钮 */
    public static final Setting<Boolean> PIP_ACTIONS =
            Setting.bool("mobile_pip_actions", true, Setting.Group.PLAYBACK);
    /** 画中画隐藏弹幕 */
    public static final Setting<Boolean> PIP_HIDE_DANMAKU =
            Setting.bool("mobile_pip_hide_danmaku", true, Setting.Group.PLAYBACK);
    /** 后台播放 */
    public static final Setting<Boolean> BG_PLAY =
            Setting.bool("mobile_bg_play", false, Setting.Group.PLAYBACK);
    /** 音频焦点 */
    public static final Setting<Boolean> AUDIO_FOCUS =
            Setting.bool("mobile_audio_focus", true, Setting.Group.PLAYBACK);
    /** 耳机拔出暂停 */
    public static final Setting<Boolean> NOISY_PAUSE =
            Setting.bool("mobile_noisy_pause", true, Setting.Group.PLAYBACK);
    /** 进详情自动起播 */
    public static final Setting<Boolean> AUTO_PLAY =
            Setting.bool("mobile_auto_play", true, Setting.Group.PLAYBACK);
    /** 历史入口自动续播 */
    public static final Setting<Boolean> HISTORY_AUTO_PLAY =
            Setting.bool("mobile_history_auto_play", true, Setting.Group.PLAYBACK);
    /** 起播封面垫底 */
    public static final Setting<Boolean> PLAYER_BG =
            Setting.bool("mobile_player_bg", true, Setting.Group.PLAYBACK);
    /** 自动下一集 */
    public static final Setting<Boolean> AUTO_NEXT =
            Setting.bool("mobile_auto_next", true, Setting.Group.PLAYBACK);
    /** 续播进度 */
    public static final Setting<Boolean> RESUME_PROGRESS =
            Setting.bool("mobile_resume_progress", true, Setting.Group.PLAYBACK);
    /** 记住倍速 */
    public static final Setting<Boolean> REMEMBER_SPEED =
            Setting.bool("mobile_remember_speed", true, Setting.Group.PLAYBACK);
    /** 自动全屏 */
    public static final Setting<Boolean> AUTO_FULLSCREEN =
            Setting.bool("mobile_auto_fullscreen", false, Setting.Group.PLAYBACK);
    /** FullscreenOrientation 枚举名 */
    public static final Setting<String> FULLSCREEN_ORIENTATION =
            Setting.string("mobile_fullscreen_orientation", "AUTO", Setting.Group.PLAYBACK);
    /** 移动网络提示 */
    public static final Setting<Boolean> CELLULAR_HINT =
            Setting.bool("mobile_cellular_hint", true, Setting.Group.PLAYBACK);
    /** 0 播放/暂停 1 两侧快退快进 */
    public static final Setting<Integer> DOUBLE_TAP =
            Setting.integer("mobile_double_tap", 0, 0, 1, Setting.Group.PLAYBACK);
    /** 快进快退步长秒（档位 5/10/15/30） */
    public static final Setting<Integer> SEEK_STEP =
            Setting.integer("mobile_seek_step", 10, Setting.Group.PLAYBACK);
    /** 长按倍速（档位 2/3/4） */
    public static final Setting<Float> LONG_PRESS_SPEED =
            Setting.floatNum("mobile_long_press_speed", 3f, Setting.Group.PLAYBACK);
    /** 滑动调节进度 */
    public static final Setting<Boolean> GESTURE_SEEK =
            Setting.bool("mobile_gesture_seek", true, Setting.Group.PLAYBACK);
    /** 滑动调节亮度/音量 */
    public static final Setting<Boolean> GESTURE_LEVEL =
            Setting.bool("mobile_gesture_level", true, Setting.Group.PLAYBACK);
    /** 集号匹配总开关（播放设置重置范围，旧行为） */
    public static final Setting<Boolean> EPISODE_MATCH =
            Setting.bool("mobile_episode_match", true, Setting.Group.PLAYBACK);
    /** RepeatMode 枚举名 */
    public static final Setting<String> PLAY_REPEAT =
            Setting.string("mobile_play_repeat", "Order", Setting.Group.PLAYBACK);
    /** 选集面板显示模式；空=未设，用默认 */
    public static final Setting<String> EPISODE_PANEL_DISPLAY_MODE =
            Setting.stringOrNull("playerEpisodePanelDisplayMode", Setting.Group.PLAYBACK);
    /** 全屏按钮隐藏集（逗号分隔） */
    public static final Setting<String> CHROME_HIDDEN =
            Setting.string("mobile_chrome_hidden", "", Setting.Group.PLAYBACK);
    /** 全屏按钮顺序 */
    public static final Setting<String> CHROME_ORDER =
            Setting.string("mobile_chrome_order", "", Setting.Group.PLAYBACK);
    /** 全屏按钮分区 */
    public static final Setting<String> CHROME_ZONES =
            Setting.string("mobile_chrome_zones", "", Setting.Group.PLAYBACK);
    /** 选项按钮显示文字 */
    public static final Setting<Boolean> CHROME_TEXT_LABELS =
            Setting.bool("mobile_chrome_text_labels", false, Setting.Group.PLAYBACK);
    /** 播放界面按钮统一字号 sp（文字按钮；时钟/电量、源站卡按比例缩放） */
    public static final Setting<Integer> CHROME_FONT_SIZE =
            Setting.integer("mobile_chrome_font_size", 13, 9, 20, Setting.Group.PLAYBACK);
    /** 播放界面标题字号 sp（全屏标题；详情小窗标题等比缩放） */
    public static final Setting<Integer> CHROME_TITLE_FONT_SIZE =
            Setting.integer("mobile_chrome_title_font_size", 16, 12, 24, Setting.Group.PLAYBACK);
    /** 每按钮单独字号覆盖（key=sp 逗号分隔；没列出的跟随统一字号） */
    public static final Setting<String> CHROME_FONT_SIZES =
            Setting.string("mobile_chrome_font_sizes", "", Setting.Group.PLAYBACK);
    /** 上下中心距离 dp（旧单值：只作上/下拆分与参数上边距的迁移播种，保留登记使旧备份可恢复） */
    public static final Setting<Integer> CHROME_CENTER_DP =
            Setting.integer("mobile_chrome_center_dp", 20, 12, 36, Setting.Group.PLAYBACK);
    /** 上中心距离 dp：顶部选项文字中心到屏幕上边 */
    public static final Setting<Integer> CHROME_TOP_CENTER_DP =
            Setting.integer("mobile_chrome_top_center_dp", 20, 12, 36, Setting.Group.PLAYBACK);
    /** 下中心距离 dp：底部选项文字中心到屏幕下边 */
    public static final Setting<Integer> CHROME_BOTTOM_CENTER_DP =
            Setting.integer("mobile_chrome_bottom_center_dp", 20, 12, 36, Setting.Group.PLAYBACK);
    /** 标题左边距 dp */
    public static final Setting<Integer> CHROME_TITLE_MARGIN_DP =
            Setting.integer("mobile_chrome_title_margin_dp", 16, 8, 32, Setting.Group.PLAYBACK);
    /** 标题上边距 dp：标题顶到屏幕上边（状态栏下方基准），独立于上中心距离；默认 10 = 旧排版（中心 20 - 10） */
    public static final Setting<Integer> CHROME_TITLE_TOP_MARGIN_DP =
            Setting.integer("mobile_chrome_title_top_margin_dp", 10, 0, 40, Setting.Group.PLAYBACK);
    /** 选项边距 dp */
    public static final Setting<Integer> CHROME_OPTION_MARGIN_DP =
            Setting.integer("mobile_chrome_option_margin_dp", 16, 8, 32, Setting.Group.PLAYBACK);
    /** 电池边距 dp */
    public static final Setting<Integer> CHROME_BATTERY_MARGIN_DP =
            Setting.integer("mobile_chrome_battery_margin_dp", 16, 8, 32, Setting.Group.PLAYBACK);
    /** 播放参数边距 dp（左/右边距） */
    public static final Setting<Integer> CHROME_PARAMS_MARGIN_DP =
            Setting.integer("mobile_chrome_params_margin_dp", 16, 8, 32, Setting.Group.PLAYBACK);
    /** 播放参数上边距 dp：全屏上角参数首行到屏幕上边，独立于上中心距离；默认 54 = 旧锚点（中心 20 + 34） */
    public static final Setting<Integer> CHROME_PARAMS_TOP_MARGIN_DP =
            Setting.integer("mobile_chrome_params_top_margin_dp", 54, 40, 88, Setting.Group.PLAYBACK);
    /** 详情按钮隐藏集；空=从全屏播种 */
    public static final Setting<String> DETAIL_CHROME_HIDDEN =
            Setting.stringOrNull("mobile_detail_chrome_hidden", Setting.Group.PLAYBACK);
    /** 详情按钮顺序；空=从全屏播种 */
    public static final Setting<String> DETAIL_CHROME_ORDER =
            Setting.stringOrNull("mobile_detail_chrome_order", Setting.Group.PLAYBACK);
    /** 详情页页面按钮隐藏集 */
    public static final Setting<String> DETAIL_PAGE_HIDDEN =
            Setting.string("mobile_detail_page_hidden", "", Setting.Group.PLAYBACK);
    /** 详情页页面按钮顺序 */
    public static final Setting<String> DETAIL_PAGE_ORDER =
            Setting.string("mobile_detail_page_order", "", Setting.Group.PLAYBACK);
    /** 播放参数总开关 */
    public static final Setting<Boolean> PARAMS_OSD_ON =
            Setting.bool("mobile_params_osd_on", true, Setting.Group.PLAYBACK);
    /** 旧单套行开关，只作播种 */
    public static final Setting<String> PARAMS_OSD_SHOWN_LEGACY =
            Setting.stringOrNull("mobile_params_osd_shown", Setting.Group.PLAYBACK);
    /** 旧单套行顺序，只作播种 */
    public static final Setting<String> PARAMS_OSD_ORDER_LEGACY =
            Setting.string("mobile_params_osd_order", "", Setting.Group.PLAYBACK);
    /** 旧单套位置，只作播种 */
    public static final Setting<String> PARAMS_OSD_POSITION_LEGACY =
            Setting.string("mobile_params_osd_position", "", Setting.Group.PLAYBACK);
    /** 详情小窗行开关；空=旧单套播种 */
    public static final Setting<String> PARAMS_OSD_SHOWN_INLINE =
            Setting.stringOrNull("mobile_params_osd_shown_inline", Setting.Group.PLAYBACK);
    /** 详情小窗行顺序；空=旧单套播种 */
    public static final Setting<String> PARAMS_OSD_ORDER_INLINE =
            Setting.stringOrNull("mobile_params_osd_order_inline", Setting.Group.PLAYBACK);
    /** 详情小窗位置；空=旧单套播种 */
    public static final Setting<String> PARAMS_OSD_POSITION_INLINE =
            Setting.stringOrNull("mobile_params_osd_position_inline", Setting.Group.PLAYBACK);
    /** 详情小窗字号；空=屏显字号播种 */
    public static final Setting<Integer> PARAMS_OSD_FONT_INLINE =
            Setting.integerOrNull("mobile_params_osd_font_inline", 8, 24, Setting.Group.PLAYBACK);
    /** 全屏行开关；空=旧单套播种 */
    public static final Setting<String> PARAMS_OSD_SHOWN_FULLSCREEN =
            Setting.stringOrNull("mobile_params_osd_shown_fullscreen", Setting.Group.PLAYBACK);
    /** 全屏行顺序；空=旧单套播种 */
    public static final Setting<String> PARAMS_OSD_ORDER_FULLSCREEN =
            Setting.stringOrNull("mobile_params_osd_order_fullscreen", Setting.Group.PLAYBACK);
    /** 全屏位置；空=旧单套播种 */
    public static final Setting<String> PARAMS_OSD_POSITION_FULLSCREEN =
            Setting.stringOrNull("mobile_params_osd_position_fullscreen", Setting.Group.PLAYBACK);
    /** 全屏字号；空=屏显字号播种 */
    public static final Setting<Integer> PARAMS_OSD_FONT_FULLSCREEN =
            Setting.integerOrNull("mobile_params_osd_font_fullscreen", 8, 24, Setting.Group.PLAYBACK);
    /** 新行补入迁移标记 */
    public static final Setting<Boolean> PARAMS_DECODE_MODE_MIGRATED =
            Setting.bool("mobile_params_osd_decode_mode_migrated", false, Setting.Group.PLAYBACK);
    /** 新行补入迁移标记 */
    public static final Setting<Boolean> PARAMS_TRAFFIC_MIGRATED =
            Setting.bool("mobile_params_osd_traffic_migrated", false, Setting.Group.PLAYBACK);
    /** 新行补入迁移标记 */
    public static final Setting<Boolean> PARAMS_PLAYED_TIME_MIGRATED =
            Setting.bool("mobile_params_osd_played_time_migrated", false, Setting.Group.PLAYBACK);
    /** 新行补入迁移标记 */
    public static final Setting<Boolean> PARAMS_REFRESH_RATE_MIGRATED =
            Setting.bool("mobile_params_osd_refresh_rate_migrated", false, Setting.Group.PLAYBACK);
    /** 旧全局屏显位置，只作播种 */
    public static final Setting<String> OSD_POSITION_LEGACY =
            Setting.string("mobile_osd_position", "", Setting.Group.PLAYBACK);
    /** 屏显四项逐项位置；空=旧全局播种 */
    public static final Setting<String> OSD_ITEM_POSITIONS =
            Setting.stringOrNull("mobile_osd_item_positions", Setting.Group.PLAYBACK);
    /** 屏显时间 */
    public static final Setting<Boolean> OSD_TIME =
            Setting.bool("mobile_osd_time", true, Setting.Group.PLAYBACK);
    /** 屏显网速 */
    public static final Setting<Boolean> OSD_SPEED =
            Setting.bool("mobile_osd_speed", true, Setting.Group.PLAYBACK);
    /** 屏显进度 */
    public static final Setting<Boolean> OSD_PROGRESS =
            Setting.bool("mobile_osd_progress", true, Setting.Group.PLAYBACK);
    /** 屏显标题 */
    public static final Setting<Boolean> OSD_TITLE =
            Setting.bool("mobile_osd_title", true, Setting.Group.PLAYBACK);
    /** 屏显字号 */
    public static final Setting<Integer> OSD_FONT =
            Setting.integer("mobile_osd_font", 12, 8, 24, Setting.Group.PLAYBACK);
    /** 底部进度条模式 */
    public static final Setting<Integer> BOTTOM_PROGRESS =
            Setting.integer("mobile_btm_progress", 0, 0, 2, Setting.Group.PLAYBACK);

    // ---- SUBTITLE_STYLE ----
    /** 字幕字号 */
    public static final Setting<Integer> SUB_TEXT_SIZE =
            Setting.integer("mobile_sub_text_size", 24, 12, 72, Setting.Group.SUBTITLE_STYLE);
    /** 字幕上移百分比 */
    public static final Setting<Integer> SUB_OFFSET_PERCENT =
            Setting.integer("mobile_sub_offset_percent", 0, 0, 60, Setting.Group.SUBTITLE_STYLE);
    /** 0 白 1 黄 2 粉 */
    public static final Setting<Integer> SUB_COLOR =
            Setting.integer("mobile_sub_color", 0, 0, 2, Setting.Group.SUBTITLE_STYLE);
    /** 字幕描边 */
    public static final Setting<Boolean> SUB_STROKE =
            Setting.bool("mobile_sub_stroke", false, Setting.Group.SUBTITLE_STYLE);
    /** 旧位置档位，只作上移播种 */
    public static final Setting<Integer> SUB_POS_LEGACY =
            Setting.integer("mobile_sub_pos", 0, 0, 2, Setting.Group.SUBTITLE_STYLE);
    /** core 旧字号；空=按屏幕自动 */
    public static final Setting<Integer> SUBTITLE_TEXT_SIZE_LEGACY =
            Setting.integerOrNull("subtitle_text_size", Setting.Group.SUBTITLE_STYLE);
    /** core 旧延时毫秒 */
    public static final Setting<Integer> SUBTITLE_TIME_DELAY_LEGACY =
            Setting.integer("subtitle_time_delay", 0, Setting.Group.SUBTITLE_STYLE);
    /** core 旧缩放百分比 */
    public static final Setting<Integer> SUBTITLE_EXO_SCALE_LEGACY =
            Setting.integer("subtitle_exo_scale", 100, Setting.Group.SUBTITLE_STYLE);
    /** core 旧位置 */
    public static final Setting<Float> SUBTITLE_EXO_POSITION_LEGACY =
            Setting.floatNum("subtitle_exo_position", 0f, Setting.Group.SUBTITLE_STYLE);

    // ---- SUBTITLE_DELAY ----
    /** 主字幕延时毫秒 */
    public static final Setting<Long> SUB_DELAY =
            Setting.longNum("mobile_sub_delay", 0L, -10000L, 10000L, Setting.Group.SUBTITLE_DELAY);
    /** 副字幕延时毫秒 */
    public static final Setting<Long> SUB_SECONDARY_DELAY =
            Setting.longNum("mobile_sub_secondary_delay", 0L, -10000L, 10000L, Setting.Group.SUBTITLE_DELAY);

    // ---- SUBTITLE_OTHER ----
    /** 字幕内容页自动定位当前句 */
    public static final Setting<Boolean> SUB_CONTENT_AUTO_LOCATE =
            Setting.bool("mobile_sub_content_auto_locate", true, Setting.Group.SUBTITLE_OTHER);

    // ---- DANMAKU_STYLE ----
    /** 随机色 */
    public static final Setting<Boolean> DANMU_RANDOM_COLOR =
            Setting.bool("danmu_random_color", false, Setting.Group.DANMAKU_STYLE);
    /** 渐变色 */
    public static final Setting<Boolean> DANMU_GRADIENT_COLOR =
            Setting.bool("danmu_gradient_color", false, Setting.Group.DANMAKU_STYLE);
    /** 保留自定义色 */
    public static final Setting<Boolean> DANMU_KEEP_CUSTOM_COLOR =
            Setting.bool("danmu_keep_custom_color", false, Setting.Group.DANMAKU_STYLE);
    /** 色池 */
    public static final Setting<String> DANMU_COLOR_POOL =
            Setting.string("danmu_color_pool", "", Setting.Group.DANMAKU_STYLE);
    /** 渐变色池 */
    public static final Setting<String> DANMU_GRADIENT_POOL =
            Setting.string("danmu_gradient_pool", "", Setting.Group.DANMAKU_STYLE);
    /** DanmuStyle.GRADIENT_HORIZONTAL=0 */
    public static final Setting<Integer> DANMU_GRADIENT_DIRECTION =
            Setting.integer("danmu_gradient_direction", 0, Setting.Group.DANMAKU_STYLE);
    /** 字体 key，空=默认（DanmuStyle.FONT_DEFAULT） */
    public static final Setting<String> DANMU_FONT =
            Setting.string("danmu_font", "", Setting.Group.DANMAKU_STYLE);
    /** 加粗 */
    public static final Setting<Boolean> DANMU_BOLD =
            Setting.bool("danmu_bold", false, Setting.Group.DANMAKU_STYLE);
    /** DanmuStyle.STROKE_OUTLINE=0 */
    public static final Setting<Integer> DANMU_STROKE_STYLE =
            Setting.integer("danmu_stroke_style", 0, Setting.Group.DANMAKU_STYLE);
    /** 显示底部弹幕 */
    public static final Setting<Boolean> DANMU_SHOW_BOTTOM =
            Setting.bool("danmu_show_bottom", true, Setting.Group.DANMAKU_STYLE);
    /** 显示顶部弹幕 */
    public static final Setting<Boolean> DANMU_SHOW_TOP =
            Setting.bool("danmu_show_top", true, Setting.Group.DANMAKU_STYLE);
    /** 显示滚动弹幕 */
    public static final Setting<Boolean> DANMU_SHOW_SCROLL =
            Setting.bool("danmu_show_scroll", true, Setting.Group.DANMAKU_STYLE);
    /** 显示逆向弹幕 */
    public static final Setting<Boolean> DANMU_SHOW_REVERSE =
            Setting.bool("danmu_show_reverse", true, Setting.Group.DANMAKU_STYLE);

    // ---- DANMAKU_DISPLAY ----
    /** 弹幕开关 */
    public static final Setting<Boolean> DANMU_OPEN =
            Setting.bool("danmu_open", true, Setting.Group.DANMAKU_DISPLAY);
    /** 最大行数 */
    public static final Setting<Integer> DANMU_MAX_LINE =
            Setting.integer("danmu_max_line", 3, 1, 15, Setting.Group.DANMAKU_DISPLAY);
    /** 速度倍率 */
    public static final Setting<Float> DANMU_SPEED =
            Setting.floatNum("danmu_speed", 1.5f, Setting.Group.DANMAKU_DISPLAY);
    /** 不透明度 */
    public static final Setting<Float> DANMU_ALPHA =
            Setting.floatNum("danmu_alpha", 0.9f, 0.1f, 1.0f, Setting.Group.DANMAKU_DISPLAY);
    /** 字号倍率 */
    public static final Setting<Float> DANMU_SIZE_SCALE =
            Setting.floatNum("danmu_size_scale", 0.8f, 0.6f, 2.0f, Setting.Group.DANMAKU_DISPLAY);
    /** 描边宽度 */
    public static final Setting<Integer> DANMU_STROKE =
            Setting.integer("danmu_stroke", 3, 0, 8, Setting.Group.DANMAKU_DISPLAY);
    /** 边距 */
    public static final Setting<Integer> DANMU_MARGIN =
            Setting.integer("danmu_margin", 8, 0, 32, Setting.Group.DANMAKU_DISPLAY);
    /** 弹幕提示 toast */
    public static final Setting<Boolean> DANMAKU_TOAST =
            Setting.bool("mobile_danmaku_toast", true, Setting.Group.DANMAKU_DISPLAY);
    /** 弹幕时延毫秒 */
    public static final Setting<Long> DANMAKU_OFFSET =
            Setting.longNum("mobile_danmaku_offset", 0L, Setting.Group.DANMAKU_DISPLAY);

    // ---- DANMAKU_EFFECTS ----
    /** 特效弹幕总开关 */
    public static final Setting<Boolean> DANMU_EFFECT_ENABLED =
            Setting.bool("danmu_effect_enabled", true, Setting.Group.DANMAKU_EFFECTS);
    /** 每 N 条挑 1 条 */
    public static final Setting<Integer> DANMU_EFFECT_STEP =
            Setting.integer("danmu_effect_step", 4, 2, 12, Setting.Group.DANMAKU_EFFECTS);
    /** 爱心特效 */
    public static final Setting<Boolean> DANMU_EFFECT_HEART =
            Setting.bool("danmu_effect_heart", true, Setting.Group.DANMAKU_EFFECTS);
    /** 花瓣特效 */
    public static final Setting<Boolean> DANMU_EFFECT_BLOSSOM =
            Setting.bool("danmu_effect_blossom", true, Setting.Group.DANMAKU_EFFECTS);
    /** 徽章特效 */
    public static final Setting<Boolean> DANMU_EFFECT_BADGE =
            Setting.bool("danmu_effect_badge", true, Setting.Group.DANMAKU_EFFECTS);
    /** 极光特效 */
    public static final Setting<Boolean> DANMU_EFFECT_AURORA =
            Setting.bool("danmu_effect_aurora", true, Setting.Group.DANMAKU_EFFECTS);
    /** 糖果特效 */
    public static final Setting<Boolean> DANMU_EFFECT_CANDY =
            Setting.bool("danmu_effect_candy", true, Setting.Group.DANMAKU_EFFECTS);
    /** 剑特效 */
    public static final Setting<Boolean> DANMU_EFFECT_SWORD =
            Setting.bool("danmu_effect_sword", true, Setting.Group.DANMAKU_EFFECTS);

    // ---- SERVICE ----
    /** 弹幕接口地址（用户填，恢复全部不动） */
    public static final Setting<String> DANMU_API =
            Setting.string("danmu_api", "", Setting.Group.SERVICE);
    /** 专用弹幕服务地址（恢复全部不动） */
    public static final Setting<String> DANMAKU_SHELL_BASE =
            Setting.string("danmaku_shell_base", "", Setting.Group.SERVICE);
    /** 壳子弹幕地址（恢复全部不动） */
    public static final Setting<String> DANMAKU_URL =
            Setting.string("t4_danmaku_url", "", Setting.Group.SERVICE);
    /** LogVar 弹幕源列表 JSON；空=未设过，按旧单地址播种（恢复全部不动） */
    public static final Setting<String> DANMAKU_LOGVAR_SOURCES =
            Setting.stringOrNull("mobile_logvar_sources", Setting.Group.SERVICE);

    // ---- APPEARANCE ----
    /** 弹窗玻璃明暗度 */
    public static final Setting<Float> DIALOG_GLASS_ALPHA =
            Setting.floatNum("mobile_dialog_glass_alpha", 0.82f, 0.0f, 1.0f, Setting.Group.APPEARANCE);
    /** 玻璃卡片透明度倍率 */
    public static final Setting<Float> UI_CARD_ALPHA =
            Setting.floatNum("mobile_ui_card_alpha", 1f, 0.0f, 2.0f, Setting.Group.APPEARANCE);
    /** 底部导航透明度倍率 */
    public static final Setting<Float> UI_NAV_ALPHA =
            Setting.floatNum("mobile_ui_nav_alpha", 1f, 0.0f, 2.0f, Setting.Group.APPEARANCE);
    /** 历史/收藏按钮透明度倍率 */
    public static final Setting<Float> UI_BUTTON_ALPHA =
            Setting.floatNum("mobile_ui_button_alpha", 1f, 0.0f, 2.0f, Setting.Group.APPEARANCE);
    /** 详情沉浸背景 */
    public static final Setting<Boolean> DETAIL_IMMERSIVE =
            Setting.bool("mobileDetailImmersiveBackground", false, Setting.Group.APPEARANCE);

    // ---- HOME_TOP ----
    /** 首页右上角按钮顺序 */
    public static final Setting<String> HOME_TOP_BAR_ORDER =
            Setting.string("mobile_home_top_bar_order", "", Setting.Group.HOME_TOP);
    /** 首页右上角按钮隐藏集 */
    public static final Setting<String> HOME_TOP_BAR_HIDDEN =
            Setting.string("mobile_home_top_bar_hidden", "", Setting.Group.HOME_TOP);

    // ---- LIBRARY ----
    /** 大海报主视觉 */
    public static final Setting<Boolean> LIBRARY_HERO =
            Setting.bool("library_hero", true, Setting.Group.LIBRARY);
    /** 大海报自动轮播 */
    public static final Setting<Boolean> LIBRARY_HERO_AUTO =
            Setting.bool("library_hero_auto", true, Setting.Group.LIBRARY);
    /** 横向货架 */
    public static final Setting<Boolean> LIBRARY_SHELF =
            Setting.bool("library_shelf", true, Setting.Group.LIBRARY);
    /** 观看统计 */
    public static final Setting<Boolean> LIBRARY_STATS =
            Setting.bool("library_stats", true, Setting.Group.LIBRARY);
    /** 氛围背景 */
    public static final Setting<Boolean> LIBRARY_AMBIENT =
            Setting.bool("library_ambient", true, Setting.Group.LIBRARY);
    /** 旧横版开关，与比例同步写 */
    public static final Setting<Boolean> LIBRARY_LANDSCAPE_POSTER =
            Setting.bool("library_landscape_poster", false, Setting.Group.LIBRARY);
    /** 海报比例档位，-1=未设走旧开关 */
    public static final Setting<Integer> LIBRARY_POSTER_RATIO =
            Setting.integer("library_poster_ratio", -1, -1, 2, Setting.Group.LIBRARY);
    /** 历史同名合并 */
    public static final Setting<Boolean> HISTORY_MERGE =
            Setting.bool("history_merge", false, Setting.Group.LIBRARY);
    /** 历史条数档位（旧键，只为旧备份兼容保留登记，不再参与裁剪） */
    public static final Setting<Integer> HISTORY_NUM =
            Setting.integer("history_num", 0, Setting.Group.LIBRARY);
    /** 历史记录上限（条/接口），0=不限；超限淘汰最旧，收藏不受影响 */
    public static final Setting<Integer> HISTORY_LIMIT =
            Setting.integer("history_limit", 0, 0, 100000, Setting.Group.LIBRARY);

    // ---- BROWSE ----
    /** 0 豆瓣热播 1 数据源推荐 2 历史 */
    public static final Setting<Integer> HOME_REC =
            Setting.integer("home_rec", 1, 0, 2, Setting.Group.BROWSE);
    /** 搜索结果视图模式 */
    public static final Setting<Integer> SEARCH_VIEW_MODE =
            Setting.integer("mobile_search_view_mode", 0, Setting.Group.BROWSE);
    /** 搜索并排样式 */
    public static final Setting<Boolean> SEARCH_SIDE_BY_SIDE =
            Setting.bool("mobile_search_side_by_side", false, Setting.Group.BROWSE);
    /** 只搜默认站源 */
    public static final Setting<Boolean> SEARCH_ONLY_DEFAULT =
            Setting.bool("mobile_search_only_default", false, Setting.Group.BROWSE);
    /** 搜索屏蔽站源集 */
    public static final Setting<java.util.List<String>> SEARCH_BLOCKED_SOURCES =
            Setting.stringList("mobile_search_blocked_sources", Setting.Group.BROWSE);
    /** 搜索结果相似度二次筛选阈值 %，0=不限，100=精确 */
    public static final Setting<Integer> SEARCH_SIMILARITY =
            Setting.integer("mobile_search_similarity", 0, 0, 100, Setting.Group.BROWSE);
    /** 旧选集网格开关，只作显示模式播种 */
    public static final Setting<Boolean> DETAIL_EPISODE_GRID =
            Setting.bool("detailEpisodeGrid", true, Setting.Group.BROWSE);
    /** 选集显示模式；空=旧网格开关播种 */
    public static final Setting<String> DETAIL_EPISODE_DISPLAY_MODE =
            Setting.stringOrNull("detailEpisodeDisplayMode", Setting.Group.BROWSE);
    /** 站源弹窗网格模式 */
    public static final Setting<Boolean> SOURCE_DIALOG_GRID_MODE =
            Setting.bool("sourceDialogGridMode", false, Setting.Group.BROWSE);
    /** 站源弹窗选中标签 */
    public static final Setting<String> SOURCE_DIALOG_SELECTED_TAG =
            Setting.string("sourceDialogSelectedTag", "", Setting.Group.BROWSE);

    // ---- CACHE ----
    /** 图片缓存上限 MB */
    public static final Setting<Integer> CACHE_IMAGE_MB =
            Setting.integer("kp_cache_image_mb", 512, 64, 4096, Setting.Group.CACHE);
    /** 图片缓存键算法：0=老算法全去参数（默认，省流量可能串图），1=新算法只去认准签名（不串图可能多下载） */
    public static final Setting<Integer> CACHE_IMAGE_KEY_MODE =
            Setting.integer("kp_cache_image_key_mode", 0, 0, 1, Setting.Group.CACHE);
    /** 视频缓存上限 MB */
    public static final Setting<Integer> CACHE_VIDEO_MB =
            Setting.integer("kp_cache_video_mb", 512, 64, 4096, Setting.Group.CACHE);
    /** 视频磁盘缓存开关，默认关：新装/恢复全部不落盘，老存档不迁移 */
    public static final Setting<Boolean> CACHE_VIDEO_DISK =
            Setting.bool("kp_cache_video_disk", false, Setting.Group.CACHE);
    /** 首页秒开 */
    public static final Setting<Boolean> CACHE_HOME_INSTANT =
            Setting.bool("kp_cache_home_instant", true, Setting.Group.CACHE);
    /** 快照不联网分钟 */
    public static final Setting<Integer> CACHE_SNAPSHOT_QUIET_MIN =
            Setting.integer("kp_cache_snapshot_quiet_min", 30, 0, 1440, Setting.Group.CACHE);
    /** 快照自动换新小时 */
    public static final Setting<Integer> CACHE_SNAPSHOT_KEEP_HOURS =
            Setting.integer("kp_cache_snapshot_keep_hours", 24, 1, 720, Setting.Group.CACHE);
    /** 快照最多份数 */
    public static final Setting<Integer> CACHE_SNAPSHOT_MAX_FILES =
            Setting.integer("kp_cache_snapshot_max_files", 24, 1, 200, Setting.Group.CACHE);
    /** 快照过期天数 */
    public static final Setting<Integer> CACHE_SNAPSHOT_EXPIRE_DAYS =
            Setting.integer("kp_cache_snapshot_expire_days", 30, 1, 365, Setting.Group.CACHE);
    /** 详情内存缓存开关 */
    public static final Setting<Boolean> CACHE_DETAIL_MEMORY =
            Setting.bool("kp_cache_detail_memory", true, Setting.Group.CACHE);
    /** 详情内存缓存分钟 */
    public static final Setting<Integer> CACHE_DETAIL_MEMORY_MIN =
            Setting.integer("kp_cache_detail_memory_min", 10, 1, 720, Setting.Group.CACHE);
    /** 详情磁盘缓存开关 */
    public static final Setting<Boolean> CACHE_DETAIL_DISK =
            Setting.bool("kp_cache_detail_disk", true, Setting.Group.CACHE);
    /** 详情磁盘缓存小时 */
    public static final Setting<Integer> CACHE_DETAIL_DISK_HOURS =
            Setting.integer("kp_cache_detail_disk_hours", 24, 1, 720, Setting.Group.CACHE);
    /** 缓存自动维护 */
    public static final Setting<Boolean> CACHE_AUTO_MAINTAIN =
            Setting.bool("kp_cache_auto_maintain", true, Setting.Group.CACHE);

    // ---- LOG ----
    /** 详细运行日志 */
    public static final Setting<Boolean> DIAGNOSTIC_LOG_VERBOSE =
            Setting.bool("diagnostic_log_verbose", false, Setting.Group.LOG);
    /** 日志分类掩码，默认全关，碰到错误再打开抓 */
    public static final Setting<Integer> DIAGNOSTIC_LOG_CATEGORIES =
            Setting.integer("diagnostic_log_categories", 0, 0, 31, Setting.Group.LOG);
    /** 悬浮日志球 */
    public static final Setting<Boolean> DIAGNOSTIC_LOG_FLOATING_OVERLAY =
            Setting.bool("diagnostic_log_floating_overlay", false, Setting.Group.LOG);

    // ---- WALLPAPER ----
    /** 壁纸开关 */
    public static final Setting<Boolean> WALLPAPER_ENABLED =
            Setting.bool("wallpaperEnabled", false, Setting.Group.WALLPAPER);
    /** 壁纸类型 */
    public static final Setting<Integer> WALLPAPER_TYPE =
            Setting.integer("wallpaperType", 0, Setting.Group.WALLPAPER);
    /** 壁纸文字模式 */
    public static final Setting<Integer> WALLPAPER_TEXT_MODE =
            Setting.integer("wallpaperTextMode", 0, Setting.Group.WALLPAPER);
    /** 壁纸不透明度 */
    public static final Setting<Float> WALLPAPER_OPACITY =
            Setting.floatNum("wallpaperOpacity", 1f, Setting.Group.WALLPAPER);
    /** 壁纸模糊 */
    public static final Setting<Float> WALLPAPER_BLUR =
            Setting.floatNum("wallpaperBlur", 0f, Setting.Group.WALLPAPER);
    /** 壁纸暗罩 */
    public static final Setting<Float> WALLPAPER_DARK_OVERLAY =
            Setting.floatNum("wallpaperDarkOverlay", 0f, Setting.Group.WALLPAPER);
    /** 渐变色 JSON，空=默认三色 */
    public static final Setting<String> WALLPAPER_GRADIENT_COLORS =
            Setting.string("wallpaperGradientColors", "", Setting.Group.WALLPAPER);
    /** 渐变方向 */
    public static final Setting<Integer> WALLPAPER_GRADIENT_DIRECTION =
            Setting.integer("wallpaperGradientDirection", 0, Setting.Group.WALLPAPER);

    // ---- NETWORK ----
    /** DoH 档位序号（旧名 url，实为序号） */
    public static final Setting<Integer> DOH_URL =
            Setting.integer("doh_url", 0, Setting.Group.NETWORK);
    /** DoH 自定义 JSON */
    public static final Setting<String> DOH_JSON =
            Setting.string("doh_json", "", Setting.Group.NETWORK);

    // ---- STATE ----
    /** 上次主页面（状态，非设置） */
    public static final Setting<String> NAVIGATION_LAST_TAB =
            Setting.string("navigationLastTab", "home", Setting.Group.STATE);

    private static final List<Setting<?>> ALL = Collections.unmodifiableList(Arrays.asList(
            PLAY_RENDER, PLAY_SCALE, PLAY_SPEED, VIDEO_DECODE, AUDIO_DECODE, BUFFER_START_MS,
            BUFFER_REBUFFER_MS, BUFFER_FORWARD_MS, BUFFER_BACK_MS, BUFFER_FORWARD_CUSTOM,
            BUFFER_FORWARD_MIN_MS, BUFFER_FORWARD_MAX_MS, BUFFER_MEMORY_MB, BUFFER_PRIORITY, AUTO_PIP,
            PIP_ACTIONS, PIP_HIDE_DANMAKU, BG_PLAY, AUDIO_FOCUS, NOISY_PAUSE, AUTO_PLAY, HISTORY_AUTO_PLAY,
            PLAYER_BG, AUTO_NEXT, RESUME_PROGRESS, REMEMBER_SPEED, AUTO_FULLSCREEN, FULLSCREEN_ORIENTATION,
            CELLULAR_HINT, DOUBLE_TAP, SEEK_STEP, LONG_PRESS_SPEED, GESTURE_SEEK, GESTURE_LEVEL,
            EPISODE_MATCH, PLAY_REPEAT, EPISODE_PANEL_DISPLAY_MODE, CHROME_HIDDEN, CHROME_ORDER,
            CHROME_ZONES, CHROME_TEXT_LABELS, CHROME_FONT_SIZE, CHROME_TITLE_FONT_SIZE, CHROME_FONT_SIZES,
            CHROME_CENTER_DP, CHROME_TOP_CENTER_DP,
            CHROME_BOTTOM_CENTER_DP, CHROME_TITLE_MARGIN_DP, CHROME_TITLE_TOP_MARGIN_DP,
            CHROME_OPTION_MARGIN_DP, CHROME_BATTERY_MARGIN_DP, CHROME_PARAMS_MARGIN_DP,
            CHROME_PARAMS_TOP_MARGIN_DP, DETAIL_CHROME_HIDDEN,
            DETAIL_CHROME_ORDER, DETAIL_PAGE_HIDDEN, DETAIL_PAGE_ORDER, PARAMS_OSD_ON,
            PARAMS_OSD_SHOWN_LEGACY, PARAMS_OSD_ORDER_LEGACY, PARAMS_OSD_POSITION_LEGACY,
            PARAMS_OSD_SHOWN_INLINE, PARAMS_OSD_ORDER_INLINE, PARAMS_OSD_POSITION_INLINE,
            PARAMS_OSD_FONT_INLINE, PARAMS_OSD_SHOWN_FULLSCREEN, PARAMS_OSD_ORDER_FULLSCREEN,
            PARAMS_OSD_POSITION_FULLSCREEN, PARAMS_OSD_FONT_FULLSCREEN, PARAMS_DECODE_MODE_MIGRATED,
            PARAMS_TRAFFIC_MIGRATED, PARAMS_PLAYED_TIME_MIGRATED, PARAMS_REFRESH_RATE_MIGRATED,
            OSD_POSITION_LEGACY, OSD_ITEM_POSITIONS, OSD_TIME, OSD_SPEED, OSD_PROGRESS, OSD_TITLE, OSD_FONT,
            BOTTOM_PROGRESS, SUB_TEXT_SIZE, SUB_OFFSET_PERCENT, SUB_COLOR, SUB_STROKE, SUB_POS_LEGACY,
            SUBTITLE_TEXT_SIZE_LEGACY, SUBTITLE_TIME_DELAY_LEGACY, SUBTITLE_EXO_SCALE_LEGACY,
            SUBTITLE_EXO_POSITION_LEGACY, SUB_DELAY, SUB_SECONDARY_DELAY, SUB_CONTENT_AUTO_LOCATE,
            DANMU_RANDOM_COLOR, DANMU_GRADIENT_COLOR, DANMU_KEEP_CUSTOM_COLOR, DANMU_COLOR_POOL,
            DANMU_GRADIENT_POOL, DANMU_GRADIENT_DIRECTION, DANMU_FONT, DANMU_BOLD, DANMU_STROKE_STYLE,
            DANMU_SHOW_BOTTOM, DANMU_SHOW_TOP, DANMU_SHOW_SCROLL, DANMU_SHOW_REVERSE, DANMU_OPEN,
            DANMU_MAX_LINE, DANMU_SPEED, DANMU_ALPHA, DANMU_SIZE_SCALE, DANMU_STROKE,
            DANMU_MARGIN, DANMAKU_TOAST, DANMAKU_OFFSET, DANMU_EFFECT_ENABLED, DANMU_EFFECT_STEP,
            DANMU_EFFECT_HEART, DANMU_EFFECT_BLOSSOM, DANMU_EFFECT_BADGE, DANMU_EFFECT_AURORA,
            DANMU_EFFECT_CANDY, DANMU_EFFECT_SWORD, DANMU_API, DANMAKU_SHELL_BASE, DANMAKU_URL,
            DANMAKU_LOGVAR_SOURCES,
            DIALOG_GLASS_ALPHA, UI_CARD_ALPHA, UI_NAV_ALPHA, UI_BUTTON_ALPHA, DETAIL_IMMERSIVE,
            HOME_TOP_BAR_ORDER, HOME_TOP_BAR_HIDDEN, LIBRARY_HERO, LIBRARY_HERO_AUTO, LIBRARY_SHELF,
            LIBRARY_STATS, LIBRARY_AMBIENT, LIBRARY_LANDSCAPE_POSTER, LIBRARY_POSTER_RATIO, HISTORY_MERGE,
            HISTORY_NUM, HISTORY_LIMIT, HOME_REC, SEARCH_VIEW_MODE, SEARCH_SIDE_BY_SIDE, SEARCH_ONLY_DEFAULT,
            SEARCH_BLOCKED_SOURCES, SEARCH_SIMILARITY, DETAIL_EPISODE_GRID, DETAIL_EPISODE_DISPLAY_MODE,
            SOURCE_DIALOG_GRID_MODE, SOURCE_DIALOG_SELECTED_TAG, CACHE_IMAGE_MB, CACHE_IMAGE_KEY_MODE, CACHE_VIDEO_MB,
            CACHE_VIDEO_DISK, CACHE_HOME_INSTANT, CACHE_SNAPSHOT_QUIET_MIN, CACHE_SNAPSHOT_KEEP_HOURS,
            CACHE_SNAPSHOT_MAX_FILES, CACHE_SNAPSHOT_EXPIRE_DAYS, CACHE_DETAIL_MEMORY,
            CACHE_DETAIL_MEMORY_MIN, CACHE_DETAIL_DISK, CACHE_DETAIL_DISK_HOURS, CACHE_AUTO_MAINTAIN,
            DIAGNOSTIC_LOG_VERBOSE, DIAGNOSTIC_LOG_CATEGORIES, DIAGNOSTIC_LOG_FLOATING_OVERLAY,
            WALLPAPER_ENABLED, WALLPAPER_TYPE, WALLPAPER_TEXT_MODE, WALLPAPER_OPACITY, WALLPAPER_BLUR,
            WALLPAPER_DARK_OVERLAY, WALLPAPER_GRADIENT_COLORS, WALLPAPER_GRADIENT_DIRECTION, DOH_URL,
            DOH_JSON, NAVIGATION_LAST_TAB
    ));

    /** 全部注册设置项（备份导出、恢复默认、完整性校验共用这一份定义）。 */
    public static List<Setting<?>> all() {
        return ALL;
    }

    private static final Map<String, Setting<?>> BY_KEY = buildByKey();

    private static Map<String, Setting<?>> buildByKey() {
        Map<String, Setting<?>> map = new LinkedHashMap<>();
        for (Setting<?> setting : ALL) map.put(setting.key, setting);
        return Collections.unmodifiableMap(map);
    }

    /** 键名 → 注册项（备份恢复按旧键名查类型/分类用，与 all() 同一份定义）。 */
    public static Map<String, Setting<?>> byKey() {
        return BY_KEY;
    }

    /** 指定重置组的全部注册项（各设置页「恢复默认」与备份分类共用）。 */
    public static List<Setting<?>> byGroup(Setting.Group... groups) {
        List<Setting<?>> result = new ArrayList<>();
        for (Setting<?> setting : ALL) {
            for (Setting.Group group : groups) {
                if (setting.group == group) {
                    result.add(setting);
                    break;
                }
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 「恢复全部设置默认」覆盖的注册项（inResetAll 的组；壁纸/服务/网络/状态除外）。 */
    public static List<Setting<?>> resettable() {
        List<Setting<?>> result = new ArrayList<>();
        for (Setting<?> setting : ALL) {
            if (setting.group.inResetAll) result.add(setting);
        }
        return Collections.unmodifiableList(result);
    }

    /** 按组恢复默认：删掉组内全部键，删后 get() 读到的就是注册表默认值。 */
    public static void resetGroups(Setting.Group... groups) {
        Prefs.resetGroups(groups);
    }

    /** 恢复全部设置默认：resettable() 的键全删，数据键与壁纸/服务/网络不动。 */
    public static void resetAllSettings() {
        Prefs.resetAllSettings();
    }
}
