package com.github.tvbox.osc.mobile.data

import android.app.Application
import android.content.Context
import com.github.tvbox.osc.util.Prefs
import com.undcover.freedom.pyramid.PythonLoader
import org.json.JSONObject
import java.io.File

/**
 * 在线字幕四源（搬自紫映，只保留可直接用的）：高清字幕 subhd / 迅雷 xunlei / 开放字幕 opensubtitles / 字幕猫 subtitlecat。
 * 源文件在 assets/subtitle_sources，首次使用复制到 filesDir（源的下载落盘在源文件同目录，需可写）。
 */
object OnlineSubtitles {

    data class Source(val key: String, val name: String, val file: String)

    val sources = listOf(
        Source("subhd", "高清字幕", "subhd.py"),
        Source("xunlei", "迅雷", "xunlei.py"),
        Source("opensubtitles", "开放字幕", "opensubtitles.py"),
        Source("subtitlecat", "字幕猫", "subtitlecat.py"),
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

    private fun sourceFile(context: Context, source: Source): File {
        val dir = File(context.filesDir, "subtitle_sources").apply { mkdirs() }
        val target = File(dir, source.file)
        val assetBytes = context.assets.open("subtitle_sources/${source.file}").use { it.readBytes() }
        if (!target.isFile || target.length() != assetBytes.size.toLong()) {
            target.writeBytes(assetBytes)
        }
        return target
    }

    private fun call(context: Context, source: Source, method: String, request: JSONObject): JSONObject {
        val config = JSONObject()
        val app = context.applicationContext as Application
        val text = PythonLoader.getInstance().callSubtitleSource(
            app, sourceFile(context, source).absolutePath, method, request.toString(), config.toString(),
        )
        return JSONObject(text.ifBlank { "{}" })
    }

    /** 逐源搜索（Python 运行时串行），单源失败不影响其它源。调用方放 IO 线程。 */
    fun search(context: Context, title: String, episode: String): List<Candidate> {
        val queryText = listOf(title, episode).filter { it.isNotBlank() }.joinToString(" ").trim()
        if (queryText.isBlank()) return emptyList()
        val request = JSONObject()
            .put("query", JSONObject().put("text", queryText).put("language", "zh"))
            .put("context", JSONObject().put("canonicalTitle", title).put("preferredLanguage", "zh"))
        val result = mutableListOf<Candidate>()
        for (source in sources) {
            if (!enabled(source)) continue
            runCatching {
                val root = call(context, source, "search", request)
                val items = root.optJSONObject("data")?.optJSONArray("items") ?: return@runCatching
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    result += Candidate(
                        source = source,
                        id = item.optString("id"),
                        name = item.optString("name"),
                        language = item.optString("language"),
                        format = item.optString("format"),
                        payload = item.optJSONObject("payload") ?: JSONObject(),
                    )
                }
            }
        }
        return result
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

    /** 下载选中字幕，返回本地文件路径；失败返回空串。调用方放 IO 线程。 */
    fun resolve(context: Context, candidate: Candidate): String {
        val request = JSONObject().put(
            "candidate",
            JSONObject()
                .put("id", candidate.id)
                .put("name", candidate.name)
                .put("language", candidate.language)
                .put("format", candidate.format)
                .put("payload", candidate.payload),
        )
        return runCatching {
            val root = call(context, candidate.source, "resolve", request)
            root.optJSONObject("data")?.optString("url").orEmpty()
        }.getOrDefault("")
    }
}
