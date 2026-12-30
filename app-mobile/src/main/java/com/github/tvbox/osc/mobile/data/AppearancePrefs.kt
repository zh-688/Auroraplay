package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.util.Prefs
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
 * 首页顶栏与设置页同读一份，改完立即生效。整 Prefs 备份自动带上。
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
        Prefs.put(PrefsKeys.HOME_TOP_BAR_HIDDEN, next.joinToString(",") { it.key })
    }

    /** 与相邻项交换位置；[delta] -1 上移、+1 下移，越界不动。 */
    fun move(action: HomeTopAction, delta: Int) {
        val current = _order.value.toMutableList()
        val index = current.indexOf(action)
        val target = index + delta
        if (index < 0 || target !in current.indices) return
        current[index] = current[target].also { current[target] = current[index] }
        _order.value = current
        Prefs.put(PrefsKeys.HOME_TOP_BAR_ORDER, current.joinToString(",") { it.key })
    }

    fun reset() {
        _order.value = HomeTopAction.entries.toList()
        _hidden.value = emptySet()
        Prefs.put(PrefsKeys.HOME_TOP_BAR_ORDER, _order.value.joinToString(",") { it.key })
        Prefs.put(PrefsKeys.HOME_TOP_BAR_HIDDEN, "")
    }

    fun summary(): String {
        val shown = visible(_order.value, _hidden.value)
        return if (shown.isEmpty()) "全部隐藏" else shown.joinToString(" · ") { it.label }
    }

    private fun loadOrder(): List<HomeTopAction> {
        val saved = Prefs.get<String>(PrefsKeys.HOME_TOP_BAR_ORDER, "")
            .orEmpty()
            .split(",")
            .mapNotNull { HomeTopAction.fromKey(it.trim()) }
            .distinct()
        // 存档缺项（新按钮加入后）补到末尾，不丢也不重复
        return saved + HomeTopAction.entries.filter { it !in saved }
    }

    private fun loadHidden(): Set<HomeTopAction> =
        Prefs.get<String>(PrefsKeys.HOME_TOP_BAR_HIDDEN, "")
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
        (Prefs.get<Float>(PrefsKeys.DIALOG_GLASS_ALPHA, DEFAULT_ALPHA) ?: DEFAULT_ALPHA)
            .coerceIn(0f, 1f),
    )
    val alpha: StateFlow<Float> = _alpha

    fun set(value: Float) {
        val next = value.coerceIn(0f, 1f)
        if (next == _alpha.value) return
        _alpha.value = next
        Prefs.put(PrefsKeys.DIALOG_GLASS_ALPHA, next)
    }

    fun reset() = set(DEFAULT_ALPHA)
}

/**
 * 界面透明度倍率（主题与外观 → 界面透明度里配，滑轨 0–200%，默认 100% = 原数值）：
 * - [cardScale] 玻璃卡片：wallpaperGlassBrush 的白玻璃渐变强度（分类胶囊、详情
 *   元信息、卡片玻璃面等共用一处），壁纸开启时生效；
 * - [navScale] 底部导航：默认底栏/侧栏玻璃 tint 强度；自定义导航在导航设置
 *   玻璃参数算出的 tint 之上再乘这个倍率（NavGlassSurface），两套都生效；
 * - [buttonScale] 历史/收藏页按钮：管理/清空全部/完成/筛选胶囊/搜索/全选/
 *   删除/底部操作条等按钮面单独一条，不并入弹窗明暗与玻璃卡片倍率。
 * 弹窗/底部弹层/菜单的明暗度是 [DialogGlassPrefs]，四项同页。
 */
object UiAlphaPrefs {
    const val DEFAULT_SCALE = 1f

    private val _cardScale = MutableStateFlow(load(PrefsKeys.UI_CARD_ALPHA))
    val cardScale: StateFlow<Float> = _cardScale

    private val _navScale = MutableStateFlow(load(PrefsKeys.UI_NAV_ALPHA))
    val navScale: StateFlow<Float> = _navScale

    private val _buttonScale = MutableStateFlow(load(PrefsKeys.UI_BUTTON_ALPHA))
    val buttonScale: StateFlow<Float> = _buttonScale

    fun setCardScale(value: Float) {
        val next = value.coerceIn(0f, 2f)
        if (next == _cardScale.value) return
        _cardScale.value = next
        Prefs.put(PrefsKeys.UI_CARD_ALPHA, next)
    }

    fun setNavScale(value: Float) {
        val next = value.coerceIn(0f, 2f)
        if (next == _navScale.value) return
        _navScale.value = next
        Prefs.put(PrefsKeys.UI_NAV_ALPHA, next)
    }

    fun setButtonScale(value: Float) {
        val next = value.coerceIn(0f, 2f)
        if (next == _buttonScale.value) return
        _buttonScale.value = next
        Prefs.put(PrefsKeys.UI_BUTTON_ALPHA, next)
    }

    fun reset() {
        setCardScale(DEFAULT_SCALE)
        setNavScale(DEFAULT_SCALE)
        setButtonScale(DEFAULT_SCALE)
    }

    private fun load(key: String): Float =
        (Prefs.get<Float>(key, DEFAULT_SCALE) ?: DEFAULT_SCALE).coerceIn(0f, 2f)
}
