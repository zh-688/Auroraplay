package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.data.HawkKeys

import androidx.compose.runtime.mutableStateOf
import com.github.tvbox.osc.util.HawkConfig
import com.orhanobut.hawk.Hawk

/**
 * 设置 → 播放设置 的全部开关。渲染方式、内核、比例沿用 core 的 HawkConfig 键，
 * 其余是移动端自己的键。播放器每次起播读取，改完下次起播生效。
 */
object PlaybackPrefs {

    private const val KEY_AUTO_PIP = "mobile_auto_pip"
    private const val KEY_PIP_ACTIONS = "mobile_pip_actions"
    private const val KEY_PIP_HIDE_DANMAKU = "mobile_pip_hide_danmaku"
    private const val KEY_BG_PLAY = HawkKeys.BG_PLAY
    private const val KEY_AUDIO_FOCUS = "mobile_audio_focus"
    private const val KEY_NOISY_PAUSE = "mobile_noisy_pause"
    private const val KEY_AUTO_PLAY = "mobile_auto_play"
    private const val KEY_HISTORY_AUTO_PLAY = "mobile_history_auto_play"
    private const val KEY_PLAYER_BG = "mobile_player_bg"
    private const val KEY_AUTO_NEXT = HawkKeys.AUTO_NEXT
    private const val KEY_RESUME_PROGRESS = HawkKeys.RESUME_PROGRESS
    private const val KEY_REMEMBER_SPEED = "mobile_remember_speed"
    private const val KEY_AUTO_FULLSCREEN = HawkKeys.AUTO_FULLSCREEN
    private const val KEY_FULLSCREEN_ORIENTATION = "mobile_fullscreen_orientation"
    private const val KEY_CELLULAR_HINT = "mobile_cellular_hint"
    private const val KEY_DANMAKU_TOAST = "mobile_danmaku_toast"
    private const val KEY_DOUBLE_TAP = "mobile_double_tap"
    private const val KEY_SEEK_STEP = "mobile_seek_step"
    private const val KEY_LONG_PRESS_SPEED = "mobile_long_press_speed"
    private const val KEY_GESTURE_SEEK = "mobile_gesture_seek"
    private const val KEY_GESTURE_LEVEL = HawkKeys.GESTURE_LEVEL
    private const val KEY_CHROME_HIDDEN = "mobile_chrome_hidden"
    private const val KEY_CHROME_ORDER = "mobile_chrome_order"
    private const val KEY_CHROME_ZONES = "mobile_chrome_zones"
    private const val KEY_CHROME_TEXT_LABELS = "mobile_chrome_text_labels"
    private const val KEY_CHROME_CENTER_DP = "mobile_chrome_center_dp"
    private const val KEY_CHROME_TITLE_MARGIN_DP = "mobile_chrome_title_margin_dp"
    private const val KEY_CHROME_OPTION_MARGIN_DP = "mobile_chrome_option_margin_dp"
    private const val KEY_CHROME_BATTERY_MARGIN_DP = "mobile_chrome_battery_margin_dp"
    private const val KEY_CHROME_PARAMS_MARGIN_DP = "mobile_chrome_params_margin_dp"
    private const val KEY_DETAIL_CHROME_HIDDEN = "mobile_detail_chrome_hidden"
    private const val KEY_DETAIL_CHROME_ORDER = "mobile_detail_chrome_order"
    private const val KEY_DETAIL_PAGE_HIDDEN = "mobile_detail_page_hidden"
    private const val KEY_DETAIL_PAGE_ORDER = "mobile_detail_page_order"
    private const val KEY_PARAMS_ON = "mobile_params_osd_on"
    // 旧版单套键：详情/全屏分开后只作两套的初始播种来源，不再写入
    private const val KEY_PARAMS_SHOWN = "mobile_params_osd_shown"
    private const val KEY_PARAMS_ORDER = "mobile_params_osd_order"
    private const val KEY_PARAMS_POSITION = "mobile_params_osd_position"
    private fun keyParamsShown(surface: ParamsSurface) = "mobile_params_osd_shown_${surface.key}"
    private fun keyParamsOrder(surface: ParamsSurface) = "mobile_params_osd_order_${surface.key}"
    private fun keyParamsPosition(surface: ParamsSurface) = "mobile_params_osd_position_${surface.key}"
    private fun keyParamsFont(surface: ParamsSurface) = "mobile_params_osd_font_${surface.key}"
    private const val KEY_PARAMS_DECODE_MODE_MIGRATED = "mobile_params_osd_decode_mode_migrated"
    private const val KEY_PARAMS_TRAFFIC_MIGRATED = "mobile_params_osd_traffic_migrated"
    private const val KEY_PARAMS_PLAYED_TIME_MIGRATED = "mobile_params_osd_played_time_migrated"
    private const val KEY_PARAMS_REFRESH_RATE_MIGRATED = "mobile_params_osd_refresh_rate_migrated"
    private const val KEY_OSD_POSITION = "mobile_osd_position"
    private const val KEY_OSD_ITEM_POSITIONS = "mobile_osd_item_positions"

    /** 全屏播放界面五区：按钮拖到哪区就显示在哪个位置（左上是标题，不设按钮区） */
    enum class ChromeZone(val key: String, val label: String) {
        TOP_RIGHT("tr", "右上"),
        MID_LEFT("ml", "左中"),
        MID_RIGHT("mr", "右中"),
        BOTTOM_LEFT("bl", "左下"),
        BOTTOM_RIGHT("br", "右下"),
    }

    /** 播放界面可隐藏的按钮/元素；defaultZone 是首次打开时的默认分区 */
    enum class ChromeButton(val key: String, val label: String, val defaultZone: ChromeZone) {
        URL("url", "播放地址", ChromeZone.TOP_RIGHT),
        PARSE("parse", "解析线路", ChromeZone.TOP_RIGHT),
        ENGINE("engine", "播放与解码", ChromeZone.TOP_RIGHT),
        DECODE("decode", "软硬解切换", ChromeZone.BOTTOM_RIGHT),
        PARAMS("params", "播放参数", ChromeZone.BOTTOM_RIGHT),
        SETTINGS("settings", "高级设置", ChromeZone.TOP_RIGHT),
        PIP("pip", "画中画", ChromeZone.TOP_RIGHT),
        DANMAKU_TOGGLE("danmaku_toggle", "弹幕开关", ChromeZone.TOP_RIGHT),
        DANMAKU_SETTINGS("danmaku_settings", "弹幕设置", ChromeZone.TOP_RIGHT),
        DANMAKU_DELAY("danmaku_delay", "弹幕时延", ChromeZone.BOTTOM_RIGHT),
        DANMAKU_SEARCH("danmaku_search", "弹幕搜索", ChromeZone.MID_LEFT),
        FULLSCREEN("fullscreen", "全屏", ChromeZone.BOTTOM_RIGHT),
        EPISODES("episodes", "选集", ChromeZone.BOTTOM_RIGHT),
        SKIP_INTRO("skip_intro", "设为片头", ChromeZone.BOTTOM_RIGHT),
        SKIP_OUTRO("skip_outro", "设为片尾", ChromeZone.BOTTOM_RIGHT),
        SPEED("speed", "倍速", ChromeZone.BOTTOM_RIGHT),
        SCALE("scale", "画面比例", ChromeZone.BOTTOM_RIGHT),
        LOCK("lock", "锁定控件", ChromeZone.MID_LEFT),
        SCREENSHOT("screenshot", "截图", ChromeZone.MID_RIGHT),
        ROTATE("rotate", "切换方向", ChromeZone.MID_RIGHT),
        SIDE_TRANSPORT("side_transport", "上下集/快退快进", ChromeZone.BOTTOM_LEFT),
        HEADER_INFO("header_info", "时钟/电量", ChromeZone.TOP_RIGHT),
        SNAPSHOT("snapshot", "源站快照卡", ChromeZone.BOTTOM_LEFT),
        VIDEO_TRACK("video_track", "视轨", ChromeZone.BOTTOM_RIGHT),
        AUDIO_TRACK("audio_track", "音轨", ChromeZone.BOTTOM_RIGHT),
        SUBTITLE("subtitle", "字幕", ChromeZone.BOTTOM_RIGHT),
    }

    private val chromeHiddenState = mutableStateOf(
        Hawk.get(KEY_CHROME_HIDDEN, "").split(",").filter { it.isNotBlank() }.toSet()
    )

    fun chromeVisible(button: ChromeButton): Boolean = button.key !in chromeHiddenState.value

    private val chromeTextLabelsState = mutableStateOf(Hawk.get(KEY_CHROME_TEXT_LABELS, false))

    /** 播放界面选项按钮显示文字不显示图标；播放/暂停、上下集等走带键仍是图标 */
    var chromeTextLabels: Boolean
        get() = chromeTextLabelsState.value
        set(value) {
            chromeTextLabelsState.value = value
            Hawk.put(KEY_CHROME_TEXT_LABELS, value)
        }

    /** 文字按钮短名：播放界面只显示短名，设置页/无障碍仍用全名 */
    fun chromeShortLabel(label: String): String = when {
        label.startsWith("倍速 ") -> label.removePrefix("倍速 ")
        label.startsWith("画面 ") -> label.removePrefix("画面 ")
        label.startsWith("弹幕时延") -> "时延" + label.removePrefix("弹幕时延")
        label.startsWith("解码 ") -> label.removePrefix("解码 ")
        else -> when (label) {
            "播放地址" -> "地址"
            "播放参数" -> "参数"
            "解析线路" -> "解析"
            "播放与解码" -> "解码"
            "高级设置" -> "高级"
            "弹幕开关", "开启弹幕", "关闭弹幕" -> "弹幕"
            "弹幕设置" -> "弹设"
            "弹幕搜索" -> "搜索"
            "退出全屏" -> "退出"
            "进入全屏" -> "全屏"
            "设为片头" -> "片头"
            "清除片头" -> "清片头"
            "设为片尾" -> "片尾"
            "清除片尾" -> "清片尾"
            "锁定控件" -> "锁定"
            "解锁控件" -> "解锁"
            "切换全屏方向", "切换方向" -> "方向"
            else -> label
        }
    }

    // 全屏播放边距（dp）：上下中心距离是顶部/底部选项文字中心到屏幕上/下边的距离，
    // 默认 20（旧固定排版约 23）；其余是可见边缘到屏幕边的距离，默认 16。
    // 状态-backed，设置页滑杆拖动时预览与全屏界面读同一份值、同步移动。
    private val chromeCenterDpState = mutableStateOf(
        Hawk.get(KEY_CHROME_CENTER_DP, 20).coerceIn(12, 36)
    )
    var chromeCenterDistanceDp: Int
        get() = chromeCenterDpState.value
        set(value) {
            val v = value.coerceIn(12, 36)
            chromeCenterDpState.value = v
            Hawk.put(KEY_CHROME_CENTER_DP, v)
        }

    private val chromeTitleMarginDpState = mutableStateOf(
        Hawk.get(KEY_CHROME_TITLE_MARGIN_DP, 16).coerceIn(8, 32)
    )
    var chromeTitleMarginDp: Int
        get() = chromeTitleMarginDpState.value
        set(value) {
            val v = value.coerceIn(8, 32)
            chromeTitleMarginDpState.value = v
            Hawk.put(KEY_CHROME_TITLE_MARGIN_DP, v)
        }

    private val chromeOptionMarginDpState = mutableStateOf(
        Hawk.get(KEY_CHROME_OPTION_MARGIN_DP, 16).coerceIn(8, 32)
    )
    var chromeOptionMarginDp: Int
        get() = chromeOptionMarginDpState.value
        set(value) {
            val v = value.coerceIn(8, 32)
            chromeOptionMarginDpState.value = v
            Hawk.put(KEY_CHROME_OPTION_MARGIN_DP, v)
        }

    private val chromeBatteryMarginDpState = mutableStateOf(
        Hawk.get(KEY_CHROME_BATTERY_MARGIN_DP, 16).coerceIn(8, 32)
    )
    var chromeBatteryMarginDp: Int
        get() = chromeBatteryMarginDpState.value
        set(value) {
            val v = value.coerceIn(8, 32)
            chromeBatteryMarginDpState.value = v
            Hawk.put(KEY_CHROME_BATTERY_MARGIN_DP, v)
        }

    private val chromeParamsMarginDpState = mutableStateOf(
        Hawk.get(KEY_CHROME_PARAMS_MARGIN_DP, 16).coerceIn(8, 32)
    )
    var chromeParamsMarginDp: Int
        get() = chromeParamsMarginDpState.value
        set(value) {
            val v = value.coerceIn(8, 32)
            chromeParamsMarginDpState.value = v
            Hawk.put(KEY_CHROME_PARAMS_MARGIN_DP, v)
        }

    fun setChromeVisible(button: ChromeButton, visible: Boolean) {
        val next = if (visible) chromeHiddenState.value - button.key else chromeHiddenState.value + button.key
        chromeHiddenState.value = next
        Hawk.put(KEY_CHROME_HIDDEN, next.joinToString(","))
    }

    /** 默认顺序与现有界面排布一致，拖动排序后按存的顺序 */
    private val chromeDefaultOrder = listOf(
        ChromeButton.URL, ChromeButton.PARSE, ChromeButton.ENGINE, ChromeButton.DECODE,
        ChromeButton.PARAMS, ChromeButton.VIDEO_TRACK, ChromeButton.AUDIO_TRACK, ChromeButton.SUBTITLE,
        ChromeButton.SETTINGS, ChromeButton.PIP, ChromeButton.DANMAKU_TOGGLE,
        ChromeButton.DANMAKU_SETTINGS, ChromeButton.DANMAKU_DELAY, ChromeButton.DANMAKU_SEARCH,
        ChromeButton.EPISODES, ChromeButton.SKIP_INTRO,
        ChromeButton.SKIP_OUTRO, ChromeButton.SPEED, ChromeButton.SCALE,
        ChromeButton.FULLSCREEN, ChromeButton.LOCK, ChromeButton.SCREENSHOT,
        ChromeButton.ROTATE, ChromeButton.SIDE_TRANSPORT, ChromeButton.HEADER_INFO,
        ChromeButton.SNAPSHOT,
    )

    private val chromeOrderState = mutableStateOf(
        Hawk.get(KEY_CHROME_ORDER, "").split(",").mapNotNull { key ->
            ChromeButton.entries.firstOrNull { it.key == key }
        }.let { saved -> saved + chromeDefaultOrder.filter { it !in saved } }
    )

    /** 全部按钮的当前顺序（设置页拖动排序用） */
    fun chromeOrder(): List<ChromeButton> = chromeOrderState.value

    fun setChromeOrder(order: List<ChromeButton>) {
        val full = order + chromeDefaultOrder.filter { it !in order }
        chromeOrderState.value = full
        Hawk.put(KEY_CHROME_ORDER, full.joinToString(",") { it.key })
    }

    /** 同一行/同一菜单里的按钮按用户顺序排 */
    fun chromeOrdered(buttons: List<ChromeButton>): List<ChromeButton> =
        buttons.sortedBy { chromeOrderState.value.indexOf(it) }

    /**
     * 详情页（非全屏）实际出现的按钮；选集/倍速/锁定等
     * 全屏独有项不在此列。详情页显隐与顺序独立于全屏，位置仍是原排布槽位，
     * 排序只影响同一行/同一菜单内的先后。
     */
    val detailChromeButtons: List<ChromeButton> = listOf(
        ChromeButton.URL, ChromeButton.PARSE, ChromeButton.ENGINE, ChromeButton.DECODE,
        ChromeButton.PARAMS, ChromeButton.VIDEO_TRACK, ChromeButton.AUDIO_TRACK, ChromeButton.SUBTITLE,
        ChromeButton.SETTINGS, ChromeButton.PIP,
        ChromeButton.DANMAKU_SETTINGS, ChromeButton.DANMAKU_DELAY,
        ChromeButton.FULLSCREEN, ChromeButton.SIDE_TRANSPORT,
    )

    // 首次升级还没有详情专属键时，从现有全局显隐/顺序播种，详情页保持升级前样子；
    // 之后详情与全屏各存各的，互不影响。播种只在内存里，改动时才写新键。
    private val detailChromeHiddenState = mutableStateOf(
        Hawk.get<String?>(KEY_DETAIL_CHROME_HIDDEN, null)
            ?.split(",")?.filter { it.isNotBlank() }?.toSet()
            ?: chromeHiddenState.value.intersect(detailChromeButtons.map { it.key }.toSet())
    )

    fun detailChromeVisible(button: ChromeButton): Boolean =
        button.key !in detailChromeHiddenState.value

    fun setDetailChromeVisible(button: ChromeButton, visible: Boolean) {
        val next = if (visible) {
            detailChromeHiddenState.value - button.key
        } else {
            detailChromeHiddenState.value + button.key
        }
        detailChromeHiddenState.value = next
        Hawk.put(KEY_DETAIL_CHROME_HIDDEN, next.joinToString(","))
    }

    private val detailChromeOrderState = mutableStateOf(
        Hawk.get<String?>(KEY_DETAIL_CHROME_ORDER, null)
            ?.split(",")?.mapNotNull { key ->
                detailChromeButtons.firstOrNull { it.key == key }
            }?.let { saved -> saved + detailChromeButtons.filter { it !in saved } }
            ?: chromeOrderState.value.filter { it in detailChromeButtons }
    )

    /** 详情页按钮的当前顺序（详情页按钮设置页拖动排序用） */
    fun detailChromeOrder(): List<ChromeButton> = detailChromeOrderState.value

    fun setDetailChromeOrder(order: List<ChromeButton>) {
        val full = order.filter { it in detailChromeButtons } +
            detailChromeButtons.filter { it !in order }
        detailChromeOrderState.value = full
        Hawk.put(KEY_DETAIL_CHROME_ORDER, full.joinToString(",") { it.key })
    }

    /** 详情页同一行/同一菜单里的按钮按详情顺序排 */
    fun detailChromeOrdered(buttons: List<ChromeButton>): List<ChromeButton> =
        buttons.sortedBy { detailChromeOrderState.value.indexOf(it) }

    /**
     * 详情页页签行右侧的页面按钮（不是播放器按钮）：刷新详情、刷新播放地址、
     * 弹幕搜索、弹幕开关、收藏。显隐与顺序在「详情页按钮」设置页里调。
     */
    enum class DetailPageButton(val key: String, val label: String) {
        REFRESH_DETAIL("refresh_detail", "刷新详情"),
        REFRESH_PLAY("refresh_play", "刷新播放地址"),
        DANMAKU_SEARCH("danmaku_search", "弹幕搜索"),
        DANMAKU_TOGGLE("danmaku_toggle", "弹幕开关"),
        FAVORITE("favorite", "收藏"),
    }

    private val detailPageHiddenState = mutableStateOf(
        Hawk.get(KEY_DETAIL_PAGE_HIDDEN, "").split(",").filter { it.isNotBlank() }.toSet()
    )

    fun detailPageVisible(button: DetailPageButton): Boolean =
        button.key !in detailPageHiddenState.value

    fun setDetailPageVisible(button: DetailPageButton, visible: Boolean) {
        val next = if (visible) {
            detailPageHiddenState.value - button.key
        } else {
            detailPageHiddenState.value + button.key
        }
        detailPageHiddenState.value = next
        Hawk.put(KEY_DETAIL_PAGE_HIDDEN, next.joinToString(","))
    }

    private val detailPageOrderState = mutableStateOf(
        Hawk.get(KEY_DETAIL_PAGE_ORDER, "").split(",").mapNotNull { key ->
            DetailPageButton.entries.firstOrNull { it.key == key }
        }.let { saved -> saved + DetailPageButton.entries.filter { it !in saved } }
    )

    /** 详情页页面按钮的当前顺序（设置页排序用） */
    fun detailPageOrder(): List<DetailPageButton> = detailPageOrderState.value

    fun setDetailPageOrder(order: List<DetailPageButton>) {
        val full = order + DetailPageButton.entries.filter { it !in order }
        detailPageOrderState.value = full
        Hawk.put(KEY_DETAIL_PAGE_ORDER, full.joinToString(",") { it.key })
    }

    /** 详情页页签行按用户顺序排、只留显示的 */
    fun detailPageButtons(): List<DetailPageButton> =
        detailPageOrderState.value.filter { detailPageVisible(it) }

    // 旧存档里左上区（tl）已删除：解析不到就丢弃，该按钮回自己的默认区
    private val chromeZonesState = mutableStateOf(
        Hawk.get(KEY_CHROME_ZONES, "").split(",").mapNotNull { entry ->
            val parts = entry.split("=")
            if (parts.size != 2) return@mapNotNull null
            val button = ChromeButton.entries.firstOrNull { it.key == parts[0] } ?: return@mapNotNull null
            val zone = ChromeZone.entries.firstOrNull { it.key == parts[1] } ?: return@mapNotNull null
            button to zone
        }.toMap()
    )

    /** 按钮当前所在分区，没拖动过用默认分区 */
    fun chromeZone(button: ChromeButton): ChromeZone =
        chromeZonesState.value[button] ?: button.defaultZone

    /** 某区全部按钮，按用户拖动顺序（设置页分组与全屏角落行共用） */
    fun chromeZoneButtons(zone: ChromeZone): List<ChromeButton> =
        chromeOrderState.value.filter { chromeZone(it) == zone }

    fun setChromeZone(button: ChromeButton, zone: ChromeZone) {
        val next = chromeZonesState.value + (button to zone)
        chromeZonesState.value = next
        Hawk.put(KEY_CHROME_ZONES, next.entries.joinToString(",") { "${it.key.key}=${it.value.key}" })
    }

    /** 播放参数 OSD 的每一行，逐项独立开关（像紫映）；defaultOn 是首次打开时默认显示的行 */
    enum class ParamRow(val key: String, val label: String, val defaultOn: Boolean) {
        RESOLUTION("resolution", "分辨率", true),
        FRAME_RATE("frame_rate", "帧率", true),
        REFRESH_RATE("refresh_rate", "屏幕刷新率", true),
        BITRATE("bitrate", "码率", true),
        // 单独码率默认关：声明值优先，混流无分离声明时按轨实测兜底，都没有显示未知
        VIDEO_BITRATE("video_bitrate", "视频码率", false),
        AUDIO_BITRATE("audio_bitrate", "音频码率", false),
        VIDEO_CODEC("video_codec", "视频编码", true),
        DECODE_MODE("decode_mode", "解码方式", true),
        AUDIO_CODEC("audio_codec", "音频编码", false),
        AUDIO_SPEC("audio_spec", "音频规格", false),
        VIDEO_DECODER("video_decoder", "视频解码器", false),
        AUDIO_DECODER("audio_decoder", "音频解码器", false),
        BUFFERED("buffered", "缓冲时长", true),
        NETWORK("network", "网速", true),
        TRAFFIC("traffic", "本次流量", true),
        PLAYED_TIME("played_time", "此次播放时间", true),
        POSITION("position", "播放进度", false),
        SPEED("speed", "倍速", false),
        DROPPED("dropped", "丢帧", false),
        RENDER_FPS("render_fps", "渲染帧率", false),
        COLOR("color", "色彩信息", false),
        VIDEO_TRACK("video_track", "视轨", false),
        AUDIO_TRACK("audio_track", "音轨", false),
        SUBTITLE("subtitle", "字幕", false),
        STATE("state", "播放状态", false),
        STARTUP("startup", "起播", false),
    }

    private val paramsOnState = mutableStateOf(Hawk.get(KEY_PARAMS_ON, true))

    /** 播放参数总开关；关掉整块不显示，逐行选择保留 */
    var paramsOsdOn: Boolean
        get() = paramsOnState.value
        set(value) {
            paramsOnState.value = value
            Hawk.put(KEY_PARAMS_ON, value)
        }

    /** 播放参数分两套设置：详情小窗与全屏各一份字号/行开关/排序/位置；总开关共用 */
    enum class ParamsSurface(val key: String, val label: String) {
        INLINE("inline", "详情小窗"),
        FULLSCREEN("fullscreen", "全屏"),
    }

    // 老设置迁移：某套还没有自己的键时，用旧单套的值播种（行开关/排序/位置/字号
    // 都一样），两套初始与升级前完全一致；改动时才写新键，旧键从此不再读。
    // 字号旧值是与「屏显」共用的 OSD_FONT，播种后参数字号与屏显字号分开。
    private fun loadLegacyParamsShown(): Set<String> {
        val stored = Hawk.get<String?>(KEY_PARAMS_SHOWN, null)
            ?.split(",")?.filter { it.isNotBlank() }?.toSet()
            ?: return ParamRow.entries.filter { it.defaultOn }.map { it.key }.toSet()
        // 老用户已保存过显示行时，新行（解码方式、本次流量）首次升级补入默认显示；
        // 用户之后在设置里关掉会写迁移标记，不会每次启动又被加回来。
        var shown = stored
        if (!Hawk.get(KEY_PARAMS_DECODE_MODE_MIGRATED, false)) shown += ParamRow.DECODE_MODE.key
        if (!Hawk.get(KEY_PARAMS_TRAFFIC_MIGRATED, false)) shown += ParamRow.TRAFFIC.key
        if (!Hawk.get(KEY_PARAMS_PLAYED_TIME_MIGRATED, false)) shown += ParamRow.PLAYED_TIME.key
        if (!Hawk.get(KEY_PARAMS_REFRESH_RATE_MIGRATED, false)) shown += ParamRow.REFRESH_RATE.key
        return shown
    }

    private fun loadParamsShown(surface: ParamsSurface): Set<String> {
        val stored = Hawk.get<String?>(keyParamsShown(surface), null)
            ?: return loadLegacyParamsShown()
        var shown = stored.split(",").filter { it.isNotBlank() }.toSet()
        if (!Hawk.get(KEY_PARAMS_PLAYED_TIME_MIGRATED, false)) shown += ParamRow.PLAYED_TIME.key
        if (!Hawk.get(KEY_PARAMS_REFRESH_RATE_MIGRATED, false)) shown += ParamRow.REFRESH_RATE.key
        return shown
    }

    private val paramsShownStates = ParamsSurface.entries.associateWith {
        mutableStateOf(loadParamsShown(it))
    }

    fun paramRowVisible(surface: ParamsSurface, row: ParamRow): Boolean =
        row.key in paramsShownStates.getValue(surface).value

    fun setParamRowVisible(surface: ParamsSurface, row: ParamRow, visible: Boolean) {
        val state = paramsShownStates.getValue(surface)
        val next = if (visible) state.value + row.key else state.value - row.key
        state.value = next
        Hawk.put(keyParamsShown(surface), next.joinToString(","))
        Hawk.put(KEY_PARAMS_DECODE_MODE_MIGRATED, true)
        Hawk.put(KEY_PARAMS_TRAFFIC_MIGRATED, true)
        Hawk.put(KEY_PARAMS_PLAYED_TIME_MIGRATED, true)
        Hawk.put(KEY_PARAMS_REFRESH_RATE_MIGRATED, true)
    }

    /** 播放参数各行顺序，与逐行开关独立保存；没存过用旧单套顺序播种，新行自动补入（本次流量补在网速后、视频/音频码率补在码率后，其余末尾） */
    private fun loadParamsOrder(surface: ParamsSurface): List<ParamRow> {
        val raw = Hawk.get<String?>(keyParamsOrder(surface), null)
            ?: Hawk.get(KEY_PARAMS_ORDER, "")
        return raw.split(",").mapNotNull { key ->
            ParamRow.entries.firstOrNull { it.key == key }
        }.distinct().let { saved ->
            val missing = ParamRow.entries.filter { it !in saved }
            val withRefreshRate = if (ParamRow.REFRESH_RATE in missing && ParamRow.FRAME_RATE in saved) {
                saved.toMutableList().apply { add(indexOf(ParamRow.FRAME_RATE) + 1, ParamRow.REFRESH_RATE) }
            } else saved
            val withTraffic = if (ParamRow.TRAFFIC in missing && ParamRow.NETWORK in saved) {
                withRefreshRate.toMutableList().apply { add(indexOf(ParamRow.NETWORK) + 1, ParamRow.TRAFFIC) }
            } else withRefreshRate
            val withPlayedTime = if (ParamRow.PLAYED_TIME in missing && ParamRow.TRAFFIC in withTraffic) {
                withTraffic.toMutableList().apply {
                    add(indexOf(ParamRow.TRAFFIC) + 1, ParamRow.PLAYED_TIME)
                }
            } else withTraffic
            val missingBitrates = listOf(ParamRow.VIDEO_BITRATE, ParamRow.AUDIO_BITRATE)
                .filter { it in missing }
            val withBitrates = if (missingBitrates.isNotEmpty() && ParamRow.BITRATE in withPlayedTime) {
                withPlayedTime.toMutableList().apply {
                    addAll(indexOf(ParamRow.BITRATE) + 1, missingBitrates)
                }
            } else withPlayedTime
            withBitrates + missing.filter { it !in withBitrates }
        }
    }

    private val paramsOrderStates = ParamsSurface.entries.associateWith {
        mutableStateOf(loadParamsOrder(it))
    }

    fun paramRowOrder(surface: ParamsSurface): List<ParamRow> =
        paramsOrderStates.getValue(surface).value

    fun setParamRowOrder(surface: ParamsSurface, order: List<ParamRow>) {
        val full = order + ParamRow.entries.filter { it !in order }
        paramsOrderStates.getValue(surface).value = full
        Hawk.put(keyParamsOrder(surface), full.joinToString(",") { it.key })
    }

    /** 播放参数屏显锚定的角落；默认左上（原固定位置） */
    enum class ParamsOsdPosition(val key: String, val label: String) {
        TOP_LEFT("tl", "左上"),
        TOP_RIGHT("tr", "右上"),
        BOTTOM_LEFT("bl", "左下"),
        BOTTOM_RIGHT("br", "右下"),
    }

    private fun loadParamsPosition(surface: ParamsSurface): ParamsOsdPosition {
        val raw = Hawk.get<String?>(keyParamsPosition(surface), null)
            ?: Hawk.get(KEY_PARAMS_POSITION, "")
        return ParamsOsdPosition.entries.firstOrNull { it.key == raw }
            ?: ParamsOsdPosition.TOP_LEFT
    }

    private val paramsPositionStates = ParamsSurface.entries.associateWith {
        mutableStateOf(loadParamsPosition(it))
    }

    fun paramsOsdPosition(surface: ParamsSurface): ParamsOsdPosition =
        paramsPositionStates.getValue(surface).value

    fun setParamsOsdPosition(surface: ParamsSurface, value: ParamsOsdPosition) {
        paramsPositionStates.getValue(surface).value = value
        Hawk.put(keyParamsPosition(surface), value.key)
    }

    /** 参数字号（8~24，渲染时实际字号减 1，与分开前一致）；没存过用旧共用字号播种 */
    private fun loadParamsFont(surface: ParamsSurface): Int =
        (Hawk.get<Int?>(keyParamsFont(surface), null)
            ?: Hawk.get<Int>(HawkKeys.OSD_FONT, 12)).coerceIn(8, 24)

    private val paramsFontStates = ParamsSurface.entries.associateWith {
        mutableStateOf(loadParamsFont(it))
    }

    fun paramsFontSize(surface: ParamsSurface): Int =
        paramsFontStates.getValue(surface).value

    fun setParamsFontSize(surface: ParamsSurface, size: Int) {
        val value = size.coerceIn(8, 24)
        paramsFontStates.getValue(surface).value = value
        Hawk.put(keyParamsFont(surface), value)
    }

    /** 更多设置「屏显」四项各自锚定的角落；同角多项按标题/时间/进度/网速固定顺序堆叠。与播放参数位置独立。 */
    enum class OsdCorner(val key: String, val label: String) {
        TOP_LEFT("tl", "左上"),
        TOP_RIGHT("tr", "右上"),
        BOTTOM_LEFT("bl", "左下"),
        BOTTOM_RIGHT("br", "右下"),
    }

    /** 屏显四项；defaultCorner 是原四角分散布局里各自的角（标题左上/时间右上/进度左下/网速右下） */
    enum class OsdItem(val key: String, val label: String, val defaultCorner: OsdCorner) {
        TITLE("title", "标题", OsdCorner.TOP_LEFT),
        TIME("time", "时间", OsdCorner.TOP_RIGHT),
        PROGRESS("progress", "进度", OsdCorner.BOTTOM_LEFT),
        SPEED("speed", "网速", OsdCorner.BOTTOM_RIGHT),
    }

    // 首次升级还没有逐项位置键时，从旧的全局屏显位置播种：四角分散（或没存过）
    // 各回默认角，旧单角则四项同角；播种只在内存里，改动时才写新键。
    private val osdItemPositionsState = mutableStateOf(loadOsdItemPositions())

    private fun loadOsdItemPositions(): Map<OsdItem, OsdCorner> {
        val stored = Hawk.get<String?>(KEY_OSD_ITEM_POSITIONS, null)
        if (stored != null) {
            return stored.split(",").mapNotNull { entry ->
                val parts = entry.split("=")
                if (parts.size != 2) return@mapNotNull null
                val item = OsdItem.entries.firstOrNull { it.key == parts[0] } ?: return@mapNotNull null
                val corner = OsdCorner.entries.firstOrNull { it.key == parts[1] } ?: return@mapNotNull null
                item to corner
            }.toMap()
        }
        val legacy = OsdCorner.entries.firstOrNull { it.key == Hawk.get(KEY_OSD_POSITION, "") }
            ?: return emptyMap()
        return OsdItem.entries.associateWith { legacy }
    }

    /** 某项当前所在角落，没单独设过用默认角 */
    fun osdItemCorner(item: OsdItem): OsdCorner =
        osdItemPositionsState.value[item] ?: item.defaultCorner

    fun setOsdItemCorner(item: OsdItem, corner: OsdCorner) {
        // 写全四项，把迁移播种的结果一并落盘，之后不再看旧全局键
        val next = OsdItem.entries.associateWith { if (it == item) corner else osdItemCorner(it) }
        osdItemPositionsState.value = next
        Hawk.put(KEY_OSD_ITEM_POSITIONS, next.entries.joinToString(",") { "${it.key.key}=${it.value.key}" })
    }

    /** 0 TextureView，1 SurfaceView（默认） */
    var render: Int
        get() = Hawk.get(HawkConfig.PLAY_RENDER, 1)
        set(value) { Hawk.put(HawkConfig.PLAY_RENDER, value) }

    /** VideoView.SCREEN_SCALE_* */
    var scale: Int
        get() = Hawk.get(HawkConfig.PLAY_SCALE, 0)
        set(value) { Hawk.put(HawkConfig.PLAY_SCALE, value) }

    /** 0 自动，1 硬解（旧存档「系统解码」落到这里），2 软解（系统软件解码器） */
    var videoDecode: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.VIDEO_DECODE_KEY, 0).coerceIn(0, 2)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.VIDEO_DECODE_KEY, value.coerceIn(0, 2)) }

    var audioDecode: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.AUDIO_DECODE_KEY, 0).coerceIn(0, 1)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.AUDIO_DECODE_KEY, value.coerceIn(0, 1)) }

    /** 缓冲：起播攒够多少毫秒开播 */
    var bufferStartMs: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_START_KEY, 1_000).coerceIn(500, 5_000)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_START_KEY, value.coerceIn(500, 5_000)) }

    /** 缓冲：卡顿后攒够多少毫秒恢复 */
    var bufferRebufferMs: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_REBUFFER_KEY, 2_000).coerceIn(500, 10_000)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_REBUFFER_KEY, value.coerceIn(500, 10_000)) }

    /** 缓冲：向前缓冲上限毫秒（下限取一半） */
    var bufferForwardMs: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_KEY, 50_000).coerceIn(10_000, 180_000)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_KEY, value.coerceIn(10_000, 180_000)) }

    /** 缓冲：已播数据保留毫秒 */
    var bufferBackMs: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_BACK_KEY, 30_000).coerceIn(0, 60_000)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_BACK_KEY, value.coerceIn(0, 60_000)) }

    /** 向前缓冲是否手填上下限（关=滑杆档位，下限取上限一半） */
    var bufferForwardCustom: Boolean
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_CUSTOM_KEY, false)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_CUSTOM_KEY, value) }

    /** 向前缓冲下限毫秒（1~300 秒） */
    var bufferForwardMinMs: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_MIN_KEY, 25_000).coerceIn(1_000, 300_000)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_MIN_KEY, value.coerceIn(1_000, 300_000)) }

    /** 向前缓冲上限毫秒（2~600 秒） */
    var bufferForwardMaxMs: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_MAX_KEY, 50_000).coerceIn(2_000, 600_000)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_MAX_KEY, value.coerceIn(2_000, 600_000)) }

    /** 缓冲：内存占用上限 MB，0 不限（默认，保持原行为）；档位 32/64/128/256/512 */
    var bufferMemoryMb: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_MEMORY_KEY, 0)
            .let { if (it in listOf(0, 32, 64, 128, 256, 512)) it else 0 }
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_MEMORY_KEY, value) }

    /** 自定义缓冲优先级：0 时间优先（默认），1 内存优先 */
    var bufferPriority: Int
        get() = Hawk.get(com.github.tvbox.osc.player.ExoPlayer.BUFFER_PRIORITY_KEY, 0).coerceIn(0, 1)
        set(value) { Hawk.put(com.github.tvbox.osc.player.ExoPlayer.BUFFER_PRIORITY_KEY, value.coerceIn(0, 1)) }

    var autoPip: Boolean
        get() = Hawk.get(KEY_AUTO_PIP, false)
        set(value) { Hawk.put(KEY_AUTO_PIP, value) }

    var pipActions: Boolean
        get() = Hawk.get(KEY_PIP_ACTIONS, true)
        set(value) { Hawk.put(KEY_PIP_ACTIONS, value) }

    var pipHideDanmaku: Boolean
        get() = Hawk.get(KEY_PIP_HIDE_DANMAKU, true)
        set(value) { Hawk.put(KEY_PIP_HIDE_DANMAKU, value) }

    /** 与播放器「更多设置 → 后台播放」是同一个开关 */
    private val backgroundPlayState = mutableStateOf(Hawk.get(KEY_BG_PLAY, false))
    var backgroundPlay: Boolean
        get() = backgroundPlayState.value
        set(value) {
            backgroundPlayState.value = value
            Hawk.put(KEY_BG_PLAY, value)
        }

    var audioFocus: Boolean
        get() = Hawk.get(KEY_AUDIO_FOCUS, true)
        set(value) { Hawk.put(KEY_AUDIO_FOCUS, value) }

    var noisyPause: Boolean
        get() = Hawk.get(KEY_NOISY_PAUSE, true)
        set(value) { Hawk.put(KEY_NOISY_PAUSE, value) }

    /** 首页/搜索/收藏进详情页自动起播；关掉只铺封面，点播放键才播。不管历史入口 */
    var autoPlay: Boolean
        get() = Hawk.get(KEY_AUTO_PLAY, true)
        set(value) { Hawk.put(KEY_AUTO_PLAY, value) }

    /** 从播放历史点进自动续播；与 autoPlay 互不干扰，默认开保持原行为 */
    var historyAutoPlay: Boolean
        get() = Hawk.get(KEY_HISTORY_AUTO_PLAY, true)
        set(value) { Hawk.put(KEY_HISTORY_AUTO_PLAY, value) }

    /** 起播准备期间用封面垫底；关掉是黑底加加载圈 */
    var playerBackground: Boolean
        get() = Hawk.get(KEY_PLAYER_BG, true)
        set(value) { Hawk.put(KEY_PLAYER_BG, value) }

    var autoNext: Boolean
        get() = Hawk.get(KEY_AUTO_NEXT, true)
        set(value) { Hawk.put(KEY_AUTO_NEXT, value) }

    var resumeProgress: Boolean
        get() = Hawk.get(KEY_RESUME_PROGRESS, true)
        set(value) { Hawk.put(KEY_RESUME_PROGRESS, value) }

    var rememberSpeed: Boolean
        get() = Hawk.get(KEY_REMEMBER_SPEED, true)
        set(value) { Hawk.put(KEY_REMEMBER_SPEED, value) }

    var autoFullscreen: Boolean
        get() = Hawk.get(KEY_AUTO_FULLSCREEN, false)
        set(value) { Hawk.put(KEY_AUTO_FULLSCREEN, value) }

    internal var fullscreenOrientation: FullscreenOrientation
        get() {
            val saved = Hawk.get<String?>(KEY_FULLSCREEN_ORIENTATION, null)
            return FullscreenOrientation.entries.firstOrNull { it.name == saved } ?: FullscreenOrientation.AUTO
        }
        set(value) { Hawk.put(KEY_FULLSCREEN_ORIENTATION, value.name) }

    var cellularHint: Boolean
        get() = Hawk.get(KEY_CELLULAR_HINT, true)
        set(value) { Hawk.put(KEY_CELLULAR_HINT, value) }

    /** 弹幕加载、搜索、连接等提示是否弹 toast */
    var danmakuToast: Boolean
        get() = Hawk.get(KEY_DANMAKU_TOAST, true)
        set(value) { Hawk.put(KEY_DANMAKU_TOAST, value) }

    /** 0 播放/暂停，1 左右两侧快退快进、中间播放/暂停 */
    var doubleTap: Int
        get() = Hawk.get(KEY_DOUBLE_TAP, 0)
        set(value) { Hawk.put(KEY_DOUBLE_TAP, value) }

    /** 快进快退步长，秒 */
    var seekStep: Int
        get() = Hawk.get(KEY_SEEK_STEP, 10)
        set(value) { Hawk.put(KEY_SEEK_STEP, value) }

    var longPressSpeed: Float
        get() = Hawk.get(KEY_LONG_PRESS_SPEED, 3f)
        set(value) { Hawk.put(KEY_LONG_PRESS_SPEED, value) }

    var gestureSeek: Boolean
        get() = Hawk.get(KEY_GESTURE_SEEK, true)
        set(value) { Hawk.put(KEY_GESTURE_SEEK, value) }

    var gestureLevel: Boolean
        get() = Hawk.get(KEY_GESTURE_LEVEL, true)
        set(value) { Hawk.put(KEY_GESTURE_LEVEL, value) }

    fun reset() {
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.VIDEO_DECODE_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.AUDIO_DECODE_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_START_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_REBUFFER_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_BACK_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_MEMORY_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_PRIORITY_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_CUSTOM_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_MIN_KEY)
        Hawk.delete(com.github.tvbox.osc.player.ExoPlayer.BUFFER_FORWARD_MAX_KEY)
        listOf(
            HawkConfig.PLAY_SCALE,
            KEY_AUTO_PIP, KEY_PIP_ACTIONS, KEY_PIP_HIDE_DANMAKU, KEY_BG_PLAY, KEY_AUDIO_FOCUS,
            KEY_NOISY_PAUSE, KEY_AUTO_PLAY, KEY_HISTORY_AUTO_PLAY, KEY_PLAYER_BG, KEY_AUTO_NEXT,
            KEY_RESUME_PROGRESS, KEY_REMEMBER_SPEED,
            KEY_AUTO_FULLSCREEN, KEY_FULLSCREEN_ORIENTATION, KEY_CELLULAR_HINT, KEY_DOUBLE_TAP, KEY_SEEK_STEP,
            KEY_LONG_PRESS_SPEED, KEY_GESTURE_SEEK, KEY_GESTURE_LEVEL,
            // 集号匹配总开关回默认开；自定义集号规则不在播放设置重置范围，不删
            HawkKeys.EPISODE_MATCH, KEY_CHROME_HIDDEN, KEY_CHROME_ORDER, KEY_CHROME_ZONES, KEY_CHROME_TEXT_LABELS,
            KEY_DETAIL_CHROME_HIDDEN, KEY_DETAIL_CHROME_ORDER, KEY_DETAIL_PAGE_HIDDEN, KEY_DETAIL_PAGE_ORDER,
            KEY_CHROME_CENTER_DP, KEY_CHROME_TITLE_MARGIN_DP, KEY_CHROME_OPTION_MARGIN_DP,
            KEY_CHROME_BATTERY_MARGIN_DP, KEY_CHROME_PARAMS_MARGIN_DP,
            KEY_PARAMS_ON, KEY_PARAMS_SHOWN, KEY_PARAMS_ORDER, KEY_PARAMS_POSITION, KEY_PARAMS_DECODE_MODE_MIGRATED, KEY_PARAMS_TRAFFIC_MIGRATED, KEY_OSD_POSITION, KEY_OSD_ITEM_POSITIONS,
            *ParamsSurface.entries.flatMap {
                listOf(keyParamsShown(it), keyParamsOrder(it), keyParamsPosition(it), keyParamsFont(it))
            }.toTypedArray(),
        ).forEach { Hawk.delete(it) }
        backgroundPlayState.value = false
        chromeHiddenState.value = emptySet()
        chromeTextLabelsState.value = false
        chromeCenterDpState.value = 20
        chromeTitleMarginDpState.value = 16
        chromeOptionMarginDpState.value = 16
        chromeBatteryMarginDpState.value = 16
        chromeParamsMarginDpState.value = 16
        chromeOrderState.value = chromeDefaultOrder
        chromeZonesState.value = emptyMap()
        detailChromeHiddenState.value = emptySet()
        detailChromeOrderState.value = detailChromeButtons
        detailPageHiddenState.value = emptySet()
        detailPageOrderState.value = DetailPageButton.entries
        paramsOnState.value = true
        // 两套都回默认：行开关/排序/位置回出厂，字号回旧共用字号播种值
        // （屏显字号 OSD_FONT 本身不在播放设置重置范围内，与分开前一致）
        ParamsSurface.entries.forEach { surface ->
            paramsShownStates.getValue(surface).value =
                ParamRow.entries.filter { it.defaultOn }.map { it.key }.toSet()
            paramsOrderStates.getValue(surface).value = ParamRow.entries
            paramsPositionStates.getValue(surface).value = ParamsOsdPosition.TOP_LEFT
            paramsFontStates.getValue(surface).value =
                Hawk.get<Int>(HawkKeys.OSD_FONT, 12).coerceIn(8, 24)
        }
        osdItemPositionsState.value = emptyMap()
        render = 1
    }
}
