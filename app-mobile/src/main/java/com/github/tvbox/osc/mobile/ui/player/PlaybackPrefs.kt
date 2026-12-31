package com.github.tvbox.osc.mobile.ui.player

import androidx.compose.runtime.mutableStateOf
import com.github.tvbox.osc.mobile.data.EpisodeNumber
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings

/**
 * 设置 → 播放设置 的全部开关。键名、默认值、范围在注册表 [Settings] 登记，
 * 这里只留带内存状态的排布类设置与属性门面。播放器每次起播读取，改完下次起播生效。
 */
object PlaybackPrefs {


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
        Prefs.get(Settings.CHROME_HIDDEN).split(",").filter { it.isNotBlank() }.toSet()
    )

    fun chromeVisible(button: ChromeButton): Boolean = button.key !in chromeHiddenState.value

    private val chromeTextLabelsState = mutableStateOf(Prefs.get(Settings.CHROME_TEXT_LABELS))

    /** 播放界面选项按钮显示文字不显示图标；播放/暂停、上下集等走带键仍是图标 */
    var chromeTextLabels: Boolean
        get() = chromeTextLabelsState.value
        set(value) {
            chromeTextLabelsState.value = value
            Prefs.put(Settings.CHROME_TEXT_LABELS, value)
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
        Prefs.get(Settings.CHROME_CENTER_DP)
    )
    var chromeCenterDistanceDp: Int
        get() = chromeCenterDpState.value
        set(value) {
            val v = Settings.CHROME_CENTER_DP.clamp(value)
            chromeCenterDpState.value = v
            Prefs.put(Settings.CHROME_CENTER_DP, v)
        }

    private val chromeTitleMarginDpState = mutableStateOf(
        Prefs.get(Settings.CHROME_TITLE_MARGIN_DP)
    )
    var chromeTitleMarginDp: Int
        get() = chromeTitleMarginDpState.value
        set(value) {
            val v = Settings.CHROME_TITLE_MARGIN_DP.clamp(value)
            chromeTitleMarginDpState.value = v
            Prefs.put(Settings.CHROME_TITLE_MARGIN_DP, v)
        }

    private val chromeOptionMarginDpState = mutableStateOf(
        Prefs.get(Settings.CHROME_OPTION_MARGIN_DP)
    )
    var chromeOptionMarginDp: Int
        get() = chromeOptionMarginDpState.value
        set(value) {
            val v = Settings.CHROME_OPTION_MARGIN_DP.clamp(value)
            chromeOptionMarginDpState.value = v
            Prefs.put(Settings.CHROME_OPTION_MARGIN_DP, v)
        }

    private val chromeBatteryMarginDpState = mutableStateOf(
        Prefs.get(Settings.CHROME_BATTERY_MARGIN_DP)
    )
    var chromeBatteryMarginDp: Int
        get() = chromeBatteryMarginDpState.value
        set(value) {
            val v = Settings.CHROME_BATTERY_MARGIN_DP.clamp(value)
            chromeBatteryMarginDpState.value = v
            Prefs.put(Settings.CHROME_BATTERY_MARGIN_DP, v)
        }

    private val chromeParamsMarginDpState = mutableStateOf(
        Prefs.get(Settings.CHROME_PARAMS_MARGIN_DP)
    )
    var chromeParamsMarginDp: Int
        get() = chromeParamsMarginDpState.value
        set(value) {
            val v = Settings.CHROME_PARAMS_MARGIN_DP.clamp(value)
            chromeParamsMarginDpState.value = v
            Prefs.put(Settings.CHROME_PARAMS_MARGIN_DP, v)
        }

    fun setChromeVisible(button: ChromeButton, visible: Boolean) {
        val next = if (visible) chromeHiddenState.value - button.key else chromeHiddenState.value + button.key
        chromeHiddenState.value = next
        Prefs.put(Settings.CHROME_HIDDEN, next.joinToString(","))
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
        Prefs.get(Settings.CHROME_ORDER).split(",").mapNotNull { key ->
            ChromeButton.entries.firstOrNull { it.key == key }
        }.let { saved -> saved + chromeDefaultOrder.filter { it !in saved } }
    )

    /** 全部按钮的当前顺序（设置页拖动排序用） */
    fun chromeOrder(): List<ChromeButton> = chromeOrderState.value

    fun setChromeOrder(order: List<ChromeButton>) {
        val full = order + chromeDefaultOrder.filter { it !in order }
        chromeOrderState.value = full
        Prefs.put(Settings.CHROME_ORDER, full.joinToString(",") { it.key })
    }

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
        Prefs.get(Settings.DETAIL_CHROME_HIDDEN)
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
        Prefs.put(Settings.DETAIL_CHROME_HIDDEN, next.joinToString(","))
    }

    private val detailChromeOrderState = mutableStateOf(
        Prefs.get(Settings.DETAIL_CHROME_ORDER)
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
        Prefs.put(Settings.DETAIL_CHROME_ORDER, full.joinToString(",") { it.key })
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
        Prefs.get(Settings.DETAIL_PAGE_HIDDEN).split(",").filter { it.isNotBlank() }.toSet()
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
        Prefs.put(Settings.DETAIL_PAGE_HIDDEN, next.joinToString(","))
    }

    private val detailPageOrderState = mutableStateOf(
        Prefs.get(Settings.DETAIL_PAGE_ORDER).split(",").mapNotNull { key ->
            DetailPageButton.entries.firstOrNull { it.key == key }
        }.let { saved -> saved + DetailPageButton.entries.filter { it !in saved } }
    )

    /** 详情页页面按钮的当前顺序（设置页排序用） */
    fun detailPageOrder(): List<DetailPageButton> = detailPageOrderState.value

    fun setDetailPageOrder(order: List<DetailPageButton>) {
        val full = order + DetailPageButton.entries.filter { it !in order }
        detailPageOrderState.value = full
        Prefs.put(Settings.DETAIL_PAGE_ORDER, full.joinToString(",") { it.key })
    }

    /** 详情页页签行按用户顺序排、只留显示的 */
    fun detailPageButtons(): List<DetailPageButton> =
        detailPageOrderState.value.filter { detailPageVisible(it) }

    // 旧存档里左上区（tl）已删除：解析不到就丢弃，该按钮回自己的默认区
    private val chromeZonesState = mutableStateOf(
        Prefs.get(Settings.CHROME_ZONES).split(",").mapNotNull { entry ->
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
        Prefs.put(Settings.CHROME_ZONES, next.entries.joinToString(",") { "${it.key.key}=${it.value.key}" })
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

    private val paramsOnState = mutableStateOf(Prefs.get(Settings.PARAMS_OSD_ON))

    /** 播放参数总开关；关掉整块不显示，逐行选择保留 */
    var paramsOsdOn: Boolean
        get() = paramsOnState.value
        set(value) {
            paramsOnState.value = value
            Prefs.put(Settings.PARAMS_OSD_ON, value)
        }

    /** 播放参数分两套设置：详情小窗与全屏各一份字号/行开关/排序/位置；总开关共用 */
    enum class ParamsSurface(val key: String, val label: String) {
        INLINE("inline", "详情小窗"),
        FULLSCREEN("fullscreen", "全屏"),
    }

    // 两套参数各自的注册表项（旧单套键只作播种，见 Settings 的 *_LEGACY）
    private fun paramsShownSetting(surface: ParamsSurface): Setting<String> = when (surface) {
        ParamsSurface.INLINE -> Settings.PARAMS_OSD_SHOWN_INLINE
        ParamsSurface.FULLSCREEN -> Settings.PARAMS_OSD_SHOWN_FULLSCREEN
    }

    private fun paramsOrderSetting(surface: ParamsSurface): Setting<String> = when (surface) {
        ParamsSurface.INLINE -> Settings.PARAMS_OSD_ORDER_INLINE
        ParamsSurface.FULLSCREEN -> Settings.PARAMS_OSD_ORDER_FULLSCREEN
    }

    private fun paramsPositionSetting(surface: ParamsSurface): Setting<String> = when (surface) {
        ParamsSurface.INLINE -> Settings.PARAMS_OSD_POSITION_INLINE
        ParamsSurface.FULLSCREEN -> Settings.PARAMS_OSD_POSITION_FULLSCREEN
    }

    private fun paramsFontSetting(surface: ParamsSurface): Setting<Int> = when (surface) {
        ParamsSurface.INLINE -> Settings.PARAMS_OSD_FONT_INLINE
        ParamsSurface.FULLSCREEN -> Settings.PARAMS_OSD_FONT_FULLSCREEN
    }

    // 老设置迁移：某套还没有自己的键时，用旧单套的值播种（行开关/排序/位置/字号
    // 都一样），两套初始与升级前完全一致；改动时才写新键，旧键从此不再读。
    // 字号旧值是与「屏显」共用的 OSD_FONT，播种后参数字号与屏显字号分开。
    private fun loadLegacyParamsShown(): Set<String> {
        val stored = Prefs.get(Settings.PARAMS_OSD_SHOWN_LEGACY)
            ?.split(",")?.filter { it.isNotBlank() }?.toSet()
            ?: return ParamRow.entries.filter { it.defaultOn }.map { it.key }.toSet()
        // 老用户已保存过显示行时，新行（解码方式、本次流量）首次升级补入默认显示；
        // 用户之后在设置里关掉会写迁移标记，不会每次启动又被加回来。
        var shown = stored
        if (!Prefs.get(Settings.PARAMS_DECODE_MODE_MIGRATED)) shown += ParamRow.DECODE_MODE.key
        if (!Prefs.get(Settings.PARAMS_TRAFFIC_MIGRATED)) shown += ParamRow.TRAFFIC.key
        if (!Prefs.get(Settings.PARAMS_PLAYED_TIME_MIGRATED)) shown += ParamRow.PLAYED_TIME.key
        if (!Prefs.get(Settings.PARAMS_REFRESH_RATE_MIGRATED)) shown += ParamRow.REFRESH_RATE.key
        return shown
    }

    private fun loadParamsShown(surface: ParamsSurface): Set<String> {
        val stored = Prefs.get(paramsShownSetting(surface))
            ?: return loadLegacyParamsShown()
        var shown = stored.split(",").filter { it.isNotBlank() }.toSet()
        if (!Prefs.get(Settings.PARAMS_PLAYED_TIME_MIGRATED)) shown += ParamRow.PLAYED_TIME.key
        if (!Prefs.get(Settings.PARAMS_REFRESH_RATE_MIGRATED)) shown += ParamRow.REFRESH_RATE.key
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
        Prefs.put(paramsShownSetting(surface), next.joinToString(","))
        Prefs.put(Settings.PARAMS_DECODE_MODE_MIGRATED, true)
        Prefs.put(Settings.PARAMS_TRAFFIC_MIGRATED, true)
        Prefs.put(Settings.PARAMS_PLAYED_TIME_MIGRATED, true)
        Prefs.put(Settings.PARAMS_REFRESH_RATE_MIGRATED, true)
    }

    /** 播放参数各行顺序，与逐行开关独立保存；没存过用旧单套顺序播种，新行自动补入（本次流量补在网速后、视频/音频码率补在码率后，其余末尾） */
    private fun loadParamsOrder(surface: ParamsSurface): List<ParamRow> {
        val raw = Prefs.get(paramsOrderSetting(surface))
            ?: Prefs.get(Settings.PARAMS_OSD_ORDER_LEGACY)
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
        Prefs.put(paramsOrderSetting(surface), full.joinToString(",") { it.key })
    }

    /** 播放参数屏显锚定的角落；默认左上（原固定位置） */
    enum class ParamsOsdPosition(val key: String, val label: String) {
        TOP_LEFT("tl", "左上"),
        TOP_RIGHT("tr", "右上"),
        BOTTOM_LEFT("bl", "左下"),
        BOTTOM_RIGHT("br", "右下"),
    }

    private fun loadParamsPosition(surface: ParamsSurface): ParamsOsdPosition {
        val raw = Prefs.get(paramsPositionSetting(surface))
            ?: Prefs.get(Settings.PARAMS_OSD_POSITION_LEGACY)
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
        Prefs.put(paramsPositionSetting(surface), value.key)
    }

    /** 参数字号（8~24，渲染时实际字号减 1，与分开前一致）；没存过用旧共用字号播种 */
    private fun loadParamsFont(surface: ParamsSurface): Int =
        Prefs.get(paramsFontSetting(surface)) ?: Prefs.get(Settings.OSD_FONT)

    private val paramsFontStates = ParamsSurface.entries.associateWith {
        mutableStateOf(loadParamsFont(it))
    }

    fun paramsFontSize(surface: ParamsSurface): Int =
        paramsFontStates.getValue(surface).value

    fun setParamsFontSize(surface: ParamsSurface, size: Int) {
        val value = paramsFontSetting(surface).clamp(size)
        paramsFontStates.getValue(surface).value = value
        Prefs.put(paramsFontSetting(surface), value)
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
        val stored = Prefs.get(Settings.OSD_ITEM_POSITIONS)
        if (stored != null) {
            return stored.split(",").mapNotNull { entry ->
                val parts = entry.split("=")
                if (parts.size != 2) return@mapNotNull null
                val item = OsdItem.entries.firstOrNull { it.key == parts[0] } ?: return@mapNotNull null
                val corner = OsdCorner.entries.firstOrNull { it.key == parts[1] } ?: return@mapNotNull null
                item to corner
            }.toMap()
        }
        val legacy = OsdCorner.entries.firstOrNull { it.key == Prefs.get(Settings.OSD_POSITION_LEGACY) }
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
        Prefs.put(Settings.OSD_ITEM_POSITIONS, next.entries.joinToString(",") { "${it.key.key}=${it.value.key}" })
    }

    /** 0 TextureView，1 SurfaceView（默认） */
    var render: Int
        get() = Prefs.get(Settings.PLAY_RENDER)
        set(value) { Prefs.put(Settings.PLAY_RENDER, value) }

    /** MyVideoView.SCREEN_SCALE_* */
    var scale: Int
        get() = Prefs.get(Settings.PLAY_SCALE)
        set(value) { Prefs.put(Settings.PLAY_SCALE, value) }

    /** 0 自动，1 硬解（旧存档「系统解码」落到这里），2 软解（系统软件解码器） */
    var videoDecode: Int
        get() = Prefs.get(Settings.VIDEO_DECODE)
        set(value) { Prefs.put(Settings.VIDEO_DECODE, value) }

    var audioDecode: Int
        get() = Prefs.get(Settings.AUDIO_DECODE)
        set(value) { Prefs.put(Settings.AUDIO_DECODE, value) }

    /** 缓冲：起播攒够多少毫秒开播 */
    var bufferStartMs: Int
        get() = Prefs.get(Settings.BUFFER_START_MS)
        set(value) { Prefs.put(Settings.BUFFER_START_MS, value) }

    /** 缓冲：卡顿后攒够多少毫秒恢复 */
    var bufferRebufferMs: Int
        get() = Prefs.get(Settings.BUFFER_REBUFFER_MS)
        set(value) { Prefs.put(Settings.BUFFER_REBUFFER_MS, value) }

    /** 缓冲：向前缓冲上限毫秒（下限取一半） */
    var bufferForwardMs: Int
        get() = Prefs.get(Settings.BUFFER_FORWARD_MS)
        set(value) { Prefs.put(Settings.BUFFER_FORWARD_MS, value) }

    /** 缓冲：已播数据保留毫秒 */
    var bufferBackMs: Int
        get() = Prefs.get(Settings.BUFFER_BACK_MS)
        set(value) { Prefs.put(Settings.BUFFER_BACK_MS, value) }

    /** 向前缓冲是否手填上下限（关=滑杆档位，下限取上限一半） */
    var bufferForwardCustom: Boolean
        get() = Prefs.get(Settings.BUFFER_FORWARD_CUSTOM)
        set(value) { Prefs.put(Settings.BUFFER_FORWARD_CUSTOM, value) }

    /** 向前缓冲下限毫秒（1~300 秒） */
    var bufferForwardMinMs: Int
        get() = Prefs.get(Settings.BUFFER_FORWARD_MIN_MS)
        set(value) { Prefs.put(Settings.BUFFER_FORWARD_MIN_MS, value) }

    /** 向前缓冲上限毫秒（2~600 秒） */
    var bufferForwardMaxMs: Int
        get() = Prefs.get(Settings.BUFFER_FORWARD_MAX_MS)
        set(value) { Prefs.put(Settings.BUFFER_FORWARD_MAX_MS, value) }

    /** 缓冲：内存占用上限 MB，0 不限（默认，保持原行为）；档位 32/64/128/256/512 */
    var bufferMemoryMb: Int
        get() = Prefs.get(Settings.BUFFER_MEMORY_MB)
            .let { if (it in listOf(0, 32, 64, 128, 256, 512)) it else 0 }
        set(value) { Prefs.put(Settings.BUFFER_MEMORY_MB, value) }

    /** 自定义缓冲优先级：0 时间优先（默认），1 内存优先 */
    var bufferPriority: Int
        get() = Prefs.get(Settings.BUFFER_PRIORITY)
        set(value) { Prefs.put(Settings.BUFFER_PRIORITY, value) }

    var autoPip: Boolean
        get() = Prefs.get(Settings.AUTO_PIP)
        set(value) { Prefs.put(Settings.AUTO_PIP, value) }

    var pipActions: Boolean
        get() = Prefs.get(Settings.PIP_ACTIONS)
        set(value) { Prefs.put(Settings.PIP_ACTIONS, value) }

    var pipHideDanmaku: Boolean
        get() = Prefs.get(Settings.PIP_HIDE_DANMAKU)
        set(value) { Prefs.put(Settings.PIP_HIDE_DANMAKU, value) }

    /** 与播放器「更多设置 → 后台播放」是同一个开关 */
    private val backgroundPlayState = mutableStateOf(Prefs.get(Settings.BG_PLAY))
    var backgroundPlay: Boolean
        get() = backgroundPlayState.value
        set(value) {
            backgroundPlayState.value = value
            Prefs.put(Settings.BG_PLAY, value)
        }

    var audioFocus: Boolean
        get() = Prefs.get(Settings.AUDIO_FOCUS)
        set(value) { Prefs.put(Settings.AUDIO_FOCUS, value) }

    var noisyPause: Boolean
        get() = Prefs.get(Settings.NOISY_PAUSE)
        set(value) { Prefs.put(Settings.NOISY_PAUSE, value) }

    /** 首页/搜索/收藏进详情页自动起播；关掉只铺封面，点播放键才播。不管历史入口 */
    var autoPlay: Boolean
        get() = Prefs.get(Settings.AUTO_PLAY)
        set(value) { Prefs.put(Settings.AUTO_PLAY, value) }

    /** 从播放历史点进自动续播；与 autoPlay 互不干扰，默认开保持原行为 */
    var historyAutoPlay: Boolean
        get() = Prefs.get(Settings.HISTORY_AUTO_PLAY)
        set(value) { Prefs.put(Settings.HISTORY_AUTO_PLAY, value) }

    /** 起播准备期间用封面垫底；关掉是黑底加加载圈 */
    var playerBackground: Boolean
        get() = Prefs.get(Settings.PLAYER_BG)
        set(value) { Prefs.put(Settings.PLAYER_BG, value) }

    var autoNext: Boolean
        get() = Prefs.get(Settings.AUTO_NEXT)
        set(value) { Prefs.put(Settings.AUTO_NEXT, value) }

    var resumeProgress: Boolean
        get() = Prefs.get(Settings.RESUME_PROGRESS)
        set(value) { Prefs.put(Settings.RESUME_PROGRESS, value) }

    var rememberSpeed: Boolean
        get() = Prefs.get(Settings.REMEMBER_SPEED)
        set(value) { Prefs.put(Settings.REMEMBER_SPEED, value) }

    var autoFullscreen: Boolean
        get() = Prefs.get(Settings.AUTO_FULLSCREEN)
        set(value) { Prefs.put(Settings.AUTO_FULLSCREEN, value) }

    internal var fullscreenOrientation: FullscreenOrientation
        get() {
            val saved = Prefs.get(Settings.FULLSCREEN_ORIENTATION)
            return FullscreenOrientation.entries.firstOrNull { it.name == saved } ?: FullscreenOrientation.AUTO
        }
        set(value) { Prefs.put(Settings.FULLSCREEN_ORIENTATION, value.name) }

    var cellularHint: Boolean
        get() = Prefs.get(Settings.CELLULAR_HINT)
        set(value) { Prefs.put(Settings.CELLULAR_HINT, value) }

    /** 弹幕加载、搜索、连接等提示是否弹 toast */
    var danmakuToast: Boolean
        get() = Prefs.get(Settings.DANMAKU_TOAST)
        set(value) { Prefs.put(Settings.DANMAKU_TOAST, value) }

    /** 0 播放/暂停，1 左右两侧快退快进、中间播放/暂停 */
    var doubleTap: Int
        get() = Prefs.get(Settings.DOUBLE_TAP)
        set(value) { Prefs.put(Settings.DOUBLE_TAP, value) }

    /** 快进快退步长，秒 */
    var seekStep: Int
        get() = Prefs.get(Settings.SEEK_STEP)
        set(value) { Prefs.put(Settings.SEEK_STEP, value) }

    var longPressSpeed: Float
        get() = Prefs.get(Settings.LONG_PRESS_SPEED)
        set(value) { Prefs.put(Settings.LONG_PRESS_SPEED, value) }

    var gestureSeek: Boolean
        get() = Prefs.get(Settings.GESTURE_SEEK)
        set(value) { Prefs.put(Settings.GESTURE_SEEK, value) }

    var gestureLevel: Boolean
        get() = Prefs.get(Settings.GESTURE_LEVEL)
        set(value) { Prefs.put(Settings.GESTURE_LEVEL, value) }

    /**
     * 恢复默认播放设置：注册表 PLAYBACK 组整组删键（不再手写清单，
     * 新增播放设置登记进组即自动覆盖），再把内存状态刷回注册表默认值。
     * 集号匹配总开关在组内回默认开；自定义集号规则是数据，不在组内。
     * 弹幕提示在 DANMAKU_DISPLAY 组，不受本页恢复影响（旧行为）。
     */
    fun reset() {
        Prefs.resetGroups(Setting.Group.PLAYBACK)
        refreshAfterReset()
    }

    /** 组键已被删（本页恢复或恢复全部）后，把内存状态刷回注册表默认值。 */
    fun refreshAfterReset() {
        backgroundPlayState.value = Settings.BG_PLAY.defaultValue
        chromeHiddenState.value = emptySet()
        chromeTextLabelsState.value = Settings.CHROME_TEXT_LABELS.defaultValue
        chromeCenterDpState.value = Settings.CHROME_CENTER_DP.defaultValue
        chromeTitleMarginDpState.value = Settings.CHROME_TITLE_MARGIN_DP.defaultValue
        chromeOptionMarginDpState.value = Settings.CHROME_OPTION_MARGIN_DP.defaultValue
        chromeBatteryMarginDpState.value = Settings.CHROME_BATTERY_MARGIN_DP.defaultValue
        chromeParamsMarginDpState.value = Settings.CHROME_PARAMS_MARGIN_DP.defaultValue
        chromeOrderState.value = chromeDefaultOrder
        chromeZonesState.value = emptyMap()
        detailChromeHiddenState.value = emptySet()
        detailChromeOrderState.value = detailChromeButtons
        detailPageHiddenState.value = emptySet()
        detailPageOrderState.value = DetailPageButton.entries
        paramsOnState.value = Settings.PARAMS_OSD_ON.defaultValue
        // 两套都回默认：行开关/排序/位置回出厂；屏显字号同在 PLAYBACK 组
        // 一并删键，参数字号按删后读到的屏显字号（注册表默认）播种
        ParamsSurface.entries.forEach { surface ->
            paramsShownStates.getValue(surface).value =
                ParamRow.entries.filter { it.defaultOn }.map { it.key }.toSet()
            paramsOrderStates.getValue(surface).value = ParamRow.entries
            paramsPositionStates.getValue(surface).value = ParamsOsdPosition.TOP_LEFT
            paramsFontStates.getValue(surface).value = Prefs.get(Settings.OSD_FONT)
        }
        osdItemPositionsState.value = emptyMap()
        EpisodeNumber.refreshAfterReset()
    }

}
