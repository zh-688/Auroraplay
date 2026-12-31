package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.mobile.data.playback.MobileWebSniffRules
import com.github.tvbox.osc.util.PrefsConfig
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 低成本修复 A 组纯逻辑：嗅探 WebView 构造失败语义、js local 删键目标、
 * 收藏封面/名字刷新参数选择。WebView 构造、Prefs 删除与 Room UPDATE
 * 本身依赖 Android 运行时，单测测不了，靠代码接线静态核对。
 */
class LowCostFixesATest {

    @Test fun webViewCreationFailureFailsSessionOnlyWhenNoBrowserAlive() {
        // 初始浏览器构造失败：无存活浏览器，立刻失败不等超时
        assertTrue(MobileWebSniffRules.browserCreationFailureFailsSession(hasLiveBrowser = false))
        // 子浏览器构造失败但父页仍存活：不误杀整会话
        assertFalse(MobileWebSniffRules.browserCreationFailureFailsSession(hasLiveBrowser = true))
    }

    @Test fun jsLocalDeleteTargetIsNamespacedStorageKey() {
        // local.get 异常时删的必须是实际存储键，而不是裸命名空间 str
        assertEquals("jsRuntime_mysite_token", PrefsConfig.jsRuntime("mysite", "token"))
        assertNotEquals("mysite", PrefsConfig.jsRuntime("mysite", "token"))
    }

    @Test fun collectRefreshKeepsBothNewPicAndName() {
        assertArrayEquals(
            arrayOf("https://cdn.example/new.jpg", "新名字"),
            RoomDataManger.collectRefreshValues("https://cdn.example/new.jpg", " 新名字 "),
        )
    }

    @Test fun collectRefreshNameOnlyWhenPicMissing() {
        // 封面为空串交给 DAO 的 CASE 保持旧图，名字照常刷新
        assertArrayEquals(arrayOf("", "新名字"), RoomDataManger.collectRefreshValues(null, "新名字"))
        assertArrayEquals(arrayOf("", "新名字"), RoomDataManger.collectRefreshValues("  ", "新名字"))
    }

    @Test fun collectRefreshPicOnlyWhenNameMissing() {
        // 名字为空/纯空白归一为空串，DAO 保持旧名不覆盖
        assertArrayEquals(
            arrayOf("https://cdn.example/new.jpg", ""),
            RoomDataManger.collectRefreshValues("https://cdn.example/new.jpg", null),
        )
        assertArrayEquals(
            arrayOf("https://cdn.example/new.jpg", ""),
            RoomDataManger.collectRefreshValues("https://cdn.example/new.jpg", "   "),
        )
    }

    @Test fun collectRefreshSkipsWriteWhenNothingNew() {
        assertNull(RoomDataManger.collectRefreshValues(null, null))
        assertNull(RoomDataManger.collectRefreshValues("", "  "))
    }
}
