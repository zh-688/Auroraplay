package com.github.tvbox.osc.mobile.ui.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.TimeUnit

/**
 * WS 实时弹幕服务：
 * 弹幕地址是 ws:// 或 wss://（允许 danmaku: 前缀）时，不走"拉取+解析"，
 * 而是连上 WebSocket 持续收弹幕，每条解码后立即推入弹幕层（addLiveDanmaku）。
 * 同地址已连接（握手完成）不重连；换集/换线路/释放播放器时 close。
 * 握手未完成不算连接（[isConnected] 只认 onOpen），失败有限退避重连。
 */

/**
 * WS 连接状态机（纯逻辑，可单测）：Connecting 不算已连接，只有 onOpen
 * 之后的 Open 才算；手动 close 后不再重连；服务端异常断开按退避表
 * 有限重连，正常关闭（1000）不重连。
 */
internal class WsConnectionState {
    enum class Phase { Idle, Connecting, Open, Closing }

    var phase: Phase = Phase.Idle
        private set
    var url: String? = null
        private set
    private var reconnects = 0
    private var manualClose = false

    val isConnected: Boolean get() = phase == Phase.Open

    /** 同地址已 Open（或正在握手）时复用现有连接，不重复起连。 */
    fun shouldReuse(target: String): Boolean =
        url == target && (phase == Phase.Open || phase == Phase.Connecting)

    fun beginConnect(target: String, isReconnect: Boolean = false) {
        url = target
        phase = Phase.Connecting
        manualClose = false
        if (!isReconnect) reconnects = 0
    }

    fun onOpen() {
        phase = Phase.Open
        reconnects = 0
    }

    fun onClosing() {
        if (phase == Phase.Open || phase == Phase.Connecting) phase = Phase.Closing
    }

    /**
     * 连接结束（onClosed/onFailure）后决定是否重连：返回退避毫秒，
     * null = 不重连（手动关闭、正常关闭码、或已达次数上限）。
     */
    fun onEnded(closeCode: Int?): Long? {
        val wasManual = manualClose
        phase = Phase.Idle
        if (wasManual || url == null) return null
        if (closeCode == NORMAL_CLOSE_CODE) return null
        if (reconnects >= MAX_RECONNECTS) return null
        val delay = RECONNECT_DELAYS_MS[reconnects.coerceAtMost(RECONNECT_DELAYS_MS.lastIndex)]
        reconnects++
        return delay
    }

    fun manualClose() {
        manualClose = true
        phase = Phase.Idle
        url = null
        reconnects = 0
    }

    companion object {
        const val NORMAL_CLOSE_CODE = 1000
        const val MAX_RECONNECTS = 3
        val RECONNECT_DELAYS_MS = longArrayOf(2_000L, 5_000L, 10_000L)
    }
}

/**
 * 断线提示文案（纯逻辑，可单测）：一轮断线只在首次失败时提示正在重连，
 * 后续重连失败不刷屏；重连次数用完明确提示已停止接收，不再无声消失。
 * 服务端正常关闭（1000）也提示，让用户分清是弹幕断了还是本来就没有。
 * 手动关闭/换集由 generation 守卫拦截，不会走到这里。
 */
internal fun wsDisconnectNotice(
    wasConnected: Boolean,
    alreadyNotified: Boolean,
    willReconnect: Boolean,
    normalClose: Boolean,
): String? = when {
    willReconnect -> when {
        alreadyNotified -> null
        wasConnected -> "弹幕连接断开，正在重连…"
        else -> "弹幕连接失败，正在重连…"
    }
    alreadyNotified -> "弹幕重连失败，已停止接收"
    normalClose -> "弹幕连接已关闭"
    wasConnected -> "弹幕连接已断开"
    else -> "弹幕连接失败"
}

class WsDanmakuService(
    private val context: Context,
    private val onDanmaku: (content: String, mode: Int, color: Int, fontSize: Float) -> Unit,
    private val isActive: () -> Boolean = { true },
    // 从默认客户端派生（代理/共享 DNS/hosts 全继承），放开读超时保长连接，
    // pingInterval 让 OkHttp 定期发 ping 探活，半死连接能被发现而不是假连接
    private val socketFactory: WebSocket.Factory =
        com.github.tvbox.osc.util.OkGoHelper.getDefaultClient().newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build(),
) {
    /** 一条解码后的实时弹幕，包含四个字段 */
    private data class LiveItem(val content: String, val mode: Int, val color: Int, val fontSize: Float)

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var webSocket: WebSocket? = null
    private val state = WsConnectionState()
    @Volatile private var generation = 0L
    private var heartbeatMessage: String? = null
    private var showToast = true
    private var reconnectTask: Runnable? = null
    /** 本轮断线是否已提示过正在重连，避免每次重连失败都刷一条 */
    @Volatile private var disconnectNotified = false

    /** 真连接：握手完成（onOpen）才算，Connecting 阶段为 false */
    val isConnected: Boolean get() = synchronized(state) { state.isConnected } && webSocket != null

    companion object {
        /** 剥掉 danmaku: 前缀 */
        fun normalizeWsDanmakuUrl(url: String?): String? {
            if (url == null) return null
            val trimmed = url.trim()
            if (trimmed.isEmpty()) return null
            return if (trimmed.startsWith("danmaku:")) {
                trimmed.substring("danmaku:".length).trim()
            } else {
                trimmed
            }
        }
    }

    /**
     * 连接：同地址已连接（Open）直接复用，握手中也不重复起连但不算已连接；
     * 换地址先关旧连接。畸形地址只提示不抛错穿透到播放流程。
     * 默认 heartbeatMessage=null，不发业务心跳（协议层 ping 由 pingInterval 负责）。
     */
    fun connect(
        rawUrl: String,
        heartbeatMessage: String? = null,
        showToast: Boolean = true,
    ) {
        val wsUrl = normalizeWsDanmakuUrl(rawUrl)
        if (wsUrl.isNullOrEmpty() || !(wsUrl.startsWith("ws://") || wsUrl.startsWith("wss://"))) {
            // 无效新地址也要断旧连接：否则上一集的实时弹幕继续往新集推
            close()
            if (showToast) toast("无效的 WS 弹幕地址")
            return
        }
        synchronized(state) {
            if (state.shouldReuse(wsUrl) && webSocket != null) return
        }
        close()
        this.heartbeatMessage = heartbeatMessage
        this.showToast = showToast
        disconnectNotified = false
        startConnection(wsUrl, isReconnect = false)
    }

    private fun startConnection(wsUrl: String, isReconnect: Boolean) {
        val connectionGeneration = generation
        synchronized(state) { state.beginConnect(wsUrl, isReconnect) }
        val socket = runCatching {
            val request = Request.Builder().url(wsUrl).build()
            socketFactory.newWebSocket(request, listener(connectionGeneration, wsUrl))
        }.getOrElse { error ->
            // 畸形地址/建连同步抛错：清状态、只提示，不穿透
            synchronized(state) { state.manualClose() }
            webSocket = null
            if (showToast) toast("无效的 WS 弹幕地址: ${error.message ?: error.javaClass.simpleName}", connectionGeneration)
            return
        }
        webSocket = socket
    }

    private fun listener(connectionGeneration: Long, wsUrl: String) = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            if (generation != connectionGeneration || !isActive()) {
                webSocket.close(1000, null)
                return
            }
            synchronized(state) { state.onOpen() }
            disconnectNotified = false
            heartbeatMessage?.let { runCatching { webSocket.send(it) } }
            if (showToast) toast("弹幕已连接", connectionGeneration)
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            if (generation != connectionGeneration || !isActive()) return
            val items = collectDanmakuItems(text)
            // Batch delivery and validate again after switching sources.
            mainHandler.post {
                for (item in items) {
                    if (generation != connectionGeneration || !isActive()) break
                    onDanmaku(item.content, item.mode, item.color, item.fontSize)
                }
            }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            // 服务端发起关闭：主动回 close 完成握手并清状态，
            // 是否重连交给随后的 onClosed 按关闭码决定。
            // 旧连接的 onClosing 不能改新连接的状态（会把 Open 打成
            // Closing，isConnected/复用判断全错），先验代次与实例。
            if (generation == connectionGeneration && this@WsDanmakuService.webSocket === webSocket) {
                synchronized(state) { state.onClosing() }
            }
            runCatching { webSocket.close(1000, null) }
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            onEnded(webSocket, closeCode = null)
        }

        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            onEnded(webSocket, closeCode = code)
        }

        private fun onEnded(webSocket: WebSocket, closeCode: Int?) {
            mainHandler.post {
                if (generation != connectionGeneration || this@WsDanmakuService.webSocket !== webSocket) return@post
                this@WsDanmakuService.webSocket = null
                val (wasConnected, delay) = synchronized(state) {
                    val connected = state.phase == WsConnectionState.Phase.Open ||
                        state.phase == WsConnectionState.Phase.Closing
                    connected to state.onEnded(closeCode)
                }
                val notice = wsDisconnectNotice(
                    wasConnected = wasConnected,
                    alreadyNotified = disconnectNotified,
                    willReconnect = delay != null,
                    normalClose = closeCode == WsConnectionState.NORMAL_CLOSE_CODE,
                )
                if (delay != null) disconnectNotified = true
                if (showToast && notice != null) toast(notice, connectionGeneration)
                if (delay != null) scheduleReconnect(wsUrl, delay, connectionGeneration)
            }
        }
    }

    /** 有限退避重连：手动 close/换地址（generation 变）后排队任务自动失效 */
    private fun scheduleReconnect(wsUrl: String, delayMs: Long, connectionGeneration: Long) {
        reconnectTask?.let { mainHandler.removeCallbacks(it) }
        val task = Runnable {
            if (generation != connectionGeneration || !isActive()) return@Runnable
            startConnection(wsUrl, isReconnect = true)
        }
        reconnectTask = task
        mainHandler.postDelayed(task, delayMs)
    }

    fun close() {
        generation++
        reconnectTask?.let { mainHandler.removeCallbacks(it) }
        reconnectTask = null
        synchronized(state) { state.manualClose() }
        runCatching { webSocket?.close(1000, null) }
        webSocket = null
    }

    private fun toast(text: String, connectionGeneration: Long = generation) {
        mainHandler.post {
            if (generation == connectionGeneration && isActive()) DanmakuToast.show(context, text)
        }
    }

    // ---- 递归遍历并解码弹幕消息 ----

    private fun collectDanmakuItems(raw: String): List<LiveItem> {
        val parsed = normalizeMessage(raw) ?: return emptyList()
        val results = ArrayList<LiveItem>()
        collect(parsed, results, depth = 0)
        return results
    }

    private fun normalizeMessage(raw: String): Any? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        // JSONTokener accepts unquoted tokens but stops at whitespace. Plain
        // messages must retain the full comment, including numbers and spaces.
        val first = trimmed[0]
        if (first != '{' && first != '[' && first != '"' && first != '\'') return trimmed
        return try {
            JSONTokener(trimmed).nextValue()
        } catch (_: Throwable) {
            trimmed
        }
    }

    private fun collect(source: Any?, output: MutableList<LiveItem>, depth: Int) {
        if (depth > 16 || output.size >= 512) return
        when (source) {
            null -> return
            is JSONArray -> for (i in 0 until source.length()) {
                if (output.size >= 512) break
                collect(source.opt(i), output, depth + 1)
            }
            is String -> {
                val text = source.trim()
                if (text.isNotEmpty()) output.add(LiveItem(text, 1, 16777215, 25f))
            }
            is JSONObject -> {
                val direct = buildFromMap(source)
                if (direct != null) output.add(direct)
                val childKeys = arrayOf(
                    "data", "list", "items", "danmakus", "danmaku_list",
                    "messages", "message", "payload", "body", "msg", "content",
                )
                val directTextKeys = setOf("message", "body", "msg", "content")
                for (key in childKeys) {
                    if (!source.has(key)) continue
                    val child = source.opt(key)
                    // 当前 map 已用该字符串字段当弹幕正文时不再重复递归同一字段
                    if (direct != null && key in directTextKeys && child is String) continue
                    collect(child, output, depth + 1)
                }
            }
        }
    }

    private fun buildFromMap(map: JSONObject): LiveItem? {
        val content = extractText(map) ?: return null
        if (content.isBlank()) return null
        val mode = readInt(map, arrayOf("mode", "type", "position")) ?: 1
        val color = readColor(map, arrayOf("color", "colour", "textColor")) ?: 16777215
        val fontSize = readDouble(map, arrayOf("fontSize", "fontsize", "size")) ?: 25.0
        val size = fontSize.takeIf { it.isFinite() && it > 0 }?.coerceAtMost(96.0)?.toFloat() ?: 25f
        return LiveItem(content, normalizeMode(mode), color, size)
    }

    private fun extractText(map: JSONObject): String? {
        val textKeys = arrayOf(
            "content", "text", "msg", "message", "danmaku", "body", "textContent", "name",
        )
        for (key in textKeys) {
            val value = map.opt(key)
            if (value is String && value.isNotBlank()) return value.trim()
        }
        return null
    }

    private fun readInt(map: JSONObject, keys: Array<String>): Int? {
        for (key in keys) {
            when (val value = map.opt(key)) {
                is Int -> return value
                is Number -> return value.toInt()
                is String -> value.toIntOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun readDouble(map: JSONObject, keys: Array<String>): Double? {
        for (key in keys) {
            when (val value = map.opt(key)) {
                is Double -> return value
                is Number -> return value.toDouble()
                is String -> value.toDoubleOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun readColor(map: JSONObject, keys: Array<String>): Int? {
        for (key in keys) {
            when (val value = map.opt(key)) {
                is Int -> return value
                is Number -> return value.toInt()
                is String -> {
                    val trimmed = value.trim()
                    if (trimmed.isEmpty()) continue
                    if (trimmed.startsWith("#")) {
                        runCatching { return trimmed.substring(1).toInt(16) }
                    }
                    if (trimmed.startsWith("0x") || trimmed.startsWith("0X")) {
                        runCatching { return trimmed.substring(2).toInt(16) }
                    }
                    trimmed.toIntOrNull()?.let { return it }
                }
            }
        }
        return null
    }

    /** 模式归一化：保留固定、反向和特殊模式，其余归普通滚动 */
    private fun normalizeMode(mode: Int): Int =
        if (mode == 4 || mode == 5 || mode == 6 || mode == 7) mode else 1
}
