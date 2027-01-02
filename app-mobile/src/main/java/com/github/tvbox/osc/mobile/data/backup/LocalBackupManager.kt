package com.github.tvbox.osc.mobile.data.backup

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Environment
import android.os.Looper
import android.util.Log
import androidx.annotation.WorkerThread
import com.github.tvbox.osc.cache.PlayProgress
import com.github.tvbox.osc.cache.ProgressStore
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.cache.VodRecord
import com.github.tvbox.osc.data.AppDataBase
import com.github.tvbox.osc.data.AppDataManager
import com.github.tvbox.osc.mobile.AppName
import com.github.tvbox.osc.mobile.BuildConfig
import com.github.tvbox.osc.mobile.ui.local.LocalConfigImporter
import com.github.tvbox.osc.util.LocalConfigSources
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.locks.ReentrantLock
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.concurrent.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

/**
 * 备份/恢复可勾选的分类。每一项备份内容只属于一类：勾选的分类整体替换
 * （备份里没有的也清掉），没勾选的分类恢复时保持不动。
 */
enum class BackupCategory(val id: String, val label: String, val description: String) {
    SOURCES("interfaces", "接口与站源", when { com.github.tvbox.osc.mobile.PyOnly -> "接口地址、本地 py 站源、站源本地数据"; com.github.tvbox.osc.mobile.NoPy -> "接口地址、本地 js 站源、本地配置包、站源本地数据"; else -> "接口地址、本地 py/js 站源、本地配置包、站源本地数据" }),
    SETTINGS("settings", "播放与应用设置", "播放、字幕、弹幕、缓存等设置，含弹幕字体"),
    LIBRARY("library", "历史、收藏与进度", "播放历史、收藏、播放进度、观看时长、搜索历史"),
    APPEARANCE("appearance", "主题、壁纸与导航", "主题与导航方案、壁纸文件、导航图标"),
    ;

    companion object {
        val ALL: Set<BackupCategory> = entries.toSet()
    }
}

private typealias Kind = BackupRules.Kind

data class BackupSummary(
    val createdAt: Long, val records: Int, val collections: Int, val progressEntries: Int,
    val preferences: Int, val files: Int, val appVersion: String,
    /** 备份含 Shiguang/sources 下的 py/js 站源，恢复写入需要「所有文件访问」权限。 */
    val needsAllFilesAccess: Boolean = false,
    /** 这份备份实际包含的分类（旧备份按内容推断）；计数只算这些分类。 */
    val categories: List<BackupCategory> = BackupCategory.entries,
)

/**
 * 备份格式 v2（类型化 DTO，2026-12-31 存储批 3）：zip 里一份 backup.json + assets/ 配套文件。
 * backup.json 即 [BackupDto]：设置按注册表（[Settings]）逐键校验类型与范围，接口等数据键按
 * 显式清单（DATA_KEYS/DATA_PREFIXES）校验，历史/收藏/进度是 Room 实体整表；路径存逻辑引用
 * （asset:<组>/<文件名>，本地配置 clan 前缀单列一字段），恢复按当前目录展开。不再反射数据库
 * 结构、不再对整包偏好做路径字符串手术。旧版 v1 备份作废：导入明确提示重新备份，不崩不半恢复。
 *
 * 包含：注册表设置（STATE 组除外，逐键显式写全、含默认值与关掉的开关，不靠「没写=默认」猜；
 * 默认 null 的播种键与字幕上移没存过时保持缺席，恢复后仍按旧键播种）、接口与数据键、历史/收藏/
 * 播放进度、观看时长、音轨记忆、站源文件（Shiguang/sources 的 py/js/sources.json）、本地配置包
 * （local_configs 全量，关联包快照当前内容）、弹幕字体、壁纸文件与历史、导航图标（nav_icons）、
 * self.local 数据（.json）。
 * 不包含：缓存（图片/视频/快照/详情/csp/已下载字幕）、缓存统计与维护时间戳、spider 的 cache_*
 * 临时键、STATE 状态键、壁纸库设备 ID、本地配置 SAF 授权元数据（不可转移，恢复后关联包变普通
 * 副本，需重新关联）。恢复整轮替换：备份写了的设置/数据键按备份值、配套目录与备份一致（sources
 * 只动托管文件）；旧备份没覆盖的普通设置保留当前值（不被默认值冲掉，如历史与收藏开关），播种键
 * 缺席仍清掉走旧键播种，数据键缺席回默认/清空，未知键与上述保留键保持当前值；任一步失败整轮
 * 回滚，成功后由界面重启应用。
 *
 * 分类勾选（2026-12-31）：备份可只选部分分类，未选分类不写入文件，文件里记明实际包含的
 * 分类（[BackupDto.categories]）；恢复只显示/只恢复勾选分类，未勾选分类的现有数据（设置键、
 * 数据库表、配套目录）一概不动，回滚也只动勾选分类。没有分类字段的旧 v2 备份按实际内容推断
 * 可用分类（旧备份是全量捕获，某类完全没内容就不显示那一类）。只恢复历史收藏或只恢复接口时，
 * 两边靠接口地址对上号：对不上的记录不会被删，只是点开可能播不了，另一类恢复回来即重新对上。
 *
 * 恢复原子性（journal）：改数据前先把备份载荷与勾选类别落盘到私有 journal
 * （[RestoreJournal]），成功或正常回滚后删除；进程中途被杀则 journal 残留，
 * 下次启动 [recoverPendingRestore] 整轮重跑并重启进程，不留无提示的混合态。
 * 恢复全程关后台写入闸门（[RestoreGate]），历史 checkpoint/播放进度/观看时长
 * 的后台写入丢弃，不把旧进度盖回恢复结果。备份格式不变，旧备份照常恢复。
 */
object LocalBackupManager {
    private val operationLock = ReentrantLock()
    private val gson = Gson()
    private const val FORMAT = "shiguang.backup"
    private const val VERSION = 2
    private const val MAX_JSON_BYTES = 32L * 1024 * 1024
    private const val MAX_FILE_BYTES = 64L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 256L * 1024 * 1024
    private const val MAX_ARCHIVE_BYTES = 192L * 1024 * 1024
    private const val MAX_ENTRIES = 4096
    private const val MAX_ROWS = 200_000
    private const val MAX_LOCAL_CONFIG_DEPTH = 32
    private const val LOCAL_CONFIGS = "local_configs"
    private const val OLD_BACKUP_MESSAGE = "这是旧版备份，格式已作废，不能恢复。请在当前版本重新备份后再导入"
    private val PREF_FILES = listOf(Prefs.NAME, "watch_time", "audio_track_prefs")

    @WorkerThread
    fun export(
        context: Context, uri: Uri, categories: Set<BackupCategory> = BackupCategory.ALL,
    ): BackupSummary = guarded("备份失败") {
        operationLock.withLock {
            withWorkspace(context) { workspace ->
                val archive = File(workspace, "export.shiguangbackup")
                val summary = exportToFile(BackupStore.create(context), archive, categories)
                val output = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("无法写入所选备份文件")
                output.use { archive.inputStream().use { input -> copyLimited(input, it, MAX_ARCHIVE_BYTES) } }
                summary
            }
        }
    }

    @WorkerThread
    fun inspect(context: Context, uri: Uri): BackupSummary = guarded("无法读取备份") {
        operationLock.withLock {
            withWorkspace(context) { inspectFile(BackupStore.create(context), copyDocument(context, uri, it)) }
        }
    }

    @WorkerThread
    fun restore(
        context: Context, uri: Uri, categories: Set<BackupCategory> = BackupCategory.ALL,
    ): BackupSummary = guarded("恢复失败") {
        operationLock.withLock {
            withWorkspace(context) { restoreFile(BackupStore.create(context), copyDocument(context, uri, it), categories) }
        }
    }

    internal fun exportToFile(
        store: BackupStore, archive: File, categories: Set<BackupCategory> = BackupCategory.ALL,
    ): BackupSummary = guarded("备份失败") {
        if (categories.isEmpty()) throw IOException("至少选择一类内容再备份")
        ProgressStore.flushWrites()
        withWorkspace(store.context) { workspace ->
            // SAF 读取可能阻塞：关联包快照在 IO_LOCK 外先完成，COPY 包用现有副本。
            // 没勾接口与站源就不碰本地配置包，也不要求站源目录权限。
            val linked = if (BackupCategory.SOURCES in categories) snapshotLinkedPackages(store, workspace) else null
            val staged = synchronized(LocalConfigSources.IO_LOCK) {
                val assets = collectAssets(store, linked, categories)
                if (assets.size + 1 > MAX_ENTRIES) throw IOException("配套文件数量超过备份上限")
                var total = 0L
                assets.entries.mapIndexed { index, (path, source) ->
                    val file = File(workspace, "asset-$index")
                    source.inputStream().use { input -> file.outputStream().use { copyLimited(input, it, MAX_FILE_BYTES) } }
                    total += file.length()
                    if (total > MAX_TOTAL_BYTES) throw IOException("备份内容超过 256 MB 上限")
                    path to file
                }
            }
            val dto = buildDto(store, staged.map { (path, file) -> BackupFileDto(path, file.length(), sha256(file)) }, categories)
            val json = gson.toJson(dto).toByteArray(Charsets.UTF_8)
            if (json.size > MAX_JSON_BYTES) throw IOException("历史和设置数据超过 32 MB 备份上限")
            ZipOutputStream(archive.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json")); zip.write(json); zip.closeEntry()
                staged.forEach { (path, file) ->
                    zip.putNextEntry(ZipEntry("assets/$path"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            if (archive.length() > MAX_ARCHIVE_BYTES) throw IOException("备份文件超过 192 MB 上限")
            inspectFile(store, archive) // 导出前复用恢复校验，确保文件能被当前应用完整读取
        }
    }

    internal fun inspectFile(store: BackupStore, archive: File): BackupSummary = guarded("无法读取备份") {
        withWorkspace(store.context) { validate(store, archive, it).summary }
    }

    /** 启动时处置未完成恢复 journal 的结果，见 [recoverPendingRestore]。 */
    enum class RestoreRecovery { NONE, RECOVERED, FAILED_WILL_RETRY, QUARANTINED, DISCARDED_STAGING }

    /**
     * 启动时发现未完成的恢复 journal 就整轮重跑（进程在恢复中途被杀时，
     * 设置/历史/文件可能只恢复了一半）。须在数据库与 Prefs 就绪后、
     * 界面与播放器起来前调用；主线程调用时内部转 worker 线程并等待
     * （Room 不许主线程查询，且重跑完成前不能让界面读到混合态）。
     * 重跑成功返回 [RestoreRecovery.RECOVERED]，调用方应随即重启进程
     * （与正常恢复一致，内存里的旧设置一并清掉）；失败保留 journal
     * 下次启动再试，达上限或载荷损坏则隔离并提示手动恢复。
     */
    fun recoverPendingRestore(context: Context): RestoreRecovery {
        // 绝大多数启动没有 journal：先廉价判空，不起线程不碰数据库。
        val dir = RestoreJournal.dir(context)
        if (!RestoreJournal.metaFile(dir).isFile && !RestoreJournal.payloadFile(dir).isFile) {
            return RestoreRecovery.NONE
        }
        if (Looper.myLooper() != Looper.getMainLooper()) {
            return operationLock.withLock { recoverPendingRestore(BackupStore.create(context)) }
        }
        var outcome = RestoreRecovery.NONE
        val worker = Thread({
            outcome = runCatching {
                operationLock.withLock { recoverPendingRestore(BackupStore.create(context)) }
            }.onFailure { Log.w("LocalBackup", "恢复 journal 处置失败，下次启动重试", it) }
                .getOrDefault(RestoreRecovery.FAILED_WILL_RETRY)
        }, "restore-journal-recovery")
        worker.start()
        worker.join()
        return outcome
    }

    internal fun recoverPendingRestore(store: BackupStore): RestoreRecovery {
        val dir = store.journalDir
        val metaPresent = RestoreJournal.metaFile(dir).isFile
        val payloadPresent = RestoreJournal.payloadFile(dir).isFile
        val meta = RestoreJournal.readMeta(dir)
        val categories = meta?.let { RestoreJournalRules.parseCategories(it.categories) }
        val decision = RestoreJournalRules.decide(
            metaPresent, payloadPresent,
            meta != null && RestoreJournal.payloadIntact(dir, meta),
            categories != null, meta?.attempts ?: 0,
        )
        return when (decision) {
            RestoreJournalDecision.NONE -> RestoreRecovery.NONE
            RestoreJournalDecision.DISCARD_STAGING -> {
                // meta 没落盘 = 还没开始改数据，暂存载荷直接丢弃。
                RestoreJournal.clear(dir)
                Log.i("LocalBackup", "丢弃未开始的恢复暂存记录")
                RestoreRecovery.DISCARDED_STAGING
            }
            RestoreJournalDecision.QUARANTINE -> {
                RestoreJournal.quarantine(dir)
                RestoreRecovery.QUARANTINED
            }
            RestoreJournalDecision.RERUN -> {
                val pending = checkNotNull(meta); val selected = checkNotNull(categories)
                Log.w("LocalBackup", "发现未完成的恢复（第 ${pending.attempts + 1} 次尝试），自动重跑")
                try {
                    RestoreJournal.bumpAttempts(dir, pending)
                    restoreFile(store, RestoreJournal.payloadFile(dir), selected, journaled = false)
                    RestoreJournal.clear(dir)
                    Log.i("LocalBackup", "未完成的恢复已重跑完成")
                    RestoreRecovery.RECOVERED
                } catch (failure: Throwable) {
                    // journal 保留：下次启动再试（次数已计数，达上限隔离）。
                    Log.w("LocalBackup", "未完成的恢复重跑失败，下次启动重试", failure)
                    RestoreRecovery.FAILED_WILL_RETRY
                }
            }
        }
    }

    internal fun restoreFile(
        store: BackupStore, archive: File, categories: Set<BackupCategory> = BackupCategory.ALL,
        journaled: Boolean = true,
    ): BackupSummary = guarded("恢复失败") {
        // 关闸后再刷进度队列：关闸前排队的进度先落盘（恢复整表替换会盖掉），
        // 关闸后的历史/进度/观看时长后台写入一律丢弃，不盖回恢复结果。
        if (categories.isEmpty()) throw IOException("至少选择一类内容再恢复")
        RestoreGate.acquire()
        var journalWritten = false
        var keepJournal = false
        try {
            ProgressStore.flushWrites()
            // 先把载荷与勾选类别落盘 journal 再动任何数据：中途被杀下次
            // 启动整轮重跑，不留无提示的混合态。重跑本身不再写 journal。
            if (journaled) {
                RestoreJournal.write(store.journalDir, archive, categories)
                journalWritten = true
            }
            restoreValidated(store, archive, categories) { keepJournal = true }
        } finally {
            // 成功或正常回滚成功都删 journal；只有回滚也失败（数据可能
            // 混合）才保留，靠下次启动重跑收尾。journal 没写完就失败时
            // 不删：可能覆盖的是上次保留的 journal，留给启动判定处置。
            if (journalWritten && !keepJournal) RestoreJournal.clear(store.journalDir)
            RestoreGate.release()
        }
    }

    private fun restoreValidated(
        store: BackupStore, archive: File, categories: Set<BackupCategory>,
        onRollbackIncomplete: () -> Unit,
    ): BackupSummary =
        withWorkspace(store.context) { workspace ->
            val backup = validate(store, archive, workspace)
            // 只恢复备份里实际有、且勾选了的分类；没勾选分类的现有数据一概不动。
            val selected = backup.categories.filterTo(linkedSetOf()) { it in categories }
            if (selected.isEmpty()) throw IOException("至少选择一类内容再恢复")
            if (BackupCategory.SOURCES in selected && backup.localConfigsCaptured && store.localConfigsDir == null) {
                throw IOException("本地配置包存储不可用，请稍后重新恢复")
            }
            // clan 地址改写只涉及接口与历史两类；没勾这两类时定位不到当前目录也不挡恢复。
            if (backup.relocateUnavailable &&
                (BackupCategory.SOURCES in selected || BackupCategory.LIBRARY in selected)) {
                throw IOException("当前设备无法定位恢复后的本地配置地址")
            }
            val library = BackupCategory.LIBRARY in selected
            val restoredPrefs = backup.prefs.filterKeys { it in selected }.values
                .fold(linkedMapOf<String, Any>()) { all, part -> all.apply { putAll(part) } }
            // 回滚只还原真正要写的偏好文件，未选分类对应的文件连碰都不碰。
            val writtenFiles = if (library) PREF_FILES else listOf(Prefs.NAME)
            val before = writtenFiles.associateWith { rawPrefs(store, it) }
            val plans = prepareFiles(store, backup, selected)
            var completed = false
            try {
                store.database.runInTransaction {
                    if (library) {
                        store.database.vodRecordDao.deleteAllRows()
                        store.database.vodRecordDao.insertAll(backup.records)
                        store.database.vodCollectDao.deleteAllRows()
                        store.database.vodCollectDao.insertAll(backup.collections)
                        store.database.playProgressDao.deleteAllRows()
                        store.database.playProgressDao.insertAll(backup.progress)
                    }
                    plans.forEach { it.install() }
                    writePrefs(store, Prefs.NAME,
                        preservedPrefs(before.getValue(Prefs.NAME), restoredPrefs.keys, selected) + restoredPrefs)
                    if (library) {
                        writePrefs(store, "watch_time", backup.watchTime)
                        writePrefs(store, "audio_track_prefs", backup.audioTracks)
                    }
                    store.rebindPreferences()
                }
                completed = true
                backup.summaryFor(selected)
            } catch (failure: Throwable) {
                var rollbackComplete = true
                before.forEach { (name, values) ->
                    try { writePrefs(store, name, values) } catch (rollback: Throwable) {
                        rollbackComplete = false; failure.addSuppressed(rollback)
                    }
                }
                plans.asReversed().forEach { plan ->
                    try { plan.rollback() } catch (rollback: Throwable) {
                        rollbackComplete = false; failure.addSuppressed(rollback)
                    }
                }
                try { store.rebindPreferences() } catch (rollback: Throwable) { failure.addSuppressed(rollback) }
                // 回滚没收干净：数据可能混合，保留 journal 下次启动整轮重跑。
                if (!rollbackComplete) onRollbackIncomplete()
                throw failure
            } finally {
                plans.forEach { it.cleanup(completed) }
            }
        }

    // ---- 导出：当前状态 -> DTO ----

    private fun buildDto(store: BackupStore, files: List<BackupFileDto>, categories: Set<BackupCategory>): BackupDto {
        val assetPaths = files.mapTo(HashSet()) { it.path }
        val raw = rawPrefs(store, Prefs.NAME)
        val settings = linkedMapOf<String, JsonElement>()
        for (setting in Settings.all()) {
            if (setting.group == Setting.Group.STATE) continue
            if (settingCategory(setting) !in categories) continue // 未勾选分类不写入备份
            val stored = raw[setting.key]?.let { toJson(kindOf(setting), it) }
            // 没存过/坏值补注册表默认值显式写入：备份自带每个开关的完整状态（关就是 false），
            // 恢复不再靠「没写=默认」猜，旧备份没覆盖到的键也不会在恢复时被冲回默认。
            // 例外：默认 null 的播种键没存过保持缺席（恢复后按旧键播种，如详情按钮从全屏播种）；
            // 字幕上移没存过同样缺席（按旧位置档位播种），存了坏值才补默认。
            val fallback = setting.defaultValue
                ?.takeUnless { setting.key == "mobile_sub_offset_percent" && setting.key !in raw }
                ?.let { toJson(kindOf(setting), it) }
            val json = stored ?: fallback ?: continue
            settings[setting.key] = if (setting.key == "danmu_font") JsonPrimitive(fontRef(store, json.asString, assetPaths)) else json
        }
        val data = linkedMapOf<String, JsonElement>()
        for ((key, value) in raw) {
            val category = dataCategory(key)
            if (category == null || category !in categories) continue
            val json = dataKind(key)?.let { toJson(it, value) } ?: continue
            data[key] = when (key) {
                "wallpaperLocalPath", "wallpaperCachedNetworkPath" ->
                    JsonPrimitive(assetRef(store, "wallpapers", json.asString, assetPaths))
                "wallpaperHistory" -> JsonPrimitive(rewriteJsonPaths(json.asString) { get ->
                    get("path")?.let { listOf("path" to assetRef(store, "wallpapers", it, assetPaths)) }.orEmpty()
                })
                "koreplay_local_script_sources" -> JsonPrimitive(rewriteJsonPaths(json.asString) { get ->
                    get("path")?.let { listOf("path" to assetRef(store, "sources", it, assetPaths)) }.orEmpty()
                })
                else -> json
            }
        }
        val library = BackupCategory.LIBRARY in categories
        val rows = if (!library) {
            Triple(emptyList<VodRecord>(), emptyList<VodCollect>(), emptyList<PlayProgress>())
        } else store.database.runInTransaction(Callable {
            Triple(store.database.vodRecordDao.allRows, store.database.vodCollectDao.allRows, store.database.playProgressDao.allRows)
        })
        if (rows.first.size + rows.second.size + rows.third.size > MAX_ROWS) throw IOException("记录数量超过备份上限")
        return BackupDto(
            createdAt = System.currentTimeMillis(), appVersion = BuildConfig.VERSION_NAME,
            // clan 前缀历史记录里也有，只恢复历史时也要靠它把地址改到当前目录，所以始终记录；
            // 本地配置包本身只在勾选接口与站源、且存储可用时才算捕获。
            localConfigUri = store.localConfigUri(),
            localConfigsCaptured = BackupCategory.SOURCES in categories && store.localConfigsDir != null,
            categories = BackupCategory.entries.filter { it in categories }.map { it.id },
            variant = ownVariant(),
            settings = settings, data = data,
            watchTime = if (!library) emptyMap() else
                rawPrefs(store, "watch_time").mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap(),
            audioTracks = if (!library) emptyMap() else
                rawPrefs(store, "audio_track_prefs").mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap(),
            records = rows.first, collections = rows.second, progress = rows.third, files = files,
        )
    }

    // ---- 导入：校验并转换成可直接落盘的值（不触碰当前数据） ----

    private class Prepared(
        val categories: List<BackupCategory>,
        /** 主偏好按分类分开，恢复时只取勾选分类那几份。 */
        val prefs: Map<BackupCategory, Map<String, Any>>, val watchTime: Map<String, Long>,
        val audioTracks: Map<String, Int>, val records: List<VodRecord>, val collections: List<VodCollect>,
        val progress: List<PlayProgress>, val assets: Map<String, File>, val localConfigsCaptured: Boolean,
        val variant: String,
        /** 备份的 clan 前缀与当前不同、但当前目录定位不到：恢复接口/历史时才拒绝。 */
        val relocateUnavailable: Boolean,
        private val createdAt: Long, private val appVersion: String,
    ) {
        /** 摘要只算给定分类：整份备份传 [categories]，部分恢复传勾选分类。 */
        fun summaryFor(selected: Set<BackupCategory>): BackupSummary {
            val library = BackupCategory.LIBRARY in selected
            return BackupSummary(
                createdAt,
                if (library) records.size else 0,
                if (library) collections.size else 0,
                if (library) progress.size else 0,
                prefs.filterKeys { it in selected }.values.sumOf { it.size },
                assets.keys.count { assetCategory(it) in selected },
                appVersion,
                BackupCategory.SOURCES in selected && assets.keys.any { it.startsWith("sources/") },
                categories.filter { it in selected },
            )
        }

        val summary: BackupSummary get() = summaryFor(categories.toSet())
    }

    private fun validate(store: BackupStore, archive: File, workspace: File): Prepared {
        if (!archive.isFile || archive.length() == 0L || archive.length() > MAX_ARCHIVE_BYTES) {
            throw IOException("备份文件为空或超过 192 MB 上限")
        }
        val extracted = linkedMapOf<String, File>()
        var total = 0L
        ZipFile(archive).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement(); val name = entry.name
                if (entry.isDirectory || extracted.containsKey(name) || extracted.size >= MAX_ENTRIES ||
                    (name != "backup.json" && name != "manifest.json" &&
                        (!name.startsWith("assets/") || !validAssetName(name.removePrefix("assets/"))))
                ) throw IOException("备份包含重复、无效或过多的文件")
                val target = File(workspace, "entry-${extracted.size}")
                val limit = if (name.startsWith("assets/")) MAX_FILE_BYTES else MAX_JSON_BYTES
                val size = zip.getInputStream(entry).use { input ->
                    target.outputStream().use { copyLimited(input, it, minOf(limit, MAX_TOTAL_BYTES - total)) }
                }
                if (size != entry.size) throw IOException("备份文件校验失败，文件可能已损坏")
                total += size; extracted[name] = target
            }
        }
        val jsonFile = extracted["backup.json"] ?: throw IOException(
            if (extracted.containsKey("manifest.json")) OLD_BACKUP_MESSAGE else "不是有效的${AppName}备份文件")
        val dto = try {
            gson.fromJson(jsonFile.readText(Charsets.UTF_8), BackupDto::class.java)
        } catch (error: Exception) {
            throw IOException("备份内容损坏，无法读取", error)
        } ?: throw IOException("不是有效的${AppName}备份文件")
        if (dto.format == "koreplay.mobile.backup" || dto.version < VERSION) throw IOException(OLD_BACKUP_MESSAGE)
        if (dto.format != FORMAT) throw IOException("不是有效的${AppName}备份文件")
        if (dto.version > VERSION) throw IOException("这份备份由更新版本的${AppName}生成，请先升级${AppName}再恢复")
        if (dto.createdAt <= 0) throw IOException("备份时间无效")
        val settings = req(dto.settings); val data = req(dto.data); val files = req(dto.files)
        val records = req(dto.records); val collections = req(dto.collections); val progress = req(dto.progress)
        val watchTime = req(dto.watchTime); val audioTracks = req(dto.audioTracks)
        if (settings.size + data.size + watchTime.size + audioTracks.size > 100_000) throw IOException("备份中的设置项过多")
        if (records.size + collections.size + progress.size > MAX_ROWS) throw IOException("备份记录数量过多")
        val assets = linkedMapOf<String, File>()
        for (file in files) {
            if (file.path.isNullOrBlank() || !validAssetName(file.path) || assets.containsKey(file.path)) throw IOException("备份配套文件名称无效")
            val asset = extracted["assets/${file.path}"] ?: throw IOException("备份配套文件缺失")
            if (asset.length() != file.size || sha256(asset) != file.sha256) throw IOException("备份配套文件校验失败")
            assets[file.path] = asset
        }
        if (assets.size != extracted.size - 1) throw IOException("备份文件清单不完整")
        // 分类：新备份以文件里声明的为准（勾选了但当时没内容也算包含，恢复时整类替换）；
        // 没声明的旧 v2 备份按实际内容推断，某类完全没内容就不显示那一类。
        // 未声明分类里就算塞了内容也不进恢复，只认声明。
        val categories = dto.categories?.let { declared ->
            val known = BackupCategory.entries.filter { category -> declared.any { it == category.id } }
            if (known.isEmpty()) throw IOException("备份分类无效，文件可能已损坏")
            known
        } ?: BackupRules.inferCategories(
            settings.keys, data.keys,
            records.isNotEmpty() || collections.isNotEmpty() || progress.isNotEmpty() ||
                watchTime.isNotEmpty() || audioTracks.isNotEmpty(),
            assets.keys, dto.localConfigsCaptured,
        )
        val categorySet = categories.toSet()
        val localConfigsCaptured = BackupCategory.SOURCES in categorySet &&
            (dto.localConfigsCaptured || assets.keys.any { it.startsWith("$LOCAL_CONFIGS/") })
        // 本地配置 clan 前缀变化时（换包名/目录），已知引用字段统一改到当前前缀。
        // 当前目录定位不到时先记下，恢复时勾了接口/历史才拒绝，不挡只恢复设置/外观。
        val currentLocalUri = store.localConfigUri()
        val relocate = if (dto.localConfigUri != null && currentLocalUri != null &&
            dto.localConfigUri != currentLocalUri) dto.localConfigUri!! to currentLocalUri else null
        val relocateUnavailable = dto.localConfigUri != null && currentLocalUri == null
        val prefs = linkedMapOf<BackupCategory, LinkedHashMap<String, Any>>()
        fun putPref(category: BackupCategory, key: String, value: Any) {
            prefs.getOrPut(category) { linkedMapOf() }[key] = value
        }
        val registry = Settings.byKey()
        for ((key, json) in settings) {
            val setting = registry[key] ?: continue // 未知设置键（未来版本）跳过，不拒绝整份备份
            if (setting.group == Setting.Group.STATE) continue
            val category = settingCategory(setting)
            if (category !in categorySet) continue
            val value = fromJson(kindOf(setting), json, key)
            @Suppress("UNCHECKED_CAST")
            putPref(category, key, when {
                key == "danmu_font" -> expandFontRef(store, value as String)
                value is Number -> (setting as Setting<Number>).clamp(value)
                else -> value
            })
        }
        for ((key, json) in data) {
            val kind = dataKind(key) ?: continue
            val category = dataCategory(key) ?: continue
            if (category !in categorySet) continue
            putPref(category, key, adjustDataValue(store, key, fromJson(kind, json, key), relocate))
        }
        val library = BackupCategory.LIBRARY in categorySet
        val keptRecords = if (library) records else emptyList()
        val keptCollections = if (library) collections else emptyList()
        val keptProgress = if (library) progress else emptyList()
        checkRows(keptRecords, relocate) { listOf(it.apiUrl, it.sourceKey, it.vodId) }
        checkRows(keptCollections, relocate) { listOf(it.apiUrl, it.sourceKey, it.vodId) }
        val progressKeys = HashSet<String>()
        for (row in keptProgress) {
            if (row == null || row.key.isNullOrBlank() || row.positionMs < 0 || row.updateTime < 0 ||
                !progressKeys.add(row.key)) {
                throw IOException("备份中的播放进度记录无效")
            }
        }
        // 地址迁移后两个账本键可能撞成一个：mapKeys 会静默丢掉一份观看时长，
        // 与历史行撞主键同规则——明确拒绝，不半恢复。
        val checkedWatch = if (!library) emptyMap() else {
            val relocated = LinkedHashMap<String, Long>()
            for ((key, value) in watchTime) {
                if (value == null) throw IOException("备份中的统计记录无效")
                if (relocated.put(relocateWatchKey(key, relocate), value) != null) {
                    throw IOException("备份中的观看时长记录在地址迁移后重复，无法恢复")
                }
            }
            relocated
        }
        val keptAudio = if (library) audioTracks else emptyMap()
        if (checkedWatch.values.any { it == null || it < 0 } || keptAudio.values.any { it == null || it < 0 }) throw IOException("备份中的统计记录无效")
        val keptAssets = assets.filterKeys { assetCategory(it) in categorySet }
        return Prepared(categories, prefs, checkedWatch, keptAudio, keptRecords, keptCollections, keptProgress,
            keptAssets, localConfigsCaptured, backupVariant(dto, keptAssets), relocateUnavailable, dto.createdAt, dto.appVersion.orEmpty())
    }

    private fun <T> req(value: T?): T = value ?: throw IOException("备份内容不完整，文件可能已损坏")

    private fun <T> checkRows(rows: List<T>, relocate: Pair<String, String>?, identity: (T) -> List<String?>) {
        val seen = HashSet<List<String>>()
        for (row in rows) {
            if (row == null) throw IOException("备份中的历史或收藏记录无效")
            when (row) {
                is VodRecord -> {
                    if (row.name.isNullOrBlank()) throw IOException("备份中的历史记录无效")
                    row.apiUrl = relocateUri(row.apiUrl, relocate)
                    // 负进度/负时长是坏值：夹回 0，不让它进库后在历史卡片上算出怪比例
                    if (row.playPosition < 0) row.playPosition = 0
                    if (row.totalDuration < 0) row.totalDuration = 0
                    if (row.updateTime < 0) row.updateTime = 0
                }
                is VodCollect -> {
                    row.apiUrl = relocateUri(row.apiUrl, relocate)
                    if (row.updateTime < 0) row.updateTime = 0
                }
            }
            // 判重在地址迁移之后：迁移前不同接口、迁移后撞主键的两行，
            // 不拦的话 insertAll 的 REPLACE 会静默丢掉一行。
            val id = identity(row)
            if (id.any { it == null } || !seen.add(id.filterNotNull())) throw IOException("备份中的历史或收藏记录无效")
        }
    }

    private fun adjustDataValue(store: BackupStore, key: String, value: Any, relocate: Pair<String, String>?): Any =
        when (key) {
            "api_url", "api_line_source" -> relocateUri(value as String, relocate)
            "wallpaperLocalPath", "wallpaperCachedNetworkPath" -> expandAssetRef(store, value as String)
            "wallpaperHistory" -> rewriteJsonPaths(value as String) { get ->
                get("path")?.let { listOf("path" to expandAssetRef(store, it)) }.orEmpty()
            }
            "koreplay_local_script_sources" -> rewriteJsonPaths(value as String) { get ->
                listOfNotNull(
                    get("path")?.let { "path" to expandAssetRef(store, it) },
                    get("apiUrl")?.let { "apiUrl" to relocateUri(it, relocate) },
                )
            }
            "api_history", "api_line_list" -> Prefs.encodeListValue(
                Prefs.decodeListValue(value).orEmpty().map { line ->
                    val split = if (key == "api_line_list") line.indexOf('\t') else -1
                    if (split < 0) relocateUri(line, relocate)
                    else line.substring(0, split + 1) + relocateUri(line.substring(split + 1), relocate)
                })
            else -> value
        }

    private fun relocateUri(value: String, relocate: Pair<String, String>?): String =
        if (relocate != null && value.startsWith(relocate.first + "/")) relocate.second + value.removePrefix(relocate.first) else value

    private fun relocateWatchKey(key: String, relocate: Pair<String, String>?): String {
        if (relocate == null) return key
        val prefix = listOf("total_watched_ms:", "vod_watched_ms:", "vod_watched_at:").firstOrNull { key.startsWith(it) } ?: return key
        val rest = key.removePrefix(prefix); val split = rest.indexOf('\u0000')
        val apiUrl = if (split < 0) rest else rest.substring(0, split)
        return prefix + relocateUri(apiUrl, relocate) + if (split < 0) "" else rest.substring(split)
    }

    // ---- 值类型转换 ----

    private fun kindOf(setting: Setting<*>): Kind = BackupRules.kindOf(setting)

    private fun toJson(kind: Kind, raw: Any): JsonElement? = BackupRules.toJson(kind, raw)

    private fun fromJson(kind: Kind, json: JsonElement, key: String): Any =
        BackupRules.fromJson(kind, json, key)

    // ---- 路径逻辑引用 ----

    /** 托管目录内的绝对路径存成 asset:<组>/<文件名>；不在备份文件清单里则原样保留。 */
    private fun assetRef(store: BackupStore, group: String, value: String, assetPaths: Set<String>): String {
        val prefix = (store.assetRoots()[group] ?: return value).absolutePath + "/"
        if (!value.startsWith(prefix)) return value
        val name = value.removePrefix(prefix)
        return if ("$group/$name" in assetPaths) "asset:$group/$name" else value
    }

    private fun expandAssetRef(store: BackupStore, value: String): String {
        if (!value.startsWith("asset:")) return value
        val path = value.removePrefix("asset:")
        val root = store.assetRoots()[path.substringBefore('/')] ?: return value
        val name = path.substringAfter('/', "")
        return if (validAssetName(path) && !name.contains('/')) File(root, name).absolutePath else value
    }

    private fun fontRef(store: BackupStore, value: String, assetPaths: Set<String>): String =
        if (value.startsWith("file:")) assetRef(store, "fonts", value.removePrefix("file:"), assetPaths)
            .let { if (it.startsWith("asset:")) it else value } else value

    private fun expandFontRef(store: BackupStore, value: String): String =
        if (value.startsWith("asset:fonts/")) "file:" + expandAssetRef(store, value) else value

    /**
     * 壁纸历史/站源记录是 JSON 字符串：只改指定字段，其余原样；
     * 解析失败原样保留（读取方自会过滤坏记录）。
     */
    private fun rewriteJsonPaths(value: String, fields: ((String) -> String?) -> List<Pair<String, String>>): String {
        val array = runCatching { JsonParser.parseString(value) }.getOrNull()?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return value
        var changed = false
        for (item in array) {
            if (!item.isJsonObject) continue
            val obj = item.asJsonObject
            for ((name, next) in fields { field ->
                obj.get(field)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
            }) {
                if (obj.get(name)?.asString != next) { obj.addProperty(name, next); changed = true }
            }
        }
        return if (changed) array.toString() else value
    }

    // ---- 偏好文件 ----

    private fun rawPrefs(store: BackupStore, name: String): Map<String, Any> =
        store.preferences(name).all.mapNotNull { (key, value) -> value?.let { key to it } }.toMap()

    private fun preservedPrefs(
        current: Map<String, Any>, backupKeys: Set<String>, selected: Set<BackupCategory>,
    ): Map<String, Any> = BackupRules.preservedPrefs(current, backupKeys, selected)

    private fun writePrefs(store: BackupStore, name: String, values: Map<String, Any>) {
        val editor = store.preferences(name).edit().clear()
        for ((key, value) in values) when (value) {
            is String -> editor.putString(key, value)
            is Boolean -> editor.putBoolean(key, value)
            is Int -> editor.putInt(key, value)
            is Long -> editor.putLong(key, value)
            is Float -> editor.putFloat(key, value)
            is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            else -> throw IOException("不支持的偏好设置类型")
        }
        if (!editor.commit()) throw IOException("保存设置失败，正在还原原有数据")
    }

    // ---- 配套文件 ----

    private class LinkedSnapshots(val root: File, val packages: Set<String>)

    private fun snapshotLinkedPackages(store: BackupStore, workspace: File): LinkedSnapshots? {
        val snapshot = store.snapshotLinkedPackages ?: return null
        val root = File(workspace, "linked-config-snapshots")
        if (!root.mkdirs()) throw IOException("无法创建本地源备份快照目录")
        val packages = snapshot(root).toSet()
        val children = root.listFiles() ?: throw IOException("无法读取本地源备份快照")
        if (packages.any { id -> runCatching { UUID.fromString(id).toString() != id }.getOrDefault(true) } ||
            children.map { it.name }.toSet() != packages || children.any { !it.isDirectory } ||
            (packages.isNotEmpty() && store.localConfigsDir == null)
        ) throw IOException("本地源备份快照不完整或目录无效")
        return LinkedSnapshots(root, packages)
    }

    /**
     * py/js 站源在共享存储（Shiguang/sources），没有「所有文件访问」权限时 listFiles()
     * 会隐藏文件、写入直接 EPERM。提前给可操作提示，避免导出静默漏文件、恢复甩原始报错。
     */
    private fun requireScriptsAccess(store: BackupStore) {
        val external = runCatching { Environment.getExternalStorageDirectory().canonicalFile }.getOrNull() ?: return
        val underExternal = runCatching { store.scriptsDir.canonicalFile.toPath().startsWith(external.toPath()) }.getOrDefault(false)
        if (underExternal && !Environment.isExternalStorageManager()) {
            throw IOException("需要先开启「所有文件访问」权限才能备份/恢复本地 ${com.github.tvbox.osc.mobile.ScriptKindLabel} 站源：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问，开启后重试")
        }
    }

    private fun collectAssets(
        store: BackupStore, linked: LinkedSnapshots?, categories: Set<BackupCategory>,
    ): Map<String, File> {
        val result = sortedMapOf<String, File>()
        for ((group, directory) in store.assetRoots()) {
            if (groupCategory(group) !in categories) continue // 未勾选分类的文件不进备份
            if (group == LOCAL_CONFIGS) {
                // 关联包整包排除旧副本，只收快照，源端已删文件不会在备份里复活。
                if (directory.exists()) collectLocalConfigs(directory, result, linked?.packages.orEmpty())
                linked?.let { collectLocalConfigs(it.root, result, emptySet()) }
                continue
            }
            if (!directory.exists()) continue
            if (group == "sources") requireScriptsAccess(store)
            val children = directory.listFiles() ?: throw IOException("无法读取配套文件目录：$group")
            val canonicalDirectory = directory.canonicalFile
            for (file in children) {
                if (!file.isFile || !validAssetName("$group/${file.name}")) continue
                // 共享目录只备份本版站源：曙光不带 py、极光不带 js，目录表只带本版的
                if (group == "sources" && !ownSourceAsset(file.name)) continue
                if (file.canonicalFile.parentFile != canonicalDirectory) throw IOException("配套文件指向了目录之外")
                result["$group/${file.name}"] = file
            }
        }
        return result
    }

    private fun collectLocalConfigs(directory: File, result: MutableMap<String, File>, excludedPackages: Set<String>) {
        val canonicalRoot = directory.canonicalFile
        if (canonicalRoot != File(directory.parentFile!!.canonicalFile, directory.name)) throw IOException("本地配置目录不能是符号链接")
        fun collect(folder: File, prefix: String, depth: Int) {
            if (depth > MAX_LOCAL_CONFIG_DEPTH + 1) throw IOException("本地配置目录层级过深")
            for (child in folder.listFiles() ?: throw IOException("无法读取本地配置目录")) {
                if (depth == 0 && child.name in excludedPackages) continue
                val relative = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                val path = "$LOCAL_CONFIGS/$relative"
                if (!validAssetName(path) || child.canonicalFile != File(canonicalRoot, relative)) {
                    throw IOException("本地配置包含无效或越界的文件路径")
                }
                when {
                    child.isDirectory -> collect(child, relative, depth + 1)
                    child.isFile -> {
                        result[path] = child
                        if (result.size + 1 > MAX_ENTRIES) throw IOException("配套文件数量超过备份上限")
                    }
                    else -> throw IOException("本地配置包含不可读取的文件")
                }
            }
        }
        collect(directory, "", 0)
    }

    private fun ownVariant(): String = when {
        com.github.tvbox.osc.mobile.PyOnly -> "pyonly"
        com.github.tvbox.osc.mobile.NoPy -> "nopy"
        else -> "full"
    }

    /** 备份变体：新备份读字段，旧备份按目录表文件名推断，推断不出按本版（旧行为）。 */
    private fun backupVariant(dto: BackupDto, assets: Map<String, File>): String {
        dto.variant?.takeIf { it in setOf("full", "pyonly", "nopy") }?.let { return it }
        return when {
            "sources/sources-pyonly.json" in assets -> "pyonly"
            "sources/sources-nopy.json" in assets -> "nopy"
            "sources/sources.json" in assets -> "full"
            else -> ownVariant()
        }
    }

    /** 共享 sources 目录里属于本版的文件：极光 py、曙光 js、拾光两者；目录表只认本版。 */
    private fun ownSourceAsset(name: String): Boolean {
        if (name in setOf("sources.json", "sources-pyonly.json", "sources-nopy.json")) {
            return name == com.github.tvbox.osc.util.LocalConfigSources.SCRIPT_CATALOG_NAME
        }
        val ext = name.substringAfterLast('.', "").lowercase()
        return when {
            com.github.tvbox.osc.mobile.PyOnly -> ext == "py"
            com.github.tvbox.osc.mobile.NoPy -> ext == "js"
            else -> ext in setOf("js", "py")
        }
    }

    private fun validAssetName(path: String): Boolean {
        val pieces = path.split('/')
        if (pieces.firstOrNull() == LOCAL_CONFIGS) {
            return path.length <= 4096 && pieces.size in 2..(MAX_LOCAL_CONFIG_DEPTH + 3) && pieces.drop(1).all(::validAssetSegment)
        }
        if (pieces.size != 2) return false
        val (group, name) = pieces
        if (!validAssetSegment(name)) return false
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (group) {
            "fonts" -> ext in setOf("ttf", "otf", "ttc")
            "wallpapers" -> ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif")
            "nav_icons" -> ext in setOf("png", "svg")
            "sources" -> name in setOf("sources.json", "sources-pyonly.json", "sources-nopy.json") ||
                ext in setOf("js", "py")
            "host_local" -> ext == "json" // .tmp 是写入中的临时文件，收进来恢复会盖掉好数据
            else -> false
        }
    }

    private fun validAssetSegment(name: String): Boolean =
        name.isNotBlank() && name.length <= 240 && name != "." && name != ".." &&
            name.none { it == '\\' || it == ':' || it.isISOControl() }

    /**
     * 恢复文件计划：应用私有目录整目录替换、与备份一致；共享存储 sources 只替换托管文件，
     * 同目录其它文件不动。本地配置被替换时一并清空 SAF 授权元数据（恢复出的包是普通副本）。
     */
    private fun prepareFiles(
        store: BackupStore, backup: Prepared, selected: Set<BackupCategory>,
    ): List<FileReplacement> {
        val sources = BackupCategory.SOURCES in selected
        if (sources && backup.assets.keys.any { it.startsWith("sources/") }) requireScriptsAccess(store)
        val plans = mutableListOf<FileReplacement>()
        try {
            for ((group, root) in store.assetRoots()) {
                // 没勾选的分类目录整目录不动；sources 走下面的逐文件计划。
                if (groupCategory(group) !in selected) continue
                if (group == "sources" || (group == LOCAL_CONFIGS && !backup.localConfigsCaptured)) continue
                plans += stageDirectory(root, backup.assets.filterKeys { it.startsWith("$group/") }
                    .mapKeys { it.key.removePrefix("$group/") })
            }
            if (sources && backup.localConfigsCaptured) plans += stageDirectory(store.localConfigMetaDir, emptyMap())
            if (!sources) return plans
            val existing = synchronized(LocalConfigSources.IO_LOCK) { existingSources(store) }
            // 跨版恢复：只收本版能用的文件（另一版目录表/脚本不写进来覆盖），
            // 且只合并、不删除本版现有文件——备份里没有不等于要删。
            val sameVariant = backup.variant == ownVariant()
            val incoming = backup.assets.filterKeys {
                it.startsWith("sources/") && ownSourceAsset(it.removePrefix("sources/"))
            }
            val paths = if (sameVariant) (existing + incoming.keys) else incoming.keys
            for (path in paths.sorted()) {
                val destination = File(store.scriptsDir, path.removePrefix("sources/"))
                val source = incoming[path]
                // 内容逐字节相同就跳过：少一轮新建/删除，隐私记录也干净。
                if (source != null && destination.isFile && destination.length() == source.length() &&
                    sha256(destination) == sha256(source)) continue
                if (!store.scriptsDir.exists() && !store.scriptsDir.mkdirs()) throw IOException("无法创建站源目录")
                if (destination.canonicalFile.parentFile != store.scriptsDir.canonicalFile) throw IOException("配套文件路径越界")
                val token = UUID.randomUUID().toString()
                val plan = FileReplacement(destination, File(store.scriptsDir, ".backup-stage-$token"),
                    File(store.scriptsDir, ".backup-rollback-$token"), source != null, directory = false)
                plans += plan
                if (source != null) source.inputStream().use { input ->
                    plan.temporary.outputStream().use { copyLimited(input, it, MAX_FILE_BYTES) }
                }
            }
            return plans
        } catch (failure: Throwable) {
            plans.forEach { it.cleanup(false) }
            throw failure
        }
    }

    private fun existingSources(store: BackupStore): Set<String> {
        if (!store.scriptsDir.exists()) return emptySet()
        requireScriptsAccess(store)
        val children = store.scriptsDir.listFiles() ?: throw IOException("无法读取站源目录")
        // 只认本版文件为「现有」：恢复曙光备份不会删掉共享目录里的 py 源（极光同理）
        return children.filter { it.isFile && ownSourceAsset(it.name) }.mapTo(HashSet()) { "sources/${it.name}" }
    }

    private fun stageDirectory(root: File, incoming: Map<String, File>): FileReplacement {
        val parent = root.parentFile ?: throw IOException("配套文件目录无效")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("无法创建配套文件目录")
        val token = UUID.randomUUID().toString()
        val plan = FileReplacement(root, File(parent, ".backup-stage-$token"),
            File(parent, ".backup-rollback-$token"), hasIncoming = true, directory = true)
        if (!plan.temporary.mkdirs()) throw IOException("无法创建恢复目录")
        for ((relative, source) in incoming) {
            val destination = File(plan.temporary, relative)
            if (!destination.canonicalPath.startsWith(plan.temporary.canonicalPath + File.separator)) {
                throw IOException("配套文件路径越界")
            }
            val destinationParent = requireNotNull(destination.parentFile)
            if (!destinationParent.isDirectory && !destinationParent.mkdirs()) throw IOException("无法创建配套文件子目录")
            source.inputStream().use { input -> destination.outputStream().use { copyLimited(input, it, MAX_FILE_BYTES) } }
        }
        return plan
    }

    private class FileReplacement(
        val target: File, val temporary: File, val previous: File,
        val hasIncoming: Boolean, val directory: Boolean,
    ) {
        private var movedOriginal = false
        private var installed = false
        fun install() {
            if (target.exists()) {
                if ((if (directory) !target.isDirectory else !target.isFile) || !target.renameTo(previous)) {
                    throw IOException("无法保存配套文件的恢复副本")
                }
                movedOriginal = true
            }
            if (hasIncoming) {
                if (!temporary.renameTo(target)) throw IOException("无法写入恢复的配套文件")
                installed = true
            }
        }
        fun rollback() {
            if (installed && target.exists() && !(if (directory) target.deleteRecursively() else target.delete())) {
                throw IOException("无法撤销配套文件更新")
            }
            if (movedOriginal && !previous.renameTo(target)) throw IOException("无法还原配套文件")
            installed = false; movedOriginal = false
        }
        fun cleanup(success: Boolean) {
            // 已 rename 走的临时/回滚文件不存在，别再发删除（隐私记录会记删除次数）。
            if (temporary.exists()) if (directory) temporary.deleteRecursively() else temporary.delete()
            if (success && previous.exists()) if (directory) previous.deleteRecursively() else previous.delete()
        }
    }

    // ---- 备份纯逻辑委托（清单/分类/编解码在 BackupRules，合同测试覆盖） ----

    private fun dataKind(key: String): Kind? = BackupRules.dataKind(key)

    private fun settingCategory(setting: Setting<*>): BackupCategory =
        BackupRules.settingCategory(setting)

    private fun dataCategory(key: String): BackupCategory? = BackupRules.dataCategory(key)

    private fun assetCategory(path: String): BackupCategory = BackupRules.assetCategory(path)

    private fun groupCategory(group: String): BackupCategory = BackupRules.groupCategory(group)

    // ---- 基础 IO ----

    private fun copyDocument(context: Context, uri: Uri, workspace: File): File {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("无法读取所选备份文件")
        return File(workspace, "import.shiguangbackup").also { file ->
            input.use { source -> file.outputStream().use { copyLimited(source, it, MAX_ARCHIVE_BYTES) } }
        }
    }

    internal fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun copyLimited(input: InputStream, output: OutputStream, maximum: Long): Long {
        val buffer = ByteArray(64 * 1024); var count = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return count
            count += read
            if (count > maximum) throw IOException("备份文件超过大小限制")
            output.write(buffer, 0, read)
        }
    }

    private inline fun <T> withWorkspace(context: Context, block: (File) -> T): T {
        val directory = File(context.cacheDir, "local-backup-${UUID.randomUUID()}")
        if (!directory.mkdirs()) throw IOException("无法创建备份临时目录")
        return try { block(directory) } finally { directory.deleteRecursively() }
    }

    private inline fun <T> guarded(message: String, action: () -> T): T = try {
        action()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: IOException) {
        throw error
    } catch (error: SecurityException) {
        throw IOException("未获得文件访问权限，请重新选择文件或存储位置", error)
    } catch (error: Exception) {
        throw IOException("$message：文件损坏、不兼容或存储不可用", error)
    }
}

/** backup.json 的类型化结构；字段缺失/类型错误在校验阶段明确拒绝，未知字段忽略。 */
internal data class BackupDto(
    val format: String = "shiguang.backup",
    val version: Int = 2,
    val createdAt: Long = 0,
    val appVersion: String = "",
    /** 导出时本地配置包的 clan 前缀（目录不在共享存储下时为 null，此时不做地址迁移）。 */
    val localConfigUri: String? = null,
    /** 导出时是否捕获了本地配置组；false（存储不可用）时恢复保留当前包与授权元数据。 */
    val localConfigsCaptured: Boolean = false,
    /** 实际包含的分类 id（[BackupCategory.id]）；旧备份没有此字段为 null，恢复时按内容推断。 */
    val categories: List<String>? = null,
    /** 导出变体：full/pyonly/nopy；旧备份为空，恢复时按目录表文件名推断。跨版恢复站源只合并本版文件、不删另一版。 */
    val variant: String = "",
    val settings: Map<String, JsonElement> = emptyMap(),
    val data: Map<String, JsonElement> = emptyMap(),
    val watchTime: Map<String, Long> = emptyMap(),
    val audioTracks: Map<String, Int> = emptyMap(),
    val records: List<VodRecord> = emptyList(),
    val collections: List<VodCollect> = emptyList(),
    val progress: List<PlayProgress> = emptyList(),
    val files: List<BackupFileDto> = emptyList(),
)

internal data class BackupFileDto(val path: String = "", val size: Long = 0, val sha256: String = "")

internal class BackupStore(
    val context: Context,
    val database: AppDataBase,
    val filesDir: File,
    val scriptsDir: File,
    val rebindPreferences: () -> Unit = {},
    val localConfigsDir: File? = null,
    val localConfigMetaDir: File = File(context.noBackupFilesDir, "local_config_sources"),
    val hostLocalDir: File = File(context.cacheDir, "py/host-local"),
    val externalStorageRoot: File = Environment.getExternalStorageDirectory(),
    val snapshotLinkedPackages: ((File) -> Set<String>)? = null,
    /** 恢复 journal 目录（私有、不进云备份）；测试注入隔离目录。 */
    val journalDir: File = RestoreJournal.dir(context),
) {
    fun preferences(name: String): SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun assetRoots(): Map<String, File> = linkedMapOf(
        "fonts" to File(filesDir, "danmaku_fonts"), "wallpapers" to File(filesDir, "wallpaper_cache"),
        "nav_icons" to File(filesDir, "nav_icons"), "sources" to scriptsDir, "host_local" to hostLocalDir,
    ).apply { localConfigsDir?.let { put("local_configs", it) } }

    fun localConfigUri(): String? {
        val directory = localConfigsDir?.canonicalFile ?: return null
        val storage = externalStorageRoot.canonicalFile
        if (directory == storage || !directory.toPath().startsWith(storage.toPath())) return null
        val relative = storage.toPath().relativize(directory.toPath()).toString().replace(File.separatorChar, '/')
        return "clan://localhost/" + Uri.encode(relative, "/")
    }

    companion object {
        fun create(context: Context): BackupStore {
            val app = context.applicationContext
            return BackupStore(
                app, AppDataManager.get(), app.filesDir,
                File(Environment.getExternalStorageDirectory(), LocalConfigSources.SCRIPT_DIRECTORY),
                rebindPreferences = { Prefs.init(app) },
                localConfigsDir = app.getExternalFilesDir(null)?.let { File(it, "local_configs") },
                snapshotLinkedPackages = { target -> runBlocking { LocalConfigImporter(app).snapshotLinkedPackages(target) } },
            )
        }
    }
}

