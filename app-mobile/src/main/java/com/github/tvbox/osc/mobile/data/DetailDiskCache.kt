package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.mobile.cache.KpCacheDirs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/**
 * 详情磁盘缓存：每部剧一份 JSON（接口+站源+id 为键的哈希文件名），
 * 存详情返回的简介/线路/选集，重启后仍在。手写 JSON 不依赖反射，混淆后照样读。
 * 播放链接可能过期：时长由设置控制，详情页两个刷新按钮可随时重拿。
 */
internal object DetailDiskCache {

    class Entry(
        val video: Movie.Video,
        val notice: String?,
        val xmlSourceKey: String?,
        val at: Long,
    )

    private const val VERSION = 1
    private const val MAX_FILES = 100

    private fun dir(): File = KpCacheDirs.detail(App.getInstance())

    private fun fileOf(key: String): File {
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray(Charsets.UTF_8))
        val name = digest.joinToString("") { "%02x".format(it) }
        return File(dir(), "$name.json")
    }

    /** 读一份未过期的详情；过期顺手删掉。调用方放 IO 线程。 */
    fun read(key: String, maxAgeMs: Long): Entry? {
        val file = fileOf(key)
        if (!file.isFile) return null
        return runCatching {
            val root = JSONObject(file.readText())
            if (root.optInt("v") != VERSION || root.optString("key") != key) return null
            val at = root.optLong("at")
            if (at <= 0L || System.currentTimeMillis() - at >= maxAgeMs) {
                file.delete()
                return null
            }
            Entry(
                video = videoOf(root.optJSONObject("video") ?: return null),
                notice = root.optString("notice").takeIf { it.isNotEmpty() },
                xmlSourceKey = root.optString("xmlKey").takeIf { it.isNotEmpty() },
                at = at,
            )
        }.getOrNull()
    }

    /** 写一份并按最近修改时间淘汰到上限。调用方放 IO 线程。 */
    fun write(key: String, video: Movie.Video, notice: String?, xmlSourceKey: String?) {
        val dir = dir()
        if (!dir.isDirectory && !dir.mkdirs()) return
        val target = fileOf(key)
        val temp = File(dir, target.name + ".tmp")
        runCatching {
            temp.writeText(
                JSONObject()
                    .put("v", VERSION)
                    .put("key", key)
                    .put("at", System.currentTimeMillis())
                    .put("notice", notice.orEmpty())
                    .put("xmlKey", xmlSourceKey.orEmpty())
                    .put("video", encodeVideo(video))
                    .toString(),
            )
            if (!temp.renameTo(target)) {
                target.delete()
                temp.renameTo(target)
            }
        }.onFailure { temp.delete() }
        trim()
    }

    fun remove(key: String) {
        runCatching { fileOf(key).delete() }
    }

    fun clear() {
        dir().listFiles()?.forEach { it.delete() }
    }

    /** 总字节与份数（存储页占用统计用） */
    fun usage(): Pair<Long, Int> {
        val files = dir().listFiles()?.filter { it.isFile && it.name.endsWith(".json") }
            ?: return 0L to 0
        return files.sumOf { it.length() } to files.size
    }

    private fun trim() {
        val files = dir().listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() }
            ?: return
        files.forEachIndexed { index, file ->
            if (index >= MAX_FILES || file.name.endsWith(".tmp")) file.delete()
        }
    }

    // ---------------------------------------------------------------- 编码

    internal fun encodeVideo(v: Movie.Video): JSONObject {
        val sources = JSONArray()
        v.urlBean?.infoList.orEmpty().forEach { info ->
            val episodes = JSONArray()
            info.beanList.orEmpty().forEach { bean ->
                episodes.put(
                    JSONObject()
                        .put("name", bean.name.orEmpty())
                        .put("url", bean.url.orEmpty())
                        .put("subtitle", bean.subtitle.orEmpty())
                        .put("desc", bean.desc.orEmpty())
                        .put("pic", bean.pic.orEmpty())
                        .put("cover", bean.cover.orEmpty()),
                )
            }
            sources.put(
                JSONObject()
                    .put("flag", info.flag.orEmpty())
                    .put("linkedDetailId", info.linkedDetailId.orEmpty())
                    .put("urls", info.urls.orEmpty())
                    .put("episodes", episodes),
            )
        }
        return JSONObject()
            .put("last", v.last.orEmpty())
            .put("id", v.id.orEmpty())
            .put("tid", v.tid)
            .put("name", v.name.orEmpty())
            .put("type", v.type.orEmpty())
            .put("pic", v.pic.orEmpty())
            .put("lang", v.lang.orEmpty())
            .put("area", v.area.orEmpty())
            .put("year", v.year)
            .put("state", v.state.orEmpty())
            .put("note", v.note.orEmpty())
            .put("actor", v.actor.orEmpty())
            .put("director", v.director.orEmpty())
            .put("des", v.des.orEmpty())
            .put("sourceKey", v.sourceKey.orEmpty())
            .put("tag", v.tag.orEmpty())
            .put("yearText", v.yearText.orEmpty())
            .put("action", v.action.orEmpty())
            .put("contentJson", v.contentJson.orEmpty())
            .put("style", v.style.orEmpty())
            .put("episodeMetaJson", v.episodeMetaJson.orEmpty())
            .put("playDetailJson", v.playDetailJson.orEmpty())
            .put("sources", sources)
    }

    internal fun videoOf(o: JSONObject): Movie.Video {
        val video = Movie.Video()
        video.last = o.optString("last")
        video.id = o.optString("id")
        video.tid = o.optInt("tid")
        video.name = o.optString("name")
        video.type = o.optString("type")
        video.pic = o.optString("pic")
        video.lang = o.optString("lang")
        video.area = o.optString("area")
        video.year = o.optInt("year")
        video.state = o.optString("state")
        video.note = o.optString("note")
        video.actor = o.optString("actor")
        video.director = o.optString("director")
        video.des = o.optString("des")
        video.sourceKey = o.optString("sourceKey")
        video.tag = o.optString("tag")
        video.yearText = o.optString("yearText")
        video.action = o.optString("action")
        video.contentJson = o.optString("contentJson")
        video.style = o.optString("style")
        video.episodeMetaJson = o.optString("episodeMetaJson")
        video.playDetailJson = o.optString("playDetailJson")
        val urlBean = Movie.Video.UrlBean()
        val infoList = ArrayList<Movie.Video.UrlBean.UrlInfo>()
        o.optJSONArray("sources")?.let { arr ->
            for (i in 0 until arr.length()) {
                val s = arr.optJSONObject(i) ?: continue
                val info = Movie.Video.UrlBean.UrlInfo()
                info.flag = s.optString("flag")
                info.linkedDetailId = s.optString("linkedDetailId")
                info.urls = s.optString("urls")
                val beans = ArrayList<Movie.Video.UrlBean.UrlInfo.InfoBean>()
                s.optJSONArray("episodes")?.let { eps ->
                    for (j in 0 until eps.length()) {
                        val e = eps.optJSONObject(j) ?: continue
                        beans += Movie.Video.UrlBean.UrlInfo.InfoBean(
                            e.optString("name"),
                            e.optString("url"),
                            e.optString("subtitle"),
                            e.optString("desc"),
                            e.optString("pic"),
                            e.optString("cover"),
                        )
                    }
                }
                info.beanList = beans
                infoList += info
            }
        }
        urlBean.infoList = infoList
        video.urlBean = urlBean
        return video
    }
}
