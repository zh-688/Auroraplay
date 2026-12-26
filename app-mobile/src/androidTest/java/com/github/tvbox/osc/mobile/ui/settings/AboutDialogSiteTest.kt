package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test

/** 关于弹窗：拾光品牌 + 上游 Koreplay 出处入口 */
class AboutDialogSiteTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aboutShowsShiguangAndUpstream() {
        rule.setContent {
            AboutDialog(version = "1.1.3", onDismiss = {})
        }

        rule.onNodeWithText("关于拾光").assertIsDisplayed()
        rule.onNodeWithText("上游官网（Koreplay）").assertIsDisplayed()
        rule.onNodeWithText("https://ingriddaleusag-dotcom.github.io/Koreplay-site").assertIsDisplayed()
        // 横屏弹窗正文会滚动，版本区在首屏之外，只确认还在
        rule.onNodeWithText("版本 1.1.3").assertExists()
    }
}
