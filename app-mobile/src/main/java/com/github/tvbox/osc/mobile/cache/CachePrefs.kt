package com.github.tvbox.osc.mobile.cache

import android.content.Context
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import org.json.JSONObject
import java.io.File

/** 壳子自己的持久缓存都放这里：免备份目录，系统清理空间时不会动，卸载时一起删 */
object KpCacheDirs {
    fun root(context: Context): File = File(context.noBackupFilesDir, "kp_cache")
    fun home(context: Context): File = File(root(context), "home")
    fun detail(context: Context): File = File(root(context), "detail")
}

/** 缓存策略。键名、默认值、范围在注册表 [Settings] 的 CACHE 组登记；频繁读的值在内存里留一份。 */
object CachePrefs {
    private const val KEY_LAST_MAINTAIN = "kp_cache_last_maintain"
    private const val KEY_LAST_CLEAN = "kp_cache_last_clean"
    private const val KEY_LAST_CLEAN_BYTES = "kp_cache_last_clean_bytes"

    val imageMbOptions = listOf(256, 512, 1024, 2048)
    val videoMbOptions = listOf(256, 512, 1024, 2048)
    /** 网络请求（DoH）缓存上限，core 里固定 5MB（DoH 关闭不建），计入总预算展示 */
    const val NETWORK_MB = 5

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
        get() = read(Settings.CACHE_HOME_INSTANT)
        set(value) { write(Settings.CACHE_HOME_INSTANT, value) }

    /** 快照存了不到这个时长，进首页/切分类不联网；够旧才后台静默换新 */
    var snapshotQuietMin: Int
        get() = read(Settings.CACHE_SNAPSHOT_QUIET_MIN)
        set(value) { write(Settings.CACHE_SNAPSHOT_QUIET_MIN, value) }

    val snapshotQuietMs: Long get() = snapshotQuietMin * 60_000L

    /** 快照超过这个时长，进首页下好直接换屏，不再只存着等下拉 */
    var snapshotKeepHours: Int
        get() = read(Settings.CACHE_SNAPSHOT_KEEP_HOURS)
        set(value) { write(Settings.CACHE_SNAPSHOT_KEEP_HOURS, value) }

    val snapshotKeepMs: Long get() = snapshotKeepHours * 3_600_000L

    /** 快照最多保留份数，超出删最久没用的 */
    var snapshotMaxFiles: Int
        get() = read(Settings.CACHE_SNAPSHOT_MAX_FILES)
        set(value) { write(Settings.CACHE_SNAPSHOT_MAX_FILES, value) }

    /** 快照超过这个天数没更新就过期删除，也不再拿来秒开 */
    var snapshotExpireDays: Int
        get() = read(Settings.CACHE_SNAPSHOT_EXPIRE_DAYS)
        set(value) { write(Settings.CACHE_SNAPSHOT_EXPIRE_DAYS, value) }

    val snapshotExpireMs: Long get() = snapshotExpireDays * 86_400_000L

    /** 详情内存缓存开关，默认开：时长内重进同一详情不联网，关应用即清，不落盘 */
    var detailCache: Boolean
        get() = read(Settings.CACHE_DETAIL_MEMORY)
        set(value) { write(Settings.CACHE_DETAIL_MEMORY, value) }

    /** 详情内存缓存时长（分钟），超过重新请求详情 */
    var detailCacheMin: Int
        get() = read(Settings.CACHE_DETAIL_MEMORY_MIN)
        set(value) { write(Settings.CACHE_DETAIL_MEMORY_MIN, value) }

    val detailCacheMs: Long get() = detailCacheMin * 60_000L

    /** 详情磁盘缓存开关，默认开：内存没命中再读磁盘，关应用/重启后仍在 */
    var detailDiskCache: Boolean
        get() = read(Settings.CACHE_DETAIL_DISK)
        set(value) {
            val wasOn = detailDiskCache
            write(Settings.CACHE_DETAIL_DISK, value)
            // 只在关开关这一刻清一次目录（后台线程），进详情不再反复扫删
            if (wasOn && !value) {
                Thread {
                    runCatching { com.github.tvbox.osc.mobile.data.DetailDiskCache.clear() }
                }.apply { isDaemon = true }.start()
            }
        }

    /** 详情磁盘缓存时长（小时），超过重新请求详情 */
    var detailDiskHours: Int
        get() = read(Settings.CACHE_DETAIL_DISK_HOURS)
        set(value) { write(Settings.CACHE_DETAIL_DISK_HOURS, value) }

    val detailDiskMs: Long get() = detailDiskHours * 3_600_000L

    var imageCacheMb: Int
        get() = read(Settings.CACHE_IMAGE_MB)
        set(value) { write(Settings.CACHE_IMAGE_MB, value) }

    /** 图片缓存键算法：0=老算法全去参数（默认），1=新算法只去认准签名 */
    var imageKeyMode: Int
        get() = read(Settings.CACHE_IMAGE_KEY_MODE)
        set(value) { write(Settings.CACHE_IMAGE_KEY_MODE, value) }

    var videoCacheMb: Int
        get() = read(Settings.CACHE_VIDEO_MB)
        set(value) { write(Settings.CACHE_VIDEO_MB, value) }

    /**
     * 视频磁盘缓存开关，默认关：播放时下载的分片同时写入磁盘，
     * 同一次播放拖回已播位置直接读磁盘；关掉纯内存缓冲、不读不写磁盘，
     * 已缓存文件保留不清。切换后重新进入播放生效，注入即时完成。
     */
    var videoDiskCache: Boolean
        get() = read(Settings.CACHE_VIDEO_DISK)
        set(value) {
            write(Settings.CACHE_VIDEO_DISK, value)
            com.github.tvbox.osc.player.exo.ExoMediaSourceHelper.setDiskCacheEnabled(value)
        }

    var autoMaintain: Boolean
        get() = read(Settings.CACHE_AUTO_MAINTAIN)
        set(value) { write(Settings.CACHE_AUTO_MAINTAIN, value) }

    var lastMaintainAt: Long
        get() = readState(KEY_LAST_MAINTAIN)
        set(value) { writeState(KEY_LAST_MAINTAIN, value) }

    var lastCleanAt: Long
        get() = readState(KEY_LAST_CLEAN)
        set(value) { writeState(KEY_LAST_CLEAN, value) }

    var lastCleanBytes: Long
        get() = readState(KEY_LAST_CLEAN_BYTES)
        set(value) { writeState(KEY_LAST_CLEAN_BYTES, value) }

    /** 内存缓存：频繁读的值在内存里留一份，策略值进程内只读一次，写时同步更新 */
    private val memory = java.util.concurrent.ConcurrentHashMap<String, Any>()

    @Suppress("UNCHECKED_CAST")
    private fun <T> read(setting: Setting<T>): T {
        (memory[setting.key] as? T)?.let { return it }
        // 读失败（Prefs 还没 init 等）只回默认值、不进内存缓存：缓存住的话
        // init 之后也一直读到默认值，用户改过的缓存策略整个进程不生效。
        val loaded = runCatching { setting.get() }.getOrElse { return setting.defaultValue }
        if (loaded != null) memory[setting.key] = loaded as Any
        return loaded
    }

    /** 维护/清理时间戳是状态不是设置，不进注册表，裸键读写（同样走内存缓存）。 */
    private fun readState(key: String): Long {
        (memory[key] as? Long)?.let { return it }
        val loaded = runCatching { Prefs.get(key, 0L) }.getOrElse { return 0L }
        memory[key] = loaded
        return loaded
    }

    private fun writeState(key: String, value: Long) {
        memory[key] = value
        Prefs.put(key, value)
    }

    private fun <T> write(setting: Setting<T>, value: T) {
        val clamped = setting.clamp(value)
        memory[setting.key] = clamped as Any
        setting.put(clamped)
    }

    /**
     * 恢复全部删掉 CACHE 组键后：清内存缓存（下次读回注册表默认值），
     * 视频磁盘缓存开关重新注入播放器。图片/视频缓存上限是启动时读的，
     * 与手动改上限一样下次启动生效。
     */
    fun refreshAfterReset() {
        memory.clear()
        com.github.tvbox.osc.player.exo.ExoMediaSourceHelper.setDiskCacheEnabled(videoDiskCache)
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
