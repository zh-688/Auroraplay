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

/** 收藏页/历史页的 Room 存储（RoomDataManger + 两个 DAO） */
class LibraryViewModel : ViewModel() {

    private val _state = MutableStateFlow(LibraryUiState())
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()


    private var favoritesObserver: Job? = null
    private var historyObserver: Job? = null
    private var historyGeneration = 0

    // 不在 init 里预加载：根部一启动就建这个 ViewModel，历史/收藏要等用户真进页面
    // 才订阅 Room，避免冷启动时和首页抢数据库与 JSON 解析。入口页各自调用 load*。

    fun loadFavorites(apiUrl: String = RoomDataManger.currentHistoryApi()) {
        // 同接口已有订阅就别重订：重订会让 Room 全量重发一遍。站源名可能后到，单独刷新。
        // 切了接口必须重订，收藏按接口隔离（旧版无 apiUrl 会串台）。
        if (_state.value.favoritesApi == apiUrl && favoritesObserver?.isActive == true) {
            refreshSourceNames()
            return
        }
        favoritesObserver?.cancel()
        if (_state.value.favoritesApi != apiUrl) {
            _state.update { it.copy(favoritesApi = apiUrl, favorites = emptyList(), favoritesLoading = true) }
        }
        favoritesObserver = viewModelScope.launch {
            AppDataManager.get().vodCollectDao.observeAll(apiUrl).asFlow().map { rows ->
                // 历史每次起播/checkpoint 都整行重写，封面地址比收藏的新；
                // 收藏只在点收藏时写一次，签名地址过期后旧图拉不到。
                // 同一条在历史里有更新的地址就借用并写回收藏，不必先进详情。
                val historyPics = AppDataManager.get().vodRecordDao.getAll(apiUrl, Int.MAX_VALUE)
                    .associate { (it.sourceKey to it.vodId) to it.pic }
                rows.map { row ->
                    val fresh = historyPics[row.sourceKey to row.vodId]
                    if (!fresh.isNullOrBlank() && fresh != row.pic) {
                        RoomDataManger.refreshVodCollectPic(apiUrl, row.sourceKey, row.vodId, fresh)
                        row.pic = fresh
                    }
                    row.toItem()
                }
            }
                .distinctUntilChanged()
                .flowOn(Dispatchers.IO).collect { list ->
                    if (_state.value.favoritesApi == apiUrl) {
                        _state.update { it.copy(favorites = list, favoritesLoading = false) }
                    }
                }
        }
    }

    fun loadHistory(apiUrl: String = RoomDataManger.currentHistoryApi()) {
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
                // 历史已列化：整表重发也只是字段拷贝，不再逐条解析 JSON，
                // 旧的增量解析缓存随 dataJson 一起删除。
                records.mapNotNull { record ->
                    if (record.name.isNullOrBlank()) return@mapNotNull null
                    HistoryItem(
                        apiUrl,
                        RoomDataManger.toVodInfo(record),
                        record.updateTime,
                        ApiConfig.get().getSource(record.sourceKey)?.name,
                    )
                }
            }.flowOn(Dispatchers.IO).collect { items ->
                // 切接口后旧订阅的迟到结果不能覆盖新接口
                if (generation != historyGeneration) return@collect
                _state.update { state ->
                    if (!state.historyLoading && state.history == items) state
                    else state.copy(history = items, historyLoading = false)
                }
            }
        }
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
        viewModelScope.launch(Dispatchers.IO) {
            RoomDataManger.deleteVodCollectAll()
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
