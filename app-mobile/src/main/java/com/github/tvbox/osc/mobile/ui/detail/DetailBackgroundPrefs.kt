package com.github.tvbox.osc.mobile.ui.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.util.Prefs

/**
 * 详情页沉浸背景（壁纸背景 → 沉浸式详情）：
 * 沉浸版式，背景图用详情页自己的封面。
 */
object DetailBackgroundPrefs {

    private const val KEY_IMMERSIVE = "mobileDetailImmersiveBackground"

    private var state by mutableStateOf(Prefs.get(KEY_IMMERSIVE, false) ?: false)

    var immersive: Boolean
        get() = state
        set(value) {
            state = value
            Prefs.put(KEY_IMMERSIVE, value)
        }
}
