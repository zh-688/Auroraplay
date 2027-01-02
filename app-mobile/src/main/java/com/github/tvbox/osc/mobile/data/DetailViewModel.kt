package com.github.tvbox.osc.mobile.data

import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import com.github.tvbox.osc.data.AppDataManager
import androidx.lifecycle.viewModelScope
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.VodInfo
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.mobile.cache.CachePrefs
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import com.github.tvbox.osc.util.Settings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import com.github.tvbox.osc.player.exo.ExoMediaSourceHelper





/** 详情页：详情与播放地址走站源前台网关（见 SourceGateway）。 */
class DetailViewModel : ViewModel() {

    private val gateway = SourceGateway()

    private var detailJob: Job? = null
    private var playJob: Job? = null
    private var linkedDetailJob: Job? = null
    private var messageClearJob: Job? = null

    /**
     * 一次性提示（界面 toast 后不回写）：发完短暂清掉，
     * 否则同文案再发时状态没变、界面 effect 不重跑，第二次点了没反应。
     * 错误态的 message 要留在空状态里展示，不走这里。
     */
    private fun postMessage(message: String) {
        messageClearJob?.cancel()
        _state.update { it.copy(message = message) }
        messageClearJob = viewModelScope.launch {
            delay(600)
            _state.update { if (it.message == message) it.copy(message = "") else it }
        }
    }
    private var detailRequestId = 0
    private var playRequestId = 0
    private var resolvingTarget: Triple<String, String, String>? = null
    private val pushRedirects = LinkedHashSet<String>()

    private fun savedEpisodeMode(): EpisodeDisplayMode {
        val saved = Settings.DETAIL_EPISODE_DISPLAY_MODE.get()
        return EpisodeDisplayMode.entries.firstOrNull { it.name == saved }
            ?: if (Settings.DETAIL_EPISODE_GRID.get()) EpisodeDisplayMode.SHORT else EpisodeDisplayMode.SOURCE
    }

    private val _state = MutableStateFlow(DetailUiState(episodeDisplayMode = savedEpisodeMode()))
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private val _openingItem = MutableStateFlow<VodItem?>(null)
    val openingItem: StateFlow<VodItem?> = _openingItem.asStateFlow()

    /**
     * 界面立刻进详情页（秒进，页面自身显示加载态），数据到了再填。
     * resumeFlag/resumeIndex：从播放历史进来时定位到上次的线路和集。
     */
    fun open(
        item: VodItem,
        sourceName: String,
        onReady: () -> Unit,
        onError: (String) -> Unit,
        resumeFlag: String? = null,
        resumeIndex: Int = -1,
        requestedAutoplay: Boolean? = null,
        suppressAutoplay: Boolean = false,
    ) {
        pushRedirects.clear()
        linkedDetailCache.clear()
        linkedDetailJob?.cancel()
        pendingResumePosition = 0L
        pendingResumeEpisode = -1
        _state.value = DetailUiState(phase = LoadPhase.Loading, episodeDisplayMode = _state.value.episodeDisplayMode)
        fetch(item.sourceKey, item.id, sourceName, item, onReady, onError, resumeFlag, resumeIndex, requestedAutoplay, suppressAutoplay = suppressAutoplay)
    }


    /** 详情加载出的完整 VodInfo，收藏/历史记录都以它为载体 */
    private var lastVodInfo: VodInfo? = null
    private var historyFactory: (() -> VodInfo)? = null

    /** 进详情时从 Room 记录恢复的续播进度（毫秒）与对应集号；play() 起播这一集时消费 */
    private var pendingResumePosition = 0L
    private var pendingResumeEpisode = -1
    private var pendingResumeSource = -1

    private val linkedDetailCache = HashMap<String, DetailInfo>()

    /** 详情内存缓存：接口+站源+id 为键，存详情返回的线路选集；时长内重进不联网，进程死即清 */
    private class DetailCacheEntry(
        val video: Movie.Video,
        val notice: String?,
        val xmlSourceKey: String?,
        val at: Long,
    )
    private val detailCache = object : LinkedHashMap<String, DetailCacheEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DetailCacheEntry>) = size > 20
    }
    /** 对应 TV 关闭临时 DetailActivity；原页面及其播放状态保持在原位。 */
    fun cancelOpening(): Boolean {
        val item = _openingItem.value ?: return false
        android.util.Log.i("MobileVodClick", "detail-request=cancelled source=${item.sourceKey} id=${item.id}")
        ++detailRequestId
        _openingItem.value = null
        detailJob?.cancel()
        detailJob = null
        return true
    }

    fun close() {
        ++detailRequestId
        ++playRequestId
        resolvingTarget = null
        _state.update { it.copy(resolving = false) }
        pushRedirects.clear()
        _openingItem.value = null
        detailJob?.cancel()
        playJob?.cancel()
        linkedDetailJob?.cancel()
    }

    fun retry() {
        // 秒进流程下失败时只有占位 info（无线路），用最近一次请求参数重试
        val last = lastRequest
        if (_state.value.sources.isEmpty() && last != null) {
            _state.update { it.copy(phase = LoadPhase.Loading, message = "", detailLoading = true) }
            fetch(last.first, last.second, last.third, forceRefresh = true)
            return
        }
        val info = _state.value.info ?: return
        _state.update { it.copy(detailLoading = true, message = "") }
        fetch(info.sourceKey, info.id, info.sourceName, forceRefresh = true)
    }

    /**
     * 刷新详情：绕过内存/磁盘缓存重新请求详情（简介/线路/选集全换新），
     * 成功后覆盖两层缓存。正在播的不中断，线路/集按名称尽量恢复选中态。
     */
    fun refreshDetail() {
        val info = _state.value.info
        val last = lastRequest
        _state.update { it.copy(detailLoading = true, message = "") }
        when {
            info != null -> fetch(info.sourceKey, info.id, info.sourceName, forceRefresh = true)
            last != null -> fetch(last.first, last.second, last.third, forceRefresh = true)
            else -> _state.update { it.copy(detailLoading = false) }
        }
    }

    /**
     * 刷新播放地址：不拿详情，只对当前线路当前集重新解析播放地址
     * （链接过期时用这个更快）；同集换址播放器保留当前进度。
     */
    fun refreshPlayAddress() {
        val current = _state.value
        val episodeIndex = when {
            current.playingEpisodeIndex >= 0 &&
                current.sourceIndex == current.playingSourceIndex -> current.playingEpisodeIndex
            current.episodeIndex >= 0 -> current.episodeIndex
            else -> -1
        }
        if (episodeIndex < 0 || current.currentSource?.episodes?.getOrNull(episodeIndex) == null) {
            // 旧视频还在原线路播、当前看的是别的线路时，别说「先选一集」像没在播
            val playingElsewhere = current.playingEpisodeIndex >= 0 &&
                current.playingSourceIndex >= 0 && current.sourceIndex != current.playingSourceIndex
            postMessage(
                if (playingElsewhere) "正在播的是原线路，切回该线路或先选本线路一集再刷新播放地址"
                else "先选一集再刷新播放地址",
            )
            return
        }
        play(episodeIndex, current.inlinePlay?.autoplay ?: true)
    }

    /** 最近一次详情请求参数（sourceKey, vodId, sourceName），失败重试用 */
    private var lastRequest: Triple<String, String, String>? = null

    private fun fetch(
        sourceKey: String,
        vodId: String,
        sourceName: String,
        openingItem: VodItem? = null,
        onReady: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null,
        resumeFlag: String? = null,
        resumeIndex: Int = -1,
        requestedAutoplay: Boolean? = null,
        forceRefresh: Boolean = false,
        // 明确不起播（历史自动播放关）：只选中上次线路/集停在封面，不解析播放地址，
        // 也不被普通「自动播放」开关带起来。手动点播仍带续播进度。
        suppressAutoplay: Boolean = false,
    ) {
        // 刷新详情时记住当前线路/集（按 flag 与集名），新数据回来恢复选中态，不打断正在播的
        val preserve = if (openingItem == null && _state.value.sources.isNotEmpty()) {
            val cur = _state.value
            Triple(
                cur.currentSource?.flag,
                cur.currentSource?.episodes?.getOrNull(
                    if (cur.playingEpisodeIndex >= 0 && cur.sourceIndex == cur.playingSourceIndex) {
                        cur.playingEpisodeIndex
                    } else {
                        cur.episodeIndex
                    },
                )?.name,
                cur.playingSourceIndex >= 0 && cur.sourceIndex == cur.playingSourceIndex,
            )
        } else {
            null
        }
        val historyApi = RoomDataManger.currentHistoryApi()
        val requestId = ++detailRequestId
        detailJob?.cancel()
        ++playRequestId
        playJob?.cancel()
        resolvingTarget = null
        // 刷新详情取消正在解析的播放请求时，状态里的 resolving 也必须
        // 一起重置：被取消的 playJob 的 finally 因 playRequestId 已变
        // 不会再清它，不清就永久卡在解析中（新详情占位状态除外，
        // 那份状态 resolving 本就是 false）。
        if (openingItem == null) _state.update { it.copy(resolving = false) }
        _openingItem.value = openingItem
        if (openingItem != null) {
            lastRequest = Triple(sourceKey, vodId, sourceName)
            // 先用列表已知信息（海报/标题/年份/备注）占位渲染简介卡：
            // 详情请求偶发慢几秒时页面不再整片空白，完整数据到了原地替换。
            _state.value = DetailUiState(
                phase = LoadPhase.Loading,
                detailLoading = true,
                episodeDisplayMode = _state.value.episodeDisplayMode,
                info = DetailInfo(
                    id = openingItem.id,
                    tid = "",
                    name = openingItem.name,
                    pic = openingItem.pic,
                    year = openingItem.year,
                    area = openingItem.area,
                    type = openingItem.type,
                    remarks = openingItem.note,
                    actor = "",
                    director = "",
                    content = "",
                    sourceKey = sourceKey,
                    sourceName = sourceName,
                    posterRatio = openingItem.style?.ratio?.takeIf { it > 0f } ?: 0.75f,
                ),
            )
        }
        com.github.tvbox.osc.player.StartupTiming.begin("detail-enter")
        detailJob = viewModelScope.launch {
            try {
                com.github.tvbox.osc.player.StartupTiming.mark(com.github.tvbox.osc.player.StartupTiming.Stage.DETAIL_REQ)
                android.util.Log.i("MobileVodClick", "detail-request=start source=$sourceKey id=$vodId")
                // 详情缓存两层：内存先、磁盘后，普通进详情才读；
                // 刷新详情/失败重试（forceRefresh）绕过两层强制换新，成功后覆盖两层。
                // push:// 推送地址不缓存。某层开关关掉时顺手清掉该层已存的。
                val cacheKey = "$historyApi|$sourceKey|$vodId"
                val cacheable = openingItem != null && !vodId.startsWith("push://")
                if (!CachePrefs.detailCache) detailCache.clear()
                // 磁盘缓存关开关时已在 CachePrefs 清过目录，进详情不再扫删
                val memoryHit = if (cacheable && !forceRefresh && CachePrefs.detailCache) {
                    detailCache[cacheKey]?.takeIf { System.currentTimeMillis() - it.at < CachePrefs.detailCacheMs }
                        .also { if (it == null) detailCache.remove(cacheKey) }
                } else null
                val diskHit = if (memoryHit == null && cacheable && !forceRefresh && CachePrefs.detailDiskCache) {
                    withContext(Dispatchers.IO) { DetailDiskCache.read(cacheKey, CachePrefs.detailDiskMs) }
                } else null
                if (requestId != detailRequestId) return@launch
                val video: Movie.Video?
                val detailNotice: String?
                val xmlSourceKey: String?
                when {
                    memoryHit != null -> {
                        android.util.Log.i("MobileVodClick", "detail-request=cache-hit source=$sourceKey id=$vodId")
                        video = memoryHit.video
                        detailNotice = memoryHit.notice
                        xmlSourceKey = memoryHit.xmlSourceKey
                    }
                    diskHit != null -> {
                        android.util.Log.i("MobileVodClick", "detail-request=disk-cache-hit source=$sourceKey id=$vodId")
                        video = diskHit.video
                        detailNotice = diskHit.notice
                        xmlSourceKey = diskHit.xmlSourceKey
                        // 磁盘命中顺手回填内存，下次进详情走内存
                        if (CachePrefs.detailCache) {
                            detailCache[cacheKey] = DetailCacheEntry(
                                diskHit.video, diskHit.notice, diskHit.xmlSourceKey, diskHit.at,
                            )
                        }
                    }
                    else -> {
                        val xml = gateway.detail(sourceKey, vodId)
                        if (requestId != detailRequestId) return@launch
                        video = xml?.movie?.videoList?.firstOrNull()
                        // 壳层提示：HTTP 源在详情里用 msg 带回错误或通知（TV DetailActivity 同判据）
                        detailNotice = xml?.msg?.trim().orEmpty()
                            .takeIf { it.isNotEmpty() && it != "数据列表" }
                        xmlSourceKey = xml?.sourceKey
                        if (video != null && !vodId.startsWith("push://")) {
                            if (CachePrefs.detailCache) {
                                detailCache[cacheKey] = DetailCacheEntry(
                                    video, detailNotice, xmlSourceKey, System.currentTimeMillis(),
                                )
                            }
                            if (CachePrefs.detailDiskCache) {
                                val toStore = video
                                // 异步落盘不挡起播：详情数据已在手，先往下走自动播放，
                                // 写盘（JSON 编码+淘汰）在 IO 线程慢慢做，失败不影响本次
                                viewModelScope.launch(Dispatchers.IO) {
                                    runCatching {
                                        DetailDiskCache.write(cacheKey, toStore, detailNotice, xmlSourceKey)
                                    }
                                }
                            }
                        }
                    }
                }
                com.github.tvbox.osc.player.StartupTiming.mark(com.github.tvbox.osc.player.StartupTiming.Stage.DETAIL_RESP)
                if (requestId != detailRequestId) return@launch
                android.util.Log.i("MobileVodClick", "detail-request=result source=$sourceKey id=$vodId hasVideo=${video != null}")
                if (video == null) {
                    val message = detailNotice ?: "详情加载失败，检查接口或网络"
                    _state.update { it.copy(phase = LoadPhase.Error, detailLoading = false, message = message) }
                    if (openingItem != null && detailNotice == null) onError?.invoke(message)
                    return@launch
                }
                // push:// 和直链兜底可能已改用另一站点，播放器、历史必须跟随实际解析源。
                val resolvedSourceKey = video.sourceKey?.takeIf { it.isNotBlank() }
                    ?: xmlSourceKey?.takeIf { it.isNotBlank() } ?: sourceKey
                val resolvedSourceName = if (resolvedSourceKey == sourceKey) sourceName
                    else sourceNameOf(resolvedSourceKey).ifBlank { sourceName }
                if (openingItem != null) {
                    playJob?.cancel()
                    // 只翻 phase，不清占位 info：完整 info 在下方同一次 update 里替换，
                    // 中间解析/读历史的间隙简介卡保持显示，不闪空白。
                    _state.update { it.copy(phase = LoadPhase.Ready) }
                }
                if (detailNotice != null) {
                    postMessage(detailNotice)
                }
                val sourceEpisodeVisual = parseEpisodeVisualMetadata(video.episodeMetaJson)
                val playSources = video.urlBean?.infoList.orEmpty()
                    .mapIndexed { sourceIndex, urlInfo ->
                        PlaySource(
                            flag = urlInfo.flag.orEmpty(),
                            linkedDetailId = urlInfo.linkedDetailId.orEmpty(),
                            episodes = urlInfo.beanList.orEmpty().mapIndexed { episodeIndex, bean ->
                                val visual = sourceEpisodeVisual
                                    .getOrNull(sourceIndex)
                                    ?.getOrNull(episodeIndex)
                                Episode(
                                    name = bean.name.orEmpty(),
                                    url = bean.url.orEmpty(),
                                    subtitle = bean.subtitle.orEmpty().ifBlank { visual?.subtitle.orEmpty() },
                                    desc = bean.desc.orEmpty().ifBlank { visual?.desc.orEmpty() },
                                    pic = bean.pic.orEmpty().ifBlank { visual?.pic.orEmpty() },
                                    cover = bean.cover.orEmpty().ifBlank { visual?.cover.orEmpty() },
                                )
                            },
                        )
                    }
                    .filter { it.episodes.isNotEmpty() }

                // 收藏/历史记录用的完整 VodInfo，通过 setVideo 建立剧集表
                historyFactory = {
                    playbackHistoryInfo(video, resolvedSourceKey, vodId, openingItem?.name.orEmpty(), openingItem?.pic.orEmpty())
                }
                lastVodInfo = historyFactory?.invoke()
                val vId = video.id.orEmpty().ifEmpty { vodId }
                val record = PlaybackHistory.read(historyApi, resolvedSourceKey, vId)
                if (requestId != detailRequestId) return@launch
                val target = record?.let {
                    HistoryResume(historyApi, it).target(playSources)
                }
                val fallback = playSources.indexOfFirst { it.flag == resumeFlag }
                val preservedSource = preserve?.first?.let { flag ->
                    playSources.indexOfFirst { it.flag == flag }.takeIf { it >= 0 }
                }
                val resumeSource = preservedSource ?: target?.first ?: fallback.coerceAtLeast(0)
                val episodes = playSources.getOrNull(resumeSource)?.episodes.orEmpty()
                val preservedEpisode = preserve?.second?.let { name ->
                    episodes.indexOfFirst { it.name == name }.takeIf { it >= 0 }
                }
                val startEpisode = preservedEpisode ?: target?.second
                    ?: resumeIndex.takeIf { record == null && fallback >= 0 && it in episodes.indices }
                    ?: if (episodes.isEmpty()) -1 else 0
                pendingResumePosition = if (preserve == null && target != null && record != null) {
                    record.playPosition.coerceAtLeast(0L)
                } else {
                    0L
                }
                pendingResumeEpisode = if (pendingResumePosition > 0) startEpisode else -1
                pendingResumeSource = resumeSource
                _state.update {
                    it.copy(
                        detailLoading = false,
                        info = DetailInfo(
                            id = video.id.orEmpty().ifEmpty { vodId },
                            tid = video.tid.takeIf { it > 0 }?.toString().orEmpty(),
                            name = video.name.orEmpty().ifEmpty { openingItem?.name.orEmpty() },
                            pic = video.pic.orEmpty().ifEmpty { openingItem?.pic.orEmpty() },
                            year = video.year,
                            area = video.area.orEmpty(),
                            type = video.type.orEmpty(),
                            remarks = video.note.orEmpty(),
                            actor = video.actor.orEmpty(),
                            director = video.director.orEmpty(),
                            content = video.des.orEmpty(),
                            sourceKey = resolvedSourceKey,
                            historyApi = historyApi,
                            sourceName = resolvedSourceName,
                            article = DetailArticle.parse(video.contentJson),
                            posterRatio = parsePosterRatio(video.style) ?: openingItem?.style?.ratio?.takeIf { it > 0f } ?: 0.75f,
                        ),
                        sources = playSources,
                        sourceIndex = resumeSource,
                        // 选中态只代表已经实际交给播放器的线路/集；自动播放成功后由 play() 写入。
                        // 刷新详情时恢复刷新前的选中集，正在播的不中断。
                        episodeIndex = if (preserve != null) startEpisode else -1,
                        playingSourceIndex = if (preserve?.third == true && preservedEpisode != null) {
                            resumeSource
                        } else {
                            it.playingSourceIndex
                        },
                        playingEpisodeIndex = if (preserve?.third == true && preservedEpisode != null) {
                            preservedEpisode
                        } else {
                            it.playingEpisodeIndex
                        },
                    )
                }
                loadLinkedDisplayDetail(resumeSource)
                checkFavorite()
                _openingItem.value = null
                onReady?.invoke()
                // 进页面直接放第一集（关掉「自动播放」就只选中这一集、铺封面等用户点）；
                // 图文详情不自动起播，正文视频由文章页预置首帧
                if (preserve == null && _state.value.info?.article == null && startEpisode >= 0) {
                    if (record != null && target == null && resumeIndex >= 0) {
                        _state.update { it.copy(episodeIndex = -1) }
                        onError?.invoke("上次播放的线路或剧集已变更，请重新选集")
                    } else if (!suppressAutoplay && (requestedAutoplay != null || PlaybackPrefs.autoPlay)) {
                        play(startEpisode, requestedAutoplay ?: true)
                    } else {
                        _state.update { it.copy(episodeIndex = startEpisode) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestId != detailRequestId) return@launch
                android.util.Log.e("MobileVodClick", "detail-request=failed source=$sourceKey id=$vodId", e)
                val message = "详情加载失败，检查接口或网络"
                _state.update { it.copy(phase = LoadPhase.Error, detailLoading = false, message = message) }
                if (openingItem != null) onError?.invoke(message)
            } finally {
                if (requestId == detailRequestId) _openingItem.value = null
            }
        }
    }

    fun selectSource(index: Int) {
        if (index !in _state.value.sources.indices) return
        if (index == _state.value.sourceIndex) return
        val previous = _state.value
        ++playRequestId
        playJob?.cancel()
        resolvingTarget = null
        _state.update {
            val selectedEpisode = if (index == it.playingSourceIndex) {
                it.playingEpisodeIndex
            } else {
                -1
            }
            it.copy(
                sourceIndex = index,
                resolving = false,
                episodeIndex = selectedEpisode.takeIf { episode ->
                    episode >= 0 && episode < it.sources[index].episodes.size
                } ?: -1,
                qualities = emptyList(),
                qualityIndex = 0,
                displayInfo = null,
            )
        }
        loadLinkedDisplayDetail(index)
        // 内置推送的两条线路只是同一地址的播放方式，切换时直接重试当前集。
        if (previous.info?.sourceKey == "push_fallback" && previous.episodeIndex >= 0 &&
            (previous.inlinePlay != null || previous.resolving)) {
            play(previous.episodeIndex, previous.inlinePlay?.autoplay ?: true)
        }
    }

    /** vod_play_detail 为每条线路关联另一条详情时，简介区动态切换。 */
    private fun loadLinkedDisplayDetail(sourceIndex: Int) {
        val snapshot = _state.value
        val base = snapshot.info ?: return
        val source = snapshot.sources.getOrNull(sourceIndex)
        val linkedId = source?.linkedDetailId?.trim().orEmpty()
        if (linkedId.isEmpty() || linkedId == base.id) {
            _state.update { it.copy(displayInfo = null) }
            return
        }
        linkedDetailCache[linkedId]?.let { cached ->
            if (_state.value.sourceIndex == sourceIndex &&
                _state.value.sources.getOrNull(sourceIndex)?.linkedDetailId?.trim() == linkedId
            ) {
                _state.update { it.copy(displayInfo = cached) }
            }
            return
        }
        linkedDetailJob?.cancel()
        linkedDetailJob = viewModelScope.launch {
            try {
                val xml = gateway.detail(base.sourceKey, linkedId)
                val video = xml?.movie?.videoList?.firstOrNull() ?: return@launch
                val linked = detailInfoFromVideo(video, base.sourceKey, base.sourceName, linkedId, base.name)
                linkedDetailCache[linkedId] = linked
                val current = _state.value
                if (current.sourceIndex == sourceIndex &&
                    current.sources.getOrNull(sourceIndex)?.linkedDetailId?.trim() == linkedId
                ) {
                    _state.update { it.copy(displayInfo = linked) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // 关联详情只是简介区增强：失败留原简介，不闪退、不打扰播放
                android.util.Log.w("DetailVM", "linked detail failed", e)
            }
        }
    }

    private fun detailInfoFromVideo(
        video: Movie.Video,
        sourceKey: String,
        sourceName: String,
        fallbackId: String,
        fallbackName: String,
    ): DetailInfo = DetailInfo(
        id = video.id.orEmpty().ifBlank { fallbackId },
        tid = video.tid.takeIf { it > 0 }?.toString().orEmpty(),
        name = video.name.orEmpty().ifBlank { fallbackName },
        pic = video.pic.orEmpty(),
        year = video.year,
        area = video.area.orEmpty(),
        type = video.type.orEmpty(),
        remarks = video.note.orEmpty(),
        actor = video.actor.orEmpty(),
        director = video.director.orEmpty(),
        content = video.des.orEmpty(),
        sourceKey = sourceKey,
        sourceName = sourceName,
        article = DetailArticle.parse(video.contentJson),
        posterRatio = parsePosterRatio(video.style) ?: 0.75f,
    )

    private fun parsePosterRatio(raw: String?): Float? {
        val text = raw?.trim().orEmpty(); if (text.isEmpty()) return null
        runCatching { org.json.JSONObject(text).optDouble("ratio", 0.0) }.getOrNull()
            ?.takeIf { it > 0.0 }?.let { return it.toFloat() }
        return Regex("""ratio\D{0,4}([0-9]+(?:\.[0-9]+)?)""").find(text)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.takeIf { it > 0f }
    }

    fun selectEpisode(index: Int) {
        if (index < 0) return
        _state.update { it.copy(episodeIndex = index) }
    }

    fun toggleReversed() {
        _state.update { it.copy(reversed = !it.reversed) }
    }

    fun toggleEpisodeLayout() {
        val state = _state.value
        val next = state.episodeDisplayMode.next()
        Settings.DETAIL_EPISODE_DISPLAY_MODE.put(next.name)
        _state.update { it.copy(episodeDisplayMode = next) }
    }

    fun toggleSummary() {
        _state.update { it.copy(summaryExpanded = !it.summaryExpanded) }
    }



    /** 解析当前集。 */
    fun play(episodeIndex: Int, autoplay: Boolean = true) {
        val current = _state.value
        val preferredName = if (current.sourceIndex == current.playingSourceIndex) {
            current.qualities.getOrNull(current.qualityIndex)?.name
        } else null
        val preferredIndex = if (current.sourceIndex == current.playingSourceIndex) current.qualityIndex else 0
        resolveEpisode(episodeIndex, autoplay, preferredName, preferredIndex)
    }







    override fun onCleared() {
        super.onCleared()
    }

    private data class ResolvedEpisodePayload(
        val sourceIndex: Int,
        val episodeIndex: Int,
        val sourceKey: String,
        val flag: String,
        val episodeUrl: String,
        val episodeName: String,
        val qualities: List<QualityItem>,
        val qualityIndex: Int,
        val request: PlayRequest,
    )

    private sealed interface ResolveOutcome {
        data class PushRedirect(val targetUrl: String) : ResolveOutcome
        data class Success(val payload: ResolvedEpisodePayload) : ResolveOutcome
        data class Failure(val message: String) : ResolveOutcome
    }

    /** 纯解析管线（无 UI / 历史 / 全局 VodInfo 副作用）。 */
    private suspend fun resolveEpisodePayload(
        sourceInfo: DetailInfo,
        sourceIndex: Int,
        playSource: PlaySource,
        episodeIndex: Int,
        episode: Episode,
        preferredQualityName: String?,
        preferredQualityIndex: Int,
        autoplay: Boolean,
        requestId: Int,
        resumeAt: Long,
        allowInteractiveChallenge: Boolean,
    ): ResolveOutcome {
        val createHistory = historyFactory
        com.github.tvbox.osc.player.StartupTiming.mark(com.github.tvbox.osc.player.StartupTiming.Stage.PLAYER_REQ)
        val result = gateway.play(sourceInfo.sourceKey, playSource.flag, episode.url)
            ?: return ResolveOutcome.Failure("解析播放地址失败")

        val rawUrl = result.optString("url", "")
        if (rawUrl.isEmpty()) return ResolveOutcome.Failure("没有拿到播放地址")

        var (playUrl, qualities) = parsePlayUrlAndQualities(rawUrl)
        val qualityIndex = refreshedQualityIndex(
            qualities.map { it.name }, preferredQualityName, preferredQualityIndex,
        )
        playUrl = qualities.getOrNull(qualityIndex)?.url ?: playUrl
        if (playUrl.startsWith("push://")) {
            return ResolveOutcome.PushRedirect(playUrl)
        }
        val resolved = com.github.tvbox.osc.mobile.data.playback.MobilePlayResolver.resolve(
            result,
            sourceInfo.sourceKey,
            playSource.flag,
            playUrl,
            parseHeaders(result),
            allowInteractiveChallenge = allowInteractiveChallenge,
        )
        val pageUrl = playUrl
        playUrl = resolved.url
        val headers = resolved.headers
        qualities = if (resolved.parsed) emptyList() else qualities.map {
            it.copy(url = result.optString("playUrl") + it.url)
        }
        val extra = result.optJSONObject("extra")
        val responseLrc = result.optString("lrc").ifBlank {
            result.optString("lyric").ifBlank { extra?.optString("lrc").orEmpty() }
        }
        val isLive = result.optBoolean("isLive") || result.optBoolean("live") ||
            LivePlaybackPolicy.isLiveUrl(playUrl)
        val audioOnly = isAudioPlayback(result, playUrl) || responseLrc.isNotBlank()
        val subtitles = com.github.tvbox.osc.mobile.data.parseExternalSubtitles(result)
        val request = PlayRequest(
            historyApi = sourceInfo.historyApi,
            historyEntry = createHistory?.invoke()?.apply { recordEpisode(playSource, episodeIndex) },
            title = "${sourceInfo.name} · ${episode.name}",
            url = playUrl,
            headers = headers,
            danmaku = result.optString("danmaku").ifBlank {
                result.optJSONObject("extra")?.optString("danmaku").orEmpty()
            },
            subtitle = subtitles.firstOrNull()?.url.orEmpty(),
            externalSubtitles = subtitles,
            poster = result.optString("pic").ifBlank {
                result.optString("cover").ifBlank { extra?.optString("pic").orEmpty() }
            },
            lrc = responseLrc,
            singer = result.optString("singer").ifBlank {
                extra?.optString("singer").orEmpty()
            },
            audioOnly = audioOnly,
            isLive = isLive,
            autoplay = autoplay,
            startPositionMs = resumeAt,
            requestId = requestId,
            parseFrom = resolved.from,
            origin = if (resolved.switchable) PlayOrigin(
                sourceKey = sourceInfo.sourceKey,
                flag = playSource.flag,
                pageUrl = pageUrl,
                click = result.optString("click"),
            ) else null,
        )
        com.github.tvbox.osc.player.StartupTiming.mark(com.github.tvbox.osc.player.StartupTiming.Stage.PARSE_DONE)
        return ResolveOutcome.Success(
            ResolvedEpisodePayload(
                sourceIndex = sourceIndex,
                episodeIndex = episodeIndex,
                sourceKey = sourceInfo.sourceKey,
                flag = playSource.flag,
                episodeUrl = episode.url,
                episodeName = episode.name,
                qualities = qualities,
                qualityIndex = qualityIndex,
                request = request,
            ),
        )
    }

    /** Refresh signed live URLs while retaining the selected quality in the new response. */
    fun refreshLivePlayback(active: PlayRequest): Boolean {
        if (!active.isLive) return false
        val current = _state.value
        // A user may switch engines again while this or another episode is resolving.
        // Its result will use the latest engine; do not reopen the previous signed URL.
        if (current.resolving) return true
        val playing = current.inlinePlay ?: return false
        if (playing.requestId != active.requestId || playing.url != active.url ||
            current.sourceIndex != current.playingSourceIndex || current.info == null ||
            current.currentSource?.episodes?.getOrNull(current.playingEpisodeIndex) == null
        ) return false
        resolveEpisode(
            current.playingEpisodeIndex,
            active.autoplay,
            current.qualities.getOrNull(current.qualityIndex)?.name,
            current.qualityIndex,
        )
        return true
    }

    private fun resolveEpisode(
        episodeIndex: Int,
        autoplay: Boolean,
        preferredQualityName: String? = null,
        preferredQualityIndex: Int = 0,
    ) {
        val current = _state.value
        val sourceInfo = current.info ?: return
        val playSource = current.currentSource ?: return
        val episode = playSource.episodes.getOrNull(episodeIndex) ?: return
        val target = Triple(sourceInfo.sourceKey, playSource.flag, episode.url)
        if (current.resolving && resolvingTarget == target) return
        // 切集/换源重新计时；首次自动播放沿用进详情的计时
        if (com.github.tvbox.osc.player.StartupTiming.hasFirstFrame()) com.github.tvbox.osc.player.StartupTiming.begin("play")

        val requestId = ++playRequestId
        playJob?.cancel()
        resolvingTarget = target
        _state.update { it.copy(episodeIndex = episodeIndex, resolving = true) }
        playJob = viewModelScope.launch {
            try {
                // OkHttp 客户端懒建后，本地配置/直链集可能没发过任何请求就直达
                // 播放：起播前确保媒体客户端已建并注入 Exo（代理/DNS/宽松证书
                // 口径），别让播放器退回裸客户端。已建时只是读一个 volatile 标志。
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { com.github.tvbox.osc.util.OkGoHelper.getItvClient() }
                }
                // 续播：只有要起的这一集正好是进页面时从 Room 恢复的那一集，才带起播定位，
                // 用一次即清，手动切集不会带着旧进度。
                val resumeAt = if (pendingResumeSource == current.sourceIndex && pendingResumeEpisode == episodeIndex) {
                    pendingResumePosition
                } else {
                    0L
                }

                when (val outcome = resolveEpisodePayload(
                    sourceInfo = sourceInfo,
                    sourceIndex = current.sourceIndex,
                    playSource = playSource,
                    episodeIndex = episodeIndex,
                    episode = episode,
                    preferredQualityName = preferredQualityName,
                    preferredQualityIndex = preferredQualityIndex,
                    autoplay = autoplay,
                    requestId = requestId,
                    resumeAt = resumeAt,
                    allowInteractiveChallenge = true,
                )) {
                    is ResolveOutcome.Failure -> {
                        if (requestId != playRequestId) return@launch
                        postMessage(outcome.message)
                    }
                    is ResolveOutcome.PushRedirect -> {
                        if (requestId != playRequestId) return@launch
                        val pushUrl = outcome.targetUrl
                        val redirectTarget = pushUrl.removePrefix("push://").trim()
                        if (redirectTarget.isEmpty() || redirectTarget == sourceInfo.id ||
                            pushRedirects.size >= 8 || !pushRedirects.add(pushUrl)
                        ) {
                            postMessage("推送地址为空或出现循环跳转")
                            return@launch
                        }
                        val pushSource = gateway.pushSourceFor(sourceInfo.sourceKey)
                                        _state.value = DetailUiState(phase = LoadPhase.Loading, episodeDisplayMode = _state.value.episodeDisplayMode)
                        fetch(pushSource.key, pushUrl, pushSource.name, openingItem = VodItem(
                            id = pushUrl, name = sourceInfo.name, pic = sourceInfo.pic, note = "",
                            year = 0, type = "推送", area = "", sourceKey = pushSource.key, tag = "",
                        ), requestedAutoplay = autoplay)
                    }
                    is ResolveOutcome.Success -> {
                        if (requestId != playRequestId) return@launch
                        pendingResumePosition = 0L
                        val payload = outcome.payload
                        _state.update {
                            it.copy(
                                qualities = payload.qualities,
                                qualityIndex = if (payload.qualities.isEmpty()) 0 else payload.qualityIndex,
                                playingSourceIndex = current.sourceIndex,
                                playingEpisodeIndex = episodeIndex,
                                episodeIndex = episodeIndex,
                                inlinePlay = payload.request,
                            )
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (requestId == playRequestId) {
                    postMessage(error.message?.takeIf(String::isNotBlank) ?: "解析播放地址失败")
                }
            } finally {
                if (requestId == playRequestId) {
                    resolvingTarget = null
                    _state.update { it.copy(resolving = false) }
                }
            }
        }
    }
    /**
     * 切画质：不重新请求 spider，直接换当前集的播放地址重新起播；
     * 换线路/换集时列表会重置。
     */
    fun selectQuality(index: Int) {
        val current = _state.value
        val quality = current.qualities.getOrNull(index) ?: return
        val request = current.inlinePlay ?: return
        if (index == current.qualityIndex && request.url == quality.url) return
        _state.update { it.copy(qualityIndex = index) }
        // 同集同弹幕同字幕，只换地址；PlayerSession 切址会自动带进度
        _state.update {
            it.copy(inlinePlay = request.copy(url = quality.url, startPositionMs = 0L))
        }
    }

    /**
     * playerContent 的 url 数组解析：偶数长度 ≥4 的 ["画质名","url",...] 成对数组为多画质，返回画质列表并播第一个；
     * 其余数组形态（含不成对/单项）取第一个含 http 的项直接播。
     */
    private fun parsePlayUrlAndQualities(rawUrl: String): Pair<String, List<QualityItem>> {
        if (!rawUrl.startsWith("[") || !rawUrl.endsWith("]")) return rawUrl to emptyList()
        return try {
            val array = JSONArray(rawUrl)
            val items = ArrayList<QualityItem>()
            var i = 0
            while (i + 1 < array.length()) {
                val name = array.optString(i).trim()
                val url = array.optString(i + 1).trim()
                if (name.isNotEmpty() && url.isNotEmpty()) items.add(QualityItem(name, url))
                i += 2
            }
            if (array.length() >= 4 && array.length() % 2 == 0 && items.size > 1) {
                items.first().url to items
            } else {
                // 不成对的单数组：找第一个像播放地址的项（TV firstUrlByArray 找含 http 的）
                val fallback = (0 until array.length())
                    .map { array.optString(it).trim() }
                    .firstOrNull { it.contains("http") }
                    ?: array.optString(0).trim()
                fallback to emptyList()
            }
        } catch (_: Throwable) {
            rawUrl to emptyList()
        }
    }

    /** 解析结果里的外挂字幕地址，字段在不同源里叫法不一 */
    private data class EpisodeVisualMeta(
        val subtitle: String = "",
        val desc: String = "",
        val pic: String = "",
        val cover: String = "",
    )

    /** vodFlags/vod_flags：每条线路的 episodes 保留源自带的副标题和分级图片。 */
    private fun parseEpisodeVisualMetadata(raw: String?): List<List<EpisodeVisualMeta>> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = if (raw.trimStart().startsWith("[")) JSONArray(raw) else JSONObject(raw)
            val sources = when (root) {
                is JSONArray -> root
                is JSONObject -> root.optJSONArray("sources")
                    ?: root.optJSONArray("playSources")
                    ?: root.optJSONArray("vodFlags")
                    ?: root.optJSONArray("vod_flags")
                    ?: JSONArray().put(root)
                else -> JSONArray()
            }
            List(sources.length()) { sourceIndex ->
                val source = sources.optJSONObject(sourceIndex)
                val episodes = source?.optJSONArray("episodes")
                    ?: source?.optJSONArray("items")
                    ?: JSONArray()
                List(episodes.length()) { episodeIndex ->
                    val item = episodes.optJSONObject(episodeIndex)
                    EpisodeVisualMeta(
                        subtitle = item?.optString("subtitle").orEmpty(),
                        desc = item?.optString("desc").orEmpty(),
                        pic = item?.optString("pic").orEmpty(),
                        cover = item?.optString("cover").orEmpty(),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun isAudioPlayback(result: JSONObject, url: String): Boolean {
        val format = result.optString("format").lowercase()
        if (format.startsWith("audio/") || format.contains("audio") || format.contains("mp3")) return true
        val extra = result.optJSONObject("extra")
        if (extra?.optBoolean("audioOnly", false) == true || extra?.optBoolean("audio_only", false) == true) return true
        val path = url.substringBefore('?').lowercase()
        return listOf(".mp3", ".flac", ".m4a", ".aac", ".wav", ".ogg", ".opus")
            .any(path::endsWith) || path.startsWith("mp3://")
    }

    private fun parseHeaders(json: JSONObject): Map<String, String> {
        val headers = playHeaders(json).toMutableMap()
        // ExoMediaSourceHelper 靠这个内部头识别 HLS/DASH，spider 的 format 转过来
        val format = json.optString("format").trim()
        if (format.isNotEmpty()) headers[ExoMediaSourceHelper.HEADER_FORMAT] = format
        return headers
    }

    /** 站源名，详情页头部标签用 */
    fun sourceNameOf(key: String): String = gateway.source(key)?.name.orEmpty()

    // ---- 收藏 / 播放历史（RoomDataManger） ----

    private var favoriteObserver: Job? = null
    private var favoriteWrite: Job? = null

    private fun checkFavorite() {
        favoriteObserver?.cancel()
        val info = _state.value.info ?: return
        favoriteObserver = viewModelScope.launch {
            AppDataManager.get().vodCollectDao.observeSaved(RoomDataManger.currentHistoryApi(), info.sourceKey, info.id).asFlow().collect { saved ->
                // 已收藏再访：把收藏里可能已过期的签名封面换成本次详情的新地址，
                // 站源改名时收藏名一并刷新（名字为空不覆盖旧名）
                withContext(Dispatchers.IO) {
                    // 历史封面同理刷新：签名地址过期后历史页白图，再访详情换新地址
                    RoomDataManger.refreshVodRecordPic(info.sourceKey, info.id, info.pic)
                    if (saved) RoomDataManger.refreshVodCollectPicAndName(info.sourceKey, info.id, info.pic, info.name)
                }
                _state.update { current ->
                    if (current.info?.id == info.id && current.info.sourceKey == info.sourceKey) current.copy(isFavorite = saved) else current
                }
            }
        }
    }

    fun toggleFavorite() {
        // 加载期 info 是列表占位、lastVodInfo 可能还是上一条，完整数据到了再允许收藏
        if (_state.value.detailLoading) return
        val info = _state.value.info ?: return
        val vodInfo = lastVodInfo ?: VodInfo().apply {
            id = info.id
            name = info.name
            pic = info.pic
            sourceKey = info.sourceKey
        }
        val saved = !_state.value.isFavorite
        _state.update { it.copy(isFavorite = saved) }
        val previous = favoriteWrite
        favoriteWrite = viewModelScope.launch(Dispatchers.IO) {
            previous?.join()
            runCatching { RoomDataManger.setVodCollect(info.sourceKey, vodInfo, saved) }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    // 写库失败回滚乐观状态并明说，不让星标假装已收藏/已取消
                    _state.update { current ->
                        if (current.info?.id == info.id && current.info.sourceKey == info.sourceKey) {
                            current.copy(isFavorite = !saved)
                        } else current
                    }
                    postMessage(if (saved) "收藏失败，请重试" else "取消收藏失败，请重试")
                }
        }
    }

}
