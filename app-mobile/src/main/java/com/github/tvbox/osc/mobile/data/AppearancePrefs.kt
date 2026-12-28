package com.github.tvbox.osc.mobile.data

import com.orhanobut.hawk.Hawk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 首页右上角可自定义的按钮：搜索 / 历史 / 收藏 / 自定义站源。 */
enum class HomeTopAction(val key: String, val label: String) {
    SEARCH("search", "搜索"),
    HISTORY("history", "播放历史"),
    FAVORITE("favorite", "我的收藏"),
    CUSTOM_SOURCE("custom_source", "自定义站源"),
    ;

    companion object {
        fun fromKey(key: String): HomeTopAction? = entries.firstOrNull { it.key == key }
    }
}

/**
 * 首页右上角按钮的顺序与显隐（主题与外观 → 首页右上角里配）。
 * 默认顺序即原三图标 + 自定义站源在最右，全部显示；改动走 StateFlow，
 * 首页顶栏与设置页同读一份，改完立即生效。整 Hawk 备份自动带上。
 */
object HomeTopBarPrefs {
    private val _order = MutableStateFlow(loadOrder())
    val order: StateFlow<List<HomeTopAction>> = _order

    private val _hidden = MutableStateFlow(loadHidden())
    val hidden: StateFlow<Set<HomeTopAction>> = _hidden

    /** 当前实际显示的按钮（按顺序、去掉隐藏的） */
    fun visible(order: List<HomeTopAction>, hidden: Set<HomeTopAction>): List<HomeTopAction> =
        order.filter { it !in hidden }

    fun setVisible(action: HomeTopAction, visible: Boolean) {
        val next = if (visible) _hidden.value - action else _hidden.value + action
        if (next == _hidden.value) return
        _hidden.value = next
        Hawk.put(HawkKeys.HOME_TOP_BAR_HIDDEN, next.joinToString(",") { it.key })
    }

    /** 与相邻项交换位置；[delta] -1 上移、+1 下移，越界不动。 */
    fun move(action: HomeTopAction, delta: Int) {
        val current = _order.value.toMutableList()
        val index = current.indexOf(action)
        val target = index + delta
        if (index < 0 || target !in current.indices) return
        current[index] = current[target].also { current[target] = current[index] }
        _order.value = current
        Hawk.put(HawkKeys.HOME_TOP_BAR_ORDER, current.joinToString(",") { it.key })
    }

    fun reset() {
        _order.value = HomeTopAction.entries.toList()
        _hidden.value = emptySet()
        Hawk.put(HawkKeys.HOME_TOP_BAR_ORDER, _order.value.joinToString(",") { it.key })
        Hawk.put(HawkKeys.HOME_TOP_BAR_HIDDEN, "")
    }

    fun summary(): String {
        val shown = visible(_order.value, _hidden.value)
        return if (shown.isEmpty()) "全部隐藏" else shown.joinToString(" · ") { it.label }
    }

    private fun loadOrder(): List<HomeTopAction> {
        val saved = Hawk.get<String>(HawkKeys.HOME_TOP_BAR_ORDER, "")
            .orEmpty()
            .split(",")
            .mapNotNull { HomeTopAction.fromKey(it.trim()) }
            .distinct()
        // 存档缺项（新按钮加入后）补到末尾，不丢也不重复
        return saved + HomeTopAction.entries.filter { it !in saved }
    }

    private fun loadHidden(): Set<HomeTopAction> =
        Hawk.get<String>(HawkKeys.HOME_TOP_BAR_HIDDEN, "")
            .orEmpty()
            .split(",")
            .mapNotNull { HomeTopAction.fromKey(it.trim()) }
            .toSet()
}

/**
 * 弹窗玻璃背景明暗度：壁纸下弹窗容器黑/白罩的不透明度（0–1），
 * 默认 0.82 即此前写死值。调低更透壁纸、调高更实；弹窗/底部弹层/菜单
 * 共用 appDialogGlass 一处生效。无壁纸时弹窗是主题实底，不受此值影响。
 */
object DialogGlassPrefs {
    const val DEFAULT_ALPHA = 0.82f

    private val _alpha = MutableStateFlow(
        (Hawk.get<Float>(HawkKeys.DIALOG_GLASS_ALPHA, DEFAULT_ALPHA) ?: DEFAULT_ALPHA)
            .coerceIn(0f, 1f),
    )
    val alpha: StateFlow<Float> = _alpha

    fun set(value: Float) {
        val next = value.coerceIn(0f, 1f)
        if (next == _alpha.value) return
        _alpha.value = next
        Hawk.put(HawkKeys.DIALOG_GLASS_ALPHA, next)
    }

    fun reset() = set(DEFAULT_ALPHA)
}
