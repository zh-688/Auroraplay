package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Settings

/**
 * 壳子弹幕服务地址（设置页 → 弹幕 → 弹幕服务），键名在注册表 Settings.DANMAKU_SHELL_BASE 登记。
 * 以前放在「高级配置」里，迁移后已填的地址不受影响。
 */
object DanmakuServiceConfig {

    /** 壳子弹幕服务地址（弹幕搜索 /detail /dm） */
    var danmakuShellBase: String
        get() = Prefs.get(Settings.DANMAKU_SHELL_BASE).trim()
        set(value) {
            val normalized = value.trim().trimEnd('/')
            if (normalized.isEmpty()) Prefs.delete(Settings.DANMAKU_SHELL_BASE) else Prefs.put(Settings.DANMAKU_SHELL_BASE, normalized)
        }

    val danmakuShellAvailable: Boolean get() = danmakuShellBase.isNotEmpty()
}
