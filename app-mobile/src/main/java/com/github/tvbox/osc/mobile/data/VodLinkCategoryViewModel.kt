package com.github.tvbox.osc.mobile.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.tvbox.osc.mobile.ui.detail.VodLinkSpan
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 简介超链接的分类列表：走源自己的分类接口，带 extend 筛选 */
data class VodLinkCategoryState(
    val title: String = "",
    val items: List<VodItem> = emptyList(),
    val page: Int = 1,
    val pageCount: Int = 1,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loaded: Boolean = false,
    val message: String = "",
)

class VodLinkCategoryViewModel : ViewModel() {

    private val _state = MutableStateFlow(VodLinkCategoryState())
    val state: StateFlow<VodLinkCategoryState> = _state.asStateFlow()

    private var sourceKey = ""
    private var categoryId = ""
    private var filters: Map<String, String> = emptyMap()
    private val gateway = SourceGateway()
    private var requestId = 0

    /** 同一个链接重复点直接复用（已加载或正在加载），换了链接才重拉 */
    fun open(key: String, span: VodLinkSpan) {
        val nextId = span.categoryId.ifEmpty { span.text }
        val sameLink = key == sourceKey && nextId == categoryId && span.filters == filters
        if (vodLinkReuseAllowed(sameLink, _state.value.loaded, _state.value.loading)) return
        // 同步作废旧请求并捕获参数：launch 排队期间再 open/close，旧协程
        // 启动时先校验代次直接跳过，不读可变字段发错链接的请求。
        val currentRequestId = ++requestId
        sourceKey = key
        categoryId = nextId
        filters = span.filters
        _state.value = VodLinkCategoryState(title = span.categoryName.ifEmpty { span.text }, loading = true)
        viewModelScope.launch { loadPage(1, refresh = true, currentRequestId, key, nextId, span.filters) }
    }

    /**
     * 关闭通知（MobileRoot 关闭分类层时调用）：作废在飞请求、清掉链接身份，
     * 下次点同一链接重新拉，不复用关闭前的旧结果/迟到回包。
     * 点进详情时列表留底不算关闭，不调用这里。state 不清：关闭滑出动画
     * 期间还要渲染最后一帧，清了会先变空再滑出；身份已清，retry/loadMore
     * 都被空 categoryId 挡住，不会拿旧 state 再发请求。
     */
    fun close() {
        ++requestId
        sourceKey = ""
        categoryId = ""
        filters = emptyMap()
    }

    fun retry() {
        if (categoryId.isEmpty() || _state.value.loading) return
        val currentRequestId = ++requestId
        val key = sourceKey
        val id = categoryId
        val capturedFilters = filters
        _state.update { it.copy(loading = true, loadingMore = false, message = "") }
        viewModelScope.launch { loadPage(1, refresh = true, currentRequestId, key, id, capturedFilters) }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.loadingMore) return
        if (snapshot.page >= snapshot.pageCount) return
        if (categoryId.isEmpty()) return
        val currentRequestId = ++requestId
        val key = sourceKey
        val id = categoryId
        val capturedFilters = filters
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch { loadPage(snapshot.page + 1, refresh = false, currentRequestId, key, id, capturedFilters) }
    }

    private suspend fun loadPage(
        page: Int,
        refresh: Boolean,
        currentRequestId: Int,
        sourceKey: String,
        categoryId: String,
        filters: Map<String, String>,
    ) {
        // 发请求前校验：排队期间已被 open/close 作废的旧请求不真发
        if (currentRequestId != requestId) return
        val xml = try {
            gateway.list(sourceKey, categoryId, page, filters)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("VodLinkVM", "link category failed", e)
            null
        }
        if (currentRequestId != requestId) return
        val movie = xml?.movie
        if (movie == null) {
            _state.update {
                if (refresh) it.copy(loading = false, loaded = true, message = "分类内容加载失败", items = emptyList())
                // 补页失败按到底处理，已经出来的条目留着
                else it.copy(loadingMore = false, pageCount = it.page)
            }
            return
        }
        val items = try {
            movie.videoList.orEmpty().map { it.toVodItem(sourceKey) }
        } catch (e: Exception) {
            android.util.Log.w("VodLinkVM", "link mapping failed", e)
            _state.update {
                if (refresh) it.copy(loading = false, loaded = true, message = "分类内容加载失败", items = emptyList())
                else it.copy(loadingMore = false, pageCount = it.page)
            }
            return
        }
        val loadedPage = loadedPageOf(if (movie.page > 0) movie.page else 0, page)
        _state.update {
            val merged = if (refresh) items else mergeVodItems(it.items, items)
            val pageCount = when {
                items.isEmpty() -> loadedPage
                // 这一页没带新条目（源忽略 pg）也算到底
                !refresh && merged.size == it.items.size -> loadedPage
                else -> pageCountOf(movie.pagecount, loadedPage, false)
            }
            it.copy(
                items = merged,
                page = loadedPage,
                pageCount = pageCount,
                loading = false,
                loadingMore = false,
                loaded = true,
                message = if (merged.isEmpty()) "这个分类还没有内容" else "",
            )
        }
    }

}

/**
 * 简介链接复用守卫（纯逻辑）：同一链接（站源+分类+筛选都同）且已加载完
 * 或正在加载才复用；关闭后身份已清，sameLink 不成立、重新拉。
 */
internal fun vodLinkReuseAllowed(sameLink: Boolean, loaded: Boolean, loading: Boolean): Boolean =
    sameLink && (loaded || loading)
