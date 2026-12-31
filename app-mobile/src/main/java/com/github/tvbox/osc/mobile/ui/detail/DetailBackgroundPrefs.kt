package com.github.tvbox.osc.mobile.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Settings

/**
 * 详情页沉浸背景（壁纸背景 → 沉浸式详情）：
 * 沉浸版式，背景图用详情页自己的封面。
 */
object DetailBackgroundPrefs {

    private var state by mutableStateOf(Prefs.get(Settings.DETAIL_IMMERSIVE))

    var immersive: Boolean
        get() = state
        set(value) {
            state = value
            Prefs.put(Settings.DETAIL_IMMERSIVE, value)
        }

    /** 恢复全部删掉 APPEARANCE 组键后，把内存状态刷回注册表默认值。 */
    fun refreshAfterReset() {
        state = Settings.DETAIL_IMMERSIVE.defaultValue
    }
}
