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
 * 2. 桌面入口真 Activity：开屏深浅由入口主题直接决定。per-app night
 *    mode 在荣耀 Magic6 / Android 17 上没让开屏跟应用选择（真机实证）；
 *    上一版用 activity-alias 带主题同样没生效——alias 不支持
 *    android:theme，写了被系统静默忽略，起始窗口永远取 MainActivity
 *    本体主题（values-night 深色）。现三入口是 MainActivity 真子类，
 *    各带显式浅色/深色/跟随系统主题，只启用与选择对应的一个，
 *    下次从桌面冷启动系统画开屏直接按入口主题出，不再依赖系统认
 *    per-app 值。先启用目标再禁用其余，桌面上不会出现无入口的瞬间；
 *    DONT_KILL_APP 不杀正在运行的进程。切模式后点新图标若叠出第二
 *    实例，MainActivity 单实例守卫拦下。
 *
 * 3. 日志一行：模式、目标值、当前配置 uiMode 深浅位、启用别名，
 *    导出日志即可分清是系统没认 per-app 值还是同步没跑。
 *
 * 卓易通等容器若不支持入口切换或 per-app 设置，分别 runCatching，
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
        .onFailure { Log.w("AppNightMode", "launcher entry sync failed", it) }
        .getOrNull()
    val nightBits = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    Log.i(
        "AppNightMode",
        "mode=$mode target=$target uiModeNight=" +
            (if (nightBits == Configuration.UI_MODE_NIGHT_YES) "YES" else "NO") +
            " entry=$alias",
    )
}

/** 三个入口与清单默认启用状态（浅色默认启用，其余默认禁用） */
private val LAUNCHER_ALIASES = listOf(
    ThemeMode.LIGHT to (".MainActivityLight" to true),
    ThemeMode.DARK to (".MainActivityDark" to false),
    ThemeMode.SYSTEM to (".MainActivitySystem" to false),
)

/** 只启用与 [mode] 对应的桌面入口，返回启用中的入口短名 */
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

/** 当前模式对应的桌面入口类全名：通知/回调落点指它，复用正在运行的实例 */
fun launcherEntryClassName(context: Context): String {
    val suffix = LAUNCHER_ALIASES.first { it.first == ThemeState.config.value.mode }.second.first
    return context.packageName + suffix
}
