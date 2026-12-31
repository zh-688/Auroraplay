package com.github.tvbox.osc.mobile.data

import com.github.tvbox.osc.bean.Movie
import com.github.tvbox.osc.bean.MovieSort
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 快照/详情磁盘缓存合同：合并保留未加载分类，编解码不丢展示与选集字段。 */
class SnapshotDetailCacheCodecTest {

    private fun video(id: String, name: String = "片$id") = Movie.Video().apply {
        this.id = id
        this.name = name
        pic = "pic-$id"
        note = "note-$id"
        year = 2026
        type = "电影"
        area = "中国"
        tid = 7
        sourceKey = "source-$id"
        tag = "tag-$id"
        yearText = "爆剧"
        action = "action-$id"
        style = """{"type":"rect","ratio":1.49}"""
    }

    private fun sort(id: String): MovieSort.SortData = MovieSort.SortData(id, "分类$id").apply {
        sort = 3
        flag = "flag-$id"
        style = "rect"
        filters = arrayListOf(MovieSort.SortFilter().apply {
            key = "year"
            name = "年份"
            values = linkedMapOf("全部" to "", "2026" to "2026")
        })
    }

    private fun snapshot(
        sorts: List<MovieSort.SortData>,
        feeds: Map<String, HomeSnapshotStore.Feed>,
        recommend: List<Movie.Video> = emptyList(),
        fingerprint: String = "",
        sortsAt: Long = 0L,
        savedAt: Long = 100L,
    ) = HomeSnapshotStore.Snapshot(
        apiUrl = "api", sourceKey = "site", sourceName = "站源", sourceStyle = "rect",
        apiLogo = "logo", savedAt = savedAt, sorts = sorts, recommend = recommend,
        feeds = feeds, sourceFingerprint = fingerprint, sortsAt = sortsAt,
    )

    @Test fun mergeKeepsUnloadedCategoryAndDropsRemovedCategory() {
        val old = snapshot(
            sorts = listOf(sort("a"), sort("b"), sort("gone")),
            feeds = mapOf(
                "a" to HomeSnapshotStore.Feed(1, 20, listOf(video("old-a"))),
                "b" to HomeSnapshotStore.Feed(1, 20, listOf(video("old-b"))),
                "gone" to HomeSnapshotStore.Feed(1, 20, listOf(video("gone"))),
            ),
            recommend = listOf(video("rec")),
            fingerprint = "old-fp",
            sortsAt = 90L,
        )
        val fresh = snapshot(
            sorts = listOf(sort("a"), sort("b")),
            feeds = mapOf("b" to HomeSnapshotStore.Feed(2, 30, listOf(video("new-b")))),
            savedAt = 200L,
        )
        val merged = HomeSnapshotStore.merge(old, fresh)
        assertEquals(listOf("old-a"), merged.feeds.getValue("a").videos.map { it.id })
        assertEquals(listOf("new-b"), merged.feeds.getValue("b").videos.map { it.id })
        assertTrue("gone" !in merged.feeds)
        assertEquals(listOf("rec"), merged.recommend.map { it.id })
        assertEquals("old-fp", merged.sourceFingerprint)
        assertEquals(90L, merged.sortsAt)
        assertEquals(200L, merged.savedAt)
    }

    @Test fun mergeNewRecommendFingerprintAndSortsTimeWin() {
        val old = snapshot(listOf(sort("a")), emptyMap(), listOf(video("old")), "old", 90L)
        val fresh = snapshot(listOf(sort("a")), emptyMap(), listOf(video("new")), "new", 190L, 200L)
        val merged = HomeSnapshotStore.merge(old, fresh)
        assertEquals(listOf("new"), merged.recommend.map { it.id })
        assertEquals("new", merged.sourceFingerprint)
        assertEquals(190L, merged.sortsAt)
    }

    @Test fun snapshotCodecRoundTripsSortFiltersAndVideoDisplayFields() {
        val original = snapshot(
            sorts = listOf(sort("a")),
            feeds = mapOf("a" to HomeSnapshotStore.Feed(4, 20, listOf(video("1")))),
            recommend = listOf(video("2")),
            fingerprint = "fp",
            sortsAt = 123L,
            savedAt = 456L,
        )
        val decoded = HomeSnapshotStore.decode(JSONObject(HomeSnapshotStore.encode(original).toString()))
        assertEquals("api", decoded.apiUrl)
        assertEquals("site", decoded.sourceKey)
        assertEquals(456L, decoded.savedAt)
        assertEquals(123L, decoded.sortsAt)
        assertEquals("fp", decoded.sourceFingerprint)
        assertEquals("flag-a", decoded.sorts.single().flag)
        assertEquals("rect", decoded.sorts.single().style)
        assertEquals(linkedMapOf("全部" to "", "2026" to "2026"), decoded.sorts.single().filters.single().values)
        val feedVideo = decoded.feeds.getValue("a").videos.single()
        assertEquals("爆剧", feedVideo.yearText)
        assertEquals("""{"type":"rect","ratio":1.49}""", feedVideo.style)
        assertEquals("source-1", feedVideo.sourceKey)
        assertEquals("action-1", feedVideo.action)
        assertEquals(4, decoded.feeds.getValue("a").pageCount)
        assertEquals(listOf("2"), decoded.recommend.map { it.id })
    }

    @Test fun snapshotCodecCapsFeedsAndVideos() {
        val feeds = (1..20).associate { i ->
            "c$i" to HomeSnapshotStore.Feed(1, 60, (1..70).map { video("$i-$it") })
        }
        val encoded = HomeSnapshotStore.encode(snapshot((1..20).map { sort("c$it") }, feeds, (1..70).map { video("r$it") }))
        assertEquals(16, encoded.getJSONObject("feeds").length())
        assertEquals(60, encoded.getJSONArray("recommend").length())
        assertEquals(60, encoded.getJSONObject("feeds").getJSONObject("c1").getJSONArray("videos").length())
    }

    @Test fun detailCodecRoundTripsEveryDisplayAndEpisodeField() {
        val original = video("detail").apply {
            last = "2026-12-31"
            lang = "国语"
            state = "更新至2集"
            actor = "演员"
            director = "导演"
            des = "简介"
            contentJson = """{"blocks":[]}"""
            episodeMetaJson = """{"meta":1}"""
            playDetailJson = """{"detail":1}"""
            urlBean = Movie.Video.UrlBean().apply {
                infoList = listOf(Movie.Video.UrlBean.UrlInfo().apply {
                    flag = "line-a"
                    linkedDetailId = "linked"
                    urls = "第1集\$url1"
                    beanList = listOf(Movie.Video.UrlBean.UrlInfo.InfoBean(
                        "第1集", "url1", "副标题", "简介", "pic", "cover",
                    ))
                })
            }
        }
        val decoded = DetailDiskCache.videoOf(JSONObject(DetailDiskCache.encodeVideo(original).toString()))
        assertEquals(original.id, decoded.id)
        assertEquals(original.name, decoded.name)
        assertEquals(original.yearText, decoded.yearText)
        assertEquals(original.style, decoded.style)
        assertEquals(original.contentJson, decoded.contentJson)
        assertEquals(original.episodeMetaJson, decoded.episodeMetaJson)
        assertEquals(original.playDetailJson, decoded.playDetailJson)
        val source = decoded.urlBean.infoList.single()
        assertEquals("line-a", source.flag)
        assertEquals("linked", source.linkedDetailId)
        assertEquals("第1集\$url1", source.urls)
        val episode = source.beanList.single()
        assertEquals("第1集", episode.name)
        assertEquals("url1", episode.url)
        assertEquals("副标题", episode.subtitle)
        assertEquals("简介", episode.desc)
        assertEquals("pic", episode.pic)
        assertEquals("cover", episode.cover)
    }
}
