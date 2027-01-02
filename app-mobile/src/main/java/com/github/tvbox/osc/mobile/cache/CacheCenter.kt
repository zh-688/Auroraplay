package com.github.tvbox.osc.mobile.cache

import android.content.Context
import android.os.StatFs
import com.github.tvbox.osc.mobile.data.DetailDiskCache
import com.github.tvbox.osc.mobile.data.HomeSnapshotStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 存储页里的一类缓存。受保护的是用户数据，不进「全部清理」，只在对应页面里管理 */
enum class CacheKind(val protected: Boolean = false) {
    Image, Video, Home, Detail, Spider, Network, Temp,
    Wallpaper(protected = true),
    /** 弹幕字体、导航图标、诊断日志：用户文件，只统计不进清理 */
    UserFiles(protected = true),
}

/**
 * [bytes] 当前占用；[items] 条目数（-1 表示数不清，比如目录里混着各种文件）；
 * [reclaimable] 智能清理能放心删的部分（过期资料、下载残留），删了不影响任何正在用的内容。
 */
class CacheCategory(val kind: CacheKind, val bytes: Long, val items: Int, val reclaimable: Long)

class CacheReport(
    val categories: List<CacheCategory>,
    val deviceFree: Long,
    val deviceTotal: Long,
    /** 图片缓存这次进程实际生效的上限 */
    val imageMaxBytes: Long,
    val scannedAt: Long,
) {
    val total: Long get() = categories.sumOf { it.bytes }
    val clearable: Long get() = categories.filter { !it.kind.protected }.sumOf { it.bytes }
    val protectedBytes: Long get() = categories.filter { it.kind.protected }.sumOf { it.bytes }
    val reclaimable: Long get() = categories.sumOf { it.reclaimable }
    fun of(kind: CacheKind): CacheCategory? = categories.firstOrNull { it.kind == kind }
}

/** 清理结果：[reloadHome] 为真时爬虫包没了，首页要按接口重新加载 */
class CleanResult(val freed: Long, val reloadHome: Boolean)

/**
 * 所有缓存的总账：哪个目录归哪一类、怎么清、每天的自动维护。
 * 只在后台线程做文件操作；内存里的缓存（爬虫实例、Coil 内存层）在清的时候顺手放掉。
 */
object CacheCenter {

    private const val DAY = 24L * 60 * 60 * 1000
    private const val SNAPSHOT_STALE_MS = 14 * DAY

    private val spiderCacheDirs = setOf("jar", "py", "catvod_jsapi", "jsfile")
    private val networkCacheDirs = setOf("dohcache", "WebView", "org.chromium.android_webview")
    private const val COIL_DIR = "coil3_disk_cache"
    private const val VIDEO_DIR = "exo-video-cache"



    suspend fun scan(context: Context): CacheReport = withContext(Dispatchers.IO) {
        val cacheDir = context.cacheDir
        val filesDir = context.filesDir
        var spider = 0L
        var network = 0L
        var video = 0L
        var temp = 0L
        var tempReclaimable = 0L
        var tempItems = 0
        cacheDir.listFiles().orEmpty().forEach { file ->
            when {
                file.name == COIL_DIR -> Unit
                file.name == "py" -> spider += sizeOfExcept(file, "host-local")
                file.name in spiderCacheDirs -> spider += sizeOf(file)
                file.name in networkCacheDirs -> network += sizeOf(file)
                // 备份工作区正在用，计入占用但不可回收，清理也不碰；
                // 超过一天的只可能是进程被杀留下的残留，算可回收
                file.name.startsWith("local-backup-") -> {
                    val size = sizeOf(file)
                    temp += size
                    tempItems++
                    if (System.currentTimeMillis() - file.lastModified() > DAY) {
                        tempReclaimable += size
                    }
                }
                else -> {
                    val size = sizeOf(file)
                    temp += size
                    tempItems++
                    tempReclaimable += size
                }
            }
        }
        context.externalCacheDir?.listFiles().orEmpty().forEach { file ->
            if (file.name == VIDEO_DIR) {
                video += sizeOf(file)
            } else if (file.name.startsWith("qjscache_")) {
                spider += sizeOf(file)
            } else {
                val size = sizeOf(file)
                temp += size
                tempItems++
                tempReclaimable += size
            }
        }
        spider += sizeOf(File(filesDir, "csp"))

        val loader = runCatching { coil3.SingletonImageLoader.get(context) }.getOrNull()
        val disk = loader?.diskCache
        val imageBytes = runCatching { disk?.size }.getOrNull() ?: sizeOf(File(cacheDir, COIL_DIR))
        val imageItems = runCatching {
            File(cacheDir, COIL_DIR).listFiles { f -> f.name.endsWith(".1") }?.size
        }.getOrNull() ?: -1

        val (homeBytes, homeItems, homeStale) = HomeSnapshotStore.usage(SNAPSHOT_STALE_MS)
        val (detailBytes, detailItems) = DetailDiskCache.usage()

        val stat = runCatching { StatFs(filesDir.absolutePath) }.getOrNull()
        CacheReport(
            categories = listOf(
                CacheCategory(CacheKind.Image, imageBytes, imageItems, 0L),
                CacheCategory(CacheKind.Video, video, -1, 0L),
                CacheCategory(CacheKind.Home, homeBytes, homeItems, homeStale),
                CacheCategory(CacheKind.Detail, detailBytes, detailItems, 0L),
                CacheCategory(CacheKind.Spider, spider, -1, 0L),
                CacheCategory(CacheKind.Network, network, -1, 0L),
                CacheCategory(CacheKind.Temp, temp, tempItems, tempReclaimable),
                CacheCategory(CacheKind.Wallpaper, sizeOf(File(filesDir, "wallpaper_cache")), -1, 0L),
                CacheCategory(
                    CacheKind.UserFiles,
                    sizeOf(File(filesDir, "danmaku_fonts")) + sizeOf(File(filesDir, "nav_icons")) +
                        sizeOf(File(context.getExternalFilesDir(null) ?: filesDir, "diagnostics")),
                    -1, 0L,
                ),
            ),
            deviceFree = stat?.availableBytes ?: 0L,
            deviceTotal = stat?.totalBytes ?: 0L,
            imageMaxBytes = runCatching { disk?.maxSize }.getOrNull() ?: 0L,
            scannedAt = System.currentTimeMillis(),
        )
    }

    /** 清理指定类别；受保护的类别会被忽略。 */
    suspend fun clear(context: Context, kinds: Set<CacheKind>): CleanResult {
        val wanted = kinds.filterNot { it.protected }.toSet()
        var reload = false
        val freed = withContext(Dispatchers.IO) {
            var freed = 0L
            for (kind in wanted) {
                freed += when (kind) {
                    CacheKind.Image -> clearImages(context)
                    CacheKind.Video -> runCatching {
                        com.github.tvbox.osc.player.exo.ExoMediaSourceHelper.getInstance(context).clearDiskCache()
                    }.getOrDefault(0L)
                    CacheKind.Home -> {
                        val before = HomeSnapshotStore.usage(0L).first
                        HomeSnapshotStore.clear()
                        before
                    }
                    CacheKind.Detail -> {
                        val before = DetailDiskCache.usage().first
                        DetailDiskCache.clear()
                        before
                    }
                    CacheKind.Spider -> {
                        reload = true
                        val before = spiderBytes(context)
                        com.github.tvbox.osc.util.FileUtils.clearSpiderCacheFiles()
                        deleteChildren(File(context.cacheDir, "jsfile"))
                        (before - spiderBytes(context)).coerceAtLeast(0L)
                    }
                    CacheKind.Network -> {
                        var bytes = deleteChildren(File(context.cacheDir, "dohcache"))
                        // WebView 正在用的数据库不碰，只删 HTTP 缓存和编译缓存
                        listOf("WebView/Default/HTTP Cache", "WebView/Default/Code Cache", "org.chromium.android_webview")
                            .forEach { bytes += deleteChildren(File(context.cacheDir, it)) }
                        bytes
                    }
                    CacheKind.Temp -> clearTemp(context)
                    CacheKind.Wallpaper -> 0L
                    CacheKind.UserFiles -> 0L
                }
            }
            freed
        }
        if (reload) {
            // 光删文件不够：内存里的 spider 和已编译的包还活着
            runCatching { com.github.tvbox.osc.api.ApiConfig.get().clearSpiderCache() }
            runCatching { com.github.tvbox.osc.viewmodel.SourceViewModel.clearRuntimeCache() }
        }
        return CleanResult(freed, reload)
    }

    /** 智能清理：两周没用的首页快照、下载和备份残留。正在用的内容一律不动 */
    suspend fun smartClean(context: Context): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        freed += runCatching { HomeSnapshotStore.trim(SNAPSHOT_STALE_MS) }.getOrDefault(0L)
        freed += runCatching { clearTemp(context) }.getOrDefault(0L)
        freed
    }

    /** 每天最多一次，悄悄做智能清理 */
    suspend fun maintainIfDue(context: Context) {
        if (!CachePrefs.autoMaintain) return
        val now = System.currentTimeMillis()
        if (now - CachePrefs.lastMaintainAt in 0 until DAY) return
        CachePrefs.lastMaintainAt = now
        val freed = runCatching { smartClean(context) }.getOrDefault(0L)
        android.util.Log.i("CacheCenter", "daily maintenance freed ${freed shr 10} KB")
    }


    private fun clearImages(context: Context): Long {
        val loader = runCatching { coil3.SingletonImageLoader.get(context) }.getOrNull()
        runCatching { loader?.memoryCache?.clear() }
        val disk = loader?.diskCache
        if (disk == null) return deleteChildren(File(context.cacheDir, COIL_DIR))
        val before = runCatching { disk.size }.getOrDefault(0L)
        runCatching { disk.clear() }
        return before
    }

    private fun clearTemp(context: Context): Long {
        var freed = 0L
        context.cacheDir.listFiles().orEmpty().forEach { file ->
            val name = file.name
            if (name == COIL_DIR || name in spiderCacheDirs || name in networkCacheDirs) return@forEach
            // 备份工作区只删超过一天的残留：正在备份/恢复的目录一律不动，
            // 进程被杀留下的不删会一直攒着（里面可能有整份备份副本）
            if (name.startsWith("local-backup-") &&
                System.currentTimeMillis() - file.lastModified() <= DAY) return@forEach
            freed += deleteTree(file)
        }
        context.externalCacheDir?.listFiles().orEmpty().forEach { file ->
            // 视频缓存有自己的类别和清理路径，临时清理不直接删它的目录
            if (!file.name.startsWith("qjscache_") && file.name != VIDEO_DIR) freed += deleteTree(file)
        }
        return freed
    }

    private fun spiderBytes(context: Context): Long {
        var bytes = sizeOf(File(context.filesDir, "csp"))
        spiderCacheDirs.forEach {
            val dir = File(context.cacheDir, it)
            bytes += if (it == "py") sizeOfExcept(dir, "host-local") else sizeOf(dir)
        }
        context.externalCacheDir?.listFiles { f -> f.name.startsWith("qjscache_") }?.forEach { bytes += sizeOf(it) }
        return bytes
    }

    /** 目录大小但不算指定子项（py/host-local 是 self.local 用户数据，不算蜘蛛缓存）。 */
    private fun sizeOfExcept(dir: File, exceptName: String): Long =
        dir.listFiles().orEmpty().filter { it.name != exceptName }.sumOf { sizeOf(it) }

    private fun sizeOf(file: File): Long = when {
        !file.exists() -> 0L
        file.isFile -> file.length()
        else -> runCatching { file.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
    }

    private fun deleteChildren(dir: File): Long {
        var freed = 0L
        dir.listFiles()?.forEach { freed += deleteTree(it) }
        return freed
    }

    private fun deleteTree(file: File): Long {
        val size = sizeOf(file)
        return if (file.deleteRecursively()) size else size - sizeOf(file)
    }
}
