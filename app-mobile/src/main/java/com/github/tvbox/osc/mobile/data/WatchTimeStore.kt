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
        val perVod = MutableStateFlow(savedPerVod)
        val savedPerVod = savedPerVod.toMutableMap()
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
            counter.perVod.value = counter.perVod.value + (vodKey to (counter.perVod.value[vodKey] ?: 0L) + deltaMs)
        }
        if (counter.total.value - counter.savedTotal >= SAVE_INTERVAL_MS) flush(apiUrl)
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
            counter.perVod.value = emptyMap()
            counter.savedTotal = 0L
            counter.savedPerVod.clear()
        }
    }

    @Synchronized
    fun flush(apiUrl: String) {
        val counter = counters[apiUrl] ?: return
        val total = counter.total.value
        val dirty = counter.perVod.value.filter { (key, value) -> counter.savedPerVod[key] != value }
        if (counter.savedTotal == total && dirty.isEmpty()) return
        val editor = checkNotNull(preferences).edit().putLong("total_watched_ms:$apiUrl", total)
        val prefix = perVodPrefix(apiUrl)
        dirty.forEach { (key, value) -> editor.putLong(prefix + key, value) }
        editor.apply()
        counter.savedTotal = total
        counter.savedPerVod.putAll(dirty)
    }
}
