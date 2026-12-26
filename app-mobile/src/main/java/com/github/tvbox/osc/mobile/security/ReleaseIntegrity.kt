package com.github.tvbox.osc.mobile.security

import com.github.tvbox.osc.mobile.bootstrap.StartupFailure

/**
 * 只保留启动失败记录，供 MainActivity 的诊断页使用。
 */
object ReleaseIntegrity {
    @Volatile internal var startupFailure: StartupFailure? = null
        private set
    val failure: String? get() = startupFailure?.message

    fun rejectUi(error: Throwable) = recordFailure("加载界面", "界面组件加载失败", error)

    internal fun recordFailure(stage: String, message: String, error: Throwable) {
        android.util.Log.e("ReleaseIntegrity", stage, error)
        startupFailure = StartupFailure(stage, message, error)
    }
}
