@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.tvbox.osc.mobile.ui

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained

import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs
import com.github.tvbox.osc.mobile.ui.adaptive.*
import com.github.tvbox.osc.mobile.ui.navigation.NavigationItem
import com.github.tvbox.osc.mobile.ui.navigation.SharedNavigationBar
import com.github.tvbox.osc.mobile.ui.navigation.navigationBarHeight
import com.github.tvbox.osc.mobile.ui.theme.NavPosition
import com.github.tvbox.osc.mobile.ui.theme.NavLayout
import com.github.tvbox.osc.mobile.ui.theme.NavGestureBar
import com.github.tvbox.osc.mobile.ui.theme.NAV_FIXED_BOTTOM_GAP_DP
import com.github.tvbox.osc.mobile.ui.theme.NavQuickAction
import com.github.tvbox.osc.mobile.ui.theme.MotionScene
import com.github.tvbox.osc.mobile.ui.theme.MotionSpeed
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.AppIcon
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppStroke
import com.github.tvbox.osc.mobile.ui.theme.AppType
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.getValue
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.tvbox.osc.mobile.MainActivity
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.mobile.data.HistoryItem
import com.github.tvbox.osc.mobile.data.ApiConfigViewModel
import com.github.tvbox.osc.mobile.data.HistoryResume
import com.github.tvbox.osc.mobile.data.DetailViewModel
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.data.HomeViewModel
import com.github.tvbox.osc.mobile.data.LocalScriptSourceStore
import com.github.tvbox.osc.mobile.ui.local.LocalConfig
import com.github.tvbox.osc.mobile.data.LoadPhase
import com.github.tvbox.osc.mobile.ui.detail.DetailScreen
import com.github.tvbox.osc.mobile.ui.glass.GlassSurface
import com.github.tvbox.osc.mobile.ui.home.HomeScreen
import com.github.tvbox.osc.mobile.ui.settings.ApiConfigScreen
import com.github.tvbox.osc.mobile.ui.settings.ApiPickerDialog
import com.github.tvbox.osc.mobile.ui.settings.AboutDialog
import com.github.tvbox.osc.mobile.ui.settings.SettingsScreen
import com.github.tvbox.osc.mobile.ui.wallpaper.TransitionBackdrop
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperBackground
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.rounded.Search
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.Settings as AppSettings
import com.github.tvbox.osc.util.PrefsConfig
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

/** 底部/侧边导航的一项：首页 / 设置。按 [key] 比较，状态保存（rememberSaveable）也按 key。 */
private class Tab private constructor(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val activeIcon: ImageVector,
) {
    override fun equals(other: Any?) = other is Tab && other.key == key
    override fun hashCode() = key.hashCode()

    companion object {
        val Home = Tab("home", "首页", Icons.Outlined.Home, Icons.Rounded.Home)
        val Settings = Tab("settings", "设置", Icons.Outlined.Settings, Icons.Rounded.Settings)
        val all: List<Tab> = listOf(Home, Settings)
    }
}

private enum class Page { Tabs, Detail, ApiList, ThemeSetting, NavigationSetting, DanmakuSetting, SubtitleSetting, PlaybackSetting, EpisodeRuleSetting, ChromeButtonSetting, DetailChromeButtonSetting, PlaybackParamsSetting, WallpaperSetting, LibrarySetting, CacheManage, LogSettings, LocalBackup, WallpaperLibrary, Search, Favorite, History, SourceFolder, CustomSources, HomeTopSetting, StartupSetting }

/** 设置子页面：进出走「设置页」场景动画（接口配置也从设置进） */
private val settingsPages = setOf(
    Page.ApiList, Page.CustomSources, Page.ThemeSetting, Page.NavigationSetting,
    Page.DanmakuSetting, Page.SubtitleSetting, Page.PlaybackSetting, Page.EpisodeRuleSetting,
    Page.ChromeButtonSetting, Page.DetailChromeButtonSetting, Page.PlaybackParamsSetting, Page.WallpaperSetting, Page.LibrarySetting,
    Page.WallpaperLibrary, Page.CacheManage, Page.LogSettings, Page.HomeTopSetting, Page.StartupSetting,
    Page.LocalBackup,
)

/**
 * 根部 ViewModel 懒持有（深层优化二批）：此前 MobileRoot 一组合就 viewModel()
 * 建齐详情/接口/搜索/收藏历史/分类链接/文件夹六个 VM，冷启动首帧前白付
 * 构造与 init（接口读 Prefs 线路、搜索读历史与屏蔽源、详情读集数模式等），
 * 多数用户这趟根本不进那些页。改成首次真正取用（点进详情/搜索/收藏…）
 * 才经 ViewModelProvider 建，实例仍存 Activity 的 ViewModelStore，
 * 与页面内 viewModel() 取到的是同一个；[created] 供根部效应/取消路径
 * 只看不建。首页 VM 冷启动就要用，保持直接建。
 */
private class LazyVm<T : androidx.lifecycle.ViewModel>(
    owner: androidx.lifecycle.ViewModelStoreOwner,
    private val clazz: Class<T>,
) : kotlin.properties.ReadOnlyProperty<Any?, T> {
    private val delegate = lazy { androidx.lifecycle.ViewModelProvider(owner)[clazz] }
    val created: Boolean get() = delegate.isInitialized()
    override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = delegate.value
}

@Composable
fun MobileRoot() {
    val hazeState = rememberHazeState()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val backupActions = com.github.tvbox.osc.mobile.ui.settings.rememberBackupActions()
    val navigationConfig = LocalThemeConfig.current.navigation

    var page by remember { mutableStateOf(Page.Tabs) }
    // 每页的 rememberSaveable 状态（列表滚动位置等）：切换 page 后是否保留记忆。
    // 页面用 when(page) 手写栈，返回上一级时 composable 会离开组合再重建，
    // 没有这个 holder 的话上一页的 rememberLazyListState / rememberScrollState 全部丢失、回到顶部。
    val pageStateHolder = rememberSaveableStateHolder()
    // Tab 切换（首页/推荐/设置…）同理：切走再切回要保留该 tab 的滚动位置
    val tabStateHolder = rememberSaveableStateHolder()
    val startupNavigationKey = remember {
        val requested = if (navigationConfig.enabled) navigationConfig.startupKey else ""
        if (requested == "last") Prefs.get(AppSettings.NAVIGATION_LAST_TAB) else requested
    }
    var startupNavigationResolved by remember { mutableStateOf(startupNavigationKey.isEmpty()) }
    var tab by remember {
        val preferred = Tab.all.firstOrNull { it.key == startupNavigationKey && it.key !in navigationConfig.hidden }
        mutableStateOf(preferred ?: Tab.Home)
    }
    LaunchedEffect(tab.key) { Prefs.put(AppSettings.NAVIGATION_LAST_TAB, tab.key) }
    /** 首页主题打开了二级分类页：这时不显示底部导航 */
    var homeSubPage by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showApiPicker by remember { mutableStateOf(false) }
    // 自定义站源独立页的来路：首页右上角直达返回首页，接口页编辑进入返回接口页
    var customSourcesOrigin by remember { mutableStateOf(Page.Tabs) }
    var detailItem by remember { mutableStateOf<VodItem?>(null) }
    // 详情页的来路：从搜索结果/收藏/历史点进去的，返回时回那一页
    var detailOrigin by remember { mutableStateOf(Page.Tabs) }
    // 字幕/弹幕设置来路：搜索直达回设置主页，经播放设置进入回播放设置
    var playbackSubOrigin by remember { mutableStateOf(Page.Tabs) }
    // 历史与收藏设置来路：设置页进入回设置主页，播放历史齿轮进入回播放历史
    var librarySettingOrigin by remember { mutableStateOf(Page.Tabs) }
    // 页面切换方向显式记录
    var navForward by remember { mutableStateOf(true) }

    // 简介超链接的分类页：站源 + 链接
    var vodLinkCategory by remember { mutableStateOf<Pair<String, com.github.tvbox.osc.mobile.ui.detail.VodLinkSpan>?>(null) }
    // 从链接列表点进详情：详情盖在列表上，返回先回列表，不退到首页
    var vodLinkUnderDetail by remember { mutableStateOf(false) }
    // 分类页覆盖层进出转场（两段式挂载，同底弹层）：打开按页面前进几何整幅滑入，
    // 关闭按页面返回几何整幅滑出；点进详情时立即让位（详情自己的转场盖过来），
    // 详情退出回列表时直接落位不重播滑入，保留「退详情回列表」的原有观感。
    var vodLinkMounted by remember { mutableStateOf(false) }
    var vodLinkVisible by remember { mutableStateOf(false) }
    var vodLinkShown by remember {
        mutableStateOf<Pair<String, com.github.tvbox.osc.mobile.ui.detail.VodLinkSpan>?>(null)
    }
    var vodLinkWasUnderDetail by remember { mutableStateOf(false) }
    // 文件夹浏览页（搜索结果里的文件夹等）：返回时回到来的那页
    var browseOrigin by remember { mutableStateOf(Page.Search) }

    val enterDetail: () -> Unit = {
        if (page != Page.Detail) detailOrigin = page
        navForward = true
        page = Page.Detail
    }

    val homeVm: HomeViewModel = viewModel()
    // 内存紧张兜底：系统 trim 时放掉首页分类缓存（屏幕上的列表不动），
    // 回调在主线程，与 ViewModel 的缓存访问同线程。
    DisposableEffect(homeVm) {
        val callbacks = object : android.content.ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) = homeVm.trimCaches(level)
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) = Unit
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = homeVm.trimCaches(android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
        }
        context.applicationContext.registerComponentCallbacks(callbacks)
        onDispose { context.applicationContext.unregisterComponentCallbacks(callbacks) }
    }
    val homeState by homeVm.state.collectAsStateWithLifecycle()
    // 首页的提示（刷新失败、站源动作的 msg 等）：之前没人接，提示一直发不出来
    val homeActionMessage by homeVm.actionMessage.collectAsStateWithLifecycle()
    LaunchedEffect(homeActionMessage) {
        homeActionMessage?.let {
            // 长说明（如权限引导）短 Toast 看不完，按长度切长 Toast
            AppToast.show(context, it, long = it.length > 24)
            homeVm.clearActionMessage()
        }
    }
    val configurationReady by homeVm.configurationReady.collectAsStateWithLifecycle()
    // 界面时序埋点（默认关）：冷启动记一行当时的壁纸/动效/导航配置，
    // 复现偶发模糊时能确认是哪套组合触发的
    val sceneMotionForLog = LocalThemeConfig.current.sceneMotion
    LaunchedEffect(Unit) {
        UiTimingLog.log {
            val wp = com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state.value
            "rootMount page=$page tab=${tab.key} wallpaperActive=${wp.isActive} " +
                "wallpaperBlur=${wp.blur} wallpaperOpacity=${wp.opacity} " +
                "customNav=${navigationConfig.enabled} navMaterial=${navigationConfig.material} " +
                "scene=$sceneMotionForLog homePhase=${homeState.phase} " +
                "homeItems=${homeState.items.size} fromSnapshot=${homeState.fromSnapshot}"
        }
    }
    // 缓存：内存吃紧时放掉内存层、轮播素材预读；首页起来后再做每天一次的维护
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(20_000)
        runCatching { com.github.tvbox.osc.mobile.cache.CacheCenter.maintainIfDue(context) }
    }
    // 非首页 VM 全部延后到首次取用才建（见 LazyVm）：委托别名本身不建，
    // 真正触发创建的是各处第一次读它的用户动作/进页面分支。
    val vmOwner = androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current
    val detailVmLazy = remember(vmOwner) { LazyVm(vmOwner!!, DetailViewModel::class.java) }
    val detailVm: DetailViewModel by detailVmLazy
    // detailState/openingItem 不在根部收集：详情加载中状态连变，根部收集会让整棵树
    // （含动画中还留着的首页）跟着重组，进详情明显卡。改到详情分支/进度条内部收集。
    val apiVmLazy = remember(vmOwner) { LazyVm(vmOwner!!, ApiConfigViewModel::class.java) }
    val apiVm: ApiConfigViewModel by apiVmLazy
    // 接口线路/当前接口只在接口选择弹窗打开（或 VM 已因别的操作建好）时才收集；
    // 没建时当前接口直接读 Prefs，与 ApiConfigViewModel.init 的初值同源，
    // 历史页按它分仓的口径不变。弹窗一打开 VM 建好、线路随即填上。
    val apiLines: List<com.github.tvbox.osc.mobile.data.ApiLine> =
        if (apiVmLazy.created || showApiPicker) {
            val lines by apiVm.lines.collectAsStateWithLifecycle()
            lines
        } else emptyList()
    val activeApiUrl: String = if (apiVmLazy.created || showApiPicker) {
        val url by apiVm.activeUrl.collectAsStateWithLifecycle()
        url
    } else Prefs.get(PrefsConfig.API_URL, "")
    val searchVmLazy = remember(vmOwner) {
        LazyVm(vmOwner!!, com.github.tvbox.osc.mobile.data.SearchViewModel::class.java)
    }
    val searchVm: com.github.tvbox.osc.mobile.data.SearchViewModel by searchVmLazy
    val libraryVmLazy = remember(vmOwner) {
        LazyVm(vmOwner!!, com.github.tvbox.osc.mobile.data.LibraryViewModel::class.java)
    }
    val libraryVm: com.github.tvbox.osc.mobile.data.LibraryViewModel by libraryVmLazy
    // 历史/收藏不在根部预加载：进对应页面时才订阅 Room，冷启动先把资源留给首页。
    val vodLinkVmLazy = remember(vmOwner) {
        LazyVm(vmOwner!!, com.github.tvbox.osc.mobile.data.VodLinkCategoryViewModel::class.java)
    }
    val vodLinkVm: com.github.tvbox.osc.mobile.data.VodLinkCategoryViewModel by vodLinkVmLazy
    val browseVmLazy = remember(vmOwner) {
        LazyVm(vmOwner!!, com.github.tvbox.osc.mobile.data.FolderBrowseViewModel::class.java)
    }
    val browseVm: com.github.tvbox.osc.mobile.data.FolderBrowseViewModel by browseVmLazy

    // 「需要所有文件访问权限」统一引导：说明为什么、去授权、回来自动继续原操作。
    // 待办操作（含外部打开暂存的 Uri）就存在弹窗状态的回调里。
    var storagePrompt by remember { mutableStateOf<StoragePermissionPrompt?>(null) }
    val storageSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val prompt = storagePrompt.also { storagePrompt = null }
        if (LocalConfig.hasStoragePermission()) {
            prompt?.onGranted?.invoke()
        } else if (prompt != null) {
            prompt.onCancelled()
            AppToast.show(context, prompt.deniedMessage)
        }
    }
    fun withStoragePermission(
        message: String,
        deniedMessage: String,
        onCancelled: () -> Unit = {},
        action: () -> Unit,
    ) {
        if (LocalConfig.hasStoragePermission()) {
            action()
        } else {
            // 已有弹窗时把新操作排在后面，授权回来一起继续，不丢先到的那次。
            val existing = storagePrompt
            storagePrompt = if (existing == null) {
                StoragePermissionPrompt(message, deniedMessage, action, onCancelled)
            } else {
                existing.copy(
                    onGranted = { existing.onGranted(); action() },
                    onCancelled = { existing.onCancelled(); onCancelled() },
                )
            }
        }
    }

    val navigationItems = Tab.all.map { entry ->
        NavigationItem(entry.key, entry.label, entry.icon, entry.activeIcon, true, null)
    } + com.github.tvbox.osc.mobile.ui.navigation.libraryNavigationItems()
    // 底栏四个目的地不在同一层：首页、设置是 Tab，历史、收藏是独立 Page。
    // 方向以前各写各的——去历史/收藏写死前进、回 Tab 写死后退，于是
    // 历史/收藏点设置也向右滑、设置点历史也向左滑，和底栏左右顺序对不上。
    // 统一按底栏实际显示顺序比位置：目标在右边 = 向左滑入（forward），
    // 目标在左边 = 向右滑入。顺序跟随用户在底栏设置里排的 order，
    // 没排过的按入口原顺序排在后面，与 SharedNavigationBar 的排序一致。
    val navOrderPositions = navigationConfig.order.withIndex().associate { it.value to it.index }
    val navDisplayKeys = navigationItems.distinctBy { it.key }
        .sortedBy { navOrderPositions[it.key] ?: (navigationConfig.order.size + navigationItems.indexOf(it)) }
        .map { it.key }
    fun currentNavKey(): String = when (page) {
        Page.History -> "history"
        Page.Favorite -> "favorites"
        else -> tab.key
    }
    /** 去底栏某个目的地该向哪边滑：true = 目标在右边、向左滑入 */
    fun navForwardTo(targetKey: String): Boolean {
        val from = navDisplayKeys.indexOf(currentNavKey())
        val to = navDisplayKeys.indexOf(targetKey)
        return if (from >= 0 && to >= 0) to >= from else true
    }
    LaunchedEffect(configurationReady, navigationItems.map { it.key to it.available }) {
        if (configurationReady && !startupNavigationResolved) {
            startupNavigationResolved = true
            navigationItems.firstOrNull { it.action == null && it.key == startupNavigationKey && it.available && it.key !in navigationConfig.hidden }
                ?.let { item -> Tab.all.firstOrNull { it.key == item.key }?.let { tab = it } }
        }
    }
    LaunchedEffect(navigationItems.map { it.key to it.available }, navigationConfig.hidden, navigationConfig.enabled, tab.key) {
        if (navigationItems.none { it.key == tab.key && it.available } ||
            navigationConfig.enabled && tab.key in navigationConfig.hidden) tab = Tab.Home
    }

    LaunchedEffect(Unit) {
        if (activity != null) homeVm.load(activity)
    }

    // 其它应用通过“打开方式”把 .py/.js 交给 Koreplay 时，直接进入
    // 自定义站源聚合导入流程，不要求用户先手动打开接口配置页。
    LaunchedEffect(activity) {
        val host = activity ?: return@LaunchedEffect
        MainActivity.externalScriptUris.collect { uris ->
            page = Page.ApiList
            // 没权限时先暂存这批 Uri 并弹窗引导，授权回来自动继续导入，
            // 不再静默失败只报「未找到可导入文件」。
            withStoragePermission(
                message = "导入的 py/js 站源会写入共享存储的 Shiguang/sources 目录，需要先开启「所有文件访问」权限。开启后会自动继续导入刚才的文件。",
                deniedMessage = "未开启所有文件访问权限，未导入站源",
            ) {
                apiVm.importLocalScripts(host, uris) { count ->
                    if (count > 0) homeVm.load(host)
                    AppToast.show(
                        context,
                        when {
                            count > 0 -> "已快速添加 $count 个自定义站源"
                            !LocalConfig.hasStoragePermission() -> "未开启所有文件访问权限，未导入站源"
                            else -> "未找到可导入的 .py/.js 文件"
                        },
                    )
                }
            }
        }
    }

    DisposableEffect(activity) {
        val host = activity as? MainActivity
        val handler: () -> Boolean = {
            when {
                // 只看不建：详情 VM 还没建说明没打开过详情，无可取消
                detailVmLazy.created && detailVm.cancelOpening() -> true
                page == Page.Detail -> {
                    detailVm.close()
                    vodLinkUnderDetail = false
                    page = detailOrigin
                    detailOrigin = Page.Tabs
                    true
                }
                else -> false
            }
        }
        host?.onSpiderFinish = handler
        onDispose {
            host?.let { if (it.onSpiderFinish === handler) it.onSpiderFinish = null }
            if (detailVmLazy.created) detailVm.cancelOpening()
        }
    }

    // 用户离开详情页/换 tab/换源时，取消进行中的详情请求（防止迟到回包自动起播）。
    // 秒进流程下「进详情页」也改 page，不能跟着取消，只在不在详情页时取消。
    LaunchedEffect(page, tab, homeState.sourceKey, homeState.selectedTypeId) {
        if (page != Page.Detail && detailVmLazy.created) detailVm.cancelOpening()
    }

    // 搜索只在搜索页跑：进详情/离开就暂停，回来续跑
    LaunchedEffect(page) {
        // 搜索 VM 没建过就不用暂停/续跑，别为效应把 VM 提前建出来
        if (searchVmLazy.created) {
            if (page == Page.Search) searchVm.resumeSearch() else searchVm.pauseSearch()
        }
    }

    val openVodDetail: (VodItem) -> Unit = { item ->
        // 进详情先让搜索让路，详情才有车道（搜索 VM 没建过则无搜索可让）
        if (searchVmLazy.created) searchVm.pauseSearch()
        // 秒进：立刻进详情页（页面自身显示加载态），数据到了再填
        detailItem = item
        enterDetail()
        detailVm.open(
            item,
            detailVm.sourceNameOf(item.sourceKey),
            onReady = {},
            onError = { AppToast.show(context, it) },
        )
    }

    fun openLibraryDetail(item: VodItem, resume: HistoryResume?) {
        detailItem = item
        enterDetail()
        detailVm.open(
            item, detailVm.sourceNameOf(item.sourceKey), onReady = {},
            onError = { AppToast.show(context, it) },
            resumeFlag = resume?.flag,
            resumeIndex = resume?.index ?: -1,
            // 历史入口只看「历史自动播放」开关，与普通详情的「自动播放」互不干扰；
            // 关掉时明确抑制起播（停在上次线路/集的封面等手动点），收藏仍走普通开关
            requestedAutoplay = if (resume != null && PlaybackPrefs.historyAutoPlay) true else null,
            suppressAutoplay = resume != null && !PlaybackPrefs.historyAutoPlay,
        )
    }

    // Opening is owned by the library page; a second tap replaces an outstanding lookup.
    var libraryRequest by remember { mutableStateOf<Pair<VodItem, HistoryItem?>?>(null) }
    fun openLibraryItem(item: VodItem, history: HistoryItem? = null) {
        if (history != null && history.historyApi != RoomDataManger.currentHistoryApi()) return
        val source = com.github.tvbox.osc.api.ApiConfig.get().getSource(item.sourceKey)
        if (item.sourceKey.isNotEmpty() && source == null) {
            libraryRequest = null
            navForward = true
            searchVm.onInput(item.name)
            searchVm.search(item.name)
            page = Page.Search
            return
        }
        libraryRequest = item to history
    }

    LaunchedEffect(libraryRequest, page, activeApiUrl) {
        val (item, history) = libraryRequest ?: return@LaunchedEffect
        val origin = if (history == null) Page.Favorite else Page.History
        fun stillOnEntry() = page == origin && (history == null || history.historyApi == RoomDataManger.currentHistoryApi())
        if (stillOnEntry()) {
            val fixed = if (item.id.isBlank() && item.name.isNotBlank()) {
                val id = kotlinx.coroutines.withTimeoutOrNull(15_000) {
                    searchVm.quickSearch(item.name, item.sourceKey).firstOrNull()?.id
                }
                if (id.isNullOrBlank()) item else item.copy(id = id)
            } else item
            ensureActive()
            if (stillOnEntry()) {
                openLibraryDetail(fixed, history?.let { HistoryResume(it.historyApi, it.vodInfo) })
            }
        }
        libraryRequest = null
    }

    /** 长按卡片快搜：带片名直接进搜索页开搜 */
    val openQuickSearch: (VodItem) -> Unit = { item ->
        if (item.name.isNotBlank()) {
            searchVm.onInput(item.name)
            searchVm.search(item.name)
            navForward = true
            page = Page.Search
        }
    }

    /** 文件夹浏览页：按条目自己的站源拉分类，返回回到来的那页 */
    val openFolderPage: (VodItem) -> Unit = { item ->
        if (item.id.isNotBlank()) {
            browseOrigin = page
            browseVm.open(
                com.github.tvbox.osc.mobile.data.FolderLevel(
                    sourceKey = item.sourceKey.ifEmpty { homeState.sourceKey },
                    categoryId = item.id,
                    title = item.name,
                ),
            )
            navForward = true
            page = Page.SourceFolder
        }
    }

    /** onFolder 决定文件夹条目在哪下钻：首页分类列表里原地进，其它列表新开一层 */
    fun openVodItem(
        item: VodItem,
        onFolder: (VodItem) -> Unit = openFolderPage,
    ) {
        android.util.Log.i(
            "MobileVodClick",
            "tap source=${item.sourceKey} id=${item.id} name=${item.name} tag=${item.tag} action=${item.action}",
        )
        when {
            com.github.tvbox.osc.mobile.data.action.MobileActionHandler.isActionItem(
                item,
                com.github.tvbox.osc.api.ApiConfig.get().getSource(item.sourceKey.ifEmpty { homeState.sourceKey }),
            ) -> {
                if (detailVmLazy.created) detailVm.cancelOpening()
                val actionSource = com.github.tvbox.osc.api.ApiConfig.get()
                    .getSource(item.sourceKey.ifEmpty { homeState.sourceKey })
                if (actionSource != null) {
                    com.github.tvbox.osc.mobile.data.action.MobileActionHandler.handle(
                        item = item,
                        source = actionSource,
                        onRefresh = { homeVm.refresh() },
                        onNavigateDetail = { ids, skey ->
                            val key = skey?.takeIf { it.isNotBlank() } ?: item.sourceKey
                            openVodDetail(item.copy(id = ids, name = ids, sourceKey = key, action = null, tag = ""))
                        },
                        onNavigateSearch = { keyword, _ ->
                            searchVm.onInput(keyword)
                            searchVm.search(keyword)
                            navForward = true
                            page = Page.Search
                        },
                    )
                }
            }
            item.isCategoryEntry -> {
                if (detailVmLazy.created) detailVm.cancelOpening()
                onFolder(item)
            }
            // indexs=1 的源专门用来搜索，msearch: 项同理，点一下直接跳搜索
            item.id.contains("msearch:") ||
                com.github.tvbox.osc.api.ApiConfig.get()
                    .getSource(item.sourceKey)?.indexs == 1 -> openQuickSearch(item)
            else -> {
                android.util.Log.i("MobileVodClick", "dispatch=detail-request id=${item.id} name=${item.name}")
                openVodDetail(item)
            }
        }
    }

    val openItem: (VodItem) -> Unit = { openVodItem(it) }

    // 简介超链接：有分类 id 走该站源的分类列表（带 extend 筛选），只有名字才退回关键词搜索
    fun openVodLink(span: com.github.tvbox.osc.mobile.ui.detail.VodLinkSpan) {
        // 简介面板是独立弹窗窗口，点链接先收起来，不然列表页被压在它下面
        if (detailVm.state.value.summaryExpanded) detailVm.toggleSummary()
        if (span.categoryId.isBlank()) {
            searchVm.onInput(span.categoryName)
            searchVm.search(span.categoryName)
            navForward = true
            page = Page.Search
            return
        }
        val sourceKey = detailVm.state.value.info?.sourceKey.orEmpty()
        if (sourceKey.isBlank()) {
            AppToast.show(context, "当前影片没有关联站源")
            return
        }
        vodLinkVm.open(sourceKey, span)
        vodLinkCategory = sourceKey to span
        vodLinkUnderDetail = false
    }

    // 系统返回：取消加载 → 退详情页、文件夹，最后回首页 tab
    LaunchedEffect(page) { if (page != Page.Detail) vodLinkUnderDetail = false }
    val homeLoadInProgress = page == Page.Tabs && tab == Tab.Home &&
        (homeState.phase == LoadPhase.Loading ||
            homeState.phase == LoadPhase.Ready && homeState.listPhase == LoadPhase.Loading)
    BackHandler(
        enabled = vodLinkCategory != null ||
            page != Page.Tabs || homeState.canGoBack || tab != Tab.Home || homeLoadInProgress,
    ) {
        when {
            vodLinkCategory != null && !vodLinkUnderDetail -> vodLinkCategory = null
            detailVmLazy.created && detailVm.cancelOpening() -> Unit
            homeLoadInProgress -> homeVm.cancelHomeLoading()
            page == Page.WallpaperLibrary -> {
                navForward = false
                page = Page.WallpaperSetting
            }
            page == Page.ChromeButtonSetting || page == Page.DetailChromeButtonSetting || page == Page.PlaybackParamsSetting -> {
                navForward = false
                page = Page.PlaybackSetting
            }
            page == Page.DanmakuSetting || page == Page.SubtitleSetting -> {
                navForward = false
                page = playbackSubOrigin
            }
            page == Page.EpisodeRuleSetting -> {
                navForward = false
                page = Page.DanmakuSetting
            }
            page == Page.NavigationSetting -> {
                navForward = false
                page = Page.Tabs
            }
            page == Page.CustomSources -> {
                navForward = false
                page = customSourcesOrigin
            }
            page == Page.LibrarySetting -> {
                navForward = false
                page = librarySettingOrigin
            }
            page == Page.Favorite || page == Page.History -> {
                // 返回手势回的是底下那个 Tab（从设置进的历史，返回回设置，
                // 不是首页）：方向按底栏位置，回右边的向左滑、回左边的向右滑
                navForward = navForwardTo(tab.key)
                page = Page.Tabs
            }
            page == Page.ApiList || page == Page.HomeTopSetting || page == Page.StartupSetting ||
                page == Page.WallpaperSetting || page == Page.ThemeSetting || page == Page.PlaybackSetting ||
                page == Page.CacheManage || page == Page.LogSettings || page == Page.LocalBackup ||
                page == Page.Search -> {
                navForward = false
                page = Page.Tabs
            }
            page == Page.Detail -> {
                navForward = false
                detailVm.close()
                vodLinkUnderDetail = false
                page = detailOrigin
                detailOrigin = Page.Tabs
            }
            page == Page.SourceFolder -> {
                // 先在文件夹里退一层，退完了才关页面
                if (!browseVm.back()) {
                    navForward = false
                    page = browseOrigin
                }
            }
            homeState.canGoBack -> homeVm.closeFolder()
            else -> {
                navForward = navForwardTo(Tab.Home.key)
                tab = Tab.Home
            }
        }
    }

    // 系统转场的 96dp 位移（按当前密度换算）。定义在根 Box 外面：
    // Box 内的页面转场和 Box 外的简介超链接分类列表层都要用它
    val detailSystemOffsetPx = with(LocalDensity.current) { 96.dp.roundToPx() }

    Box(Modifier.fillMaxSize()) {
        // 横屏：底栏换成左侧竖向导航，Tab 页内容整体右移让出导航栏（背景仍铺满）
        val shellWindow = windowLayout()
        val customNav = navigationConfig.enabled
        val shellLandscape = if (!customNav) shellWindow.landscape else when (navigationConfig.position) {
            NavPosition.AUTO -> shellWindow.landscape || shellWindow.wide
            NavPosition.BOTTOM -> false
            NavPosition.SIDE -> shellWindow.wide || shellWindow.landscape
        }
        var hideAppNavigation by remember(tab.key) { mutableStateOf(false) }
        val setAppNavigationHidden: (Boolean) -> Unit = remember(tab.key) {
            { hidden -> hideAppNavigation = hidden }
        }
        val density = LocalDensity.current
        val imeVisible = WindowInsets.ime.getBottom(density) > 0
        // 历史/收藏与 Tab 页共用导航栏（高亮对应项），进这两页导航不消失
        val navPage = page == Page.Tabs || page == Page.History || page == Page.Favorite
        val showNav = navPage && !imeVisible &&
            !(page == Page.Tabs && homeSubPage && tab == Tab.Home) &&
            (page != Page.Tabs || !hideAppNavigation)
        val endRail = customNav && navigationConfig.railOnRight
        val railSize = if (customNav) navigationConfig.railWidthDp.dp else NavRailWidth
        val railInset = if (shellLandscape && showNav && !endRail) railSize + safeStartInset(ignoreVisibility = true) else 0.dp
        val railEndInset = if (shellLandscape && showNav && endRail) railSize + safeEndInset(ignoreVisibility = true) else 0.dp
        // 首页一直保留在详情下方，安全区不随覆盖层隐藏/显示系统栏而跳变。
        val systemBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
        val actualBarHeight = navigationBarHeight(navigationConfig)
        // 小白条适配两种做法（设置→底部导航栏→留白与宽度）：让开=小白条高度+悬浮距离；
        // 固定悬空=不算小白条高度，恒距屏幕底 14dp（紫映做法）。贴底通栏不适用。
        val fixedGestureBar = navigationConfig.gestureBarMode == NavGestureBar.FIXED &&
            navigationConfig.layout != NavLayout.DOCKED
        val navigationBottomGap = when {
            navigationConfig.layout == NavLayout.DOCKED -> 0.dp
            fixedGestureBar -> NAV_FIXED_BOTTOM_GAP_DP.dp
            else -> navigationConfig.bottomGapDp.dp
        }
        // 系统栏 inset 不进动画（与首页顶栏同一原则，见 stableStatusTop）：
        // 首帧 inset 未到时 systemBottom/安全区是 0，塞进 animateDpAsState
        // 会在 inset 到齐后把差值滑出来，内容刚进来先小后移。
        // 动画目标先扣掉系统那截、动画外再加回，总量与原来逐项相等，
        // 导航显隐的平滑过渡不变（系统那截显隐期间本来就不变）。
        val bottomInsetTarget = if (!customNav) null else if (!showNav || shellLandscape) {
            16.dp
        } else actualBarHeight + navigationBottomGap + (if (fixedGestureBar) -systemBottom else 0.dp) + 16.dp
        // 导航显隐/键盘弹出时内容让位平滑过渡，不瞬跳（与导航栏滑入滑出同时长同曲线）
        val bottomInsetAnimated by animateDpAsState(
            bottomInsetTarget ?: 0.dp, AppMotion.spec(), label = "bottomInset",
        )
        val bottomInset = if (bottomInsetTarget == null) null else bottomInsetAnimated + systemBottom
        val railBarAnimated by animateDpAsState(
            if (shellLandscape && showNav && !endRail) railSize else 0.dp,
            AppMotion.spec(), label = "railInset",
        )
        val railEndBarAnimated by animateDpAsState(
            if (shellLandscape && showNav && endRail) railSize else 0.dp,
            AppMotion.spec(), label = "railEndInset",
        )
        val railInsetAnimated = railBarAnimated +
            if (shellLandscape && showNav && !endRail) safeStartInset(ignoreVisibility = true) else 0.dp
        val railEndInsetAnimated = railEndBarAnimated +
            if (shellLandscape && showNav && endRail) safeEndInset(ignoreVisibility = true) else 0.dp
        var navScrolledAway by remember(tab.key, showNav, shellLandscape, navigationConfig.hideOnScroll) { mutableStateOf(false) }
        val touchExploration = (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)
            ?.isTouchExplorationEnabled == true
        val hideOnScroll = customNav && navigationConfig.hideOnScroll && !shellLandscape && !touchExploration
        val scrollThreshold = with(density) { 32.dp.toPx() }
        val navScrollConnection = remember(hideOnScroll, scrollThreshold, tab.key, showNav, shellLandscape) {
            object : NestedScrollConnection {
                var distance = 0f
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (!hideOnScroll || source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y != 0f && consumed.y == 0f) {
                        navScrolledAway = false
                        distance = 0f
                    } else if (consumed.y != 0f) {
                        if (distance * consumed.y < 0f) distance = 0f
                        distance += consumed.y
                        if (kotlin.math.abs(distance) > scrollThreshold) {
                            navScrolledAway = distance < 0f
                            distance = 0f
                        }
                    }
                    return Offset.Zero
                }
                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    if (available.y != 0f) navScrolledAway = false
                    return Velocity.Zero
                }
            }
        }
        val selectNavigation: (String) -> Unit = { key ->
            startupNavigationResolved = true
            Tab.all.firstOrNull { it.key == key }?.let { target ->
                if (page == Page.Tabs && target == tab && customNav && navigationConfig.reselectScrollTop) {
                    NavigationScrollRequests.request(key)
                } else {
                    navForward = navForwardTo(target.key)
                    tab = target
                    page = Page.Tabs
                }
                navScrolledAway = false
            }
        }
        LaunchedEffect(page) {
            if (page == Page.History || page == Page.Favorite) navScrolledAway = false
        }
        // Haze 双源验证结论（深层优化二批）：壁纸激活时壁纸层 + 内容层两个
        // hazeSource 缺一不可——内容区 surface 全透明，只采内容会把壁纸采成
        // 透明/黑，只采壁纸则海报滚到导航栏下不进模糊，两种都会改观感，
        // 故双源保留、不盲删。真正的浪费在无消费者时：全应用只有导航栏
        // （自定义/默认底栏与侧栏）采样这份 hazeState，进详情/搜索/设置、
        // 键盘弹出、导航滚走后，壁纸源仍在每帧把整屏图层录进 GraphicsLayer
        // （播放页也照录）。改成消费者在场才注册源：导航出现同帧注册
        // （进入动画第一帧就有模糊，与原来一致），消失后多留 500ms 覆盖
        // 滑出动画再注销，观感不变、闲时零录制。
        val navConsumerVisible = showNav && !(customNav && navScrolledAway && page == Page.Tabs)
        var hazeExiting by remember { mutableStateOf(false) }
        var navWasVisible by remember { mutableStateOf(navConsumerVisible) }
        LaunchedEffect(navConsumerVisible) {
            if (navConsumerVisible) {
                navWasVisible = true
                hazeExiting = false
            } else if (navWasVisible) {
                // 只在真发生过「可见→消失」时保留退出动画那一段，
                // 冷启动本就无导航时不误开
                navWasVisible = false
                hazeExiting = true
                kotlinx.coroutines.delay(500)
                hazeExiting = false
            }
        }
        val hazeSourceState = if (navConsumerVisible || hazeExiting) hazeState else null
        // 分场景动画：详情 / 设置子页 / 其余二级页各选各的，默认全部关闭
        val sceneMotion = LocalThemeConfig.current.sceneMotion
        // 转场不透明底只在真的播动画时铺：页面透明、根层壁纸一份，滑动时
        // 新页间隙会透出旧页重叠（截图实证）；动画关时不铺、零开销
        val pageBackdrop = AppMotion.sceneEnabled(MotionScene.SECONDARY) ||
            AppMotion.sceneEnabled(MotionScene.DETAIL) ||
            AppMotion.sceneEnabled(MotionScene.SETTINGS)
        val tabBackdrop = AppMotion.sceneEnabled(MotionScene.BOTTOM_NAV)
        // 壁纸层只在根层挂一份常驻：页面/底栏切换时壁纸不动，只有内容转场，
        // 不再每页各挂一份随动画滑动叠化（切换割裂、亮度叠加的来源）
        WallpaperBackground(
            Modifier.fillMaxSize(),
            hazeState = hazeSourceState,
        ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val scene = when {
                    targetState == Page.Detail || initialState == Page.Detail -> MotionScene.DETAIL
                    targetState in settingsPages || initialState in settingsPages -> MotionScene.SETTINGS
                    else -> MotionScene.SECONDARY
                }
                AppMotion.scene(sceneMotion[scene], navForward, detailSystemOffsetPx)
            },
            label = "page",
        ) { current ->
            TransitionBackdrop(pageBackdrop) {
            // 用 SaveableStateProvider 按 page 归档每页状态，返回上一级时滚动位置等自动恢复
            pageStateHolder.SaveableStateProvider(current) {
            when (current) {
                // 主壳子包壁纸层
            Page.Tabs -> Box(Modifier.fillMaxSize()) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.github.tvbox.osc.mobile.ui.adaptive.LocalNavRailInset provides railInsetAnimated,
                    LocalNavRailEndInset provides railEndInsetAnimated,
                    LocalBottomNavigationInset provides bottomInset,
                    LocalSetAppNavigationHidden provides setAppNavigationHidden,
                ) {
                Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .nestedScroll(navScrollConnection)
                        .then(if (hazeSourceState != null) Modifier.hazeSource(hazeSourceState) else Modifier),
                ) {
                    Box(Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                AppMotion.scene(
                                    sceneMotion[MotionScene.BOTTOM_NAV],
                                    forward = navDisplayKeys.indexOf(targetState.key) >=
                                        navDisplayKeys.indexOf(initialState.key),
                                    systemOffsetPx = detailSystemOffsetPx,
                                    tab = true,
                                )
                            },
                            label = "tab",
                        ) { current ->
                        TransitionBackdrop(tabBackdrop) {
                        tabStateHolder.SaveableStateProvider(current.key) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalNavigationKey provides current.key) {
                        when (current) {
                            Tab.Home -> HomeScreen(
                                state = homeState,
                                onRetry = { activity?.let { homeVm.load(it, force = true) } },
                                onGoSettings = { tab = Tab.Settings },
                                onOpenApi = { showApiPicker = true },
                                onRefreshApi = {
                                    AppToast.show(context, "正在刷新接口...")
                                    activity?.let { homeVm.load(it, force = true) }
                                },
                                onOpenFolder = { homeVm.openFolder(it) },
                                onOpenDetail = { tapped ->
                                    if (configurationReady) {
                                        openVodItem(tapped) { item -> homeVm.openFolder(item) }
                                    } else {
                                        // 冷启动显示的是上次的首页快照：接口就绪后立刻打开
                                        AppToast.show(context, "正在连接接口，马上打开")
                                        scope.launch {
                                            snapshotFlow { configurationReady }.first { it }
                                            openVodItem(tapped) { item -> homeVm.openFolder(item) }
                                        }
                                    }
                                },
                                onItemLongPress = openQuickSearch,
                                onFolderBack = homeVm::closeFolder,
                                onSelectCategory = homeVm::selectCategory,
                                onSelectFilter = homeVm::selectFilter,
                                onToggleFilters = homeVm::toggleFilters,
                                onSelectStyle = homeVm::setDisplayStyle,
                                onLoadMore = homeVm::loadMore,
                                onRefresh = homeVm::refresh,
                                onSwitchSite = { key -> homeVm.switchSiteByKey(key) },
                                onReorderSites = { keys ->
                                    withStoragePermission(
                                        message = "保存站源排序要重写共享存储 Shiguang/sources 目录里的 sources.json，需要先开启「所有文件访问」权限。开启后会自动保存这次排序。",
                                        deniedMessage = "未开启所有文件访问权限，排序未保存",
                                    ) { homeVm.reorderCustomSites(keys) }
                                },
                                onPinSite = { key ->
                                    withStoragePermission(
                                        message = "置顶站源要重写共享存储 Shiguang/sources 目录里的 sources.json，需要先开启「所有文件访问」权限。开启后会自动继续置顶。",
                                        deniedMessage = "未开启所有文件访问权限，未置顶站源",
                                    ) { homeVm.pinCustomSite(key) }
                                },
                                onDeleteSite = { key, onEmptied ->
                                    withStoragePermission(
                                        message = "删除站源要改共享存储 Shiguang/sources 目录里的站源文件，需要先开启「所有文件访问」权限。开启后会自动继续删除。",
                                        deniedMessage = "未开启所有文件访问权限，未删除站源",
                                    ) {
                                        activity?.let { act ->
                                            homeVm.deleteCustomSite(act, key) {
                                                apiVm.refresh()
                                                onEmptied()
                                            }
                                        }
                                    }
                                },
                                onSearch = {
                                    // 每次进入搜索页时，清掉上一次的关键词，回到历史视图
                                    searchVm.clearInput()
                                    navForward = true
                                    page = Page.Search
                                },
                                onHistory = {
                                    navForward = navForwardTo("history")
                                    page = Page.History
                                },
                                onFavorite = {
                                    navForward = navForwardTo("favorites")
                                    page = Page.Favorite
                                },
                                onCustomSource = {
                                    apiVm.refresh()
                                    customSourcesOrigin = Page.Tabs
                                    navForward = true
                                    page = Page.CustomSources
                                },
                                onSubPageChanged = { homeSubPage = it },
                            )

                            Tab.Settings -> SettingsScreen(
                                onLocalBackup = { navForward = true; page = Page.LocalBackup },
                                onCacheCleared = {
                                    // 爬虫包清掉后按新接口重新拉一遍，不然首页还是旧数据
                                    activity?.let { homeVm.load(it, force = true) }
                                },
                                onEditApi = {
                                    apiVm.refresh()
                                    navForward = true
                                    page = Page.ApiList
                                },
                                onAbout = { showAbout = true },
                                onWallpaperSetting = {
                                    navForward = true
                                    page = Page.WallpaperSetting
                                },
                                onLibrarySetting = {
                                    librarySettingOrigin = Page.Tabs
                                    navForward = true
                                    page = Page.LibrarySetting
                                },
                                onThemeSetting = {
                                    navForward = true
                                    page = Page.ThemeSetting
                                },
                                onNavigationSetting = {
                                    navForward = true
                                    page = Page.NavigationSetting
                                },
                                onDanmakuStyleSetting = {
                                    // 搜索直达弹幕，返回逐级回播放设置再回设置主页
                                    playbackSubOrigin = Page.PlaybackSetting
                                    navForward = true
                                    page = Page.DanmakuSetting
                                },
                                onSubtitleSetting = {
                                    playbackSubOrigin = Page.PlaybackSetting
                                    navForward = true
                                    page = Page.SubtitleSetting
                                },
                                onPlaybackSetting = {
                                    navForward = true
                                    page = Page.PlaybackSetting
                                },
                                onCacheManage = {
                                    navForward = true
                                    page = Page.CacheManage
                                },
                                onLogSettings = {
                                    navForward = true
                                    page = Page.LogSettings
                                },
                                onHomeTopSetting = {
                                    navForward = true
                                    page = Page.HomeTopSetting
                                },
                                onStartupSetting = {
                                    navForward = true
                                    page = Page.StartupSetting
                                },
                            )

                        }
                        }
                        }
                        }
                        }
                    }
                    // 设置页与首页一致：内容延伸到屏底，靠列表自身底部留白让出导航栏，
                    // 玻璃胶囊后面才不会出现硬切线
                }

                }
                } // LocalNavRailInset
            }

            Page.Detail -> Box(Modifier.fillMaxSize()) {
                val detailState by detailVm.state.collectAsStateWithLifecycle()
                DetailScreen(
                    state = detailState,
                    playbackState = detailVm.state,
                    showKey = detailItem?.let { "${it.sourceKey}#${it.id}" }.orEmpty(),
                    onBack = {
                        navForward = false
                        detailVm.close()
                        vodLinkUnderDetail = false
                        page = detailOrigin
                        detailOrigin = Page.Tabs
                    },
                    onRetry = detailVm::retry,
                    onSelectSource = detailVm::selectSource,
                    onSelectQuality = detailVm::selectQuality,
                    onSelectEpisode = detailVm::selectEpisode,
                    onPlay = detailVm::play,
                    onRefreshLive = detailVm::refreshLivePlayback,
                    onPrimeEpisode = { index -> detailVm.play(index, autoplay = false) },
                    onToggleReversed = detailVm::toggleReversed,
                    onToggleEpisodeLayout = detailVm::toggleEpisodeLayout,
                    onToggleSummary = detailVm::toggleSummary,
                    isFavorite = detailState.isFavorite,
                    onToggleFavorite = detailVm::toggleFavorite,
                    onRefreshDetail = detailVm::refreshDetail,
                    onRefreshPlay = detailVm::refreshPlayAddress,
                    onOpenVodLink = ::openVodLink,
                )
            }

            Page.ApiList -> Box(Modifier.fillMaxSize()) {
                ApiConfigScreen(
                    onOpenCustomSources = {
                        customSourcesOrigin = Page.ApiList
                        navForward = true
                        page = Page.CustomSources
                    },
                    onBack = {
                        navForward = false
                        page = Page.Tabs
                    },
                    onApplied = {
                        activity?.let { homeVm.load(it) }
                    },
                )
            }

            Page.CustomSources -> Box(Modifier.fillMaxSize()) {
                ApiConfigScreen(
                    customSourcesOnly = true,
                    onBack = {
                        navForward = false
                        page = customSourcesOrigin
                    },
                    onApplied = {
                        activity?.let { homeVm.load(it) }
                    },
                )
            }

            // 主题页与其它二级页一致透根层壁纸；预览卡内部自带原主题配色
            Page.ThemeSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.ThemeSettingScreen(
                    onBack = {
                        navForward = false
                        page = Page.Tabs
                    },
                    navigationItems = navigationItems,
                )
            }

            Page.NavigationSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.NavigationSettingScreen(
                    items = navigationItems,
                    onBack = { navForward = false; page = Page.Tabs },
                )
            }

            Page.HomeTopSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.ThemeSettingScreen(
                    onBack = { navForward = false; page = Page.Tabs },
                    startAtHomeTop = true,
                    navigationItems = navigationItems,
                )
            }

            // 启动页面归主题页内：搜索直达其二级页，返回先回主题枢纽再回设置主页
            Page.StartupSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.ThemeSettingScreen(
                    onBack = { navForward = false; page = Page.Tabs },
                    startAtStartup = true,
                    navigationItems = navigationItems,
                )
            }

            Page.LibrarySetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.LibrarySettingScreen(onBack = {
                    navForward = false
                    page = librarySettingOrigin
                })
            }

            Page.LocalBackup -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.LocalBackupScreen(
                    onBack = { navForward = false; page = Page.Tabs },
                    onLocalBackup = backupActions.backup,
                    onLocalRestore = backupActions.restore,
                )
            }

            Page.PlaybackSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.PlaybackSettingScreen(
                    onBack = {
                        navForward = false
                        page = Page.Tabs
                    },
                    onOpenChromeButtons = {
                        navForward = true
                        page = Page.ChromeButtonSetting
                    },
                    onOpenDetailChromeButtons = {
                        navForward = true
                        page = Page.DetailChromeButtonSetting
                    },
                    onOpenPlaybackParams = {
                        navForward = true
                        page = Page.PlaybackParamsSetting
                    },
                    onOpenSubtitle = {
                        playbackSubOrigin = Page.PlaybackSetting
                        navForward = true
                        page = Page.SubtitleSetting
                    },
                    onOpenDanmaku = {
                        playbackSubOrigin = Page.PlaybackSetting
                        navForward = true
                        page = Page.DanmakuSetting
                    },
                )
            }

            Page.ChromeButtonSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.ChromeButtonSettingScreen(onBack = {
                    navForward = false
                    page = Page.PlaybackSetting
                })
            }

            Page.DetailChromeButtonSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.DetailChromeButtonSettingScreen(onBack = {
                    navForward = false
                    page = Page.PlaybackSetting
                })
            }

            Page.PlaybackParamsSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.PlaybackParamsSettingScreen(onBack = {
                    navForward = false
                    page = Page.PlaybackSetting
                })
            }

            Page.EpisodeRuleSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.EpisodeRuleSettingScreen(onBack = {
                    navForward = false
                    page = Page.DanmakuSetting
                })
            }

            Page.CacheManage -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.CacheManageScreen(
                    onBack = {
                        navForward = false
                        page = Page.Tabs
                    },
                    // 爬虫包清掉后按接口重新拉一遍，不然首页还是旧的 spider
                    onSpiderCleared = { activity?.let { homeVm.load(it, force = true) } },
                )
            }

            Page.LogSettings -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.LogSettingScreen(onBack = {
                    navForward = false
                    page = Page.Tabs
                })
            }

            Page.DanmakuSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.DanmakuStyleSettingScreen(
                    onBack = {
                        navForward = false
                        page = playbackSubOrigin
                    },
                    onOpenEpisodeRules = {
                        navForward = true
                        page = Page.EpisodeRuleSetting
                    },
                )
            }

            Page.SubtitleSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.SubtitleSettingScreen(onBack = {
                    navForward = false
                    page = playbackSubOrigin
                })
            }

            // 壁纸设置/壁纸库与其它二级页一致透根层壁纸，不再实底覆盖
            Page.WallpaperSetting -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.settings.WallpaperSettingScreen(
                    onBack = {
                        navForward = false
                        page = Page.Tabs
                    },
                    onOpenLibrary = {
                        navForward = true
                        page = Page.WallpaperLibrary
                    },
                )
            }

            Page.WallpaperLibrary -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperLibraryScreen(onBack = {
                    navForward = false
                    page = Page.WallpaperSetting
                })
            }

            Page.Search -> Box(Modifier.fillMaxSize()) {
                com.github.tvbox.osc.mobile.ui.search.SearchScreen(
                    vm = searchVm,
                    onBack = {
                        navForward = false
                        page = Page.Tabs
                    },
                    onOpenItem = openItem,
                )
            }

            Page.SourceFolder -> Box(Modifier.fillMaxSize()) {
                // 状态只在文件夹页分支收集，根部不再为它提前建 VM
                val browseState by browseVm.state.collectAsStateWithLifecycle()
                com.github.tvbox.osc.mobile.ui.search.FolderBrowseScreen(
                    state = browseState,
                    onBack = {
                        if (!browseVm.back()) {
                            navForward = false
                            page = browseOrigin
                        }
                    },
                    onRetry = browseVm::retry,
                    onLoadMore = browseVm::loadMore,
                    onOpenItem = { item ->
                        // 文件夹里的文件夹继续往下钻，别重开一层
                        openVodItem(item) { folderItem -> browseVm.openFolder(folderItem) }
                    },
                    onItemLongPress = openQuickSearch,
                )
            }

            Page.Favorite -> Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(start = railInset, end = railEndInset)
                        .then(if (hazeSourceState != null) Modifier.hazeSource(hazeSourceState) else Modifier),
                ) {
                    com.github.tvbox.osc.mobile.ui.library.FavoriteScreen(
                        vm = libraryVm,
                        onOpenItem = { openLibraryItem(it) },
                        onOpenSetting = {
                            librarySettingOrigin = Page.Favorite
                            navForward = true
                            page = Page.LibrarySetting
                        },
                    )
                }
            }

            Page.History -> androidx.compose.runtime.key(activeApiUrl) {
                Box(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(start = railInset, end = railEndInset)
                            .then(if (hazeSourceState != null) Modifier.hazeSource(hazeSourceState) else Modifier),
                    ) {
                        com.github.tvbox.osc.mobile.ui.library.HistoryScreen(
                            vm = libraryVm,
                            historyApi = activeApiUrl.trim(),
                            onOpenHistory = { openLibraryItem(it.vodItem, it) },
                            onOpenSetting = {
                                librarySettingOrigin = Page.History
                                navForward = true
                                page = Page.LibrarySetting
                            },
                        )
                    }
                }
            }
        }
            }
            }
        }
        } // 根层壁纸

        // 详情页状态栏全黑沉浸：由目标路由在根层驱动，不挂在详情页组合里。
        // AnimatedContent 退出时旧页会保留到转场结束，黑条/图标声明若写在详情页内，
        // 返回主页后要等转场播完才恢复白色；放在这里随 page 变化同一帧切换，无延迟。
        if (page == Page.Detail) {
            com.github.tvbox.osc.mobile.ui.theme.SystemBarIconClaim(
                lightStatusIcons = true,
                lightNavigationIcons = null,
            )
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(WindowInsets.statusBars.asPaddingValues().calculateTopPadding())
                    .background(Color.Black),
            )
        }

        if (customNav && showNav) {
            val visibilityDuration = if (LocalThemeConfig.current.motion == MotionSpeed.OFF) 0
                else navigationConfig.motion.millis ?: AppMotion.Duration
            AnimatedVisibility(
                visible = !navScrolledAway || page != Page.Tabs,
                modifier = Modifier.align(if (shellLandscape) {
                    if (endRail) Alignment.CenterEnd else Alignment.CenterStart
                } else Alignment.BottomCenter),
                enter = androidx.compose.animation.slideInVertically(AppMotion.specWith(visibilityDuration)) { it } +
                    androidx.compose.animation.fadeIn(AppMotion.specWith(visibilityDuration)),
                exit = androidx.compose.animation.slideOutVertically(AppMotion.specWith(visibilityDuration)) { it } +
                    androidx.compose.animation.fadeOut(AppMotion.specWith(visibilityDuration)),
            ) {
            SharedNavigationBar(
                items = navigationItems,
                selectedKey = when (page) {
                    Page.History -> "history"
                    Page.Favorite -> "favorites"
                    else -> tab.key
                },
                config = navigationConfig,
                hazeState = hazeState,
                onSelect = selectNavigation,
                vertical = shellLandscape,
                onEdit = { navForward = true; page = Page.NavigationSetting },
                onQuickAction = { action ->
                    when (action) {
                        NavQuickAction.SEARCH -> { navForward = true; searchVm.clearInput(); page = Page.Search }
                        NavQuickAction.HISTORY -> if (page != Page.History) {
                            navForward = navForwardTo("history"); libraryVm.loadHistory(); page = Page.History
                        }
                        NavQuickAction.FAVORITES -> if (page != Page.Favorite) {
                            navForward = navForwardTo("favorites"); libraryVm.loadFavorites(); page = Page.Favorite
                        }
                    }
                },
                // 贴底：不让出系统导航条，底色铺到屏幕最底下，按钮在栏内自己让开（以前整条栏被抬起来，下面露一道缝）
                dockedInset = if (!shellLandscape && navigationConfig.layout == NavLayout.DOCKED) systemBottom else 0.dp,
                // 贴底外形的宽屏侧栏：从屏幕顶到底贴边一整条，底色铺进状态栏、导航条和挖孔那一侧
                dockedRail = if (shellLandscape && navigationConfig.layout == NavLayout.DOCKED) androidx.compose.foundation.layout.PaddingValues(
                    start = if (!endRail) safeStartInset(ignoreVisibility = true) else 0.dp,
                    end = if (endRail) safeEndInset(ignoreVisibility = true) else 0.dp,
                    top = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding(),
                    bottom = systemBottom,
                ) else androidx.compose.foundation.layout.PaddingValues(0.dp),
                modifier = if (shellLandscape && navigationConfig.layout == NavLayout.DOCKED) Modifier.fillMaxHeight()
                else if (shellLandscape) Modifier
                    .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility)
                    .padding(start = if (!endRail) safeStartInset(ignoreVisibility = true) else 0.dp, end = if (endRail) safeEndInset(ignoreVisibility = true) else 0.dp)
                    .padding(vertical = 8.dp)
                else if (navigationConfig.layout == NavLayout.DOCKED) Modifier
                else if (fixedGestureBar) Modifier.padding(bottom = navigationBottomGap)
                else Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).padding(bottom = navigationBottomGap),
            )
            }
        } else if (!customNav) {
            // 默认导航栏与自定义导航同款滑入滑出+淡入淡出：进详情/键盘弹出时
            // 不再硬切消失（之前只有自定义导航有动画，默认栏瞬现瞬消）
            AnimatedVisibility(
                visible = showNav && shellLandscape,
                modifier = Modifier.align(Alignment.CenterStart),
                enter = slideInHorizontally(AppMotion.spec()) { -it } + fadeIn(AppMotion.spec()),
                exit = slideOutHorizontally(AppMotion.spec()) { -it } + fadeOut(AppMotion.spec()),
            ) {
                SideNavRail(
                    hazeState = hazeState,
                    current = tab,
                    onSelect = { startupNavigationResolved = true; navForward = navForwardTo(it.key); tab = it; page = Page.Tabs },
                    modifier = Modifier,
                )
            }
            AnimatedVisibility(
                visible = showNav && !shellLandscape,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = slideInVertically(AppMotion.spec()) { it } + fadeIn(AppMotion.spec()),
                exit = slideOutVertically(AppMotion.spec()) { it } + fadeOut(AppMotion.spec()),
            ) {
                BottomNavBar(
                    hazeState = hazeState,
                    current = tab,
                    fixedGestureBar = navigationConfig.gestureBarMode == NavGestureBar.FIXED,
                    onSelect = { startupNavigationResolved = true; navForward = navForwardTo(it.key); tab = it; page = Page.Tabs },
                )
            }
        }
        // 悬浮实时日志球：挂在这个根 Box 的最后一个子项，保证盖在任意页面之上；
        // 开关关着时函数内部直接 return，不占用任何测量/绘制开销。
        com.github.tvbox.osc.mobile.ui.settings.FloatingLogOverlayHost(
            onOpenFullLog = {
                navForward = true
                page = Page.LogSettings
            },
        )
    }

    ApiPickerDialog(
        visible = showApiPicker,
        lines = apiLines,
        activeUrl = activeApiUrl,
        onDismiss = { showApiPicker = false },
        onManage = {
            showApiPicker = false
            apiVm.refresh()
            navForward = true
            page = Page.ApiList
        },
        onSwitch = { line ->
            showApiPicker = false
            val switch = {
                activity?.let { act ->
                    apiVm.apply(line, act) {
                        homeVm.load(act)
                        AppToast.show(context, "已切换到\"${line.name}\"")
                    }
                }
            }
            if (LocalScriptSourceStore.needsAllFilesAccess(context, line.url)) {
                withStoragePermission(
                    message = "这个本地接口在共享存储里，需要先开启「所有文件访问」权限才能读取。开启后会自动切换到「${line.name}」。",
                    deniedMessage = "未开启所有文件访问权限，未切换接口",
                ) { switch() }
            } else {
                switch()
            }
        },
    )

    AboutDialog(
        visible = showAbout,
        version = versionName(context),
        onDismiss = { showAbout = false },
    )

    // 简介超链接的分类列表
    val vodLinkOpen = vodLinkCategory != null && !(vodLinkUnderDetail && page == Page.Detail)
    LaunchedEffect(vodLinkOpen, vodLinkCategory, vodLinkUnderDetail, page) {
        when {
            vodLinkOpen -> {
                vodLinkShown = vodLinkCategory
                if (!vodLinkMounted) {
                    vodLinkMounted = true
                    if (vodLinkWasUnderDetail) {
                        // 详情退出回列表：直接落位，不重播滑入
                        vodLinkVisible = true
                    } else {
                        vodLinkVisible = false
                        androidx.compose.runtime.withFrameNanos { }
                        vodLinkVisible = true
                    }
                } else {
                    vodLinkVisible = true
                }
                vodLinkWasUnderDetail = false
            }
            vodLinkCategory == null && vodLinkMounted -> {
                // 关闭：先播滑出再卸载（退出期间保留最后一份参数渲染）
                vodLinkVisible = false
                vodLinkWasUnderDetail = false
                kotlinx.coroutines.delay(AppMotion.Duration.toLong())
                vodLinkMounted = false
                vodLinkShown = null
            }
            vodLinkUnderDetail && page == Page.Detail -> {
                // 点进详情：列表立即让位，详情转场自己盖过来；参数保留，退详情时回到列表
                vodLinkMounted = false
                vodLinkVisible = false
                vodLinkWasUnderDetail = true
            }
        }
    }
    if (vodLinkMounted) {
        vodLinkShown?.let { (sourceKey, _) ->
            // 分类列表层归「二级页」场景：样式/关闭都跟二级页一致，不再自带滑动
            AnimatedVisibility(
                visible = vodLinkVisible,
                enter = AppMotion.scene(
                    AppMotion.sceneStyle(MotionScene.SECONDARY), forward = true,
                    systemOffsetPx = detailSystemOffsetPx,
                ).targetContentEnter,
                exit = AppMotion.scene(
                    AppMotion.sceneStyle(MotionScene.SECONDARY), forward = false,
                    systemOffsetPx = detailSystemOffsetPx,
                ).initialContentExit,
            ) {
                val vodLinkState by vodLinkVm.state.collectAsStateWithLifecycle()
                com.github.tvbox.osc.mobile.ui.detail.VodLinkCategoryScreen(
                    state = vodLinkState,
                    onBack = {
                        if (vodLinkCategory != null) {
                            vodLinkCategory = null
                            vodLinkUnderDetail = false
                        }
                    },
                    onRetry = vodLinkVm::retry,
                    onLoadMore = vodLinkVm::loadMore,
                    onOpenItem = { item ->
                        // 退出动画期间不再响应点选，避免关一半又进详情
                        if (vodLinkCategory != null) {
                            // 列表留着，详情退出时回到这里
                            vodLinkUnderDetail = true
                            openVodItem(item.copy(sourceKey = item.sourceKey.ifEmpty { sourceKey }))
                        }
                    },
                    onItemLongPress = { item ->
                        // 长按快搜：先收起分类列表层，搜索页才露得出来
                        if (vodLinkCategory != null) {
                            vodLinkCategory = null
                            vodLinkUnderDetail = false
                            openQuickSearch(item)
                        }
                    },
                )
            }
        }
    }

    val prompt = rememberRetained(storagePrompt)
    if (prompt != null) {
        DialogGlassOverlay {
            val dialogScheme = MaterialTheme.colorScheme
            AppAlertDialog(
                visible = storagePrompt != null,
                onDismissRequest = {
                    storagePrompt = null
                    prompt.onCancelled()
                },
                containerColor = dialogScheme.surface,
                title = { Text("需要文件访问权限", color = dialogScheme.onSurface) },
                text = { Text(prompt.message, color = dialogScheme.onSurfaceVariant) },
                confirmButton = {
                    TextButton(onClick = {
                        runCatching {
                            storageSettingsLauncher.launch(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ),
                            )
                        }.recoverCatching {
                            storageSettingsLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                        }.onFailure {
                            storagePrompt = null
                            prompt.onCancelled()
                            AppToast.show(context, "无法打开权限设置页，请在系统设置中开启文件访问权限")
                        }
                    }) { Text("去授权") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        storagePrompt = null
                        prompt.onCancelled()
                    }) { Text("取消") }
                },
            )
        }
    }

    com.github.tvbox.osc.mobile.ui.action.ActionDialogHost()
}

/** 一次「需要所有文件访问权限」的引导：说明为什么、去授权、回来自动继续原操作。 */
private data class StoragePermissionPrompt(
    val message: String,
    val deniedMessage: String,
    val onGranted: () -> Unit,
    val onCancelled: () -> Unit = {},
)

/** 底部导航：悬浮胶囊，图标 + 文字，选中主色 */
@Composable
private fun BottomNavBar(
    hazeState: HazeState,
    current: Tab,
    fixedGestureBar: Boolean,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val themeConfig = com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig.current
    val shape = com.github.tvbox.osc.mobile.ui.theme.themedShape(AppRadius.Lg)
    // 壁纸模式下玻璃胶囊配色随文字模式反切
    val wallpaperState by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state
        .collectAsStateWithLifecycle()
    val wallpaperActive = wallpaperState.isActive
    // 底部导航透明度倍率（界面透明度设置，默认 1 = 原数值）
    val navScale by com.github.tvbox.osc.mobile.data.UiAlphaPrefs.navScale
        .collectAsStateWithLifecycle()
    val barTint = if (wallpaperActive) {
        if (wallpaperState.useLightText) Color.White.copy(alpha = (0.15f * navScale).coerceIn(0f, 1f))
        else Color.Black.copy(alpha = (0.21f * navScale).coerceIn(0f, 1f))
    } else {
        scheme.surface.copy(alpha = (0.70f * navScale).coerceIn(0f, 1f))
    }
    val inactiveTint = if (wallpaperActive) {
        if (wallpaperState.useLightText) Color.Black.copy(alpha = 0.87f)
        else Color.White.copy(alpha = 0.7f)
    } else {
        scheme.onSurfaceVariant.copy(alpha = 0.6f)
    }

    GlassSurface(
        hazeState = hazeState,
        shape = shape,
        radius = 25.dp,
        tint = barTint,
        modifier = modifier
            .fillMaxWidth()
            // 固定悬空：不吃小白条高度，恒距屏幕底 14dp；让开：小白条高度 + 8dp
            .then(if (fixedGestureBar) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility))
            .padding(start = 32.dp, end = 32.dp, bottom = if (fixedGestureBar) NAV_FIXED_BOTTOM_GAP_DP.dp else 8.dp)
            .height(52.dp)
            .shadow(
                elevation = 16.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.12f),
                spotColor = Color.Black.copy(alpha = 0.2f),
            ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .border(AppStroke, scheme.outlineVariant, shape),
        ) {
            val navEntries = visibleTabs()
            // 选中胶囊指示器滑动（开关在动效与反馈；关=回到只有图标变色的原样）。
            // 自定义导航有自己的指示器设置，这里只管经典底栏，不双控。
            if (themeConfig.navIndicatorSlide && navEntries.isNotEmpty()) {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    val itemWidth = maxWidth / navEntries.size
                    val selectedIndex = navEntries.indexOf(current).coerceAtLeast(0)
                    val capsuleX by androidx.compose.animation.core.animateDpAsState(
                        itemWidth * selectedIndex + 8.dp,
                        AppMotion.spec(),
                        label = "navCapsuleX",
                    )
                    Box(
                        Modifier
                            .offset(x = capsuleX)
                            .align(Alignment.CenterStart)
                            .width((itemWidth - 16.dp).coerceAtLeast(0.dp))
                            .height(40.dp)
                            .clip(RoundedCornerShape(AppRadius.Pill))
                            .background(scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)),
                    )
                }
            }
            Row(
                Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                navEntries.forEach { entry ->
                    val selected = entry == current
                    val tint = if (selected) scheme.primary else inactiveTint
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) { onSelect(entry) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) entry.activeIcon else entry.icon,
                            contentDescription = entry.label,
                            tint = tint,
                            modifier = Modifier.size(AppIcon.Md),
                        )
                        if (themeConfig.navLabels) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = entry.label,
                                fontSize = AppType.Caption,
                                lineHeight = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = tint,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Color.isLightTone(): Boolean = (red + green + blue) / 3f >= 0.5f

/** 横屏侧边导航宽度（不含左侧安全区） */
private val NavRailWidth = 76.dp

/** 底栏/侧栏共用的可见 Tab */
private fun visibleTabs(): List<Tab> = Tab.all

/**
 * 横屏导航：左侧竖向磨砂玻璃胶囊，项目和底栏一致。手机横放高度很矮，
 * 胶囊高度随内容、放不下时可滚动；配色规则沿用底栏。
 */
@Composable
private fun SideNavRail(
    hazeState: HazeState,
    current: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val themeConfig = com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig.current
    val wallpaper by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state.collectAsStateWithLifecycle()
    val entries = visibleTabs()
    val shape = com.github.tvbox.osc.mobile.ui.theme.themedShape(AppRadius.Lg)
    val showLabels = themeConfig.navLabels

    // 选中色/未选中色沿用底栏的壁纸反切规则；选中底色深浅随玻璃明暗
    val glassLight = if (wallpaper.isActive) wallpaper.useLightText else scheme.background.isLightTone()
    val accent = scheme.primary
    val idle = when {
        wallpaper.isActive -> if (wallpaper.useLightText) Color.Black.copy(alpha = 0.87f) else Color.White.copy(alpha = 0.7f)
        else -> scheme.onSurfaceVariant.copy(alpha = 0.6f)
    }
    val railModifier = modifier
        .windowInsetsPadding(
            WindowInsets.displayCutout.union(WindowInsets.navigationBarsIgnoringVisibility).only(WindowInsetsSides.Start),
        )
        .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility)
        .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
        .width(NavRailWidth - 18.dp)
        .shadow(16.dp, shape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.2f))

    val items: @Composable () -> Unit = {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(vertical = 4.dp, horizontal = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            entries.forEach { entry ->
                val selected = entry == current
                val tint = if (selected) accent else idle
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.Md))
                        .background(if (selected) accent.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha) else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(entry) }
                        .padding(vertical = if (showLabels) 8.dp else 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = if (selected) entry.activeIcon else entry.icon,
                        contentDescription = entry.label,
                        tint = tint,
                        modifier = Modifier.size(AppIcon.Md),
                    )
                    if (showLabels) {
                        Text(
                            text = entry.label,
                            fontSize = AppType.Caption,
                            lineHeight = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = tint,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                }
            }
        }
    }

    val navScale by com.github.tvbox.osc.mobile.data.UiAlphaPrefs.navScale
        .collectAsStateWithLifecycle()
    val barTint = if (wallpaper.isActive) {
        if (wallpaper.useLightText) {
            Color.White.copy(alpha = (0.15f * navScale).coerceIn(0f, 1f))
        } else {
            Color.Black.copy(alpha = (0.21f * navScale).coerceIn(0f, 1f))
        }
    } else {
        scheme.surface.copy(alpha = (0.70f * navScale).coerceIn(0f, 1f))
    }
    GlassSurface(
        hazeState = hazeState,
        shape = shape,
        radius = 25.dp,
        tint = barTint,
        modifier = railModifier,
    ) {
        Box(Modifier.border(AppStroke, scheme.outlineVariant, shape)) { items() }
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private fun versionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0)).versionName.orEmpty()
}.getOrDefault("")
