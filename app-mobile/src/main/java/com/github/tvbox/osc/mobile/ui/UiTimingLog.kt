package com.github.tvbox.osc.mobile.ui

import android.os.Process
import android.os.SystemClock
import com.github.tvbox.osc.util.DiagnosticLogger

/**
 * 界面时序埋点（冷启动/回前台偶发模糊排查）：只在「记录详细运行日志」总开关
 * 与「界面」分类都打开时才落盘，默认全关时连字符串都不拼、不刷 logcat。
 * 每行带进程启动后毫秒数，冷启动与回前台的先后顺序一眼能对齐；
 * 只记开关/数值，不记接口地址等敏感内容。
 */
internal object UiTimingLog {
    fun log(message: () -> String) {
        if (!DiagnosticLogger.isCategoryEnabled(DiagnosticLogger.CAT_UI)) return
        val t = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        // 消息含「界面」二字，DiagnosticLogger.classify 据此归到界面分类；
        // 避开网络/播放等关键词，免得被先命中的分类截走。
        DiagnosticLogger.appendRuntime("ui", "界面时序 t=${t}ms " + message())
    }
}
