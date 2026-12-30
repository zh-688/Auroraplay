package com.github.tvbox.osc.mobile.cache

import com.github.tvbox.osc.mobile.data.PrefsKeys

import android.content.Context
import com.github.tvbox.osc.util.Prefs
import org.json.JSONObject
import java.io.File

/** 壳子自己的持久缓存都放这里：免备份目录，系统清理空间时不会动，卸载时一起删 */
object KpCacheDirs {
    fun root(context: Context): File = File(context.noBackupFilesDir, "kp_cache")
    fun home(context: Context): File = File(root(context), "home")
    fun detail(context: Context): File = File(root(context), "detail")
}

/** 缓存策略。频繁读的值在内存里留一份。 */
object CachePrefs {
    /** 图片缓存上限；键名单一定义在 PrefsKeys，MobileApp 启动时读同一份 */
    const val KEY_IMAGE_MB = PrefsKeys.CACHE_IMAGE_MB
    /** 视频缓存上限；键名单一定义在 PrefsKeys，MobileApp 启动时读同一份并注入播放器 */
    const val KEY_VIDEO_MB = PrefsKeys.CACHE_VIDEO_MB
    /** 视频磁盘缓存开关；键名单一定义在 PrefsKeys，MobileApp 启动时读同一份并注入播放器 */
    const val KEY_VIDEO_DISK = PrefsKeys.CACHE_VIDEO_DISK
    private const val KEY_HOME_INSTANT = "kp_cache_home_instant"
    private const val KEY_SNAPSHOT_QUIET_MIN = "kp_cache_snapshot_quiet_min"
    private const val KEY_SNAPSHOT_KEEP_HOURS = "kp_cache_snapshot_keep_hours"
    private const val KEY_SNAPSHOT_MAX_FILES = "kp_cache_snapshot_max_files"
    private const val KEY_SNAPSHOT_EXPIRE_DAYS = "kp_cache_snapshot_expire_days"
    private const val KEY_DETAIL_CACHE = "kp_cache_detail_memory"
    private const val KEY_DETAIL_CACHE_MIN = "kp_cache_detail_memory_min"
    private const val KEY_DETAIL_DISK_CACHE = "kp_cache_detail_disk"
    private const val KEY_DETAIL_DISK_HOURS = "kp_cache_detail_disk_hours"
    private const val KEY_AUTO_MAINTAIN = "kp_cache_auto_maintain"
    private const val KEY_LAST_MAINTAIN = "kp_cache_last_maintain"
    private const val KEY_LAST_CLEAN = "kp_cache_last_clean"
    private const val KEY_LAST_CLEAN_BYTES = "kp_cache_last_clean_bytes"

    val imageMbOptions = listOf(256, 512, 1024, 2048)
    val videoMbOptions = listOf(256, 512, 1024, 2048)
    /** 网络请求（DoH/接口）缓存上限，core 里固定 100MB，计入总预算展示 */
    const val NETWORK_MB = 100

    /** 快照不联网时长档位（分钟）：0 = 每次进首页都后台换新；默认 30 */
    val snapshotQuietMinOptions = listOf(0, 10, 30, 60, 180, 360)
    /** 快照自动换新档位（小时）：超过就进首页直接换屏；默认 24 */
    val snapshotKeepHoursOptions = listOf(6, 12, 24, 72, 168)
    /** 快照最多保留份数档位（每接口 + 站源一份）；默认 24 */
    val snapshotMaxFilesOptions = listOf(8, 16, 24, 48)
    /** 快照过期天数档位：超过没更新就删；默认 30 */
    val snapshotExpireDaysOptions = listOf(7, 14, 30, 90)
    /** 详情内存缓存时长档位（分钟）；默认 10，播放链接带签名不宜太久 */
    val detailCacheMinOptions = listOf(1, 3, 5, 10, 30, 60)
    /** 详情磁盘缓存时长档位（小时）；默认 24，重启还在，过期链接靠详情页刷新按钮兜底 */
    val detailDiskHoursOptions = listOf(1, 6, 12, 24, 72, 168)

    var homeInstant: Boolean
        get() = read(KEY_HOME_INSTANT, true)
        set(value) { write(KEY_HOME_INSTANT, value) }

    /** 快照存了不到这个时长，进首页/切分类不联网；够旧才后台静默换新 */
    var snapshotQuietMin: Int
        get() = read(KEY_SNAPSHOT_QUIET_MIN, 30).coerceIn(0, 1440)
        set(value) { write(KEY_SNAPSHOT_QUIET_MIN, value) }

    val snapshotQuietMs: Long get() = snapshotQuietMin * 60_000L

    /** 快照超过这个时长，进首页下好直接换屏，不再只存着等下拉 */
    var snapshotKeepHours: Int
        get() = read(KEY_SNAPSHOT_KEEP_HOURS, 24).coerceIn(1, 720)
        set(value) { write(KEY_SNAPSHOT_KEEP_HOURS, value) }

    val snapshotKeepMs: Long get() = snapshotKeepHours * 3_600_000L

    /** 快照最多保留份数，超出删最久没用的 */
    var snapshotMaxFiles: Int
        get() = read(KEY_SNAPSHOT_MAX_FILES, 24).coerceIn(1, 200)
        set(value) { write(KEY_SNAPSHOT_MAX_FILES, value) }

    /** 快照超过这个天数没更新就过期删除，也不再拿来秒开 */
    var snapshotExpireDays: Int
        get() = read(KEY_SNAPSHOT_EXPIRE_DAYS, 30).coerceIn(1, 365)
        set(value) { write(KEY_SNAPSHOT_EXPIRE_DAYS, value) }

    val snapshotExpireMs: Long get() = snapshotExpireDays * 86_400_000L

    /** 详情内存缓存开关，默认开：时长内重进同一详情不联网，关应用即清，不落盘 */
    var detailCache: Boolean
        get() = read(KEY_DETAIL_CACHE, true)
        set(value) { write(KEY_DETAIL_CACHE, value) }

    /** 详情内存缓存时长（分钟），超过重新请求详情 */
    var detailCacheMin: Int
        get() = read(KEY_DETAIL_CACHE_MIN, 10).coerceIn(1, 720)
        set(value) { write(KEY_DETAIL_CACHE_MIN, value.coerceIn(1, 720)) }

    val detailCacheMs: Long get() = detailCacheMin * 60_000L

    /** 详情磁盘缓存开关，默认开：内存没命中再读磁盘，关应用/重启后仍在 */
    var detailDiskCache: Boolean
        get() = read(KEY_DETAIL_DISK_CACHE, true)
        set(value) {
            val wasOn = detailDiskCache
            write(KEY_DETAIL_DISK_CACHE, value)
            // 只在关开关这一刻清一次目录（后台线程），进详情不再反复扫删
            if (wasOn && !value) {
                Thread {
                    runCatching { com.github.tvbox.osc.mobile.data.DetailDiskCache.clear() }
                }.apply { isDaemon = true }.start()
            }
        }

    /** 详情磁盘缓存时长（小时），超过重新请求详情 */
    var detailDiskHours: Int
        get() = read(KEY_DETAIL_DISK_HOURS, 24).coerceIn(1, 720)
        set(value) { write(KEY_DETAIL_DISK_HOURS, value.coerceIn(1, 720)) }

    val detailDiskMs: Long get() = detailDiskHours * 3_600_000L

    var imageCacheMb: Int
        get() = read(KEY_IMAGE_MB, 512).coerceIn(64, 4096)
        set(value) { write(KEY_IMAGE_MB, value.coerceIn(64, 4096)) }

    var videoCacheMb: Int
        get() = read(KEY_VIDEO_MB, 512).coerceIn(64, 4096)
        set(value) { write(KEY_VIDEO_MB, value.coerceIn(64, 4096)) }

    /**
     * 视频磁盘缓存开关，默认开（与紫映一致）：播放时下载的分片同时写入磁盘，
     * 同一次播放拖回已播位置直接读磁盘；关掉纯内存缓冲、不读不写磁盘，
     * 已缓存文件保留不清。切换后重新进入播放生效，注入即时完成。
     */
    var videoDiskCache: Boolean
        get() = read(KEY_VIDEO_DISK, true)
        set(value) {
            write(KEY_VIDEO_DISK, value)
            xyz.doikki.videoplayer.exo.ExoMediaSourceHelper.setDiskCacheEnabled(value)
        }

    var autoMaintain: Boolean
        get() = read(KEY_AUTO_MAINTAIN, true)
        set(value) { write(KEY_AUTO_MAINTAIN, value) }

    var lastMaintainAt: Long
        get() = read(KEY_LAST_MAINTAIN, 0L)
        set(value) { write(KEY_LAST_MAINTAIN, value) }

    var lastCleanAt: Long
        get() = read(KEY_LAST_CLEAN, 0L)
        set(value) { write(KEY_LAST_CLEAN, value) }

    var lastCleanBytes: Long
        get() = read(KEY_LAST_CLEAN_BYTES, 0L)
        set(value) { write(KEY_LAST_CLEAN_BYTES, value) }

    /** 内存缓存：频繁读的值在内存里留一份，策略值进程内只读一次，写时同步更新 */
    private val memory = java.util.concurrent.ConcurrentHashMap<String, Any>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> read(key: String, fallback: T): T =
        (memory[key] as? T) ?: (runCatching { Prefs.get(key, fallback) }.getOrNull() ?: fallback)
            .also { if (it != null) memory[key] = it as Any }

    private fun write(key: String, value: Any) {
        memory[key] = value
        Prefs.put(key, value)
    }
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
            Prefs.put(KEY, JSONObject()
                .put("instant", next.homeInstantMs).put("live", next.homeLiveMs).put("at", next.homeStartupAt)
                .toString())
        }
        Unit
    }

    fun snapshot(): Totals = synchronized(lock) { base() }

    fun reset() = synchronized(lock) {
        base = Totals(-1, -1, 0)
        runCatching { Prefs.delete(KEY) }
        Unit
    }

    private fun base(): Totals = base ?: runCatching {
        val o = JSONObject(Prefs.get<String>(KEY) ?: "{}")
        Totals(o.optLong("instant", -1), o.optLong("live", -1), o.optLong("at"))
    }.getOrElse { Totals(-1, -1, 0) }.also { base = it }
}
