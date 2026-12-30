package com.github.tvbox.osc.mobile.ui.navigation

import com.github.tvbox.osc.util.Prefs

/** 最近用过的自定义图标，方便反复套用同一张图 */
object NavIconHistory {
    private const val KEY = "navIconHistory"
    private const val LIMIT = 12

    fun load(): List<String> = Prefs.get<List<String>>(KEY).orEmpty()

    fun record(ref: String) {
        if (!NavigationIconImages.isImage(ref)) return
        val next = (listOf(ref) + load()).distinct().take(LIMIT)
        Prefs.put(KEY, next)
    }

    fun remove(ref: String) {
        Prefs.put(KEY, load().filterNot { it == ref })
    }
}
