package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import android.content.Context
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.mobile.ui.wallpaper.hasValidWallpaper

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
    val wallpaperState by com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore.state
        .collectAsStateWithLifecycle()
    var cacheSize by remember { mutableStateOf<String?>(null) }
    var showDisclaimer by remember { mutableStateOf(false) }
    var showResetAll by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    // 一级页按使用频率直达每一项：不再先展开合并项再点第二下，少一层、少一次点击
    val searchFocus = remember { FocusRequester() }
    // 搜索展开时系统返回先收起搜索（与点右上关闭钮一致：收起并清空关键词），
    // 不落到根层的 tab 返回逻辑直接切回首页。子级 BackHandler 后注册、优先于根层。
    BackHandler(enabled = searchExpanded) {
        searchExpanded = false
        searchQuery = ""
    }

    LaunchedEffect(Unit) {
        // 和「存储与缓存」页同一份统计（同样的目录归类、同样的单位换算），两边数字对得上
        cacheSize = runCatching {
            formatBytes(com.github.tvbox.osc.mobile.cache.CacheCenter.scan(context).total)
        }.getOrNull()
    }

    val layout = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout()
    // 宽屏（横屏/平板/折叠屏展开）分组排成左右两栏，竖屏保持单列
    val twoColumns = layout.widthDp >= com.github.tvbox.osc.mobile.ui.theme.AppBreakpoint.SettingsHub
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
        // 一级页标题与历史/收藏取齐：22sp SemiBold，文字顶状态栏下 12dp（列 top 8 + 此处 4）、左缘 16dp。
        // 行顶对齐：右侧 44dp 搜索圆钮把行撑高，居中对齐会把标题文字压低约 9dp，比历史标题矮一截
        // 搜索默认只占右上角一个圆形图标，点开才展开搜索框，不常驻占版面
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp).height(36.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                "设置",
                fontSize = AppType.Display,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            // 44dp 圆钮、22dp 图标。标题行高只占 36dp（下面不留大空档），
            // 圆钮必须用 requiredSize 无视行高约束，否则高度被压到 36dp、宽度 44dp，变成扁椭圆。
            // 圆形裁剪必须在 clickable 前，否则按压波纹会按方形点击区显示成方框。
            Box(
                Modifier
                    .offset(y = (-4).dp)
                    .requiredSize(44.dp)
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
                                .size(44.dp)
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
            data class SearchEntry(val title: String, val keywords: String, val path: String, val action: () -> Unit)
            val entries = listOf(
                SearchEntry("接口配置", "接口 站源 自定义站源", "内容与播放", onEditApi),
                SearchEntry("播放设置", "播放 内核 缓冲 手势 画中画 倍速 参数 按钮 渲染 解码 自动播放 历史自动播放", "内容与播放", onPlaybackSetting),
                SearchEntry("字幕", "字幕 在线字幕 描边 字号 延时 来源 副字幕", "内容与播放", onSubtitleSetting),
                SearchEntry("弹幕", "弹幕 弹幕样式 弹幕服务 logvar 集号 特效 显示 时延", "内容与播放", onDanmakuStyleSetting),
                SearchEntry("主题", "主题 配色 深色 外观模式 字号 间距 芯片 分类 筛选 动效 透明度 圆角 徽标 分享主题 字体", "外观与布局", onThemeSetting),
                SearchEntry("壁纸", "壁纸 背景 模糊 遮罩 不透明度", "外观与布局", onWallpaperSetting),
                SearchEntry("底部导航栏", "导航 底栏 胶囊 小白条 手势条 玻璃", "外观与布局", onNavigationSetting),
                SearchEntry("首页快捷入口", "首页 快捷入口 搜索按钮 历史 收藏 自定义站源", "外观与布局", onHomeTopSetting),
                SearchEntry("启动页面", "启动 打开应用 上次页面 首页", "外观与布局", onStartupSetting),
                SearchEntry("历史与收藏", "历史 收藏 海报比例", "外观与布局", onLibrarySetting),
                SearchEntry("本地备份", "备份 导出 导入", "数据与维护", onLocalBackup),
                SearchEntry("存储与缓存", "存储 缓存 首页秒开 快照 详情缓存 清理", "数据与维护", onCacheManage),
                SearchEntry("日志与诊断", "日志 诊断 崩溃 排查", "数据与维护", onLogSettings),
                SearchEntry("恢复全部设置默认", "恢复默认 重置", "其他", { showResetAll = true }),
                SearchEntry("关于拾光", "关于 版本", "其他", onAbout),
                SearchEntry("免责声明", "免责 使用须知", "其他", { showDisclaimer = true }),
            ).filter { q in it.title || q in it.keywords }
            SettingsGroup("搜索结果") {
                if (entries.isEmpty()) {
                    SettingsRow(icon = Icons.Rounded.Search, iconColor = SettingsTint.Blue, title = "没有找到「$q」", value = "换个词试试", onClick = {}, divider = false)
                } else {
                    entries.forEachIndexed { index, entry ->
                        SettingsRow(icon = Icons.Rounded.Search, iconColor = SettingsTint.Blue, title = entry.title, value = entry.path, onClick = entry.action, divider = index != entries.lastIndex)
                    }
                }
            }
        }

        // 新分类逻辑（按使用频率 + 功能归属）：
        // 内容与播放=天天用的（换源、播放、字幕、弹幕）直达；外观与布局=调一次看很久的；
        // 数据与维护=低频维护；其他=恢复/关于/免责。全部一级直达，不再展开合并项。
        val contentGroups: @Composable () -> Unit = {
            SettingsGroup("内容与播放") {
                SettingsRow(icon = Icons.Rounded.Link, iconColor = SettingsTint.Blue, title = "接口配置", value = "接口 · 自定义站源", onClick = onEditApi)
                SettingsRow(icon = Icons.Rounded.SmartDisplay, iconColor = SettingsTint.Green, title = "播放设置",
                    value = playbackSubtitle(), onClick = onPlaybackSetting)
                SettingsRow(icon = Icons.Rounded.Subtitles, iconColor = SettingsTint.Pink, title = "字幕",
                    value = "样式 · 在线字幕 · 来源", onClick = onSubtitleSetting)
                SettingsRow(icon = Icons.Rounded.TextFields, iconColor = SettingsTint.Teal, title = "弹幕",
                    value = "样式 · 显示 · 服务", onClick = onDanmakuStyleSetting, divider = false)
            }
        }
        val otherGroups: @Composable () -> Unit = {
            SettingsGroup("外观与布局") {
                SettingsRow(icon = Icons.Rounded.Palette, iconColor = SettingsTint.Purple, title = "主题",
                    value = themeSubtitle(themeConfig), onClick = onThemeSetting)
                SettingsRow(icon = Icons.Rounded.Wallpaper, iconColor = SettingsTint.Indigo, title = "壁纸",
                    value = wallpaperSubtitle(wallpaperState), onClick = onWallpaperSetting)
                SettingsRow(icon = Icons.Rounded.ViewWeek, iconColor = SettingsTint.Teal, title = "底部导航栏",
                    value = if (themeConfig.navigation.enabled) {
                        "${themeConfig.navigation.layout.label} · ${themeConfig.navigation.material.label}"
                    } else {
                        "跟随主题"
                    },
                    onClick = onNavigationSetting)
                SettingsRow(icon = Icons.Rounded.Home, iconColor = SettingsTint.Cyan, title = "首页快捷入口",
                    value = com.github.tvbox.osc.mobile.data.HomeTopBarPrefs.summary(), onClick = onHomeTopSetting)
                SettingsRow(icon = Icons.Rounded.PlayArrow, iconColor = SettingsTint.Orange, title = "启动页面",
                    value = when (themeConfig.navigation.startupKey) {
                        "" -> "跟随原设置"
                        "last" -> "上次主页面"
                        else -> "指定页面"
                    }, onClick = onStartupSetting)
                SettingsRow(icon = Icons.Rounded.History, iconColor = SettingsTint.Cyan, title = "历史与收藏",
                    value = LibraryDisplayPrefs.summary(), onClick = onLibrarySetting,
                    divider = false,
                )
            }

            SettingsGroup("数据与维护") {
                SettingsRow(icon = Icons.Rounded.Backup, iconColor = SettingsTint.Blue, title = "本地备份",
                    value = "备份 · 恢复", onClick = onLocalBackup)
                SettingsRow(icon = Icons.Rounded.CleaningServices, iconColor = SettingsTint.Teal, title = "存储与缓存",
                    value = cacheSize ?: "计算中…", onClick = onCacheManage)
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
                    value = "播放 · 字幕 · 弹幕 · 主题 · 缓存 · 日志", onClick = { showResetAll = true })
                SettingsRow(icon = Icons.Rounded.Info, iconColor = SettingsTint.Blue, title = "关于拾光",
                    value = "v${versionName(context)}", onClick = onAbout)
                SettingsRow(icon = Icons.Rounded.Gavel, iconColor = SettingsTint.Brown, title = "免责声明",
                    value = "使用须知", onClick = { showDisclaimer = true }, divider = false)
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
        com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog(
            visible = true,
            onDismissRequest = { showResetAll = false },
            title = { Text("恢复全部设置默认") },
            text = { Text("播放、字幕（含延时）、弹幕（样式/显示/特效/提示）、主题与透明度、首页快捷入口、历史与收藏版式、搜索与详情显示、存储与缓存、日志都会恢复默认。接口、站源、历史、收藏、壁纸、底部导航方案和弹幕服务地址不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    showResetAll = false
                    com.github.tvbox.osc.mobile.data.SettingsReset.resetAll()
                    com.github.tvbox.osc.mobile.ui.AppToast.show(context, "已恢复全部设置默认")
                }) { Text("恢复") }
            },
            dismissButton = { TextButton(onClick = { showResetAll = false }) { Text("取消") } },
        )
    }
}

/** 壁纸入口副标题：已启用 · 类型 / 未启用 */
private fun wallpaperSubtitle(
    state: com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperState,
): String =
    if (state.enabled && state.hasValidWallpaper) "已启用 · ${state.type.label}" else "未启用"

private fun versionName(context: Context): String = runCatching {
    context.packageManager.getPackageInfo(context.packageName, android.content.pm.PackageManager.PackageInfoFlags.of(0)).versionName.orEmpty()
}.getOrDefault("")
