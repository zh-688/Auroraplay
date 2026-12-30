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
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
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

/** 收藏条目，对应 VodCollect 表 */
data class FavoriteItem(
    val rowId: Int,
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

    /**
     * 历史 JSON 的增量解析缓存。播放 checkpoint 每 10 秒只改一行，Room 却会把整表
     * 重新发出；未变化的记录直接复用上次的 HistoryItem，只解析真正变了的那条。
     * VodInfo 在历史页/续播里只读（续播构造时就把需要的字段拷走），复用对象安全。
     */
    private data class CachedHistory(val dataJson: String?, val item: HistoryItem)
    private data class ParsedHistory(val items: List<HistoryItem>, val cache: Map<String, CachedHistory>)

    @Volatile
    private var historyCache: Map<String, CachedHistory> = emptyMap()

    // 不在 init 里预加载：根部一启动就建这个 ViewModel，历史/收藏要等用户真进页面
    // 才订阅 Room，避免冷启动时和首页抢数据库与 JSON 解析。入口页各自调用 load*。

    fun loadFavorites() {
        // 已有订阅就别重订：重订会让 Room 全量重发一遍。站源名可能后到，单独刷新。
        if (favoritesObserver?.isActive == true) {
            refreshSourceNames()
            return
        }
        favoritesObserver = viewModelScope.launch {
            AppDataManager.get().vodCollectDao.observeAll().asFlow().map { rows -> rows.map { it.toItem() } }
                .distinctUntilChanged()
                .flowOn(Dispatchers.IO).collect { list -> _state.update { it.copy(favorites = list, favoritesLoading = false) } }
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
            historyCache = emptyMap()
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
                val previous = historyCache
                val nextCache = HashMap<String, CachedHistory>(records.size)
                val items = records.mapNotNull { record ->
                    val key = "${record.sourceKey}\u0000${record.vodId}"
                    val sourceName = ApiConfig.get().getSource(record.sourceKey)?.name
                    val cached = previous[key]?.takeIf { it.dataJson == record.dataJson }
                    val item = if (cached != null) {
                        if (cached.item.updateTime == record.updateTime && cached.item.sourceName == sourceName) {
                            cached.item
                        } else {
                            cached.item.copy(updateTime = record.updateTime, sourceName = sourceName)
                        }
                    } else {
                        val info = parseVodInfo(record.dataJson) ?: return@mapNotNull null
                        if (info.name.isNullOrBlank()) return@mapNotNull null
                        info.sourceKey = record.sourceKey
                        HistoryItem(apiUrl, info, record.updateTime, sourceName)
                    }
                    nextCache[key] = CachedHistory(record.dataJson, item)
                    item
                }
                ParsedHistory(items, nextCache)
            }.flowOn(Dispatchers.IO).collect { parsed ->
                // 切接口后旧订阅的迟到结果不能覆盖新接口，也不能污染增量缓存
                if (generation != historyGeneration) return@collect
                historyCache = parsed.cache
                _state.update { state ->
                    if (!state.historyLoading && state.history == parsed.items) state
                    else state.copy(history = parsed.items, historyLoading = false)
                }
            }
        }
    }

    /**
     * 历史页离开时停订阅：播放 checkpoint 每 10 秒写一行，不再触发整表
     * 重发+增量解析。回页由已有 loadHistory 重新订阅（Room 立即发最新一份），
     * 观看时长 StateFlow 重订也拿到最新值。状态与增量缓存保留，回页不闪空。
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
            RoomDataManger.deleteVodCollect(item.rowId)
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

    private fun parseVodInfo(json: String?): VodInfo? = runCatching {
        json?.takeIf { it.isNotBlank() }?.let { GSON.fromJson<VodInfo>(it, VOD_INFO_TYPE) }
    }.getOrNull()

    private companion object {
        /** 历史解析共用一份 Gson 与 Type，不随 ViewModel/条目重建 */
        val GSON = Gson()
        val VOD_INFO_TYPE: java.lang.reflect.Type = object : TypeToken<VodInfo>() {}.type
    }

    private fun VodCollect.toItem() = FavoriteItem(
        rowId = id,
        vodId = vodId.orEmpty(),
        sourceKey = sourceKey.orEmpty(),
        name = name.orEmpty(),
        pic = pic.orEmpty(),
        updateTime = updateTime,
        sourceName = ApiConfig.get().getSource(sourceKey)?.name,
    )
}
