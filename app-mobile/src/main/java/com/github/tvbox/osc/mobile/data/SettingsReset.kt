package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.mobile.cache.CachePrefs
import com.github.tvbox.osc.mobile.ui.detail.DetailBackgroundPrefs
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs
import com.github.tvbox.osc.mobile.ui.settings.DiagnosticLogSettings
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.Settings

/**
 * 「恢复全部设置默认」：注册表里 inResetAll 的组整组删键（[Settings.resetAllSettings]，
 * 不再手写清单，新增设置登记进组即自动覆盖），再逐个刷新各包装层的内存状态。
 *
 * 不动的：接口/站源/历史/收藏等数据键、壁纸（WALLPAPER 组自有恢复入口）、
 * 底部导航方案与自定义颜色（主题配置块只恢复外观部分，见 [ThemeState.reset]）、
 * 弹幕服务地址与 DoH（SERVICE/NETWORK 组，类同接口）。
 */
object SettingsReset {

    fun resetAll() {
        Settings.resetAllSettings()
        PlaybackPrefs.refreshAfterReset()
        SubtitlePrefs.refreshStyleAfterReset()
        SubtitlePrefs.refreshDelayAfterReset()
        DanmuHelper.refreshAfterReset()
        ThemeState.reset()
        HomeTopBarPrefs.refreshAfterReset()
        DialogGlassPrefs.refreshAfterReset()
        UiAlphaPrefs.refreshAfterReset()
        DetailBackgroundPrefs.refreshAfterReset()
        CachePrefs.refreshAfterReset()
        DiagnosticLogSettings.refreshAfterReset()
    }
}
