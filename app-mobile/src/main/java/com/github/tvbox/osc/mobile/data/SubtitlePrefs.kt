package com.github.tvbox.osc.mobile.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings

/**
 * 字幕样式与延时的单一状态源：设置页「字幕」和播放器字幕面板读写同一份，
 * 改完两边同步，不再各存一份。键名、默认值、范围在注册表 [Settings] 登记。
 *
 * 主/副延时以前只存播放会话、不落盘；现在落盘作默认值，播放器里调完
 * 下次打开仍在；延时只在播放器里调，设置页不放。副字幕条目切集仍清空重选，延时保留。
 */
object SubtitlePrefs {

    /** 字号 12~72，默认 24 */
    var size by mutableIntStateOf(Prefs.get(Settings.SUB_TEXT_SIZE))
        private set

    /** 上移百分比 0~60；老用户没存过时按旧位置档位（低/中/高 = 0/10/20%）播种 */
    var offsetPercent by mutableIntStateOf(
        if (Prefs.contains(Settings.SUB_OFFSET_PERCENT)) {
            Prefs.get(Settings.SUB_OFFSET_PERCENT)
        } else {
            when (Prefs.get(Settings.SUB_POS_LEGACY)) {
                1 -> 10
                2 -> 20
                else -> Settings.SUB_OFFSET_PERCENT.defaultValue
            }
        },
    )
        private set

    /** 颜色 0 白 / 1 黄 / 2 粉 */
    var color by mutableIntStateOf(Prefs.get(Settings.SUB_COLOR))
        private set

    var stroke by mutableStateOf(Prefs.get(Settings.SUB_STROKE))
        private set

    /** 主字幕延时毫秒，正数延后，±10 秒 */
    var delayMs by mutableLongStateOf(Prefs.get(Settings.SUB_DELAY))
        private set

    /** 副字幕延时毫秒，与主字幕分别控制 */
    var secondaryDelayMs by mutableLongStateOf(Prefs.get(Settings.SUB_SECONDARY_DELAY))
        private set

    /** 拖动预览时 persist=false 只改内存值，松手再落盘（播放器滑条沿用） */
    fun setSize(value: Int, persist: Boolean = true) {
        size = Settings.SUB_TEXT_SIZE.clamp(value)
        if (persist) Prefs.put(Settings.SUB_TEXT_SIZE, size)
    }

    fun setOffsetPercent(value: Int, persist: Boolean = true) {
        offsetPercent = Settings.SUB_OFFSET_PERCENT.clamp(value)
        if (persist) Prefs.put(Settings.SUB_OFFSET_PERCENT, offsetPercent)
    }

    @JvmName("updateColor")
    fun setColor(value: Int) {
        color = Settings.SUB_COLOR.clamp(value)
        Prefs.put(Settings.SUB_COLOR, color)
    }

    @JvmName("updateStroke")
    fun setStroke(value: Boolean) {
        stroke = value
        Prefs.put(Settings.SUB_STROKE, stroke)
    }

    @JvmName("updateDelayMs")
    fun setDelayMs(value: Long) {
        delayMs = Settings.SUB_DELAY.clamp(value)
        Prefs.put(Settings.SUB_DELAY, delayMs)
    }

    @JvmName("updateSecondaryDelayMs")
    fun setSecondaryDelayMs(value: Long) {
        secondaryDelayMs = Settings.SUB_SECONDARY_DELAY.clamp(value)
        Prefs.put(Settings.SUB_SECONDARY_DELAY, secondaryDelayMs)
    }

    /** 只恢复字幕设置页上的样式，不动播放器里调的延时（注册表 SUBTITLE_STYLE 组） */
    fun resetStyle() {
        Prefs.resetGroups(Setting.Group.SUBTITLE_STYLE)
        refreshStyleAfterReset()
    }

    /** 恢复样式与延时默认（在线字幕源开关是动态键数据，不动） */
    fun resetStyleAndDelay() {
        Prefs.resetGroups(Setting.Group.SUBTITLE_STYLE, Setting.Group.SUBTITLE_DELAY)
        refreshStyleAfterReset()
        refreshDelayAfterReset()
    }

    /** 组键已被删（本页恢复或恢复全部）后，把内存状态刷回注册表默认值。 */
    fun refreshStyleAfterReset() {
        size = Settings.SUB_TEXT_SIZE.defaultValue
        offsetPercent = Settings.SUB_OFFSET_PERCENT.defaultValue
        color = Settings.SUB_COLOR.defaultValue
        stroke = Settings.SUB_STROKE.defaultValue
    }

    fun refreshDelayAfterReset() {
        delayMs = Settings.SUB_DELAY.defaultValue
        secondaryDelayMs = Settings.SUB_SECONDARY_DELAY.defaultValue
    }

    fun colorLabel(): String = when (color) {
        1 -> "黄色"
        2 -> "粉色"
        else -> "白色"
    }
}
