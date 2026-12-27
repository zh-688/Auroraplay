package com.github.tvbox.osc.mobile.ui.theme

import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.WeakHashMap

/**
 * 全屏隐藏/恢复系统栏，对照紫映 Util.hideSystemUI/showSystemUI 的同款机制：
 * 隐藏 = behavior 设为滑动暂显 + FLAG_FULLSCREEN + hide(systemBars) 三件一起；
 * 恢复 = show(systemBars) + 清 FLAG_FULLSCREEN 成对。
 * 不恢复 behavior、不单独 show 状态栏/导航栏、不动 statusBarColor/contrast、
 * 不靠定时刷新图标——紫映无感正常靠的就是这套成对写法加图标双通道
 * （见 KoreplayApp 的 applier），之前拾光的基线捕获+三重刷新是绕路。
 */
private object SystemBarVisibilityRequests {
    private val owners = WeakHashMap<Window, MutableSet<Any>>()

    fun acquire(window: Window, token: Any) {
        owners.getOrPut(window) { mutableSetOf() }.add(token)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    fun release(window: Window, token: Any) {
        val tokens = owners[window] ?: return
        tokens.remove(token)
        if (tokens.isNotEmpty()) return
        owners.remove(window)
        WindowCompat.getInsetsController(window, window.decorView)
            .show(WindowInsetsCompat.Type.systemBars())
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
    }
}

/**
 * 生命周期由宿主决定；导航覆盖层应放在 AnimatedContent 外，按目标路由交接。
 *
 * acquire 放在 remember 里同步执行、不等 DisposableEffect：紫映 enterFullscreen
 * 第一行 setFullscreen(true) 就 hideSystemUI，藏栏在布局放大和方向请求之前；
 * DisposableEffect 在组合提交后才跑，全屏首帧状态栏还画着、下一帧才藏，
 * 就是进全屏状态栏闪一下。remember 在组合阶段执行，藏栏赶在全屏帧绘制前。
 */
@Composable
internal fun HideSystemBars() {
    val window = LocalActivity.current?.window ?: return
    val token = androidx.compose.runtime.remember(window) {
        Any().also { SystemBarVisibilityRequests.acquire(window, it) }
    }
    DisposableEffect(window, token) {
        onDispose { SystemBarVisibilityRequests.release(window, token) }
    }
}
