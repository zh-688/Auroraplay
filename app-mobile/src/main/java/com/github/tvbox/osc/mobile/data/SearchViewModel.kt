package com.github.tvbox.osc.mobile.data

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Settings
import com.github.tvbox.osc.util.PrefsConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher

/** 一个站源的搜索结果，先返回的先显示 */
data class SourceSearchEntry(
    val key: String,
    val name: String,
    val loading: Boolean = true,
    /** 相似度筛选后的展示结果 */
    val items: List<VodItem> = emptyList(),
    /** 站源返回的原始结果，改相似度时从这里重筛，不用重新搜索 */
    val rawItems: List<VodItem> = items,
    /** 已加载到的搜索页码（1 起） */
    val page: Int = 1,
    /** 源报的总页数；0 = 没报/回显被摘掉，靠探下一页判断有没有 */
    val pageCount: Int = 0,
    val loadingMore: Boolean = false,
    /** 首轮请求失败/超时（区别于真无结果：界面文案与重试入口据此分开） */
    val failed: Boolean = false,
) {
    val hasResults: Boolean get() = items.isNotEmpty()
    /** 还能翻：原始结果非空（筛空了也要能继续翻找），且总页数未知（探页）或还没到最后一页 */
    val hasMore: Boolean get() = rawItems.isNotEmpty() && (pageCount == 0 || page < pageCount)
}

/** 搜索页状态：未搜索时展示搜索历史，搜索后按站源分栏 */
data class SearchUiState(
    val input: String = "",
    val keyword: String = "",
    val searching: Boolean = false,
    /** 左栏站源页签：第一位是「全部」聚合 */
    val tabs: List<Pair<String, String>> = emptyList(),
    val selectedTab: Int = 0,
    val results: Map<String, SourceSearchEntry> = emptyMap(),
    val aggregated: List<VodItem> = emptyList(),
    /** 搜索历史，使用 Prefs SEARCH_HISTORY，由 HistoryHelper 维护 */
    val history: List<String> = emptyList(),
    /** 0 网格 / 1 列表 */
    val resultViewMode: Int = Settings.SEARCH_VIEW_MODE.get(),
    /** 指定搜索源：被屏蔽的源 key（Prefs），以及只搜默认源开关 */
    val blockedSources: Set<String> = emptySet(),
    val onlyDefaultSource: Boolean = false,
    /** 相似度二次筛选阈值 %，0=不限，100=精确 */
    val similarity: Int = Settings.SEARCH_SIMILARITY.get(),
    /** 本轮没有可搜的源（全被屏蔽/只搜默认源但默认源不可搜/无可搜索源） */
    val noUsableSources: Boolean = false,
) {
    val hasKeyword: Boolean get() = keyword.isNotEmpty()

    fun entryOf(key: String): SourceSearchEntry? = results[key]
}

/**
 * 搜索页：多站源并发搜索走站源前台网关（见 SourceGateway）。
 * 并发调度为 6 个起步、3 秒让位、15 秒单源超时；
 * 离开搜索页暂停、回来续跑，迟到的回包按 token 丢弃。
 */
class SearchViewModel : ViewModel() {

    private val gateway = SourceGateway()

    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    private val resultOrder = HashMap<String, Int>()
    private val orderCounter = AtomicInteger(0)

    private var searchExecutor: ThreadPoolExecutor? = null
    private var searchDispatcher: ExecutorCoroutineDispatcher? = null
    private var searchScheduler: ScheduledExecutorService? = null

    private val pendingKeys = Collections.synchronizedSet(HashSet<String>())
    private val waitingTasks = Collections.synchronizedList(ArrayList<SearchTask>())
    private val startedKeys = Collections.synchronizedSet(HashSet<String>())
    private val releasedKeys = Collections.synchronizedSet(HashSet<String>())
    private val runningJobs = Collections.synchronizedMap(HashMap<String, kotlinx.coroutines.Job>())
    /** 正在跑的源，线程池上限即并发上限 */
    private val startedTasks = Collections.synchronizedSet(HashSet<SearchTask>())
    private val searchTokenSeq = AtomicInteger(0)

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    @Volatile
    private var currentToken = ""

    @Volatile
    private var searchPaused = false

    init {
        _state.update {
            it.copy(
                history = searchHistory(),
                blockedSources = blockedSources(),
                onlyDefaultSource = Settings.SEARCH_ONLY_DEFAULT.get(),
            )
        }
    }

    // ---- 输入 ----

    fun onInput(text: String) {
        _state.update { it.copy(input = text) }
    }

    fun clearInput() {
        // 清空即停机清账：不停 runtime 的话，离开再回来 resumeSearch 会把旧词搜活
        searchTokenSeq.incrementAndGet()
        currentToken = ""
        searchPaused = false
        stopSearchRuntime()
        cancelNetwork()
        synchronized(waitingTasks) { waitingTasks.clear() }
        pendingKeys.clear()
        startedKeys.clear()
        releasedKeys.clear()
        startedTasks.clear()
        loadingMoreKeys.clear()
        pausedLoadMoreKeys.clear()
        _state.update {
            it.copy(
                input = "", keyword = "", searching = false,
                tabs = emptyList(), selectedTab = 0, results = emptyMap(), aggregated = emptyList(),
                noUsableSources = false,
            )
        }
    }

    // ---- 搜索 ----

    /** 一轮搜索里的单个站源任务 */
    private class SearchTask(
        val sourceKey: String,
        val sourceName: String,
        val word: String,
        val token: String,
    )

    fun search(keywordRaw: String? = null, restrictSourceKey: String? = null) {
        val word = (keywordRaw ?: _state.value.input).trim()
        if (word.isEmpty()) return
        // 同词去重：同一词正在搜（且没暂停）时重复触发直接忽略，
        // 不把整轮源请求推倒重来（连点搜索/回车+按钮双触发常见）
        val current = _state.value
        if (!searchPaused && current.searching && current.keyword == word && restrictSourceKey == null) return
        HistoryHelper.setSearchHistory(word)
        loadMoreAllCursor = 0
        resultOrder.clear()
        orderCounter.set(0)
        _state.update {
            it.copy(
                input = word, keyword = word, searching = true,
                tabs = listOf(ALL_SOURCE to "全部"), selectedTab = 0,
                results = emptyMap(), aggregated = emptyList(),
                history = searchHistory(), noUsableSources = false,
            )
        }
        beginSearch(word, restrictSourceKey)
    }

    /** 起一轮新搜索：通过 shutdownNow + cancel 停止上一轮后重新排队 */
    private fun beginSearch(word: String, restrictSourceKey: String?) {
        stopSearchRuntime()
        cancelNetwork()
        synchronized(waitingTasks) { waitingTasks.clear() }
        pendingKeys.clear()
        startedKeys.clear()
        releasedKeys.clear()
        runningJobs.clear()
        startedTasks.clear()
        pausedLoadMoreKeys.clear()
        searchPaused = false

        val beans = gateway.visibleSources()
            .filter { it.isSearchable() }
        val current = _state.value
        val toSearch = if (restrictSourceKey != null) {
            // 指定站源：只在该源里搜
            beans.filter { it.key == restrictSourceKey }
        } else if (current.onlyDefaultSource) {
            val home = gateway.homeSourceBean()
            beans.filter { it.key == home.key }
        } else {
            val homeKey = gateway.homeSourceBean().key
            val enabled = beans.filter { it.key !in current.blockedSources }
            // 首页选中的源优先
            enabled.sortedByDescending { bean -> bean.key == homeKey }
        }
        if (toSearch.isEmpty()) {
            _state.update { it.copy(searching = false, noUsableSources = true) }
            return
        }
        _state.update {
            it.copy(results = toSearch.associate { bean -> bean.key to SourceSearchEntry(bean.key, bean.name) })
        }
        val token = nextToken()
        val tasks = toSearch.map { SearchTask(it.key, it.name, word, token) }
        pendingKeys.addAll(tasks.map { it.sourceKey })
        synchronized(waitingTasks) { waitingTasks.addAll(tasks) }
        ensureSearchRuntime()
        startBatch(token)
    }

    /**
     * 指定站源快搜：只搜指定源，不走搜索页状态，结果交给调用方。
     */
    /** 快搜在飞去重：同源同词并发只发一份，后来者等同一结果 */
    private val quickSearchInFlight = HashMap<String, kotlinx.coroutines.Deferred<List<VodItem>>>()

    suspend fun quickSearch(word: String, sourceKey: String): List<VodItem> {
        if (word.isBlank() || sourceKey.isBlank()) return emptyList()
        val dedupeKey = "$sourceKey\u0000$word"
        val deferred = synchronized(quickSearchInFlight) {
            quickSearchInFlight[dedupeKey] ?: viewModelScope.async {
                try {
                    quickSearchOnce(word, sourceKey)
                } finally {
                    synchronized(quickSearchInFlight) { quickSearchInFlight.remove(dedupeKey) }
                }
            }.also { quickSearchInFlight[dedupeKey] = it }
        }
        return deferred.await()
    }

    private suspend fun quickSearchOnce(word: String, sourceKey: String): List<VodItem> {
        return try {
            val xml = gateway.search(
                sourceKey, word, "q${System.currentTimeMillis()}", urgent = true,
            )
            xml?.movie?.videoList.orEmpty()
                .filter { !it.id.isNullOrBlank() }
                .distinctBy { it.id }
                .map { video -> video.toVodItem(sourceKey).copy(sourceKey = sourceKey) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** 离开搜索页时暂停：首轮没搜完的源记 pending，翻页中被掐断的记 pausedLoadMoreKeys */
    fun pauseSearch() {
        if (searchPaused) return
        val running = pendingKeys.isNotEmpty()
        val loadingMore = synchronized(loadingMoreKeys) { loadingMoreKeys.toList() }
        stopSearchRuntime()
        cancelNetwork()
        if (!running && loadingMore.isEmpty()) return
        searchPaused = true
        pausedLoadMoreKeys.addAll(loadingMore)
        if (running) {
            currentToken = ""
            _state.update { it.copy(searching = false) }
        }
    }

    /** 回到搜索页继续跑没搜完的源，并补跑暂停时被掐断的翻页 */
    fun resumeSearch() {
        if (!searchPaused) return
        searchPaused = false
        val keys = synchronized(pendingKeys) { pendingKeys.toList() }
        if (keys.isEmpty()) {
            _state.update { it.copy(searching = false) }
            resumePausedLoadMore()
            return
        }
        val token = nextToken()
        startedKeys.clear()
        releasedKeys.clear()
        startedTasks.clear()
        val word = _state.value.keyword
        synchronized(waitingTasks) {
            waitingTasks.clear()
            keys.forEach { key ->
                waitingTasks.add(SearchTask(key, _state.value.entryOf(key)?.name.orEmpty(), word, token))
            }
        }
        _state.update { it.copy(searching = true) }
        ensureSearchRuntime()
        startBatch(token)
        resumePausedLoadMore()
    }

    /**
     * 补跑暂停时被掐断的翻页：旧请求已收尾的直接重起；
     * 还没收尾的留在集合里，由它自己的 finally 续跑（见 loadMore），
     * 否则会被 loadingMoreKeys 去重挡掉、回来停在列表底部也不再触发。
     */
    private fun resumePausedLoadMore() {
        val keys = synchronized(pausedLoadMoreKeys) { pausedLoadMoreKeys.toList() }
        keys.forEach { key ->
            if (key !in loadingMoreKeys) {
                pausedLoadMoreKeys.remove(key)
                loadMore(key)
            }
        }
    }

    /** 窗口从 6 个源起步，之后逐个补位 */
    private fun startBatch(token: String) {
        for (i in 0 until SEARCH_BATCH_SIZE) {
            if (!startNextTask(token)) return
        }
    }

    private fun startNextTask(token: String): Boolean {
        if (currentToken != token) return false
        val task = takeNextTask(token) ?: return false
        if (!submitTask(task)) {
            startedKeys.remove(task.sourceKey)
            synchronized(waitingTasks) { waitingTasks.add(0, task) }
            return false
        }
        return true
    }

    private fun takeNextTask(token: String): SearchTask? {
        synchronized(waitingTasks) {
            while (waitingTasks.isNotEmpty()) {
                val task = waitingTasks.removeAt(0)
                if (task.token != token || !pendingKeys.contains(task.sourceKey)) continue
                if (!startedKeys.add(task.sourceKey)) continue
                return task
            }
        }
        return null
    }

    private fun submitTask(task: SearchTask): Boolean {
        if (!pendingKeys.contains(task.sourceKey) || task.token != currentToken) return false
        if (startedTasks.size >= SEARCH_MAX_THREADS) return false
        startedTasks.add(task)
        runningJobs[task.sourceKey] = viewModelScope.launch {
            try {
                runSource(task)
            } finally {
                startedTasks.remove(task)
            }
        }
        scheduleAdvance(task)
        scheduleTimeout(task)
        return true
    }

    /** 单源跑完：丢迟到回包 → 记账 → 出结果 → 补下一个 */
    private suspend fun runSource(task: SearchTask) {
        if (task.token != currentToken || !pendingKeys.contains(task.sourceKey)) return
        // 冷启动 jar 还在后台加载时先等它装好再搜，等待不吃 15 秒单源超时（scheduleTimeout 顺延）。
        if (gateway.jarWaitPending(task.sourceKey)) {
            jarWaitingKeys.add(task.sourceKey)
            try {
                gateway.awaitJarIfNeeded(task.sourceKey)
            } finally {
                jarWaitingKeys.remove(task.sourceKey)
            }
            if (task.token != currentToken || !pendingKeys.contains(task.sourceKey)) return
        }
        val items = fetchSourceItems(task.sourceKey, task.word, task.token)
        if (task.token != currentToken) return
        if (!markFinished(task.sourceKey, task.token)) return
        runningJobs.remove(task.sourceKey)
        startedTasks.remove(task)
        publishResult(task, items.items, items.pageCount, items.failed)
        startNextTask(task.token)
        finishIfDone(task.token)
    }

    /** 单站源搜索：走网关，失败静默按空结果处理 */
    private data class SearchPage(val items: List<VodItem>, val pageCount: Int, val failed: Boolean = false)

    private suspend fun fetchSourceItems(
        sourceKey: String, word: String, token: String, page: Int = 1,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher? = null,
    ): SearchPage = try {
        // 爬虫调用放搜索专用线程池，不占 Dispatchers.IO（详情要用那条）；
        // spider 搜索是同步阻塞调用，future 多半同步完成，HTTP 源异步完成，
        // 网关统一等它，超时/取消丢弃迟到结果。
        val xml = gateway.search(sourceKey, word, token, dispatcher = dispatcher ?: searchDispatcher ?: Dispatchers.IO, page = page)
        val items = xml?.movie?.videoList.orEmpty()
            .filter { !it.id.isNullOrBlank() }
            .distinctBy { it.id }
            .map { video -> video.toVodItem(sourceKey).copy(sourceKey = sourceKey) }
        // xml 为 null 是超时/失败，不是真空页：翻页据此不判到底，可重试。
        SearchPage(items, xml?.movie?.pagecount ?: 0, failed = xml == null)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        SearchPage(emptyList(), 0, failed = true)
    }

    private fun publishResult(task: SearchTask, items: List<VodItem>, pageCount: Int, failed: Boolean = false) {
        synchronized(resultOrder) {
            resultOrder[task.sourceKey] = orderCounter.getAndIncrement()
        }
        _state.update { st ->
            val results = st.results.toMutableMap()
            val visible = SearchSimilarity.filter(items, task.word, st.similarity)
            results[task.sourceKey] = SourceSearchEntry(
                task.sourceKey, task.sourceName, loading = false, items = visible,
                rawItems = items, page = 1, pageCount = pageCount, failed = failed,
            )
            val tabs = st.tabs.toMutableList()
            // 先返回且筛选后有结果的站源先追加，「全部」始终第一位
            if (visible.isNotEmpty() && tabs.none { it.first == task.sourceKey }) {
                tabs.add(task.sourceKey to task.sourceName)
            }
            st.copy(results = results, tabs = tabs, aggregated = aggregate(results))
        }
    }

    /** 「全部」聚合：各源筛选后结果按返回先后拼接 */
    private fun aggregate(results: Map<String, SourceSearchEntry>): List<VodItem> =
        results.entries
            .filter { it.value.items.isNotEmpty() }
            .sortedBy { entry -> synchronized(resultOrder) { resultOrder[entry.key] ?: Int.MAX_VALUE } }
            .flatMap { it.value.items }

    /** 单站源搜索翻页：滚到底时界面调，只对当前关键词/当前轮次有效。 */
    private val loadingMoreKeys = Collections.synchronizedSet(HashSet<String>())

    /** 暂停时正在翻页、被掐断待续跑的源 key（回来补跑同一页，不跳页） */
    private val pausedLoadMoreKeys = Collections.synchronizedSet(HashSet<String>())

    /** 正在等主 jar 装好的源：15 秒单源超时到点时顺延，不把等 jar 算进搜索时间。 */
    private val jarWaitingKeys = Collections.synchronizedSet(HashSet<String>())

    /** 「全部」翻页轮转游标：源多于并发上限时轮着翻，不总翻排在前面的几个。 */
    private var loadMoreAllCursor = 0

    /** 「全部」页签滚到底：给每个还能翻的站源各翻一页（默认就停在全部，不翻等于没这功能）。 */
    fun loadMoreAll() {
        // 同时最多翻 6 个源（上限不变），其余等下一次滚到底再翻，别几十个任务一起占线程；
        // 每轮从游标处接着取，排在后面的源也能轮到。
        val slots = (SEARCH_LOAD_MORE_CONCURRENCY - loadingMoreKeys.size).coerceAtLeast(0)
        if (slots == 0) return
        val eligible = _state.value.results.values
            .filter { !it.loading && !it.loadingMore && it.hasMore }
        if (eligible.isEmpty()) return
        val start = loadMoreAllCursor % eligible.size
        val picked = (eligible.drop(start) + eligible.take(start)).take(slots)
        loadMoreAllCursor = start + picked.size
        picked.forEach { loadMore(it.key) }
    }

    fun loadMore(sourceKey: String) {
        val st = _state.value
        val entry = st.results[sourceKey] ?: return
        if (entry.loading || entry.loadingMore || !entry.hasMore) return
        if (!loadingMoreKeys.add(sourceKey)) return
        val word = st.keyword
        val token = currentToken
        val nextPage = entry.page + 1
        _state.update { s ->
            val e = s.results[sourceKey] ?: return@update s
            s.copy(results = s.results + (sourceKey to e.copy(loadingMore = true)))
        }
        viewModelScope.launch {
            var pageCompleted = false
            try {
                // 翻页多半在整轮搜索结束后触发，搜索专用池已关，用 IO 池
                val page = fetchSourceItems(sourceKey, word, token, nextPage, Dispatchers.IO)
                if (token != currentToken || _state.value.keyword != word) return@launch
                pageCompleted = !page.failed
                _state.update { s ->
                    val e = s.results[sourceKey] ?: return@update s
                    val mergedRaw = mergeSearchPage(e.rawItems, page.items)
                    // 探页拿到空页或整页重复：判定到底，不再探；失败/超时不判到底，下次滚到底重试。
                    val exhausted = !page.failed && mergedRaw.size == e.rawItems.size
                    val updated = e.copy(
                        items = SearchSimilarity.filter(mergedRaw, word, s.similarity),
                        rawItems = mergedRaw,
                        // 失败保持原页码：下次滚到底重试同一页，不跳过这一页
                        page = if (exhausted || page.failed) e.page else nextPage,
                        pageCount = when {
                            exhausted -> e.page
                            page.pageCount > 0 -> page.pageCount
                            else -> e.pageCount
                        },
                        loadingMore = false,
                    )
                    val results = s.results + (sourceKey to updated)
                    // 首轮被相似度筛空没页签的源，翻页翻出结果后补上页签。
                    val tabs = if (updated.items.isNotEmpty() && s.tabs.none { it.first == sourceKey }) {
                        s.tabs + (sourceKey to updated.name)
                    } else s.tabs
                    s.copy(results = results, tabs = tabs, aggregated = aggregate(results))
                }
            } finally {
                loadingMoreKeys.remove(sourceKey)
                _state.update { s ->
                    val e = s.results[sourceKey] ?: return@update s
                    if (!e.loadingMore) s
                    else s.copy(results = s.results + (sourceKey to e.copy(loadingMore = false)))
                }
                // 暂停时被掐断的翻页：已成功落页的不补跑；还没回来/回来后
                // 旧请求才收尾的在这里补跑同一页（仍暂停则留给 resumeSearch）
                if (pageCompleted) {
                    pausedLoadMoreKeys.remove(sourceKey)
                } else if (!searchPaused && pausedLoadMoreKeys.remove(sourceKey) &&
                    _state.value.keyword == word
                ) {
                    loadMore(sourceKey)
                }
            }
        }
    }

    /** 这个源算结束了：已结束或 token 变了都返回 false，回包直接丢 */
    private fun markFinished(sourceKey: String, token: String): Boolean {
        if (token != currentToken || sourceKey.isEmpty()) return false
        return synchronized(pendingKeys) { pendingKeys.remove(sourceKey) }
    }

    /** 3 秒让位：源还在跑，但先把窗口让给下一个 */
    private fun scheduleAdvance(task: SearchTask) {
        val scheduler = searchScheduler ?: return
        runCatching {
            scheduler.schedule({
                if (pendingKeys.contains(task.sourceKey) && releasedKeys.add(task.sourceKey)) {
                    startNextTask(task.token)
                }
            }, SEARCH_ADVANCE_MILLIS, TimeUnit.MILLISECONDS)
        }
    }

    /** 15 秒单源超时：释放窗口、补下一个，回包作废 */
    private fun scheduleTimeout(task: SearchTask) {
        val scheduler = searchScheduler ?: return
        runCatching {
            scheduler.schedule({
                // 定时器线程属于后台线程：runningJobs[...].cancel() 会和状态更新
                // 发生线程冲突（曾导致 "Cannot invoke removeObserver on a background thread" 闪退）。
                // 统一切回主线程执行超时收尾逻辑。
                mainHandler.post {
                    runCatching {
                        if (task.sourceKey in jarWaitingKeys && task.token == currentToken &&
                            pendingKeys.contains(task.sourceKey)
                        ) {
                            // 还在等 jar：超时顺延一轮，等 jar 装好真正开搜再计时。
                            scheduleTimeout(task)
                        } else if (markFinished(task.sourceKey, task.token)) {
                            // 真掐断这个源挂着的请求（py 登记表/JS 搜索 tag/接口 tag），
                            // 不只取消协程——同步爬虫调用取消协程掐不断，还占着线程池线程
                            cancelSourceNetwork(task.sourceKey)
                            runningJobs.remove(task.sourceKey)?.cancel()
                            startedTasks.remove(task)
                            publishResult(task, emptyList(), 0, failed = true)
                            startNextTask(task.token)
                            finishIfDone(task.token)
                        }
                    }
                }
            }, SEARCH_SITE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)
        }
    }

    private fun finishIfDone(token: String) {
        if (token != currentToken) return
        if (pendingKeys.isNotEmpty()) return
        _state.update { it.copy(searching = false) }
        stopScheduler()
        // 不在这里 cancelNetwork：pending 空说明每源都已收尾（超时的
        // 已单独掐过），全量掐会误伤同 tag 的翻页/详情快搜请求。
    }

    private fun nextToken(): String {
        val token = searchTokenSeq.incrementAndGet().toString()
        currentToken = token
        return token
    }

    private fun ensureSearchRuntime() {
        val executor = searchExecutor
        if (executor == null || executor.isShutdown) {
            val created = ThreadPoolExecutor(
                0,
                SEARCH_MAX_THREADS,
                30L,
                TimeUnit.SECONDS,
                SynchronousQueue<Runnable>(),
            ) { runnable -> Thread(runnable, "mobile-search").apply { isDaemon = true } }
            searchExecutor = created
            searchDispatcher = created.asCoroutineDispatcher()
        }
        val scheduler = searchScheduler
        if (scheduler == null || scheduler.isShutdown) {
            searchScheduler = Executors.newSingleThreadScheduledExecutor { runnable ->
                Thread(runnable, "mobile-search-timer").apply { isDaemon = true }
            }
        }
    }

    private fun stopScheduler() {
        searchScheduler?.shutdownNow()
        searchScheduler = null
    }

    private fun stopSearchRuntime() {
        stopScheduler()
        synchronized(runningJobs) { runningJobs.values.toList() }.forEach { runCatching { it.cancel() } }
        runningJobs.clear()
        searchExecutor?.shutdownNow()
        searchExecutor = null
        searchDispatcher?.close()
        searchDispatcher = null
    }

    /** 只掐某个源的搜索请求（单源超时用），其他源照常跑 */
    private fun cancelSourceNetwork(sourceKey: String) {
        gateway.cancelSearchSource(sourceKey)
    }

    /** 掐断还挂在网络上的搜索请求和搜索中的 JS 请求，详情/播放不受影响 */
    private fun cancelNetwork() {
        gateway.cancelAllSearch()
    }

    fun selectTab(index: Int) {
        if (index in _state.value.tabs.indices) {
            _state.update { it.copy(selectedTab = index) }
        }
    }

    fun toggleResultViewMode() {
        val mode = if (_state.value.resultViewMode == 0) 1 else 0
        Settings.SEARCH_VIEW_MODE.put(mode)
        _state.update { it.copy(resultViewMode = mode) }
    }

    /**
     * 改相似度阈值：持久化，并用已返回的原始结果即时重筛（不重新搜索）。
     * 筛选后为空的站源页签隐藏；当前选中的源被筛没了就回「全部」。
     */
    fun setSimilarity(value: Int) {
        val similarity = value.coerceIn(0, 100)
        Settings.SEARCH_SIMILARITY.put(similarity)
        _state.update { st ->
            if (!st.hasKeyword || st.results.isEmpty()) {
                return@update st.copy(similarity = similarity)
            }
            val results = st.results.mapValues { (_, entry) ->
                entry.copy(items = SearchSimilarity.filter(entry.rawItems, st.keyword, similarity))
            }
            val visibleKeys = results.entries
                .filter { it.value.items.isNotEmpty() }
                .sortedBy { entry -> synchronized(resultOrder) { resultOrder[entry.key] ?: Int.MAX_VALUE } }
                .map { it.key }
            val tabs = listOf(ALL_SOURCE to "全部") +
                visibleKeys.map { key -> key to results.getValue(key).name }
            val selectedKey = st.tabs.getOrNull(st.selectedTab)?.first
            val selectedTab = tabs.indexOfFirst { it.first == selectedKey }.coerceAtLeast(0)
            st.copy(
                similarity = similarity, results = results, tabs = tabs,
                selectedTab = selectedTab, aggregated = aggregate(results),
            )
        }
    }

    // ---- 搜索历史（Prefs SEARCH_HISTORY） ----

    private fun searchHistory(): List<String> =
        Prefs.get<ArrayList<String>>(PrefsConfig.SEARCH_HISTORY, ArrayList()) ?: emptyList()

    fun deleteHistoryItem(word: String) {
        val list = ArrayList(searchHistory())
        // 旧数据可能有重复词：一次删净，不然长按删完 chip 还在、像删不掉
        list.removeAll { it == word }
        Prefs.put(PrefsConfig.SEARCH_HISTORY, list)
        _state.update { it.copy(history = list) }
    }

    fun clearHistory() {
        HistoryHelper.clearSearchHistory()
        _state.update { it.copy(history = emptyList()) }
    }

    // ---- 指定搜索源 ----

    fun toggleSourceBlocked(key: String) {
        val blocked = blockedSources().toMutableSet()
        if (!blocked.add(key)) blocked.remove(key)
        Settings.SEARCH_BLOCKED_SOURCES.put(ArrayList(blocked))
        _state.update { it.copy(blockedSources = blocked) }
    }

    fun setAllSourcesBlocked(blocked: Boolean) {
        val keys = gateway.visibleSources().map { it.key }
        val value = if (blocked) keys else emptyList()
        Settings.SEARCH_BLOCKED_SOURCES.put(ArrayList(value))
        _state.update { it.copy(blockedSources = value.toSet()) }
    }

    fun setOnlyDefaultSource(enabled: Boolean) {
        Settings.SEARCH_ONLY_DEFAULT.put(enabled)
        _state.update { it.copy(onlyDefaultSource = enabled) }
    }

    fun reset() {
        searchTokenSeq.incrementAndGet()
        currentToken = ""
        searchPaused = false
        stopSearchRuntime()
        cancelNetwork()
        synchronized(waitingTasks) { waitingTasks.clear() }
        pendingKeys.clear()
        startedKeys.clear()
        releasedKeys.clear()
        startedTasks.clear()
        loadingMoreKeys.clear()
        pausedLoadMoreKeys.clear()
        _state.update { it.copy(searching = false) }
    }

    override fun onCleared() {
        stopSearchRuntime()
        cancelNetwork()
        super.onCleared()
    }

    // ---- 工具 ----

    private fun blockedSources(): Set<String> =
        Settings.SEARCH_BLOCKED_SOURCES.get().toSet()

    companion object {
        const val ALL_SOURCE = "__all__"

        /** 翻页合并：按 id 去重保序，整页重复时返回原表（上层据此判到底） */
        internal fun mergeSearchPage(existing: List<VodItem>, next: List<VodItem>): List<VodItem> {
            if (next.isEmpty()) return existing
            val seen = existing.mapTo(HashSet()) { it.id }
            val fresh = next.filter { seen.add(it.id) }
            return if (fresh.isEmpty()) existing else existing + fresh
        }
        // 并发搜索调度阈值
        private const val SEARCH_BATCH_SIZE = 6
        /** 「全部」翻页并发上限（与首轮起步窗口同档，不随轮转改动） */
        private const val SEARCH_LOAD_MORE_CONCURRENCY = 6
        private const val SEARCH_ADVANCE_MILLIS = 3_000L
        private const val SEARCH_SITE_TIMEOUT_MILLIS = 15_000L
        // minSdk 35 起固定 24 线程
        private const val SEARCH_MAX_THREADS = 24
    }
}

