package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.bean.Movie
import com.google.gson.JsonParser

/** 首页推荐专用的分类 id */
const val RECOMMEND_TYPE_ID = "recommend"

/** 加载阶段 */
enum class LoadPhase { Loading, Ready, Empty, Error, NeedApi }

/** 分类页签 */
data class CategoryItem(val id: String, val name: String)

/** 筛选项，value 是下发给接口的值，name 是显示名 */
data class FilterOption(val name: String, val value: String)

/** 筛选组，一组只选一个值 */
data class FilterGroup(val key: String, val name: String, val options: List<FilterOption>)

/** 站源在接口配置里声明的展示风格：type 是 rect/oval/list，ratio 是宽高比 */
data class VodStyle(val type: String, val ratio: Float)

/** TV GridFragment 将 folder 和 cover 都作为分类入口；action 优先于 tag 分发。 */
data class VodItem(
    val id: String,
    val name: String,
    val pic: String,
    val note: String,
    val year: Int,
    val type: String,
    val area: String,
    val sourceKey: String,
    val tag: String,
    /** 源返回的非数值年份文本，例如红果的“爆剧”“新剧”。 */
    val yearText: String = "",
    val action: String? = null,
    /** 条目自带的展示风格（站源会逐条给） */
    val style: VodStyle? = null,
) {
    val isFolder: Boolean get() = tag == "folder"
    val isCategoryEntry: Boolean get() = tag == "folder" || tag == "cover"
}

/**
 * Movie.Video → VodItem 的唯一映射：首页/搜索/文件夹/关联分类共用，
 * yearText（非数值年份）与条目 style 在每个入口都不丢。
 * fallbackSource 是条目没带 sourceKey 时的兜底站源。
 */
internal fun Movie.Video.toVodItem(fallbackSource: String): VodItem = VodItem(
    id = id.orEmpty(),
    name = name.orEmpty(),
    pic = pic.orEmpty(),
    note = note.orEmpty(),
    year = year,
    type = type.orEmpty(),
    area = area.orEmpty(),
    sourceKey = sourceKey.orEmpty().ifEmpty { fallbackSource },
    tag = tag.orEmpty(),
    yearText = yearText.orEmpty(),
    action = action,
    style = parseSourceStyle(style),
)

/** 站源声明可能是 {"type":"rect","ratio":1.33} 也可能直接是 "list"。圆形默认正方形。 */
internal fun parseSourceStyle(raw: String?): VodStyle? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (!text.startsWith("{")) {
        val type = if (text.equals("circle", true)) "oval" else text.lowercase()
        return VodStyle(type, if (type == "oval") 1f else 0f)
    }
    return runCatching {
        val obj = JsonParser.parseString(text).asJsonObject
        var type = obj.get("type")?.asString?.lowercase().orEmpty()
        val circle = obj.get("circle")?.asInt == 1
        val land = obj.get("land")?.asInt == 1
        if (type.equals("circle", true)) type = "oval"
        if (type.isEmpty() && circle) type = "oval"
        if (type.isEmpty()) type = "rect"
        val ratio = obj.get("ratio")?.asFloat?.takeIf { it > 0f }
            ?: when {
                type == "oval" -> 1f
                land -> 1.33f
                else -> 0f
            }
        VodStyle(type, ratio)
    }.getOrNull()
}

/** 分页合并：空 id 不参与跨页去重（首页/文件夹/关联分类共用一份） */
internal fun mergeVodItems(previous: List<VodItem>, incoming: List<VodItem>): List<VodItem> {
    val merged = ArrayList<VodItem>(previous.size + incoming.size)
    val seen = HashSet<String>(previous.size + incoming.size)
    for (item in previous) if (item.id.isEmpty() || seen.add(item.id)) merged.add(item)
    for (item in incoming) if (item.id.isEmpty() || seen.add(item.id)) merged.add(item)
    return merged
}

/** 站源 */
data class SiteItem(val key: String, val name: String, val searchable: Boolean)

/** 首页状态，界面只读这一份 */
data class HomeUiState(
    val phase: LoadPhase = LoadPhase.Loading,
    val message: String = "",
    val sourceKey: String = "",
    val sourceName: String = "",
    val apiLogo: String = "",
    val sites: List<SiteItem> = emptyList(),
    /** 当前接口为本地自定义站源时为 true，首页站源弹窗允许排序、置顶与删除 */
    val canManageSites: Boolean = false,
    val classes: List<CategoryItem> = emptyList(),
    val selectedTypeId: String = "",
    val canGoBack: Boolean = false,
    val filters: List<FilterGroup> = emptyList(),
    val selectedFilters: Map<String, String> = emptyMap(),
    val showFilters: Boolean = true,
    val displayStyle: ListDisplayStyle = ListDisplayStyle.Grid,
    /** 用户手动切过样式：此时不再让站源声明的 style 压过去 */
    val manualStyle: Boolean = false,
    val sourceStyle: VodStyle? = null,
    val items: List<VodItem> = emptyList(),
    /** 首页接口自带的推荐（homeVideoContent），精选标签用 */
    val recommend: List<VodItem> = emptyList(),
    val listPhase: LoadPhase = LoadPhase.Loading,
    val listMessage: String = "",
    /** 下拉刷新的指示器开关，由列表请求自己收尾 */
    val refreshing: Boolean = false,
    /** 切分类/筛选时旧内容还留在屏幕上后台加载：顶部小指示+网格变淡，新数据到整体替换 */
    val listSwitching: Boolean = false,
    val page: Int = 1,
    val pageCount: Int = 1,
    val loadingMore: Boolean = false,
    /**
     * 屏幕上是冷启动铺的上次首页，接口还在后台初始化。
     * 这时不弹阻塞的加载框，点条目会等接口就绪后再打开。
     */
    val fromSnapshot: Boolean = false,
) {
    val hasMore: Boolean get() = page < pageCount
    /** 实际排版：源强制 list 且用户未手动选时为 List，图标/弹窗/列表共用 */
    val effectiveStyle: ListDisplayStyle get() {
        val forced = sourceStyle.takeIf { !manualStyle } ?: return displayStyle
        return if (forced.type.equals("list", true)) ListDisplayStyle.List else ListDisplayStyle.Grid
    }
}
