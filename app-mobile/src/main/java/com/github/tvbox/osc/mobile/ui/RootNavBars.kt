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

/** 底部导航：悬浮胶囊，图标 + 文字，选中主色 */
@Composable
internal fun BottomNavBar(
    hazeState: HazeState,
    current: Tab,
    fixedGestureBar: Boolean,
    onSelect: (Tab) -> Unit,
    modifier: Modifier = Modifier,
) {
    ClassicBottomNavBar(
        hazeState = hazeState,
        items = visibleTabs().map { NavigationItem(it.key, it.label, it.icon, it.activeIcon) },
        selectedKey = current.key,
        fixedGestureBar = fixedGestureBar,
        onSelect = { key -> visibleTabs().firstOrNull { it.key == key }?.let(onSelect) },
        modifier = modifier,
    )
}

/**
 * 经典底栏本体：高 52dp、左右各留 32dp、底距固定悬空 14dp / 让开小白条
 * 8dp，玻璃材质与选中胶囊同真实界面。导航设置预览在自定义关闭时直接
 * 用这一份，不再拿一套近似的自定义参数冒充经典栏。
 * [applyGestureInset] 预览画布没有系统小白条，关掉后底距只剩 8/14dp，
 * 与真机上小白条之外的可见几何一致。
 */
@Composable
internal fun ClassicBottomNavBar(
    hazeState: HazeState,
    items: List<NavigationItem>,
    selectedKey: String,
    fixedGestureBar: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    applyGestureInset: Boolean = true,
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
            .then(if (fixedGestureBar || !applyGestureInset) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility))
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
            val navEntries = items.filter { it.available }
            // 选中胶囊指示器滑动（开关在动效与反馈；关=回到只有图标变色的原样）。
            // 自定义导航有自己的指示器设置，这里只管经典底栏，不双控。
            if (themeConfig.navIndicatorSlide && navEntries.isNotEmpty()) {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    val itemWidth = maxWidth / navEntries.size
                    val selectedIndex = navEntries.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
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
                    val selected = entry.key == selectedKey
                    val tint = if (selected) scheme.primary else inactiveTint
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) { onSelect(entry.key) },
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
internal val NavRailWidth = 76.dp

/** 底栏/侧栏共用的可见 Tab */
private fun visibleTabs(): List<Tab> = Tab.all

/**
 * 横屏导航：左侧竖向磨砂玻璃胶囊，项目和底栏一致。手机横放高度很矮，
 * 胶囊高度随内容、放不下时可滚动；配色规则沿用底栏。
 */
@Composable
internal fun SideNavRail(
    hazeState: HazeState,
    current: Tab,
    onSelect: (Tab) -> Unit,
    modifier: Modifier,
) {
    ClassicSideNavRail(
        hazeState = hazeState,
        items = visibleTabs().map { NavigationItem(it.key, it.label, it.icon, it.activeIcon) },
        selectedKey = current.key,
        onSelect = { key -> visibleTabs().firstOrNull { it.key == key }?.let(onSelect) },
        modifier = modifier,
    )
}

/** 经典侧栏本体（宽 58dp + 左 8dp），导航设置预览侧栏模式同用这一份 */
@Composable
internal fun ClassicSideNavRail(
    hazeState: HazeState,
    items: List<NavigationItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    applyWindowInsets: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val themeConfig = com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig.current
    val wallpaper by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state.collectAsStateWithLifecycle()
    val entries = items.filter { it.available }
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
        .then(
            if (applyWindowInsets) {
                Modifier
                    .windowInsetsPadding(
                        WindowInsets.displayCutout.union(WindowInsets.navigationBarsIgnoringVisibility).only(WindowInsetsSides.Start),
                    )
                    .windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility)
            } else Modifier,
        )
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
                val selected = entry.key == selectedKey
                val tint = if (selected) accent else idle
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.Md))
                        .background(if (selected) accent.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha) else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(entry.key) }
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
