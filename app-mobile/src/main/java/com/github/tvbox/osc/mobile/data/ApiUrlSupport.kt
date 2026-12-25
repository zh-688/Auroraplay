package com.github.tvbox.osc.mobile.data

import android.net.Uri
import java.security.MessageDigest

/** index.js.md5 接口已不支持，激活/加载时直接报错，不再走任何运行时。 */
internal fun isUnsupportedApiUrl(url: String?): Boolean {
    val clean = url?.trim().orEmpty()
    if (clean.isEmpty()) return false
    val name = if (clean.startsWith('/')) {
        clean.substringAfterLast('/')
    } else runCatching {
        val uri = Uri.parse(clean)
        if (uri.scheme.equals("assets", ignoreCase = true)) null else uri.lastPathSegment
    }.getOrNull()
    return name.equals("index.js.md5", ignoreCase = true)
}

internal const val UNSUPPORTED_API_MESSAGE = "该接口类型已不支持，请改用 TVBox 配置接口"

internal fun md5Hex(text: String): String =
    MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
