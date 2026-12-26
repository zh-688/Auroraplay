package com.github.tvbox.osc.mobile.data

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.OpenableColumns
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.github.tvbox.osc.mobile.ui.local.LocalConfig
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.LocalConfigSources
import com.github.tvbox.osc.util.MD5
import com.orhanobut.hawk.Hawk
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
    )

    data class SyncResult(
        val readable: Boolean,
        val added: Int = 0,
        val removed: Int = 0,
        val total: Int = 0,
    ) {
        val changed: Boolean get() = added > 0 || removed > 0
    }

    fun aggregateApi(): String = LocalConfigSources.SCRIPT_CATALOG_URL

    fun configName(): String = CUSTOM_CONFIG_NAME

    fun managedDirectory(): File = File(Environment.getExternalStorageDirectory(), LocalConfigSources.SCRIPT_DIRECTORY)

    private fun legacyDirectory(): File =
        File(Environment.getExternalStorageDirectory(), LocalConfigSources.LEGACY_SCRIPT_DIRECTORY)

    fun records(): List<Record> {
        val raw = Hawk.get(STORAGE_KEY, "[]") ?: "[]"
        return runCatching {
            gson.fromJson(raw, Array<Record>::class.java)?.toList().orEmpty()
        }.getOrDefault(emptyList())
    }

    /**
     * 扫描 /storage/emulated/0/Shiguang/peekpro_sources/ 目录，双向同步本地 .py/.js 文件：
     * - 目录里新增的 .py/.js 自动登记进自定义站源并重建 sources.json；
     * - 目录里已删除的 .py/.js 自动从记录和 sources.json 中移除；
     * - HTTP/T4 自定义站源和现有脚本的自定义名称/ext/header 原样保留；
     * - 目录不可读（如缺少存储权限）时不做任何破坏性变更。
     */
    @Synchronized
    fun syncDirectory(directory: File = managedDirectory()): SyncResult {
        if (canonicalPathOf(directory) == canonicalPathOf(managedDirectory())) migrateLegacyDirectory()
        val current = records()
        val diskFiles = listReadableScripts(directory)
            ?: return SyncResult(readable = false, total = current.size)
        val managedRoot = canonicalPathOf(directory)
        val byCanonical = LinkedHashMap<String, File>(diskFiles.size)
        for (file in diskFiles) {
            byCanonical[canonicalPathOf(file)] = file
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
            val canonical = canonicalPathOf(file)
            val diskFile = byCanonical[canonical]
            when {
                diskFile != null -> {
                    matched += canonical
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
        val needRebuild = added > 0 || removed > 0 || (kept.isNotEmpty() && !catalog.isFile)
        if (needRebuild) {
            val persisted = runCatching {
                if (kept.isEmpty()) {
                    Hawk.put(STORAGE_KEY, "[]")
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
        return SyncResult(readable = true, added = added, removed = removed, total = kept.size)
    }

    fun importUris(context: Context, uris: List<Uri>): Int = importSources(uris) { uri ->
        val name = displayName(context, uri) ?: return@importSources null
        val identity = if (uri.scheme == "file") uri.path?.let { File(it).canonicalPath } else uri.toString()
        ScriptInput(name, identity ?: return@importSources null) { context.contentResolver.openInputStream(uri) }
    }

    fun importFiles(files: List<File>): Int = importSources(files) { file ->
        if (file.isFile) ScriptInput(file.name, file.canonicalPath) { file.inputStream() } else null
    }

    private data class ScriptInput(val name: String, val identity: String, val open: () -> InputStream?)

    @Synchronized
    private fun <T> importSources(sources: List<T>, describe: (T) -> ScriptInput?): Int {
        val directory = managedDirectory().apply { mkdirs() }
        syncDirectory(directory)
        val merged = records().toMutableList()
        var imported = 0
        for (source in sources) {
            val input = runCatching { describe(source) }.getOrNull() ?: continue
            val ext = extension(input.name) ?: continue
            val sourceId = digest(input.identity)
            val known = merged.firstOrNull { it.sourceId == sourceId }
            val record = runCatching {
                val temp = File.createTempFile(".import-", ".tmp", directory)
                try {
                    val stream = input.open() ?: return@runCatching null
                    stream.use { temp.outputStream().use(it::copyTo) }
                    // Legacy records have no source ID. Never overwrite a different script just because its name matches.
                    val old = known ?: merged.firstOrNull {
                        val file = File(it.path)
                        it.sourceId == null && file.name.equals(input.name, ignoreCase = true) && file.isFile &&
                            file.length() == temp.length() && MD5.getFileMd5(file).let { it.isNotEmpty() && it == MD5.getFileMd5(temp) }
                    }
                    val target = File(directory, old?.let { File(it.path).name } ?: uniqueFileName(directory, input.name))
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                    old?.copy(sourceId = sourceId) ?: newRecord(target, ext, sourceId, merged)
                } finally { temp.delete() }
            }.getOrNull() ?: continue
            val index = merged.indexOfFirst { it.id == record.id }
            if (index >= 0) merged[index] = record else merged.add(record)
            imported++
        }
        if (imported > 0) {
            saveRecords(merged)
            rebuildAggregate(merged, directory)
        }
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
        if (index >= 0) merged[index] = record else merged += record
        saveRecords(merged)
        rebuildAggregate(merged)
        return true
    }

    @Synchronized
    fun updateRecord(record: Record): Boolean {
        val cleanName = record.name.trim()
        val cleanKey = record.key.trim()
        val cleanUrl = record.apiUrl?.trim().orEmpty()
        if (cleanName.isBlank() || cleanKey.isBlank()) return false
        if (record.path.isBlank() && cleanUrl.isBlank()) return false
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
        saveRecords(merged)
        rebuildAggregate(merged)
        return true
    }

    @Synchronized
    fun deleteRecord(id: String, directory: File = managedDirectory()): Boolean {
        val current = records()
        val target = current.firstOrNull { it.id == id } ?: return false
        val merged = current.filterNot { it.id == id }
        deleteManagedScriptFile(target, merged, directory)
        if (merged.isEmpty()) {
            Hawk.put(STORAGE_KEY, "[]")
            File(directory, LocalConfigSources.SCRIPT_CATALOG_NAME).delete()
        } else {
            saveRecords(merged)
            rebuildAggregate(merged, directory)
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
        val current = records()
        val reordered = reorderByKeys(current, orderedKeys)
        if (reordered.map { it.id } == current.map { it.id }) return false
        saveRecords(reordered)
        rebuildAggregate(reordered, directory)
        return true
    }

    @Synchronized
    fun pinRecordByKey(key: String, directory: File = managedDirectory()): Boolean {
        val current = records()
        val pinned = pinByKey(current, key)
        if (pinned.map { it.id } == current.map { it.id }) return false
        saveRecords(pinned)
        rebuildAggregate(pinned, directory)
        return true
    }

    @Synchronized
    fun moveRecord(fromIndex: Int, toIndex: Int, directory: File = managedDirectory()): Boolean {
        val current = records()
        val moved = moveRecordAt(current, fromIndex, toIndex)
        if (moved.map { it.id } == current.map { it.id }) return false
        saveRecords(moved)
        rebuildAggregate(moved, directory)
        return true
    }

    internal fun reorderByKeys(current: List<Record>, orderedKeys: List<String>): List<Record> {
        if (current.size <= 1 || orderedKeys.isEmpty()) return current
        val byKey = current.associateBy { it.key }
        val reordered = ArrayList<Record>(current.size)
        val seen = HashSet<String>(current.size)
        for (key in orderedKeys) {
            val record = byKey[key] ?: continue
            if (seen.add(record.key)) reordered += record
        }
        for (record in current) {
            if (seen.add(record.key)) reordered += record
        }
        return reordered
    }

    internal fun pinByKey(current: List<Record>, key: String): List<Record> {
        val index = current.indexOfFirst { it.key == key }
        if (index <= 0) return current
        val result = ArrayList<Record>(current.size)
        result += current[index]
        current.forEachIndexed { i, record -> if (i != index) result += record }
        return result
    }

    internal fun moveRecordAt(current: List<Record>, fromIndex: Int, toIndex: Int): List<Record> {
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return current
        val result = current.toMutableList()
        val moved = result.removeAt(fromIndex)
        result.add(toIndex, moved)
        return result
    }

    @Synchronized
    fun deleteAll(): Boolean {
        val changed = records().isNotEmpty() || managedDirectory().exists() || legacyDirectory().exists()
        Hawk.put(STORAGE_KEY, "[]")
        managedDirectory().deleteRecursively()
        legacyDirectory().deleteRecursively()
        return changed
    }

    /**
     * 一次性迁移：根目录 Koreplay/ 改 Shiguang/ 后，首次同步把旧站源文件搬到新目录，
     * 并改写记录路径与已保存的聚合接口地址。无文件访问权限时旧目录列不出来，
     * 直接跳过，下次同步再试；旧目录不存在时零开销。
     */
    @Synchronized
    fun migrateLegacyDirectory() {
        val legacy = legacyDirectory()
        val directory = managedDirectory()
        val moved = HashMap<String, String>()
        for (file in legacy.listFiles().orEmpty()) {
            if (!directory.isDirectory && !directory.mkdirs()) break
            if (!file.isFile || file.name == LocalConfigSources.SCRIPT_CATALOG_NAME) continue
            val target = File(directory, file.name)
            val destination = when {
                !target.exists() -> target
                target.length() == file.length() && MD5.getFileMd5(target).let {
                    it.isNotEmpty() && it == MD5.getFileMd5(file)
                } -> target
                else -> File(directory, uniqueFileName(directory, file.name))
            }
            val done = runCatching {
                if (destination == target && target.exists()) file.delete()
                else Files.move(file.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
                true
            }.getOrDefault(false)
            if (done) moved[canonicalPathOf(file)] = destination.absolutePath
        }
        // 记录路径改指新目录：本次搬走的按映射，备份恢复回来的旧路径按同名文件对上
        val legacyRoot = canonicalPathOf(legacy)
        val current = records()
        if (moved.isNotEmpty() || current.any { isInside(canonicalPathOf(File(it.path)), legacyRoot) }) {
            val remapped = current.map { record ->
                val canonical = canonicalPathOf(File(record.path))
                val path = moved[canonical] ?: if (isInside(canonical, legacyRoot)) {
                    File(directory, canonical.removePrefix(legacyRoot + File.separatorChar))
                        .takeIf { it.isFile }?.absolutePath
                } else null
                if (path != null && path != record.path) record.copy(path = path) else record
            }
            if (remapped != current) saveRecords(remapped)
        }
        // 已保存的聚合接口地址（含当前接口与首页源选择）改指新目录
        val legacyUrl = LocalConfigSources.LEGACY_SCRIPT_CATALOG_URL
        if (Hawk.get(HawkConfig.API_URL, "") == legacyUrl) {
            Hawk.put(HawkConfig.API_URL, aggregateApi())
            val home = Hawk.get("api_home_${md5Hex(legacyUrl)}", "")
            if (home.isNotEmpty()) Hawk.put("api_home_${md5Hex(aggregateApi())}", home)
        }
        val lines = Hawk.get(HawkConfig.API_LINE_LIST, ArrayList<String>())
        if (lines.any { it.contains(legacyUrl) }) {
            Hawk.put(HawkConfig.API_LINE_LIST, ArrayList(lines.map { it.replace(legacyUrl, aggregateApi()) }))
        }
        File(legacy, LocalConfigSources.SCRIPT_CATALOG_NAME).delete()
        legacy.delete()
        legacy.parentFile?.delete()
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

    private fun rebuildAggregate(items: List<Record>, directory: File = managedDirectory()) {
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
            sites.add(site)
        }
        val root = JsonObject().apply { add("sites", sites) }
        val output = File(directory, LocalConfigSources.SCRIPT_CATALOG_NAME)
        output.parentFile?.mkdirs()
        output.writeText(gson.toJson(root), Charsets.UTF_8)
    }

    private fun listReadableScripts(directory: File): List<File>? {
        val externalRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        val underExternal = externalRoot != null && isInside(canonicalPathOf(directory), canonicalPathOf(externalRoot))
        if (underExternal && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            // Android 11+ 未授予所有文件访问权限时，listFiles() 会隐藏其他应用放入的文件，必须视为不可读
            return null
        }
        if (directory.isDirectory) {
            val listed = directory.listFiles() ?: return null
            return listed
                .filter { it.isFile && !it.name.startsWith(".") && extension(it.name) != null }
                .sortedBy { it.name.lowercase() }
        }
        if (directory.exists()) return null
        val storageReadable = if (underExternal) {
            Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED &&
                (directory.parentFile?.listFiles() != null || externalRoot.listFiles() != null)
        } else {
            directory.parentFile?.listFiles() != null
        }
        return if (storageReadable) emptyList() else null
    }

    private fun deleteManagedScriptFile(target: Record, remaining: List<Record>, directory: File) {
        if (target.path.isBlank()) return
        val file = File(target.path)
        val canonical = canonicalPathOf(file)
        if (!isInside(canonical, canonicalPathOf(directory))) return
        if (remaining.any { it.path.isNotBlank() && canonicalPathOf(File(it.path)) == canonical }) return
        runCatching { file.delete() }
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
        Hawk.put(STORAGE_KEY, gson.toJson(items))
    }

    private fun extension(name: String): String? = when {
        name.endsWith(".py", ignoreCase = true) -> "py"
        name.endsWith(".js", ignoreCase = true) -> "js"
        else -> null
    }

    private fun uniqueFileName(directory: File, original: String): String {
        val clean = original.substringAfterLast('/').substringAfterLast('\\').ifBlank { "source.js" }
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

    private fun digest(value: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(value.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
