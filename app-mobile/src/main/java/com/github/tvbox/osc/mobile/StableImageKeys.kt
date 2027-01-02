package com.github.tvbox.osc.mobile

import coil3.intercept.Interceptor
import coil3.request.ImageResult
import com.github.tvbox.osc.mobile.cache.CachePrefs

/**
 * 图片缓存键去掉「每次都变」的查询参数。
 *
 * 不少站源（七牛、OSS、COS、CDN 鉴权）给的海报地址带时间戳和签名，比如
 * `xxx.jpg?imageView2/2/w/400&sign=…&t=…`：同一张图每次接口返回的地址都不一样，
 * Coil 默认按完整地址做内存/磁盘缓存的键，结果冷启动快照里的图刚从磁盘读出来，
 * 接口一返回地址一变又全部重新下载，看起来就是「明明加载过还是很慢、页面又闪一遍」。
 *
 * 这里只改缓存的键，请求照样用原地址（签名照样带上）。算法由用户在存储与缓存里选：
 * 老算法（默认）参数全去掉，签名怎么变都不重复下载，代价是靠参数区分图片的接口
 * 可能串图；新算法只去掉明确的签名参数，t/token/time 这类泛化参数可能就是图片
 * 身份（同路径靠它区分不同图），只有同时出现明确签名参数、确认这是签名地址时才
 * 连带去掉——单独出现一律不动，免得串图，代价是没认准的签名变化会多下载一次。
 */
internal object StableImageKeys : Interceptor {

    /** 明确的签名/鉴权参数：出现即确认是签名地址，本身去掉 */
    private val signatureNames = setOf(
        "sign", "signature", "sig", "auth", "auth_key", "authkey", "access_token",
        "keyname", "policy", "key-pair-id", "ossaccesskeyid",
        "q-sign-algorithm", "q-ak", "q-sign-time", "q-key-time", "q-header-list",
        "q-url-param-list", "q-signature", "hdnts", "wstime", "wssecret", "txtime", "txsecret",
    )
    private val signaturePrefixes = listOf("x-amz-", "x-oss-signature", "x-oss-expires", "x-oss-credential", "x-oss-date",
        "x-cos-security", "x-obs-", "x-goog-", "x-expires", "x-signature")

    /**
     * 泛化参数：时间戳/token/过期之类，签名地址里每次都变，但也常被普通接口
     * 当图片身份用（`a.jpg?t=1` 与 `t=2` 是两张图、无扩展名 `/thumb?t=…` 同理）。
     * 只在同地址已有明确签名参数时连带去掉，单独出现不动。
     */
    private val genericNames = setOf(
        "t", "ts", "_t", "_", "time", "timestamp", "stamp", "token", "token_v2", "ip",
        "e", "expires", "expire", "expiry", "deadline", "rand", "random", "nonce",
    )

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        if (request.diskCacheKey != null || request.memoryCacheKey != null) return chain.proceed()
        val url = when (val data = request.data) {
            is String -> data
            is coil3.Uri -> data.toString()
            else -> null
        } ?: return chain.proceed()
        val key = stableKey(url) ?: return chain.proceed()
        return chain.withRequest(
            request.newBuilder().diskCacheKey(key).memoryCacheKey(key).build(),
        ).proceed()
    }

    /**
     * 能稳定下来时返回新键；地址里没有可去掉的参数返回 null（照默认的来）。
     * legacy=true 老算法参数全去；false 新算法只去认准签名。默认读用户设置。
     */
    fun stableKey(url: String, legacy: Boolean = CachePrefs.imageKeyMode == 0): String? {
        // scheme 大小写不敏感（站源偶有 HTTP://）：不认的话这类封面永远不走稳定键
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)) return null
        val hashIndex = url.indexOf('#')
        // fragment 里的 ? 不是 query 起点（a.jpg#x?t=1）：按 query 处理
        // 会把 fragment 一截留进键里，同一张图仍占两份缓存
        val q = url.indexOf('?').takeIf { it >= 0 && (hashIndex < 0 || it < hashIndex) } ?: -1
        if (q < 0) {
            // 只有 fragment 时去掉它：fragment 不发给服务器，同一张图不该占两份缓存
            return if (hashIndex > 0) url.substring(0, hashIndex) else null
        }
        if (legacy) return url.substring(0, q)
        val hash = url.indexOf('#', q).let { if (it < 0) url.length else it }
        val path = url.substring(0, q)
        // 脚本接口（pic.php?t=…）的查询参数可能就是图片身份，整条不动；
        // 无扩展名路径（CDN 缩略图 /thumb/123?sign=…）只去掉公认签名参数
        val lowerPath = path.lowercase()
        if (listOf(".php", ".asp", ".aspx", ".jsp", ".cgi").any { lowerPath.endsWith(it) }) return null
        val parts = url.substring(q + 1, hash).split('&').filter { it.isNotEmpty() }
        // 空 query（a.jpg? / a.jpg?#x）与无参数是同一张图，键归一到路径
        if (parts.isEmpty()) return path
        fun nameOf(part: String) = part.substringBefore('=').lowercase()
        fun isSignature(part: String): Boolean {
            if (!part.contains('=')) return false
            val name = nameOf(part)
            return name in signatureNames || signaturePrefixes.any { name.startsWith(it) }
        }
        // token_v2+ip 成对出现是 AV01 类图床的签名形态（token 绑 IP、会过期），
        // 单独 token_v2 仍按泛化参数不动，成对才确认是签名地址。
        val names = parts.filter { it.contains('=') }.map { nameOf(it) }.toSet()
        val pairedSignature = "token_v2" in names && "ip" in names
        // 没有明确签名参数：泛化参数可能是图片身份，整条不动（无扩展名路径尤其）；
        // 但 fragment 不发给服务器，带 fragment 时只去掉它、参数原样保留
        if (!pairedSignature && parts.none { isSignature(it) }) {
            return if (hash < url.length) url.substring(0, hash) else null
        }
        val kept = parts.filterNot { part ->
            // 七牛的处理指令（imageView2/…）没有等号，属于图片本身，保留
            isSignature(part) || (part.contains('=') && nameOf(part) in genericNames)
        }
        if (kept.size == parts.size) return null
        return if (kept.isEmpty()) path else path + "?" + kept.joinToString("&")
    }
}

/**
 * 网络图片失败自动重试 + 负缓存 + 429 退避（审计批次D）。
 *
 * 重试：封面偶发拉不到（源站抖动、连接被重置、5xx）隔 0.4s、1.2s 再试两次；
 * 404/403 等确定性错误不重试；取消不重试。
 *
 * 负缓存：最终失败的地址记一段时间（确定性错误 10 分钟、网络类 2 分钟），
 * 期间同地址直接落占位图不再发请求——原来列表来回滚动/切分类回来，
 * 挂掉的图床每张封面都要重新等一轮超时+重试。键用完整地址（含签名）：
 * 接口换了新签名就是新地址，立刻重试，不被旧签名的失败挡满 10 分钟。
 * 成功即清掉该键负缓存。图片本身的正缓存仍走 StableImageKeys 稳定键。
 *
 * 429 退避：收到 429 不再立刻重试（越重试越限流），该主机进入冷却
 * （60 秒起、连续 429 翻倍到 5 分钟封顶），冷却期内该主机新请求直接
 * 落占位图；同理主机短时间连续失败多次（图床挂了）也熔断 60 秒，
 * 不让整页封面逐张把超时等满。
 *
 * 短路前先查磁盘缓存：拦截器排在 Coil 缓存层之前直接短路的话，磁盘里
 * 明明有图也会被冷却/负缓存挡成占位图。命中磁盘就放行 proceed（Coil
 * 出磁盘图、不联网），且不重试、不记成败（磁盘命中不该清掉主机冷却，
 * 淘汰竞态下真联网失败也不该在冷却期重试）。负缓存同理。
 */
internal object ImageRetry : Interceptor {

    private const val NEGATIVE_DETERMINISTIC_MS = 10 * 60_000L
    private const val NEGATIVE_TRANSIENT_MS = 2 * 60_000L
    private const val MAX_NEGATIVE_ENTRIES = 512
    private const val HOST_FAILURE_THRESHOLD = 8
    private const val HOST_FAILURE_WINDOW_MS = 30_000L
    private const val HOST_COOLDOWN_MS = 60_000L
    private const val HOST_429_BASE_MS = 60_000L
    private const val HOST_429_MAX_MS = 5 * 60_000L
    private const val MAX_HOST_ENTRIES = 256

    /** 稳定键 -> 负缓存到期时刻（elapsedRealtime） */
    private val negative = LinkedHashMap<String, Long>(64, 0.75f, true)
    /** host -> 冷却到期时刻 */
    private val hostCooldownUntil = HashMap<String, Long>()
    /** host -> 当前 429 退避时长（连续 429 翻倍，成功清零） */
    private val host429Backoff = HashMap<String, Long>()
    /** host -> 窗口内失败时刻列表 */
    private val hostFailures = HashMap<String, ArrayDeque<Long>>()

    /**
     * 磁盘缓存的取法，由 MobileApp 在建 ImageLoader 时注入（拦截器链拿不到
     * loader 本身）。注入的是惰性引用：loader 建好、第一次真正用到磁盘缓存
     * 后才有实例；能走到冷却/负缓存短路说明此前已有请求失败、磁盘缓存早已
     * 初始化，不会因注入顺序拿不到。没注入（单测等）按无磁盘图处理。
     */
    @Volatile
    var diskCacheProvider: (() -> coil3.disk.DiskCache?)? = null

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = when (val data = chain.request.data) {
            is String -> data
            is coil3.Uri -> data.toString()
            else -> null
        }
        if (url == null || (!url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true))) {
            return chain.proceed()
        }
        val key = url
        val host = runCatching { java.net.URI(url).host }.getOrNull().orEmpty()
        val now = android.os.SystemClock.elapsedRealtime()
        val blockedBy = synchronized(negative) {
            val until = negative[key]
            if (until != null && until <= now) negative.remove(key)
            // host 解析不出来（下划线主机名等）时不查主机冷却：空串会让所有
            // 解析失败的地址共享一个冷却桶，一家挂了挡住全部
            val cooldown = if (host.isEmpty()) null else hostCooldownUntil[host]
            when {
                until != null && until > now -> "negative cache"
                cooldown != null && cooldown > now -> "host cooldown"
                else -> null
            }
        }
        if (blockedBy != null) {
            // 磁盘里有图就放行出图（不联网、不重试、不记成败，见类注）
            if (hasDiskImage(chain, url)) return chain.proceed()
            return negativeResult(chain, blockedBy)
        }
        var result = chain.proceed()
        for (waitMs in longArrayOf(400L, 1200L)) {
            val error = result as? coil3.request.ErrorResult ?: break
            if (!retryable(error.throwable)) break
            kotlinx.coroutines.delay(waitMs)
            result = chain.proceed()
        }
        recordOutcome(key, host, result)
        return result
    }

    /**
     * 这张图在磁盘缓存里有没有。键与 Coil 实际用的对齐：请求自带
     * diskCacheKey 用它；自带 memoryCacheKey 时 StableImageKeys 不改键、
     * 磁盘键是原地址；否则用稳定键（本拦截器排在 StableImageKeys 之前，
     * 它的键还没写进请求，这里自己算）。openSnapshot 必须关，查在 IO 线程。
     */
    private suspend fun hasDiskImage(chain: Interceptor.Chain, url: String): Boolean {
        val request = chain.request
        if (!request.diskCachePolicy.readEnabled) return false
        val diskCache = diskCacheProvider?.invoke() ?: return false
        val diskKey = request.diskCacheKey
            ?: if (request.memoryCacheKey != null) url else StableImageKeys.stableKey(url) ?: url
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { diskCache.openSnapshot(diskKey)?.use { true } == true }.getOrDefault(false)
        }
    }

    private fun negativeResult(chain: Interceptor.Chain, why: String): ImageResult =
        coil3.request.ErrorResult(null, chain.request, java.io.IOException("image $why"))

    private fun recordOutcome(key: String, host: String, result: ImageResult) {
        val now = android.os.SystemClock.elapsedRealtime()
        synchronized(negative) {
            if (result is coil3.request.SuccessResult) {
                negative.remove(key)
                host429Backoff.remove(host)
                hostFailures.remove(host)
                return
            }
            val error = result as? coil3.request.ErrorResult ?: return
            val t = error.throwable
            if (t is kotlinx.coroutines.CancellationException) return
            val code = (t as? coil3.network.HttpException)?.response?.code
            when {
                code == 429 -> {
                    // 429 不记单图负缓存（图本身没问题，是主机限流），只退避主机。
                    // 已在冷却期内收到的并发 429 不再翻倍：一页封面同时撞限流
                    // 会把退避一口气顶到 5 分钟封顶，冷却后第一张再 429 才翻倍。
                    if (host.isNotEmpty() && (hostCooldownUntil[host] ?: 0L) <= now) {
                        val backoff = ((host429Backoff[host] ?: 0L) * 2)
                            .coerceIn(HOST_429_BASE_MS, HOST_429_MAX_MS)
                        host429Backoff[host] = backoff
                        hostCooldownUntil[host] = now + backoff
                    }
                }
                code != null && code < 500 -> putNegative(key, now + NEGATIVE_DETERMINISTIC_MS)
                else -> {
                    putNegative(key, now + NEGATIVE_TRANSIENT_MS)
                    // 主机连续失败熔断：图床挂了时整页封面不再逐张等超时
                    if (host.isNotEmpty()) {
                        val failures = hostFailures.getOrPut(host) { ArrayDeque() }
                        failures.addLast(now)
                        while (failures.isNotEmpty() && now - failures.first() > HOST_FAILURE_WINDOW_MS) {
                            failures.removeFirst()
                        }
                        if (failures.size >= HOST_FAILURE_THRESHOLD) {
                            hostCooldownUntil[host] = now + HOST_COOLDOWN_MS
                            failures.clear()
                        }
                    }
                }
            }
            pruneHosts(now)
        }
    }

    /**
     * 主机表有界：冷却/退避/失败记录只增不删的话，长进程里访问过的图床
     * 主机名会一直攒着。表长到一定规模时清掉已过期的（调用方持有锁）。
     */
    private fun pruneHosts(now: Long) {
        if (hostCooldownUntil.size + host429Backoff.size + hostFailures.size <= MAX_HOST_ENTRIES) return
        hostCooldownUntil.entries.removeAll { it.value <= now }
        // 退避记录只在冷却已过期且表还过大时清：清了下次 429 从 60 秒重新起
        if (hostCooldownUntil.size + host429Backoff.size > MAX_HOST_ENTRIES) {
            host429Backoff.keys.removeAll { (hostCooldownUntil[it] ?: 0L) <= now }
        }
        hostFailures.entries.removeAll { entry ->
            entry.value.all { now - it > HOST_FAILURE_WINDOW_MS }
        }
    }

    /** 调用方须持有 negative 锁 */
    private fun putNegative(key: String, until: Long) {
        negative[key] = until
        val it = negative.entries.iterator()
        while (negative.size > MAX_NEGATIVE_ENTRIES && it.hasNext()) {
            it.next()
            it.remove()
        }
    }

    private fun retryable(t: Throwable): Boolean = when (t) {
        is kotlinx.coroutines.CancellationException -> false
        // 429 立刻重试只会加重限流，交给主机退避，不在单图上重试
        is coil3.network.HttpException -> t.response.code >= 500
        is java.io.IOException -> true
        else -> false
    }
}
