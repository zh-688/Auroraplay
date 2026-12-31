package com.github.tvbox.osc.mobile.data

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 固定 tmp 名互踩守卫：字体导入/壁纸落盘/jar 下载都必须走唯一名 tmp +
 * 原子替换，失败不删旧好文件。源码扫描防固定 tmp 名回潮
 * （只看 src/main，本文件里的字面量不算引用）。
 */
class UniqueTmpGuardTest {

    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "app-mobile/src/main/java").isDirectory &&
                File(dir, "core/src/main/java").isDirectory
            ) return dir
            dir = dir.parentFile
        }
        error("找不到仓库根，user.dir=${System.getProperty("user.dir")}")
    }

    private fun mainSources(): List<File> =
        listOf("app-mobile/src/main/java", "core/src/main/java").flatMap { root ->
            File(repoRoot(), root).walkTopDown()
                .filter { it.isFile && it.extension in setOf("kt", "java") }
                // 备份目录不在本守卫范围：恢复日志的 tmp 是确定性名，
                // 崩溃恢复要按名找文件，与并发互踩是两回事，备份路另行处理
                .filter { "/data/backup/" !in it.path.replace('\\', '/') }
                .toList()
        }

    private fun sourceOf(relative: String): String = File(repoRoot(), relative).readText()

    @Test fun noFixedTmpFileNamesInMainSources() {
        // File(... ".tmp") 或 "$id.tmp" 式模板名 = 固定 tmp，并发互踩；
        // 唯一名（UUID / createTempFile / CacheFileIo.uniqueTmp）放行。
        // 多行拼 File(...) 的写法扫不到，靠下面四处站点的正向断言兜底。
        val fixedTmp = Regex("""File\(.*\.tmp|\$\{?\w+}?\.tmp""")
        val offenders = mutableListOf<String>()
        for (file in mainSources()) {
            file.readLines().forEachIndexed { index, line ->
                if (fixedTmp.containsMatchIn(line) &&
                    !line.contains("UUID") &&
                    !line.contains("createTempFile") &&
                    !line.contains("uniqueTmp")
                ) {
                    offenders += "${file.name}:${index + 1}: ${line.trim()}"
                }
            }
        }
        assertTrue("固定 tmp 名回潮: $offenders", offenders.isEmpty())
    }

    @Test fun knownSitesUseUniqueTmpAndAtomicMove() {
        val font = sourceOf(
            "app-mobile/src/main/java/com/github/tvbox/osc/mobile/ui/danmaku/DanmakuFontStore.kt",
        )
        assertTrue(font.contains("CacheFileIo.uniqueTmp"))
        assertTrue(font.contains("CacheFileIo.moveReplacing"))
        assertFalse("字体导入不许退回 renameTo", font.contains("renameTo("))

        val wallpaper = sourceOf(
            "app-mobile/src/main/java/com/github/tvbox/osc/mobile/ui/wallpaper/WallpaperStore.kt",
        )
        // 本地选图 + 网络下载两处都走唯一 tmp
        assertEquals(2, wallpaper.split("CacheFileIo.uniqueTmp").size - 1)
        assertEquals(2, wallpaper.split("CacheFileIo.moveReplacing").size - 1)
        assertFalse("壁纸落盘不许退回 renameTo", wallpaper.contains("renameTo("))
        assertFalse("壁纸落盘不许 copyTo 截断目标兜底", wallpaper.contains(".copyTo("))

        val apiConfig = sourceOf(
            "core/src/main/java/com/github/tvbox/osc/api/ApiConfig.java",
        )
        assertTrue(apiConfig.contains("UUID.randomUUID()"))
        assertTrue(apiConfig.contains("ATOMIC_MOVE"))
    }

    @Test fun uniqueTmpNamesNeverCollide() {
        val dir = Files.createTempDirectory("unique-tmp-guard").toFile()
        try {
            val names = (1..100).map { CacheFileIo.uniqueTmp(dir, "local_abc").name }
            assertEquals(100, names.toSet().size)
            assertTrue(names.all { it.startsWith("local_abc.") && it.endsWith(".tmp") })
            assertEquals(dir, CacheFileIo.uniqueTmp(dir, "x").parentFile)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun deleteOrphanTmpsKeepsFreshTmpAndOldRealFiles() {
        val dir = Files.createTempDirectory("unique-tmp-orphan").toFile()
        try {
            val now = System.currentTimeMillis()
            val oldTmp = File(dir, "a.1.tmp").apply {
                writeText("x"); setLastModified(now - CacheFileIo.ORPHAN_TMP_AGE_MS - 1)
            }
            val freshTmp = File(dir, "a.2.tmp").apply { writeText("x") }
            val oldReal = File(dir, "a.jpg").apply {
                writeText("x"); setLastModified(now - CacheFileIo.ORPHAN_TMP_AGE_MS - 1)
            }
            CacheFileIo.deleteOrphanTmps(dir, now)
            assertFalse("够旧的孤儿 tmp 应删", oldTmp.exists())
            assertTrue("新鲜 tmp 可能在途，不能删", freshTmp.exists())
            assertTrue("正式文件不走 tmp 清理", oldReal.exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
