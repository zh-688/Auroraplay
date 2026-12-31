package com.github.tvbox.osc.mobile.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lane C 纯逻辑：换剧代次守卫、弹幕自动匹配退避、WS 连接状态机、
 * 在线字幕操作代次。Android/Compose/网络部分不在此列，靠静态自查。
 */
class PlayerLaneCFixesTest {

    // ---- C1 换剧代次 ----

    @Test fun capturedGenerationStaleAfterSwitch() {
        val gen = SwitchGeneration()
        val captured = gen.value
        assertTrue(gen.isCurrent(captured))
        gen.bump() // stopForSwitch / release / play 新请求
        assertFalse("旧换解析/自动匹配回来必须作废", gen.isCurrent(captured))
        assertTrue(gen.isCurrent(gen.value))
    }

    @Test fun successiveSwitchesInvalidateAllOlder() {
        val gen = SwitchGeneration()
        val first = gen.value
        gen.bump()
        val second = gen.value
        gen.bump()
        assertFalse(gen.isCurrent(first))
        assertFalse(gen.isCurrent(second))
    }

    // ---- C3 自动匹配退避 ----

    @Test fun autoMatchFirstAttemptAlwaysAllowed() {
        val policy = AutoMatchRetryPolicy()
        assertTrue(policy.canAttempt("ep1", nowMs = 0L))
    }

    @Test fun autoMatchFailureBacksOffThenAllowsRetry() {
        val policy = AutoMatchRetryPolicy()
        val next = policy.recordFailure("ep1", nowMs = 1_000L)
        assertEquals(1_000L + AutoMatchRetryPolicy.BASE_BACKOFF_MS, next)
        assertFalse("退避期内不再打接口", policy.canAttempt("ep1", nowMs = next - 1))
        assertTrue("退避到期可重试", policy.canAttempt("ep1", nowMs = next))
    }

    @Test fun autoMatchBackoffGrowsAndCapsAttempts() {
        val policy = AutoMatchRetryPolicy()
        var now = 0L
        repeat(AutoMatchRetryPolicy.MAX_ATTEMPTS - 1) {
            val next = policy.recordFailure("ep1", now)
            assertTrue(next > now)
            now = next
            assertTrue(policy.canAttempt("ep1", now))
        }
        // 最后一次失败后达上限，永不再试（直到换集/成功清账）
        assertEquals(Long.MAX_VALUE, policy.recordFailure("ep1", now))
        assertFalse(policy.canAttempt("ep1", Long.MAX_VALUE - 1))
    }

    @Test fun autoMatchOtherEpisodeNotBlockedByFailure() {
        val policy = AutoMatchRetryPolicy()
        policy.recordFailure("ep1", nowMs = 0L)
        assertTrue("换集是新账", policy.canAttempt("ep2", nowMs = 0L))
        // 新集失败后旧集账已被单槽替换，旧集也可重新尝试
        policy.recordFailure("ep2", nowMs = 0L)
        assertTrue(policy.canAttempt("ep1", nowMs = 0L))
    }

    @Test fun autoMatchSuccessClearsBackoff() {
        val policy = AutoMatchRetryPolicy()
        policy.recordFailure("ep1", nowMs = 0L)
        policy.recordSuccess("ep1")
        assertTrue(policy.canAttempt("ep1", nowMs = 0L))
    }

    // ---- C2 WS 状态机 ----

    @Test fun wsConnectingIsNotConnected() {
        val state = WsConnectionState()
        assertFalse(state.isConnected)
        state.beginConnect("ws://example.com/danmaku")
        assertFalse("握手未完成不算连接", state.isConnected)
        state.onOpen()
        assertTrue(state.isConnected)
    }

    @Test fun wsReuseOnlySameUrlWhileOpenOrConnecting() {
        val state = WsConnectionState()
        state.beginConnect("ws://a")
        assertTrue(state.shouldReuse("ws://a"))
        assertFalse(state.shouldReuse("ws://b"))
        state.onOpen()
        assertTrue(state.shouldReuse("ws://a"))
        state.manualClose()
        assertFalse("手动关闭后同地址也要重连", state.shouldReuse("ws://a"))
        assertFalse(state.isConnected)
    }

    @Test fun wsFailureReconnectsWithFiniteBackoff() {
        val state = WsConnectionState()
        state.beginConnect("ws://a")
        val delays = mutableListOf<Long>()
        repeat(WsConnectionState.MAX_RECONNECTS) {
            val delay = state.onEnded(closeCode = null)
            assertTrue(delay != null)
            delays += delay!!
            state.beginConnect("ws://a", isReconnect = true)
        }
        assertEquals(WsConnectionState.RECONNECT_DELAYS_MS.toList(), delays)
        assertNull("达上限不再重连", state.onEnded(closeCode = null))
        assertFalse(state.isConnected)
    }

    @Test fun wsNormalCloseAndManualCloseDoNotReconnect() {
        val server = WsConnectionState()
        server.beginConnect("ws://a")
        server.onOpen()
        server.onClosing()
        assertFalse(server.isConnected)
        assertNull("服务端正常关闭不重连", server.onEnded(WsConnectionState.NORMAL_CLOSE_CODE))

        val manual = WsConnectionState()
        manual.beginConnect("ws://a")
        manual.onOpen()
        manual.manualClose()
        assertNull("手动关闭后异常回调也不重连", manual.onEnded(closeCode = null))
    }

    @Test fun wsAbnormalCloseReconnectsAndOpenResetsBudget() {
        val state = WsConnectionState()
        state.beginConnect("ws://a")
        state.onOpen()
        state.onClosing()
        assertEquals(
            WsConnectionState.RECONNECT_DELAYS_MS[0],
            state.onEnded(closeCode = 1001),
        )
        state.beginConnect("ws://a", isReconnect = true)
        state.onOpen() // 重连成功，预算清零
        assertEquals(
            WsConnectionState.RECONNECT_DELAYS_MS[0],
            state.onEnded(closeCode = null),
        )
    }

    @Test fun wsNewAddressResetsReconnectBudget() {
        val state = WsConnectionState()
        state.beginConnect("ws://a")
        state.onEnded(closeCode = null)
        state.beginConnect("ws://b") // 换地址：新一轮
        assertEquals(
            WsConnectionState.RECONNECT_DELAYS_MS[0],
            state.onEnded(closeCode = null),
        )
    }

    @Test fun wsDisconnectNoticeReconnectingOnceThenFailure() {
        assertEquals(
            "弹幕连接断开，正在重连…",
            wsDisconnectNotice(wasConnected = true, alreadyNotified = false, willReconnect = true, normalClose = false),
        )
        assertEquals(
            "弹幕连接失败，正在重连…",
            wsDisconnectNotice(wasConnected = false, alreadyNotified = false, willReconnect = true, normalClose = false),
        )
        assertNull(
            "同一轮后续重连失败不刷屏",
            wsDisconnectNotice(wasConnected = false, alreadyNotified = true, willReconnect = true, normalClose = false),
        )
        assertEquals(
            "弹幕重连失败，已停止接收",
            wsDisconnectNotice(wasConnected = false, alreadyNotified = true, willReconnect = false, normalClose = false),
        )
    }

    @Test fun wsDisconnectNoticeNormalCloseAndNoReconnect() {
        assertEquals(
            "弹幕连接已关闭",
            wsDisconnectNotice(wasConnected = true, alreadyNotified = false, willReconnect = false, normalClose = true),
        )
        assertEquals(
            "弹幕连接已断开",
            wsDisconnectNotice(wasConnected = true, alreadyNotified = false, willReconnect = false, normalClose = false),
        )
        assertEquals(
            "弹幕连接失败",
            wsDisconnectNotice(wasConnected = false, alreadyNotified = false, willReconnect = false, normalClose = false),
        )
    }

    // ---- C4 在线字幕操作代次 ----

    @Test fun subtitleOldRoundFinishDoesNotClearNewRound() {
        val guard = SubtitleOpGuard()
        val old = guard.begin()
        val new = guard.begin()
        assertFalse("旧轮 finally 不复位新轮标记", guard.finish(old))
        assertTrue(guard.isCurrent(new))
        assertTrue(guard.finish(new))
    }

    @Test fun subtitleSingleRoundFinishClears() {
        val guard = SubtitleOpGuard()
        val token = guard.begin()
        assertTrue(guard.isCurrent(token))
        assertTrue(guard.finish(token))
    }
}
