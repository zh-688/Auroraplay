package com.github.tvbox.osc.mobile.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.github.tvbox.osc.mobile.NoPy
import com.github.tvbox.osc.mobile.PyOnly
import com.github.tvbox.osc.mobile.ui.local.LocalConfig
import com.github.tvbox.osc.util.LocalConfigSources
import com.github.tvbox.osc.util.MD5
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.PrefsConfig
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** 自定义站源的本地脚本聚合存储。 */
object LocalScriptSourceStore {
    private const val STORAGE_KEY = "koreplay_local_script_sources"
    private const val CUSTOM_CONFIG_NAME = "自定义站源"
    private val gson = Gson()

    // 同步去重：进设置页、点选聚合、首页加载会在几秒内连着扫同一目录，
    // 5 秒内复用上次结果；手动刷新和导入走 force 真扫。
    private var lastSyncAt = 0L
    private var lastSyncDirectory: String? = null
    private var lastSyncResult: SyncResult? = null
    private var legacyDirectoryChecked = false
    private val catalogContentCache = HashMap<String, String>()

    data class Record(
        val id: String,
        val name: String,
        val key: String,
        val path: String,
        val type: String,
        val apiUrl: String? = null,
        val siteType: Int? = null,
        val ext: String? = null,
        val header: String? = null,
        val sourceId: String? = null,
        /** 用户在自定义站源列表里隐藏：目录表写 hide:1，首页站源切换与搜索不显示。 */
        val hidden: Boolean = false,
    )

    /** 自定义站源分类：本地 py / 本地 js / 手动添加的远程源（T0/T1/T4）。 */
    enum class Category { PY, JS, REMOTE }

    fun categoryOf(record: Record): Category = when {
        record.path.isBlank() -> Category.REMOTE
        record.type.equals("py", ignoreCase = true) -> Category.PY
        else -> Category.JS
    }

    data class SyncResult(
        val readable: Boolean,
        val added: Int = 0,
        val removed: Int = 0,
        val total: Int = 0,
    ) {
        val changed: Boolean get() = added > 0 || removed > 0
    }

    /** 更换脚本文件的结果：界面按状态分别提示，IN_USE 带占用它的站源名。 */
    enum class ReplaceStatus { SUCCESS, IN_USE, INVALID_FILE, NO_PERMISSION, FAILED }

    data class ReplaceResult(
        val status: ReplaceStatus,
        val conflictName: String? = null,
    ) {
        val ok: Boolean get() = status == ReplaceStatus.SUCCESS
    }

    fun aggregateApi(): String = LocalConfigSources.SCRIPT_CATALOG_URL

    fun configName(): String = CUSTOM_CONFIG_NAME

    fun managedDirectory(): File = File(Environment.getExternalStorageDirectory(), LocalConfigSources.SCRIPT_DIRECTORY)

    /** 自定义站源目录在共享存储（Shiguang/sources），读写都靠「所有文件访问」权限。 */
    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    /**
     * 这条接口地址是否需要「所有文件访问」权限才能读：
     * 自定义站源聚合目录、共享存储里的原文件（关联原文件/手动输入的 clan://）需要；
     * 导入副本在应用专属目录（Android/data/<包名>/files/local_configs）不需要，
     * 在线接口也不需要。权限被关后点选前先用它判断，免得只报含糊的加载失败。
     */
    fun needsAllFilesAccess(context: Context, url: String): Boolean {
        val clean = url.trim()
        if (isAggregate(clean)) return true
        val file = LocalConfig.fromApi(clean) ?: return false
        val path = canonicalPathOf(file)
        val appRoots = listOfNotNull(
            context.filesDir,
            context.cacheDir,
            context.noBackupFilesDir,
            context.codeCacheDir,
            context.getExternalFilesDir(null),
            context.externalCacheDir,
        ) + context.getExternalMediaDirs().filterNotNull()
        if (appRoots.any { root ->
                val rootPath = canonicalPathOf(root)
                path == rootPath || isInside(path, rootPath)
            }
        ) {
            return false
        }
        val externalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?: return false
        return isInside(path, canonicalPathOf(externalRoot))
    }

    /** 托管目录在共享存储且未授权时写不进去，提前明确失败，别让 writeText 抛 IOException。 */
    private fun canWriteManagedDirectory(directory: File): Boolean =
        !isUnderExternalStorage(directory) || hasAllFilesAccess()

    private fun isUnderExternalStorage(file: File): Boolean {
        val externalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
            ?: return false
        return isInside(canonicalPathOf(file), canonicalPathOf(externalRoot))
    }

    /** 先重建 sources.json 再存记录：写盘失败时记录保持原样，返回明确的失败。 */
    private fun persist(items: List<Record>, directory: File = managedDirectory()): Boolean =
        runCatching {
            rebuildAggregate(items, directory)
            saveRecords(items)
            lastSyncAt = 0L
        }.isSuccess

    fun records(): List<Record> {
        val raw = Prefs.get(STORAGE_KEY, "[]") ?: "[]"
        return runCatching {
            // Gson 反射能造出字段为 null 的记录（旧备份/手改数据），
            // 关键字段缺失或 id 重复的条目直接丢，不让后面到处 NPE。
            gson.fromJson(raw, Array<Record>::class.java)?.toList().orEmpty()
                .filter {
                    !it.id.isNullOrBlank() && !it.key.isNullOrBlank() &&
                        !it.name.isNullOrBlank() && (it.path as String?) != null &&
                        !it.type.isNullOrBlank()
                }
                .distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    /**
     * 扫描 /storage/emulated/0/Shiguang/sources/ 目录，双向同步本地 .py/.js 文件：
     * - 目录里新增的 .py/.js 自动登记进自定义站源并重建 sources.json；
     * - 目录里已删除的 .py/.js 自动从记录和 sources.json 中移除；
     * - HTTP/T4 自定义站源和现有脚本的自定义名称/ext/header 原样保留；
     * - 目录不可读（如缺少存储权限）时不做任何破坏性变更。
     */
    @Synchronized
    fun syncDirectory(directory: File = managedDirectory(), force: Boolean = false): SyncResult {
        if (!force) {
            val cached = lastSyncResult
            if (cached != null && cached.readable && lastSyncDirectory == directory.absolutePath &&
                System.currentTimeMillis() - lastSyncAt < SYNC_DEDUPE_MS
            ) {
                return cached.copy(added = 0, removed = 0)
            }
        }
        migrateLegacyDirectory(directory)
        migrateCatalogUrl()
        val current = records()
        val diskFiles = listReadableScripts(directory)
            ?: return SyncResult(readable = false, total = current.size)
        val managedRoot = directory.absolutePath
        val byCanonical = LinkedHashMap<String, File>(diskFiles.size)
        val byName = HashMap<String, File>(diskFiles.size)
        for (file in diskFiles) {
            // 目录内文件用绝对路径做键即可，少一轮 canonicalPath 的 stat。
            byCanonical[file.absolutePath] = file
            byName[file.name.lowercase()] = file
        }

        val kept = mutableListOf<Record>()
        val matched = mutableSetOf<String>()
        var removed = 0
        for (record in current) {
            if (record.path.isBlank()) {
                kept += record
                continue
            }
            val file = File(record.path)
            val canonical = if (isInside(record.path, managedRoot)) record.path else canonicalPathOf(file)
            // 旧备份恢复后记录路径还是 peekpro_sources，按文件名认领新目录里的同一文件，
            // 保住自定义名称/ext/header，不当成删除+新增。
            val diskFile = byCanonical[canonical]
                ?: if (record.path.contains("/peekpro_sources/")) {
                    byName[file.name.lowercase()]?.takeIf { it.absolutePath !in matched }
                } else null
            when {
                diskFile != null -> {
                    matched += diskFile.absolutePath
                    val ext = extension(diskFile.name) ?: record.type
                    val normalized = if (record.path != diskFile.absolutePath || record.type != ext) {
                        record.copy(path = diskFile.absolutePath, type = ext)
                    } else record
                    kept += normalized
                }
                isInside(canonical, managedRoot) -> removed++
                file.isFile -> kept += record
                else -> removed++
            }
        }

        var added = 0
        for ((canonical, file) in byCanonical) {
            if (canonical in matched) continue
            val ext = extension(file.name) ?: continue
            kept += newRecord(file, ext, digest(canonical), kept)
            added++
        }

        val catalog = File(directory, LocalConfigSources.SCRIPT_CATALOG_NAME)
        // 目录表内容与记录不一致（跨版恢复覆盖、手动改坏、写一半被杀）也重建自愈，
        // 不然隐藏/名称/顺序与管理列表长期对不上，点刷新也修不好。
        val catalogStale = kept.isNotEmpty() && catalog.isFile &&
            runCatching { catalog.readText(Charsets.UTF_8) != catalogJson(kept) }.getOrDefault(true)
        val needRebuild = added > 0 || removed > 0 || kept != current || catalogStale ||
            (kept.isNotEmpty() && !catalog.isFile)
        if (needRebuild) {
            val persisted = runCatching {
                if (kept.isEmpty()) {
                    Prefs.put(STORAGE_KEY, "[]")
                    catalog.delete()
                } else {
                    rebuildAggregate(kept, directory)
                    saveRecords(kept)
                }
            }.isSuccess
            if (!persisted) {
                return SyncResult(readable = false, total = current.size)
            }
        }
        val result = SyncResult(readable = true, added = added, removed = removed, total = kept.size)
        lastSyncAt = System.currentTimeMillis()
        lastSyncDirectory = directory.absolutePath
        lastSyncResult = result
        return result
    }

    /**
     * 一次性迁移：Shiguang/peekpro_sources → Shiguang/sources。
     * 文件搬过去、记录路径和已保存的聚合地址改新名；没权限时不标记，
     * 授权后下次同步再迁。进程内只查一次，日常同步不为旧目录多 stat。
     */
    private fun migrateLegacyDirectory(directory: File) {
        if (legacyDirectoryChecked) return
        if (directory.absolutePath != managedDirectory().absolutePath) return
        if (!hasAllFilesAccess()) return
        val legacy = File(
            Environment.getExternalStorageDirectory(),
            LocalConfigSources.LEGACY_SCRIPT_DIRECTORY,
        )
        runCatching {
            if (legacy.isDirectory) {
                if (!directory.isDirectory) directory.mkdirs()
                legacy.listFiles().orEmpty().forEach { file ->
                    if (!file.isFile) return@forEach
                    if (file.name == LocalConfigSources.SCRIPT_CATALOG_NAME) {
                        // 聚合目录表按新路径重建，旧表不搬。
                        file.delete()
                        return@forEach
                    }
                    val target = File(directory, file.name)
                    when {
                        !target.exists() -> file.renameTo(target)
                        file.length() == target.length() &&
                            MD5.getFileMd5(file).let { it.isNotEmpty() && it == MD5.getFileMd5(target) } ->
                            file.delete()
                        else -> file.renameTo(File(directory, uniqueFileName(directory, file.name)))
                    }
                }
                legacy.delete()
            }
            // 记录路径与已保存地址改新名，内容没变不写。
            val current = records()
            val migrated = current.map { record ->
                if (record.path.contains("/peekpro_sources/")) {
                    record.copy(path = record.path.replace("/peekpro_sources/", "/sources/"))
                } else record
            }
            if (migrated != current) saveRecords(migrated)
            val active = Prefs.get(PrefsConfig.API_URL, "") ?: ""
            if (active == LocalConfigSources.LEGACY_SCRIPT_CATALOG_URL) {
                Prefs.put(PrefsConfig.API_URL, LocalConfigSources.SCRIPT_CATALOG_URL)
            }
            val lines = Prefs.get(PrefsConfig.API_LINE_LIST, ArrayList<String>())
            if (lines.any { it.contains(LocalConfigSources.LEGACY_SCRIPT_CATALOG_URL) }) {
                Prefs.put(
                    PrefsConfig.API_LINE_LIST,
                    ArrayList(lines.map {
                        it.replace(
                            LocalConfigSources.LEGACY_SCRIPT_CATALOG_URL,
                            LocalConfigSources.SCRIPT_CATALOG_URL,
                        )
                    }),
                )
            }
            if (!legacy.exists()) legacyDirectoryChecked = true
        }
    }

    /** 旧版三版共用 sources.json：存的聚合地址改成本版目录表，别再读到含另一版站源的表。 */
    private fun migrateCatalogUrl() {
        val target = LocalConfigSources.SCRIPT_CATALOG_URL
        val active = Prefs.get(PrefsConfig.API_URL, "") ?: ""
        if (active != target && LocalConfigSources.isScriptCatalogUrl(active)) {
            Prefs.put(PrefsConfig.API_URL, target)
        }
        val lines = Prefs.get(PrefsConfig.API_LINE_LIST, ArrayList<String>())
        if (lines.any { line -> catalogUrls.any { it != target && line.contains(it) } }) {
            Prefs.put(
                PrefsConfig.API_LINE_LIST,
                ArrayList(lines.map { line ->
                    catalogUrls.filter { it != target }.fold(line) { acc, old -> acc.replace(old, target) }
                }),
            )
        }
    }

    private val catalogUrls: List<String> = listOf(
        "clan://localhost/${LocalConfigSources.SCRIPT_DIRECTORY}/sources.json",
        "clan://localhost/${LocalConfigSources.SCRIPT_DIRECTORY}/sources-pyonly.json",
        "clan://localhost/${LocalConfigSources.SCRIPT_DIRECTORY}/sources-nopy.json",
        LocalConfigSources.LEGACY_SCRIPT_CATALOG_URL,
    )

    fun importUris(context: Context, uris: List<Uri>): Int = importSources(uris) { uri ->
        val name = displayName(context, uri) ?: return@importSources null
        val identity = scriptIdentity(uri) ?: return@importSources null
        ScriptInput(name, identity) { context.contentResolver.openInputStream(uri) }
    }

    /** 来源标识的原始串：file:// 用真实路径，其余用 Uri 本身；导入与更换共用，去重口径一致。 */
    private fun scriptIdentity(uri: Uri): String? =
        if (uri.scheme == "file") uri.path?.let { File(it).canonicalPath } else uri.toString()

    /** 所选文件的文件名（不含目录），界面选好后先显示它，保存才真正替换。 */
    fun pickedScriptName(context: Context, uri: Uri): String? =
        displayName(context, uri)?.substringAfterLast('/')?.substringAfterLast('\\')

    fun isScriptFileName(name: String): Boolean = extension(name) != null

    /**
     * 选文件时先行拒绝：所选文件已是另一条站源在用的，返回那条站源名。
     * 只查来源标识与真实路径、不读内容；保存时 [replaceScriptFile] 再全查一遍（含旧记录的内容比对）。
     */
    fun replacementConflictName(context: Context, recordId: String, uri: Uri): String? {
        val identity = scriptIdentity(uri) ?: return null
        val sourceId = digest(identity)
        val resolved = LocalConfig.fromContentUri(context, uri)?.let { canonicalPathOf(File(it)) }
        return records().firstOrNull { other ->
            other.id != recordId && (other.sourceId == sourceId ||
                (resolved != null && other.path.isNotBlank() &&
                    canonicalPathOf(File(other.path)) == resolved))
        }?.name
    }

    private data class ScriptInput(val name: String, val identity: String, val open: () -> InputStream?)

    @Synchronized
    private fun <T> importSources(sources: List<T>, describe: (T) -> ScriptInput?): Int {
        if (!canWriteManagedDirectory(managedDirectory())) return 0
        val directory = managedDirectory().apply { mkdirs() }
        syncDirectory(directory, force = true)
        val merged = records().toMutableList()
        var imported = 0
        for (source in sources) {
            val input = runCatching { describe(source) }.getOrNull() ?: continue
            val ext = extension(input.name) ?: continue
            if ((PyOnly && ext == "js") || (NoPy && ext == "py")) continue
            val sourceId = digest(input.identity)
            val known = merged.firstOrNull { it.sourceId == sourceId }
            val record = runCatching {
                val temp = File.createTempFile(".import-", ".tmp", directory)
                try {
                    val stream = input.open() ?: return@runCatching null
                    stream.use { copyLimited(it, temp) }
                    // Legacy records have no source ID. Never overwrite a different script just because its name matches.
                    val old = known ?: merged.firstOrNull {
                        val file = File(it.path)
                        file.name.equals(input.name, ignoreCase = true) && file.isFile &&
                            file.length() == temp.length() && MD5.getFileMd5(file).let { it.isNotEmpty() && it == MD5.getFileMd5(temp) }
                    }
                    val target = File(directory, old?.let { File(it.path).name } ?: uniqueFileName(directory, input.name))
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                    // 旧记录路径可能在托管目录外：内容已写进目录文件，记录必须指过去，
                    // 不然同步会把目录文件当新站源再登记一条、旧路径还留着旧内容。
                    old?.copy(path = target.absolutePath, type = ext, sourceId = sourceId)
                        ?: newRecord(target, ext, sourceId, merged)
                } finally { if (temp.exists()) temp.delete() }
            }.getOrNull() ?: continue
            val index = merged.indexOfFirst { it.id == record.id }
            if (index >= 0) merged[index] = record else merged.add(record)
            imported++
        }
        if (imported > 0 && !persist(merged, directory)) return 0
        return imported
    }

    @Synchronized
    fun addHttpSource(
        name: String,
        key: String,
        apiUrl: String,
        siteType: Int,
        ext: String? = null,
        header: String? = null,
    ): Boolean {
        val cleanUrl = apiUrl.trim()
        if (name.isBlank() || key.isBlank() || cleanUrl.isBlank()) return false
        if (!canWriteManagedDirectory(managedDirectory())) return false
        val merged = records().toMutableList()
        val record = Record(
            id = digest("http|$cleanUrl|$key").take(16),
            name = name.trim(),
            key = key.trim(),
            path = "",
            type = "t4",
            apiUrl = cleanUrl,
            siteType = siteType,
            ext = ext?.trim()?.takeIf { it.isNotBlank() },
            header = header?.trim()?.takeIf { it.isNotBlank() },
        )
        val index = merged.indexOfFirst { it.id == record.id || it.key == record.key || it.apiUrl == cleanUrl }
        // key 撞上本地脚本源：拒绝，别把本地记录静默顶掉成孤儿文件。
        if (index >= 0 && merged[index].path.isNotBlank()) return false
        if (index >= 0) merged[index] = record.copy(hidden = merged[index].hidden) else merged += record
        return persist(merged)
    }

    @Synchronized
    fun updateRecord(record: Record): Boolean {
        val cleanName = record.name.trim()
        val cleanKey = record.key.trim()
        val cleanUrl = record.apiUrl?.trim().orEmpty()
        if (cleanName.isBlank() || cleanKey.isBlank()) return false
        if (record.path.isBlank() && cleanUrl.isBlank()) return false
        if (!canWriteManagedDirectory(managedDirectory())) return false
        val merged = records().toMutableList()
        val index = merged.indexOfFirst { it.id == record.id }
        if (index < 0) return false
        if (merged.withIndex().any { it.index != index && it.value.key == cleanKey }) return false
        merged[index] = record.copy(
            name = cleanName,
            key = cleanKey,
            apiUrl = cleanUrl.takeIf { it.isNotBlank() },
            ext = record.ext?.trim()?.takeIf { it.isNotBlank() },
            header = record.header?.trim()?.takeIf { it.isNotBlank() },
        )
        return persist(merged)
    }

    /**
     * 给一条本地脚本站源更换脚本文件（py/js 互换都行），[edited] 是编辑页当前填的名称/key/ext/header：
     * - 条目的 id、顺序不变，key/ext/header 按编辑页保存，不因换文件被重置；
     * - 名称若还是旧文件名（不带扩展名或带扩展名）自动跟随新文件名，自定义名不动；
     * - 新文件复制进托管目录、旧文件删除、sources.json 重建；
     * - 来源标识更新为新文件：之后再导入同一文件认到这条更新内容，不重复新增；
     *   记录路径指向目录里的新文件，目录同步直接认领，不当新增；
     * - 所选文件已是另一条站源在用的（来源标识、真实路径，或无来源标识的旧记录同名同内容）直接拒绝。
     * 落盘失败时回滚新文件并恢复旧文件，记录保持原样。
     */
    @Synchronized
    fun replaceScriptFile(context: Context, edited: Record, uri: Uri): ReplaceResult {
        val cleanName = edited.name.trim()
        val cleanKey = edited.key.trim()
        if (cleanName.isBlank() || cleanKey.isBlank()) return ReplaceResult(ReplaceStatus.FAILED)
        val directory = managedDirectory()
        if (!canWriteManagedDirectory(directory)) return ReplaceResult(ReplaceStatus.NO_PERMISSION)
        val display = pickedScriptName(context, uri)?.takeIf { it.isNotBlank() }
            ?: return ReplaceResult(ReplaceStatus.INVALID_FILE)
        val ext = extension(display) ?: return ReplaceResult(ReplaceStatus.INVALID_FILE)
        if ((PyOnly && ext == "js") || (NoPy && ext == "py")) return ReplaceResult(ReplaceStatus.INVALID_FILE)
        val identity = scriptIdentity(uri) ?: return ReplaceResult(ReplaceStatus.INVALID_FILE)
        val sourceId = digest(identity)
        val current = records()
        val index = current.indexOfFirst { it.id == edited.id }
        if (index < 0) return ReplaceResult(ReplaceStatus.FAILED)
        val original = current[index]
        if (original.path.isBlank()) return ReplaceResult(ReplaceStatus.FAILED)
        if (current.withIndex().any { it.index != index && it.value.key == cleanKey }) {
            return ReplaceResult(ReplaceStatus.FAILED)
        }
        val resolvedPath = LocalConfig.fromContentUri(context, uri)?.let { canonicalPathOf(File(it)) }
        val conflict = current.firstOrNull { other ->
            other.id != original.id && (other.sourceId == sourceId ||
                (resolvedPath != null && other.path.isNotBlank() &&
                    canonicalPathOf(File(other.path)) == resolvedPath))
        }
        if (conflict != null) return ReplaceResult(ReplaceStatus.IN_USE, conflict.name)
        if (!directory.isDirectory) directory.mkdirs()
        if (!directory.isDirectory) return ReplaceResult(ReplaceStatus.FAILED)

        val oldFile = File(original.path)
        val oldCanonical = canonicalPathOf(oldFile)
        val directoryCanonical = canonicalPathOf(directory)
        val followName = cleanName == oldFile.nameWithoutExtension || cleanName == oldFile.name
        val newBaseName = display.substringBeforeLast('.', display)
        val finalName = if (followName && newBaseName.isNotBlank()) newBaseName else cleanName

        fun mergedWith(targetPath: String, targetType: String, targetSourceId: String?): List<Record> =
            current.toMutableList().also { merged ->
                merged[index] = original.copy(
                    name = finalName,
                    key = cleanKey,
                    path = targetPath,
                    type = targetType,
                    apiUrl = null,
                    siteType = edited.siteType ?: original.siteType,
                    ext = edited.ext?.trim()?.takeIf { it.isNotBlank() },
                    header = edited.header?.trim()?.takeIf { it.isNotBlank() },
                    sourceId = targetSourceId,
                )
            }

        // 选的就是当前文件本身：只保存编辑页的字段改动，路径与来源标识都不动。
        if (resolvedPath != null && resolvedPath == oldCanonical) {
            val merged = mergedWith(original.path, original.type, original.sourceId)
            return if (persist(merged, directory)) {
                ReplaceResult(ReplaceStatus.SUCCESS)
            } else {
                ReplaceResult(ReplaceStatus.FAILED)
            }
        }

        var temp: File? = null
        var backup: File? = null
        var placedTarget: File? = null
        try {
            // 所选文件已在托管目录里又不属于任何站源（手动放进去还没同步）：原地认领，
            // 不复制出副本，免得下次目录同步把原文件当新增再登记一条。
            val adoptFile = resolvedPath?.let(::File)?.takeIf {
                // 只认领目录直属文件：子目录里的文件目录同步扫不到，认领后会被同步当已删除移除。
                it.isFile && it.parentFile?.let { parent -> canonicalPathOf(parent) } == directoryCanonical
            }
            val target: File
            if (adoptFile != null) {
                target = adoptFile
            } else {
                val staging = File.createTempFile(".replace-", ".tmp", directory)
                temp = staging
                val stream = context.contentResolver.openInputStream(uri)
                    ?: return ReplaceResult(ReplaceStatus.INVALID_FILE)
                stream.use { copyLimited(it, staging) }
                // 无来源标识的旧记录：同名同内容即同一文件，已被另一条占用则拒绝（口径同导入去重）。
                val legacyConflict = current.firstOrNull { other ->
                    if (other.id == original.id || other.sourceId != null || other.path.isBlank()) {
                        false
                    } else {
                        val file = File(other.path)
                        file.name.equals(display, ignoreCase = true) && file.isFile &&
                            file.length() == staging.length() &&
                            MD5.getFileMd5(file).let { it.isNotEmpty() && it == MD5.getFileMd5(staging) }
                    }
                }
                if (legacyConflict != null) {
                    return ReplaceResult(ReplaceStatus.IN_USE, legacyConflict.name)
                }
                target = if (display.equals(oldFile.name, ignoreCase = true) &&
                    isInside(oldCanonical, directoryCanonical)
                ) {
                    // 新旧同名：覆盖自己那份文件，路径不变。
                    oldFile
                } else {
                    File(directory, uniqueFileName(directory, display))
                }
                if (target == oldFile && oldFile.isFile) {
                    val saved = File.createTempFile(".replace-backup-", ".tmp", directory)
                    backup = saved
                    saved.delete()
                    if (!oldFile.renameTo(saved)) return ReplaceResult(ReplaceStatus.FAILED)
                }
                Files.move(
                    staging.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
                temp = null
                placedTarget = target
            }
            val merged = mergedWith(target.absolutePath, ext, sourceId)
            if (!persist(merged, directory)) {
                placedTarget?.delete()
                placedTarget = null
                val saved = backup
                if (saved != null && saved.isFile && saved.renameTo(oldFile)) backup = null
                return ReplaceResult(ReplaceStatus.FAILED)
            }
            backup?.delete()
            backup = null
            if (target.absolutePath != original.path) {
                deleteManagedScriptFile(original, merged, directory)
            }
            return ReplaceResult(ReplaceStatus.SUCCESS)
        } catch (_: Exception) {
            placedTarget?.delete()
            val saved = backup
            if (saved != null && saved.isFile && !oldFile.exists() && saved.renameTo(oldFile)) {
                backup = null
            }
            return ReplaceResult(ReplaceStatus.FAILED)
        } finally {
            temp?.delete()
            // 旧文件已恢复/已成功替换才清备份；恢复失败时留着备份文件，别把旧内容也删掉。
            if (oldFile.exists()) backup?.delete()
        }
    }

    @Synchronized
    fun deleteRecord(id: String, directory: File = managedDirectory()): Boolean {
        if (!canWriteManagedDirectory(directory)) return false
        val current = records()
        val target = current.firstOrNull { it.id == id } ?: return false
        val merged = current.filterNot { it.id == id }
        // 先落盘再删文件：落盘失败时记录与文件都原样，站源还能用；
        // 先删文件的话失败后记录指向已删文件，站源直接坏掉。
        if (merged.isEmpty()) {
            val catalog = File(directory, LocalConfigSources.SCRIPT_CATALOG_NAME)
            if (catalog.exists() && !catalog.delete()) return false
            Prefs.put(STORAGE_KEY, "[]")
            if (!deleteManagedScriptFile(target, merged, directory)) {
                // 文件没删掉就报成功的话，下次同步会把残留文件重新登记，
                // 像没删一样（与 deleteAll 同口径）：回滚记录让用户重试
                persist(current, directory)
                return false
            }
            return true
        }
        if (!persist(merged, directory)) return false
        if (!deleteManagedScriptFile(target, merged, directory)) {
            persist(current, directory)
            return false
        }
        return true
    }

    @Synchronized
    fun deleteRecordByKey(key: String, directory: File = managedDirectory()): Boolean {
        val target = records().firstOrNull { it.key == key } ?: return false
        return deleteRecord(target.id, directory)
    }

    fun recordByKey(key: String): Record? = records().firstOrNull { it.key == key }

    fun isLocalScriptByKey(key: String): Boolean = recordByKey(key)?.path?.isNotBlank() == true

    @Synchronized
    fun reorderRecordsByKeys(orderedKeys: List<String>, directory: File = managedDirectory()): Boolean {
        if (!canWriteManagedDirectory(directory)) return false
        val current = records()
        val reordered = reorderByKeys(current, orderedKeys)
        if (reordered.map { it.id } == current.map { it.id }) return false
        return persist(reordered, directory)
    }

    internal fun reorderByKeys(current: List<Record>, orderedKeys: List<String>): List<Record> {
        if (current.size <= 1 || orderedKeys.isEmpty()) return current
        val byKey = current.associateBy { it.key }
        val reordered = ArrayList<Record>(current.size)
        // 按 id 去重不按 key：记录里万一有重复 key，按 key 去重会把
        // 后一条在排序落盘时静默丢掉。
        val seen = HashSet<String>(current.size)
        for (key in orderedKeys) {
            val record = byKey[key] ?: continue
            if (seen.add(record.id)) reordered += record
        }
        for (record in current) {
            if (seen.add(record.id)) reordered += record
        }
        return reordered
    }

    /**
     * 分类筛选下拖动排序的合并：子集的新顺序填回全表里子集原先占的位置，
     * 其他分类的相对位置不动，目录表顺序只在这一类内部变化。
     */
    internal fun mergeSubsetOrder(current: List<Record>, reorderedSubset: List<Record>): List<Record> {
        val subset = reorderedSubset.distinctBy { it.id }
        val subsetIds = subset.map { it.id }.toSet()
        val queue = ArrayDeque(subset)
        return current.map {
            if (it.id in subsetIds && queue.isNotEmpty()) queue.removeFirst() else it
        }
    }

    @Synchronized
    fun deleteAll(): Boolean {
        val directory = managedDirectory()
        val changed = records().isNotEmpty() || directory.exists()
        if (!changed) return false
        // 没权限时目录删不掉：明确失败且保留记录，别清了记录却留一目录站源文件。
        if (!canWriteManagedDirectory(directory)) return false
        // 目录三版共用：只删本版站源文件和本版目录表，另一版的 py/js 不动。
        val catalogNames = if (PyOnly || NoPy) setOf(LocalConfigSources.SCRIPT_CATALOG_NAME)
            else setOf("sources.json", "sources-pyonly.json", "sources-nopy.json")
        var deleteFailed = false
        directory.listFiles()?.forEach { file ->
            if (file.isFile && (extension(file.name)?.let(::isOwnExtension) == true || file.name in catalogNames)) {
                if (!file.delete() && file.exists()) deleteFailed = true
            }
        }
        // 文件没删掉就别清记录报成功：下次同步会把残留文件重新登记，
        // 像没删一样。保留记录让用户重试，界面报失败。
        if (deleteFailed) return false
        if (directory.listFiles()?.isEmpty() == true) directory.delete()
        catalogContentCache.remove(File(directory, LocalConfigSources.SCRIPT_CATALOG_NAME).absolutePath)
        lastSyncAt = 0L
        Prefs.put(STORAGE_KEY, "[]")
        return true
    }

    fun isAggregate(url: String): Boolean = LocalConfigSources.isScriptCatalogUrl(url.trim())

    private fun newRecord(file: File, extension: String, sourceId: String, existing: List<Record>): Record {
        val path = file.absolutePath
        val baseId = digest(path).take(16)
        val type = extension.lowercase()
        val prefix = if (type == "py") "py_" else "js_"
        val baseKey = prefix + digest(path).take(12)
        val usedIds = existing.mapTo(HashSet()) { it.id }
        val usedKeys = existing.mapTo(HashSet()) { it.key }
        var id = baseId
        var idSuffix = 2
        while (id in usedIds) {
            id = "${baseId}_$idSuffix"
            idSuffix++
        }
        var key = baseKey
        var keySuffix = 2
        while (key in usedKeys) {
            key = "${baseKey}_$keySuffix"
            keySuffix++
        }
        return Record(
            id = id,
            name = file.nameWithoutExtension,
            key = key,
            path = path,
            type = type,
            sourceId = sourceId,
        )
    }

    /** 目录表 JSON：隐藏的源写 hide:1（接口配置既有语义，首页切换/搜索过滤）。 */
    internal fun catalogJson(items: List<Record>): String {
        val sites = JsonArray()
        items.forEach { item ->
            val site = JsonObject()
            site.addProperty("key", item.key)
            site.addProperty("name", item.name)
            site.addProperty("type", item.siteType ?: 3)
            site.addProperty(
                "api",
                item.apiUrl ?: (LocalConfig.toApi(File(item.path)) ?: item.path),
            )
            addFlexibleProperty(site, "ext", item.ext)
            addFlexibleProperty(site, "header", item.header)
            site.addProperty("searchable", 1)
            site.addProperty("quickSearch", 1)
            site.addProperty("changeable", 1)
            if (item.hidden) site.addProperty("hide", 1)
            sites.add(site)
        }
        val root = JsonObject().apply { add("sites", sites) }
        return gson.toJson(root)
    }

    private fun rebuildAggregate(items: List<Record>, directory: File = managedDirectory()) {
        val output = File(directory, LocalConfigSources.SCRIPT_CATALOG_NAME)
        val content = catalogJson(items)
        // 内容和上次写入一致且文件还在就不重写 sources.json，隐私记录里少一次新建/编辑。
        if (catalogContentCache[output.absolutePath] == content && output.isFile) return
        if (output.parentFile?.isDirectory != true) output.parentFile?.mkdirs()
        // 原子写：唯一名 tmp + 原子替换，写一半被杀不会留下截断的目录表，
        // 并发写也不会互踩同一份 tmp（UniqueTmpGuardTest 守卫）。
        CacheFileIo.writeAtomically(output, content)
        catalogContentCache[output.absolutePath] = content
    }

    private fun listReadableScripts(directory: File): List<File>? {
        val externalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val underExternal = isUnderExternalStorage(directory)
        if (underExternal && !hasAllFilesAccess()) {
            // 未授予所有文件访问权限时，listFiles() 会隐藏其他应用放入的文件，必须视为不可读
            return null
        }
        if (directory.isDirectory) {
            val listed = directory.listFiles() ?: return null
            return listed
                .filter {
                    it.isFile && !it.name.startsWith(".") &&
                        extension(it.name)?.let(::isOwnExtension) == true
                }
                .sortedBy { it.name.lowercase() }
        }
        if (directory.exists()) return null
        val storageReadable = if (underExternal) {
            Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED &&
                (directory.parentFile?.listFiles() != null || externalRoot?.listFiles() != null)
        } else {
            directory.parentFile?.listFiles() != null
        }
        return if (storageReadable) emptyList() else null
    }

    /** true = 文件已不在托管目录（本就不用删/已删掉）；false = 还在，删除没成功。 */
    private fun deleteManagedScriptFile(target: Record, remaining: List<Record>, directory: File): Boolean {
        if (target.path.isBlank()) return true
        val file = File(target.path)
        val canonical = canonicalPathOf(file)
        if (!isInside(canonical, canonicalPathOf(directory))) return true
        if (remaining.any { it.path.isNotBlank() && canonicalPathOf(File(it.path)) == canonical }) return true
        if (!file.exists()) return true
        runCatching { file.delete() }
        return !file.exists()
    }

    private fun canonicalPathOf(file: File): String = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }

    private fun isInside(childCanonical: String, parentCanonical: String): Boolean {
        val normalizedParent = parentCanonical.trimEnd(File.separatorChar)
        return childCanonical.startsWith(normalizedParent + File.separatorChar)
    }

    private fun addFlexibleProperty(target: JsonObject, name: String, raw: String?) {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return
        val json = runCatching { JsonParser.parseString(value) }.getOrNull()
        if (json != null && !json.isJsonNull) target.add(name, json) else target.addProperty(name, value)
    }

    private fun saveRecords(items: List<Record>) {
        val json = gson.toJson(items)
        if ((Prefs.get(STORAGE_KEY, "[]") ?: "[]") != json) Prefs.put(STORAGE_KEY, json)
    }

    private const val SYNC_DEDUPE_MS = 5_000L

    /** 本版能用的脚本扩展名：极光 py、曙光 js、拾光两者。共享目录里另一版的文件不登记。 */
    private fun isOwnExtension(ext: String): Boolean = when {
        PyOnly -> ext == "py"
        NoPy -> ext == "js"
        else -> true
    }

    private fun extension(name: String): String? = when {
        name.endsWith(".py", ignoreCase = true) -> "py"
        name.endsWith(".js", ignoreCase = true) -> "js"
        else -> null
    }

    private fun uniqueFileName(directory: File, original: String): String {
        // 去掉前导点：.hidden.py 这类隐藏名目录同步扫不到，导入后会被
        // 当已删除移除；落盘改成普通文件名才能被同步认领。
        val clean = original.substringAfterLast('/').substringAfterLast('\\')
            .trimStart('.').ifBlank { "source.js" }
        val base = clean.substringBeforeLast('.', clean)
        val suffix = clean.substringAfterLast('.', "js")
        var candidate = clean
        var index = 2
        while (File(directory, candidate).exists()) {
            candidate = "$base-$index.$suffix"
            index++
        }
        return candidate
    }

    private fun displayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.path?.substringAfterLast('/')
        val cursor: Cursor? = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        }.getOrNull()
        cursor?.use { if (it.moveToFirst()) return it.getString(0) }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    /** 脚本文件上限（与备份单文件上限同档）：超限抛错，导入/更换按失败处理。 */
    private const val MAX_SCRIPT_BYTES = 64L * 1024 * 1024

    private fun copyLimited(input: InputStream, target: File) {
        input.use { stream ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    require(total <= MAX_SCRIPT_BYTES) { "脚本文件超过 64MB 上限" }
                    output.write(buffer, 0, read)
                }
            }
        }
    }

    private fun digest(value: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(value.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
