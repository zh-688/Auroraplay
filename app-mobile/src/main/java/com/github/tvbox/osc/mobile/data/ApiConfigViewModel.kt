package com.github.tvbox.osc.mobile.data

import android.app.Activity
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.tvbox.osc.api.ApiConfig
import com.github.tvbox.osc.mobile.AppName
import com.github.tvbox.osc.util.PrefsConfig
import com.github.tvbox.osc.util.HistoryHelper
import com.github.tvbox.osc.util.Prefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume

sealed interface ApiStatus {
    data object Idle : ApiStatus
    data class Loading(val step: String = "正在切换接口...") : ApiStatus
    data class Ok(val message: String) : ApiStatus
    data class Fail(val message: String) : ApiStatus
}

/** 一条已保存的接口，存储格式同 core：名字 + 制表符 + 地址 */
data class ApiLine(val name: String, val url: String, val raw: String) {
    val isUnsupported: Boolean get() = isUnsupportedApiUrl(url)
}

/**
 * 接口切换代次：每次新切换/取消都递增。排队中的旧目标拿到锁时发现
 * 代次过期直接跳过（最新一次胜出）；正在跑的底层加载不可真取消，
 * 完成后发现过期就走回滚、不把目标设为当前。
 */
internal class ActivationGate {
    private val generation = AtomicLong()

    fun next(): Long = generation.incrementAndGet()
    fun invalidate(): Long = generation.incrementAndGet()
    fun isCurrent(gen: Long): Boolean = generation.get() == gen
}

/** 接口配置列表 */
class ApiConfigViewModel : ViewModel() {
    // Shared across page/view-model recreation. A late stop/rollback must never
    // tear down a service started by a subsequent selection.
    companion object {
        private val activationMutex = Mutex()
        private val activationGate = ActivationGate()
        val ALL_FILES_ACCESS_MESSAGE =
            "这个本地接口需要开启「所有文件访问」权限才能读取：系统设置 → 应用 → ${AppName} → 权限 → 所有文件访问，开启后重新点选"
    }

    private val _lines = MutableStateFlow<List<ApiLine>>(emptyList())
    val lines: StateFlow<List<ApiLine>> = _lines.asStateFlow()

    private val _activeUrl = MutableStateFlow("")
    val activeUrl: StateFlow<String> = _activeUrl.asStateFlow()

    private val _status = MutableStateFlow<ApiStatus>(ApiStatus.Idle)
    val status: StateFlow<ApiStatus> = _status.asStateFlow()

    /** 存储层已做权限守卫，这里再兜一层：写共享目录失败只报失败，不让异常冒泡崩掉。 */
    private suspend fun <T> storeCall(fallback: T, block: () -> T): T = try {
        withContext(Dispatchers.IO) { block() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        fallback
    }

    init {
        refresh()
    }

    fun refresh() {
        _activeUrl.value = Prefs.get(PrefsConfig.API_URL, "")
        _lines.value = readLines().map {
            ApiLine(HistoryHelper.getApiLineName(it), HistoryHelper.getApiLineUrl(it), it)
        }
    }

    /** 批量导入本地 py/js，并生成聚合的“自定义站源”接口。 */
    fun importLocalScripts(
        activity: Activity,
        uris: List<Uri>,
        onDone: (Int) -> Unit = {},
    ) {
        viewModelScope.launch {
            val count = storeCall(0) {
                LocalScriptSourceStore.importUris(activity.applicationContext, uris)
            }
            if (count <= 0) {
                onDone(0)
                return@launch
            }
            ensureCustomSourceLine()
            activate(activity, LocalScriptSourceStore.aggregateApi()) {
                onDone(count)
            }
        }
    }

    /** 清除聚合自定义站源及其接口记录；目录删不掉（如没权限）时保留原样并报失败。 */
    fun removeCustomSources(activity: Activity, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val wasActive = _activeUrl.value == LocalScriptSourceStore.aggregateApi()
            val cleared = storeCall(false) { LocalScriptSourceStore.deleteAll() }
            if (!cleared && LocalScriptSourceStore.records().isNotEmpty()) {
                refresh()
                onDone(false)
                return@launch
            }
            val remaining = readLines().filter {
                HistoryHelper.getApiLineUrl(it) != LocalScriptSourceStore.aggregateApi()
            }
            Prefs.put(PrefsConfig.API_LINE_LIST, ArrayList(remaining))
            refresh()
            if (wasActive) {
                val next = remaining.firstOrNull()?.let { HistoryHelper.getApiLineUrl(it) }
                if (next.isNullOrBlank()) {
                    Prefs.put(PrefsConfig.API_URL, "")
                    ApiConfig.get().clearAllSources()
                    onDone(true)
                } else {
                    activate(activity, next) { onDone(true) }
                }
            } else {
                onDone(true)
            }
        }
    }

    fun addCustomHttpSource(
        activity: Activity,
        name: String,
        key: String,
        apiUrl: String,
        siteType: Int = 4,
        ext: String? = null,
        header: String? = null,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val added = storeCall(false) {
                LocalScriptSourceStore.addHttpSource(name, key, apiUrl, siteType, ext, header)
            }
            if (!added) {
                onDone(false)
                return@launch
            }
            ensureCustomSourceLine()
            activate(activity, LocalScriptSourceStore.aggregateApi()) {
                onDone(true)
            }
        }
    }

    fun updateCustomSource(
        activity: Activity,
        record: LocalScriptSourceStore.Record,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val updated = storeCall(false) {
                LocalScriptSourceStore.updateRecord(record)
            }
            if (!updated) {
                onDone(false)
                return@launch
            }
            ensureCustomSourceLine()
            activate(activity, LocalScriptSourceStore.aggregateApi()) {
                onDone(true)
            }
        }
    }

    /**
     * 隐藏/显示一条自定义站源：目录表 hide:1，首页站源切换与搜索不显示。
     * 当前接口就是聚合时重新激活让它立即生效；当前是别的接口时只落盘，
     * 不擅自把用户切到自定义站源接口。
     */
    fun setCustomSourceHidden(
        activity: Activity,
        record: LocalScriptSourceStore.Record,
        hidden: Boolean,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val updated = storeCall(false) {
                LocalScriptSourceStore.updateRecord(record.copy(hidden = hidden))
            }
            if (!updated) {
                onDone(false)
                return@launch
            }
            if (_activeUrl.value == LocalScriptSourceStore.aggregateApi()) {
                activate(activity, LocalScriptSourceStore.aggregateApi()) { onDone(true) }
            } else {
                onDone(true)
            }
        }
    }

    /** 更换一条自定义站源的脚本文件；成功后重新激活聚合，新文件立即生效。 */
    fun replaceCustomSourceFile(
        activity: Activity,
        record: LocalScriptSourceStore.Record,
        uri: Uri,
        onDone: (LocalScriptSourceStore.ReplaceResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = storeCall(
                LocalScriptSourceStore.ReplaceResult(LocalScriptSourceStore.ReplaceStatus.FAILED),
            ) {
                LocalScriptSourceStore.replaceScriptFile(activity.applicationContext, record, uri)
            }
            if (!result.ok) {
                onDone(result)
                return@launch
            }
            ensureCustomSourceLine()
            activate(activity, LocalScriptSourceStore.aggregateApi()) {
                onDone(result)
            }
        }
    }

    fun deleteCustomSource(
        activity: Activity,
        id: String,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val deleted = storeCall(false) { LocalScriptSourceStore.deleteRecord(id) }
            if (!deleted) {
                onDone(false)
                return@launch
            }
            if (LocalScriptSourceStore.records().isEmpty()) {
                removeCustomSources(activity) { cleared -> onDone(cleared) }
            } else {
                ensureCustomSourceLine()
                activate(activity, LocalScriptSourceStore.aggregateApi()) { onDone(true) }
            }
        }
    }

    fun reorderCustomSources(
        orderedKeys: List<String>,
        onDone: (Boolean) -> Unit = {},
    ) {
        viewModelScope.launch {
            val changed = storeCall(false) {
                LocalScriptSourceStore.reorderRecordsByKeys(orderedKeys)
            }
            if (changed && _activeUrl.value == LocalScriptSourceStore.aggregateApi()) {
                ApiConfig.get().reorderSources(orderedKeys)
            }
            onDone(changed)
        }
    }

    /** 扫描本地 Shiguang/sources 目录并同步 .py/.js 站源。 */
    fun syncLocalScriptSources(
        activity: Activity,
        activateIfAvailable: Boolean = false,
        reloadIfActive: Boolean = true,
        force: Boolean = false,
        onDone: (LocalScriptSourceStore.SyncResult) -> Unit = {},
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { LocalScriptSourceStore.syncDirectory(force = force) }
            if (!result.readable) {
                onDone(result)
                return@launch
            }
            val aggregateUrl = LocalScriptSourceStore.aggregateApi()
            val wasActive = _activeUrl.value == aggregateUrl
            if (result.total > 0) {
                ensureCustomSourceLine(preservePosition = true)
                val shouldActivate = (wasActive && (reloadIfActive || result.changed)) ||
                    (activateIfAvailable && (_activeUrl.value.isBlank() || wasActive))
                if (shouldActivate) {
                    activate(activity, aggregateUrl) { onDone(result) }
                } else {
                    onDone(result)
                }
            } else {
                val linesNow = readLines()
                if (linesNow.any { HistoryHelper.getApiLineUrl(it) == aggregateUrl }) {
                    val remaining = linesNow.filter { HistoryHelper.getApiLineUrl(it) != aggregateUrl }
                    Prefs.put(PrefsConfig.API_LINE_LIST, ArrayList(remaining))
                    refresh()
                }
                if (wasActive) {
                    val next = readLines().firstOrNull()?.let { HistoryHelper.getApiLineUrl(it) }
                    if (next.isNullOrBlank()) {
                        Prefs.put(PrefsConfig.API_URL, "")
                        ApiConfig.get().clearAllSources()
                        refresh()
                        onDone(result)
                    } else {
                        activate(activity, next) { onDone(result) }
                    }
                } else {
                    onDone(result)
                }
            }
        }
    }

    private fun ensureCustomSourceLine(preservePosition: Boolean = false) {
        val url = LocalScriptSourceStore.aggregateApi()
        val line = HistoryHelper.buildApiLine(LocalScriptSourceStore.configName(), url)
        writeLines { list ->
            val existing = list.indexOfFirst { HistoryHelper.getApiLineUrl(it) == url }
            if (preservePosition && existing >= 0) {
                list[existing] = line
            } else {
                list.removeAll { HistoryHelper.getApiLineUrl(it) == url }
                list.add(0, line)
            }
        }
    }

    /** original 为空是新增，否则是编辑那条 */
    fun save(
        original: ApiLine?,
        name: String,
        url: String,
        activity: Activity,
        onDone: () -> Unit,
    ) {
        val wasActive = original != null && original.url == _activeUrl.value
        writeLines { list ->
            val line = HistoryHelper.buildApiLine(name, url)
            if (original == null) {
                list.removeAll { HistoryHelper.getApiLineUrl(it) == url }
                list.add(0, line)
            } else {
                val index = list.indexOfFirst { it == original.raw }
                if (index >= 0) list[index] = line else list.add(0, line)
            }
        }
        if (original == null || wasActive) activate(activity, url, onDone = onDone) else onDone()
    }

    /** 切换到某条已保存的接口；force 用于失败后原地重试 */
    fun apply(line: ApiLine, activity: Activity, force: Boolean = false, onDone: () -> Unit) {
        // 权限事后被关再点选本地接口：明确说清缺什么、去哪开，别只报含糊的加载失败。
        // 界面层会先弹窗引导授权并自动重试，这里是绕过界面时的兜底。
        if (LocalScriptSourceStore.needsAllFilesAccess(activity, line.url) &&
            !LocalScriptSourceStore.hasAllFilesAccess()
        ) {
            _status.value = ApiStatus.Fail(ALL_FILES_ACCESS_MESSAGE)
            return
        }
        if (LocalScriptSourceStore.isAggregate(line.url)) {
            viewModelScope.launch {
                val result = withContext(Dispatchers.IO) { LocalScriptSourceStore.syncDirectory() }
                if (result.readable && result.total == 0) {
                    val wasActive = _activeUrl.value == line.url
                    val remaining = readLines().filter { HistoryHelper.getApiLineUrl(it) != line.url }
                    Prefs.put(PrefsConfig.API_LINE_LIST, ArrayList(remaining))
                    refresh()
                    if (wasActive) {
                        val next = remaining.firstOrNull()?.let { HistoryHelper.getApiLineUrl(it) }
                        if (next.isNullOrBlank()) {
                            Prefs.put(PrefsConfig.API_URL, "")
                            ApiConfig.get().clearAllSources()
                            refresh()
                            onDone()
                        } else {
                            activate(activity, next, onDone = onDone)
                        }
                    } else {
                        onDone()
                    }
                    return@launch
                }
                if (result.total > 0) ensureCustomSourceLine(preservePosition = true)
                activate(activity, line.url, forceNetwork = force, onDone = onDone)
            }
            return
        }
        if (line.url == _activeUrl.value && !force) {
            onDone()
            return
        }
        // force（失败重试）必须真联网，不许再走缓存优先假装刷新。
        activate(activity, line.url, forceNetwork = force, onDone = onDone)
    }

    fun remove(line: ApiLine, activity: Activity, onDone: () -> Unit) {
        val remaining = mutableListOf<String>()
        writeLines { list ->
            list.remove(line.raw)
            remaining += list
        }
        if (line.url == _activeUrl.value) {
            val next = remaining.firstOrNull()
            if (next == null) {
                Prefs.put(PrefsConfig.API_URL, "")
                ApiConfig.get().clearAllSources()
                refresh()
                onDone()
                return
            }
            activate(activity, HistoryHelper.getApiLineUrl(next), onDone = onDone)
            return
        }
        // 删的不是当前接口：列表已落盘，照样回调，界面才有删除提示。
        onDone()
    }

    /** 拖拽排序，结果立即落盘 */
    fun move(from: Int, to: Int) {
        val list = _lines.value
        if (from !in list.indices || to !in list.indices || from == to) return
        writeLines { raw ->
            val moved = raw.removeAt(from)
            raw.add(to, moved)
        }
    }

    fun clearStatus() {
        _status.value = ApiStatus.Idle
    }

    private fun readLines(): MutableList<String> =
        Prefs.get(PrefsConfig.API_LINE_LIST, ArrayList<String>())
            .filter { it.isNotBlank() }
            .toMutableList()

    private fun writeLines(block: (MutableList<String>) -> Unit) {
        val before = readLines()
        val list = before.toMutableList()
        block(list)
        // 列表没变（同步时确保聚合行已在原位等）不重写 Prefs。
        if (list != before) Prefs.put(PrefsConfig.API_LINE_LIST, ArrayList(list))
        refresh()
    }

    /**
     * 取消正在进行的接口切换：弹窗先关（status 立即回 Idle），底层
     * 加载不可真取消，代次作废后它完成时走回滚、不把目标设为当前，
     * 不留半状态。界面需提示“正在恢复原接口”。
     */
    fun cancelActivation() {
        activationGate.invalidate()
        if (_status.value is ApiStatus.Loading) _status.value = ApiStatus.Idle
    }

    private fun activate(
        activity: Activity,
        target: String,
        forceNetwork: Boolean = false,
        onDone: () -> Unit,
    ) {
        if (LocalScriptSourceStore.needsAllFilesAccess(activity, target) &&
            !LocalScriptSourceStore.hasAllFilesAccess()
        ) {
            _status.value = ApiStatus.Fail(ALL_FILES_ACCESS_MESSAGE)
            return
        }
        // 最新一次胜出：新切换作废排队中的旧目标，旧目标拿到锁直接跳过，
        // 不再逐个执行排队切换。正在跑的那次完成时发现过期走回滚。
        val generation = activationGate.next()
        _status.value = ApiStatus.Loading("正在切换接口...")
        viewModelScope.launch {
            // 实际改配置的区段不可取消（底层解析/回滚必须走完才不留
            // 半状态），可取消性靠代次作废 + 回滚实现，mutex 保串行。
            withContext(NonCancellable) {
                activationMutex.withLock {
                    if (!activationGate.isCurrent(generation)) return@withLock
                    val previous = Prefs.get(PrefsConfig.API_URL, "").orEmpty().trim()
                    rememberHome(previous)
                    restoreHome(target)
                    _status.value = ApiStatus.Loading("正在切换接口...")
                    if (previous != target) Prefs.put(PrefsConfig.API_URL, target)
                    HistoryHelper.setApiHistory(target)
                    refresh()

                    val result = if (isUnsupportedApiUrl(target)) {
                        false to UNSUPPORTED_API_MESSAGE
                    } else activateTraditional(activity, useCache = !forceNetwork, generation = generation, targetUrl = target)
                    if (!activationGate.isCurrent(generation)) {
                        // 被取消/被新切换顶替：不把目标留作当前，走回滚。
                        // status 已被取消方/新切换接管，这里不覆盖。
                        restorePrevious(activity, previous, target, generation)
                        return@withLock
                    }
                    if (result.first) {
                        // 用了缓存配置时 result.second 是缓存告知，界面 toast。
                        _status.value = ApiStatus.Ok(result.second.trim())
                        onDone()
                    } else {
                        _status.value = ApiStatus.Loading("正在恢复上一个接口...")
                        val restored = restorePrevious(activity, previous, target, generation)
                        // 回滚途中被取消/顶替：status 已归别人，不再弹失败。
                        if (!activationGate.isCurrent(generation)) return@withLock
                        _status.value = ApiStatus.Fail(
                            when {
                                restored -> result.second
                                previous == target ->
                                    result.second + "\n当前接口加载失败，仍保留为当前接口，可重试"
                                else ->
                                    result.second + "\n原接口也无法恢复，已清空当前接口，请重新选择"
                            },
                        )
                    }
                }
            }
        }
    }

    private suspend fun activateTraditional(
        activity: Activity,
        useCache: Boolean = true,
        generation: Long? = null,
        targetUrl: String? = null,
    ): Pair<Boolean, String> {
        // Python 预热与配置加载并行（缓存配置里有 .py 才热）。
        ApiConfig.get().warmPythonForConfig(Prefs.get(PrefsConfig.API_URL, ""))
        var notice = ""
        var error = ""
        // 配置读/解析在 ApiConfig 内部已挪后台，这里再套 IO 兜底，
        // 不让任何同步段落在主线程。
        val ok = withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { cont ->
                ApiConfig.get().loadConfig(useCache, object : ApiConfig.LoadConfigCallback {
                    override fun success() {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun error(msg: String) {
                        error = msg
                        if (cont.isActive) cont.resume(false)
                    }

                    override fun notice(msg: String) {
                        // 缓存优先/兜底缓存的告知，成功后透传给界面 toast，
                        // 不再无声假成功。
                        if (msg.isNotBlank()) notice = msg
                    }
                }, activity)
            }
        }
        if (!ok) {
            val message = error.takeIf {
                it.isNotBlank() && it != "-1" && it != "接口已切换"
            } ?: "加载失败，检查地址或网络"
            return false to message
        }
        if (ApiConfig.get().homeSourceBean.api.orEmpty().contains(".py")) {
            ApiConfig.get().warmPythonNow()
        }
        val spider = ApiConfig.get().spider.orEmpty()
        if (spider.isNotEmpty()) {
            // jar 后台加载与首页并行，不再挡切接口；真正用 jar 时闸门等它装好。
            // 加载失败只提示不回滚接口（与冷启动一致，jar 本就是可选扩展）。
            // jar 是后台异步的：回调回来时用户可能已切走/取消，旧接口的
            // jar 提示不能盖掉新接口的状态，代次与当前地址都对上才报。
            val jarGeneration = generation
            val jarTarget = targetUrl ?: Prefs.get(PrefsConfig.API_URL, "")
            fun jarStatusCurrent(): Boolean =
                (jarGeneration == null || activationGate.isCurrent(jarGeneration)) &&
                    Prefs.get(PrefsConfig.API_URL, "") == jarTarget
            ApiConfig.get().loadJar(true, spider, object : ApiConfig.LoadConfigCallback {
                override fun success() = Unit
                override fun error(msg: String) {
                    if (jarStatusCurrent()) _status.value = ApiStatus.Fail(msg)
                }
                override fun notice(msg: String) {
                    if (msg.isNotBlank() && jarStatusCurrent()) _status.value = ApiStatus.Ok(msg)
                }
            })
        }
        return true to notice
    }

    private fun rememberHome(url: String) {
        if (url.isNotEmpty()) Prefs.put(PrefsKeys.apiHome(md5Hex(url)), Prefs.get(PrefsConfig.HOME_API, ""))
    }

    private fun restoreHome(url: String) {
        Prefs.put(PrefsConfig.HOME_API, Prefs.get(PrefsKeys.apiHome(md5Hex(url)), ""))
    }

    /**
     * 切换失败/被取消：把当前接口恢复成上一个，返回是否恢复成功。
     * 回滚不可行（无上一个、旧 URL 已不在列表、旧接口不支持、恢复
     * 加载也失败）时不把坏接口留作当前：清 API_URL 与站源，用户
     * 重新选择。previous==failed（重试当前接口）是例外，保留当前
     * 接口供重试，由调用方明确提示。
     */
    private suspend fun restorePrevious(
        activity: Activity,
        previous: String,
        failed: String,
        generation: Long? = null,
    ): Boolean {
        if (previous == failed) return false
        // 编辑当前接口时旧 URL 已被替换掉，回滚会指向列表里不存在的条目
        val stillListed = previous.isNotEmpty() &&
            readLines().any { HistoryHelper.getApiLineUrl(it) == previous }
        if (!stillListed || isUnsupportedApiUrl(previous)) {
            Prefs.put(PrefsConfig.API_URL, "")
            ApiConfig.get().clearAllSources()
            refresh()
            return false
        }
        Prefs.put(PrefsConfig.API_URL, previous)
        restoreHome(previous)
        refresh()
        val restored = activateTraditional(activity, generation = generation, targetUrl = previous).first
        if (!restored) {
            Prefs.put(PrefsConfig.API_URL, "")
            ApiConfig.get().clearAllSources()
            refresh()
        }
        return restored
    }

}
