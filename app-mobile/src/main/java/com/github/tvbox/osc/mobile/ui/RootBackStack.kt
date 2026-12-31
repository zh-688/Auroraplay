package com.github.tvbox.osc.mobile.ui

/**
 * 根部页面栈的页面集合（原 MobileRoot 私有 Page 枚举，第 1 批关键合同测试
 * 抽取）：页面不是真栈，是「当前页 + 各页来路 origin」的写死返回关系，
 * 返回判定在 [rootBackAction] 一处，MobileRoot 只执行动作（关详情、退文件夹
 * 层、切 Tab 等副作用留在界面层），判定顺序与抽取前逐字一致。
 */
internal enum class RootPage {
    Tabs, Detail, ApiList, ThemeSetting, NavigationSetting, DanmakuSetting, SubtitleSetting,
    PlaybackSetting, EpisodeRuleSetting, ChromeButtonSetting, DetailChromeButtonSetting,
    PlaybackParamsSetting, WallpaperSetting, LibrarySetting, CacheManage, LogSettings,
    LocalBackup, WallpaperLibrary, Search, Favorite, History, SourceFolder, CustomSources,
    HomeTopSetting, StartupSetting,
}

/** 系统返回一次该做什么；执行细节（动画方向、关 VM、退文件夹层）在 MobileRoot。 */
internal sealed interface RootBackAction {
    /** 关简介超链接分类覆盖层（不在详情之下时优先于一切）。 */
    data object CloseVodLink : RootBackAction

    /** 详情还在打开中：取消打开，这次返回到此为止。 */
    data object CancelDetailOpening : RootBackAction

    /** 首页还在加载：取消加载，不退页。 */
    data object CancelHomeLoading : RootBackAction

    /** 回到指定页（二级设置页回其枢纽/来路、其余回 Tabs），方向一律后退。 */
    data class GoTo(val page: RootPage) : RootBackAction

    /** 历史/收藏回到底下那个 Tab，方向按底栏位置算，不写死后退。 */
    data object GoTabsFromLibrary : RootBackAction

    /** 退详情回其来路页（来路随后复位 Tabs）。 */
    data object DetailBack : RootBackAction

    /** 文件夹页：先在文件夹里退一层，退完了才关页面回其来路。 */
    data object FolderBackOrExit : RootBackAction

    /** 首页文件夹里退一层，还原进入前的列表。 */
    data object CloseHomeFolder : RootBackAction

    /** 已在 Tabs 且不在首页 Tab：回首页 Tab。 */
    data object GoHomeTab : RootBackAction
}

/** 系统返回要不要被根部接管：都不满足时交给系统（退出应用）。 */
internal fun rootBackEnabled(
    vodLinkOpen: Boolean,
    page: RootPage,
    homeCanGoBack: Boolean,
    tabIsHome: Boolean,
    homeLoadInProgress: Boolean,
): Boolean =
    vodLinkOpen || page != RootPage.Tabs || homeCanGoBack || !tabIsHome || homeLoadInProgress

/**
 * 系统返回判定，顺序即优先级：超链接覆盖层 → 取消详情打开 → 取消首页加载 →
 * 当前页的返回关系 → 首页文件夹退层 → 回首页 Tab。
 *
 * [cancelDetailOpening] 是带副作用的探询（真取消了才回 true），只在轮到它
 * 判定时才调用，覆盖层优先时不许先把它执行掉。
 */
internal fun rootBackAction(
    vodLinkOpen: Boolean,
    vodLinkUnderDetail: Boolean,
    cancelDetailOpening: () -> Boolean,
    homeLoadInProgress: Boolean,
    page: RootPage,
    playbackSubOrigin: RootPage,
    customSourcesOrigin: RootPage,
    librarySettingOrigin: RootPage,
    homeCanGoBack: Boolean,
): RootBackAction = when {
    vodLinkOpen && !vodLinkUnderDetail -> RootBackAction.CloseVodLink
    cancelDetailOpening() -> RootBackAction.CancelDetailOpening
    homeLoadInProgress -> RootBackAction.CancelHomeLoading
    page == RootPage.WallpaperLibrary -> RootBackAction.GoTo(RootPage.WallpaperSetting)
    page == RootPage.ChromeButtonSetting || page == RootPage.DetailChromeButtonSetting ||
        page == RootPage.PlaybackParamsSetting -> RootBackAction.GoTo(RootPage.PlaybackSetting)
    page == RootPage.DanmakuSetting || page == RootPage.SubtitleSetting ->
        RootBackAction.GoTo(playbackSubOrigin)
    page == RootPage.EpisodeRuleSetting -> RootBackAction.GoTo(RootPage.DanmakuSetting)
    page == RootPage.NavigationSetting -> RootBackAction.GoTo(RootPage.Tabs)
    page == RootPage.CustomSources -> RootBackAction.GoTo(customSourcesOrigin)
    page == RootPage.LibrarySetting -> RootBackAction.GoTo(librarySettingOrigin)
    page == RootPage.Favorite || page == RootPage.History -> RootBackAction.GoTabsFromLibrary
    page == RootPage.ApiList || page == RootPage.HomeTopSetting ||
        page == RootPage.StartupSetting || page == RootPage.WallpaperSetting ||
        page == RootPage.ThemeSetting || page == RootPage.PlaybackSetting ||
        page == RootPage.CacheManage || page == RootPage.LogSettings ||
        page == RootPage.LocalBackup || page == RootPage.Search ->
        RootBackAction.GoTo(RootPage.Tabs)
    page == RootPage.Detail -> RootBackAction.DetailBack
    page == RootPage.SourceFolder -> RootBackAction.FolderBackOrExit
    homeCanGoBack -> RootBackAction.CloseHomeFolder
    else -> RootBackAction.GoHomeTab
}
