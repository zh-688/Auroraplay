package com.github.tvbox.osc.mobile.plugins.manager

import android.content.Context
import android.os.Build
import com.github.tvbox.osc.mobile.BuildConfig
import org.json.JSONObject
import java.util.zip.ZipFile

internal data class HostIdentity(
    val version: String = "",
    val versionCode: Long = 0,
    val label: String,
    val installSupported: Boolean,
    val unsupportedReason: String? = null,
) {
    val versionKnown: Boolean get() = version.isNotBlank() && versionCode > 0
}

internal fun readHostIdentity(context: Context): HostIdentity {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    return resolveHostIdentity(readProtection(context), code, BuildConfig.DEBUG,
        BuildConfig.HOST_COMPONENT_VERSION, BuildConfig.HOST_COMPONENT_VERSION_CODE.toLong())
}

private fun readProtection(context: Context): JSONObject? = runCatching {
    ZipFile(context.applicationInfo.sourceDir).use { apk ->
        val entry = apk.getEntry("assets/koreplay/protection.json") ?: return@use null
        require(entry.size in 1..4L * 1024 * 1024)
        apk.getInputStream(entry).use { JSONObject(it.reader(Charsets.UTF_8).readText()) }
    }
}.getOrNull()

/** The product versionName (for example 1.6.0) never identifies the separately released host component. */
internal fun resolveHostIdentity(protection: JSONObject?, packageVersionCode: Long, debug: Boolean,
    debugComponentVersion: String = "", debugComponentVersionCode: Long = 0): HostIdentity {
    if (debug) {
        val known = debugComponentVersion.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+")) && debugComponentVersionCode > 0
        return HostIdentity(version = if (known) debugComponentVersion else "",
            versionCode = if (known) debugComponentVersionCode else 0,
            label = if (known) "本体 v$debugComponentVersion（开发版）" else "开发版 · 组件版本未知",
            installSupported = false,
            unsupportedReason = "当前为开发版，无法安装官方发行插件或覆盖安装正式本体。请安装正式本体后使用本地安装。")
    }
    val version = protection?.optString("releaseVersion").orEmpty()
    val code = protection?.optLong("versionCode", 0) ?: 0
    if (!version.matches(Regex("[0-9]+(?:\\.[0-9]+){1,3}")) || code <= 0 || code != packageVersionCode)
        return HostIdentity(label = "本体组件版本未知", installSupported = false,
            unsupportedReason = "本体组件版本信息缺失或与安装包不一致，请重新安装正式本体")
    return HostIdentity(version, code, "本体 v$version", installSupported = true)
}
