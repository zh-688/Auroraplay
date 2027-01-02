package com.github.tvbox.osc.mobile.data

import com.github.catvod.crawler.JsLoader
import com.github.catvod.crawler.Spider
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.bean.AbsSortXml
import com.github.tvbox.osc.bean.AbsXml
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.MovieSort
import com.github.tvbox.osc.bean.SourceBean
import com.github.tvbox.osc.util.OkGoHelper
import com.github.tvbox.osc.viewmodel.SourceViewModel
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * 站源前台网关（第 3 批）：首页/详情/搜索（含文件夹、简介链接分类）统一
 * 从这里发分类、列表、详情、播放、搜索请求，不再各 ViewModel 自己
 * 新建 SourceViewModel、自己写超时、自己掐搜索网络。
 *
 * 只包前台旧逻辑，不改宿主面：core 的 SourceViewModel / ApiConfig 类名、
 * 方法、spThreadPool 等静态面原样保留，jar 源按名引用、py/js 源的宿主
 * 接口、本地包的 jar/py/js 装载路径都不经过这里、也不受影响。接口配置
 * 加载/切换、站源增删排序、解析器与网页嗅探仍走各自原入口。
 *
 * 每个页面（ViewModel）持一份网关实例：首页的取消只掐首页在飞请求，
 * 不误伤文件夹/详情；同一网关内每请求仍新建一份 SourceViewModel +
 * 一份 future，旧请求的迟到结果只能完成自己那份，超时/协程取消连带
 * 取消 future（见 [awaitResult]）。界面状态的代次守卫（requestId/token）
 * 仍在各 ViewModel：它还管快照、缓存、历史等非网络步骤，网关不接管。
 *
 * 超时口径与迁移前逐项一致：分类/列表/详情/播放 30 秒，搜索 25 秒
 * （搜索页另有 15 秒单源调度超时在 SearchViewModel，语义不同，不合并）。
 */
internal class SourceGateway {

    /** 最近一次首页分类请求的实例，取消首页时按它掐 sort/list 任务。 */
    private var homeSource: SourceViewModel? = null

    /** 在飞列表请求的实例登记：切分类/换源时按各自源键取消。 */
    private val activeListSources = LinkedHashMap<SourceViewModel, String>()

    // ---- ApiConfig 前台读面（首页/详情/搜索用到的那部分） ----

    fun hasSources(): Boolean = ApiConfig.get().sourceBeanList.isNotEmpty()

    fun homeSourceBean(): SourceBean = ApiConfig.get().homeSourceBean

    fun source(key: String): SourceBean? = ApiConfig.get().getSource(key)

    /** 可见站源（hide:1 不进前台列表）；配置解析中途取不到时按空表。 */
    fun visibleSources(): List<SourceBean> =
        runCatching { ApiConfig.get().sourceBeanList.visibleSources() }.getOrDefault(emptyList())

    fun switchSources(): List<SourceBean> = ApiConfig.get().getSwitchSourceBeanList()

    fun logo(): String = ApiConfig.get().logo.orEmpty()

    /** 切首页站源：找不到返回 null 且不动当前源，找到才写回 ApiConfig。 */
    fun switchHomeSource(key: String): SourceBean? {
        val bean = ApiConfig.get().getSource(key) ?: return null
        ApiConfig.get().setSourceBean(bean)
        return bean
    }

    fun setHomeSource(bean: SourceBean) {
        ApiConfig.get().setSourceBean(bean)
    }

    /** push:// 回跳的推送源：当前源本身是推送源就用它，否则用配置的推送源。 */
    fun pushSourceFor(key: String): SourceBean =
        ApiConfig.get().getSource(key)?.takeIf { it.isPush } ?: ApiConfig.get().pushSourceBean

    /**
     * 这个站源要用主 jar 时，在 IO 线程等后台 jar 装好再发请求；
     * py/js/type4 和自带 jar 的站源直接放行。等待上限在 ApiConfig 闸门里，
     * 等待不吃下面的请求超时（调用方在发请求前先 await 本函数）。
     */
    private fun needsMainJar(sourceKey: String): Boolean {
        val bean = ApiConfig.get().getSource(sourceKey) ?: return false
        val api = bean.api.orEmpty()
        return bean.type == 3 && bean.jar.isNullOrEmpty() &&
            !ApiConfig.isPyApi(api) && !ApiConfig.isJsApi(api)
    }

    /** 这个源现在发请求会不会卡在等主 jar：搜索单源超时顺延判断用。 */
    fun jarWaitPending(sourceKey: String): Boolean =
        needsMainJar(sourceKey) && ApiConfig.get().isJarLoadPending()

    suspend fun awaitJarIfNeeded(sourceKey: String) {
        if (needsMainJar(sourceKey)) withContext(Dispatchers.IO) { ApiConfig.get().awaitJarLoad() }
    }

    // ---- 分类（homeContent） ----

    /** 首页分类：登记实例供 [cancelHome] 掐断，与旧 loadHome 一致。 */
    suspend fun homeCategories(sourceKey: String): AbsSortXml? {
        awaitJarIfNeeded(sourceKey)
        val requestSource = SourceViewModel()
        homeSource = requestSource
        // type4 的 getSort 在发起线程同步等 extend 拉取（最长 20 秒）：
        // 必须在 IO 线程发起，绝不能堵主线程冻界面。
        return runRequest(CategoriesTimeoutMs, Dispatchers.IO) {
            requestSource.getSort(sourceKey)
        }
    }

    /** 精选下拉重拉等非首页加载的分类请求：不登记，不被取消首页误掐。 */
    suspend fun categories(sourceKey: String): AbsSortXml? {
        awaitJarIfNeeded(sourceKey)
        val requestSource = SourceViewModel()
        return runRequest(CategoriesTimeoutMs, Dispatchers.IO) {
            requestSource.getSort(sourceKey)
        }
    }

    fun clearCategoriesCache(sourceKey: String) {
        SourceViewModel.clearSortCache(sourceKey)
    }

    fun seedCategoriesCache(
        sourceKey: String,
        sorts: List<MovieSort.SortData>,
        recommend: List<Movie.Video>,
    ): Boolean = SourceViewModel.seedSortCache(sourceKey, sorts, recommend)

    // ---- 列表（categoryContent） ----

    suspend fun list(sortData: MovieSort.SortData, page: Int, sourceKey: String): AbsXml? =
        trackedList(sourceKey) { it.getList(sortData, page) }

    suspend fun list(
        sourceKey: String,
        id: String,
        page: Int,
        filters: Map<String, String>,
    ): AbsXml? = trackedList(sourceKey) { it.getList(sourceKey, id, page, filters) }

    private suspend fun trackedList(
        sourceKey: String,
        start: (SourceViewModel) -> CompletableFuture<AbsXml>,
    ): AbsXml? {
        awaitJarIfNeeded(sourceKey)
        val requestSource = SourceViewModel()
        activeListSources[requestSource] = sourceKey
        try {
            return runRequest(ListTimeoutMs, Dispatchers.IO) { start(requestSource) }
        } finally {
            activeListSources -= requestSource
        }
    }

    // ---- 详情 / 播放 ----

    suspend fun detail(sourceKey: String, vodId: String): AbsXml? {
        awaitJarIfNeeded(sourceKey)
        val requestSource = SourceViewModel().apply { setResolvePushDetails(false) }
        return runRequest(DetailTimeoutMs, Dispatchers.IO) {
            requestSource.getDetail(sourceKey, vodId)
        }
    }

    suspend fun play(sourceKey: String, flag: String, url: String): JSONObject? {
        awaitJarIfNeeded(sourceKey)
        val requestSource = SourceViewModel().apply { setResolvePushDetails(false) }
        return runRequest(PlayTimeoutMs, Dispatchers.IO) {
            requestSource.getPlay(sourceKey, flag, "", url, "")
        }
    }

    // ---- 搜索 ----

    /**
     * 单站源搜索。dispatcher 由调用方给：整轮搜索用搜索专用线程池
     * （不占 Dispatchers.IO，详情要用那条），快搜用 IO。[urgent] 是
     * 用户正等着的详情回退快搜，提级排队，语义与旧调用一致。
     */
    suspend fun search(
        sourceKey: String,
        word: String,
        token: String,
        urgent: Boolean = false,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        page: Int = 1,
    ): AbsXml? {
        awaitJarIfNeeded(sourceKey)
        val requestSource = SourceViewModel()
        return runRequest(SearchTimeoutMs, dispatcher) {
            requestSource.getDetailFallbackSearch(sourceKey, word, token, urgent, page)
        }
    }

    // ---- 取消（集中旧的显式掐断，future 取消在 runRequest/awaitResult） ----

    /** 取消在飞首页请求（sort + list），与旧 invalidateHomeLoad 一致。 */
    fun cancelHome(sourceKey: String) {
        if (sourceKey.isNotEmpty()) homeSource?.cancelHomeRequests(sourceKey)
    }

    /**
     * 让旧列表请求失效：先按当前源键掐首页实例，再按每个在飞请求
     * 自己的源键逐个掐——换源后当前键已是新源，只按新键取消会漏掉
     * 旧源的慢分类，它会一直占着调用方的列表互斥锁。
     */
    fun cancelList(currentSourceKey: String) {
        if (currentSourceKey.isNotEmpty()) homeSource?.cancelList(currentSourceKey)
        activeListSources.toList().forEach { (requestSource, key) ->
            if (key.isNotEmpty()) requestSource.cancelList(key)
        }
    }

    /** 只掐某个源的搜索请求（单源超时用），其他源照常跑。 */
    fun cancelSearchSource(sourceKey: String) {
        runCatching { OkGoHelper.cancelTag("$SearchRequestTag|$sourceKey") }
        runCatching { Spider.cancelSearchCalls(sourceKey) }
        runCatching { JsLoader.stopSearch(sourceKey) }
    }

    /** 掐断还挂在网络上的搜索请求和搜索中的 JS 请求，详情/播放不受影响。 */
    fun cancelAllSearch() {
        runCatching { OkGoHelper.cancelTagPrefix(SearchRequestTag) }
        runCatching { Spider.cancelAllSearchCalls() }
        runCatching { JsLoader.stopSearch() }
    }

    companion object {
        const val CategoriesTimeoutMs = 30_000L
        const val ListTimeoutMs = 30_000L
        const val DetailTimeoutMs = 30_000L
        const val PlayTimeoutMs = 30_000L
        const val SearchTimeoutMs = 25_000L

        /** core 搜索请求的 tag，暂停/换词时按它掐断。 */
        private const val SearchRequestTag = "detail_fallback_search"

        /**
         * 统一的超时/取消/旧结果口径：[start] 在 [dispatcher] 上发起
         * 请求拿一份新 future（dispatcher 为 null 时在调用线程发起，
         * 仅测试用；生产请求一律给 IO/搜索池，分类发起会同步等
         * extend 拉取，绝不能落在主线程），[timeoutMs] 内等不到回
         * null，超时或协程取消连带取消 future，迟到结果完成不了
         * 已取消的 future、盖不到下一次请求。null 也是合法回包
         * （分类/播放失败）：发起同步抛、future 异常完成一律在这里
         * 转 null，各页面走自己已有的失败态/提示，不再有哪条路径
         * 因网关抛异常闪退；协程取消原样抛，不伪装成失败。但 future
         * 被外部显式取消（cancelList/cancelHome 掐旧请求）时抛出的
         * CancellationException 不是调用方协程被取消：调用方还活着
         * 就按失败回 null，别让它误以为自己被取消、跳过收尾。
         * [start] 同步阻塞期间超时（type4 等 extend）也要能取消已
         * 发起的 future：先登记再等，取消时按登记的那份掐。
         */
        internal suspend fun <T> runRequest(
            timeoutMs: Long,
            dispatcher: CoroutineDispatcher?,
            start: () -> CompletableFuture<T>,
        ): T? {
            val started = AtomicReference<CompletableFuture<T>?>(null)
            val result = try {
                withTimeoutOrNull(timeoutMs) {
                    val future = if (dispatcher == null) {
                        start().also { started.set(it) }
                    } else {
                        withContext(dispatcher) { start().also { started.set(it) } }
                    }
                    future.awaitResult()
                }
            } catch (e: CancellationException) {
                started.get()?.cancel(true)
                if (currentCoroutineContext().isActive) null else throw e
            } catch (_: Exception) {
                null
            }
            // 超时发生在 start 同步阻塞期间时 withTimeoutOrNull 直接回
            // null、没走到 awaitResult 的取消回调：已发起还没完成的
            // future 在这里补掐，合法的 null 回包 future 已完成不受影响。
            if (result == null) started.get()?.takeIf { !it.isDone }?.cancel(true)
            return result
        }
    }
}
