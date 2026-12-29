package com.github.tvbox.osc.mobile.ui.local

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.net.URI

/**
 * targetSdk 37 局域网运行时权限（ACCESS_LOCAL_NETWORK）。
 *
 * 只在接口地址本身是局域网地址时才需要：本地 HTTP 服务绑 127.0.0.1 回环、
 * 在线源走公网，都不需要，日常看片不弹。申请时机由调用方控制
 * （启动时当前接口为局域网、或用户切换/保存局域网接口时）。
 */
object LocalNetworkPermission {

    const val PERMISSION: String = Manifest.permission.ACCESS_LOCAL_NETWORK

    /** 系统版本低于 37 时权限不存在，局域网访问走 INTERNET 隐含授权。 */
    fun isGranted(context: Context): Boolean =
        Build.VERSION.SDK_INT < 37 ||
            ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    /** 地址是否为局域网目标：私网 IPv4、链路本地、CGNAT、.local 域名；回环不算。 */
    fun isLanUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { URI(url.trim()).host }.getOrNull()?.lowercase() ?: return false
        if (host == "localhost" || host == "127.0.0.1" || host == "::1") return false
        if (host.endsWith(".local")) return true
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254) ||
            (a == 100 && b in 64..127)
    }

    /** 该地址需要先拿到局域网权限才能访问。 */
    fun needsRequest(context: Context, url: String?): Boolean =
        isLanUrl(url) && !isGranted(context)
}
