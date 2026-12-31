package com.github.tvbox.osc.mobile.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class SceneMotionTest {
    @Test fun defaultsAllOff() {
        val config = SceneMotionConfig()
        assertEquals(SceneMotion.OFF, config[MotionScene.DETAIL])
        assertEquals(SceneMotion.OFF, config[MotionScene.SECONDARY])
        assertEquals(SceneMotion.OFF, config[MotionScene.SETTINGS])
        assertEquals(SceneMotion.OFF, config[MotionScene.BOTTOM_NAV])
        val theme = ThemeConfig()
        assertEquals(MotionSpeed.OFF, theme.motion)
        assertEquals(DialogMotion.OFF, theme.dialogMotion)
    }

    @Test fun withOnlyChangesThatScene() {
        val config = SceneMotionConfig().with(MotionScene.DETAIL, SceneMotion.SYSTEM)
        assertEquals(SceneMotion.SYSTEM, config.detail)
        assertEquals(SceneMotion.OFF, config.secondary)
        assertEquals(SceneMotion.OFF, config.bottomNav)
        assertEquals(SceneMotion.OFF, config.settings)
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
        assertEquals(SceneMotion.OFF, decoded.sceneMotion.detail)
        assertEquals(SceneMotion.FADE, decoded.sceneMotion.settings)
        assertEquals(SceneMotion.OFF, decoded.sceneMotion.secondary)
    }
}
