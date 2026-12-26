package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.Context

/** 弹幕提示：播放设置里关掉「弹幕提示」后全部静音 */
object DanmakuToast {
    fun show(context: Context, text: String) {
        if (!PlaybackPrefs.danmakuToast) return
        AppToast.show(context, text)
    }
}
