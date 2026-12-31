package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.bean.Movie

/** 分类翻页上限，避免源用极大值占位 */
private const val MaxTrustedPageCount = 9_999

/** 单页条数上限，源常把 limit 报成 2147483647 */
internal const val MaxTrustedPageSize = 1_000

/** 总页数缺失时只预留下一页；空页收尾，源明确声明的末页照常生效。 */
internal fun pageCountOf(raw: Int, page: Int, pageEmpty: Boolean): Int {
    if (pageEmpty || page >= MaxTrustedPageCount) return page
    if (raw <= 0) return page + 1
    return raw.coerceIn(page, MaxTrustedPageCount)
}

/** 有的源不管请求第几页，回显的 page 永远是 1；页码以请求为准，取两者较大值 */
internal fun loadedPageOf(echoed: Int, requested: Int): Int = maxOf(echoed, requested)

/**
 * 补页合并进分类缓存：旧页（联网缓存或快照第一页）在前、新页在后，
 * 按 id 去重（空 id 不去重，与界面 mergeVodItems 同口径）。
 * 冷启动快照铺屏后直接补第 2 页时旧页只在快照层，调用方必须把
 * 快照旧页传进来，否则缓存只剩第 2 页、切回分类第一页丢失。
 */
internal fun mergeCategoryVideos(
    previous: List<Movie.Video>,
    incoming: List<Movie.Video>,
): List<Movie.Video> {
    val merged = ArrayList<Movie.Video>(previous.size + incoming.size)
    val seen = HashSet<String>(previous.size + incoming.size)
    for (video in previous) {
        val id = video.id.orEmpty()
        if (id.isEmpty() || seen.add(id)) merged.add(video)
    }
    for (video in incoming) {
        val id = video.id.orEmpty()
        if (id.isEmpty() || seen.add(id)) merged.add(video)
    }
    return merged
}
