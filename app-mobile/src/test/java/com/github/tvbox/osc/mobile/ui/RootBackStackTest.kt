package com.github.tvbox.osc.mobile.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 返回页面栈合同：系统返回的优先级与各页返回关系。页面不是真栈，是
 * 「当前页 + 来路 origin」的写死关系，这里逐页钉死，新增页面漏登记返回
 * 关系时下面的全覆盖断言会红。
 */
class RootBackStackTest {

    private fun action(
        page: RootPage = RootPage.Tabs,
        vodLinkOpen: Boolean = false,
        vodLinkUnderDetail: Boolean = false,
        cancelDetailOpening: () -> Boolean = { false },
        homeLoadInProgress: Boolean = false,
        playbackSubOrigin: RootPage = RootPage.PlaybackSetting,
        customSourcesOrigin: RootPage = RootPage.ApiList,
        librarySettingOrigin: RootPage = RootPage.Tabs,
        homeCanGoBack: Boolean = false,
    ) = rootBackAction(
        vodLinkOpen, vodLinkUnderDetail, cancelDetailOpening, homeLoadInProgress, page,
        playbackSubOrigin, customSourcesOrigin, librarySettingOrigin, homeCanGoBack,
    )

    @Test fun backHandlerEnabledOnlyWhenRootHasSomethingToUndo() {
        // 首页 Tab、无文件夹、无加载：不接管，交给系统退出
        assertFalse(rootBackEnabled(false, RootPage.Tabs, false, true, false))
        assertTrue(rootBackEnabled(true, RootPage.Tabs, false, true, false))
        assertTrue(rootBackEnabled(false, RootPage.Detail, false, true, false))
        assertTrue(rootBackEnabled(false, RootPage.Tabs, true, true, false)) // 首页文件夹里
        assertTrue(rootBackEnabled(false, RootPage.Tabs, false, false, false)) // 不在首页 Tab
        assertTrue(rootBackEnabled(false, RootPage.Tabs, false, true, true)) // 首页加载中
    }

    @Test fun priorityIsOverlayThenCancelOpeningThenCancelLoadingThenPage() {
        var cancelProbed = 0
        val probe: () -> Boolean = { cancelProbed++; true }
        // 超链接覆盖层优先，且不许先执行带副作用的取消探询
        assertEquals(
            RootBackAction.CloseVodLink,
            action(page = RootPage.Detail, vodLinkOpen = true, cancelDetailOpening = probe, homeLoadInProgress = true),
        )
        assertEquals(0, cancelProbed)
        // 覆盖层在详情之下时不抢返回，先退详情
        assertEquals(
            RootBackAction.DetailBack,
            action(page = RootPage.Detail, vodLinkOpen = true, vodLinkUnderDetail = true),
        )
        // 取消详情打开优先于取消首页加载与退页
        assertEquals(
            RootBackAction.CancelDetailOpening,
            action(page = RootPage.Search, cancelDetailOpening = probe, homeLoadInProgress = true),
        )
        assertEquals(1, cancelProbed)
        // 首页加载中取消加载，不退页
        assertEquals(
            RootBackAction.CancelHomeLoading,
            action(page = RootPage.Tabs, homeLoadInProgress = true),
        )
    }

    @Test fun everyPageHasItsBackRelation() {
        val expected: Map<RootPage, RootBackAction> = mapOf(
            RootPage.Tabs to RootBackAction.GoHomeTab,
            RootPage.Detail to RootBackAction.DetailBack,
            RootPage.SourceFolder to RootBackAction.FolderBackOrExit,
            RootPage.Favorite to RootBackAction.GoTabsFromLibrary,
            RootPage.History to RootBackAction.GoTabsFromLibrary,
            RootPage.WallpaperLibrary to RootBackAction.GoTo(RootPage.WallpaperSetting),
            RootPage.ChromeButtonSetting to RootBackAction.GoTo(RootPage.PlaybackSetting),
            RootPage.DetailChromeButtonSetting to RootBackAction.GoTo(RootPage.PlaybackSetting),
            RootPage.PlaybackParamsSetting to RootBackAction.GoTo(RootPage.PlaybackSetting),
            RootPage.DanmakuSetting to RootBackAction.GoTo(RootPage.PlaybackSetting),
            RootPage.SubtitleSetting to RootBackAction.GoTo(RootPage.PlaybackSetting),
            RootPage.EpisodeRuleSetting to RootBackAction.GoTo(RootPage.DanmakuSetting),
            RootPage.CustomSources to RootBackAction.GoTo(RootPage.ApiList),
            RootPage.LibrarySetting to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.ApiList to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.ThemeSetting to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.NavigationSetting to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.PlaybackSetting to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.WallpaperSetting to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.CacheManage to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.LogSettings to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.LocalBackup to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.Search to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.HomeTopSetting to RootBackAction.GoTo(RootPage.Tabs),
            RootPage.StartupSetting to RootBackAction.GoTo(RootPage.Tabs),
        )
        // 全覆盖：RootPage 新增页面必须在这里登记预期返回关系
        assertEquals(RootPage.entries.toSet(), expected.keys)
        for ((page, want) in expected) {
            assertEquals("$page", want, action(page = page))
        }
    }

    @Test fun originsAreHonoredForPagesEnteredFromElsewhere() {
        // 字幕/弹幕设置搜索直达时来路是 Tabs，经播放设置进入回来路是播放设置
        assertEquals(
            RootBackAction.GoTo(RootPage.Tabs),
            action(page = RootPage.SubtitleSetting, playbackSubOrigin = RootPage.Tabs),
        )
        assertEquals(
            RootBackAction.GoTo(RootPage.Tabs),
            action(page = RootPage.CustomSources, customSourcesOrigin = RootPage.Tabs),
        )
        // 历史与收藏设置从播放历史齿轮进入，返回回历史页
        assertEquals(
            RootBackAction.GoTo(RootPage.History),
            action(page = RootPage.LibrarySetting, librarySettingOrigin = RootPage.History),
        )
    }

    @Test fun homeFolderBacksOutBeforeGoingHomeTab() {
        assertEquals(
            RootBackAction.CloseHomeFolder,
            action(page = RootPage.Tabs, homeCanGoBack = true),
        )
        assertEquals(RootBackAction.GoHomeTab, action(page = RootPage.Tabs, homeCanGoBack = false))
        // 在别的页面时首页文件夹状态不抢返回
        assertEquals(
            RootBackAction.GoTo(RootPage.Tabs),
            action(page = RootPage.Search, homeCanGoBack = true),
        )
    }
}
