package com.github.tvbox.osc.mobile.cache

import com.github.tvbox.osc.mobile.data.HawkKeys

import android.content.Context
import com.orhanobut.hawk.Hawk
import org.json.JSONObject
import java.io.File

/** 壳子自己的持久缓存都放这里：免备份目录，系统清理空间时不会动，卸载时一起删 */
object KpCacheDirs {
    fun root(context: Context): File = File(context.noBackupFilesDir, "kp_cache")
    fun home(context: Context): File = File(root(context), "home")
}

/** 缓存策略。频繁读的值在内存里留一份，Hawk 每次读都要反序列化。 */
object CachePrefs {
    /** 图片缓存上限；键名单一定义在 HawkKeys，MobileApp 启动时读同一份 */
    const val KEY_IMAGE_MB = HawkKeys.CACHE_IMAGE_MB
    /** 视频缓存上限；键名单一定义在 HawkKeys，MobileApp 启动时读同一份并注入播放器 */
    const val KEY_VIDEO_MB = HawkKeys.CACHE_VIDEO_MB
    /** 视频磁盘缓存开关；键名单一定义在 HawkKeys，MobileApp 启动时读同一份并注入播放器 */
    const val KEY_VIDEO_DISK = HawkKeys.CACHE_VIDEO_DISK
    private const val KEY_HOME_INSTANT = "kp_cache_home_instant"
    private const val KEY_AUTO_MAINTAIN = "kp_cache_auto_maintain"
    private const val KEY_LAST_MAINTAIN = "kp_cache_last_maintain"
    private const val KEY_LAST_CLEAN = "kp_cache_last_clean"
    private const val KEY_LAST_CLEAN_BYTES = "kp_cache_last_clean_bytes"

    val imageMbOptions = listOf(256, 512, 1024, 2048)
    val videoMbOptions = listOf(256, 512, 1024, 2048)
    /** 网络请求（DoH/接口）缓存上限，core 里固定 100MB，计入总预算展示 */
    const val NETWORK_MB = 100

    @Volatile private var homeInstantCache: Boolean? = null

    var homeInstant: Boolean
        get() = homeInstantCache ?: read(KEY_HOME_INSTANT, true).also { homeInstantCache = it }
        set(value) { homeInstantCache = value; Hawk.put(KEY_HOME_INSTANT, value) }

    var imageCacheMb: Int
        get() = read(KEY_IMAGE_MB, 512).coerceIn(64, 4096)
        set(value) { Hawk.put(KEY_IMAGE_MB, value.coerceIn(64, 4096)) }

    var videoCacheMb: Int
        get() = read(KEY_VIDEO_MB, 512).coerceIn(64, 4096)
        set(value) { Hawk.put(KEY_VIDEO_MB, value.coerceIn(64, 4096)) }

    @Volatile private var videoDiskCacheState: Boolean? = null

    /**
     * 视频磁盘缓存开关，默认开（与紫映一致）：播放时下载的分片同时写入磁盘，
     * 同一次播放拖回已播位置直接读磁盘；关掉纯内存缓冲、不读不写磁盘，
     * 已缓存文件保留不清。切换后重新进入播放生效，注入即时完成。
     */
    var videoDiskCache: Boolean
        get() = videoDiskCacheState ?: read(KEY_VIDEO_DISK, true).also { videoDiskCacheState = it }
        set(value) {
            videoDiskCacheState = value
            Hawk.put(KEY_VIDEO_DISK, value)
            xyz.doikki.videoplayer.exo.ExoMediaSourceHelper.setDiskCacheEnabled(value)
        }

    var autoMaintain: Boolean
        get() = read(KEY_AUTO_MAINTAIN, true)
        set(value) { Hawk.put(KEY_AUTO_MAINTAIN, value) }

    var lastMaintainAt: Long
        get() = read(KEY_LAST_MAINTAIN, 0L)
        set(value) { Hawk.put(KEY_LAST_MAINTAIN, value) }

    var lastCleanAt: Long
        get() = read(KEY_LAST_CLEAN, 0L)
        set(value) { Hawk.put(KEY_LAST_CLEAN, value) }

    var lastCleanBytes: Long
        get() = read(KEY_LAST_CLEAN_BYTES, 0L)
        set(value) { Hawk.put(KEY_LAST_CLEAN_BYTES, value) }

    private fun <T> read(key: String, fallback: T): T = runCatching { Hawk.get(key, fallback) }.getOrNull() ?: fallback
}

/** 冷启动首页出现时间的统计。 */
object CacheStats {
    private const val KEY = "kp_cache_stats_v1"

    class Totals(
        /** 最近一次冷启动：上次的首页出现用了多久，-1 表示那次没有快照可用 */
        val homeInstantMs: Long,
        /** 同一次冷启动：最新内容到齐用了多久 */
        val homeLiveMs: Long,
        val homeStartupAt: Long,
    )

    private val lock = Any()
    @Volatile private var base: Totals? = null

    fun recordHomeStartup(instantMs: Long, liveMs: Long) = synchronized(lock) {
        val next = Totals(instantMs, liveMs, System.currentTimeMillis())
        base = next
        runCatching {
            Hawk.put(KEY, JSONObject()
                .put("instant", next.homeInstantMs).put("live", next.homeLiveMs).put("at", next.homeStartupAt)
                .toString())
        }
        Unit
    }

    fun snapshot(): Totals = synchronized(lock) { base() }

    fun reset() = synchronized(lock) {
        base = Totals(-1, -1, 0)
        runCatching { Hawk.delete(KEY) }
        Unit
    }

    private fun base(): Totals = base ?: runCatching {
        val o = JSONObject(Hawk.get<String>(KEY) ?: "{}")
        Totals(o.optLong("instant", -1), o.optLong("live", -1), o.optLong("at"))
    }.getOrElse { Totals(-1, -1, 0) }.also { base = it }
}
