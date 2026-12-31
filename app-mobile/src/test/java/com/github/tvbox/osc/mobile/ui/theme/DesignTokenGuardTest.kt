package com.github.tvbox.osc.mobile.ui.theme

import androidx.compose.ui.unit.dp
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * UI 统一 C 组守卫：死 token 不回潮、弹窗底色不回潮、圆角/alpha 阶梯不漂移。
 * 源码扫描只看 src/main（本文件里的字面量不算引用）。
 */
class DesignTokenGuardTest {

    private fun mainSourceRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            val module = File(dir, "app-mobile/src/main/java")
            if (module.isDirectory) return module
            val direct = File(dir, "src/main/java")
            if (direct.isDirectory) return direct
            dir = dir.parentFile
        }
        error("找不到 src/main/java，user.dir=${System.getProperty("user.dir")}")
    }

    private fun mainSources(): List<File> =
        mainSourceRoot().walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    private fun sourceOf(relative: String): String =
        File(mainSourceRoot(), relative).readText()

    @Test fun deadTokensStayDeleted() {
        val dead = listOf(
            "AppSpace", "AppCard", "AppRadius.Xl",
            "SpaceXs", "SpaceSm", "SpaceMd", "SpaceLg", "SpaceXl", "SpaceXxl", "SpaceXxxl",
            "RadiusSm", "RadiusMd", "RadiusLg", "RadiusXl", "RadiusPill", "PagePadding",
        )
        val offenders = mutableListOf<String>()
        for (file in mainSources()) {
            val text = file.readText()
            for (name in dead) {
                if (Regex("""\b${Regex.escape(name)}\b""").containsMatchIn(text)) {
                    offenders += "${file.name}: $name"
                }
            }
        }
        assertTrue("死 token 回潮: $offenders", offenders.isEmpty())
        assertTrue(
            "Dimens 旧别名文件回潮",
            mainSources().none { it.name == "Dimens.kt" },
        )
    }

    @Test fun dialogContainerColorsStayOnGlassShell() {
        val dialog = sourceOf("com/github/tvbox/osc/mobile/ui/anim/AppDialog.kt")
        // 居中弹窗默认实底 surfaceContainerHigh、底弹层 surface，均经 appDialogGlass 复合；
        // 改回写死色/低层容器色会让壁纸下弹窗发白或与页面同底看不出边界。
        assertTrue(dialog.contains("solid = scheme.surface,"))
        assertTrue(dialog.contains("color = Color.Transparent"))
        assertTrue(!dialog.contains("solid = Color."))
        assertTrue(!dialog.contains("surfaceContainerLowest"))
    }

    @Test fun materialShapesAndFixedDialogRadiusStayAligned() {
        val theme = sourceOf("com/github/tvbox/osc/mobile/ui/theme/Theme.kt")
        assertTrue(theme.contains("shapes = shapes"))
        assertTrue(theme.contains("extraLarge = RoundedCornerShape(AppRadius.Lg)"))
        assertEquals(20.dp, AppRadius.Lg)
        assertEquals(8.dp, AppRadius.Sm)
        assertEquals(14.dp, AppRadius.Md)
        // 播放器面板/小菜单与弹窗同为固定 20dp，不再 18/22 两套
        val proSheets = sourceOf("com/github/tvbox/osc/mobile/ui/player/ProSheets.kt")
        assertTrue(proSheets.contains("PlayerGlassRadius = AppRadius.Lg"))
        assertTrue(proSheets.contains("PlayerPanelRadius = AppRadius.Lg"))
        assertTrue(!proSheets.contains("= 18.dp"))
        assertTrue(!proSheets.contains("= 22.dp"))
    }

    @Test fun sheetHandleIsSingleToken() {
        assertEquals(32.dp, AppSheetHandle.Width)
        assertEquals(4.dp, AppSheetHandle.Height)
        val dialog = sourceOf("com/github/tvbox/osc/mobile/ui/anim/AppDialog.kt")
        val panel = sourceOf("com/github/tvbox/osc/mobile/ui/player/PlayerPanel.kt")
        assertTrue(dialog.contains("AppSheetHandle.Width"))
        assertTrue(panel.contains("AppSheetHandle.Width"))
        assertTrue(!panel.contains("width = 40.dp, height = 4.dp"))
    }

    @Test fun alphaLadderIsMonotonicAndAliasesMatch() {
        assertTrue(AppAlpha.BorderFaint < AppAlpha.BorderSubtle)
        assertTrue(AppAlpha.BorderSubtle < AppAlpha.Border)
        assertTrue(AppAlpha.Border < AppAlpha.BorderStrong)
        assertTrue(AppAlpha.DividerOnSurface < AppAlpha.Divider)
        assertEquals(AppAlpha.Divider, AppDividerAlpha)
        assertEquals(AppAlpha.Selected, AppSelectedAlpha)
    }

    @Test fun outlineVariantBorderLiteralsStayOnLadder() {
        // 预览/错误态/弹窗调用方不在 C 组范围，其字面量由各自批次处理
        val excluded = setOf(
            "PlayerChromePreview.kt", "EmptyState.kt", "AboutDialog.kt",
            "DisclaimerViews.kt", "ThemeSettingScreen.kt", "NavigationSettingScreen.kt",
            "NavigationSettingsPanels.kt",
        )
        val literal = Regex("""outlineVariant\.copy\(alpha = [0-9.]+f\)""")
        val offenders = mainSources()
            .filter { it.name !in excluded }
            .filter { file ->
                // 0.0f 是透明态（无描边），不是阶梯档位
                literal.findAll(file.readText()).any { !it.value.contains("0.0f") }
            }
            .map { it.name }
        assertTrue("outlineVariant 描边字面量回潮: $offenders", offenders.isEmpty())
    }
}
