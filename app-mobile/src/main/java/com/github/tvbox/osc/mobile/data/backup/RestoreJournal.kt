package com.github.tvbox.osc.mobile.data.backup

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * 恢复期间的后台写入闸门单例：状态判定在 [RestoreGateState]（纯逻辑），
 * 这里只做同步包装。写入点（历史 checkpoint/播放进度/观看时长）在真正
 * 落盘前查 [allowsBackgroundWrite]，关闸期间的写入直接丢弃——恢复完成后
 * 进程会重启，旧会话的进度本就不该再写回恢复后的数据。
 */
internal object RestoreGate {
    private val state = RestoreGateState()

    @Synchronized fun acquire() = state.acquire()

    @Synchronized fun release() = state.release()

    @Synchronized fun latchClosed() = state.latchClosed()

    @Synchronized fun allowsBackgroundWrite(): Boolean = state.allowsBackgroundWrite()
}

/**
 * 恢复 journal 的落盘层：私有目录（noBackupFilesDir，不进系统云备份）里
 * 一份备份载荷 payload + 一份 meta.json（勾选类别、载荷大小与 SHA-256、
 * 自动重跑次数）。写入顺序是原子性的关键：先写载荷并 fsync，再写 meta
 * 并 fsync，meta 出现即代表「恢复已承诺、可能已改了一半数据」；meta
 * 没写完就被杀，说明还没开始改数据，启动时丢弃暂存即可。恢复成功或
 * 正常回滚成功后删 journal；回滚也失败则保留，下次启动整轮重跑。
 * 判定逻辑在 [RestoreJournalRules]，这里只做 IO。
 */
internal object RestoreJournal {
    private const val TAG = "LocalBackup"
    private const val PAYLOAD_NAME = "payload.shiguangbackup"
    private const val META_NAME = "meta.json"
    private val gson = Gson()

    data class Meta(
        val categories: List<String> = emptyList(),
        val attempts: Int = 0,
        val createdAt: Long = 0,
        val payloadBytes: Long = 0,
        val payloadSha256: String = "",
    )

    fun dir(context: Context): File = File(context.noBackupFilesDir, "restore-journal")

    fun payloadFile(dir: File): File = File(dir, PAYLOAD_NAME)

    fun metaFile(dir: File): File = File(dir, META_NAME)

    /** 启动最早一刻调用：有未完成 journal 就先关闸，防止任何后台写入抢在重跑前盖回。 */
    fun acquireGateIfPending(context: Context): Boolean {
        if (!metaFile(dir(context)).isFile) return false
        RestoreGate.acquire()
        return true
    }

    /**
     * 把本次恢复的载荷与类别落盘。已有旧 journal（上次重跑失败保留的）
     * 直接覆盖：新恢复 supersede 旧的；覆盖中途被杀会出现 meta 与载荷
     * 校验对不上，启动时隔离并提示手动恢复，不会静默丢弃。
     */
    fun write(dir: File, archive: File, categories: Set<BackupCategory>) {
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("无法创建恢复记录目录")
        val payloadTmp = File(dir, "$PAYLOAD_NAME.tmp")
        archive.inputStream().use { input ->
            FileOutputStream(payloadTmp).use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }
        val payload = payloadFile(dir)
        if (!payloadTmp.renameTo(payload)) throw IOException("无法保存恢复记录")
        syncDir(dir)
        writeMeta(dir, Meta(
            categories = BackupCategory.entries.filter { it in categories }.map { it.id },
            attempts = 0,
            createdAt = System.currentTimeMillis(),
            payloadBytes = payload.length(),
            payloadSha256 = LocalBackupManager.sha256(payload),
        ))
    }

    /** meta 不存在返回 null；存在但解析失败也返回 null，调用方靠文件存在性区分隔离。 */
    fun readMeta(dir: File): Meta? {
        val file = metaFile(dir)
        if (!file.isFile) return null
        return runCatching { gson.fromJson(file.readText(Charsets.UTF_8), Meta::class.java) }.getOrNull()
    }

    fun payloadIntact(dir: File, meta: Meta): Boolean {
        val payload = payloadFile(dir)
        return payload.isFile && payload.length() == meta.payloadBytes &&
            runCatching { LocalBackupManager.sha256(payload) == meta.payloadSha256 }.getOrDefault(false)
    }

    /** 重跑前先把次数 +1 落盘：重跑中途再被杀也计数，不会无限重试。 */
    fun bumpAttempts(dir: File, meta: Meta) = writeMeta(dir, meta.copy(attempts = meta.attempts + 1))

    private fun writeMeta(dir: File, meta: Meta) {
        val tmp = File(dir, "$META_NAME.tmp")
        FileOutputStream(tmp).use { output ->
            output.write(gson.toJson(meta).toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        if (!tmp.renameTo(metaFile(dir))) throw IOException("无法保存恢复记录")
        syncDir(dir)
    }

    fun clear(dir: File) {
        if (dir.exists() && !dir.deleteRecursively()) {
            // 删不掉下次启动会再重跑一遍（幂等）并计入尝试次数，最终隔离，不会死循环。
            Log.w(TAG, "恢复 journal 删除失败，下次启动将重跑恢复")
        }
    }

    /** 隔离：改名保留现场但不再自动重试；改名失败就直接删，避免每次启动重复处置。 */
    fun quarantine(dir: File) {
        // 隔离目录里有一整份备份载荷（可达上百 MB）：只留最新一份现场，
        // 旧隔离目录先删掉，不然每次失败都多攒一份、永不清理。
        dir.parentFile?.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("${dir.name}-failed-") }
            ?.forEach { it.deleteRecursively() }
        val target = File(dir.parentFile, "${dir.name}-failed-${System.currentTimeMillis()}")
        if (!dir.renameTo(target)) clear(dir)
        Log.w(TAG, "未完成的恢复已隔离到 ${target.name}，需手动重新恢复")
    }

    private fun syncDir(dir: File) {
        // 目录项落盘（rename 的持久性）；个别文件系统不支持打开目录句柄，失败不挡恢复。
        runCatching {
            FileChannel.open(dir.toPath(), StandardOpenOption.READ).use { it.force(true) }
        }
    }
}
