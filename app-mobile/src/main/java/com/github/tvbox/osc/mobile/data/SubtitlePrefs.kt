package com.github.tvbox.osc.mobile.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.util.Prefs

/**
 * 字幕样式与延时的单一状态源：设置页「字幕」和播放器字幕面板读写同一份，
 * 改完两边同步，不再各存一份。键名沿用历史键（见 PrefsKeys），延时为新增键。
 *
 * 主/副延时以前只存播放会话、不落盘；现在落盘作默认值，播放器里调完
 * 下次打开仍在；延时只在播放器里调，设置页不放。副字幕条目切集仍清空重选，延时保留。
 */
object SubtitlePrefs {

    /** 字号 12~72，默认 24 */
    var size by mutableIntStateOf(Prefs.get<Int>(PrefsKeys.SUB_TEXT_SIZE, 24).coerceIn(12, 72))
        private set

    /** 上移百分比 0~60；老用户没存过时按旧位置档位（低/中/高 = 0/10/20%）播种 */
    var offsetPercent by mutableIntStateOf(
        Prefs.get<Int>(
            PrefsKeys.SUB_OFFSET_PERCENT,
            when (Prefs.get<Int>(PrefsKeys.SUB_POS, 0)) {
                1 -> 10
                2 -> 20
                else -> 0
            },
        ).coerceIn(0, 60),
    )
        private set

    /** 颜色 0 白 / 1 黄 / 2 粉 */
    var color by mutableIntStateOf(Prefs.get<Int>(PrefsKeys.SUB_COLOR, 0).coerceIn(0, 2))
        private set

    var stroke by mutableStateOf(Prefs.get<Boolean>(PrefsKeys.SUB_STROKE, false))
        private set

    /** 主字幕延时毫秒，正数延后，±10 秒 */
    var delayMs by mutableLongStateOf(Prefs.get<Long>(PrefsKeys.SUB_DELAY, 0L).coerceIn(-10_000L, 10_000L))
        private set

    /** 副字幕延时毫秒，与主字幕分别控制 */
    var secondaryDelayMs by mutableLongStateOf(
        Prefs.get<Long>(PrefsKeys.SUB_SECONDARY_DELAY, 0L).coerceIn(-10_000L, 10_000L),
    )
        private set

    /** 拖动预览时 persist=false 只改内存值，松手再落盘（播放器滑条沿用） */
    fun setSize(value: Int, persist: Boolean = true) {
        size = value.coerceIn(12, 72)
        if (persist) Prefs.put(PrefsKeys.SUB_TEXT_SIZE, size)
    }

    fun setOffsetPercent(value: Int, persist: Boolean = true) {
        offsetPercent = value.coerceIn(0, 60)
        if (persist) Prefs.put(PrefsKeys.SUB_OFFSET_PERCENT, offsetPercent)
    }

    @JvmName("updateColor")
    fun setColor(value: Int) {
        color = value.coerceIn(0, 2)
        Prefs.put(PrefsKeys.SUB_COLOR, color)
    }

    @JvmName("updateStroke")
    fun setStroke(value: Boolean) {
        stroke = value
        Prefs.put(PrefsKeys.SUB_STROKE, stroke)
    }

    @JvmName("updateDelayMs")
    fun setDelayMs(value: Long) {
        delayMs = value.coerceIn(-10_000L, 10_000L)
        Prefs.put(PrefsKeys.SUB_DELAY, delayMs)
    }

    @JvmName("updateSecondaryDelayMs")
    fun setSecondaryDelayMs(value: Long) {
        secondaryDelayMs = value.coerceIn(-10_000L, 10_000L)
        Prefs.put(PrefsKeys.SUB_SECONDARY_DELAY, secondaryDelayMs)
    }

    /** 恢复样式与延时默认（在线字幕源开关不动） */
    /** 只恢复字幕设置页上的样式，不动播放器里调的延时 */
    fun resetStyle() {
        setSize(24)
        setOffsetPercent(0)
        setColor(0)
        setStroke(false)
    }

    fun resetStyleAndDelay() {
        resetStyle()
        setDelayMs(0L)
        setSecondaryDelayMs(0L)
    }

    fun colorLabel(): String = when (color) {
        1 -> "黄色"
        2 -> "粉色"
        else -> "白色"
    }
}
