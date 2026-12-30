package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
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
    @Test
    @Test
}
