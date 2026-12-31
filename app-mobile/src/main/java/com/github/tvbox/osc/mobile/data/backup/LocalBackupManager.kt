package com.github.tvbox.osc.mobile.data.backup

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Environment
import androidx.annotation.WorkerThread
import com.github.tvbox.osc.cache.PlayProgress
import com.github.tvbox.osc.cache.ProgressStore
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.cache.VodRecord
import com.github.tvbox.osc.data.AppDataBase
import com.github.tvbox.osc.data.AppDataManager
import com.github.tvbox.osc.mobile.BuildConfig
import com.github.tvbox.osc.mobile.ui.local.LocalConfigImporter
import com.github.tvbox.osc.util.LocalConfigSources
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Setting
import com.github.tvbox.osc.util.Settings
import com.google.gson.Gson
import com.google.gson.JsonArray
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

data class BackupSummary(
    val createdAt: Long, val records: Int, val collections: Int, val progressEntries: Int,
    val preferences: Int, val files: Int, val appVersion: String,
    /** 备份含 Shiguang/sources 下的 py/js 站源，恢复写入需要「所有文件访问」权限。 */
    val needsAllFilesAccess: Boolean = false,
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
    fun export(context: Context, uri: Uri): BackupSummary = guarded("备份失败") {
        operationLock.withLock {
            withWorkspace(context) { workspace ->
                val archive = File(workspace, "export.korebackup")
                val summary = exportToFile(BackupStore.create(context), archive)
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
    fun restore(context: Context, uri: Uri): BackupSummary = guarded("恢复失败") {
        operationLock.withLock {
            withWorkspace(context) { restoreFile(BackupStore.create(context), copyDocument(context, uri, it)) }
        }
    }

    internal fun exportToFile(store: BackupStore, archive: File): BackupSummary = guarded("备份失败") {
        ProgressStore.flushWrites()
        withWorkspace(store.context) { workspace ->
            // SAF 读取可能阻塞：关联包快照在 IO_LOCK 外先完成，COPY 包用现有副本。
            val linked = snapshotLinkedPackages(store, workspace)
            val staged = synchronized(LocalConfigSources.IO_LOCK) {
                val assets = collectAssets(store, linked)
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
            val dto = buildDto(store, staged.map { (path, file) -> BackupFileDto(path, file.length(), sha256(file)) })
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

    internal fun restoreFile(store: BackupStore, archive: File): BackupSummary = guarded("恢复失败") {
        ProgressStore.flushWrites()
        withWorkspace(store.context) { workspace ->
            val backup = validate(store, archive, workspace)
            val before = PREF_FILES.associateWith { rawPrefs(store, it) }
            val plans = prepareFiles(store, backup)
            var completed = false
            try {
                store.database.runInTransaction {
                    store.database.vodRecordDao.deleteAllRows()
                    store.database.vodRecordDao.insertAll(backup.records)
                    store.database.vodCollectDao.deleteAllRows()
                    store.database.vodCollectDao.insertAll(backup.collections)
                    store.database.playProgressDao.deleteAllRows()
                    store.database.playProgressDao.insertAll(backup.progress)
                    plans.forEach { it.install() }
                    writePrefs(store, Prefs.NAME, preservedPrefs(before.getValue(Prefs.NAME), backup.prefs.keys) + backup.prefs)
                    writePrefs(store, "watch_time", backup.watchTime)
                    writePrefs(store, "audio_track_prefs", backup.audioTracks)
                    store.rebindPreferences()
                }
                completed = true
                backup.summary
            } catch (failure: Throwable) {
                before.forEach { (name, values) ->
                    try { writePrefs(store, name, values) } catch (rollback: Throwable) { failure.addSuppressed(rollback) }
                }
                plans.asReversed().forEach { plan ->
                    try { plan.rollback() } catch (rollback: Throwable) { failure.addSuppressed(rollback) }
                }
                try { store.rebindPreferences() } catch (rollback: Throwable) { failure.addSuppressed(rollback) }
                throw failure
            } finally {
                plans.forEach { it.cleanup(completed) }
            }
        }
    }

    // ---- 导出：当前状态 -> DTO ----

    private fun buildDto(store: BackupStore, files: List<BackupFileDto>): BackupDto {
        val assetPaths = files.mapTo(HashSet()) { it.path }
        val raw = rawPrefs(store, Prefs.NAME)
        val settings = linkedMapOf<String, JsonElement>()
        for (setting in Settings.all()) {
            if (setting.group == Setting.Group.STATE) continue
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
        val rows = store.database.runInTransaction(Callable {
            Triple(store.database.vodRecordDao.allRows, store.database.vodCollectDao.allRows, store.database.playProgressDao.allRows)
        })
        if (rows.first.size + rows.second.size + rows.third.size > MAX_ROWS) throw IOException("记录数量超过备份上限")
        return BackupDto(
            createdAt = System.currentTimeMillis(), appVersion = BuildConfig.VERSION_NAME,
            localConfigUri = store.localConfigUri(), localConfigsCaptured = store.localConfigsDir != null,
            settings = settings, data = data,
            watchTime = rawPrefs(store, "watch_time").mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap(),
            audioTracks = rawPrefs(store, "audio_track_prefs").mapNotNull { (k, v) -> (v as? Int)?.let { k to it } }.toMap(),
            records = rows.first, collections = rows.second, progress = rows.third, files = files,
        )
    }

    // ---- 导入：校验并转换成可直接落盘的值（不触碰当前数据） ----

    private class Prepared(
        val summary: BackupSummary, val prefs: Map<String, Any>, val watchTime: Map<String, Long>,
        val audioTracks: Map<String, Int>, val records: List<VodRecord>, val collections: List<VodCollect>,
        val progress: List<PlayProgress>, val assets: Map<String, File>, val localConfigsCaptured: Boolean,
    )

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
            if (extracted.containsKey("manifest.json")) OLD_BACKUP_MESSAGE else "不是有效的拾光备份文件")
        val dto = try {
            gson.fromJson(jsonFile.readText(Charsets.UTF_8), BackupDto::class.java)
        } catch (error: Exception) {
            throw IOException("备份内容损坏，无法读取", error)
        } ?: throw IOException("不是有效的拾光备份文件")
        if (dto.format == "koreplay.mobile.backup" || dto.version < VERSION) throw IOException(OLD_BACKUP_MESSAGE)
        if (dto.format != FORMAT) throw IOException("不是有效的拾光备份文件")
        if (dto.version > VERSION) throw IOException("这份备份由更新版本的拾光生成，请先升级拾光再恢复")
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
        val localConfigsCaptured = dto.localConfigsCaptured || assets.keys.any { it.startsWith("$LOCAL_CONFIGS/") }
        if (localConfigsCaptured && store.localConfigsDir == null) throw IOException("本地配置包存储不可用，请稍后重新恢复")
        // 本地配置 clan 前缀变化时（换包名/目录），已知引用字段统一改到当前前缀。
        val relocate = if (dto.localConfigUri != null && dto.localConfigUri != store.localConfigUri()) {
            dto.localConfigUri!! to (store.localConfigUri() ?: throw IOException("当前设备无法定位恢复后的本地配置地址"))
        } else null
        val prefs = linkedMapOf<String, Any>()
        val registry = Settings.all().associateBy { it.key }
        for ((key, json) in settings) {
            val setting = registry[key] ?: continue // 未知设置键（未来版本）跳过，不拒绝整份备份
            if (setting.group == Setting.Group.STATE) continue
            val value = fromJson(kindOf(setting), json, key)
            @Suppress("UNCHECKED_CAST")
            prefs[key] = when {
                key == "danmu_font" -> expandFontRef(store, value as String)
                value is Number -> (setting as Setting<Number>).clamp(value)
                else -> value
            }
        }
        for ((key, json) in data) {
            val kind = dataKind(key) ?: continue
            prefs[key] = adjustDataValue(store, key, fromJson(kind, json, key), relocate)
        }
        checkRows(records, relocate) { listOf(it.apiUrl, it.sourceKey, it.vodId) }
        checkRows(collections, relocate) { listOf(it.apiUrl, it.sourceKey, it.vodId) }
        val progressKeys = HashSet<String>()
        for (row in progress) {
            if (row == null || row.key.isNullOrBlank() || row.positionMs < 0 || !progressKeys.add(row.key)) {
                throw IOException("备份中的播放进度记录无效")
            }
        }
        val checkedWatch = watchTime.mapKeys { (key, _) -> relocateWatchKey(key, relocate) }
        if (checkedWatch.values.any { it == null || it < 0 } || audioTracks.values.any { it == null || it < 0 }) throw IOException("备份中的统计记录无效")
        val summary = BackupSummary(dto.createdAt, records.size, collections.size, progress.size, prefs.size,
            files.size, dto.appVersion.orEmpty(), assets.keys.any { it.startsWith("sources/") })
        return Prepared(summary, prefs, checkedWatch, audioTracks, records, collections, progress, assets, localConfigsCaptured)
    }

    private fun <T> req(value: T?): T = value ?: throw IOException("备份内容不完整，文件可能已损坏")

    private fun <T> checkRows(rows: List<T>, relocate: Pair<String, String>?, identity: (T) -> List<String?>) {
        val seen = HashSet<List<String>>()
        for (row in rows) {
            if (row == null) throw IOException("备份中的历史或收藏记录无效")
            val id = identity(row)
            if (id.any { it == null } || !seen.add(id.filterNotNull())) throw IOException("备份中的历史或收藏记录无效")
            when (row) {
                is VodRecord -> {
                    if (row.name.isNullOrBlank()) throw IOException("备份中的历史记录无效")
                    row.apiUrl = relocateUri(row.apiUrl, relocate)
                }
                is VodCollect -> row.apiUrl = relocateUri(row.apiUrl, relocate)
            }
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
        val prefix = listOf("total_watched_ms:", "vod_watched_ms:").firstOrNull { key.startsWith(it) } ?: return key
        val rest = key.removePrefix(prefix); val split = rest.indexOf('\u0000')
        val apiUrl = if (split < 0) rest else rest.substring(0, split)
        return prefix + relocateUri(apiUrl, relocate) + if (split < 0) "" else rest.substring(split)
    }

    // ---- 值类型转换 ----

    private enum class Kind { BOOL, INT, LONG, FLOAT, STRING, LIST }

    private fun kindOf(setting: Setting<*>): Kind = when (setting.type) {
        Boolean::class.java -> Kind.BOOL; Integer::class.java -> Kind.INT
        Long::class.java -> Kind.LONG; Float::class.java -> Kind.FLOAT
        List::class.java -> Kind.LIST; else -> Kind.STRING
    }

    private fun toJson(kind: Kind, raw: Any): JsonElement? = when (kind) {
        Kind.BOOL -> (raw as? Boolean)?.let(::JsonPrimitive)
        Kind.INT -> (raw as? Number)?.let { JsonPrimitive(it.toInt()) }
        Kind.LONG -> (raw as? Number)?.let { JsonPrimitive(it.toLong()) }
        Kind.FLOAT -> (raw as? Number)?.takeIf { it.toFloat().isFinite() }?.let { JsonPrimitive(it.toFloat()) }
        Kind.STRING -> (raw as? String)?.let(::JsonPrimitive)
        Kind.LIST -> Prefs.decodeListValue(raw)?.let { list -> JsonArray().apply { list.forEach { add(it) } } }
    }

    /** JSON -> 可直接写进 SharedPreferences 的值；类型不符明确拒绝。 */
    private fun fromJson(kind: Kind, json: JsonElement, key: String): Any {
        val bad = IOException("备份中的设置或数据「$key」格式错误")
        val primitive = json.takeIf { it.isJsonPrimitive }?.asJsonPrimitive
        return when (kind) {
            Kind.BOOL -> if (primitive?.isBoolean == true) primitive.asBoolean else throw bad
            Kind.INT -> primitive?.takeIf { it.isNumber }?.asString?.toIntOrNull() ?: throw bad
            Kind.LONG -> primitive?.takeIf { it.isNumber }?.asString?.toLongOrNull() ?: throw bad
            Kind.FLOAT -> primitive?.takeIf { it.isNumber }?.asFloat?.takeIf { it.isFinite() } ?: throw bad
            Kind.STRING -> if (primitive?.isString == true) primitive.asString else throw bad
            Kind.LIST -> {
                if (!json.isJsonArray || json.asJsonArray.size() > 100_000) throw bad
                Prefs.encodeListValue(json.asJsonArray.map {
                    if (!it.isJsonPrimitive || !it.asJsonPrimitive.isString) throw bad
                    it.asString
                })
            }
        }
    }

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

    /**
     * 恢复时保留当前值的键：STATE/迁移标记/壁纸库设备 ID、本版本不认识的未知键
     * （未来版本新增的键不该被旧备份抹掉），以及旧备份没覆盖到的普通设置——新备份逐键
     * 显式写全，缺席只可能是旧备份没写，保留当前值而不是冲回默认（历史与收藏开关全开
     * 就是这么来的）。默认 null 的播种键与字幕上移缺席是故意语义，照常清掉走旧键播种。
     * 已知缓存键（cache_ 与 kp_cache_ 前缀）随恢复清掉。
     */
    private fun preservedPrefs(current: Map<String, Any>, backupKeys: Set<String>): Map<String, Any> {
        val registryKeys = Settings.all().mapTo(HashSet()) { it.key }
        val seedingKeys = Settings.all().filter { it.defaultValue == null }.mapTo(HashSet()) { it.key }
        seedingKeys += "mobile_sub_offset_percent"
        return current.filterKeys { key ->
            key in PRESERVE_KEYS ||
                (key in registryKeys && key !in backupKeys && key !in seedingKeys) ||
                (key !in registryKeys && dataKind(key) == null &&
                    !key.startsWith("cache_") && !key.startsWith("kp_cache_"))
        }
    }

    private val PRESERVE_KEYS = setOf(
        "navigationLastTab", "darkTheme", "themeAccentMigratedCobalt",
        "themeChipSpacingMigrated6", "themeChipSpacingMigrated4", "themeChipSpacingMigrated6b",
        "wallpaper_library_device_id")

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
            throw IOException("需要先开启「所有文件访问」权限才能备份/恢复本地 py/js 站源：系统设置 → 应用 → 拾光 → 权限 → 所有文件访问，开启后重试")
        }
    }

    private fun collectAssets(store: BackupStore, linked: LinkedSnapshots?): Map<String, File> {
        val result = sortedMapOf<String, File>()
        for ((group, directory) in store.assetRoots()) {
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
            "sources" -> name == "sources.json" || ext in setOf("js", "py")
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
    private fun prepareFiles(store: BackupStore, backup: Prepared): List<FileReplacement> {
        if (backup.assets.keys.any { it.startsWith("sources/") }) requireScriptsAccess(store)
        val plans = mutableListOf<FileReplacement>()
        try {
            for ((group, root) in store.assetRoots()) {
                if (group == "sources" || (group == LOCAL_CONFIGS && !backup.localConfigsCaptured)) continue
                plans += stageDirectory(root, backup.assets.filterKeys { it.startsWith("$group/") }
                    .mapKeys { it.key.removePrefix("$group/") })
            }
            if (backup.localConfigsCaptured) plans += stageDirectory(store.localConfigMetaDir, emptyMap())
            val existing = synchronized(LocalConfigSources.IO_LOCK) { existingSources(store) }
            val incoming = backup.assets.filterKeys { it.startsWith("sources/") }
            for (path in (existing + incoming.keys).sorted()) {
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
        return children.filter { it.isFile && validAssetName("sources/${it.name}") }.mapTo(HashSet()) { "sources/${it.name}" }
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

    // ---- 数据键清单（注册表外的用户数据：接口/主题/壁纸路径等，类型写死） ----

    private val DATA_KEYS: Map<String, Kind> =
        listOf("api_url", "api_line_source", "home_api", "parse_default", "remote_tvbox_host", "themeConfig",
            "koreplay_local_script_sources", "mobile_online_subtitle_choice", "episode_number_rules",
            "mobile_logvar_sources", "wallpaperLocalPath", "wallpaperNetworkUrl", "wallpaperCachedNetworkPath",
            "wallpaperHistory").associateWith { Kind.STRING } +
        listOf("api_history", "api_line_list", "search_history", "navIconHistory").associateWith { Kind.LIST } +
        // 主题旧开关与一次性迁移标记：不带走的话，换设备恢复后迁移会对已迁移的主题再跑一遍
        // （手动选回的旧强调色/间距会被改掉）；旧备份缺这些键时靠 PRESERVE_KEYS 保留当前值。
        listOf("darkTheme", "themeAccentMigratedCobalt", "themeChipSpacingMigrated6",
            "themeChipSpacingMigrated4", "themeChipSpacingMigrated6b").associateWith { Kind.BOOL } +
        mapOf("disclaimerAcceptedVersion" to Kind.INT)
    private val DATA_PREFIXES = listOf(
        "api_home_" to Kind.STRING, "jsRuntime_" to Kind.STRING, "subtitle_source_" to Kind.BOOL,
        "mobile_skip_intro_" to Kind.INT, "mobile_skip_outro_" to Kind.INT,
        "t4ProDisplayStyle_" to Kind.STRING, "t4ProShowFilters_" to Kind.BOOL,
    )

    private fun dataKind(key: String): Kind? =
        DATA_KEYS[key] ?: DATA_PREFIXES.firstOrNull { key.startsWith(it.first) }?.second

    // ---- 基础 IO ----

    private fun copyDocument(context: Context, uri: Uri, workspace: File): File {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("无法读取所选备份文件")
        return File(workspace, "import.korebackup").also { file ->
            input.use { source -> file.outputStream().use { copyLimited(source, it, MAX_ARCHIVE_BYTES) } }
        }
    }

    private fun sha256(file: File): String {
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
