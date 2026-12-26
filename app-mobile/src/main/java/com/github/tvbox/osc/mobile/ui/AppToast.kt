package com.github.tvbox.osc.mobile.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * 全 App 统一提示：新提示先取消上一条，避免连点时系统 Toast 排队逐条播完、提示滞后。
 * 一律用 applicationContext，不持有 Activity；任意线程可调用。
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
                app,
                text,
                if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
            ).also { it.show() }
        }
    }
}
