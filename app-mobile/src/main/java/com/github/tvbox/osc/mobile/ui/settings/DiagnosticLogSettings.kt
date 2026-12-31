package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.util.DiagnosticLogger
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 日志相关设置的唯一状态源：设置页里的开关、悬浮球的开关、悬浮球面板里显示的实时内容，
 * 三处都读写这里，不再各自拿一份本地快照——不然设置页开了悬浮窗，悬浮球那边不刷新就很怪。
 *
 * DiagnosticLogger（core 模块，纯 Java，不依赖协程）只负责持久化和把新日志行广播出来；
 * 这里用 StateFlow 包一层，给 Compose 订阅用。
 */
internal object DiagnosticLogSettings {

    private val _verbose = MutableStateFlow(DiagnosticLogger.isVerboseEnabled())
    val verbose: StateFlow<Boolean> = _verbose.asStateFlow()

    fun setVerbose(enabled: Boolean) {
        _verbose.value = enabled
        DiagnosticLogger.setVerboseEnabled(enabled)
    }

    private val _categoryMask = MutableStateFlow(DiagnosticLogger.categoryMask())
    val categoryMask: StateFlow<Int> = _categoryMask.asStateFlow()

    fun setCategory(category: Int, enabled: Boolean) {
        DiagnosticLogger.setCategoryEnabled(category, enabled)
        _categoryMask.value = DiagnosticLogger.categoryMask()
    }

    private val _overlayEnabled = MutableStateFlow(DiagnosticLogger.isFloatingOverlayEnabled())
    val overlayEnabled: StateFlow<Boolean> = _overlayEnabled.asStateFlow()

    fun setOverlayEnabled(enabled: Boolean) {
        _overlayEnabled.value = enabled
        DiagnosticLogger.setFloatingOverlayEnabled(enabled)
    }

    /** 恢复全部删掉 LOG 组键后，把三处状态刷回注册表默认值。 */
    fun refreshAfterReset() {
        DiagnosticLogger.refreshAfterReset()
        _verbose.value = DiagnosticLogger.isVerboseEnabled()
        _categoryMask.value = DiagnosticLogger.categoryMask()
        _overlayEnabled.value = DiagnosticLogger.isFloatingOverlayEnabled()
    }

    private val _liveLines = MutableStateFlow<List<String>>(emptyList())
    val liveLines: StateFlow<List<String>> = _liveLines.asStateFlow()

    private val listenerInstalled = AtomicBoolean(false)
    private val listener = DiagnosticLogger.LiveLogListener { recent -> _liveLines.value = recent }

    /** 悬浮球挂载时调用；全局只装一次监听，重复调用是安全的空操作 */
    fun ensureLiveListener() {
        if (listenerInstalled.compareAndSet(false, true)) {
            DiagnosticLogger.addLiveListener(listener)
        }
    }
}
