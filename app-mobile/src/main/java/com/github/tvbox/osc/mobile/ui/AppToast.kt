package com.github.tvbox.osc.mobile.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.TextView
import android.widget.Toast
import com.github.tvbox.osc.mobile.ui.theme.ThemeMode
import com.github.tvbox.osc.mobile.ui.theme.ThemeState

/**
 * 全 App 统一提示：新提示先取消上一条，避免连点时系统 Toast 排队逐条播完、提示滞后。
 * 一律用 applicationContext，不持有 Activity；任意线程可调用。
 *
 * 深浅自己画，不靠系统 Toast 配色：上一版把配置 uiMode 深浅位改成选择值
 * 再 Toast.makeText，荣耀 Android 17 上系统深色 + 应用浅色提示仍是深的
 * （系统文本 Toast 配色不认传入 context 的配置）。现用自绘胶囊视图，
 * 颜色按应用内选择直接定：浅色暖象牙底深字、深色深棕底浅字、
 * 跟随系统按当前系统深浅二选一。自定义视图 Toast 前台可显示；
 * 构造失败兜底系统文本 Toast。
 */
object AppToast {
    private val main = Handler(Looper.getMainLooper())
    private var current: Toast? = null

    fun show(context: Context, text: CharSequence?, long: Boolean = false) {
        if (text.isNullOrBlank()) return
        val app = context.applicationContext
        main.post {
            current?.cancel()
            val duration = if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            current = runCatching { pillToast(app, text, duration) }
                .getOrElse { Toast.makeText(app, text, duration) }
                .also { it.show() }
        }
    }

    @Suppress("DEPRECATION")
    private fun pillToast(app: Context, text: CharSequence, duration: Int): Toast {
        val dark = when (ThemeState.config.value.mode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM ->
                (app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
        }
        val density = app.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val view = TextView(app).apply {
            this.text = text
            textSize = 14f
            gravity = Gravity.CENTER
            maxWidth = dp(320)
            setPadding(dp(18), dp(10), dp(18), dp(10))
            setTextColor(if (dark) Color.parseColor("#F3E7D0") else Color.parseColor("#2B2118"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(if (dark) Color.parseColor("#2A2118") else Color.parseColor("#FFF8EC"))
                setStroke(dp(1), if (dark) Color.parseColor("#4A3A28") else Color.parseColor("#E4D5B8"))
            }
        }
        return Toast(app).apply {
            this.duration = duration
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, dp(72))
            setView(view)
        }
    }
}
