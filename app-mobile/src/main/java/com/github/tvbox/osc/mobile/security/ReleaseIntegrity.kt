package com.github.tvbox.osc.mobile.security

import android.content.Context
import com.github.tvbox.osc.mobile.BuildConfig
import com.github.tvbox.osc.mobile.bootstrap.StartupFailure

/**
 * 内嵌版：不再做发行封签/能力包校验，界面入口恒为内置实现。
 * 只保留启动失败记录，供 MainActivity 的诊断页使用。
 */
object ReleaseIntegrity {
    @Volatile internal var startupFailure: StartupFailure? = null
        private set
    val failure: String? get() = startupFailure?.message

    @Synchronized
    fun initialize(application: Context): Boolean = true

    @JvmStatic
    fun requireCapability(capability: String) {}

    fun uiEntry(): String = "com.github.tvbox.osc.mobile.plugins.BuiltinMobileUiPlugin"

    fun releaseVersion(): String = BuildConfig.VERSION_NAME

    fun rejectUi(error: Throwable) = recordFailure("加载界面", "界面组件加载失败", error)

    internal fun recordFailure(stage: String, message: String, error: Throwable) {
        android.util.Log.e("ReleaseIntegrity", stage, error)
        startupFailure = StartupFailure(stage, message, error)
    }
}
