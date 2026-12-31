package com.github.tvbox.osc.mobile

import coil3.intercept.Interceptor
import coil3.request.ImageResult

/**
 * 图片缓存键去掉「每次都变」的查询参数。
 *
 * 不少站源（七牛、OSS、COS、CDN 鉴权）给的海报地址带时间戳和签名，比如
 * `xxx.jpg?imageView2/2/w/400&sign=…&t=…`：同一张图每次接口返回的地址都不一样，
 * Coil 默认按完整地址做内存/磁盘缓存的键，结果冷启动快照里的图刚从磁盘读出来，
 * 接口一返回地址一变又全部重新下载，看起来就是「明明加载过还是很慢、页面又闪一遍」。
 *
 * 这里只改缓存的键，请求照样用原地址（签名照样带上）。为了不误伤用查询参数区分图片的接口，
 * 只去掉公认的时间戳 / 签名 / 过期参数，其余参数保留。
 */
internal object StableImageKeys : Interceptor {

    private val volatileNames = setOf(
        "t", "ts", "_t", "_", "time", "timestamp", "stamp",
        "sign", "signature", "sig", "token", "token_v2", "auth", "auth_key", "authkey", "access_token", "ip",
        "e", "expires", "expire", "expiry", "deadline", "keyname", "policy", "key-pair-id",
        "ossaccesskeyid", "q-sign-algorithm", "q-ak", "q-sign-time", "q-key-time", "q-header-list",
        "q-url-param-list", "q-signature", "hdnts", "wstime", "wssecret", "txtime", "txsecret", "rand", "random", "nonce",
    )
    private val volatilePrefixes = listOf("x-amz-", "x-oss-signature", "x-oss-expires", "x-oss-credential", "x-oss-date",
        "x-cos-security", "x-obs-", "x-goog-", "x-expires", "x-signature")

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

    /** 能稳定下来时返回新键；地址里没有可去掉的参数返回 null（照默认的来） */
    fun stableKey(url: String): String? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        val q = url.indexOf('?')
        if (q < 0) return null
        val hash = url.indexOf('#', q).let { if (it < 0) url.length else it }
        val path = url.substring(0, q)
        // 脚本接口（pic.php?t=…）的查询参数可能就是图片身份，整条不动；
        // 无扩展名路径（CDN 缩略图 /thumb/123?sign=…）只去掉公认签名参数
        val lowerPath = path.lowercase()
        if (listOf(".php", ".asp", ".aspx", ".jsp", ".cgi").any { lowerPath.endsWith(it) }) return null
        val parts = url.substring(q + 1, hash).split('&').filter { it.isNotEmpty() }
        val kept = parts.filterNot { part ->
            val name = part.substringBefore('=').lowercase()
            // 七牛的处理指令（imageView2/…）没有等号，属于图片本身，保留
            part.contains('=') && (name in volatileNames || volatilePrefixes.any { name.startsWith(it) })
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
 * 不让整页封面逐张把超时等满。冷却只挡新请求，已在内存/磁盘缓存的图
 * 不受影响（负缓存键只记失败过的地址，成功过的地址不会被记）。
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

    /** 稳定键 -> 负缓存到期时刻（elapsedRealtime） */
    private val negative = LinkedHashMap<String, Long>(64, 0.75f, true)
    /** host -> 冷却到期时刻 */
    private val hostCooldownUntil = HashMap<String, Long>()
    /** host -> 当前 429 退避时长（连续 429 翻倍，成功清零） */
    private val host429Backoff = HashMap<String, Long>()
    /** host -> 窗口内失败时刻列表 */
    private val hostFailures = HashMap<String, ArrayDeque<Long>>()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = when (val data = chain.request.data) {
            is String -> data
            is coil3.Uri -> data.toString()
            else -> null
        }
        if (url == null || (!url.startsWith("http://") && !url.startsWith("https://"))) {
            return chain.proceed()
        }
        val key = url
        val host = runCatching { java.net.URI(url).host }.getOrNull().orEmpty()
        val now = android.os.SystemClock.elapsedRealtime()
        synchronized(negative) {
            val until = negative[key]
            if (until != null && until > now) return negativeResult(chain, "negative cache")
            if (until != null) negative.remove(key)
            val cooldown = hostCooldownUntil[host]
            if (cooldown != null && cooldown > now) return negativeResult(chain, "host cooldown")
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
                    // 429 不记单图负缓存（图本身没问题，是主机限流），只退避主机
                    val backoff = ((host429Backoff[host] ?: 0L) * 2)
                        .coerceIn(HOST_429_BASE_MS, HOST_429_MAX_MS)
                    host429Backoff[host] = backoff
                    hostCooldownUntil[host] = now + backoff
                }
                code != null && code < 500 -> putNegative(key, now + NEGATIVE_DETERMINISTIC_MS)
                else -> {
                    putNegative(key, now + NEGATIVE_TRANSIENT_MS)
                    // 主机连续失败熔断：图床挂了时整页封面不再逐张等超时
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
