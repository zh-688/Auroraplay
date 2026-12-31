package com.github.tvbox.osc.mobile.ui.theme

import android.app.Activity
import android.app.Application
import android.app.UiModeManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import com.github.tvbox.osc.mobile.MainActivityDark
import com.github.tvbox.osc.mobile.MainActivityLight
import com.github.tvbox.osc.mobile.MainActivitySystem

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
 *    per-app 值。先启用目标再禁用其余，桌面上不会出现无入口的瞬间。
 *    入口启停必须延后到应用退后台才做：当前任务的 Activity 正是旧
 *    入口本身，前台禁用它，DONT_KILL_APP 只保进程不保任务，系统会
 *    把当前任务移除——真机实证设置里切模式直接退桌面。界面变色与
 *    per-app 值当场生效，入口只影响下次冷启动开屏，延后无感。
 *    切模式后点新图标若叠出第二实例，MainActivity 单实例守卫拦下。
 *
 * 3. 日志一行：模式、目标值、当前配置 uiMode 深浅位、启用入口及回读清单，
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
    val entry = scheduleLauncherEntrySync(context, mode)
    val nightBits = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    Log.i(
        "AppNightMode",
        "mode=$mode target=$target uiModeNight=" +
            (if (nightBits == Configuration.UI_MODE_NIGHT_YES) "YES" else "NO") +
            " entry=$entry",
    )
}

/**
 * 入口同步延后器：前台只记待办，started 计数归零（退后台）才真正
 * 启停入口。启动时调用同样只记待办——那时入口与模式本就一致，
 * 同步是无操作；不一致只剩「切模式后强杀」边角，下次开屏旧一次，
 * 退后台即修正，再下次冷启动正确。
 */
private val entrySyncLock = Any()
private var pendingEntryMode: ThemeMode? = null
private var startedActivities = 0
private var entrySyncCallbacksRegistered = false

private fun scheduleLauncherEntrySync(context: Context, mode: ThemeMode): String {
    pendingEntryMode = mode
    val app = context.applicationContext as? Application ?: return "deferred(no-app)"
    if (!entrySyncCallbacksRegistered) {
        entrySyncCallbacksRegistered = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                synchronized(entrySyncLock) { startedActivities++ }
            }

            override fun onActivityStopped(activity: Activity) {
                val toSync: ThemeMode?
                synchronized(entrySyncLock) {
                    startedActivities = (startedActivities - 1).coerceAtLeast(0)
                    toSync = if (startedActivities == 0) pendingEntryMode else null
                    if (toSync != null) pendingEntryMode = null
                }
                if (toSync != null) {
                    runCatching { syncLauncherEntry(app, toSync) }
                        .onSuccess { Log.i("AppNightMode", "deferred entry sync: $it") }
                        .onFailure { Log.w("AppNightMode", "launcher entry sync failed", it) }
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
    return "deferred(mode=$mode)"
}

/**
 * 三个入口的真实类全名与清单默认启用状态（浅色默认启用，其余默认禁用）。
 *
 * 类名必须取类本身，不能拿应用包名拼：applicationId 是
 * com.zh.auroraplay，而入口类在 namespace 包
 * com.github.tvbox.osc.mobile 下，清单里 ".MainActivityLight" 展开的
 * 是后者。上一版用 packageName + ".MainActivityLight" 拼出一个清单里
 * 不存在的组件，setComponentEnabledSetting 每次抛错被 runCatching
 * 吞掉，入口永远停在默认启用的浅色，开屏恒浅（真机实证）。
 */
private val LAUNCHER_ENTRIES = listOf(
    Triple(ThemeMode.LIGHT, MainActivityLight::class.java.name, true),
    Triple(ThemeMode.DARK, MainActivityDark::class.java.name, false),
    Triple(ThemeMode.SYSTEM, MainActivitySystem::class.java.name, false),
)

/** 只启用与 [mode] 对应的桌面入口，返回启用中的入口短名与回读到的启用清单 */
private fun syncLauncherEntry(context: Context, mode: ThemeMode): String {
    val pm = context.packageManager
    val pkg = context.packageName
    fun component(className: String) = ComponentName(pkg, className)
    fun isEnabled(className: String, manifestDefault: Boolean): Boolean =
        when (pm.getComponentEnabledSetting(component(className))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> manifestDefault
        }
    fun setEnabled(className: String, enabled: Boolean) {
        pm.setComponentEnabledSetting(
            component(className),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }
    val targetClass = LAUNCHER_ENTRIES.first { it.first == mode }.second
    // 先启用目标，再禁用其余：任一时刻桌面上至少有一个入口
    for ((entryMode, className, manifestDefault) in LAUNCHER_ENTRIES) {
        if (entryMode == mode && !isEnabled(className, manifestDefault)) {
            setEnabled(className, true)
        }
    }
    for ((entryMode, className, manifestDefault) in LAUNCHER_ENTRIES) {
        if (entryMode != mode && isEnabled(className, manifestDefault)) {
            setEnabled(className, false)
        }
    }
    // 回读一遍写进日志：下次开屏不对时，导出日志即可分清是同步没切过去
    // 还是切过去了但桌面/起始窗口没认。
    val enabledNow = LAUNCHER_ENTRIES
        .filter { (_, className, manifestDefault) -> isEnabled(className, manifestDefault) }
        .joinToString(",") { it.second.substringAfterLast('.') }
    return targetClass.substringAfterLast('.') + "(enabled=" + enabledNow + ")"
}

/** 当前模式对应的桌面入口类全名：通知/回调落点指它，复用正在运行的实例 */
fun launcherEntryClassName(context: Context): String =
    LAUNCHER_ENTRIES.first { it.first == ThemeState.config.value.mode }.second
