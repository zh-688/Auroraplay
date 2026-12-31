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
 *
 * 每部账有上限（[MAX_PER_VOD_ENTRIES]）：账本只增不删会让 prefs 文件和
 * 加载时的全表扫描无限膨胀，超限淘汰最久没看的（见 [watchTimeEvictions]）。
 * 总时长是独立累计键、不由分项求和，淘汰不扣总数，累计观看永远只增
 * （一键清空统计除外）。被淘汰的剧再看时每部账从 0 重新记，总数不受影响。
 * 删历史不联动账本（原语义不变）：历史删了，每部账留到被淘汰或清空统计为止。
 */
object WatchTimeStore {
    private const val SAVE_INTERVAL_MS = 15_000L

    /**
     * 每接口保留的每部账条数。1000 条的 prefs 约几百 KB、加载全扫和
     * 历史页整表发布都无感；按每天新增 2 部算够记一年多，历史卡片和
     * 统计弹窗只展示历史里还在的剧，淘汰的多半早已不在历史里。
     */
    internal const val MAX_PER_VOD_ENTRIES = 1_000

    private var preferences: SharedPreferences? = null

    private class Counter(
        val apiUrl: String,
        var savedTotal: Long,
        savedPerVod: Map<String, Long>,
        savedLastWatchedAt: Map<String, Long>,
    ) {
        val total = MutableStateFlow(savedTotal)
        /** 对外发布的每部时长快照；发布节流，见 publishPerVod */
        val perVod = MutableStateFlow(savedPerVod)
        /** 可变账本：每秒累加只改这一份，不再整表复制新 Map */
        val perVodMutable = savedPerVod.toMutableMap()
        /** 每部最后观看的墙钟时间，淘汰按这个排；旧账没有，视为最旧 */
        val lastWatchedAt = savedLastWatchedAt.toMutableMap()
        /** 自上次落盘后变过的钥匙，flush 只写这些 */
        val dirtyPerVod = HashSet<String>()
        /** 已淘汰、等 flush 从 prefs 删键的钥匙（与 dirtyPerVod 不重叠） */
        val pendingRemovals = HashSet<String>()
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

    private fun lastWatchedPrefix(apiUrl: String) = "vod_watched_at:$apiUrl\u0000"

    private fun counter(apiUrl: String): Counter = counters.getOrPut(apiUrl) {
        val prefs = checkNotNull(preferences)
        val prefix = perVodPrefix(apiUrl)
        val atPrefix = lastWatchedPrefix(apiUrl)
        val perVod = mutableMapOf<String, Long>()
        val lastAt = mutableMapOf<String, Long>()
        // 值失效的键（非 Long/非正数，读不出来）和孤儿时间键：顺手清掉，
        // 不然它们永远留在 prefs 里参与每次全表扫描
        val deadKeys = mutableListOf<String>()
        for ((key, value) in prefs.all) {
            when {
                key.startsWith(prefix) -> {
                    val ms = (value as? Long)?.takeIf { it > 0 }
                    if (ms == null) deadKeys += key else perVod[key.removePrefix(prefix)] = ms
                }
                key.startsWith(atPrefix) -> {
                    val at = (value as? Long)?.takeIf { it > 0 }
                    if (at == null) deadKeys += key else lastAt[key.removePrefix(atPrefix)] = at
                }
            }
        }
        (lastAt.keys - perVod.keys).forEach { orphan ->
            lastAt.remove(orphan)
            deadKeys += atPrefix + orphan
        }
        // 旧版本账本可能已超上限：加载时就淘汰并落盘，不等下次播放才瘦身
        watchTimeEvictions(perVod, lastAt, MAX_PER_VOD_ENTRIES).forEach { evicted ->
            perVod.remove(evicted)
            lastAt.remove(evicted)
            deadKeys += prefix + evicted
            deadKeys += atPrefix + evicted
        }
        if (deadKeys.isNotEmpty()) {
            val editor = prefs.edit()
            deadKeys.forEach { editor.remove(it) }
            editor.apply()
        }
        Counter(apiUrl, prefs.getLong("total_watched_ms:$apiUrl", 0L).coerceAtLeast(0L), perVod, lastAt)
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
            val isNew = vodKey !in counter.perVodMutable
            counter.perVodMutable[vodKey] = (counter.perVodMutable[vodKey] ?: 0L) + deltaMs
            counter.lastWatchedAt[vodKey] = System.currentTimeMillis()
            counter.dirtyPerVod.add(vodKey)
            // 之前被淘汰待删的钥匙又被看上了：取消待删，flush 写新账
            counter.pendingRemovals.remove(vodKey)
            if (isNew && counter.perVodMutable.size > MAX_PER_VOD_ENTRIES) {
                // 只在新增钥匙时淘汰（已有钥匙累加不改变条数）；
                // 正在看的这部受保护，不会被自己刚入账就淘汰掉
                watchTimeEvictions(
                    counter.perVodMutable, counter.lastWatchedAt,
                    MAX_PER_VOD_ENTRIES, protectedKey = vodKey,
                ).forEach { evicted ->
                    counter.perVodMutable.remove(evicted)
                    counter.lastWatchedAt.remove(evicted)
                    counter.dirtyPerVod.remove(evicted)
                    counter.pendingRemovals.add(evicted)
                }
            }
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
        val atPrefix = lastWatchedPrefix(apiUrl)
        val editor = prefs.edit().remove("total_watched_ms:$apiUrl")
        prefs.all.keys.filter { it.startsWith(prefix) || it.startsWith(atPrefix) }
            .forEach { editor.remove(it) }
        editor.apply()
        counters[apiUrl]?.let { counter ->
            counter.total.value = 0L
            counter.perVodMutable.clear()
            counter.lastWatchedAt.clear()
            counter.dirtyPerVod.clear()
            counter.pendingRemovals.clear()
            counter.perVod.value = emptyMap()
            counter.savedTotal = 0L
        }
    }

    @Synchronized
    fun flush(apiUrl: String) {
        val counter = counters[apiUrl] ?: return
        // 停播/切集 flush 时把节流攒下的每部时长一并发布，回历史页看到最新值；
        // 有淘汰待删时也发布，历史卡片不留已被淘汰的旧值
        if (counter.dirtyPerVod.isNotEmpty() || counter.pendingRemovals.isNotEmpty()) publishPerVod(counter)
        val total = counter.total.value
        if (counter.savedTotal == total && counter.dirtyPerVod.isEmpty() && counter.pendingRemovals.isEmpty()) return
        val editor = checkNotNull(preferences).edit().putLong("total_watched_ms:$apiUrl", total)
        val prefix = perVodPrefix(apiUrl)
        val atPrefix = lastWatchedPrefix(apiUrl)
        counter.pendingRemovals.forEach { key ->
            editor.remove(prefix + key)
            editor.remove(atPrefix + key)
        }
        counter.dirtyPerVod.forEach { key ->
            counter.perVodMutable[key]?.let { editor.putLong(prefix + key, it) }
            counter.lastWatchedAt[key]?.let { editor.putLong(atPrefix + key, it) }
        }
        editor.apply()
        counter.savedTotal = total
        counter.dirtyPerVod.clear()
        counter.pendingRemovals.clear()
    }
}

/**
 * 账本淘汰纯逻辑：超过 [cap] 时挑出要淘汰的钥匙——最久没看的先走
 * （[lastWatchedAt] 缺失 = 旧版本账、按最旧算），同龄时长小的先，
 * 再按钥匙定序保证结果确定。[protectedKey]（正在看的这部）永不淘汰。
 * 只决定每部账的去留；接口总时长是独立累计键，不随淘汰减少。
 */
internal fun watchTimeEvictions(
    perVodMs: Map<String, Long>,
    lastWatchedAt: Map<String, Long>,
    cap: Int,
    protectedKey: String? = null,
): List<String> {
    val excess = perVodMs.size - cap.coerceAtLeast(1)
    if (excess <= 0) return emptyList()
    return perVodMs.entries
        .filter { it.key != protectedKey }
        .sortedWith(compareBy({ lastWatchedAt[it.key] ?: 0L }, { it.value }, { it.key }))
        .take(excess)
        .map { it.key }
}
