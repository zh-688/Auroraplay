package com.github.tvbox.osc.mobile

/** 应用名：完整版「拾光」，py-only 版「极光」（-PpyOnly=true，桌面标签同源见 build.gradle）。 */
val AppName: String = if (BuildConfig.PY_ONLY) "极光" else "拾光"
