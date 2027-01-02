package com.github.tvbox.osc.mobile.data

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.bean.AbsSortXml
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.MovieSort
import com.github.tvbox.osc.mobile.AppName
import com.github.tvbox.osc.mobile.cache.CachePrefs
import com.github.tvbox.osc.mobile.cache.CacheStats
import com.github.tvbox.osc.util.DefaultConfig
import com.github.tvbox.osc.util.PrefsConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** 首页数据与交互状态 */
class HomeViewModel : ViewModel() {

    /** 站源前台网关：分类/列表请求、超时与取消都走它（见 SourceGateway）。 */
    private val gateway = SourceGateway()
    private var homeLoadJob: Job? = null
    private var homeRequestSourceKey: String? = null
    private var loadedApiUrl = ""

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()
    private val _configurationReady = MutableStateFlow(false)
    /** 接口/爬虫初始化完成标志，不必等首页分类和推荐接口返回。 */
    val configurationReady: StateFlow<Boolean> = _configurationReady.asStateFlow()

    /** spider 扩展动作的 msg 提示，界面负责 Toast 后清掉 */
    private val _actionMessage = MutableStateFlow<String?>(null)
    private var localConfigRefreshMessage: String? = null
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private var sortDataList: List<MovieSort.SortData> = emptyList()
    /** 接口配置里给站源声明的样式；没有时用首页条目自带的 style 兜底 */
    private var declaredStyle: VodStyle? = null
    private var recommend: List<Movie.Video> = emptyList()

    /** 换源或换分类时自增，用来丢掉过期响应 */
    private var homeRequestId = 0
    private var listRequestId = 0
    /** 当前列表上下文的代次；旧分类的补页收尾不能清掉新分类的状态。 */
    private var listGeneration = 0

    /** 补页互斥被占时记下的待补请求（带代次），持锁补页释放后消费。 */
    private val pendingLoadMore = PendingLoadMore()

    private var loadingMore = false

    /** 最近一次接口初始化的失败原因（直接显示在首页错误态） */
    private var initError: String? = null

    /** 下钻前的整层快照，返回时直接还原（TV GridFragment 的 mGrids） */
    private val levelStack = ArrayDeque<LevelSnapshot>()
    /** 当前在这层文件夹上；非空时列表请求按文件夹自己的站源发 */
    private var folderId: String? = null
    private var folderSourceKey = ""

    private data class LevelSnapshot(
        val typeId: String,
        val folderId: String?,
        val folderSourceKey: String,
        val items: List<VodItem>,
        val page: Int,
        val pageCount: Int,
        val sourceStyle: VodStyle?,
        /** 压栈时条目与分类是否一致（不在切分类/刷新在飞中）；不一致的还原要重拉 */
        val consistent: Boolean = true,
    )
    
    /**
     * 分类列表缓存，无筛选时先出缓存。access-order LRU + 总条目淘汰
     * （审计批次D）：长会话里逐个点分类、补页把多页合并
     * 进同一条目，原来 HashMap 无上限，条目和合并后的视频列表只增不减，
     * 还与 state.items 的 VodItem 副本双份驻留。写入统一走
     * [putCategoryCache] 按条目数/视频总数淘汰最久未用的分类；被淘汰的
     * 分类下次点进去照常联网拉，不影响正确性。staleFeeds 来自快照，
     * 快照写盘已限 16 个分类×60 条，本身有界，不再单独淘汰。
     */
    private val categoryCache = LinkedHashMap<String, Feed>(16, 0.75f, true)

    /** 写分类缓存并淘汰：条目数或视频总数超上限时从最久未用开始删，刚写的保留。 */
    private fun putCategoryCache(key: String, feed: Feed) {
        // 单页就超过总上限（源一次回几千条）：不进缓存，屏幕照常显示，
        // 切回分类重新拉；不然淘汰循环删光其他分类也压不回上限内。
        if (feed.videos.size > MaxCachedVideos) {
            categoryCache.remove(key)
            return
        }
        categoryCache[key] = feed
        var totalVideos = categoryCache.values.sumOf { it.videos.size }
        val it = categoryCache.entries.iterator()
        while ((categoryCache.size > MaxCachedCategories || totalVideos > MaxCachedVideos) && it.hasNext()) {
            val eldest = it.next()
            if (eldest.key == key) continue
            totalVideos -= eldest.value.videos.size
            it.remove()
        }
    }

    /** 两层内存缓存统一查：联网拿到的新页优先，快照旧页兜底。 */
    private fun cachedFeed(key: String): Feed? = categoryCache[key] ?: staleFeeds[key]

    /** 切分类能不能同帧铺上：精选、或任一层缓存里有这个分类的第一页。 */
    private fun hasInstantFeed(typeId: String): Boolean {
        if (typeId == RECOMMEND_TYPE_ID) return true
        val key = cacheKeyOf(typeId, emptyMap())
        return categoryCache.containsKey(key) || staleFeeds[key]?.videos?.isNotEmpty() == true
    }

    /** 内容没变就留旧列表引用：网格不重建，封面不重新请求。 */
    private fun keepIfSame(mapped: List<VodItem>, current: List<VodItem>): List<VodItem> =
        if (mapped == current) current else mapped

    /**
     * 内存紧张兜底（MobileRoot 的 ComponentCallbacks2 转发）：
     * 中等压力只放掉非当前分类的缓存与快照旧页；严重压力连当前分类缓存
     * 一起放（屏幕上的 state.items 不动，用户正在看的列表不闪），
     * 下次切分类/刷新照常联网。
     */
    fun trimCaches(level: Int) {
        val currentKey = cacheKeyOf(_state.value.selectedTypeId, emptyMap())
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            categoryCache.clear()
        } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            categoryCache.keys.retainAll(setOf(currentKey))
        } else {
            return
        }
        // 快照旧页留当前分类一份：离线回来还有内容可看，磁盘快照本身不动
        staleFeeds.keys.retainAll(setOf(currentKey))
    }

    /** 首页快照里各分类的第一页：先拿来显示，联网拿到新的就替换（先旧后新） */
    private val staleFeeds = HashMap<String, Feed>()
    /** 接口和爬虫已经就绪，可以真正发分类请求；冷启动先铺快照时为 false */
    private var sourcesReady = false
    /** 当前屏幕上铺的是哪个快照（接口|站源），loadHome 据此决定接着用还是重置 */
    private var shownSnapshot: String? = null
    /** 快照落盘防抖按接口|站源分开：切走后新接口的保存不能取消上一个接口还没落盘的快照。 */
    private val snapshotSaveJobs = HashMap<String, Job>()
    private var staleNoticeShown = false

    /** 分类请求串行通道：同一时刻只允许一个分类请求在飞，防补页与切分类打架 */
    private val listMutex = Mutex()
    /** UI 末尾监听和首屏自动补页可能同时回调，补页入口必须不可重入。 */
    private val loadMoreMutex = Mutex()
    /** 串行落盘自定义站源的排序、置顶和删除，防止连续操作写盘乱序。 */
    private val customSitePersistMutex = Mutex()

    private class Feed(
        val page: Int,
        val pageCount: Int,
        val limit: Int,
        val videos: List<Movie.Video>,
        val lastPageSize: Int = videos.size,
    )

    /** 屏幕上那份快照是什么时候存的；太旧的快照接口就绪后照常换成最新 */
    private var shownSnapshotSavedAt = 0L
    /** 屏幕上那份快照存时站源的指纹；与当前站源对不上就不跳过 homeContent */
    private var shownSnapshotFingerprint = ""
    /** 当前分类/推荐上次真正联网确认的时间；播种来的不续期，存快照时原样带上 */
    private var sortsValidatedAt = 0L
    /** 当前推荐上次真正联网确认的时间；推荐失败保留旧值时不续，存快照带 recommendAt */
    private var recommendValidatedAt = 0L

    init {
        // Application 阶段已在后台预读快照：读好了就在 ViewModel 创建时直接铺上，首帧就是上次的首页
        if (CachePrefs.homeInstant) {
            val apiUrl = Prefs.get(PrefsConfig.API_URL, "")
            val snapshot = HomeSnapshotStore.prefetchedNow(apiUrl)
            // 界面时序埋点（默认关）：快照是首帧就铺上还是晚到，复现时分得清
            com.github.tvbox.osc.mobile.ui.UiTimingLog.log {
                "snapshotInit ready=${snapshot != null} " +
                    "prefetchResolved=${HomeSnapshotStore.prefetchResolved(apiUrl)}"
            }
            snapshot?.let {
                if (!gateway.hasSources()) applySnapshot(it, emptyList())
            }
        }
    }

    /** force 为真时重新拉取接口配置 */
    fun load(activity: Activity, force: Boolean = false) {
        _configurationReady.value = false
        localConfigRefreshMessage = null
        startHomeLoad load@{
            // 屏幕上已有内容就别切回加载态：切接口时 shownSnapshot 已在上次 loadHome 末尾清掉，
            // 按它判断每次切换都先闪骨架屏、网格卸载重挂封面重请求。旧内容留到
            // loadHome 铺上目标接口快照（或无快照时 resetForSource）再换。
            val contentOnScreen = !force && _state.value.phase == LoadPhase.Ready
            if (!contentOnScreen) _state.update { it.copy(phase = LoadPhase.Loading, message = "") }

            if (Prefs.get(PrefsConfig.API_URL, "").isBlank()) {
                _state.update { it.copy(phase = LoadPhase.NeedApi, sites = emptyList(), canManageSites = false) }
                _configurationReady.value = true
                return@load
            }
            if (force || !gateway.hasSources()) {
                sourcesReady = false
                // 冷启动：接口和爬虫还在初始化，先把上次的首页铺出来
                if (!force) showLatestSnapshot()
                if (!initConfig(activity, useCache = !force)) {
                    // 强制重载失败也可以退回当前接口的快照；配置失败不应遮住已恢复的首页。
                    if (force) showLatestSnapshot()
                    if (!keepSnapshot(Prefs.get(PrefsConfig.API_URL, ""))) {
                        shownSnapshot = null
                        _state.update {
                            it.copy(phase = LoadPhase.Error, message = initError ?: "接口加载失败，检查地址或网络", fromSnapshot = false)
                        }
                    }
                    localConfigRefreshMessage?.let { _actionMessage.value = it }
                    _configurationReady.value = true
                    return@load
                }
            }
            // force 是用户手动刷新接口/重试/清缓存后重拉：homeContent 必须真发，
            // 不吃快照播种，也不吃进程内的排序缓存。
            loadHome(manualRefresh = force)
            localConfigRefreshMessage?.let { _actionMessage.value = it }
        }
    }

    /** 选中分类，筛选项归零后重拉第一页；重复点当前分类等于刷新（保留筛选、丢缓存真重拉） */
    fun selectCategory(typeId: String) {
        if (typeId == _state.value.selectedTypeId && folderId == null) {
            refresh()
            return
        }
        val selected = sortDataList.firstOrNull { it.id == typeId }
        // URL type_name entries pointed at a web config page; unsupported now.
        if (selected?.name?.startsWith("http") == true) {
            return
        }
        invalidateListRequests()
        levelStack.clear()
        folderId = null
        folderSourceKey = ""
        // 筛选按分类各自记在 sortData.filterSelect 里，切走再切回保留上次选择，不清
        // 指哪打哪：没加载过的分类点下立刻切过去（清旧内容进加载态），
        // 不等数据回来才换页；有缓存/快照/精选的 loadList 同帧就能铺上，
        // 旧内容留到那一帧直接替换，不闪加载圈
        val instant = hasInstantFeed(typeId)
        _state.update {
            if (instant) {
                it.copy(
                    selectedTypeId = typeId,
                    canGoBack = false,
                    // 旧内容还留着时样式先不动，新数据到了 loadList 会按新条目重算
                    sourceStyle = if (it.items.isEmpty()) declaredStyle ?: categoryStyle(typeId) else it.sourceStyle,
                )
            } else {
                it.copy(
                    selectedTypeId = typeId,
                    canGoBack = false,
                    items = emptyList(),
                    page = 1,
                    pageCount = 1,
                    listPhase = LoadPhase.Loading,
                    listMessage = "",
                    listSwitching = false,
                    loadingMore = false,
                    sourceStyle = declaredStyle ?: categoryStyle(typeId),
                )
            }
        }
        applyFilters(typeId)
        viewModelScope.launch { loadList(refresh = true) }
    }

    /** 点文件夹条目：整层压栈，按条目自己的站源再拉一层（TV GridFragment 的 createView） */
    fun openFolder(item: VodItem) {
        val id = item.id
        if (id.isEmpty() || id == folderId) return
        val snapshot = _state.value
        // 切分类/筛选/刷新在飞时屏幕上还是旧分类的条目、selectedTypeId 已经
        // 是新分类：这时压栈会存下「新分类 id + 旧条目」的不一致层，返回还原
        // 就串页。直接拒绝，等落定后再点（条目还在）。
        if (!homeFolderOpenAllowed(snapshot.listSwitching, snapshot.refreshing)) return
        levelStack.addLast(
            LevelSnapshot(
                typeId = snapshot.selectedTypeId,
                folderId = folderId,
                folderSourceKey = folderSourceKey,
                items = snapshot.items,
                page = snapshot.page,
                pageCount = snapshot.pageCount,
                sourceStyle = snapshot.sourceStyle,
                consistent = snapshot.listPhase != LoadPhase.Loading,
            )
        )
        invalidateListRequests()
        folderId = id
        folderSourceKey = item.sourceKey.ifEmpty { snapshot.sourceKey }
        // 文件夹这一层的样式按它自己返回的条目算，不吃被点条目的样式
        // 文件夹层先清条目进加载态：不留上一层的条目冒充这一层，
        // 也不给在飞期间的二次点选留旧条目可点。
        _state.update {
            it.copy(
                selectedTypeId = id,
                canGoBack = true,
                filters = emptyList(),
                selectedFilters = emptyMap(),
                items = emptyList(),
                page = 1,
                pageCount = 1,
                listPhase = LoadPhase.Loading,
                listMessage = "",
                loadingMore = false,
                listSwitching = false,
            )
        }
        viewModelScope.launch { loadList(refresh = true) }
    }

    /** 文件夹里返回上一层：还原进入前的列表，不重新请求（TV GridFragment 的 restoreView） */
    fun closeFolder() {
        val snapshot = levelStack.removeLastOrNull() ?: return
        invalidateListRequests()
        folderId = snapshot.folderId
        folderSourceKey = snapshot.folderSourceKey
        _state.update {
            it.copy(
                selectedTypeId = snapshot.typeId,
                canGoBack = levelStack.isNotEmpty(),
                items = snapshot.items,
                page = snapshot.page,
                pageCount = snapshot.pageCount,
                listPhase = if (snapshot.items.isEmpty()) LoadPhase.Empty else LoadPhase.Ready,
                listMessage = "",
                loadingMore = false,
                sourceStyle = snapshot.sourceStyle,
            )
        }
        applyFilters(snapshot.typeId)
        // 还原的条目与分类不一致（压栈时在飞，守卫上线前的旧层/异常路径）：
        // 不拿串页条目当这一层，停在原分类重拉第一页。
        if (!snapshot.consistent) {
            _state.update {
                it.copy(items = emptyList(), page = 1, pageCount = 1, listPhase = LoadPhase.Loading, listMessage = "")
            }
            viewModelScope.launch { loadList(refresh = true) }
        }
    }

    /** value 为空表示取消这个筛选组 */
    fun selectFilter(groupKey: String, value: String) {
        val typeId = _state.value.selectedTypeId
        val sortData = sortDataList.firstOrNull { it.id == typeId } ?: return
        val next = HashMap(selectedFiltersOf(sortData))
        if (value == next[groupKey].orEmpty()) return
        if (value.isEmpty()) next.remove(groupKey) else next[groupKey] = value
        sortData.filterSelect = next
        invalidateListRequests()
        _state.update { it.copy(selectedFilters = next) }
        viewModelScope.launch { loadList(refresh = true) }
    }

    fun toggleFilters() {
        val next = !_state.value.showFilters
        _state.update { it.copy(showFilters = next) }
        val key = _state.value.sourceKey
        if (key.isNotEmpty()) Prefs.put(showFiltersKey(key), next)
    }

    /** 手动切样式只记到当前站源身上，换源回各自上次的选择 */
    fun setDisplayStyle(style: ListDisplayStyle) {
        _state.update { it.copy(displayStyle = style, manualStyle = true) }
        val key = _state.value.sourceKey
        Prefs.put(displayStyleKey(key), style.key)
    }

    /** 下拉刷新：丢掉当前分类的缓存再拉第一页 */
    fun refresh() {
        val typeId = _state.value.selectedTypeId
        if (typeId.isEmpty()) return
        // 接口未就绪（快照冷启动期）不删缓存/快照，等就绪后自动重拉当前分类
        if (!sourcesReady) return
        invalidateListRequests()
        _state.update { it.copy(refreshing = true) }
        // 手动刷新顺带失效 homeContent 缓存：分类/推荐下次切回来重新联网确认，
        // 不被无推荐源的分类缓存一直冻住
        _state.value.sourceKey.takeIf { it.isNotEmpty() }?.let { gateway.clearCategoriesCache(it) }
        // 精选没有分页，走自己的重拉
        if (folderId == null && typeId == RECOMMEND_TYPE_ID) {
            viewModelScope.launch { reloadRecommend() }
            return
        }
        if (folderId == null) {
            val filters = selectedFiltersOf(sortDataList.firstOrNull { it.id == typeId })
            categoryCache.remove(cacheKeyOf(typeId, filters))
            staleFeeds.remove(cacheKeyOf(typeId, filters))
        }
        viewModelScope.launch { loadList(refresh = true) }
    }

    /** 按 key 换首页站源 */
    fun switchSiteByKey(key: String) {
        if (key == _state.value.sourceKey) return
        gateway.switchHomeSource(key) ?: return
        startHomeLoad { loadHome() }
    }

    /** 仅自定义站源：按新顺序原地重排内存站点并串行写盘，不中断当前首页内容。 */
    fun reorderCustomSites(orderedKeys: List<String>) {
        if (!canManageCustomSites() || orderedKeys.isEmpty()) return
        if (!LocalScriptSourceStore.hasAllFilesAccess()) {
            _actionMessage.value = "需要开启「所有文件访问」权限才能保存站源排序：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问"
            return
        }
        if (!ApiConfig.get().reorderSources(orderedKeys)) return
        _state.update { it.copy(sites = sitesOf(), canManageSites = true) }
        val snapshotKeys = gateway.switchSources().map { it.key }
        viewModelScope.launch {
            val saved = customSitePersistMutex.withLock {
                withContext(Dispatchers.IO) {
                    LocalScriptSourceStore.reorderRecordsByKeys(snapshotKeys)
                }
            }
            val recordKeys = LocalScriptSourceStore.records().map { it.key }
            if (!saved && recordKeys != snapshotKeys && recordKeys.toSet() == snapshotKeys.toSet()) {
                _actionMessage.value = if (LocalScriptSourceStore.hasAllFilesAccess()) {
                    "站源排序保存失败，请重试"
                } else {
                    "需要开启「所有文件访问」权限才能保存站源排序：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问"
                }
            }
        }
    }

    /** 仅自定义站源：把指定站源置顶到首位。 */
    fun pinCustomSite(key: String) {
        if (!canManageCustomSites() || key.isBlank()) return
        if (!LocalScriptSourceStore.hasAllFilesAccess()) {
            _actionMessage.value = "需要开启「所有文件访问」权限才能置顶站源：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问"
            return
        }
        val current = gateway.switchSources().map { it.key }
        val index = current.indexOf(key)
        if (index <= 0) return
        val reordered = buildList(current.size) {
            add(key)
            current.forEach { if (it != key) add(it) }
        }
        reorderCustomSites(reordered)
        val name = gateway.source(key)?.name.orEmpty()
        if (name.isNotBlank()) _actionMessage.value = "已置顶「$name」"
    }

    /** 仅自定义站源：删除指定站源及托管脚本；删掉当前源自动切到相邻源，删空自动切往其他接口。 */
    fun deleteCustomSite(activity: Activity, key: String, onEmptied: () -> Unit = {}) {
        if (!canManageCustomSites() || key.isBlank()) return
        if (!LocalScriptSourceStore.hasAllFilesAccess()) {
            _actionMessage.value = "需要开启「所有文件访问」权限才能删除站源：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问"
            return
        }
        val currentSites = _state.value.sites
        val removedIndex = currentSites.indexOfFirst { it.key == key }
        val removedName = currentSites.getOrNull(removedIndex)?.name
            ?: gateway.source(key)?.name
            ?: key
        val wasActive = key == _state.value.sourceKey
        val fallbackKey = if (removedIndex >= 0) {
            currentSites.getOrNull(removedIndex + 1)?.key
                ?: currentSites.getOrNull(removedIndex - 1)?.key
        } else {
            currentSites.firstOrNull { it.key != key }?.key
        }

        viewModelScope.launch {
            val (deleted, remainingCount) = customSitePersistMutex.withLock {
                withContext(Dispatchers.IO) {
                    val ok = LocalScriptSourceStore.deleteRecordByKey(key)
                    ok to LocalScriptSourceStore.records().size
                }
            }
            if (!deleted) {
                _actionMessage.value = if (LocalScriptSourceStore.hasAllFilesAccess()) {
                    "删除站源失败，请重试"
                } else {
                    "需要开启「所有文件访问」权限才能删除站源：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问"
                }
                return@launch
            }

            if (remainingCount == 0) {
                val aggregateUrl = LocalScriptSourceStore.aggregateApi()
                val remainingLines = Prefs.get(PrefsConfig.API_LINE_LIST, ArrayList<String>())
                    .filter { it.isNotBlank() && HistoryHelper.getApiLineUrl(it) != aggregateUrl }
                Prefs.put(PrefsConfig.API_LINE_LIST, ArrayList(remainingLines))
                ApiConfig.get().clearAllSources()
                onEmptied()
                val nextUrl = remainingLines.firstOrNull()?.let { HistoryHelper.getApiLineUrl(it) }.orEmpty()
                if (nextUrl.isBlank()) {
                    invalidateHomeLoad()
                    Prefs.put(PrefsConfig.API_URL, "")
                    Prefs.put(PrefsConfig.HOME_API, "")
                    loadedApiUrl = ""
                    shownSnapshot = null
                    _state.update {
                        it.copy(
                            phase = LoadPhase.NeedApi,
                            message = "",
                            sourceKey = "",
                            sourceName = "",
                            sites = emptyList(),
                            canManageSites = false,
                            classes = emptyList(),
                            items = emptyList(),
                            recommend = emptyList(),
                        )
                    }
                    _actionMessage.value = "已删除「$removedName」，自定义站源已清空"
                } else {
                    Prefs.put(PrefsConfig.API_URL, nextUrl)
                    Prefs.put(
                        PrefsConfig.HOME_API,
                        Prefs.get(PrefsKeys.apiHome(md5Hex(nextUrl)), ""),
                    )
                    _actionMessage.value = "已删除「$removedName」，已切换到其他接口"
                    load(activity, force = true)
                }
                return@launch
            }

            ApiConfig.get().removeSource(key)
            val updatedSites = sitesOf()
            if (wasActive) {
                val nextBean = fallbackKey?.let { gateway.source(it) }
                    ?: gateway.switchSources().firstOrNull()
                if (nextBean != null) {
                    gateway.setHomeSource(nextBean)
                    _state.update { it.copy(sites = updatedSites, canManageSites = canManageCustomSites()) }
                    _actionMessage.value = "已删除「$removedName」，已切换到「${nextBean.name}」"
                    startHomeLoad { loadHome() }
                } else {
                    _state.update {
                        it.copy(
                            phase = LoadPhase.Error,
                            message = "没有可用的首页源",
                            sites = updatedSites,
                            canManageSites = canManageCustomSites(),
                        )
                    }
                    _actionMessage.value = "已删除「$removedName」"
                }
            } else {
                _state.update { it.copy(sites = updatedSites, canManageSites = canManageCustomSites()) }
                _actionMessage.value = "已删除「$removedName」"
            }
        }
    }

    private fun canManageCustomSites(apiUrl: String = Prefs.get(PrefsConfig.API_URL, "")): Boolean =
        LocalScriptSourceStore.isAggregate(apiUrl)

    /** Match the TV home behavior: consume Back while loading and stop the active source request. */
    fun cancelHomeLoading(): Boolean {
        if (_state.value.phase != LoadPhase.Loading && homeLoadJob?.isActive != true) return false
        invalidateHomeLoad()
        _configurationReady.value = true
        _state.update {
            it.copy(
                phase = LoadPhase.Error,
                message = "首页加载已取消",
                listPhase = LoadPhase.Empty,
                listMessage = "",
                loadingMore = false,
                refreshing = false,
            )
        }
        return true
    }

    private fun startHomeLoad(block: suspend () -> Unit) {
        invalidateHomeLoad()
        homeLoadJob = viewModelScope.launch { block() }
    }

    private fun invalidateHomeLoad() {
        ++homeRequestId
        invalidateListRequests()
        homeRequestSourceKey?.let { gateway.cancelHome(it) }
        homeRequestSourceKey = null
        homeLoadJob?.cancel()
        homeLoadJob = null
    }

    /** 让旧列表请求失效，并释放属于旧列表的补页占用。 */
    private fun invalidateListRequests() {
        ++listRequestId
        ++listGeneration
        loadingMore = false
        // 独立请求源也要中断；否则旧分类可能一直占着 listMutex 到超时，
        // 新分类看起来就像“切过去不能翻页”。网关按每个在飞请求自己的
        // 源键逐个取消（换源后只按新键取消会漏掉旧源的慢分类）。
        gateway.cancelList(_state.value.sourceKey)
        _state.update { if (it.loadingMore) it.copy(loadingMore = false) else it }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun loadMore() {
        val snapshot = _state.value
        if (snapshot.phase != LoadPhase.Ready) return
        if (!sourcesReady) return
        if (snapshot.selectedTypeId.isEmpty()) return
        if (folderId == null && snapshot.selectedTypeId == RECOMMEND_TYPE_ID) return
        if (snapshot.page >= snapshot.pageCount) return
        if (snapshot.loadingMore || loadingMore) return
        // 切分类后台加载中：旧列表的下一页不该再补，免得新旧混排
        if (snapshot.listSwitching) return
        viewModelScope.launch { loadMoreInternal() }
    }

    private suspend fun loadHome(manualRefresh: Boolean = false) {
        _configurationReady.value = true
        val requestId = ++homeRequestId
        invalidateListRequests()
        val requestApiUrl = Prefs.get(PrefsConfig.API_URL, "")
        loadedApiUrl = requestApiUrl
        sourcesReady = true
        // 每次首页加载一份新 future，旧接口的迟到结果进不了这次请求。
        val bean = gateway.homeSourceBean()
        homeRequestSourceKey = bean.key
        val sites = sitesOf()
        val manageable = canManageCustomSites(requestApiUrl)
        if (bean.key.isBlank()) {
            sourcesReady = false
            if (keepSnapshot(requestApiUrl)) return
            shownSnapshot = null
            _state.update { it.copy(phase = LoadPhase.Error, message = "没有可用的首页源", sites = sites, canManageSites = manageable) }
            return
        }

        var fromSnapshot = shownSnapshot == snapshotIdOf(requestApiUrl, bean.key) &&
            _state.value.phase == LoadPhase.Ready && _state.value.sourceKey == bean.key
        if (fromSnapshot) {
            // 冷启动先铺的正好是这个站源：接着用；快照期间点进的文件夹不保留
            levelStack.clear()
            folderId = null
            folderSourceKey = ""
            _state.update {
                it.copy(
                    sites = sites,
                    canManageSites = manageable,
                    sourceName = bean.name,
                    apiLogo = gateway.logo().ifEmpty { it.apiLogo },
                    canGoBack = false,
                )
            }
        } else {
            val snapshot = if (CachePrefs.homeInstant) {
                withContext(Dispatchers.IO) { runCatching { HomeSnapshotStore.read(requestApiUrl, bean.key) }.getOrNull() }
            } else null
            if (requestId != homeRequestId) return
            fromSnapshot = snapshot != null && applySnapshot(snapshot, sites)
            if (!fromSnapshot) resetForSource(bean.key, bean.name, bean.style, sites)
        }

        var seeded = false
        if (manualRefresh) {
            // 手动刷新走原路：清掉排序缓存，homeContent 真发一次重新确认分类/推荐。
            gateway.clearCategoriesCache(bean.key)
        } else if (fromSnapshot && canSeedFromSnapshot(bean)) {
            // 不联网窗口内：用快照分类/推荐播种排序缓存，下面的网关分类请求直接命中，
            // 不发 homeContent、不为首页初始化 spider。播种被拒（带 action 的推荐、
            // 豆瓣首源）就照常联网，网关播种内部守这条。
            seeded = gateway.seedCategoriesCache(bean.key, sortDataList, recommend)
        }
        // 没播种成的 jar 首页照旧等 jar 装好再发 homeContent（等待不吃请求超时）；
        // 播种成了或首页源不用 jar，jar 在后台慢慢装，不挡首页。
        if (!seeded) awaitJarIfNeeded(bean.key)

        val xml = try {
            gateway.homeCategories(bean.key)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("HomeVM", "home categories failed", e)
            null
        }
        if (requestId != homeRequestId || requestApiUrl != Prefs.get(PrefsConfig.API_URL, "")) return

        if (xml == null || xml.requestFailed) {
            if (fromSnapshot) {
                // 没网或源挂了：上次的首页留着，能看能点
                keepSnapshot(requestApiUrl)
                return
            }
            _state.update { it.copy(phase = LoadPhase.Error, message = "首页接口没有返回数据") }
            return
        }

        val nextSorts = DefaultConfig.adjustSort(bean.key, xml.classes?.sortList.orEmpty(), false)
        val responseRecommend = homeVideosOf(xml)
        // 先校验原始响应，不能让下面兜底的旧推荐掩盖整份响应为空。
        if (fromSnapshot && nextSorts.isEmpty() && responseRecommend.isEmpty() && keepSnapshot(requestApiUrl)) return
        // 分类可能来自源内的固定配置，而推荐请求仍然失败。只更新成功的部分。
        val nextRecommend = if (xml.recommendFailed && fromSnapshot) recommend else responseRecommend
        val classes = classesOf(nextSorts, nextRecommend)

        if (classes.isEmpty()) {
            // 有些爬虫会吞掉网络异常返回 {}，校验完成前不能覆盖快照及其分类缓存。
            if (fromSnapshot && keepSnapshot(requestApiUrl)) return
            shownSnapshot = null
            _state.update {
                it.copy(
                    phase = LoadPhase.Empty, message = "这个源没有返回分类", listPhase = LoadPhase.Empty,
                    classes = emptyList(), items = emptyList(), recommend = emptyList(),
                )
            }
            return
        }

        sortDataList = nextSorts
        declaredStyle = parseSourceStyle(bean.style)
        recommend = nextRecommend
        // 确认时间只认真联网：播种来的不续；命中进程内排序缓存的记缓存当初
        // 联网的时刻（xml.cachedAtMs，旧缓存不许当真联网续期）；真联网记现在。
        // seeded 只认 xml.seeded：播种入口返回 true 也可能是缓存里早有真数据，
        // 那份按 cachedAt 记，不误判成播种。
        // 推荐失败保留旧推荐时推荐确认时间不续，分类确认照常推进。
        val homeNow = System.currentTimeMillis()
        val homeSeeded = xml.seeded
        sortsValidatedAt = HomeSnapshotPolicy.validatedAtAfterHome(
            homeSeeded, xml.cachedAtMs, homeNow, sortsValidatedAt,
        )
        if (!xml.recommendFailed) {
            recommendValidatedAt = HomeSnapshotPolicy.validatedAtAfterHome(
                homeSeeded, xml.cachedAtMs, homeNow, recommendValidatedAt,
            )
        }
        categoryCache.clear()
        val recommendItems = recommend.map { it.toVodItem(_state.value.sourceKey) }
        val snapshotTypeId = _state.value.selectedTypeId
        // 切接口、切站源、冷启动都走这一条入口，只按快照新旧分三种走法（时长可在存储页调）：
        // 不联网时长内原样留着零流量；到自动换新时长前留着、后台静默换新；
        // 超过自动换新时长（或快照分类已不存在）停在原分类静默再验证；没快照才全新加载。
        val snapshotAgeMs = System.currentTimeMillis() - shownSnapshotSavedAt
        val mode = homeEntryMode(fromSnapshot, classes, snapshotTypeId, snapshotAgeMs, _state.value.items.isNotEmpty())
        if (mode == HomeEntryMode.KeepSnapshot) {
            // 冷启动铺的上次首页原样留着，接口就绪后不再整页换一遍（那一下刷新只会让人觉得卡）。
            // 最新数据悄悄进缓存和下次的快照：下拉刷新、重新点分类、切到别的分类时才用上。
            _state.update { s ->
                s.copy(
                    classes = if (s.classes.map { it.id } == classes.map { it.id }) s.classes else classes,
                    fromSnapshot = false,
                )
            }
            applyFilters(snapshotTypeId)
            // 快照刚存不久就别后台重拉分类第一页：切接口来回切每次都跑流量，
            // 要最新下拉刷新。够旧（过不联网时长）才静默换新。
            if (HomeSnapshotPolicy.shouldRefreshQuietly(snapshotAgeMs, CachePrefs.snapshotQuietMs)) {
                refreshQuietly(snapshotTypeId)
            }
        } else if (mode == HomeEntryMode.RevalidateSnapshot) {
            // 停在用户正在看的分类
            val current = _state.value.selectedTypeId
            val keep = classes.firstOrNull { it.id == current }?.id ?: classes.first().id
            _state.update { s ->
                s.copy(
                    phase = LoadPhase.Ready,
                    classes = classes,
                    selectedTypeId = keep,
                    recommend = recommendItems,
                    fromSnapshot = false,
                )
            }
            applyFilters(keep)
            loadList(refresh = true, revalidatingSnapshot = true)
        } else {
            val first = classes.first().id
            _state.update { it.copy(phase = LoadPhase.Ready, classes = classes, selectedTypeId = first, recommend = recommendItems) }
            applyFilters(first)
            loadList(refresh = true)
        }
        val preserveSavedAt = if (mode == HomeEntryMode.KeepSnapshot) shownSnapshotSavedAt else 0L
        shownSnapshot = null
        markLive()
        // 没拉新数据就别把快照时间续成现在，不然每次切接口都续期、永远不够旧去换新
        scheduleSnapshotSave(preserveSavedAt)
    }

    /**
     * 能不能跳过 homeContent：快照还在不联网窗口内（同时没超过自动换新时长，
     * 两个时长用户都能调，取更严的那个）、分类齐全、站源指纹没变。
     * 任一不满足就走原路联网——spider 的 homeContent 可能带初始化副作用
     * （登录态、动态分类、筛选），只在确认站源没变且快照够新时才省这一次；
     * 省掉的只是首页这一次，点分类/详情时 spider 照常初始化。
     * 手动刷新（下拉、刷新接口）不在这里判定，调用方直接走原路。
     */
    private fun canSeedFromSnapshot(bean: com.github.tvbox.osc.bean.SourceBean): Boolean {
        // 时间判定在 HomeSnapshotPolicy（认分类联网确认时间、不认 savedAt 的理由在那）。
        if (!HomeSnapshotPolicy.canSeedByAge(
                shownSnapshotSavedAt, sortsValidatedAt, System.currentTimeMillis(),
                CachePrefs.snapshotQuietMs, CachePrefs.snapshotKeepMs,
            )
        ) return false
        // 推荐确认时间超自动换新时长（或老快照没记）不播种：强制联网重拉推荐，
        // 不让失败保留的旧推荐靠分类播种一直续命。
        if (!HomeSnapshotPolicy.canSeedRecommend(
                recommendValidatedAt, System.currentTimeMillis(), CachePrefs.snapshotKeepMs,
            )
        ) return false
        if (shownSnapshotFingerprint.isEmpty() || shownSnapshotFingerprint != fingerprintOf(bean)) return false
        if (sortDataList.isEmpty()) return false
        val ids = HashSet<String>(sortDataList.size)
        return sortDataList.all { it.id.isNotBlank() && it.name.isNotBlank() && ids.add(it.id) }
    }

    /**
     * 这个站源要用主 jar 时，在 IO 线程等后台 jar 装好再发请求；
     * py/js/type4 和自带 jar 的站源直接放行。等待上限在 ApiConfig 闸门里。
     */
    private suspend fun awaitJarIfNeeded(sourceKey: String) {
        gateway.awaitJarIfNeeded(sourceKey)
    }

    /** 站源指纹：改了 api/ext/jar/categories 或类型，快照分类就不能再当现成的用。 */
    private fun fingerprintOf(bean: com.github.tvbox.osc.bean.SourceBean): String = md5Hex(
        listOf(
            bean.type.toString(),
            bean.api.orEmpty(),
            bean.ext.orEmpty(),
            bean.jar.orEmpty(),
            bean.categories.orEmpty().joinToString(","),
        ).joinToString("|")
    )

    private fun homeEntryMode(
        fromSnapshot: Boolean,
        classes: List<CategoryItem>,
        snapshotTypeId: String,
        snapshotAgeMs: Long,
        hasContent: Boolean,
    ): HomeEntryMode = HomeSnapshotPolicy.entryMode(
        fromSnapshot, hasContent, folderId != null,
        classes.any { it.id == snapshotTypeId }, snapshotAgeMs, CachePrefs.snapshotKeepMs,
    )

    /**
     * 冷启动快照留在屏幕上时，把当前分类的第一页在后台拉一遍：只进分类缓存和下一次的快照，
     * 屏幕上的条目不动。翻页照常按当前列表往下接，下拉刷新才整体换成最新。
     */
    private fun refreshQuietly(typeId: String) {
        if (typeId == RECOMMEND_TYPE_ID) return // 精选的最新数据已经在 recommend 里，快照随后会存
        val sort = sortDataList.firstOrNull { it.id == typeId } ?: return
        if (selectedFiltersOf(sort).isNotEmpty()) return
        val sourceKey = _state.value.sourceKey
        viewModelScope.launch {
            val movie = try {
                fetchList(sort, 1)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("HomeVM", "quiet refresh failed", e)
                null
            } ?: return@launch
            if (_state.value.sourceKey != sourceKey) return@launch
            val key = cacheKeyOf(typeId, emptyMap())
            // 这期间用户自己刷新过，以那次为准
            if (categoryCache.containsKey(key)) return@launch
            val page = loadedPageOf(if (movie.page > 0) movie.page else 0, 1)
            val videos = movie.videoList.orEmpty()
            val feed = Feed(page, pageCountOf(movie.pagecount, page, videos.isEmpty()), movie.pagesize, videos, videos.size)
            putCategoryCache(key, feed)
            staleFeeds.remove(key)
            // 快照存的总页数可能过时，翻页按最新的走；等待期间用户选了
            // 筛选时屏幕是筛选结果，无筛选的总页数不能盖上去。
            if (_state.value.selectedTypeId == typeId && folderId == null &&
                selectedFiltersOf(sort).isEmpty()
            ) {
                _state.update { it.copy(pageCount = maxOf(it.pageCount, feed.pageCount, 1)) }
            }
            scheduleSnapshotSave()
        }
    }

    /** 有推荐数据但源没给推荐分类时补一个「精选」 */
    private fun classesOf(
        sorts: List<MovieSort.SortData> = sortDataList,
        videos: List<Movie.Video> = recommend,
    ): List<CategoryItem> {
        val classes = ArrayList<CategoryItem>(sorts.size + 1)
        if (videos.isNotEmpty() && sorts.none { it.name == "推荐" || it.name == "精选" }) {
            classes.add(CategoryItem(RECOMMEND_TYPE_ID, "精选"))
        }
        // 源可能返回重复分类 id：同 id 只留第一个，选中态/切分类按 id 找才不串
        val seen = classes.mapTo(HashSet()) { it.id }
        sorts.forEach { if (seen.add(it.id)) classes.add(CategoryItem(it.id, it.name)) }
        return classes
    }

    /** 没有快照可用：清空成加载态，等首页接口 */
    private fun resetForSource(key: String, name: String, style: String?, sites: List<SiteItem>) {
        sortDataList = emptyList()
        declaredStyle = parseSourceStyle(style)
        levelStack.clear()
        folderId = null
        folderSourceKey = ""
        recommend = emptyList()
        categoryCache.clear()
        staleFeeds.clear()
        shownSnapshot = null
        shownSnapshotFingerprint = ""
        sortsValidatedAt = 0L
        recommendValidatedAt = 0L
        _state.update {
            it.copy(
                phase = LoadPhase.Loading,
                message = "",
                sites = sites,
                canManageSites = canManageCustomSites(),
                sourceKey = key,
                sourceName = name,
                apiLogo = gateway.logo(),
                sourceStyle = parseSourceStyle(style),
                displayStyle = styleOf(key),
                manualStyle = manualStyleOf(key),
                classes = emptyList(),
                selectedTypeId = "",
                canGoBack = false,
                filters = emptyList(),
                selectedFilters = emptyMap(),
                showFilters = showFiltersOf(key),
                items = emptyList(),
                recommend = emptyList(),
                listPhase = LoadPhase.Loading,
                listMessage = "",
                page = 1,
                pageCount = 1,
                loadingMore = false,
                fromSnapshot = false,
            )
        }
    }

    /** 冷启动：按接口找最近一次的快照先铺出来 */
    private suspend fun showLatestSnapshot() {
        if (!CachePrefs.homeInstant) return
        val apiUrl = Prefs.get(PrefsConfig.API_URL, "")
        if (apiUrl.isBlank()) return
        // ViewModel 创建时已经铺上预读的快照了，不用再读
        if (shownSnapshot == snapshotIdOf(apiUrl, _state.value.sourceKey) && _state.value.phase == LoadPhase.Ready) return
        // Application 阶段已经开始预读，这里只是等它读完（没有预读才现读）
        val snapshot = withContext(Dispatchers.IO) { runCatching { HomeSnapshotStore.takePrefetched(apiUrl) }.getOrNull() } ?: return
        if (apiUrl != Prefs.get(PrefsConfig.API_URL, "")) return
        com.github.tvbox.osc.mobile.ui.UiTimingLog.log {
            "snapshotLateApply itemsPhase=${_state.value.phase}"
        }
        applySnapshot(snapshot, emptyList())
    }

    /**
     * 把快照铺成一个可用的首页：分类、精选、首个分类的列表都有，各分类第一页进 [staleFeeds]。
     * 接口没就绪前点别的分类照样秒出（[loadListRequest] 先用 staleFeeds），就绪后逐个换成最新。
     */
    private fun applySnapshot(snapshot: HomeSnapshotStore.Snapshot, sites: List<SiteItem>): Boolean {
        if (snapshot.sorts.isEmpty() && snapshot.recommend.isEmpty()) return false
        sortDataList = snapshot.sorts
        declaredStyle = parseSourceStyle(snapshot.sourceStyle)
        levelStack.clear()
        folderId = null
        folderSourceKey = ""
        recommend = snapshot.recommend
        categoryCache.clear()
        staleFeeds.clear()
        snapshot.feeds.forEach { (typeId, feed) ->
            staleFeeds[cacheKeyOf(typeId, emptyMap())] =
                Feed(1, maxOf(feed.pageCount, 1), feed.limit, feed.videos, feed.videos.size)
        }
        val classes = classesOf()
        if (classes.isEmpty()) return false
        val first = classes.first().id
        val firstFeed = staleFeeds[cacheKeyOf(first, emptyMap())]
        // 条目兜底站源直接传快照的，不先写一版 state 再改：快照落屏只发
        // 一次状态（分类/列表/比例/筛选同帧到位），网格不会先按旧比例
        // 排一帧、再因 sourceStyle 变化整格重挂、封面重请求。
        val items = (if (first == RECOMMEND_TYPE_ID) recommend else firstFeed?.videos.orEmpty())
            .map { it.toVodItem(snapshot.sourceKey) }
        val recommendItems = recommend.map { it.toVodItem(snapshot.sourceKey) }
        val firstSort = sortDataList.firstOrNull { it.id == first }
        _state.update {
            it.copy(
                phase = LoadPhase.Ready,
                message = "",
                sites = sites,
                canManageSites = canManageCustomSites(snapshot.apiUrl),
                sourceKey = snapshot.sourceKey,
                sourceName = snapshot.sourceName,
                apiLogo = snapshot.apiLogo,
                displayStyle = styleOf(snapshot.sourceKey),
                manualStyle = manualStyleOf(snapshot.sourceKey),
                classes = classes,
                selectedTypeId = first,
                canGoBack = false,
                sourceStyle = listStyle(items, first),
                filters = filterGroupsOf(firstSort),
                selectedFilters = selectedFiltersOf(firstSort),
                showFilters = showFiltersOf(snapshot.sourceKey),
                items = items,
                recommend = recommendItems,
                listPhase = if (items.isEmpty()) LoadPhase.Loading else LoadPhase.Ready,
                listMessage = "",
                page = 1,
                pageCount = if (first == RECOMMEND_TYPE_ID) 1 else maxOf(firstFeed?.pageCount ?: 1, 1),
                loadingMore = false,
                refreshing = false,
                fromSnapshot = true,
            )
        }
        shownSnapshot = snapshotIdOf(snapshot.apiUrl, snapshot.sourceKey)
        shownSnapshotSavedAt = snapshot.savedAt
        shownSnapshotFingerprint = snapshot.sourceFingerprint
        sortsValidatedAt = if (snapshot.sortsAt > 0) snapshot.sortsAt else snapshot.savedAt
        recommendValidatedAt = snapshot.recommendAt
        markInstant()
        return true
    }

    private fun snapshotIdOf(apiUrl: String, sourceKey: String) = "$apiUrl|$sourceKey"

    /** 联网失败只结束启动等待，已经恢复的当前接口快照继续可见。 */
    private fun keepSnapshot(apiUrl: String): Boolean {
        val current = _state.value
        if (current.phase != LoadPhase.Ready || shownSnapshot != snapshotIdOf(apiUrl, current.sourceKey)) return false
        _state.update { it.copy(fromSnapshot = false, refreshing = false, loadingMore = false) }
        if (!staleNoticeShown && localConfigRefreshMessage == null) {
            staleNoticeShown = true
            _actionMessage.value = "首页暂未更新，已保留上次的内容"
        }
        return true
    }

    /**
     * 首页有新内容就记一份快照：分类、精选、各分类第一页。
     * 连续几次变化（首页、下拉刷新）合并成一次写，写盘在后台。
     */
    private fun scheduleSnapshotSave(preserveSavedAt: Long = 0L) {
        val st = _state.value
        if (!sourcesReady || st.phase != LoadPhase.Ready || st.sourceKey.isEmpty() || loadedApiUrl.isEmpty()) return
        if (sortDataList.isEmpty() && recommend.isEmpty()) return
        val feeds = LinkedHashMap<String, HomeSnapshotStore.Feed>()
        sortDataList.forEach { sort ->
            val feed = cachedFeed(sort.id) ?: return@forEach
            feeds[sort.id] = HomeSnapshotStore.Feed(feed.pageCount, feed.limit, feed.videos.toList())
        }
        val snapshot = HomeSnapshotStore.Snapshot(
            apiUrl = loadedApiUrl,
            sourceKey = st.sourceKey,
            sourceName = st.sourceName,
            sourceStyle = runCatching { gateway.source(st.sourceKey)?.style }.getOrNull().orEmpty(),
            apiLogo = st.apiLogo,
            savedAt = if (preserveSavedAt > 0) preserveSavedAt else System.currentTimeMillis(),
            sorts = sortDataList.toList(),
            recommend = recommend.toList(),
            feeds = feeds,
            sourceFingerprint = gateway.source(st.sourceKey)?.let { fingerprintOf(it) }.orEmpty(),
            sortsAt = sortsValidatedAt,
            recommendAt = recommendValidatedAt,
        )
        val saveKey = snapshotIdOf(snapshot.apiUrl, snapshot.sourceKey)
        snapshotSaveJobs.remove(saveKey)?.cancel()
        snapshotSaveJobs[saveKey] = snapshotIo.launch {
            delay(1500)
            runCatching { HomeSnapshotStore.write(snapshot) }
                .onFailure { android.util.Log.w("HomeVM", "snapshot save failed", it) }
            snapshotSaveJobs.remove(saveKey)
        }
    }

    /** 冷启动计时：快照出现的时间（进程起算） */
    private fun markInstant() {
        if (startupRecorded || instantAtMs >= 0) return
        instantAtMs = sinceProcessStart()
    }

    /** 冷启动计时：最新内容到齐，本次进程只记一次 */
    private fun markLive() {
        if (startupRecorded) return
        startupRecorded = true
        val live = sinceProcessStart()
        runCatching { CacheStats.recordHomeStartup(instantAtMs, live) }
    }

    private fun sinceProcessStart(): Long =
        android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()

    /** 拉当前层第一页或下一页；分类走 sortData，文件夹走条目自己的源 + id */
    private suspend fun loadList(refresh: Boolean, requestedPage: Int? = null, revalidatingSnapshot: Boolean = false) {
        val requestId = ++listRequestId
        try {
            loadListRequest(refresh, requestId, requestedPage, revalidatingSnapshot)
        } finally {
            // 被后面的一次请求顶掉时交给那次收尾，别提前关掉新一代的转圈
            if (requestId == listRequestId) {
                _state.update { it.copy(refreshing = false, listSwitching = false) }
            }
        }
    }

    private suspend fun loadListRequest(refresh: Boolean, requestId: Int, requestedPage: Int?, revalidatingSnapshot: Boolean) {
        // 旧请求不能在新分类已经开始加载后清空新分类的 state。
        if (requestId != listRequestId) return
        val currentFolder = folderId
        val typeId = _state.value.selectedTypeId

        // 快照里有这个分类的第一页：先显示出来，下面照常联网，新的到了再整体替换
        if (refresh && currentFolder == null && typeId != RECOMMEND_TYPE_ID) {
            val staleKey = cacheKeyOf(typeId, emptyMap())
            val staleSort = sortDataList.firstOrNull { it.id == typeId }
            val stale = staleFeeds[staleKey]
            if (staleSort != null && stale != null && selectedFiltersOf(staleSort).isEmpty() && !categoryCache.containsKey(staleKey)) {
                val mapped = stale.videos.map { it.toVodItem(_state.value.sourceKey) }
                if (mapped.isNotEmpty()) {
                    _state.update {
                        it.copy(
                            listPhase = LoadPhase.Ready,
                            listMessage = "",
                            items = keepIfSame(mapped, it.items),
                            sourceStyle = listStyle(mapped),
                            page = 1,
                            pageCount = maxOf(stale.pageCount, 1),
                        )
                    }
                }
            }
        }

        // 筛选 / 下拉刷新 / 快照换新 / 有缓存切分类：只要屏幕上有旧内容就留着，
        // 后台加载新的一页，到了再整体替换，不整页闪成加载圈。
        // 连点分类时 invalidateListRequests 已让旧请求失效，只认最后一次。
        val keepWhileRefreshing = refresh &&
            _state.value.items.isNotEmpty() && _state.value.listPhase == LoadPhase.Ready
        if (refresh && !keepWhileRefreshing) {
            _state.update {
                it.copy(
                    page = 1,
                    pageCount = 1,
                    listPhase = LoadPhase.Loading,
                    listMessage = "",
                    items = emptyList(),
                    listSwitching = false,
                    // 条目样式只属于当前分类，切换分类时不能沿用上一分类的圆形状态。
                    sourceStyle = listStyle(emptyList()),
                )
            }
        } else if (keepWhileRefreshing) {
            // 下拉刷新已有自己的指示器；切分类/筛选靠 listSwitching 显示顶部小指示+网格变淡
            // 快照再验证是后台换新，不亮刷新指示；用户主动切分类/筛选才亮
            _state.update { it.copy(listSwitching = !it.refreshing && !revalidatingSnapshot) }
        }

        // 精选直接用首页带的推荐，没有分页
        if (currentFolder == null && typeId == RECOMMEND_TYPE_ID) {
            if (requestId != listRequestId) return
            val mapped = recommend.map { it.toVodItem(_state.value.sourceKey) }
            _state.update {
                it.copy(
                    listPhase = if (mapped.isEmpty()) LoadPhase.Empty else LoadPhase.Ready,
                    // 内容没变就不换列表：网格不重建，封面不重新请求
                    items = keepIfSame(mapped, it.items),
                    sourceStyle = listStyle(mapped),
                    page = 1,
                    pageCount = 1,
                )
            }
            return
        }

        val sortData = if (currentFolder == null) sortDataList.firstOrNull { it.id == typeId } else null
        if (currentFolder == null && sortData == null) {
            _state.update { it.copy(listPhase = LoadPhase.Error, listMessage = "这个分类已经不存在了") }
            return
        }

        val filters = selectedFiltersOf(sortData)
        val cacheKey = cacheKeyOf(typeId, filters)

        if (sortData != null && refresh && filters.isEmpty()) {
            // 不联网时长内的快照旧页直接当缓存命中：切分类不绕过零流量。
            // 手动下拉刷新已先删掉 staleFeeds，不受影响；够旧照常联网换新。
            val snapshotAgeMs = System.currentTimeMillis() - shownSnapshotSavedAt
            val cached = categoryCache[cacheKey]
                ?: staleFeeds[cacheKey]?.takeIf {
                    it.videos.isNotEmpty() && HomeSnapshotPolicy.withinWindow(snapshotAgeMs, CachePrefs.snapshotQuietMs)
                }
            if (cached != null) {
                if (requestId != listRequestId) return
                val mapped = cached.videos.map { it.toVodItem(_state.value.sourceKey) }
                android.util.Log.i(
                    "HomeVM/list",
                    "cache hit type=$typeId page=${cached.page}/${cached.pageCount} videos=${mapped.size}",
                )
                _state.update {
                    it.copy(
                        listPhase = if (mapped.isEmpty()) LoadPhase.Empty else LoadPhase.Ready,
                        items = mapped,
                        sourceStyle = listStyle(mapped),
                        page = cached.page,
                        pageCount = maxOf(cached.pageCount, 1),
                    )
                }
                // 缓存第一页本身不足一页时，直接补下一页，避免切回分类后要等滚动监听重新触发。
                val shouldFillCachedPage = cached.page == 1 &&
                    cached.limit in 1..MaxTrustedPageSize &&
                    cached.lastPageSize < cached.limit &&
                    cached.page < cached.pageCount
                if (shouldFillCachedPage) {
                    loadMoreInternal()
                }
                return
            }
        }

        if (!sourcesReady) {
            // 接口还没就绪：有快照的已经铺上了，没有的先转圈，loadHome 就绪后会重拉当前分类
            if (!keepWhileRefreshing) _state.update { it.copy(listPhase = LoadPhase.Loading) }
            return
        }

        // 补页使用调用方锁定的页码；不要先把 page 写进 state，再等请求回来。
        // 请求被取消/失败时，state 仍保持最后一页，下一次会重试正确的页码。
        val page = if (refresh) 1 else (requestedPage ?: _state.value.page)
        // 源里抛异常也算这一次请求失败，别把 listPhase 留在 Loading
        val movie = try {
            when {
                currentFolder != null -> fetchFolderList(folderSourceKey, currentFolder, page) { requestId == listRequestId }
                sortData != null -> fetchList(sortData, page) { requestId == listRequestId }
                else -> null
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.w("HomeVM", "list request failed", e)
            null
        }
        if (requestId != listRequestId) return

        if (movie == null) {
            if (refresh && keepWhileRefreshing) {
                // Failed background revalidation of one category does not invalidate the homepage.
                if (!revalidatingSnapshot) _actionMessage.value = "分类加载失败，已保留上次的内容，再点一次分类重试"
            } else if (refresh) {
                _state.update { it.copy(listPhase = LoadPhase.Error, listMessage = "分类内容加载失败") }
            } else {
                // 补页失败不判到底：pageCount 原样保留，滑到底部还能重试同一页；
                // 已经出来的条目留着，只给一句轻提示说明为什么没续上
                _state.update {
                    it.copy(
                        listPhase = if (it.items.isEmpty()) LoadPhase.Empty else LoadPhase.Ready,
                    )
                }
                if (_state.value.items.isNotEmpty()) {
                    _actionMessage.value = "下一页加载失败，滑到底部重试"
                }
            }
            return
        }

        val loadedPage = loadedPageOf(if (movie.page > 0) movie.page else 0, page)
        val videos = movie.videoList.orEmpty()
        val feed = Feed(
            page = loadedPage,
            pageCount = pageCountOf(movie.pagecount, loadedPage, videos.isEmpty()),
            limit = movie.pagesize,
            videos = videos,
            lastPageSize = videos.size,
        )
        if (sortData != null && refresh && filters.isEmpty()) {
            putCategoryCache(cacheKey, feed)
            staleFeeds.remove(cacheKey)
            scheduleSnapshotSave()
        }

        if (refresh) {
            val mapped = feed.videos.map { it.toVodItem(_state.value.sourceKey) }
            _state.update {
                it.copy(
                    listPhase = if (feed.videos.isEmpty()) LoadPhase.Empty else LoadPhase.Ready,
                    // 再验证回来内容和快照一模一样就不换列表：不闪，封面不重新请求跑流量
                    items = keepIfSame(mapped, it.items),
                    sourceStyle = listStyle(mapped),
                    page = feed.page,
                    pageCount = maxOf(feed.pageCount, 1),
                )
            }
            // 不满一屏又还有下一页时列表滚不动，主动补一页；limit 是假值时不补
            if (requestId == listRequestId && mapped.isNotEmpty() && feed.limit in 1..MaxTrustedPageSize &&
                feed.videos.size < feed.limit && feed.page < feed.pageCount
            ) {
                loadMoreInternal()
            }
        } else {
            val previous = _state.value.items
            val merged = mergeVodItems(previous, feed.videos.map { it.toVodItem(_state.value.sourceKey) })
            // 源重复返回同一页时，当前列表和切回分类使用的缓存都记为已到底。
            val pageCount = if (merged.size == previous.size) feed.page else feed.pageCount
            android.util.Log.i(
                "HomeVM/list",
                "page merged type=$typeId page=${feed.page}/$pageCount previous=${previous.size} incoming=${feed.videos.size} total=${merged.size}",
            )
            if (sortData != null && filters.isEmpty()) {
                // 冷启动快照铺屏后直接补页时第一页只在 staleFeeds，
                // categoryCache 还是空的：两层都看，合并保存，
                // 否则缓存只剩第 2 页、切回只剩第 2 页还当第一页存快照。
                val cached = cachedFeed(cacheKey)
                val cachedVideos = mergeCategoryVideos(cached?.videos.orEmpty(), feed.videos)
                if (cachedVideos.size > MaxCachedVideosPerCategory) {
                    // 合并页数太多：整条缓存放掉，切回该分类重新拉第一页，
                    // 不截断列表（截断后 page 与条数对不上，补页会跳页）。
                    // 屏幕上的 state.items 不受影响，当前滚动不丢。
                    categoryCache.remove(cacheKey)
                    staleFeeds.remove(cacheKey)
                } else {
                    staleFeeds.remove(cacheKey)
                    putCategoryCache(cacheKey, Feed(
                        page = feed.page,
                        pageCount = pageCount,
                        limit = feed.limit.takeIf { it > 0 } ?: cached?.limit ?: 0,
                        videos = cachedVideos,
                        lastPageSize = feed.lastPageSize,
                    ))
                }
            }
            _state.update {
                it.copy(
                    listPhase = if (merged.isEmpty()) LoadPhase.Empty else LoadPhase.Ready,
                    items = merged,
                    page = feed.page,
                    pageCount = pageCount,
                )
            }
        }
    }

    /** 精选没有分页：下拉时按当前站源重拉一次首页推荐 */
    private suspend fun reloadRecommend() {
        val requestId = ++listRequestId
        val bean = gateway.homeSourceBean()
        if (bean.key.isBlank()) {
            _state.update { it.copy(refreshing = false) }
            return
        }
        try {
            // 首页内容按站源缓存，不清掉就一直拿到上次那份
            gateway.clearCategoriesCache(bean.key)
            val xml = gateway.categories(bean.key)
            if (requestId != listRequestId) return
            if (xml == null || xml.requestFailed || xml.recommendFailed ||
                (xml.classes?.sortList.isNullOrEmpty() && homeVideosOf(xml).isEmpty() && recommend.isNotEmpty())) {
                _actionMessage.value = "精选刷新失败，已保留上次的内容"
                return
            }
            recommend = homeVideosOf(xml)
            // 下拉重拉已清排序缓存、是真联网：推荐确认时间续到现在，空推荐也算确认；
            // 万一仍命中播种/旧缓存，按同一口径不误续。
            recommendValidatedAt = HomeSnapshotPolicy.validatedAtAfterHome(
                xml.seeded, xml.cachedAtMs, System.currentTimeMillis(), recommendValidatedAt,
            )
            val mapped = recommend.map { it.toVodItem(_state.value.sourceKey) }
            scheduleSnapshotSave()
            _state.update {
                it.copy(
                    listPhase = if (mapped.isEmpty()) LoadPhase.Empty else LoadPhase.Ready,
                    items = keepIfSame(mapped, it.items),
                    recommend = keepIfSame(mapped, it.recommend),
                    sourceStyle = listStyle(mapped),
                    page = 1,
                    pageCount = 1,
                )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("HomeVM", "recommend reload failed", e)
            if (requestId == listRequestId) _actionMessage.value = "精选刷新失败，已保留上次的内容"
        } finally {
            if (requestId == listRequestId) {
                _state.update { it.copy(refreshing = false, listSwitching = false) }
            }
        }
    }

    private suspend fun loadMoreInternal() {
        while (true) {
            if (!loadMoreMutex.tryLock()) {
                // 旧分类补页还在飞时切到新分类，新分类不满一屏的主动补页
                // 会撞上互斥。直接丢弃的话旧补页收尾后没人再触发（列表
                // 条数没变，末尾监听不重跑），新分类停在第一页滚不动。
                // 记下待补代次，持锁的那次释放后在下面消费重试。
                pendingLoadMore.mark(listGeneration)
                return
            }
            try {
                if (!loadingMore) {
                    val generation = listGeneration
                    val snapshot = _state.value
                    if (!snapshot.loadingMore && snapshot.page < snapshot.pageCount) {
                        val nextPage = snapshot.page + 1
                        loadingMore = true
                        _state.update { it.copy(loadingMore = true) }
                        try {
                            loadList(refresh = false, requestedPage = nextPage)
                        } finally {
                            if (generation == listGeneration) {
                                loadingMore = false
                                _state.update { it.copy(loadingMore = false) }
                            }
                        }
                    }
                }
            } finally {
                loadMoreMutex.unlock()
            }
            // 释放锁后消费待补标记：代次仍是当前列表才补（期间又切了
            // 分类、且新分类没再记标记，旧标记直接作废）。consume 即
            // 清除，每批标记最多多补一页，不会自循环；补页后仍不满屏的
            // 续补仍靠末尾监听/下一次主动补页触发，这里不做无限续补。
            // 消费与重试之间无挂起点，不会被切分类插队顶掉刷新请求。
            if (!pendingLoadMore.consume(listGeneration)) return
        }
    }

    private suspend fun fetchList(
        sortData: MovieSort.SortData,
        page: Int,
        stillValid: () -> Boolean = { true },
    ): Movie? = listMutex.withLock {
        // 排队期间用户已切分类/刷新：旧请求直接跳过，不真发网络请求占通道
        if (!stillValid()) return@withLock null
        // 快照秒开后立刻点分类时 jar 可能还在后台装：先等闸门，别让等待吃掉分类超时
        awaitJarIfNeeded(_state.value.sourceKey)
        if (!stillValid()) return@withLock null
        gateway.list(sortData, page, _state.value.sourceKey)?.movie
    }

    /** 文件夹按条目自己的站源和 id 拉，不能拿首页分类的 sortData 去问 */
    private suspend fun fetchFolderList(
        sourceKey: String,
        id: String,
        page: Int,
        stillValid: () -> Boolean = { true },
    ): Movie? = listMutex.withLock {
        if (!stillValid()) return@withLock null
        awaitJarIfNeeded(sourceKey)
        if (!stillValid()) return@withLock null
        gateway.list(sourceKey, id, page, emptyMap())?.movie
    }

    private fun applyFilters(typeId: String) {
        val sortData = sortDataList.firstOrNull { it.id == typeId }
        _state.update {
            it.copy(filters = filterGroupsOf(sortData), selectedFilters = selectedFiltersOf(sortData))
        }
    }

    /** 接口里给源配了 hide:1 的不进首页源列表；正在用的那个例外，不然弹窗里选不中当前源 */
    private fun sitesOf(): List<SiteItem> {
        val activeKey = gateway.homeSourceBean().key
        return gateway.switchSources()
            .filter { it.hide != 1 || it.key == activeKey }
            .map { SiteItem(it.key, it.name, it.isSearchable()) }
    }

    private fun selectedFiltersOf(sortData: MovieSort.SortData?): Map<String, String> {
        val raw = sortData?.filterSelect ?: return emptyMap()
        val out = HashMap<String, String>()
        raw.forEach { (key, value) -> if (!value.isNullOrEmpty()) out[key] = value }
        return out
    }

    private fun filterGroupsOf(sortData: MovieSort.SortData?): List<FilterGroup> {
        // 部分源会给出重复的筛选 key（如 cate_id），Compose 的 key 会崩；同 key 合并选项
        val merged = LinkedHashMap<String, FilterGroup>()
        sortData?.filters.orEmpty().forEach { filter ->
            val key = filter.key.orEmpty()
            if (key.isEmpty()) return@forEach
            val options = filter.values.orEmpty()
                .map { (name, value) -> FilterOption(name, value) }
                .distinctBy { it.value }
            val existing = merged[key]
            merged[key] = if (existing == null) {
                FilterGroup(key, filter.name.orEmpty(), options)
            } else {
                existing.copy(
                    name = existing.name.ifEmpty { filter.name.orEmpty() },
                    options = (existing.options + options).distinctBy { it.value },
                )
            }
        }
        return merged.values.toList()
    }

    private fun cacheKeyOf(typeId: String, filters: Map<String, String>): String =
        if (filters.isEmpty()) typeId else "$typeId:${filters.toSortedMap()}"

    private fun homeVideosOf(xml: AbsSortXml): List<Movie.Video> {
        val merged = ArrayList<Movie.Video>()
        xml.videoList?.let(merged::addAll)
        xml.list?.videoList?.let(merged::addAll)
        return merged.distinctBy { it.id }
    }

    /** 按当前分类读取 class.style；条目 style 只作为该分类的兜底。 */
    private fun categoryStyle(typeId: String, items: List<VodItem> = emptyList()): VodStyle? {
        val raw = sortDataList.firstOrNull { it.id == typeId }?.style
        return parseSourceStyle(raw) ?: items.firstOrNull { it.style != null }?.style
    }

    /** 当前层的样式按三级取：首条目 style → 站源 style → 分类 style；不吃上一层文件夹的样式。
     *  [typeId] 缺省读当前选中分类；快照落屏时新分类还没写进 state，显式传。 */
    private fun listStyle(items: List<VodItem>, typeId: String = _state.value.selectedTypeId): VodStyle? =
        items.firstOrNull()?.style
            ?: declaredStyle
            ?: categoryStyle(typeId, items)

    private fun showFiltersKey(sourceKey: String) = PrefsKeys.showFilters(sourceKey)

    private fun displayStyleKey(sourceKey: String) = PrefsKeys.displayStyle(sourceKey)
    private fun styleOf(sourceKey: String): ListDisplayStyle =
        ListDisplayStyle.of(Prefs.get(displayStyleKey(sourceKey), "grid"))
    /** 该站源有没有手动切过样式（没切过就让源声明的 style 生效） */
    private fun manualStyleOf(sourceKey: String): Boolean = Prefs.contains(displayStyleKey(sourceKey))

    /** 筛选默认展开，展开状态按站源记住 */
    private fun showFiltersOf(sourceKey: String): Boolean =
        Prefs.get<Boolean>(showFiltersKey(sourceKey), true) ?: true

    /**
     * 配置加载是首页的唯一前置：Python 预热与它并行（缓存配置里有 .py 才热），
     * jar 改后台加载与首页并行——首页源是 py/js/type4 时根本不用等 jar，
     * 是 jar 源时 getCSP 里的闸门会等它装好再取 spider，不会拿到空 Spider。
     */
    private suspend fun initConfig(activity: Activity, useCache: Boolean): Boolean {
        initError = null
        val apiUrl = Prefs.get(PrefsConfig.API_URL, "")
        ApiConfig.get().warmPythonForConfig(apiUrl)
        if (!useCache) {
            try {
                withContext(Dispatchers.IO) {
                    com.github.tvbox.osc.util.LocalConfigSources.find(activity, apiUrl)?.let { source ->
                        com.github.tvbox.osc.mobile.ui.local.LocalConfigImporter(activity).refreshPackage(source.root)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                initError = "本地配置刷新失败，已保留原副本：${failure.message ?: "请重新选择原文件授权"}"
                localConfigRefreshMessage = initError
                _actionMessage.value = initError
                return false
            }
        }
        if (isUnsupportedApiUrl(apiUrl)) {
            initError = UNSUPPORTED_API_MESSAGE
            return false
        }
        if (LocalScriptSourceStore.isAggregate(apiUrl)) {
            val sync = withContext(Dispatchers.IO) { LocalScriptSourceStore.syncDirectory() }
            if (!sync.readable && !LocalScriptSourceStore.hasAllFilesAccess()) {
                // 权限事后被关：聚合目录读不到，明确说清缺什么、去哪开，
                // 别让它一路走到含糊的「接口加载失败」。
                initError = "自定义站源需要开启「所有文件访问」权限才能读取 " +
                    "Shiguang/sources：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问，开启后下拉刷新或重启应用"
                return false
            }
            if (sync.readable && sync.total == 0) {
                initError = "自定义站源目录中暂无可用的 ${com.github.tvbox.osc.mobile.ScriptExtLabel} 站源"
                return false
            }
            // 自定义站源里有 .py：趁同步/读配置的空档把 Python 拉起来。
            if (LocalScriptSourceStore.records().any { it.type == "py" }) {
                ApiConfig.get().warmPythonNow()
            }
        } else if (LocalScriptSourceStore.needsAllFilesAccess(activity, apiUrl) &&
            !LocalScriptSourceStore.hasAllFilesAccess()
        ) {
            initError = "这个本地接口在共享存储里，需要开启「所有文件访问」权限才能读取：" +
                "系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问，开启后下拉刷新或重启应用"
            return false
        }
        if (!loadConfig(activity, useCache)) return false
        // 配置里确认首页源是 .py（首次接入没缓存可嗅时）：现在预热，
        // 与下面的 jar 后台加载和首页铺快照并行。
        if (ApiConfig.get().homeSourceBean.api.orEmpty().contains(".py")) {
            ApiConfig.get().warmPythonNow()
        }
        val spider = ApiConfig.get().spider.orEmpty()
        if (spider.isNotEmpty()) {
            // jar 后台加载，不挡首页；失败提示照常弹，真正用 jar 时闸门等它。
            viewModelScope.launch { loadJar(useCache, spider) }
        }
        return true
    }

    /**
     * 有本地缓存时 ApiConfig 会在调用线程上直接读文件、解析整份配置（大接口几百毫秒），
     * 放在主线程上会把刚铺好的快照首页卡住、图片也回不来，所以挪到 IO 线程。
     */
    private suspend fun loadConfig(activity: Activity, useCache: Boolean): Boolean = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            ApiConfig.get().loadConfig(useCache, object : ApiConfig.LoadConfigCallback {
                override fun success() {
                    if (cont.isActive) cont.resume(true)
                }

                override fun error(msg: String) {
                    initError = msg
                    if (cont.isActive) cont.resume(false)
                }

                override fun notice(msg: String) = Unit
            }, activity)
        }
    }

    /** jar 加载失败也继续 */
    private suspend fun loadJar(useCache: Boolean, spider: String): Boolean =
        suspendCancellableCoroutine { cont ->
            ApiConfig.get().loadJar(useCache, spider, object : ApiConfig.LoadConfigCallback {
                override fun success() {
                    if (cont.isActive) cont.resume(true)
                }

                override fun error(msg: String) {
                    if (cont.isActive) cont.resume(false)
                }

                override fun notice(msg: String) {
                    if (msg.isNotBlank() && localConfigRefreshMessage == null) _actionMessage.value = msg
                }
            })
        }

    private companion object {
        /** 分类缓存淘汰上限：条目数 / 全部条目视频总数 / 单分类合并条数 */
        const val MaxCachedCategories = 12
        const val MaxCachedVideos = 1500
        const val MaxCachedVideosPerCategory = 600

        // 快照不联网时长与自动换新时长在 CachePrefs（存储页可调），这里不再写死

        /** 快照写盘不跟 ViewModel 走：页面关了也要写完 */
        val snapshotIo = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** 冷启动计时只记进程里的第一次首页 */
        @Volatile var startupRecorded = false
        @Volatile var instantAtMs = -1L
    }
}

/**
 * 首页文件夹能不能打开：切分类/筛选在飞（[listSwitching]，旧条目留屏）或
 * 下拉刷新在飞（[refreshing]）时条目与 selectedTypeId 不一致，压栈会串页，
 * 拒绝打开、等落定。纯逻辑，单测钉住。
 */
internal fun homeFolderOpenAllowed(listSwitching: Boolean, refreshing: Boolean): Boolean =
    !listSwitching && !refreshing

/**
 * 补页互斥被占时的待补标记：只记最近一次请求的列表代次。
 * 持锁补页释放后 [consume] 一次——代次仍是当前列表才重试补页，
 * 代次已过期（又切了分类）则作废。消费即清除，同一批标记不会
 * 反复触发；后续请求覆盖旧标记，只认最新代次。
 */
internal class PendingLoadMore {
    private var generation: Int? = null

    @Synchronized
    fun mark(generation: Int) {
        this.generation = generation
    }

    /** 取走标记并判断是否仍属于当前代次；无论结果如何标记都清除。 */
    @Synchronized
    fun consume(currentGeneration: Int): Boolean {
        val marked = generation
        generation = null
        return marked != null && marked == currentGeneration
    }
}
