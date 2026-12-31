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
internal class Tab private constructor(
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

/** 设置子页面：进出走「设置页」场景动画（接口配置也从设置进） */
internal val settingsPages = setOf(
    RootPage.ApiList, RootPage.CustomSources, RootPage.ThemeSetting, RootPage.NavigationSetting,
    RootPage.DanmakuSetting, RootPage.SubtitleSetting, RootPage.PlaybackSetting, RootPage.EpisodeRuleSetting,
    RootPage.ChromeButtonSetting, RootPage.DetailChromeButtonSetting, RootPage.PlaybackParamsSetting, RootPage.WallpaperSetting, RootPage.LibrarySetting,
    RootPage.WallpaperLibrary, RootPage.CacheManage, RootPage.LogSettings, RootPage.HomeTopSetting, RootPage.StartupSetting,
    RootPage.LocalBackup,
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
internal class LazyVm<T : androidx.lifecycle.ViewModel>(
    owner: androidx.lifecycle.ViewModelStoreOwner,
    private val clazz: Class<T>,
) : kotlin.properties.ReadOnlyProperty<Any?, T> {
    private val delegate = lazy { androidx.lifecycle.ViewModelProvider(owner)[clazz] }
    val created: Boolean get() = delegate.isInitialized()
    override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>): T = delegate.value
}

/** 一次「需要所有文件访问权限」的引导：说明为什么、去授权、回来自动继续原操作。 */
internal data class StoragePermissionPrompt(
    val message: String,
    val deniedMessage: String,
    val onGranted: () -> Unit,
    val onCancelled: () -> Unit = {},
)

internal fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

internal fun versionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0)).versionName.orEmpty()
}.getOrDefault("")

/**
 * 底栏实际显示顺序的 key 列：按用户在底栏设置里排的 [order]，
 * 没排过的按入口原顺序排在后面，与 SharedNavigationBar 的排序一致。
 * 纯逻辑抽取（第 4 批），判定与原 MobileRoot 内联写法逐项一致。
 */
internal fun navDisplayKeysOf(itemKeys: List<String>, order: List<String>): List<String> {
    val positions = order.withIndex().associate { it.value to it.index }
    return itemKeys.distinct()
        .sortedBy { positions[it] ?: (order.size + itemKeys.indexOf(it)) }
}

/** 去底栏某个目的地该向哪边滑：true = 目标在右边、向左滑入；任一不在列里按前进。 */
internal fun navForwardBetween(displayKeys: List<String>, currentKey: String, targetKey: String): Boolean {
    val from = displayKeys.indexOf(currentKey)
    val to = displayKeys.indexOf(targetKey)
    return if (from >= 0 && to >= 0) to >= from else true
}

/**
 * 「需要所有文件访问权限」引导弹窗（第 4 批从 MobileRoot 抽出，几何/文案不变）：
 * 待办操作仍存在 [StoragePermissionPrompt] 回调里，去授权的启动逻辑由调用方传入。
 */
@Composable
internal fun StoragePermissionDialog(
    prompt: StoragePermissionPrompt,
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    DialogGlassOverlay {
        val dialogScheme = MaterialTheme.colorScheme
        AppAlertDialog(
            visible = visible,
            onDismissRequest = onDismiss,
            containerColor = dialogScheme.surface,
            title = { Text("需要文件访问权限", color = dialogScheme.onSurface) },
            text = { Text(prompt.message, color = dialogScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = onConfirm) { Text("去授权") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("取消") }
            },
        )
    }
}
