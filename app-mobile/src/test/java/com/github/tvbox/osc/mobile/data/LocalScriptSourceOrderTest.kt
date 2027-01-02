package com.github.tvbox.osc.mobile.data

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalScriptSourceOrderTest {

    private fun record(id: String, key: String, name: String = key) = LocalScriptSourceStore.Record(
        id = id,
        name = name,
        key = key,
        path = "/storage/emulated/0/Shiguang/sources/$key.py",
        type = "py",
    )

    @Test
    fun reorderByKeys_reordersKnownAndPreservesUnknownTail() {
        val initial = listOf(
            record("1", "py_a"),
            record("2", "py_b"),
            record("3", "py_c"),
            record("4", "py_d"),
        )

        val result = LocalScriptSourceStore.reorderByKeys(initial, listOf("py_c", "py_missing", "py_a", "py_c"))

        assertEquals(listOf("py_c", "py_a", "py_b", "py_d"), result.map { it.key })
    }


    @Test
    fun reorderByKeys_duplicateKeysDoNotDropRecords() {
        val initial = listOf(record("1", "py_a"), record("2", "py_a"), record("3", "py_b"))

        val result = LocalScriptSourceStore.reorderByKeys(initial, listOf("py_b", "py_a"))

        assertEquals(listOf("3", "2", "1"), result.map { it.id })
    }

    @Test
    fun mergeSubsetOrder_onlyReordersSubsetSlots() {
        val pyA = record("1", "py_a")
        val jsB = record("2", "js_b").copy(path = "/storage/emulated/0/Shiguang/sources/js_b.js", type = "js")
        val pyC = record("3", "py_c")
        val remote = record("4", "remote_d").copy(path = "", type = "t4", apiUrl = "https://example.com/api")
        val initial = listOf(pyA, jsB, pyC, remote)

        val result = LocalScriptSourceStore.mergeSubsetOrder(initial, listOf(pyC, pyA))

        assertEquals(listOf("py_c", "js_b", "py_a", "remote_d"), result.map { it.key })
    }

    @Test
    fun categoryOf_classifiesPyJsRemote() {
        assertEquals(
            LocalScriptSourceStore.Category.PY,
            LocalScriptSourceStore.categoryOf(record("1", "py_a")),
        )
        assertEquals(
            LocalScriptSourceStore.Category.JS,
            LocalScriptSourceStore.categoryOf(
                record("2", "js_b").copy(path = "/storage/emulated/0/Shiguang/sources/js_b.js", type = "js"),
            ),
        )
        assertEquals(
            LocalScriptSourceStore.Category.REMOTE,
            LocalScriptSourceStore.categoryOf(
                record("3", "remote_c").copy(path = "", type = "t4", apiUrl = "https://example.com/api"),
            ),
        )
    }

    @Test
    fun catalogJson_hiddenWritesHideFlagOnlyForHidden() {
        val shown = record("1", "remote_a").copy(path = "", type = "t4", apiUrl = "https://example.com/a")
        val hidden = record("2", "remote_b").copy(
            path = "", type = "t4", apiUrl = "https://example.com/b", hidden = true,
        )

        val sites = JsonParser.parseString(LocalScriptSourceStore.catalogJson(listOf(shown, hidden)))
            .asJsonObject.getAsJsonArray("sites")

        assertFalse(sites[0].asJsonObject.has("hide"))
        assertTrue(sites[1].asJsonObject.get("hide").asInt == 1)
    }
}
