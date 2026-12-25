package com.github.tvbox.osc.mobile.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OAuthCallbackLinksTest {
    @Test fun keepsOwnSchemeAndRejectsOthers() {
        val custom = "koreplay://oauth/callback?code=test&state=kr.test"
        assertEquals(custom, OAuthCallbackLinks.route(custom, "koreplay"))
        assertNull(OAuthCallbackLinks.route(custom, "koreplay-debug"))
        assertNull(OAuthCallbackLinks.route("https://example.com/oauth/callback?code=test", "koreplay"))
        assertNull(OAuthCallbackLinks.route("not a url", "koreplay"))
    }
}
