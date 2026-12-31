package com.github.tvbox.osc.mobile.ui.theme

import android.app.UiModeManager
import android.content.Context

/**
 * 把应用内深浅选择同步给系统 per-app night mode（API 31+，minSdk 35 恒有）。
 *
 * 此前深浅只是一个 Compose 布尔：界面自己变色，但开屏（values-night）、
 * 系统 Toast、原生弹窗、WebView prefers-color-scheme 全按手机系统深浅走，
 * 系统深色 + 应用浅色时开屏和提示就是深的。
 *
 * setApplicationNightMode 由系统持久化：下次冷启动开屏就按应用选择出，
 * 资源 -night 限定符、Toast、原生窗口也一起跟。跟随系统传 AUTO，
 * 交还系统决定。系统只给了设置接口、没有公开的读取接口，所以自己记
 * 上次设置的值，相同就跳过，避免无谓的 uiMode 配置变更。清数据时
 * 系统存的值和这份记录一起清，不会脱节。
 * 卓易通等容器若不支持，runCatching 吞掉，界面布尔照常工作。
 */
private const val PREFS_NAME = "app_night_mode"
private const val KEY_APPLIED = "applied"

fun applyAppNightMode(context: Context, mode: ThemeMode) {
    val target = when (mode) {
        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
        ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
    }
    runCatching {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_APPLIED, Int.MIN_VALUE) == target) return
        val manager = context.getSystemService(UiModeManager::class.java) ?: return
        manager.setApplicationNightMode(target)
        prefs.edit().putInt(KEY_APPLIED, target).apply()
    }
}
