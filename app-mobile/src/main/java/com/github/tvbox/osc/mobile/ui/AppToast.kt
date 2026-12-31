package com.github.tvbox.osc.mobile.ui

import android.content.Context
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.github.tvbox.osc.mobile.ui.theme.ThemeMode
import com.github.tvbox.osc.mobile.ui.theme.ThemeState

/**
 * 全 App 统一提示：新提示先取消上一条，避免连点时系统 Toast 排队逐条播完、提示滞后。
 * 一律用 applicationContext，不持有 Activity；任意线程可调用。
 *
 * 深浅按应用内选择走，不只靠 per-app night mode（荣耀 Android 17 上
 * 系统侧不认时 Toast 会跟系统深浅）：浅色/深色时把配置 uiMode 深浅位
 * 改成选择值再建 Toast；跟随系统不包裹，原样跟系统。
 */
object AppToast {
    private val main = Handler(Looper.getMainLooper())
    private var current: Toast? = null

    fun show(context: Context, text: CharSequence?, long: Boolean = false) {
        if (text.isNullOrBlank()) return
        val app = context.applicationContext
        main.post {
            current?.cancel()
            current = Toast.makeText(
                themedContext(app),
                text,
                if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
            ).also { it.show() }
        }
    }

    private fun themedContext(app: Context): Context {
        val nightBits = when (ThemeState.config.value.mode) {
            ThemeMode.LIGHT -> Configuration.UI_MODE_NIGHT_NO
            ThemeMode.DARK -> Configuration.UI_MODE_NIGHT_YES
            ThemeMode.SYSTEM -> return app
        }
        return runCatching {
            val config = Configuration(app.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightBits
            }
            app.createConfigurationContext(config)
        }.getOrDefault(app)
    }
}
