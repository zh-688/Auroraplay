package com.github.tvbox.osc.mobile.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/**
 * 本地字幕导入：系统文件选择器只给临时读权限，播放器和按集恢复都要
 * 稳定路径，所以选中后复制到应用私有目录，再交给现有外挂字幕列表。
 * 同内容同格式按哈希去重，重复选择不会堆副本。
 */
internal object LocalSubtitles {
    private const val MAX_BYTES = 20L * 1024 * 1024
    private val supported = setOf("srt", "ass", "ssa", "vtt", "stl")

    data class ImportResult(val items: List<ExternalSubtitle>, val failed: Int)

    /** 返回规范化扩展名；不支持或无扩展名返回空。SSA 与 ASS 同格式，落盘改 .ass 供现有解析器识别。 */
    internal fun normalizedExtension(displayName: String): String {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        if (ext !in supported) return ""
        return if (ext == "ssa") "ass" else ext
    }

    internal fun copiedFileName(contentHash: String, extension: String): String =
        "$contentHash.$extension"

    internal fun label(displayName: String): String =
        displayName.ifBlank { "本地字幕" } + "（本地）"

    fun importFiles(context: Context, uris: List<Uri>): ImportResult {
        val dir = File(context.filesDir, "local_subtitles").apply { mkdirs() }
        val items = mutableListOf<ExternalSubtitle>()
        var failed = 0
        for (uri in uris) {
            runCatching {
                val displayName = displayName(context, uri)
                val extension = normalizedExtension(displayName)
                require(extension.isNotEmpty()) { "不支持的字幕格式" }
                val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        require(total <= MAX_BYTES) { "字幕文件过大" }
                        out.write(buffer, 0, read)
                    }
                    out.toByteArray()
                } ?: error("无法读取字幕文件")
                require(bytes.isNotEmpty()) { "字幕文件为空" }
                val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
                    .joinToString("") { "%02x".format(it) }
                val target = File(dir, copiedFileName(hash, extension))
                if (!target.isFile || target.length() != bytes.size.toLong()) {
                    val tmp = File(dir, ".${target.name}.${UUID.randomUUID()}.tmp")
                    try {
                        tmp.writeBytes(bytes)
                        if (!tmp.renameTo(target)) {
                            // 同内容并发导入时目标可能已被另一轮写好；内容同哈希可直接用。
                            if (!target.isFile || target.length() != bytes.size.toLong()) {
                                error("字幕保存失败")
                            }
                        }
                    } finally {
                        tmp.delete()
                    }
                }
                ExternalSubtitle(target.absolutePath, label(displayName))
            }.onSuccess { item ->
                if (items.none { it.url == item.url }) items += item
            }.onFailure {
                failed++
            }
        }
        return ImportResult(items, failed)
    }

    private fun displayName(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
            }
        }.getOrNull()
        return fromProvider?.takeIf { it.isNotBlank() }
            ?: Uri.decode(uri.lastPathSegment.orEmpty()).substringAfterLast('/')
    }
}
