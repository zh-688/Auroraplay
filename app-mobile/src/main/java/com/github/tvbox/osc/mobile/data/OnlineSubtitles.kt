package com.github.tvbox.osc.mobile.data

import android.content.Context
import com.github.tvbox.osc.util.Prefs
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

/**
 * 在线字幕四源原生实现（高清字幕 subhd / 迅雷 xunlei / 开放字幕 opensubtitles / 字幕猫 subtitlecat）。
 * 原先是 assets 里的 py 脚本，曙光不带 Python 用不了，2027-01-01 全部搬成 Kotlin，
 * 三版共用；接口口径与原 py 一致，下载落盘目录和文件名不变（按集恢复记录兼容）。
 * 调用方放 IO 线程；四源并行搜索，单源失败不影响其它源。
 */
object OnlineSubtitles {

    data class Source(val key: String, val name: String)

    val sources = listOf(
        Source("subhd", "高清字幕"),
        Source("xunlei", "迅雷"),
        Source("opensubtitles", "开放字幕"),
        Source("subtitlecat", "字幕猫"),
    )

    data class Candidate(
        val source: Source,
        val id: String,
        val name: String,
        val language: String,
        val format: String,
        val payload: JSONObject,
    ) {
        fun label(): String = buildString {
            append(name.ifBlank { id })
            append(" · ").append(source.name)
            if (format.isNotBlank()) append(" · ").append(format.uppercase())
            if (language.isNotBlank()) append(" · ").append(language)
        }
    }

    fun enabled(source: Source): Boolean = Prefs.get(PrefsKeys.subtitleSource(source.key), true) ?: true

    fun setEnabled(source: Source, on: Boolean) {
        Prefs.put(PrefsKeys.subtitleSource(source.key), on)
    }

    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    private val FORMATS = setOf("ass", "ssa", "vtt", "srt")

    /** 带内存 cookie 的客户端：高清字幕下载要先访详情页拿会话 cookie。 */
    private val client: OkHttpClient by lazy {
        val jar = object : CookieJar {
            private val store = ConcurrentHashMap<String, List<Cookie>>()
            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                if (cookies.isEmpty()) return
                // 按名合并而不是整表替换：后续响应只带新 cookie 时，
                // 高清字幕详情页拿的会话 cookie 不能被冲掉；过期的一并清。
                val now = System.currentTimeMillis()
                store.compute(url.host) { _, existing ->
                    val merged = LinkedHashMap<String, Cookie>()
                    existing.orEmpty().forEach { if (it.expiresAt > now) merged[it.name] = it }
                    cookies.forEach { if (it.expiresAt > now) merged[it.name] = it else merged.remove(it.name) }
                    merged.values.toList()
                }
            }
            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val now = System.currentTimeMillis()
                return store[url.host].orEmpty().filter { it.expiresAt > now }
            }
        }
        OkHttpClient.Builder()
            .cookieJar(jar)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    /** 下载上限：字幕文件正常几百 KB，32MB 已极宽裕；无上限时坏源能把内存吃满 */
    private const val MAX_DOWNLOAD_BYTES = 32L * 1024 * 1024
    private const val MAX_PAGE_BYTES = 8L * 1024 * 1024

    private fun getText(url: String, headers: Map<String, String> = emptyMap()): String? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body ?: return@use null
            if (body.contentLength() > MAX_PAGE_BYTES) return@use null
            // 字符集按响应头（body.string() 原口径），只加体积上限
            val charset = body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > MAX_PAGE_BYTES) return@use null
                    out.write(buffer, 0, read)
                }
            }
            String(out.toByteArray(), charset)
        }
    }

    private fun getBytes(url: String, headers: Map<String, String> = emptyMap()): ByteArray? =
        getBytesCapped(url, headers, MAX_DOWNLOAD_BYTES)

    private fun getBytesCapped(url: String, headers: Map<String, String>, maxBytes: Long): ByteArray? {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body ?: return@use null
            if (body.contentLength() > maxBytes) return@use null
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > maxBytes) return@use null
                    out.write(buffer, 0, read)
                }
            }
            out.toByteArray()
        }
    }

    /** 响应体有界读取（prepare-download 的 JSON 也走这里，不裸 string()） */
    private fun readBodyCapped(body: okhttp3.ResponseBody, maxBytes: Long): ByteArray? {
        if (body.contentLength() > maxBytes) return null
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        body.byteStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > maxBytes) return null
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    /**
     * 下载内容校验：空文件、HTML 错误页（200 返回登录/拦截页）、
     * 未处理的压缩包（rar/7z）都不是字幕，写盘前拒绝，
     * 免得假成功入列、按集记录里留一条永远播不出的条目。
     */
    private fun looksLikeSubtitle(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        if (bytes.size >= 4 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'a'.code.toByte() &&
            bytes[2] == 'r'.code.toByte() && bytes[3] == '!'.code.toByte()
        ) return false
        if (bytes.size >= 6 && bytes[0] == '7'.code.toByte() && bytes[1] == 'z'.code.toByte()) return false
        val head = String(bytes, 0, minOf(bytes.size, 512), Charsets.UTF_8)
            .trimStart('\uFEFF', ' ', '\t', '\r', '\n').lowercase()
        if (head.startsWith("<!doctype html") || head.startsWith("<html")) return false
        return true
    }

    /** 格式白名单：payload 里的 format 不可信，拼文件名之前先收口 */
    private fun safeFormat(raw: String): String {
        val fmt = raw.lowercase().replace(".", "")
        return if (fmt in FORMATS) (if (fmt == "ssa") "ass" else fmt) else "srt"
    }

    private fun downloadDir(context: Context): File =
        File(context.filesDir, "subtitle_sources").apply { mkdirs() }

    private fun safeName(value: String): String =
        value.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(80).ifBlank { "subtitle" }

    private fun writeAtomically(target: File, bytes: ByteArray) {
        CacheFileIo.writeAtomically(target, bytes)
    }

    private fun stripHtml(value: String): String {
        var text = value.replace(Regex("<[^>]+>"), " ")
        text = text.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
        text = Regex("&#(\\d+);").replace(text) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        return text.replace(Regex("\\s+"), " ").trim()
    }

    private fun formatOf(raw: String, name: String): String {
        val fmt = raw.lowercase().replace(".", "")
        if (fmt in FORMATS) return if (fmt == "ssa") "ass" else fmt
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext in FORMATS) (if (ext == "ssa") "ass" else ext) else "srt"
    }

    /** 四源并行搜索，结果按源顺序拼（与原 py 串行顺序一致）。 */
    fun search(context: Context, title: String, episode: String): List<Candidate> {
        val queryText = listOf(title, episode).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (queryText.isBlank()) return emptyList()
        val active = sources.filter { enabled(it) }
        if (active.isEmpty()) return emptyList()
        val pool = Executors.newFixedThreadPool(active.size)
        try {
            val futures = active.map { source ->
                pool.submit<List<Candidate>> {
                    runCatching {
                        when (source.key) {
                            "subhd" -> searchSubhd(source, queryText)
                            "xunlei" -> searchXunlei(source, queryText)
                            "opensubtitles" -> searchOpenSubtitles(source, queryText)
                            "subtitlecat" -> searchSubtitleCat(source, queryText)
                            else -> emptyList()
                        }
                    }.getOrDefault(emptyList())
                }
            }
            // 总时限 30 秒而不是每源各等 30 秒：四源全超时此前要等约 120 秒，
            // 面板 35 秒总超时先到、结果整批丢弃，先回来的源也白等。
            val deadlineNs = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
            return futures.flatMap { future ->
                val remainingMs = TimeUnit.NANOSECONDS.toMillis(deadlineNs - System.nanoTime())
                if (remainingMs <= 0) {
                    future.cancel(true)
                    emptyList()
                } else {
                    runCatching { future.get(remainingMs, TimeUnit.MILLISECONDS) }
                        .getOrDefault(emptyList())
                }
            }
        } finally {
            pool.shutdownNow()
        }
    }

    /** 下载选中字幕，返回本地文件路径；失败返回空串。调用方放 IO 线程。 */
    fun resolve(context: Context, candidate: Candidate): String = runCatching {
        when (candidate.source.key) {
            "subhd" -> resolveSubhd(context, candidate)
            "xunlei" -> resolveDirect(context, candidate, "xunlei", mapOf("Referer" to "https://sl-m-ssl.xunlei.com/"))
            "opensubtitles" -> resolveOpenSubtitles(context, candidate)
            "subtitlecat" -> resolveSubtitleCat(context, candidate)
            else -> ""
        }
    }.getOrDefault("")

    // ---- 高清字幕 subhd ----

    private fun searchSubhd(source: Source, text: String): List<Candidate> {
        val page = getText(
            "https://subhd.tv/search/" + URLEncoder.encode(text, "UTF-8").replace("+", "%20"),
            mapOf("Referer" to "https://subhd.tv/"),
        ) ?: return emptyList()
        val pattern = Regex(
            """href='/a/([A-Za-z0-9]+)'[^>]*>([^<]+)</a>\s*</div>\s*<div class="view-text[^"]*">\s*<a href='/a/\1'[^>]*>(.*?)</a>\s*</div>\s*<div class="text-truncate[^"]*">(.*?)</div>""",
            RegexOption.DOT_MATCHES_ALL,
        )
        val seen = HashSet<String>()
        val items = mutableListOf<Candidate>()
        for (match in pattern.findAll(page)) {
            val code = match.groupValues[1]
            if (!seen.add(code)) continue
            val title = stripHtml(match.groupValues[2])
            val release = stripHtml(match.groupValues[3])
            val tags = stripHtml(match.groupValues[4])
            val fmt = if (Regex("""\bASS\b""").containsMatchIn(tags)) "ass" else "srt"
            val language = when {
                "双语" in tags -> "双语"
                "繁" in tags -> "繁体"
                else -> "简体"
            }
            val name = release.ifBlank { title }
            items += Candidate(
                source, code, name, language, fmt,
                JSONObject().put("sid", code).put("name", name).put("format", fmt),
            )
            if (items.size >= 30) break
        }
        return items
    }

    private fun resolveSubhd(context: Context, candidate: Candidate): String {
        val sid = candidate.payload.optString("sid").ifBlank { candidate.id }
        if (sid.isBlank()) return ""
        val detail = "https://subhd.tv/a/$sid"
        getText(detail, mapOf("Referer" to detail)) ?: return ""
        val body = JSONObject().put("sid", sid).toString()
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder()
            .url("https://subhd.tv/api/sub/prepare-download")
            .header("User-Agent", USER_AGENT)
            .header("Origin", "https://subhd.tv")
            .header("Referer", detail)
            .post(body)
            .build()
        val prepared = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null
            else response.body?.let { readBodyCapped(it, MAX_PAGE_BYTES) }?.let { String(it, Charsets.UTF_8) }
        } ?: return ""
        val root = runCatching { JSONObject(prepared) }.getOrNull() ?: return ""
        val url = root.optString("url")
        if (!root.optBoolean("success") || !url.startsWith("/down/")) return ""
        val bytes = getBytes("https://subhd.tv$url", mapOf("Referer" to detail)) ?: return ""
        val isZip = bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip && !looksLikeSubtitle(bytes)) return ""
        val suffix = if (isZip) ".zip" else "." + safeFormat(candidate.format)
        val target = File(downloadDir(context), "subhd_${safeName(sid)}$suffix")
        writeAtomically(target, bytes)
        if (!isZip) return target.absolutePath
        // zip 里没有字幕条目就是失败：此前把 .zip 本身当字幕返回，
        // 入列后永远加载失败、按集记录还一直恢复这条坏条目。
        return extractZip(target, "subhd_${safeName(sid)}") ?: ""
    }

    /**
     * 解 zip 取字幕文件（优先 ass）：只写字幕格式条目，其余条目不落盘；
     * 路径穿越条目跳过（不整包失败）；单条/总量流式限额，条目大小
     * 未声明（-1）也拦得住，不先整条读进内存再判。无字幕条目返回 null。
     */
    private fun extractZip(zipFile: File, dirName: String): String? {
        val root = File(zipFile.parentFile, dirName).apply { mkdirs() }
        val chosen = mutableListOf<File>()
        var total = 0L
        ZipInputStream(zipFile.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/')
                if (entry.isDirectory || name.isBlank()) continue
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext !in FORMATS) continue
                val destination = File(root, name)
                if (!destination.canonicalPath.startsWith(root.canonicalPath + File.separator)) continue
                destination.parentFile?.mkdirs()
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                var entryBytes = 0L
                var tooBig = false
                while (true) {
                    val read = zip.read(buffer)
                    if (read < 0) break
                    entryBytes += read
                    if (entryBytes > MAX_DOWNLOAD_BYTES || total + entryBytes > MAX_DOWNLOAD_BYTES * 2) {
                        tooBig = true
                        break
                    }
                    out.write(buffer, 0, read)
                }
                if (tooBig) return null
                total += entryBytes
                val bytes = out.toByteArray()
                if (!looksLikeSubtitle(bytes)) continue
                writeAtomically(destination, bytes)
                chosen += destination
            }
        }
        if (chosen.isEmpty()) return null
        chosen.sortWith(compareBy({ if (it.extension.lowercase() == "ass") 0 else 1 }, { it.name.lowercase() }))
        return chosen.first().absolutePath
    }

    // ---- 迅雷 xunlei ----

    private fun searchXunlei(source: Source, text: String): List<Candidate> {
        val body = getText(
            "https://api-shoulei-ssl.xunlei.com/oracle/subtitle?name=" +
                URLEncoder.encode(text, "UTF-8").replace("+", "%20"),
            mapOf("Referer" to "https://sl-m-ssl.xunlei.com/"),
        ) ?: return emptyList()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        if (root.optInt("code", 1) != 0) return emptyList()
        val result = root.optString("result")
        if (result.isNotBlank() && !result.equals("ok", ignoreCase = true)) return emptyList()
        val data = root.optJSONArray("data") ?: return emptyList()
        val items = mutableListOf<Candidate>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val url = item.optString("url").trim()
            val id = item.optString("cid").trim().ifBlank { item.optString("gcid").trim() }.ifBlank { url }
            if (url.isBlank() || id.isBlank()) continue
            val name = item.optString("name").trim().ifBlank { id }
            val fmt = formatOf(item.optString("ext"), name)
            val languages = item.optJSONArray("languages")
            val firstLanguage = (0 until (languages?.length() ?: 0))
                .firstNotNullOfOrNull { languages?.optString(it)?.trim()?.ifBlank { null } }
            items += Candidate(
                source, id, name, xunleiLanguage(firstLanguage.orEmpty()), fmt,
                JSONObject().put("url", url).put("name", name).put("format", fmt),
            )
        }
        return items
    }

    private fun xunleiLanguage(value: String): String {
        val lower = value.lowercase()
        if (value.isBlank() || lower == "default" || value == "默认") return "zh"
        val known = listOf("中文", "中字", "简", "繁", "chs", "cht", "zh", "english", "eng", "en", "日", "ja", "jp", "韩", "韓", "ko", "kr")
        return if (known.any { it in lower }) value else "zh"
    }

    // ---- 开放字幕 opensubtitles ----

    private fun searchOpenSubtitles(source: Source, text: String): List<Candidate> {
        val items = mutableListOf<Candidate>()
        val seen = HashSet<String>()
        for ((languageId, language) in listOf("chi" to "简体中文", "zht" to "繁体中文")) {
            val body = getText(
                "https://rest.opensubtitles.org/search/query-" +
                    URLEncoder.encode(text, "UTF-8").replace("+", "%20") +
                    "/sublanguageid-" + languageId,
                mapOf("X-User-Agent" to "trailers.to-UA"),
            ) ?: continue
            val rows = runCatching { JSONArray(body) }.getOrNull() ?: continue
            for (i in 0 until minOf(rows.length(), 30)) {
                val item = rows.optJSONObject(i) ?: continue
                val id = item.optString("IDSubtitleFile").trim()
                val url = item.optString("SubDownloadLink").trim()
                if (id.isBlank() || url.isBlank() || !seen.add(id)) continue
                val name = item.optString("SubFileName").trim()
                    .ifBlank { item.optString("MovieName").trim() }
                val fmt = formatOf(item.optString("SubFormat"), name)
                items += Candidate(
                    source, id, name, language, fmt,
                    JSONObject().put("url", url).put("name", name).put("format", fmt),
                )
            }
        }
        return items
    }

    private fun resolveOpenSubtitles(context: Context, candidate: Candidate): String {
        val url = candidate.payload.optString("url")
        if (url.isBlank()) return ""
        var bytes = getBytes(url, mapOf("X-User-Agent" to "trailers.to-UA")) ?: return ""
        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
            // gzip 解压流式限额：小压缩包能胀出任意大内容，不能整读进内存
            bytes = GZIPInputStream(bytes.inputStream()).use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > MAX_DOWNLOAD_BYTES) return ""
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }
        if (!looksLikeSubtitle(bytes)) return ""
        val fmt = safeFormat(candidate.payload.optString("format").ifBlank { candidate.format })
        val target = File(downloadDir(context), "opensubtitles_${safeName(candidate.id)}.$fmt")
        writeAtomically(target, bytes)
        return target.absolutePath
    }

    // ---- 字幕猫 subtitlecat ----

    private fun searchSubtitleCat(source: Source, text: String): List<Candidate> {
        val page = getText(
            "https://www.subtitlecat.com/index.php?search=" + URLEncoder.encode(text, "UTF-8"),
            mapOf("Referer" to "https://www.subtitlecat.com/"),
        ) ?: return emptyList()
        val pattern = Regex("""<a href="(subs/\d+/[^"]+\.html)">(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
        val seen = HashSet<String>()
        val items = mutableListOf<Candidate>()
        for (match in pattern.findAll(page)) {
            val href = match.groupValues[1]
            val name = stripHtml(match.groupValues[2])
            if (name.isBlank() || !seen.add(href)) continue
            items += Candidate(
                source, href, name, "简体中文", "srt",
                JSONObject().put("href", href).put("name", name).put("format", "srt"),
            )
            if (items.size >= 20) break
        }
        return items
    }

    private fun resolveSubtitleCat(context: Context, candidate: Candidate): String {
        val href = candidate.payload.optString("href").ifBlank { candidate.id }
        if (href.isBlank()) return ""
        val detail = "https://www.subtitlecat.com/" + href.trimStart('/')
        val page = getText(detail, mapOf("Referer" to "https://www.subtitlecat.com/")) ?: return ""
        val links = Regex("""href="([^"]+\.srt)"""").findAll(page).map { it.groupValues[1] }.toList()
        var chosen = ""
        for (suffix in listOf("-zh-CN.srt", "-zh-TW.srt", "-zh.srt")) {
            chosen = links.firstOrNull { URLDecoder.decode(it, "UTF-8").endsWith(suffix) }.orEmpty()
            if (chosen.isNotBlank()) break
        }
        if (chosen.isBlank()) return ""
        val downloadUrl = if (chosen.startsWith("http")) chosen
            else "https://www.subtitlecat.com/" + chosen.trimStart('/')
        val bytes = getBytes(downloadUrl, mapOf("Referer" to detail)) ?: return ""
        if (!looksLikeSubtitle(bytes)) return ""
        val target = File(downloadDir(context), "subtitlecat_${safeName(href)}.srt")
        writeAtomically(target, bytes)
        return target.absolutePath
    }

    // ---- 直链下载（迅雷） ----

    private fun resolveDirect(
        context: Context,
        candidate: Candidate,
        prefix: String,
        headers: Map<String, String>,
    ): String {
        val url = candidate.payload.optString("url")
        if (url.isBlank()) return ""
        val fmt = safeFormat(candidate.payload.optString("format").ifBlank { candidate.format })
        val bytes = getBytes(url, headers) ?: return ""
        if (!looksLikeSubtitle(bytes)) return ""
        val target = File(downloadDir(context), "${prefix}_${safeName(candidate.id)}.$fmt")
        writeAtomically(target, bytes)
        return target.absolutePath
    }

    /**
     * 按集保存的在线字幕选择：下载文件本身已落盘在 filesDir/subtitle_sources，
     * 这里只记「哪一集添加了哪几条、当前用哪条、模式」。
     * mode: online=用在线字幕 / internal=改用内挂 / off=手动关闭。
     * 同一集再次播放按此恢复；换集键不同不会误套。记录上限 200 集，超了删最旧的；
     * 文件被删/失效时由调用方静默修剪，整集无可用文件则删记录。
     */
    data class SavedChoice(
        val items: List<ExternalSubtitle>,
        val selectedUrl: String,
        val mode: String,
    )

    private const val MAX_SAVED_EPISODES = 200

    private fun loadChoiceRoot(): JSONObject =
        runCatching { JSONObject(Prefs.get(PrefsKeys.ONLINE_SUBTITLE_CHOICE, "{}")) }
            .getOrDefault(JSONObject())

    fun savedChoice(episodeKey: String): SavedChoice? {
        if (episodeKey.isBlank()) return null
        val entry = loadChoiceRoot().optJSONObject(episodeKey) ?: return null
        val array = entry.optJSONArray("items") ?: return null
        val items = (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val url = item.optString("url")
            if (url.isBlank()) null else ExternalSubtitle(url, item.optString("label"))
        }
        if (items.isEmpty()) return null
        return SavedChoice(
            items = items,
            selectedUrl = entry.optString("selected"),
            mode = entry.optString("mode", "online"),
        )
    }

    fun saveChoice(episodeKey: String, items: List<ExternalSubtitle>, selectedUrl: String, mode: String) {
        if (episodeKey.isBlank() || items.isEmpty()) return
        val root = loadChoiceRoot()
        val array = org.json.JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("url", item.url).put("label", item.label))
        }
        root.put(
            episodeKey,
            JSONObject()
                .put("items", array)
                .put("selected", selectedUrl)
                .put("mode", mode)
                .put("updated", System.currentTimeMillis()),
        )
        // 上限修剪：按 updated 删最旧的集记录（文件本身留给系统/用户清理，不误删）
        while (root.length() > MAX_SAVED_EPISODES) {
            var oldestKey: String? = null
            var oldest = Long.MAX_VALUE
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val updated = root.optJSONObject(k)?.optLong("updated", 0L) ?: 0L
                if (updated < oldest) {
                    oldest = updated
                    oldestKey = k
                }
            }
            val victim = oldestKey ?: break
            root.remove(victim)
        }
        Prefs.put(PrefsKeys.ONLINE_SUBTITLE_CHOICE, root.toString())
    }

    fun clearChoice(episodeKey: String) {
        if (episodeKey.isBlank()) return
        val root = loadChoiceRoot()
        if (root.has(episodeKey)) {
            root.remove(episodeKey)
            Prefs.put(PrefsKeys.ONLINE_SUBTITLE_CHOICE, root.toString())
        }
    }

}
