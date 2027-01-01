package com.github.tvbox.osc.mobile

/** 应用名：完整版「拾光」，py-only 版「极光」，无 py 版「曙光」（桌面标签同源见 build.gradle）。 */
val AppName: String = when {
    BuildConfig.PY_ONLY -> "极光"
    BuildConfig.NO_PY -> "曙光"
    else -> "拾光"
}

/** 极光（py-only）版：本地配置包、jar/js 站源入口不显示，完整版保留。 */
val PyOnly: Boolean = BuildConfig.PY_ONLY

/** 曙光（无 py）版：py 站源不显示，在线字幕原生实现照常可用，jar/js/直连保留。 */
val NoPy: Boolean = BuildConfig.NO_PY

/** 本地脚本站源种类文案：极光 py、曙光 js、拾光 py/js。 */
val ScriptKindLabel: String = when {
    PyOnly -> "py"
    NoPy -> "js"
    else -> "py/js"
}

/** 本地脚本站源扩展名文案：极光 .py、曙光 .js、拾光 .py/.js。 */
val ScriptExtLabel: String = when {
    PyOnly -> ".py"
    NoPy -> ".js"
    else -> ".py/.js"
}

/** 导出文件名前缀：与 APK 名同口径，极光 Jiguang、曙光 Shuguang、拾光 Shiguang。 */
val AppFilePrefix: String = when {
    PyOnly -> "Jiguang"
    NoPy -> "Shuguang"
    else -> "Shiguang"
}
