package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.MovieSort
import com.github.tvbox.osc.mobile.cache.CachePrefs
import com.github.tvbox.osc.mobile.cache.KpCacheDirs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * 首页快照：每个接口 + 站源存一份上次的分类、推荐和各分类第一页。
 *
 * 冷启动或换站源时先把它铺出来，后台再拉最新的整体替换（先旧后新）。
 * 只存渲染首页要用的字段；手写 JSON，不依赖 Gson 反射，混淆后照样读得回来。
 */
internal object HomeSnapshotStore {

    class Feed(val pageCount: Int, val limit: Int, val videos: List<Movie.Video>)

    class Snapshot(
        val apiUrl: String,
        val sourceKey: String,
        val sourceName: String,
        /** 接口配置里给站源声明的 style 原文 */
        val sourceStyle: String,
        val apiLogo: String,
        val savedAt: Long,
        val sorts: List<MovieSort.SortData>,
        val recommend: List<Movie.Video>,
        val feeds: Map<String, Feed>,
        /**
         * 存快照时站源的指纹（type/api/ext/jar/categories 的摘要）。
         * 不联网窗口内靠它确认站源没被改过，才敢跳过 homeContent；
         * 老快照没有这个字段，读出来为空串，照常显示但不跳过请求。
         */
        val sourceFingerprint: String = "",
        /**
         * 分类/推荐上次真正联网确认的时间。快照 savedAt 会因分类第一页
         * 换新而续期，播种判定认这个时间，防止分类一直被播种续命。
         * 老快照为 0，读时按 savedAt 兜底（且无指纹本来就不播种）。
         */
        val sortsAt: Long = 0L,
        /**
         * 推荐上次真正联网确认的时间（JSON `rat`）。推荐请求失败时保留旧推荐
         * 但不续这个时间；超过自动换新时长就不靠快照播种、强制联网重拉推荐，
         * 防止失败的推荐被分类确认时间带着一直续命。老快照没有，读出为 0。
         */
        val recommendAt: Long = 0L,
    )

    private const val VERSION = 1
    private const val MAX_VIDEOS = 60
    private const val MAX_FEEDS = 16
    /** 快照文件上限：正常一份远小于此，超限按损坏处理不整份读进内存。 */
    private const val MAX_SNAPSHOT_BYTES = 16L * 1024 * 1024
    // 最多份数与过期天数在 CachePrefs（存储页可调，默认 24 份 / 30 天）

    fun dir(): File = KpCacheDirs.home(App.getInstance())

    /** 冷启动预读：Application 阶段就在后台读好，首页第一帧直接用上，不再先出骨架屏 */
    private class Prefetch(val apiUrl: String, val result: java.util.concurrent.FutureTask<Snapshot?>)
    @Volatile private var prefetch: Prefetch? = null

    /** 预读真正读完（成功或失败）的接口：takePrefetched 会清掉 prefetch 本身，
     *  开屏保持条件靠这个标记判断「快照这一步已经定型」，不会误放行。 */
    @Volatile private var prefetchSettledApiUrl: String? = null

    fun prefetchLatest(apiUrl: String) {
        if (apiUrl.isBlank() || prefetch?.apiUrl == apiUrl) return
        val task = java.util.concurrent.FutureTask {
            try {
                runCatching { latest(apiUrl) }.getOrNull()
            } finally {
                prefetchSettledApiUrl = apiUrl
            }
        }
        prefetch = Prefetch(apiUrl, task)
        Thread(task, "home-snapshot-prefetch").apply { priority = Thread.NORM_PRIORITY }.start()
    }

    /**
     * 这个接口的快照预读是否已经定型（读完/没预读/预读的是别的接口都算定型，
     * 只有「正在读这个接口」才未定型）。开屏保持到定型为止：偶发预读慢一拍时，
     * 用户看到的是开屏 logo 而不是先加载态、再整屏换网格的那一下。
     */
    fun prefetchResolved(apiUrl: String): Boolean {
        if (apiUrl.isBlank() || prefetchSettledApiUrl == apiUrl) return true
        val p = prefetch ?: return true
        return p.apiUrl != apiUrl || p.result.isDone
    }

    /** 预读已经完成时立刻返回结果（不阻塞）；没完成返回 null，[await] 才会等 */
    fun prefetchedNow(apiUrl: String): Snapshot? {
        val p = prefetch?.takeIf { it.apiUrl == apiUrl } ?: return null
        return if (p.result.isDone) runCatching { p.result.get() }.getOrNull() else null
    }

    /** 取预读结果（必要时等它读完）；没有预读就现读。只用一次，用完清掉 */
    fun takePrefetched(apiUrl: String): Snapshot? {
        val p = prefetch?.takeIf { it.apiUrl == apiUrl }
        prefetch = null
        return if (p != null) runCatching { p.result.get() }.getOrNull() else latest(apiUrl)
    }

    fun read(apiUrl: String, sourceKey: String): Snapshot? =
        readFile(File(dir(), nameOf(apiUrl, sourceKey)), apiUrl, sourceKey)

    /**
     * 这个接口最近一次用过的站源（冷启动时还不知道首页站源是哪个）。
     * 按修改时间从新到旧逐个试：最新一份损坏/过期就回退次新的，
     * 不因为一份坏快照整屏没秒开内容（readFile 内含过期判断）。
     */
    fun latest(apiUrl: String): Snapshot? {
        val prefix = md5(apiUrl) + "_"
        val candidates = latestCandidates(dir().listFiles()?.toList().orEmpty(), prefix)
        return firstReadable(candidates) { readFile(it, apiUrl, null) }
    }

    /** 这个接口的快照候选：只认本接口的 .json，按修改时间降序（同刻按文件名定序） */
    internal fun latestCandidates(files: List<File>, prefix: String): List<File> =
        files.filter { it.isFile && it.name.startsWith(prefix) && it.name.endsWith(".json") }
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenBy { it.name })

    /** 逐个试候选，第一个读成功的返回；全失败返回 null */
    internal fun <T> firstReadable(candidates: List<File>, read: (File) -> T?): T? {
        for (file in candidates) read(file)?.let { return it }
        return null
    }

    fun write(snapshot: Snapshot) {
        // 合并旧快照：这次没加载的分类保留旧的第一页，新加载的覆盖同分类。
        // 一站源只存一份，若整份覆盖，在第 2 分类保存会把第一分类冲掉，
        // 冷启动默认落第一分类时秒开就没内容。
        val merged = read(snapshot.apiUrl, snapshot.sourceKey)?.let { old -> merge(old, snapshot) } ?: snapshot
        val dir = dir()
        if (!dir.isDirectory && !dir.mkdirs()) return
        val target = File(dir, nameOf(snapshot.apiUrl, snapshot.sourceKey))
        runCatching { CacheFileIo.writeAtomically(target, encode(merged).toString()) }
        trim()
    }

    /** 合并保存口径：未加载分类保留旧第一页，已消失分类丢弃，新数据覆盖同分类。 */
    internal fun merge(old: Snapshot, snapshot: Snapshot): Snapshot {
        val sortIds = snapshot.sorts.map { it.id }.toSet()
        val feeds = LinkedHashMap<String, Feed>()
        old.feeds.forEach { (typeId, feed) -> if (typeId in sortIds) feeds[typeId] = feed }
        // 新加载的分类先删再放、移到末尾：encode 超上限时淘汰最久没刷新的，
        // 不然旧分类永远排在前面、新分类永远被截掉（17 个分类时第 17 个锁死）。
        snapshot.feeds.forEach { (typeId, feed) ->
            feeds.remove(typeId)
            feeds[typeId] = feed
        }
        return Snapshot(
            apiUrl = snapshot.apiUrl,
            sourceKey = snapshot.sourceKey,
            sourceName = snapshot.sourceName,
            sourceStyle = snapshot.sourceStyle,
            apiLogo = snapshot.apiLogo,
            savedAt = snapshot.savedAt,
            sorts = snapshot.sorts,
            // 已确认的空推荐就是空：不许 ifEmpty 把旧推荐复活。推荐失败时
            // 调用方保留旧推荐并原样带上旧 recommendAt，合并只认新快照这一份。
            recommend = snapshot.recommend,
            feeds = feeds,
            sourceFingerprint = snapshot.sourceFingerprint.ifEmpty { old.sourceFingerprint },
            sortsAt = if (snapshot.sortsAt > 0) snapshot.sortsAt else old.sortsAt,
            recommendAt = snapshot.recommendAt,
        )
    }

    fun clear() {
        dir().listFiles()?.forEach { it.delete() }
    }

    /** 太旧的、超出份数的删掉；返回释放的字节数 */
    fun trim(maxAgeMs: Long = CachePrefs.snapshotExpireMs): Long {
        val files = dir().listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: return 0L
        val now = System.currentTimeMillis()
        var freed = 0L
        var kept = 0
        files.forEach { file ->
            // tmp 只删够旧的孤儿（新鲜的可能是别的线程写一半的），且不占份数名额
            val drop = when {
                file.name.endsWith(".tmp") -> CacheFileIo.isOrphanTmp(file, now)
                HomeSnapshotPolicy.isExpired(now, file.lastModified(), maxAgeMs) -> true
                kept >= CachePrefs.snapshotMaxFiles -> true
                else -> {
                    kept++
                    false
                }
            }
            if (drop) {
                val size = file.length()
                if (file.delete()) freed += size
            }
        }
        return freed
    }

    /** 总字节、份数、超过 [staleMs] 没更新的字节 */
    fun usage(staleMs: Long): Triple<Long, Int, Long> {
        val files = dir().listFiles()?.filter { it.isFile } ?: return Triple(0L, 0, 0L)
        val now = System.currentTimeMillis()
        return Triple(
            files.sumOf { it.length() },
            files.count { it.name.endsWith(".json") },
            files.filter { HomeSnapshotPolicy.isExpired(now, it.lastModified(), staleMs) || it.name.endsWith(".tmp") }.sumOf { it.length() },
        )
    }

    private fun readFile(file: File, apiUrl: String, sourceKey: String?): Snapshot? {
        if (!file.isFile || file.length() > MAX_SNAPSHOT_BYTES) return null
        if (HomeSnapshotPolicy.isExpired(System.currentTimeMillis(), file.lastModified(), CachePrefs.snapshotExpireMs)) return null
        return runCatching {
            val root = JSONObject(file.readText())
            if (root.optInt("v") != VERSION || root.optString("api") != apiUrl) return null
            if (sourceKey != null && root.optString("key") != sourceKey) return null
            decode(root)
        }.getOrNull()
    }

    // ---------------------------------------------------------------- 编码

    /**
     * 写盘时保留的分类第一页：超上限淘汰最久没刷新的（合并时新刷新的移到
     * 末尾，所以取尾部），但首个分类钉住不淘汰——冷启动默认落首分类，
     * 它被淘汰秒开就没内容。首分类不在 feeds 里时直接取尾部上限个。
     */
    internal fun cappedFeeds(s: Snapshot): List<Map.Entry<String, Feed>> {
        val entries = s.feeds.entries.toList()
        if (entries.size <= MAX_FEEDS) return entries
        val pinned = entries.firstOrNull { it.key == s.sorts.firstOrNull()?.id }
            ?: return entries.takeLast(MAX_FEEDS)
        return listOf(pinned) + entries.filter { it.key != pinned.key }.takeLast(MAX_FEEDS - 1)
    }

    internal fun encode(s: Snapshot): JSONObject {
        val feeds = JSONObject()
        cappedFeeds(s).forEach { (typeId, feed) ->
            feeds.put(typeId, JSONObject()
                .put("pc", feed.pageCount)
                .put("limit", feed.limit)
                .put("videos", videos(feed.videos)))
        }
        return JSONObject()
            .put("v", VERSION)
            .put("api", s.apiUrl)
            .put("key", s.sourceKey)
            .put("name", s.sourceName)
            .put("style", s.sourceStyle)
            .put("logo", s.apiLogo)
            .put("at", s.savedAt)
            .put("sorts", JSONArray().apply { s.sorts.forEach { put(sort(it)) } })
            .put("recommend", videos(s.recommend))
            .put("feeds", feeds)
            .put("fp", s.sourceFingerprint)
            .put("sat", s.sortsAt)
            .put("rat", s.recommendAt)
    }

    internal fun decode(root: JSONObject): Snapshot {
        val feeds = LinkedHashMap<String, Feed>()
        root.optJSONObject("feeds")?.let { obj ->
            obj.keys().forEach { typeId ->
                val f = obj.optJSONObject(typeId) ?: return@forEach
                feeds[typeId] = Feed(f.optInt("pc", 1), f.optInt("limit"), videosOf(f.optJSONArray("videos")))
            }
        }
        val sorts = ArrayList<MovieSort.SortData>()
        root.optJSONArray("sorts")?.let { arr -> for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { sorts += sortOf(it) } }
        return Snapshot(
            apiUrl = root.optString("api"),
            sourceKey = root.optString("key"),
            sourceName = root.optString("name"),
            sourceStyle = root.optString("style"),
            apiLogo = root.optString("logo"),
            savedAt = root.optLong("at"),
            sorts = sorts,
            recommend = videosOf(root.optJSONArray("recommend")),
            feeds = feeds,
            sourceFingerprint = root.optString("fp"),
            sortsAt = root.optLong("sat"),
            recommendAt = root.optLong("rat"),
        )
    }

    private fun sort(s: MovieSort.SortData): JSONObject {
        val filters = JSONArray()
        s.filters.orEmpty().forEach { f ->
            val values = JSONArray()
            f.values.orEmpty().forEach { (name, value) -> values.put(JSONArray().put(name).put(value)) }
            filters.put(JSONObject().put("key", f.key).put("name", f.name).put("values", values))
        }
        return JSONObject()
            .put("id", s.id).put("name", s.name).put("sort", s.sort)
            .put("flag", s.flag).put("style", s.style)
            .put("filters", filters)
    }

    private fun sortOf(o: JSONObject): MovieSort.SortData {
        val data = MovieSort.SortData(o.optString("id"), o.optString("name"))
        data.sort = o.optInt("sort", -1)
        data.flag = o.optString("flag").ifEmpty { null }
        data.style = o.optString("style").ifEmpty { null }
        o.optJSONArray("filters")?.let { arr ->
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                val filter = MovieSort.SortFilter()
                filter.key = f.optString("key")
                filter.name = f.optString("name")
                filter.values = LinkedHashMap<String, String>().also { map ->
                    f.optJSONArray("values")?.let { values ->
                        for (j in 0 until values.length()) {
                            val pair = values.optJSONArray(j) ?: continue
                            map[pair.optString(0)] = pair.optString(1)
                        }
                    }
                }
                data.filters.add(filter)
            }
        }
        return data
    }

    private fun videos(list: List<Movie.Video>) = JSONArray().apply {
        list.take(MAX_VIDEOS).forEach { v ->
            put(JSONObject()
                .put("id", v.id).put("name", v.name).put("pic", v.pic).put("note", v.note)
                .put("year", v.year).put("type", v.type).put("area", v.area).put("tid", v.tid)
                .put("sk", v.sourceKey).put("tag", v.tag).put("yt", v.yearText)
                .put("action", v.action).put("style", v.style))
        }
    }

    private fun videosOf(arr: JSONArray?): List<Movie.Video> {
        if (arr == null) return emptyList()
        val out = ArrayList<Movie.Video>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += Movie.Video().apply {
                id = o.optString("id")
                name = o.optString("name")
                pic = o.optString("pic")
                note = o.optString("note")
                year = o.optInt("year")
                type = o.optString("type")
                area = o.optString("area")
                tid = o.optInt("tid")
                sourceKey = o.optString("sk").ifEmpty { null }
                tag = o.optString("tag")
                yearText = o.optString("yt")
                action = o.optString("action").ifEmpty { null }
                style = o.optString("style").ifEmpty { null }
            }
        }
        return out
    }

    private fun nameOf(apiUrl: String, sourceKey: String) = md5(apiUrl) + "_" + md5(sourceKey) + ".json"

    private fun md5(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
