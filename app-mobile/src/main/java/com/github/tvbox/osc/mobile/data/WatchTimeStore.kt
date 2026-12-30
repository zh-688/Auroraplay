package com.github.tvbox.osc.mobile.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 实际播放的累计时间，独立于续播位置和可删除、合并的历史记录。
 * 两层账：接口总时长 + 每部剧各自的时长（历史卡片「看了多久」用）。
 * 每部剧的账从有这个功能起才开始记，之前看过的只有总数、拆不回每部。
 */
object WatchTimeStore {
    private const val SAVE_INTERVAL_MS = 15_000L
    private var preferences: SharedPreferences? = null

    private class Counter(val apiUrl: String, var savedTotal: Long, savedPerVod: Map<String, Long>) {
        val total = MutableStateFlow(savedTotal)
        /** 对外发布的每部时长快照；发布节流，见 publishPerVod */
        val perVod = MutableStateFlow(savedPerVod)
        /** 可变账本：每秒累加只改这一份，不再整表复制新 Map */
        val perVodMutable = savedPerVod.toMutableMap()
        /** 自上次落盘后变过的钥匙，flush 只写这些 */
        val dirtyPerVod = HashSet<String>()
        var lastPublishAtMs = 0L
    }
    private val counters = mutableMapOf<String, Counter>()

    @Synchronized
    fun initialize(context: Context) {
        if (preferences == null) preferences = context.applicationContext.getSharedPreferences("watch_time", Context.MODE_PRIVATE)
    }

    /** 每部剧的账本钥匙：站源 + 剧 id（与历史记录同一身份） */
    fun vodKey(sourceKey: String?, vodId: String?): String? =
        if (sourceKey.isNullOrBlank() || vodId.isNullOrBlank()) null else "$sourceKey\u0000$vodId"

    private fun perVodPrefix(apiUrl: String) = "vod_watched_ms:$apiUrl\u0000"

    private fun counter(apiUrl: String): Counter = counters.getOrPut(apiUrl) {
        val prefs = checkNotNull(preferences)
        val prefix = perVodPrefix(apiUrl)
        val perVod = prefs.all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix)) null
            else (value as? Long)?.takeIf { it > 0 }?.let { key.removePrefix(prefix) to it }
        }.toMap()
        Counter(apiUrl, prefs.getLong("total_watched_ms:$apiUrl", 0L).coerceAtLeast(0L), perVod)
    }

    @Synchronized
    fun totalWatchedMs(apiUrl: String): StateFlow<Long> = counter(apiUrl).total.asStateFlow()

    /** 每部剧看了多久：钥匙 vodKey -> 毫秒 */
    @Synchronized
    fun vodWatchedMs(apiUrl: String): StateFlow<Map<String, Long>> = counter(apiUrl).perVod.asStateFlow()

    @Synchronized
    fun addWatchedTime(apiUrl: String, deltaMs: Long, vodKey: String? = null) {
        if (deltaMs <= 0L) return
        val counter = counter(apiUrl)
        counter.total.value += deltaMs
        if (vodKey != null) {
            counter.perVodMutable[vodKey] = (counter.perVodMutable[vodKey] ?: 0L) + deltaMs
            counter.dirtyPerVod.add(vodKey)
            // 发布节流：历史卡片「看了多久」最多延迟 15 秒刷新，
            // 不再每秒整表复制并触发历史页重组；flush/清空时立即发布
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - counter.lastPublishAtMs >= SAVE_INTERVAL_MS) publishPerVod(counter, now)
        }
        if (counter.total.value - counter.savedTotal >= SAVE_INTERVAL_MS) flush(apiUrl)
    }

    private fun publishPerVod(counter: Counter, nowMs: Long = android.os.SystemClock.elapsedRealtime()) {
        counter.lastPublishAtMs = nowMs
        counter.perVod.value = HashMap(counter.perVodMutable)
    }

    /** 一键清空某接口的观看统计：总数和每部剧的账一起清，历史记录和续播位置不动 */
    @Synchronized
    fun clear(apiUrl: String) {
        val prefs = checkNotNull(preferences)
        val prefix = perVodPrefix(apiUrl)
        val editor = prefs.edit().remove("total_watched_ms:$apiUrl")
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.apply()
        counters[apiUrl]?.let { counter ->
            counter.total.value = 0L
            counter.perVodMutable.clear()
            counter.dirtyPerVod.clear()
            counter.perVod.value = emptyMap()
            counter.savedTotal = 0L
        }
    }

    @Synchronized
    fun flush(apiUrl: String) {
        val counter = counters[apiUrl] ?: return
        // 停播/切集 flush 时把节流攒下的每部时长一并发布，回历史页看到最新值
        if (counter.dirtyPerVod.isNotEmpty()) publishPerVod(counter)
        val total = counter.total.value
        if (counter.savedTotal == total && counter.dirtyPerVod.isEmpty()) return
        val editor = checkNotNull(preferences).edit().putLong("total_watched_ms:$apiUrl", total)
        val prefix = perVodPrefix(apiUrl)
        counter.dirtyPerVod.forEach { key ->
            counter.perVodMutable[key]?.let { editor.putLong(prefix + key, it) }
        }
        editor.apply()
        counter.savedTotal = total
        counter.dirtyPerVod.clear()
    }
}
