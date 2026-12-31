package com.github.tvbox.osc.mobile.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.tvbox.osc.bean.Movie
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 一层文件夹：站源 + 分类 id，走源自己的 categoryContent */
data class FolderLevel(
    val sourceKey: String,
    val categoryId: String,
    val title: String,
)

data class FolderBrowseState(
    val title: String = "",
    val items: List<VodItem> = emptyList(),
    val page: Int = 1,
    val pageCount: Int = 1,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val message: String = "",
)

/**
 * 搜索/列表里的文件夹浏览：按条目自己的站源拉分类，返回上一层直接还原列表，
 * 不回源头重拉。
 */
class FolderBrowseViewModel : ViewModel() {

    private val gateway = SourceGateway()

    private val _state = MutableStateFlow(FolderBrowseState())
    val state: StateFlow<FolderBrowseState> = _state.asStateFlow()

    private data class Level(
        val level: FolderLevel,
        val items: List<VodItem>,
        val page: Int,
        val pageCount: Int,
    )

    private val levels = ArrayDeque<Level>()
    private var requestId = 0

    /** 从第一层打开 */
    fun open(level: FolderLevel) {
        // 同步作废旧请求并捕获参数：launch 排队期间再 open 别的层，旧协程
        // 启动时先校验代次、直接跳过，不拿可变 levels 读到新层参数重复发。
        val currentRequestId = ++requestId
        if (level.sourceKey.isEmpty() || level.categoryId.isEmpty()) {
            levels.clear()
            _state.value = FolderBrowseState()
            return
        }
        levels.clear()
        levels.addLast(Level(level, emptyList(), 1, 1))
        _state.value = FolderBrowseState(title = level.title, loading = true)
        viewModelScope.launch { loadPage(1, refresh = true, currentRequestId, level) }
    }

    /** 点文件夹条目：整层压栈后往下钻一层 */
    fun openFolder(item: VodItem) {
        val current = levels.lastOrNull() ?: return
        if (item.id.isEmpty()) return
        val level = FolderLevel(
            sourceKey = item.sourceKey.ifEmpty { current.level.sourceKey },
            categoryId = item.id,
            title = item.name,
        )
        levels.addLast(Level(level, emptyList(), 1, 1))
        val currentRequestId = ++requestId
        _state.update {
            it.copy(
                title = level.title,
                items = emptyList(),
                page = 1,
                pageCount = 1,
                loading = true,
                loadingMore = false,
                message = "",
            )
        }
        viewModelScope.launch { loadPage(1, refresh = true, currentRequestId, level) }
    }

    /** 返回上一层；没有上一层时关掉页面，由调用方处理 */
    fun back(): Boolean {
        ++requestId
        if (levels.size <= 1) {
            close()
            return false
        }
        levels.removeLast()
        val previous = levels.last()
        _state.update {
            it.copy(
                title = previous.level.title,
                items = previous.items,
                page = previous.page,
                pageCount = previous.pageCount,
                loading = false,
                loadingMore = false,
                message = if (previous.items.isEmpty()) "这个分类还没有内容" else "",
            )
        }
        return true
    }

    fun close() {
        ++requestId
        levels.clear()
        _state.value = FolderBrowseState()
    }

    fun retry() {
        val level = levels.lastOrNull()?.level ?: return
        val snapshot = _state.value
        if (!folderRetryAllowed(snapshot.loading, snapshot.message, snapshot.items.size)) return
        val currentRequestId = ++requestId
        _state.update { it.copy(loading = true, loadingMore = false, message = "", items = emptyList()) }
        viewModelScope.launch { loadPage(1, refresh = true, currentRequestId, level) }
    }

    fun loadMore() {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.loadingMore) return
        if (snapshot.page >= snapshot.pageCount) return
        val level = levels.lastOrNull()?.level ?: return
        val currentRequestId = ++requestId
        _state.update { it.copy(loadingMore = true) }
        viewModelScope.launch { loadPage(snapshot.page + 1, refresh = false, currentRequestId, level) }
    }

    /** 刷新失败时把当前层缓存的条目一并清掉，返回上一层/retry 不再看到旧条目 */
    private fun clearCurrentLevelItems(level: FolderLevel) {
        val slot = levels.lastOrNull()?.takeIf { it.level == level } ?: return
        levels.removeLast()
        levels.addLast(slot.copy(items = emptyList(), page = 1, pageCount = 1))
    }

    private suspend fun loadPage(page: Int, refresh: Boolean, currentRequestId: Int, level: FolderLevel) {
        // 发请求前校验：排队期间已被 open/back/close 作废的旧请求不真发
        if (currentRequestId != requestId) return
        // 每次请求一份 future，回包不会被别的层抢走；网关/映射抛异常
        // 转失败态（与回 null 同口径），不闪退、不吞取消。
        val xml = try {
            gateway.list(level.sourceKey, level.categoryId, page, emptyMap())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("FolderVM", "folder list failed", e)
            null
        }
        if (currentRequestId != requestId) return

        val movie: Movie? = xml?.movie
        if (movie == null) {
            if (refresh) clearCurrentLevelItems(level)
            _state.update {
                // 刷新失败清条目：旧条目留着会冒充这一层，且 retry 守卫看条目时失效
                if (refresh) it.copy(loading = false, loadingMore = false, items = emptyList(), page = 1, pageCount = 1, message = "分类内容加载失败")
                // 补页失败按到底处理，已经出来的条目留着
                else it.copy(loadingMore = false, pageCount = it.page)
            }
            return
        }

        val items = try {
            movie.videoList.orEmpty().map { it.toVodItem(level.sourceKey) }
        } catch (e: Exception) {
            android.util.Log.w("FolderVM", "folder mapping failed", e)
            if (refresh) clearCurrentLevelItems(level)
            _state.update {
                if (refresh) it.copy(loading = false, loadingMore = false, items = emptyList(), page = 1, pageCount = 1, message = "分类内容加载失败")
                else it.copy(loadingMore = false, pageCount = it.page)
            }
            return
        }
        val loadedPage = loadedPageOf(if (movie.page > 0) movie.page else 0, page)
        val slot = levels.lastOrNull()?.takeIf { it.level == level } ?: return
        val merged = if (refresh) items else mergeVodItems(slot.items, items)
        val pageCount = when {
            items.isEmpty() -> loadedPage
            // 这一页没带新条目（源忽略 pg）也算到底
            !refresh && merged.size == slot.items.size -> loadedPage
            else -> pageCountOf(movie.pagecount, loadedPage, false)
        }
        levels.removeLast()
        levels.addLast(
            slot.copy(
                items = merged,
                page = loadedPage,
                pageCount = pageCount,
            )
        )
        _state.update {
            it.copy(
                items = merged,
                page = loadedPage,
                pageCount = pageCount,
                loading = false,
                loadingMore = false,
                message = if (merged.isEmpty()) "这个分类还没有内容" else "",
            )
        }
    }
}

/**
 * 文件夹 retry 守卫（纯逻辑）：不在加载中、且（有失败/空提示或本就没条目）
 * 才许重试。失败保留旧条目时只看条目会把 retry 挡死，所以认 message。
 */
internal fun folderRetryAllowed(loading: Boolean, message: String, itemCount: Int): Boolean =
    !loading && (message.isNotEmpty() || itemCount == 0)
