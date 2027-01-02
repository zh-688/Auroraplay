package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.rememberOpenEpoch
import com.github.tvbox.osc.mobile.ui.AppToast

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.readableWidth
import com.github.tvbox.osc.mobile.ui.navigation.NavigationItem
import com.github.tvbox.osc.mobile.ui.navigation.isVisibleIn
import com.github.tvbox.osc.mobile.ui.ClassicBottomNavBar
import com.github.tvbox.osc.mobile.ui.ClassicSideNavRail
import com.github.tvbox.osc.mobile.ui.navigation.SharedNavigationBar
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperLayer
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import androidx.compose.ui.draw.alpha
import com.github.tvbox.osc.mobile.ui.theme.LocalAccentTones
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.NavLayout
import com.github.tvbox.osc.mobile.ui.theme.NavGestureBar
import com.github.tvbox.osc.mobile.ui.theme.NAV_FIXED_BOTTOM_GAP_DP
import com.github.tvbox.osc.mobile.ui.theme.NavigationConfig
import com.github.tvbox.osc.mobile.ui.theme.NavigationCodec
import com.github.tvbox.osc.mobile.ui.theme.ThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.ThemeMode
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.mobile.ui.theme.legacyNavigationConfig
import com.github.tvbox.osc.mobile.ui.theme.isDark
import com.github.tvbox.osc.mobile.ui.component.AppDropdownMenu
import com.github.tvbox.osc.mobile.ui.component.AppDropdownMenuItem
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

/** 底栏参数分区，主页面只列入口，具体参数在分区页里调 */
private enum class NavSection(
    val label: String,
    val desc: String,
    val icon: ImageVector,
    val tint: Color,
    val preview: Boolean,
) {
    ITEMS("导航项目", "添加历史、收藏，排序与隐藏", Icons.Rounded.SwapVert, SettingsTint.Blue, true),
    LAYOUT("外形与尺寸", "外形、栏高与留白", Icons.Rounded.CropFree, SettingsTint.Teal, true),
    ICONS("图标与选中", "文字、图标与选中标识", Icons.Rounded.TextFields, SettingsTint.Orange, true),
    GLASS("材质与玻璃", "磨砂、折射与光影", Icons.Rounded.BlurOn, SettingsTint.Indigo, true),
    COLORS("配色", "浅色与深色分别调整", Icons.Rounded.Palette, SettingsTint.Pink, true),
    ACTIONS("动效与操作", "动画、触感与滑动手势", Icons.Rounded.Gesture, SettingsTint.Green, false),
    SAVED("我的方案", "保存、分享与恢复", Icons.Rounded.Bookmark, SettingsTint.Amber, false),
}

/** 分区入口右侧的当前状态，跟着配置实时变 */
private fun navSectionValue(section: NavSection, c: NavigationConfig, items: List<NavigationItem>, presetCount: Int): String =
    when (section) {
        NavSection.ITEMS -> "${items.count { it.available && it.isVisibleIn(c) }} 项"
        NavSection.LAYOUT -> c.layout.label
        NavSection.ICONS -> c.labels.label
        NavSection.GLASS -> c.material.label
        NavSection.COLORS -> c.colorMode.label
        NavSection.ACTIONS -> c.motion.millis?.let { c.motion.labelWithTime } ?: (c.motion.label + " " + ThemeState.config.value.motion.pageMillis + "ms")
        NavSection.SAVED -> "$presetCount 套"
    }

/**
 * 设置 → 底部导航栏：顶部常驻实时预览（与字幕/弹幕/字号预览统一，不折叠），主页面放开关和分区入口，
 * 参数分到各分区页；改动即时生效，离开时统一落盘。
 */
@Composable
fun NavigationSettingScreen(items: List<NavigationItem>, onBack: () -> Unit) {
    val theme by ThemeState.config.collectAsStateWithLifecycle()
    val c = theme.navigation
    val initial = remember { c }
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    var section by rememberSaveable { mutableStateOf<NavSection?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var saveDialog by remember { mutableStateOf(false) }
    var importDialog by remember { mutableStateOf(false) }
    var importInitial by remember { mutableStateOf("") }
    var resetDialog by remember { mutableStateOf(false) }
    var undoDialog by remember { mutableStateOf(false) }
    var previewDark by rememberSaveable { mutableStateOf(scheme.background.luminance() < .5f) }
    val sectionStates = rememberSaveableStateHolder()
    DisposableEffect(Unit) { onDispose { ThemeState.persistNavigation() } }
    BackHandler(enabled = section != null) { section = null }

    val current = section
    val export = {
        scope.launch {
            clipboard.setPlainText(ThemeState.exportNavigationCode(context))
            AppToast.show(context, "导航方案已复制")
        }
    }
    val openImport = {
        scope.launch {
            importInitial = clipboard.plainText().orEmpty()
            importDialog = true
        }
        Unit
    }

    Column(Modifier.fillMaxSize().horizontalSafePadding()) {
        // 顶栏与内容同宽居中（宽屏 SettingsWideWidth / 窄屏阅读宽度）
        Box(Modifier.readableWidth(if (settingsWide()) SettingsWideWidth else com.github.tvbox.osc.mobile.ui.adaptive.ReadableWidth)) {
        SettingsTopBar(
            title = current?.label ?: "底部导航栏",
            onBack = {
                if (current == null) {
                    ThemeState.persistNavigation()
                    onBack()
                } else {
                    section = null
                }
            },
        ) {
            if (current == null) {
                IconButton(onClick = { undoDialog = true }, enabled = c != initial, modifier = Modifier.testTag("navUndo")) {
                    Icon(Icons.Rounded.Undo, "撤销本次导航修改")
                }
                Box {
                    SettingsTopIcon(Icons.Rounded.MoreVert, "更多导航操作", { showMenu = true })
                    AppDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        AppDropdownMenuItem(text = { Text("保存为我的预设") }, onClick = { showMenu = false; saveDialog = true })
                        AppDropdownMenuItem(text = { Text("复制导航方案") }, onClick = { showMenu = false; export() })
                        AppDropdownMenuItem(text = { Text("导入导航方案") }, onClick = { showMenu = false; openImport() })
                        HorizontalDivider()
                        AppDropdownMenuItem(text = { Text("仅恢复导航默认值") }, onClick = { showMenu = false; resetDialog = true })
                    }
                }
            }
        }
        }
        val panel: @Composable () -> Unit = {
            when (current) {
                null -> NavigationRoot(c, theme, items, onOpen = { section = it })
                NavSection.ITEMS -> NavigationItemsPanel(c, items)
                NavSection.LAYOUT -> NavigationLayoutPanel(c)
                NavSection.ICONS -> NavigationIconsPanel(c)
                NavSection.GLASS -> NavigationGlassPanel(c, previewDark, theme.isDark()) { previewDark = it }
                NavSection.COLORS -> NavigationColorsPanel(c, previewDark, theme.isDark()) { previewDark = it }
                NavSection.ACTIONS -> NavigationInteractionPanel(c)
                NavSection.SAVED -> NavigationSavedPanel(
                    theme = theme,
                    onSave = { saveDialog = true },
                    onExport = { export() },
                    onImport = { openImport() },
                    onUndo = { undoDialog = true },
                    undoEnabled = c != initial,
                    onReset = { resetDialog = true },
                )
            }
        }
        if (settingsWide()) {
            // 宽屏：预览常驻左栏，右栏是参数，两边各自滚动
            Row(
                Modifier.weight(1f).readableWidth(SettingsWideWidth).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()).navigationBarsPadding(),
                ) {
                    Spacer(Modifier.height(16.dp))
                    NavigationPreviewCard(
                        items = items,
                        current = c,
                        original = initial,
                        theme = theme,
                        dark = previewDark,
                        onDarkChange = { previewDark = it },
                        pinned = true,
                    )
                    current?.let { SettingsFootnote(it.label + "：改动即时反映在上面的预览里，也会立刻作用到真实导航栏。") }
                }
                sectionStates.SaveableStateProvider(current?.name ?: "ROOT") {
                    Column(
                        Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(bottom = 28.dp),
                    ) { panel() }
                }
            }
        } else Column(Modifier.weight(1f).fillMaxWidth().readableWidth()) {
            // 预览统一放顶部常驻不折叠，和字幕/弹幕/字号预览一致；参数在下面滚动
            if (current == null || current.preview) {
                Box(Modifier.padding(horizontal = 16.dp)) {
                    NavigationPreviewCard(
                        items = items,
                        current = c,
                        original = initial,
                        theme = theme,
                        dark = previewDark,
                        onDarkChange = { previewDark = it },
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            // 滚动位置跟着分区一起存，进二级再返回不会跳回顶部
            sectionStates.SaveableStateProvider(current?.name ?: "ROOT") {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 28.dp),
                ) { panel() }
            }
        }
    }

    NavigationSaveDialog(visible = saveDialog, onDismiss = { saveDialog = false }, onSave = { name ->
        if (ThemeState.saveNavigationPreset(name)) {
            saveDialog = false
            AppToast.show(context, "导航预设已保存")
            true
        } else false
    })
    NavigationImportDialog(
        visible = importDialog,
        initial = importInitial,
        items = items, theme = theme,
        onDismiss = { importDialog = false },
        onImport = { code ->
            if (ThemeState.importNavigationCode(context, code)) {
                importDialog = false
                AppToast.show(context, "导航方案已应用")
                true
            } else false
        },
    )
    NavigationConfirmDialog(visible = resetDialog, title = "恢复导航默认值", body = "导航栏将重新跟随整体界面。其他主题设置和我的预设会保留。",
        confirm = "恢复", onDismiss = { resetDialog = false }, onConfirm = { ThemeState.resetNavigation(); resetDialog = false })
    NavigationConfirmDialog(visible = undoDialog, title = "撤销本次导航修改", body = "恢复进入本页时的导航配置。已保存的个人预设不受影响。",
        confirm = "撤销", onDismiss = { undoDialog = false }, onConfirm = { ThemeState.updateNavigation { initial }; undoDialog = false })
}

@Composable
private fun NavigationRoot(
    c: NavigationConfig,
    theme: ThemeConfig,
    items: List<NavigationItem>,
    onOpen: (NavSection) -> Unit,
) {
    SettingsGroup(
        footer = if (c.enabled) {
            "改动即时生效并自动保存。"
        } else {
            "当前跟随整体界面；下面改任意参数会自动打开独立自定义导航，调过的参数会保留。"
        },
    ) {
        SettingsSwitchRow(
            title = "独立自定义导航",
            subtitle = if (c.enabled) "底部导航栏使用这里的设置" else "当前跟随整体界面",
            checked = c.enabled,
            icon = Icons.Rounded.ViewWeek,
            iconColor = SettingsTint.Teal,
            onCheckedChange = { on -> ThemeState.updateNavigation { it.copy(enabled = on) } },
            divider = false,
            modifier = Modifier.testTag("navEnable"),
        )
    }

    SettingsGroup("导航栏定制") {
        val sections = listOf(NavSection.ITEMS, NavSection.LAYOUT, NavSection.ICONS, NavSection.GLASS, NavSection.COLORS)
        sections.forEachIndexed { index, entry ->
            SettingsRow(
                title = entry.label,
                subtitle = entry.desc,
                value = navSectionValue(entry, c, items, theme.navigationPresets.size),
                icon = entry.icon,
                iconColor = entry.tint,
                onClick = { onOpen(entry) },
                divider = index < sections.lastIndex,
                modifier = Modifier.testTag("navSettingsSection-" + entry.name),
            )
        }
    }

    SettingsGroup("动效与方案", footer = "主导航只出现在主页面。全屏播放和二级页面继续使用各自的导航方式。") {
        val sections = listOf(NavSection.ACTIONS, NavSection.SAVED)
        sections.forEachIndexed { index, entry ->
            SettingsRow(
                title = entry.label,
                subtitle = entry.desc,
                value = navSectionValue(entry, c, items, theme.navigationPresets.size),
                icon = entry.icon,
                iconColor = entry.tint,
                onClick = { onOpen(entry) },
                divider = index < sections.lastIndex,
                modifier = Modifier.testTag("navSettingsSection-" + entry.name),
            )
        }
    }
}

/** 顶部常驻预览卡：真实导航组件 + 当前壁纸背景，改参数即时反映，不折叠 */
@Composable
private fun NavigationPreviewCard(
    items: List<NavigationItem>,
    current: NavigationConfig,
    original: NavigationConfig,
    theme: ThemeConfig,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** 宽屏左栏更高；手机顶部常驻用紧凑高度 */
    pinned: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    var textured by rememberSaveable { mutableStateOf(true) }
    var vertical by rememberSaveable { mutableStateOf(false) }
    var before by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(items.firstOrNull { it.available }?.key ?: "home") }
    val raw = if (before) original else current
    // 自定义关 = 真实界面走经典底栏/侧栏，预览直接画经典组件本体，
    // 不再拿 legacy 参数套自定义栏近似（几何/材质/选中态都会漂）
    val classic = !raw.enabled
    val config = if (raw.enabled) raw else legacyNavigationConfig(theme.navLabels).copy(gestureBarMode = raw.gestureBarMode)
    LaunchedEffect(items, config.hidden, config.optionalItems, classic) {
        val eligible = if (classic) {
            items.filter { it.available && (it.key == "home" || it.key == "settings") }
        } else {
            items.filter { it.available && it.isVisibleIn(config) }
        }
        if (eligible.none { it.key == selected }) {
            selected = eligible.firstOrNull { it.key == "home" }?.key ?: eligible.firstOrNull()?.key.orEmpty()
        }
    }
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val headerHeight = 48.dp
    // 紧凑高度：画布只留底栏加一小段背景，不再大片空白把底栏压到卡底；侧栏预览略高
    val cardHeight = if (pinned) (screenHeight * 0.5f).dp.coerceIn(280.dp, 400.dp)
        else if (vertical) (screenHeight * 0.3f).dp.coerceIn(224.dp, 256.dp)
        else (screenHeight * 0.25f).dp.coerceIn(192.dp, 220.dp)
    val shape = RoundedCornerShape(AppRadius.Lg)
    val summary = buildString {
        append(if (classic) "经典底栏" else current.material.label)
        append(" · ").append(if (dark) "深色" else "浅色")
        append(" · ").append(
            if (classic) items.count { it.available && (it.key == "home" || it.key == "settings") }
            else items.count { it.available && it.isVisibleIn(config) },
        ).append(" 项")
    }
    Column(
        modifier
            .fillMaxWidth()
            .height(cardHeight)
            .testTag("navSettingsPreview")
            .clip(shape)
            .background(scheme.surfaceContainer)
            .border(AppStroke, settingsBorder(), shape),
    ) {
        Row(
            Modifier.fillMaxWidth().height(headerHeight)
                .padding(start = 16.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Visibility,
                contentDescription = null,
                tint = settingsAccent(),
                modifier = Modifier.size(AppIcon.Sm),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                summary,
                fontSize = AppType.BodySmall,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Column(Modifier.fillMaxWidth().weight(1f)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 标签固定写开关名、选中态表示开：标签随状态换名会读成「点它变成这个」
                PreviewSwitch("深色预览", dark) { onDarkChange(!dark) }
                PreviewSwitch("海报背景", textured) { textured = !textured }
                PreviewSwitch("侧栏", vertical) { vertical = !vertical }
                PreviewSwitch("修改前", before) { before = !before }
            }
            NavigationPreviewCanvas(
                items = items,
                config = config,
                classic = classic,
                theme = theme,
                dark = dark,
                vertical = vertical,
                textured = textured,
                selectedKey = selected,
                onSelect = { selected = it },
                corner = RoundedCornerShape(bottomStart = AppRadius.Lg, bottomEnd = AppRadius.Lg),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PreviewSwitch(label: String, on: Boolean, onClick: () -> Unit) {
    com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
        label = label,
        selected = on,
        onClick = onClick,
        fontSize = AppType.Caption,
        tonal = true,
        accent = settingsAccent(),
    )
}

@Composable
private fun NavigationPreviewCanvas(
    items: List<NavigationItem>,
    config: NavigationConfig,
    classic: Boolean = false,
    theme: ThemeConfig,
    dark: Boolean,
    vertical: Boolean,
    textured: Boolean,
    height: Dp? = null,
    selectedKey: String,
    onSelect: (String) -> Unit,
    corner: RoundedCornerShape = RoundedCornerShape(AppRadius.Md),
    modifier: Modifier = Modifier,
) {
    val haze = rememberHazeState()
    val tones = LocalAccentTones.current
    val primary = if (dark) tones.dark else tones.light
    val previewScheme = if (dark) {
        darkColorScheme(primary = primary, background = Color(0xFF141820), surface = Color(0xFF202632))
    } else {
        lightColorScheme(primary = primary, background = Color(0xFFF0F3FA), surface = Color.White)
    }
    val bottomGap = when {
        config.layout == NavLayout.DOCKED -> 0.dp
        config.gestureBarMode == NavGestureBar.FIXED -> NAV_FIXED_BOTTOM_GAP_DP.dp
        else -> config.bottomGapDp.dp
    }
    CompositionLocalProvider(
        LocalThemeConfig provides theme.copy(mode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT, navigation = config),
    ) {
        MaterialTheme(colorScheme = previewScheme) {
            Box(modifier.fillMaxWidth().then(if (height != null) Modifier.height(height) else Modifier).clip(corner).background(previewScheme.background)) {
                Box(Modifier.fillMaxSize().hazeSource(haze)) {
                    if (textured) {
                        PreviewBackdrop(dark)
                    } else {
                        Column(Modifier.padding(16.dp)) {
                            Text("你的内容，你的风格", fontSize = AppType.Headline, fontWeight = FontWeight.SemiBold, color = previewScheme.onBackground)
                            Text("点击导航体验选中效果", fontSize = AppType.Caption, color = previewScheme.onSurfaceVariant)
                        }
                    }
                }
                if (classic) {
                    // 真经典栏：52dp 高、左右 32dp、底距 8/14dp、玻璃材质与
                    // 选中胶囊都与真实界面同一组件；经典栏只有首页/设置两项
                    val classicItems = items.filter { it.key == "home" || it.key == "settings" }
                    val classicSelected = selectedKey.takeIf { key -> classicItems.any { it.key == key } } ?: "home"
                    if (vertical) {
                        ClassicSideNavRail(
                            hazeState = haze,
                            items = classicItems,
                            selectedKey = classicSelected,
                            onSelect = onSelect,
                            modifier = Modifier.align(Alignment.CenterStart),
                            applyWindowInsets = false,
                        )
                    } else {
                        ClassicBottomNavBar(
                            hazeState = haze,
                            items = classicItems,
                            selectedKey = classicSelected,
                            fixedGestureBar = config.gestureBarMode == NavGestureBar.FIXED,
                            onSelect = onSelect,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            applyGestureInset = false,
                        )
                    }
                } else {
                    SharedNavigationBar(
                        items = items, selectedKey = selectedKey, config = config, hazeState = haze,
                        onSelect = onSelect, vertical = vertical, preview = true,
                        modifier = if (vertical) {
                            Modifier
                                .align(if (config.railOnRight) Alignment.CenterEnd else Alignment.CenterStart)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        } else {
                            Modifier.align(Alignment.BottomCenter).padding(bottom = bottomGap)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewBackdrop(dark: Boolean) {
    // 背景读当前壁纸（图层/不透明度/压暗与真实界面同源）；没开壁纸才退回示例渐变海报
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    if (wallpaper.isActive) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.matchParentSize().alpha(wallpaper.opacity)) {
                WallpaperLayer(wallpaper, crossfadeMs = 0)
            }
            if (wallpaper.darkOverlay > 0f) {
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = wallpaper.darkOverlay)))
            }
        }
        return
    }
    val samples = listOf(
        Triple("海岸", Color(0xFF317C95), Color(0xFFB1D3B2)),
        Triple("流光", Color(0xFF8464AD), Color(0xFFE6A888)),
        Triple("山野", Color(0xFF28655C), Color(0xFFA5BE7A)),
        Triple("夜航", Color(0xFF344C86), Color(0xFF9B92BE)),
    )
    Row(Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        samples.forEach { (name, start, end) ->
            Box(Modifier.width(110.dp).fillMaxHeight().clip(RoundedCornerShape(AppRadius.Md))
                .background(Brush.linearGradient(listOf(if (dark) start.copy(alpha = .75f) else start, end)))) {
                Box(Modifier.size(86.dp).align(Alignment.TopEnd).offset(x = 24.dp, y = (-20).dp)
                    .background(Color.White.copy(alpha = .18f), CircleShape))
                Column(Modifier.align(Alignment.TopStart).padding(12.dp)) {
                    Text(name, color = Color.White, fontSize = AppType.Display, fontWeight = FontWeight.SemiBold)
                    Text("精选 · 电影", color = Color.White.copy(alpha = .8f), fontSize = AppType.Caption)
                }
            }
        }
    }
}

@Composable
private fun NavigationSavedPanel(
    theme: ThemeConfig,
    onSave: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onUndo: () -> Unit,
    undoEnabled: Boolean,
    onReset: () -> Unit,
) {
    val context = LocalContext.current
    SettingsGroup(
        title = "我的预设",
        action = "保存当前",
        onAction = onSave,
        footer = "最多保存 12 套，同名保存会更新原预设。",
    ) {
        if (theme.navigationPresets.isEmpty()) {
            NavEmpty("还没有保存的预设。调好外观后点右上角「保存当前」，随时可以切回来。")
        } else {
            theme.navigationPresets.forEachIndexed { index, preset ->
                var delete by remember(preset.id) { mutableStateOf(false) }
                SettingsRow(
                    title = preset.name,
                    subtitle = preset.config.layout.label + " · " + preset.config.material.label,
                    icon = Icons.Rounded.Bookmark,
                    iconColor = SettingsTint.Amber,
                    onClick = {
                        ThemeState.updateNavigation { preset.config }
                        AppToast.show(context, "已应用 " + preset.name)
                    },
                    divider = index < theme.navigationPresets.lastIndex,
                    trailing = {
                        IconButton(onClick = { delete = true }) {
                            Icon(Icons.Rounded.DeleteOutline, "删除" + preset.name, modifier = Modifier.size(AppIcon.Sm))
                        }
                    },
                )
                NavigationConfirmDialog(
                    visible = delete,
                    title = "删除预设",
                    body = "删除“" + preset.name + "”？当前导航外观不会改变。",
                    confirm = "删除",
                    onDismiss = { delete = false },
                    onConfirm = { ThemeState.deleteNavigationPreset(preset.id); delete = false },
                )
            }
        }
    }
    SettingsGroup("分享与恢复", footer = "复制的导航方案只包含导航设置，不会改动其他主题选项。") {
        SettingsRow(
            title = "复制导航方案",
            subtitle = "生成一段代码，发给别人导入",
            icon = Icons.Rounded.ContentCopy,
            iconColor = SettingsTint.Blue,
            onClick = onExport,
        )
        SettingsRow(
            title = "导入导航方案",
            subtitle = "粘贴别人分享的代码",
            icon = Icons.Rounded.Download,
            iconColor = SettingsTint.Green,
            onClick = onImport,
        )
        SettingsRow(
            title = "撤销本次修改",
            subtitle = if (undoEnabled) "回到进入本页时的导航配置" else "本次还没有改动",
            icon = Icons.Rounded.Undo,
            iconColor = SettingsTint.Slate,
            enabled = undoEnabled,
            onClick = onUndo,
        )
        SettingsRow(
            title = "恢复导航默认值",
            subtitle = "保留其他主题设置与我的预设",
            icon = Icons.Rounded.RestartAlt,
            iconColor = SettingsTint.Red,
            onClick = onReset,
            divider = false,
        )
    }
}

@Composable
private fun NavigationSaveDialog(visible: Boolean, onDismiss: () -> Unit, onSave: (String) -> Boolean) {
    val epoch = rememberOpenEpoch(visible)
    var name by remember(epoch) { mutableStateOf("") }
    var error by remember(epoch) { mutableStateOf(false) }
    DialogGlassOverlay {
        AppAlertDialog(visible = visible, onDismissRequest = onDismiss, title = { Text("保存导航预设") }, text = {
            SettingsTextField(value = name, onValueChange = { name = it.take(24); error = false }, label = "预设名称",
                singleLine = true, isError = error,
                supporting = if (error) "名称不能为空；最多保存 12 套，同名可覆盖" else "最多 24 个字符 · 同名保存更新原预设")
        }, confirmButton = { TextButton(onClick = { if (!onSave(name.trim())) error = true }) { Text("保存") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
    }
}

@Composable
private fun NavigationImportDialog(visible: Boolean, initial: String, items: List<NavigationItem>, theme: ThemeConfig, onDismiss: () -> Unit, onImport: (String) -> Boolean) {
    val epoch = rememberOpenEpoch(visible)
    // 上限与 NavigationCodec.MAX_CODE_LENGTH 一致，带内联图标的方案不被截断
    var text by remember(epoch) { mutableStateOf(initial.takeIf { it.trim().startsWith("{") }.orEmpty().take(131_072)) }
    var error by remember(epoch) { mutableStateOf(false) }
    var dark by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(items.firstOrNull { it.available }?.key ?: "home") }
    val parsed = remember(text) { NavigationCodec.decode(text) }
    DialogGlassOverlay {
        AppAlertDialog(visible = visible, onDismissRequest = onDismiss, title = { Text("导入导航方案") }, text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                Text("只替换导航配置。确认前先检查下面的预览；其他主题与我的预设保持不变。", fontSize = AppType.BodySmall, lineHeight = 18.sp)
                Spacer(Modifier.height(8.dp))
                SettingsTextField(value = text, onValueChange = { text = it.take(131_072); error = false },
                    label = "粘贴导航方案代码", singleLine = false, minLines = 3, maxLines = 5, isError = error,
                    supporting = if (error) "方案格式无效，请检查复制的内容" else null, modifier = Modifier.fillMaxWidth())
                if (parsed != null) {
                    Spacer(Modifier.height(12.dp))
                    Text("导入预览", fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    PreviewSwitch("深色预览", dark) { dark = !dark }
                    Spacer(Modifier.height(8.dp))
                    NavigationPreviewCanvas(
                        items = items,
                        config = if (parsed.enabled) parsed else legacyNavigationConfig(theme.navLabels).copy(gestureBarMode = parsed.gestureBarMode),
                        classic = !parsed.enabled,
                        theme = theme,
                        dark = dark,
                        vertical = false,
                        textured = true,
                        height = 150.dp,
                        selectedKey = selected,
                        onSelect = { selected = it },
                    )
                }
            }
        }, confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { if (!onImport(text)) error = true }) { Text("导入") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
    }
}

@Composable
internal fun NavigationConfirmDialog(visible: Boolean, title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    DialogGlassOverlay {
        AppAlertDialog(visible = visible, onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
            confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
    }
}
