package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import com.github.tvbox.osc.mobile.ui.adaptive.readableWidth
import com.github.tvbox.osc.mobile.ui.adaptive.tabContentPadding

import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.mobile.ui.wallpaper.hasValidWallpaper
import java.io.File
import kotlinx.coroutines.launch

/** 设置页：一级只留常用入口（内容与播放 / 外观与布局 / 数据与维护 / 其他），次级项收进枢纽页，搜索仍可直达每一项 */
@Composable
fun SettingsScreen(
    onEditApi: () -> Unit,
    onAbout: () -> Unit,
    onWallpaperSetting: () -> Unit = {},
    onThemeSetting: () -> Unit = {},
    onNavigationSetting: () -> Unit = {},
    onLibrarySetting: () -> Unit = {},
    onDanmakuStyleSetting: () -> Unit = {},
    onSubtitleSetting: () -> Unit = {},
    onPlaybackSetting: () -> Unit = {},
    onCacheCleared: () -> Unit = {},
    onCacheManage: () -> Unit = {},
    onLogSettings: () -> Unit = {},
    onLocalBackup: () -> Unit = {},
    onHomeTopSetting: () -> Unit = {},
    onStartupSetting: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeConfig by ThemeState.config.collectAsStateWithLifecycle()
    // 从弹幕页返回时设置页重新组合，读一次当前快照版本刷新副标题
    val danmakuStyleVersion = com.github.tvbox.osc.player.danmu.DanmuStyle.current().version
    val wallpaperState by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state
        .collectAsStateWithLifecycle()
    var cacheSize by remember { mutableStateOf<String?>(null) }
    var showDisclaimer by remember { mutableStateOf(false) }
    var showResetAll by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var searchExpanded by remember { mutableStateOf(false) }
    // 合并项在一级页内展开，不再进只有两三行的枢纽二级页；展开状态可保存，
    // 从子页返回一级时仍展开，返回逐级、不跳层
    var expandedHub by rememberSaveable { mutableStateOf<String?>(null) }
    fun toggleHub(name: String) { expandedHub = if (expandedHub == name) null else name }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        // 和「存储与缓存」页同一份统计（同样的目录归类、同样的单位换算），两边数字对得上
        cacheSize = runCatching {
            formatBytes(com.github.tvbox.osc.mobile.cache.CacheCenter.scan(context).total)
        }.getOrNull()
    }

    val layout = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout()
    // 宽屏（横屏/平板/折叠屏展开）分组排成左右两栏，竖屏保持单列
    val twoColumns = layout.widthDp >= 720
    val settingsScroll = rememberScrollState()
    com.github.tvbox.osc.mobile.ui.adaptive.NavigationScrollToTop(settingsScroll)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .tabContentPadding()
            .verticalScroll(settingsScroll)
            .padding(
                start = 16.dp,
                top = 8.dp,
                end = 16.dp,
                bottom = com.github.tvbox.osc.mobile.ui.adaptive.bottomNavClearance(
                    132.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                ),
            )
            .then(if (twoColumns) Modifier else Modifier.readableWidth()),
    ) {
        // 一级页标题与历史/收藏取齐：24sp ExtraBold，状态栏下 12dp（列 top 8 + 此处 4）、左缘 16dp
        // 搜索默认只占右上角一个圆形图标，点开才展开搜索框，不常驻占版面
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "设置",
                fontSize = AppType.Display,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (searchExpanded) settingsAccent().copy(alpha = 0.14f) else scheme.surfaceContainer)
                    .border(
                        com.github.tvbox.osc.mobile.ui.theme.AppStroke,
                        if (searchExpanded) settingsAccent().copy(alpha = 0.45f) else settingsBorder(),
                        CircleShape,
                    )
                    .clickable {
                        searchExpanded = !searchExpanded
                        if (!searchExpanded) searchQuery = ""
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (searchExpanded) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = if (searchExpanded) "收起搜索" else "搜索设置",
                    tint = if (searchExpanded) settingsAccent() else scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // 设置内搜索展开态：与设置卡同底色的圆角填充框，无生硬描边；展开自动聚焦，右侧一键清空
        AnimatedVisibility(
            visible = searchExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            LaunchedEffect(searchExpanded) {
                if (searchExpanded) runCatching { searchFocus.requestFocus() }
            }
            TextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .focusRequester(searchFocus)
                    .border(
                        com.github.tvbox.osc.mobile.ui.theme.AppStroke,
                        settingsBorder(),
                        RoundedCornerShape(com.github.tvbox.osc.mobile.ui.theme.AppRadius.Lg),
                    ),
                singleLine = true,
                shape = RoundedCornerShape(com.github.tvbox.osc.mobile.ui.theme.AppRadius.Lg),
                placeholder = {
                    Text("搜索设置，如字幕、壁纸、启动", color = scheme.onSurfaceVariant)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = settingsAccent())
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        Box(
                            Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(scheme.onSurface.copy(alpha = 0.08f))
                                .clickable { searchQuery = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "清空",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                } else {
                    null
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = scheme.surfaceContainer,
                    unfocusedContainerColor = scheme.surfaceContainer,
                    focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    disabledIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    cursorColor = settingsAccent(),
                    focusedTextColor = scheme.onSurface,
                    unfocusedTextColor = scheme.onSurface,
                ),
            )
        }
        if (searchExpanded && searchQuery.isNotBlank()) {
            val q = searchQuery.trim()
            val entries = listOf(
                Triple("接口配置", "接口 站源 自定义站源", onEditApi),
                Triple("播放设置", "播放 内核 缓冲 手势 画中画 倍速", onPlaybackSetting),
                Triple("字幕", "字幕 在线字幕 描边 字号", onSubtitleSetting),
                Triple("弹幕", "弹幕 弹幕样式 弹幕服务 logvar 集号", onDanmakuStyleSetting),
                Triple("主题", "主题 配色 深色 字号 间距 动效 透明度", onThemeSetting),
                Triple("壁纸", "壁纸 背景", onWallpaperSetting),
                Triple("底部导航栏", "导航 底栏 胶囊", onNavigationSetting),
                Triple("首页快捷入口", "首页 快捷入口 搜索按钮 历史 收藏按钮", onHomeTopSetting),
                Triple("启动页面", "启动 打开应用 首页 上次页面", onStartupSetting),
                Triple("历史与收藏", "历史 收藏 海报比例", onLibrarySetting),
                Triple("本地备份", "备份 恢复 导出 导入", onLocalBackup),
                Triple("存储与缓存", "存储 缓存 首页秒开 快照 清理", onCacheManage),
                Triple("日志与诊断", "日志 诊断 崩溃 排查", onLogSettings),
                Triple("主题与壁纸", "外观 主题 壁纸", { expandedHub = "appearance"; searchExpanded = false; searchQuery = ""; Unit }),
                Triple("导航与入口", "导航 入口 启动 快捷", { expandedHub = "navigation"; searchExpanded = false; searchQuery = ""; Unit }),
                Triple("备份与存储", "备份 存储 缓存", { expandedHub = "data"; searchExpanded = false; searchQuery = ""; Unit }),
                Triple("免责声明", "免责 使用须知", { showDisclaimer = true; Unit }),
            ).filter { q in it.first || q in it.second }
            SettingsGroup("搜索结果") {
                if (entries.isEmpty()) {
                    SettingsRow(icon = Icons.Rounded.Search, iconColor = SettingsTint.Blue, title = "没有找到「$q」", value = "换个词试试", onClick = {}, divider = false)
                } else {
                    entries.forEachIndexed { index, entry ->
                        SettingsRow(icon = Icons.Rounded.Search, iconColor = SettingsTint.Blue, title = entry.first, value = "点开直达", onClick = entry.third, divider = index != entries.lastIndex)
                    }
                }
            }
        }

        val contentGroups: @Composable () -> Unit = {
            SettingsGroup("内容与播放") {
                SettingsRow(icon = Icons.Rounded.Link, iconColor = SettingsTint.Blue, title = "接口配置", value = "接口 · 自定义站源", onClick = onEditApi)
                SettingsRow(icon = Icons.Rounded.SmartDisplay, iconColor = SettingsTint.Green, title = "播放设置", value = playbackSubtitle(), onClick = onPlaybackSetting)
                SettingsRow(icon = Icons.Rounded.Subtitles, iconColor = SettingsTint.Pink, title = "字幕",
                    value = subtitleSubtitle(),
                    onClick = onSubtitleSetting,
                )
                SettingsRow(icon = Icons.Rounded.TextFields, iconColor = SettingsTint.Teal, title = "弹幕",
                    value = remember(danmakuStyleVersion) { com.github.tvbox.osc.mobile.ui.danmaku.danmakuStyleSubtitle() },
                    onClick = onDanmakuStyleSetting,
                    divider = false,
                )
            }
        }
        val otherGroups: @Composable () -> Unit = {
            SettingsGroup("外观与布局") {
                SettingsRow(icon = Icons.Rounded.Palette, iconColor = SettingsTint.Purple, title = "主题与壁纸",
                    value = themeSubtitle(themeConfig) + " · 壁纸" + wallpaperSubtitle(wallpaperState),
                    onClick = { toggleHub("appearance") },
                    trailing = { HubExpandIcon(expandedHub == "appearance") })
                if (expandedHub == "appearance") {
                    SettingsRow(icon = Icons.Rounded.Palette, iconColor = SettingsTint.Purple, title = "主题",
                        value = themeSubtitle(themeConfig), onClick = onThemeSetting,
                        modifier = Modifier.padding(start = 28.dp))
                    SettingsRow(icon = Icons.Rounded.Wallpaper, iconColor = SettingsTint.Indigo, title = "壁纸",
                        value = wallpaperSubtitle(wallpaperState), onClick = onWallpaperSetting,
                        modifier = Modifier.padding(start = 28.dp))
                }
                SettingsRow(icon = Icons.Rounded.ViewWeek, iconColor = SettingsTint.Teal, title = "导航与入口",
                    value = "底栏 · 快捷入口 · 启动页面", onClick = { toggleHub("navigation") },
                    trailing = { HubExpandIcon(expandedHub == "navigation") })
                if (expandedHub == "navigation") {
                    SettingsRow(icon = Icons.Rounded.ViewWeek, iconColor = SettingsTint.Teal, title = "底部导航栏",
                        value = if (themeConfig.navigation.enabled) {
                            "${themeConfig.navigation.layout.label} · ${themeConfig.navigation.material.label}"
                        } else {
                            "跟随主题"
                        },
                        onClick = onNavigationSetting,
                        modifier = Modifier.padding(start = 28.dp))
                    SettingsRow(icon = Icons.Rounded.Home, iconColor = SettingsTint.Cyan, title = "首页快捷入口",
                        value = com.github.tvbox.osc.mobile.data.HomeTopBarPrefs.summary(), onClick = onHomeTopSetting,
                        modifier = Modifier.padding(start = 28.dp))
                    SettingsRow(icon = Icons.Rounded.PlayArrow, iconColor = SettingsTint.Orange, title = "启动页面",
                        value = when (themeConfig.navigation.startupKey) {
                            "" -> "跟随原设置"
                            "last" -> "上次主页面"
                            else -> "指定页面"
                        }, onClick = onStartupSetting,
                        modifier = Modifier.padding(start = 28.dp))
                }
                SettingsRow(icon = Icons.Rounded.History, iconColor = SettingsTint.Cyan, title = "历史与收藏",
                    value = LibraryDisplayPrefs.summary(), onClick = onLibrarySetting,
                    divider = false,
                )
            }

            SettingsGroup("数据与维护") {
                SettingsRow(icon = Icons.Rounded.Backup, iconColor = SettingsTint.Blue, title = "备份与存储",
                    value = "备份 · 缓存 " + (cacheSize ?: "计算中…"), onClick = { toggleHub("data") },
                    trailing = { HubExpandIcon(expandedHub == "data") })
                if (expandedHub == "data") {
                    SettingsRow(icon = Icons.Rounded.Backup, iconColor = SettingsTint.Blue, title = "本地备份",
                        value = "备份 · 恢复", onClick = onLocalBackup,
                        modifier = Modifier.padding(start = 28.dp))
                    SettingsRow(icon = Icons.Rounded.CleaningServices, iconColor = SettingsTint.Teal, title = "存储与缓存",
                        value = cacheSize ?: "计算中…", onClick = onCacheManage,
                        modifier = Modifier.padding(start = 28.dp))
                }
                SettingsRow(icon = Icons.Rounded.BugReport, iconColor = SettingsTint.Red, title = "日志与诊断",
                    value = "崩溃日志 · 问题排查",
                    onClick = onLogSettings,
                    divider = false,
                )
            }
        }
        val tailGroups: @Composable () -> Unit = {
            SettingsGroup("其他") {
                SettingsRow(icon = Icons.Rounded.RestartAlt, iconColor = SettingsTint.Red, title = "恢复全部设置默认",
                    value = "播放 · 字幕 · 弹幕 · 主题", onClick = { showResetAll = true })
                SettingsRow(icon = Icons.Rounded.Info, iconColor = SettingsTint.Blue, title = "关于拾光",
                    value = "v${versionName(context)} · 免责声明",
                    onClick = { toggleHub("about") },
                    divider = expandedHub == "about",
                    trailing = { HubExpandIcon(expandedHub == "about") })
                if (expandedHub == "about") {
                    SettingsRow(icon = Icons.Rounded.Info, iconColor = SettingsTint.Blue, title = "关于拾光",
                        value = "v${versionName(context)}", onClick = onAbout,
                        modifier = Modifier.padding(start = 28.dp))
                    SettingsRow(icon = Icons.Rounded.Gavel, iconColor = SettingsTint.Brown, title = "免责声明",
                        value = "使用须知", onClick = { showDisclaimer = true }, divider = false,
                        modifier = Modifier.padding(start = 28.dp))
                }
            }
        }

        if (twoColumns) {
            // 右栏本来就比左栏长，「其他」挪到左边，两栏高度差不多
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(Modifier.weight(1f)) {
                    contentGroups()
                    tailGroups()
                }
                Column(Modifier.weight(1f)) { otherGroups() }
            }
        } else {
            contentGroups()
            otherGroups()
            tailGroups()
        }
    }

    DisclaimerDialog(visible = showDisclaimer, onDismiss = { showDisclaimer = false })
    if (showResetAll) {
        AlertDialog(
            onDismissRequest = { showResetAll = false },
            title = { Text("恢复全部设置默认") },
            text = { Text("播放、字幕（含延时）、弹幕样式与提示、主题、首页快捷入口都会恢复默认。接口、站源、历史、收藏、壁纸和底部导航方案不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    showResetAll = false
                    com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.reset()
                    com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs.danmakuToast = true
                    com.github.tvbox.osc.mobile.data.SubtitlePrefs.resetStyleAndDelay()
                    com.github.tvbox.osc.util.DanmuHelper.resetStyle()
                    ThemeState.reset()
                    com.github.tvbox.osc.mobile.data.HomeTopBarPrefs.reset()
                    Toast.makeText(context, "已恢复全部设置默认", Toast.LENGTH_SHORT).show()
                }) { Text("恢复") }
            },
            dismissButton = { TextButton(onClick = { showResetAll = false }) { Text("取消") } },
        )
    }
}

/** 合并项展开/收起箭头 */
@Composable
private fun HubExpandIcon(expanded: Boolean) {
    Icon(
        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        contentDescription = if (expanded) "收起" else "展开",
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp),
    )
}

/** 壁纸入口副标题：已启用 · 类型 / 未启用 */
private fun wallpaperSubtitle(
    state: com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperState,
): String =
    if (state.enabled && state.hasValidWallpaper) "已启用 · ${state.type.label}" else "未启用"

private fun versionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
}.getOrDefault("")
