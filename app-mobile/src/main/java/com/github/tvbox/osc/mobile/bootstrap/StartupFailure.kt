package com.github.tvbox.osc.mobile.bootstrap

import android.content.Context
import android.os.Build
import android.os.Process
import com.github.tvbox.osc.mobile.AppFilePrefix
import com.github.tvbox.osc.mobile.AppName
import com.github.tvbox.osc.mobile.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Runs even when application initialization or the embedded UI failed. */
internal class StartupFailure(val stage: String, val message: String, val error: Throwable) {
    private val occurred = System.currentTimeMillis()
    val filename: String get() = "$AppFilePrefix-startup-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(occurred))}.txt"
    val reason: String get() = listOfNotNull(error.message, error.cause?.message).filter { it.isNotBlank() }
        .distinct().joinToString(" · ").ifBlank { error.javaClass.simpleName }

    fun report(context: Context): String = buildString {
        appendLine("${AppName}启动诊断")
        appendLine("时间 ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(occurred))}")
        appendLine("应用 ${BuildConfig.APPLICATION_ID} ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("设备 ${Build.MANUFACTURER} ${Build.MODEL} / Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        val abis = if (Process.is64Bit()) Build.SUPPORTED_64_BIT_ABIS else Build.SUPPORTED_32_BIT_ABIS
        appendLine("进程 ABI ${abis.joinToString()}")
        appendLine("失败阶段 $stage")
        appendLine("$message\n$reason")
        appendLine("\n异常堆栈")
        append(error.stackTraceToString())
    }
}
