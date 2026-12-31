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
        recommendAt: Long = 0L,
    ) = HomeSnapshotStore.Snapshot(
        apiUrl = "api", sourceKey = "site", sourceName = "站源", sourceStyle = "rect",
        apiLogo = "logo", savedAt = savedAt, sorts = sorts, recommend = recommend,
        feeds = feeds, sourceFingerprint = fingerprint, sortsAt = sortsAt,
        recommendAt = recommendAt,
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
            recommendAt = 80L,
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
        // 已确认的空推荐不许被旧推荐复活，recommendAt 认新快照的（失败保留时
        // 调用方会把旧推荐和旧 recommendAt 一起带上，合并本身不兜底）
        assertTrue(merged.recommend.isEmpty())
        assertEquals(0L, merged.recommendAt)
        assertEquals("old-fp", merged.sourceFingerprint)
        assertEquals(90L, merged.sortsAt)
        assertEquals(200L, merged.savedAt)
    }

    @Test fun mergeNewRecommendFingerprintAndSortsTimeWin() {
        val old = snapshot(listOf(sort("a")), emptyMap(), listOf(video("old")), "old", 90L, recommendAt = 80L)
        val fresh = snapshot(listOf(sort("a")), emptyMap(), listOf(video("new")), "new", 190L, 200L, recommendAt = 195L)
        val merged = HomeSnapshotStore.merge(old, fresh)
        assertEquals(listOf("new"), merged.recommend.map { it.id })
        assertEquals("new", merged.sourceFingerprint)
        assertEquals(190L, merged.sortsAt)
        assertEquals(195L, merged.recommendAt)
    }

    @Test fun mergeFailedRecommendKeepsOldValueAndOldRecommendAt() {
        // 推荐失败的保存形态：旧推荐 + 旧 recommendAt 原样带上，合并后不续期
        val old = snapshot(listOf(sort("a")), emptyMap(), listOf(video("rec")), "fp", 90L, recommendAt = 80L)
        val failedSave = snapshot(
            listOf(sort("a")), emptyMap(), listOf(video("rec")), "fp", 190L, 200L, recommendAt = 80L,
        )
        val merged = HomeSnapshotStore.merge(old, failedSave)
        assertEquals(listOf("rec"), merged.recommend.map { it.id })
        assertEquals(80L, merged.recommendAt)
        assertEquals(190L, merged.sortsAt)
    }

    @Test fun mergeRefreshedFeedMovesToEnd() {
        val old = snapshot(
            sorts = listOf(sort("a"), sort("b"), sort("c")),
            feeds = mapOf(
                "a" to HomeSnapshotStore.Feed(1, 20, listOf(video("old-a"))),
                "b" to HomeSnapshotStore.Feed(1, 20, listOf(video("old-b"))),
                "c" to HomeSnapshotStore.Feed(1, 20, listOf(video("old-c"))),
            ),
        )
        val fresh = snapshot(
            sorts = listOf(sort("a"), sort("b"), sort("c")),
            feeds = mapOf("b" to HomeSnapshotStore.Feed(1, 20, listOf(video("new-b")))),
            savedAt = 200L,
        )
        assertEquals(listOf("a", "c", "b"), HomeSnapshotStore.merge(old, fresh).feeds.keys.toList())
    }

    @Test fun seventeenCategoriesRoundTripKeepsPinnedFirstAndNewest() {
        val sorts = (1..17).map { sort("c$it") }
        val old = snapshot(
            sorts = sorts,
            feeds = (1..16).associate { "c$it" to HomeSnapshotStore.Feed(1, 20, listOf(video("v$it"))) },
        )
        val fresh = snapshot(
            sorts = sorts,
            feeds = mapOf("c17" to HomeSnapshotStore.Feed(1, 20, listOf(video("v17")))),
            savedAt = 200L,
        )
        val merged = HomeSnapshotStore.merge(old, fresh)
        assertEquals(17, merged.feeds.size)
        val decoded = HomeSnapshotStore.decode(JSONObject(HomeSnapshotStore.encode(merged).toString()))
        assertEquals(16, decoded.feeds.size)
        // 首分类钉住、新分类 c17 进得来，淘汰的是最久没刷新的 c2
        assertTrue("c1" in decoded.feeds)
        assertTrue("c17" in decoded.feeds)
        assertTrue("c2" !in decoded.feeds)
        assertTrue("c3" in decoded.feeds)
    }

    @Test fun snapshotCodecRoundTripsSortFiltersAndVideoDisplayFields() {
        val original = snapshot(
            sorts = listOf(sort("a")),
            feeds = mapOf("a" to HomeSnapshotStore.Feed(4, 20, listOf(video("1")))),
            recommend = listOf(video("2")),
            fingerprint = "fp",
            sortsAt = 123L,
            savedAt = 456L,
            recommendAt = 234L,
        )
        val decoded = HomeSnapshotStore.decode(JSONObject(HomeSnapshotStore.encode(original).toString()))
        assertEquals("api", decoded.apiUrl)
        assertEquals("site", decoded.sourceKey)
        assertEquals(456L, decoded.savedAt)
        assertEquals(123L, decoded.sortsAt)
        assertEquals(234L, decoded.recommendAt)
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
        // 超上限取尾部并钉首分类：c1 与最新 c20 留下，靠前的 c2 被淘汰
        assertTrue(encoded.getJSONObject("feeds").has("c1"))
        assertTrue(encoded.getJSONObject("feeds").has("c20"))
        assertTrue(!encoded.getJSONObject("feeds").has("c2"))
        assertEquals(60, encoded.getJSONArray("recommend").length())
        assertEquals(60, encoded.getJSONObject("feeds").getJSONObject("c1").getJSONArray("videos").length())
    }

    @Test fun oldSnapshotWithoutRecommendAtDecodesZero() {
        val encoded = HomeSnapshotStore.encode(snapshot(listOf(sort("a")), emptyMap()))
        encoded.remove("rat")
        assertEquals(0L, HomeSnapshotStore.decode(encoded).recommendAt)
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
