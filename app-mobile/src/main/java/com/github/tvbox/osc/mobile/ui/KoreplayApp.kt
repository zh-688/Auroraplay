package com.github.tvbox.osc.mobile.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.github.tvbox.osc.mobile.ui.theme.applyAppNightMode
import com.github.tvbox.osc.mobile.ui.theme.isDark

/** 主题外壳：沉浸页声明栈顶优先，无声明跟随深浅模式 */
@Composable
fun KoreplayApp(onDecline: () -> Unit = {}) {
    val config by ThemeState.config.collectAsStateWithLifecycle()
    val dark = config.isDark()
    val context = LocalContext.current
    // 深浅模式一变就同步系统侧：per-app night mode 当场生效，
    // 桌面入口延后退后台切换（前台禁用当前入口会退桌面），
    // 开屏下次冷启动跟随，Toast/原生弹窗当场跟随。
    LaunchedEffect(config.mode) { applyAppNightMode(context, config.mode) }
    val window = (context as? ComponentActivity)?.window
    val systemBarController = remember(window) {
        window?.let { WindowCompat.getInsetsController(it, it.decorView) }
    }
    SystemBarIconApplier(defaultLightIcons = dark) { lightStatusIcons, lightNavigationIcons ->
        systemBarController?.let { controller ->
            val darkStatusIcons = !lightStatusIcons
            val darkNavigationIcons = !lightNavigationIcons
            // 图标明暗唯一写者（MainActivity 已不用 enableEdgeToEdge，没有隐藏的
            // 转屏重写跟这里抢），只写新接口 controller。
            controller.isAppearanceLightStatusBars = darkStatusIcons
            controller.isAppearanceLightNavigationBars = darkNavigationIcons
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
