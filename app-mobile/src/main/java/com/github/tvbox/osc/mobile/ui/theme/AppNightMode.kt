package com.github.tvbox.osc.mobile.ui.theme

import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.util.Log

/**
 * 把应用内深浅选择同步到系统侧三处，缺一不可：
 *
 * 1. per-app night mode（API 31+，minSdk 35 恒有）：资源 -night 限定符、
 *    原生弹窗、WebView prefers-color-scheme 跟应用选择走；跟随系统传
 *    AUTO 交还系统。每次冷启动和模式变化都无条件设置，不再自记「上次
 *    设置过就跳过」——自记值与系统存的值一旦脱节（备份恢复带回自记值、
 *    系统侧被清/被厂商改），跳过逻辑会让同步永久失效且无从察觉。
 *    系统对相同值本就是无操作，不会多触发配置变更。
 *
 * 2. 桌面入口别名：开屏深浅改由入口主题直接决定。上一版只靠 per-app
 *    night mode，荣耀 Magic6 / Android 17 真机实证：系统深色 + 应用
 *    浅色，同步后冷启动开屏仍是深色——该机型起始窗口不认 per-app 值
 *    （或被厂商单应用深色名单覆盖），代码侧无法再靠这一条保证。
 *    三个别名分别带显式浅色主题、显式深色主题、跟随系统主题
 *    （MobileTheme 的 values/values-night），只启用与选择对应的一个，
 *    下次从桌面冷启动开屏即按选择出。先启用目标再禁用其余，桌面上
 *    不会出现无入口的瞬间；DONT_KILL_APP 不杀正在运行的进程。
 *
 * 3. 日志一行：模式、目标值、当前配置 uiMode 深浅位、启用别名，
 *    导出日志即可分清是系统没认 per-app 值还是同步没跑。
 *
 * 卓易通等容器若不支持别名切换或 per-app 设置，分别 runCatching，
 * 界面布尔照常工作，开屏退回跟随系统。
 */
fun applyAppNightMode(context: Context, mode: ThemeMode) {
    val target = when (mode) {
        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
        ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
    }
    runCatching {
        // 上一版自记跳过值的残留文件，清掉不留尾巴
        context.applicationContext.deleteSharedPreferences("app_night_mode")
    }
    runCatching {
        context.getSystemService(UiModeManager::class.java)
            ?.setApplicationNightMode(target)
    }.onFailure { Log.w("AppNightMode", "setApplicationNightMode failed", it) }
    val alias = runCatching { syncLauncherAlias(context, mode) }
        .onFailure { Log.w("AppNightMode", "launcher alias sync failed", it) }
        .getOrNull()
    val nightBits = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    Log.i(
        "AppNightMode",
        "mode=$mode target=$target uiModeNight=" +
            (if (nightBits == Configuration.UI_MODE_NIGHT_YES) "YES" else "NO") +
            " alias=$alias",
    )
}

/** 三个别名与清单默认启用状态（浅色默认启用，其余默认禁用） */
private val LAUNCHER_ALIASES = listOf(
    ThemeMode.LIGHT to (".MainActivityLight" to true),
    ThemeMode.DARK to (".MainActivityDark" to false),
    ThemeMode.SYSTEM to (".MainActivitySystem" to false),
)

/** 只启用与 [mode] 对应的桌面入口别名，返回启用中的别名短名 */
private fun syncLauncherAlias(context: Context, mode: ThemeMode): String {
    val pm = context.packageManager
    val pkg = context.packageName
    fun component(suffix: String) = ComponentName(pkg, pkg + suffix)
    fun isEnabled(suffix: String, manifestDefault: Boolean): Boolean =
        when (pm.getComponentEnabledSetting(component(suffix))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> manifestDefault
        }
    fun setEnabled(suffix: String, enabled: Boolean) {
        pm.setComponentEnabledSetting(
            component(suffix),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
    val (targetSuffix, _) = LAUNCHER_ALIASES.first { it.first == mode }.second
    // 先启用目标，再禁用其余：任一时刻桌面上至少有一个入口
    for ((aliasMode, alias) in LAUNCHER_ALIASES) {
        if (aliasMode == mode && !isEnabled(alias.first, alias.second)) {
            setEnabled(alias.first, true)
        }
    }
    for ((aliasMode, alias) in LAUNCHER_ALIASES) {
        if (aliasMode != mode && isEnabled(alias.first, alias.second)) {
            setEnabled(alias.first, false)
        }
    }
    return targetSuffix
}
