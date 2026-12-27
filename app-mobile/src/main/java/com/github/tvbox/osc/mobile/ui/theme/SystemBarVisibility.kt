package com.github.tvbox.osc.mobile.ui.theme

import android.view.Window
import android.graphics.Color
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.WeakHashMap

/** 全屏隐藏优先于详情透明状态栏，释放请求后恢复同一窗口仍在使用的模式。 */
private object SystemBarVisibilityRequests {
    private class Owners(window: Window) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        private val insets = ViewCompat.getRootWindowInsets(window.decorView)
        // 状态栏在本应用只被全屏隐藏，基线恒为显示：若在退出全屏的恢复动画中
        // 再次进入全屏，此刻 insets 仍报隐藏，把它当基线会在退出后永久藏掉时间/电量。
        val navigationVisible = insets?.isVisible(WindowInsetsCompat.Type.navigationBars()) ?: true
        val behavior = controller.systemBarsBehavior
        @Suppress("DEPRECATION") val statusColor = window.statusBarColor
        val statusContrast = window.isStatusBarContrastEnforced
        val hidden = mutableSetOf<Any>()
        val transparentStatus = mutableSetOf<Any>()
    }

    private val windows = WeakHashMap<Window, Owners>()

    fun acquire(window: Window, token: Any, transparentStatus: Boolean) {
        val owners = windows.getOrPut(window) { Owners(window) }
        if (transparentStatus) owners.transparentStatus.add(token) else owners.hidden.add(token)
        apply(window, owners)
    }

    fun release(window: Window, token: Any) {
        val owners = windows[window] ?: return
        owners.hidden.remove(token)
        owners.transparentStatus.remove(token)
        apply(window, owners)
        if (owners.hidden.isEmpty()) {
            // 隐藏/恢复系统栏与转屏可能让系统把图标明暗重置回窗口默认样式，
            // 而图标声明没有变化、根层不会重申，结果黑条上是黑图标看不见。
            // 但此刻刷新还太早：退出全屏的方向释放与系统栏恢复动画都是异步的，
            // 系统在那之后才重置，会把这次刷新覆盖掉（上一版只刷这一次，所以没修好）。
            // 三重重申：立即、下一帧、恢复动画结束后；根层 applier 还订阅了方向与
            // 状态栏 inset 变化，在变化后的帧里再写一遍。
            SystemBarIcons.refresh()
            window.decorView.post { SystemBarIcons.refresh() }
            window.decorView.postDelayed({ SystemBarIcons.refresh() }, 450)
        }
        if (owners.hidden.isEmpty() && owners.transparentStatus.isEmpty()) {
            windows.remove(window)
        }
    }

    @Suppress("DEPRECATION")
    private fun apply(window: Window, owners: Owners) {
        val transparent = owners.transparentStatus.isNotEmpty()
        window.statusBarColor = if (transparent) Color.TRANSPARENT else owners.statusColor
        window.isStatusBarContrastEnforced = if (transparent) false else owners.statusContrast
        if (owners.hidden.isNotEmpty()) {
            owners.controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            owners.controller.hide(WindowInsetsCompat.Type.systemBars())
            return
        }
        owners.controller.systemBarsBehavior = owners.behavior
        with(owners.controller) {
            show(WindowInsetsCompat.Type.statusBars())
            if (owners.navigationVisible) show(WindowInsetsCompat.Type.navigationBars())
            else hide(WindowInsetsCompat.Type.navigationBars())
        }
    }
}

/** 生命周期由宿主决定；导航覆盖层应放在 AnimatedContent 外，按目标路由交接。 */
@Composable
internal fun HideSystemBars() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val token = Any()
        SystemBarVisibilityRequests.acquire(window, token, transparentStatus = false)
        onDispose { SystemBarVisibilityRequests.release(window, token) }
    }
}


