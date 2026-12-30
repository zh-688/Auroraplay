package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.util.Prefs

/**
 * 壳子弹幕服务地址（设置页 → 弹幕 → 弹幕服务），配置键为 danmaku_shell_base。
 * 以前放在「高级配置」里，迁移后已填的地址不受影响。
 */
object DanmakuServiceConfig {

    private const val KEY_DANMAKU_SHELL_BASE = "danmaku_shell_base"

    /** 壳子弹幕服务地址（弹幕搜索 /detail /dm） */
    var danmakuShellBase: String
        get() = Prefs.get(KEY_DANMAKU_SHELL_BASE, "").trim()
        set(value) {
            val normalized = value.trim().trimEnd('/')
            if (normalized.isEmpty()) Prefs.delete(KEY_DANMAKU_SHELL_BASE) else Prefs.put(KEY_DANMAKU_SHELL_BASE, normalized)
        }

    val danmakuShellAvailable: Boolean get() = danmakuShellBase.isNotEmpty()
}
