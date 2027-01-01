package com.github.tvbox.osc.mobile.data

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/**
 * 详情/快照磁盘缓存、字体导入、壁纸落盘共用的方式：先写同目录唯一名 tmp，再原子替换目标。
 *
 * - tmp 名带 UUID：并发写同一份缓存各写各的 tmp，不会互相踩半截内容，
 *   最后谁原子替换谁生效，目标永远是某一份完整内容。
 * - 替换走 Files.move(ATOMIC_MOVE)：不先删目标，进程在替换中途被杀，
 *   目标要么是旧的完整一份、要么是新的完整一份，不会消失或半截。
 *   文件系统不支持原子移动时退 REPLACE_EXISTING（仍不先删目标）。
 * - tmp 清理只删够旧的孤儿（写一半被杀留下的）：新鲜 tmp 可能正是
 *   别的线程写一半的，trim 无条件删会把在途写入删掉。
 */
internal object CacheFileIo {

    /** tmp 超过这个年龄没人动过，才当孤儿删（正常写入是毫秒级） */
    const val ORPHAN_TMP_AGE_MS = 60L * 60 * 1000

    fun isOrphanTmp(name: String, lastModifiedMs: Long, nowMs: Long): Boolean =
        name.endsWith(".tmp") && nowMs - lastModifiedMs > ORPHAN_TMP_AGE_MS

    fun isOrphanTmp(file: File, nowMs: Long): Boolean =
        isOrphanTmp(file.name, file.lastModified(), nowMs)

    /**
     * [dir] 里一份唯一名 tmp：并发写同一目标各写各的，不互踩半截内容。
     * 写完用 [moveReplacing] 原子替换目标；失败只删自己这份 tmp，
     * 旧目标保持原样。进程被杀留下的孤儿靠 [deleteOrphanTmps] 按年龄清。
     */
    fun uniqueTmp(dir: File, baseName: String): File =
        File(dir, "$baseName." + UUID.randomUUID() + ".tmp")

    /** 删 [dir] 里超过孤儿年龄的 .tmp；新鲜的不动，可能正是别的线程在途写入。 */
    fun deleteOrphanTmps(dir: File, nowMs: Long = System.currentTimeMillis()) {
        dir.listFiles()?.forEach { if (it.isFile && isOrphanTmp(it, nowMs)) it.delete() }
    }

    /** 把 [text] 原子写到 [target]；失败抛异常且不留 tmp，旧目标保持原样。 */
    fun writeAtomically(target: File, text: String) {
        val dir = target.parentFile ?: File(".")
        val temp = uniqueTmp(dir, target.name)
        try {
            temp.writeText(text)
            moveReplacing(temp, target)
        } finally {
            // 成功时 temp 已被 move 走，delete 返回 false 无副作用；
            // 失败时清掉自己这份半截 tmp，不留孤儿等 trim。
            temp.delete()
        }
    }

    /** 把 [bytes] 原子写到 [target]；失败抛异常且不留 tmp，旧目标保持原样。 */
    fun writeAtomically(target: File, bytes: ByteArray) {
        val dir = target.parentFile ?: File(".")
        val temp = uniqueTmp(dir, target.name)
        try {
            temp.writeBytes(bytes)
            moveReplacing(temp, target)
        } finally {
            temp.delete()
        }
    }

    internal fun moveReplacing(temp: File, target: File) {
        try {
            Files.move(
                temp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (e: IOException) {
            // 原子移动不支持/失败时退普通替换；全程不先删 target，
            // 这一步也失败就把异常抛给调用方，旧目标仍在。
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
