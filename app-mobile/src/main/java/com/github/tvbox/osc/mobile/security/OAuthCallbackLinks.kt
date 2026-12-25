package com.github.tvbox.osc.mobile.security

import java.net.URI

/** Restrict browser callbacks to the app's own scheme before extension dispatch. */
internal object OAuthCallbackLinks {
    fun route(raw: String, appScheme: String): String? {
        val uri = runCatching { URI(raw) }.getOrNull() ?: return null
        return raw.takeIf { uri.scheme.equals(appScheme, ignoreCase = true) }
    }
}
