package com.undcover.freedom.pyramid

import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.concurrent.thread
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * self.local 并发合同：同 siteKey 多实例（每 spider 一份）交错/并发
 * 写不同键互不抹除，get 跨实例可见，落盘无 tmp 残留。
 */
class PythonLocalTest {

    private lateinit var baseDir: File

    @Before fun setUp() {
        baseDir = Files.createTempDirectory("python-local-test").toFile()
    }

    @After fun tearDown() {
        baseDir.walkBottomUp().forEach { it.delete() }
    }

    private fun local(siteKey: String = "site1") = PythonLocal(siteKey, baseDir.absolutePath)

    @Test fun interleavedInstancesMergeInsteadOfClobbering() {
        val a = local()
        val b = local()
        a.set("token", "\"t1\"")
        // b 构造时还没有 token：旧实现整表覆盖会把 token 抹掉。
        b.set("cookie", "\"c1\"")
        assertEquals("\"t1\"", a.get("token"))
        assertEquals("\"c1\"", a.get("cookie"))
        assertEquals("\"t1\"", b.get("token"))
        // delete 同样只动自己的键。
        a.delete("token")
        assertNull(b.get("token"))
        assertEquals("\"c1\"", b.get("cookie"))
        // 新实例读到落盘结果；别的 siteKey 隔离。
        assertEquals("\"c1\"", local().get("cookie"))
        assertNull(local("site2").get("cookie"))
    }

    @Test fun concurrentInstancesKeepEveryKeyAndLeaveNoTmp() {
        val errors = ConcurrentLinkedQueue<Throwable>()
        val threads = (0 until 32).map { i ->
            thread {
                try {
                    local().set("k$i", i.toString())
                } catch (e: Throwable) {
                    errors.add(e)
                }
            }
        }
        threads.forEach { it.join(10000) }
        assertTrue(errors.toString(), errors.isEmpty())
        val reader = local()
        for (i in 0 until 32) assertEquals(i.toString(), reader.get("k$i"))
        val files = File(baseDir, "host-local").listFiles().orEmpty()
        assertEquals(files.map { it.name }.toString(), 1, files.size)
        assertTrue(files[0].name.endsWith(".json"))
    }

    @Test fun concurrentSameKeyEndsWithOneValidValue() {
        val threads = (0 until 16).map { i ->
            thread { local().set("token", "\"v$i\"") }
        }
        threads.forEach { it.join(10000) }
        val value = local().get("token")
        assertTrue(value, value in (0 until 16).map { "\"v$it\"" })
    }

    @Test fun corruptFileReadsEmptyAndNextSetRebuilds() {
        val a = local()
        a.set("token", "\"t1\"")
        val file = File(baseDir, "host-local").listFiles()!!.single()
        file.writeText("{broken")
        assertNull(a.get("token"))
        a.set("fresh", "true")
        assertEquals("true", local().get("fresh"))
    }

    @Test fun mergeAndParsePureHelpers() {
        val base = JSONObject("{\"token\":\"\\\"t\\\"\",\"cookie\":\"\\\"c\\\"\"}")
        val merged = PythonLocal.mergeSet(base, "cookie", "\"c2\"")
        assertEquals("\"t\"", merged.optString("token"))
        assertEquals("\"c2\"", merged.optString("cookie"))
        val deleted = PythonLocal.mergeDelete(merged, "token")
        assertTrue(!deleted.has("token"))
        assertEquals("\"c2\"", deleted.optString("cookie"))

        assertEquals(0, PythonLocal.parse(null).length())
        assertEquals(0, PythonLocal.parse("").length())
        assertEquals(0, PythonLocal.parse("{broken").length())
        assertEquals("v", PythonLocal.parse("{\"k\":\"v\"}").optString("k"))
    }

    @Test fun lockIsSharedPerFileOnly() {
        val dir = File(baseDir, "host-local")
        assertSame(
            PythonLocal.lockFor(File(dir, "a.json")),
            PythonLocal.lockFor(File(dir, "./a.json")),
        )
        assertNotSame(
            PythonLocal.lockFor(File(dir, "a.json")),
            PythonLocal.lockFor(File(dir, "b.json")),
        )
    }
}
