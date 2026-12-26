package com.github.tvbox.osc.mobile.data

import android.app.Application
import android.content.Context
import com.orhanobut.hawk.Hawk
import com.undcover.freedom.pyramid.PythonLoader
import org.json.JSONObject
import java.io.File

/**
 * 在线字幕六源（搬自紫映内置字幕源，同 Spider 协议）：
 * 射手网 assrt（需 token）/ 高清字幕 subhd / 迅雷 xunlei /
 * 开放字幕 opensubtitles / 射手影音 shooter（按本地文件哈希匹配，流媒体无文件时无结果）/ 字幕猫 subtitlecat。
 * 源文件在 assets/subtitle_sources，首次使用复制到 filesDir（源的下载落盘在源文件同目录，需可写）。
 */
object OnlineSubtitles {

    const val ASSRT_TOKEN_KEY = "subtitle_assrt_token"

    data class Source(val key: String, val name: String, val file: String)

    val sources = listOf(
        Source("assrt", "射手网", "assrt.py"),
        Source("subhd", "高清字幕", "subhd.py"),
        Source("xunlei", "迅雷", "xunlei.py"),
        Source("opensubtitles", "开放字幕", "opensubtitles.py"),
        Source("shooter", "射手影音", "shooter.py"),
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

    fun assrtToken(): String = Hawk.get(ASSRT_TOKEN_KEY, "")?.trim().orEmpty()

    fun setAssrtToken(token: String) {
        Hawk.put(ASSRT_TOKEN_KEY, token.trim())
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
        if (source.key == "assrt") config.put("token", assrtToken())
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
            if (source.key == "assrt" && assrtToken().isBlank()) continue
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
