package com.github.tvbox.osc.mobile.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.cache.VodCollect
import com.github.tvbox.osc.data.AppDataManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 收藏条目，对应 VodCollect 表（apiUrl 隔离接口，同名站源跨接口不串台） */
data class FavoriteItem(
    val apiUrl: String,
    val vodId: String,
    val sourceKey: String,
    val name: String,
    val pic: String,
    val updateTime: Long,
    val sourceName: String?,
) {
    val vodItem: VodItem
        get() = VodItem(
            id = vodId,
            name = name,
            pic = pic,
            note = "",
            year = 0,
            type = "",
            area = "",
            sourceKey = sourceKey,
            tag = "",
        )
}

/** 历史条目：VodInfo 全量在手（删除/续播定位都要用），time 取 VodRecord.updateTime */
data class HistoryItem(
    val historyApi: String,
    val vodInfo: VodInfo,
    val updateTime: Long,
    val sourceName: String?,
) {
    val hasProgress: Boolean
        get() = vodInfo.playPosition > 0 && vodInfo.totalDuration > 0
    val progressRatio: Float
        get() = if (hasProgress) (vodInfo.playPosition.toFloat() / vodInfo.totalDuration).coerceIn(0f, 1f) else 0f
    val episodeName: String?
        get() = vodInfo.seriesMap?.get(vodInfo.playFlag)?.getOrNull(vodInfo.playIndex)?.name

    /**
     * 「看到的第几集」：供历史卡片展示。
     * seriesMap 不落库，优先用 saveHistory 快照的 watchedEpisodeName，其次现算 episodeName，
     * 再退回片源备注 note；全空时返回 null（卡片不显示这一行）。
     */
    val watchedText: String?
        get() = listOf(vodInfo.watchedEpisodeName, episodeName, vodInfo.note)
            .firstOrNull { !it.isNullOrBlank() }?.trim()
    val vodItem: VodItem
        get() = VodItem(
            id = vodInfo.id.orEmpty(),
            name = vodInfo.name.orEmpty(),
            pic = vodInfo.pic.orEmpty(),
            note = vodInfo.note.orEmpty(),
            year = vodInfo.year,
            type = vodInfo.type.orEmpty(),
            area = vodInfo.area.orEmpty(),
            sourceKey = vodInfo.sourceKey.orEmpty(),
            tag = "",
        )
}

data class LibraryUiState(
    val favorites: List<FavoriteItem> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val favoritesLoading: Boolean = true,
    val historyLoading: Boolean = true,
    val historyApi: String? = null,
    val favoritesApi: String? = null,
    val totalWatchedMs: Long = 0L,
    /** 每部剧看了多久：WatchTimeStore.vodKey -> 毫秒 */
    val watchedByVod: Map<String, Long> = emptyMap(),
)

/**
 * 空闲预读结果落状态：null 表示这一边没查/不该覆盖。
 * 用户已经进过对应页面时以页面订阅为准，预读的旧快照不能盖掉新数据；
 * 接口已切走时同样不落，避免把旧接口列表塞回当前状态。
 */
internal fun LibraryUiState.applyLibraryPreload(
    apiUrl: String,
    favorites: List<FavoriteItem>?,
    history: List<HistoryItem>?,
    totalWatchedMs: Long,
    watchedByVod: Map<String, Long>,
    favoritesLoadStarted: Boolean,
    historyLoadStarted: Boolean,
): LibraryUiState {
    var next = this
    if (favorites != null && !favoritesLoadStarted &&
        (next.favoritesApi == null || next.favoritesApi == apiUrl)
    ) {
        next = next.copy(favoritesApi = apiUrl, favorites = favorites, favoritesLoading = false)
    }
    if (history != null && !historyLoadStarted &&
        (next.historyApi == null || next.historyApi == apiUrl)
    ) {
        next = next.copy(
            historyApi = apiUrl,
            history = history,
            historyLoading = false,
            totalWatchedMs = totalWatchedMs,
            watchedByVod = watchedByVod,
        )
    }
    return next
}

/**
 * 收藏订阅是否需要（重新）建立：同接口且订阅还活着就不重订（Room 会
 * 全量重发一遍）；离开收藏页 pauseFavorites 取消订阅后 observer 已空，
 * 回页 loadFavorites 靠这里判定重订；切接口也必须重订（按接口隔离）。
 */
internal fun favoritesNeedsResubscribe(
    currentApi: String?,
    requestedApi: String,
    observerActive: Boolean,
): Boolean = currentApi != requestedApi || !observerActive

/** 收藏页/历史页的 Room 存储（RoomDataManger + 两个 DAO） */
class LibraryViewModel : ViewModel() {

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()


    private var favoritesObserver: Job? = null
    private var historyObserver: Job? = null
    private var preloadJob: Job? = null
    private var historyGeneration = 0
    @Volatile private var favoritesLoadStarted = false
    @Volatile private var historyLoadStarted = false

    // 不在 init 里预加载：根部首帧后空闲时才一次性预读历史/收藏（见 preloadLibrary），
    // 不和冷启动抢数据库；进页面后仍走各自的 Room 订阅拿最新数据。

    /**
     * 首页首帧后空闲预读：一次性查当前接口的历史与收藏表并落状态，
     * 首次点进历史/收藏时第一帧就是最终空/有状态，顶部工具不再闪。
     * 只查一次、不常驻订阅：历史离开页面停订阅的优化不变，播放 checkpoint
     * 不会因为预读在后台整表重发。用户已进过哪边，哪边就不覆盖。
     */
    fun preloadLibrary(apiUrl: String = RoomDataManger.currentHistoryApi()) {
        if (preloadJob?.isActive == true) return
        if (favoritesLoadStarted && historyLoadStarted) return
        val generation = historyGeneration
        preloadJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val needFavorites = !favoritesLoadStarted
                val needHistory = !historyLoadStarted
                // 历史行既是历史列表，也是收藏封面借新地址的来源，只查一次。
                val records = if (needHistory || needFavorites) {
                    AppDataManager.get().vodRecordDao.getAll(apiUrl, Int.MAX_VALUE).orEmpty()
                } else emptyList()
                val favorites = if (needFavorites) {
                    val rows = AppDataManager.get().vodCollectDao.getAll(apiUrl).orEmpty()
                    mapFavorites(apiUrl, rows, records)
                } else null
                val history = if (needHistory && generation == historyGeneration) {
                    mapHistory(apiUrl, records)
                } else null
                var total = 0L
                var perVod: Map<String, Long> = emptyMap()
                if (history != null) {
                    WatchTimeStore.initialize(App.getInstance())
                    total = WatchTimeStore.totalWatchedMs(apiUrl).value
                    perVod = WatchTimeStore.vodWatchedMs(apiUrl).value
                }
                _state.update { state ->
                    state.applyLibraryPreload(
                        apiUrl = apiUrl,
                        favorites = favorites,
                        history = history,
                        totalWatchedMs = total,
                        watchedByVod = perVod,
                        favoritesLoadStarted = favoritesLoadStarted,
                        historyLoadStarted = historyLoadStarted || generation != historyGeneration,
                    )
                }
            }
            // 预读失败不报错：进页面时 load* 订阅照常加载，只是回到旧的首次闪。
        }
    }

    /** 收藏行映射：历史里有更新的封面地址就借用并写回，签名过期旧图也能显示。 */
    private fun mapFavorites(
        apiUrl: String,
        rows: List<VodCollect>,
        historyRecords: List<com.github.tvbox.osc.cache.VodRecord>,
    ): List<FavoriteItem> {
        val historyPics = historyRecords.associate { (it.sourceKey to it.vodId) to it.pic }
        return rows.map { row ->
            val fresh = historyPics[row.sourceKey to row.vodId]
            if (!fresh.isNullOrBlank() && fresh != row.pic) {
                RoomDataManger.refreshVodCollectPic(apiUrl, row.sourceKey, row.vodId, fresh)
                row.pic = fresh
            }
            row.toItem()
        }
    }

    private fun mapHistory(
        apiUrl: String,
        records: List<com.github.tvbox.osc.cache.VodRecord>,
    ): List<HistoryItem> = records.mapNotNull { record ->
        if (record.name.isNullOrBlank()) return@mapNotNull null
        HistoryItem(
            apiUrl,
            RoomDataManger.toVodInfo(record),
            record.updateTime,
            ApiConfig.get().getSource(record.sourceKey)?.name,
        )
    }

    fun loadFavorites(apiUrl: String = RoomDataManger.currentHistoryApi()) {
        favoritesLoadStarted = true
        // 同接口已有订阅就别重订：重订会让 Room 全量重发一遍。站源名可能后到，单独刷新。
        // 切了接口必须重订，收藏按接口隔离（旧版无 apiUrl 会串台）。
        if (!favoritesNeedsResubscribe(_state.value.favoritesApi, apiUrl, favoritesObserver?.isActive == true)) {
            refreshSourceNames()
            return
        }
        favoritesObserver?.cancel()
        if (_state.value.favoritesApi != apiUrl) {
            _state.update { it.copy(favoritesApi = apiUrl, favorites = emptyList(), favoritesLoading = true) }
        }
        favoritesObserver = viewModelScope.launch {
            AppDataManager.get().vodCollectDao.observeAll(apiUrl).asFlow().map { rows ->
                val records = AppDataManager.get().vodRecordDao.getAll(apiUrl, Int.MAX_VALUE).orEmpty()
                mapFavorites(apiUrl, rows, records)
            }
                .distinctUntilChanged()
                .flowOn(Dispatchers.IO).collect { list ->
                    if (_state.value.favoritesApi == apiUrl) {
                        _state.update { it.copy(favorites = list, favoritesLoading = false) }
                    }
                }
        }
        // 预读落状态时站源列表可能还没到，站源名是空的；进页先补名再等订阅新数据。
        refreshSourceNames()
    }

    fun loadHistory(apiUrl: String = RoomDataManger.currentHistoryApi()) {
        historyLoadStarted = true
        if (_state.value.historyApi == apiUrl && historyObserver?.isActive == true) {
            refreshSourceNames()
            return
        }
        historyObserver?.cancel()
        val generation = ++historyGeneration
        if (_state.value.historyApi != apiUrl) {
            _state.update { it.copy(historyApi = apiUrl, history = emptyList(), historyLoading = true, totalWatchedMs = 0, watchedByVod = emptyMap()) }
        }
        historyObserver = viewModelScope.launch {
            launch {
                WatchTimeStore.initialize(App.getInstance())
                launch {
                    WatchTimeStore.totalWatchedMs(apiUrl).collect { total ->
                        if (generation == historyGeneration) {
                            _state.update { it.copy(totalWatchedMs = total) }
                        }
                    }
                }
                WatchTimeStore.vodWatchedMs(apiUrl).collect { perVod ->
                    if (generation == historyGeneration) {
                        _state.update { it.copy(watchedByVod = perVod) }
                    }
                }
            }
            AppDataManager.get().vodRecordDao.observeHistory(apiUrl).asFlow().map { records ->
                // 历史已列化：整表重发也只是字段拷贝，不再逐条解析 JSON。
                mapHistory(apiUrl, records)
            }.flowOn(Dispatchers.IO).collect { items ->
                // 切接口后旧订阅的迟到结果不能覆盖新接口
                if (generation != historyGeneration) return@collect
                _state.update { state ->
                    if (!state.historyLoading && state.history == items) state
                    else state.copy(history = items, historyLoading = false)
                }
            }
        }
        refreshSourceNames()
    }

    /**
     * 历史页离开时停订阅：播放 checkpoint 每 10 秒写一行，不再触发整表
     * 重发。回页由已有 loadHistory 重新订阅（Room 立即发最新一份），
     * 观看时长 StateFlow 重订也拿到最新值。状态保留，回页不闪空。
     */
    fun pauseHistory() {
        historyObserver?.cancel()
        historyObserver = null
        historyGeneration++
    }

    /**
     * 收藏页离开时停订阅（与 pauseHistory 对称）：收藏每次发射都要
     * 全表扫一遍历史借封面（mapFavorites），不停的话在详情页切换
     * 收藏等收藏表写入都会在后台触发整表重查。状态保留，回页
     * 不闪空；回页 loadFavorites 见 observer 已空会重新订阅，Room
     * 立即发最新一份。favoritesLoadStarted 不重置，空闲预读不覆盖。
     */
    fun pauseFavorites() {
        favoritesObserver?.cancel()
        favoritesObserver = null
    }

    /** 站源列表后加载时，已订阅列表里的站源名还是空的；只补名字，不重查 Room、不重解析。 */
    private fun refreshSourceNames() {
        _state.update { state ->
            val favorites = state.favorites.map { item ->
                val name = ApiConfig.get().getSource(item.sourceKey)?.name
                if (name == item.sourceName) item else item.copy(sourceName = name)
            }
            val history = state.history.map { item ->
                val name = ApiConfig.get().getSource(item.vodInfo.sourceKey)?.name
                if (name == item.sourceName) item else item.copy(sourceName = name)
            }
            if (favorites == state.favorites && history == state.history) state
            else state.copy(favorites = favorites, history = history)
        }
    }

    /** 一键清空当前接口的观看统计（累计 + 每部），历史记录本身不动；状态流会自动刷成 0 */
    fun clearWatchStats() {
        val apiUrl = _state.value.historyApi ?: RoomDataManger.currentHistoryApi()
        WatchTimeStore.initialize(App.getInstance())
        WatchTimeStore.clear(apiUrl)
    }

    fun deleteFavorite(item: FavoriteItem) {
        viewModelScope.launch(Dispatchers.IO) {
            RoomDataManger.deleteVodCollect(item.apiUrl, item.sourceKey, item.vodId)
        }
    }

    fun clearFavorites() {
        // 点击时定下接口：异步执行前切了接口也不能清到新接口头上（与 clearHistory 同规则）
        val apiUrl = _state.value.favoritesApi ?: RoomDataManger.currentHistoryApi()
        viewModelScope.launch(Dispatchers.IO) {
            RoomDataManger.deleteVodCollectAll(apiUrl)
        }
    }

    fun deleteHistory(item: HistoryItem) {
        viewModelScope.launch(Dispatchers.IO) {
            AppDataManager.get().vodRecordDao.delete(item.historyApi, item.vodInfo.sourceKey, item.vodInfo.id)
        }
    }

    fun clearHistory() {
        val apiUrl = _state.value.historyApi ?: return
        viewModelScope.launch(Dispatchers.IO) { AppDataManager.get().vodRecordDao.deleteAll(apiUrl) }
    }

    private fun VodCollect.toItem() = FavoriteItem(
        apiUrl = apiUrl.orEmpty(),
        vodId = vodId.orEmpty(),
        sourceKey = sourceKey.orEmpty(),
        name = name.orEmpty(),
        pic = pic.orEmpty(),
        updateTime = updateTime,
        sourceName = ApiConfig.get().getSource(sourceKey)?.name,
    )
}
