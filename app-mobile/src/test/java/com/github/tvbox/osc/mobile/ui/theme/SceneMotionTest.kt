package com.github.tvbox.osc.mobile.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class SceneMotionTest {
    @Test fun defaultsKeepCurrentMotion() {
        val config = SceneMotionConfig()
        assertEquals(SceneMotion.SYSTEM, config[MotionScene.DETAIL])
        assertEquals(SceneMotion.SLIDE, config[MotionScene.SECONDARY])
        assertEquals(SceneMotion.SLIDE, config[MotionScene.SETTINGS])
        assertEquals(SceneMotion.FADE, config[MotionScene.BOTTOM_NAV])
    }

    @Test fun withOnlyChangesThatScene() {
        val config = SceneMotionConfig().with(MotionScene.DETAIL, SceneMotion.OFF)
        assertEquals(SceneMotion.OFF, config.detail)
        assertEquals(SceneMotion.SLIDE, config.secondary)
        assertEquals(SceneMotion.FADE, config.bottomNav)
        assertEquals(SceneMotion.SLIDE, config.settings)
    }

    @Test fun themeCodeRoundTripsSceneMotion() {
        val original = ThemeConfig(
            sceneMotion = SceneMotionConfig(
                secondary = SceneMotion.FADE,
                detail = SceneMotion.SCALE_FADE,
                bottomNav = SceneMotion.OFF,
                settings = SceneMotion.SYSTEM,
            ),
        )
        val decoded = requireNotNull(ThemeCodec.decode(ThemeCodec.encode(original)))
        assertEquals(original.sceneMotion, decoded.sceneMotion)
    }

    @Test fun oldThemeCodeWithoutSceneMotionUsesDefaults() {
        val decoded = requireNotNull(ThemeCodec.decode("""{"v":2,"accent":"#2F45FF"}"""))
        assertEquals(SceneMotionConfig(), decoded.sceneMotion)
    }

    @Test fun invalidSceneMotionValuesFallBackPerScene() {
        val decoded = requireNotNull(
            ThemeCodec.decode(
                """{"v":2,"accent":"#2F45FF","sceneMotion":{"detail":"NOPE","settings":"FADE"}}""",
            ),
        )
        assertEquals(SceneMotion.SYSTEM, decoded.sceneMotion.detail)
        assertEquals(SceneMotion.FADE, decoded.sceneMotion.settings)
        assertEquals(SceneMotion.SLIDE, decoded.sceneMotion.secondary)
    }
}
