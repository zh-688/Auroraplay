package com.github.tvbox.osc.mobile.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.ui.settings.Disclaimer
import com.github.tvbox.osc.mobile.ui.settings.DisclaimerGate
import com.github.tvbox.osc.mobile.ui.theme.KoreplayTheme
import com.github.tvbox.osc.mobile.ui.theme.SystemBarIconApplier
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.mobile.ui.theme.isDark

/** 主题外壳：沉浸页声明栈顶优先，无声明跟随深浅模式 */
@Composable
fun KoreplayApp(onDecline: () -> Unit = {}) {
    val config by ThemeState.config.collectAsStateWithLifecycle()
    val dark = config.isDark()
    val context = LocalContext.current
    val window = (context as? ComponentActivity)?.window
    val systemBarController = remember(window) {
        window?.let { WindowCompat.getInsetsController(it, it.decorView) }
    }
    SystemBarIconApplier(defaultLightIcons = dark) { lightStatusIcons, lightNavigationIcons ->
        systemBarController?.let { controller ->
            val darkStatusIcons = !lightStatusIcons
            val darkNavigationIcons = !lightNavigationIcons
            // 图标明暗唯一写者（MainActivity 已不用 enableEdgeToEdge，没有隐藏的
            // 转屏重写跟这里抢）。controller 与旧标志双通道一起写，同紫映
            // applyDetailStatusBarAppearance，保证双来源读数一致。
            controller.isAppearanceLightStatusBars = darkStatusIcons
            controller.isAppearanceLightNavigationBars = darkNavigationIcons
            window?.decorView?.let { decor ->
                @Suppress("DEPRECATION")
                var visibility = decor.systemUiVisibility
                @Suppress("DEPRECATION")
                visibility = if (darkStatusIcons) {
                    visibility or android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                } else {
                    visibility and android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
                }
                @Suppress("DEPRECATION")
                visibility = if (darkNavigationIcons) {
                    visibility or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                } else {
                    visibility and android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv()
                }
                @Suppress("DEPRECATION")
                decor.systemUiVisibility = visibility
            }
        }
    }

    KoreplayTheme(config) {
        var accepted by remember { mutableStateOf(Disclaimer.isAccepted()) }
        if (accepted) {
            MobileRoot()
        } else {
            DisclaimerGate(
                onAccept = {
                    Disclaimer.accept()
                    accepted = true
                },
                onDecline = onDecline,
            )
        }
    }
}
