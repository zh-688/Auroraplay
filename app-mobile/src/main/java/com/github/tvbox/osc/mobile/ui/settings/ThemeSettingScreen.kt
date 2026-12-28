package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.AppDialogOptionRow
import com.github.tvbox.osc.mobile.ui.anim.rememberOpenEpoch
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained
import com.github.tvbox.osc.mobile.ui.AppToast

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.tvbox.osc.mobile.data.DialogGlassPrefs
import com.github.tvbox.osc.mobile.data.UiAlphaPrefs
import com.github.tvbox.osc.mobile.data.HomeTopAction
import com.github.tvbox.osc.mobile.data.HomeTopBarPrefs
import com.github.tvbox.osc.mobile.ui.component.ColorPickerDialog
import com.github.tvbox.osc.mobile.ui.component.HueStops
import com.github.tvbox.osc.mobile.ui.theme.AccentPresets
import com.github.tvbox.osc.mobile.ui.theme.CornerStyle
import com.github.tvbox.osc.mobile.ui.theme.DarkStyle
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.MotionScene
import com.github.tvbox.osc.mobile.ui.theme.MotionSpeed
import com.github.tvbox.osc.mobile.ui.theme.SceneMotion
import com.github.tvbox.osc.mobile.ui.theme.ThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.ThemeMode
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.mobile.ui.theme.accentTones
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import com.github.tvbox.osc.mobile.ui.theme.toHexColor
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore
import com.github.tvbox.osc.mobile.ui.wallpaper.isActive
import com.github.tvbox.osc.mobile.ui.wallpaper.useLightText
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBorder
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassFg
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

/** 设置页入口副标题：强调色名 · 外观模式 */
fun themeSubtitle(config: ThemeConfig): String {
    val accent = if (config.dynamicColor) {
        "壁纸取色"
    } else {
        AccentPresets.nameOf(config.accent) ?: config.accent.toHexColor()
    }
    return "$accent · ${config.mode.label}"
}

/** 主题设置的二级页：枢纽页只放分组入口，细项都在各自页面里（同播放设置） */
private enum class ThemeSection { Hub, Appearance, Color, Layout, Motion, HomeTop, Dialog, Share }

/**
 * 主题与外观：枢纽（界面与外观 / 配色 / 字号与间距 / 动效与反馈 / 分享主题）+ 二级页。
 * 所有改动即时生效，枢纽与宽屏二级页的预览卡同步展示。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeSettingScreen(onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val config by ThemeState.config.collectAsStateWithLifecycle()
    val detailTitleSize = config.detailTitleSizeSp ?: 16
    val dynamicOn = config.dynamicColor

    var pickerInitial by remember { mutableStateOf<Int?>(null) }
    var scenePicker by remember { mutableStateOf<MotionScene?>(null) }
    var showDialogMotionPicker by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    val homeTopOrder by HomeTopBarPrefs.order.collectAsStateWithLifecycle()
    val homeTopHidden by HomeTopBarPrefs.hidden.collectAsStateWithLifecycle()
    val dialogAlpha by DialogGlassPrefs.alpha.collectAsStateWithLifecycle()
    val cardScale by UiAlphaPrefs.cardScale.collectAsStateWithLifecycle()
    val navScale by UiAlphaPrefs.navScale.collectAsStateWithLifecycle()
    val buttonScale by UiAlphaPrefs.buttonScale.collectAsStateWithLifecycle()
    var showReset by remember { mutableStateOf(false) }

    var section by remember { mutableStateOf(ThemeSection.Hub) }
    // 枢纽页滚动位置上提到这一层：进二级页再返回不回顶部（同播放设置）
    val hubScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    androidx.activity.compose.BackHandler(enabled = section != ThemeSection.Hub) {
        section = ThemeSection.Hub
    }
    val accentLabel = if (dynamicOn) "壁纸取色" else AccentPresets.nameOf(config.accent) ?: config.accent.toHexColor()
    // 宽屏二级页也留预览（左栏），竖屏二级页不顶着预览、直接是细项
    val previewAside: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? =
        if (settingsWide()) {
            {
                Spacer(Modifier.height(8.dp))
                ThemePreviewCard()
            }
        } else null

    when (section) {
        ThemeSection.Hub -> SettingsPage(
            title = "主题与外观",
            onBack = onBack,
            actions = { SettingsTopAction("恢复默认", onClick = { showReset = true }) },
            // 宽屏：预览固定在左栏，右边改什么左边立刻看到；竖屏仍在最上面
            aside = {
                Spacer(Modifier.height(8.dp))
                ThemePreviewCard()
            },
            scrollState = hubScrollState,
        ) {
            SettingsGroup("外观") {
                SettingsRow(
                    title = "外观模式",
                    icon = Icons.Rounded.Dashboard,
                    iconColor = SettingsTint.Blue,
                    subtitle = config.mode.label +
                        (if (config.mode != ThemeMode.LIGHT) " · " + config.darkStyle.label else ""),
                    onClick = { section = ThemeSection.Appearance },
                )
                SettingsRow(
                    title = "配色",
                    icon = Icons.Rounded.Palette,
                    iconColor = SettingsTint.Purple,
                    subtitle = accentLabel + " · 染色" +
                        (if (config.tint <= 0f) "关闭" else "${(config.tint * 100).toInt()}%") +
                        (if (config.brandColors) " · 保留品牌色" else " · 统一图标色"),
                    onClick = { section = ThemeSection.Color },
                )
                SettingsRow(
                    title = "界面透明度",
                    icon = Icons.Rounded.BrightnessHigh,
                    iconColor = SettingsTint.Indigo,
                    subtitle = "弹窗 ${(dialogAlpha * 100).toInt()}% · 卡片 ${(cardScale * 100).toInt()}% · 底栏 ${(navScale * 100).toInt()}% · 按钮 ${(buttonScale * 100).toInt()}%",
                    onClick = { section = ThemeSection.Dialog },
                    divider = false,
                )
            }
            SettingsGroup("布局与动效") {
                SettingsRow(
                    title = "字号与间距",
                    icon = Icons.Rounded.TextFields,
                    iconColor = SettingsTint.Teal,
                    subtitle = "字体" + config.fontScalePercent + "% · 圆角" + config.corner.label +
                        " · 详情标题" + detailTitleSize + "sp",
                    onClick = { section = ThemeSection.Layout },
                )
                SettingsRow(
                    title = "首页右上角",
                    icon = Icons.Rounded.Home,
                    iconColor = SettingsTint.Cyan,
                    subtitle = HomeTopBarPrefs.summary(),
                    onClick = { section = ThemeSection.HomeTop },
                )
                SettingsRow(
                    title = "动效与反馈",
                    icon = Icons.Rounded.Gesture,
                    iconColor = SettingsTint.Orange,
                    subtitle = "速度" + config.motion.label + " · 触感" + (if (config.haptics) "开" else "关"),
                    onClick = { section = ThemeSection.Motion },
                    divider = false,
                )
            }
            SettingsGroup("分享") {
                SettingsRow(
                    title = "分享主题",
                    icon = Icons.Rounded.Share,
                    iconColor = SettingsTint.Green,
                    subtitle = "导出或导入主题代码",
                    onClick = { section = ThemeSection.Share },
                    divider = false,
                )
            }
        }

        ThemeSection.Appearance -> SettingsPage(
            title = "外观模式",
            onBack = { section = ThemeSection.Hub },
            aside = previewAside,
        ) {
        SettingsGroup("外观模式") {
            SettingsBlock(divider = config.mode != ThemeMode.LIGHT) {
                SettingsChoices(ThemeMode.entries.map { it to it.label }, config.mode, { mode ->
                    ThemeState.update { it.copy(mode = mode) }
                })
            }
            if (config.mode != ThemeMode.LIGHT) {
                SettingsBlock(title = "深色底色", hint = "纯黑更省电，适合 OLED 屏幕", divider = false) {
                    SettingsChoices(DarkStyle.entries.map { it to it.label }, config.darkStyle, { style ->
                        ThemeState.update { it.copy(darkStyle = style) }
                    })
                }
            }
        }

        }

        ThemeSection.Color -> SettingsPage(
            title = "配色",
            onBack = { section = ThemeSection.Hub },
            aside = previewAside,
        ) {
        SettingsGroup("强调色") {
            SettingsSwitchRow(
                title = "跟随系统壁纸取色",
                icon = Icons.Rounded.AutoAwesome,
                iconColor = SettingsTint.Purple,
                subtitle = "根据桌面壁纸自动生成强调色",
                checked = config.dynamicColor,
                onCheckedChange = { on -> ThemeState.update { it.copy(dynamicColor = on) } },
            )
            SettingsBlock(divider = config.customColors.isNotEmpty()) {
                FlowRow(
                    Modifier.fillMaxWidth().alpha(if (dynamicOn) 0.45f else 1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccentPresets.all.forEach { preset ->
                        Swatch(
                            color = Color(preset.argb),
                            label = preset.name,
                            selected = !dynamicOn && config.accent == preset.argb,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                ThemeState.setAccent(preset.argb)
                            },
                        )
                    }
                    PickerSwatch(onClick = { pickerInitial = config.accent })
                }
            }
            if (config.customColors.isNotEmpty()) {
                SettingsBlock(title = "最近自定义", hint = "长按可移除", divider = false) {
                    FlowRow(
                        Modifier.fillMaxWidth().alpha(if (dynamicOn) 0.45f else 1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        config.customColors.forEach { argb ->
                            Swatch(
                                color = Color(argb),
                                label = argb.toHexColor().removePrefix("#"),
                                selected = !dynamicOn && config.accent == argb,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    ThemeState.setAccent(argb)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    ThemeState.update { it.copy(customColors = it.customColors - argb) }
                                },
                            )
                        }
                    }
                }
            }
        }

        SettingsGroup("背景染色", footer = "让页面底色和卡片带上一点强调色") {
            SettingsBlock(divider = false) {
                SettingsSlider(
                    title = "染色强度",
                    valueLabel = if (config.tint <= 0f) "关闭" else "${(config.tint * 100).toInt()}%",
                    value = config.tint,
                    onValueChange = { v -> ThemeState.update { it.copy(tint = v) } },
                )
            }
        }

        SettingsGroup("模块配色") {
            SettingsSwitchRow(
                title = "保留模块品牌色",
                subtitle = "设置页彩色图标；关闭后统一使用强调色",
                checked = config.brandColors,
                onCheckedChange = { on -> ThemeState.update { it.copy(brandColors = on) } },
                divider = false,
            )
        }

        }

        ThemeSection.Layout -> SettingsPage(
            title = "字号与间距",
            onBack = { section = ThemeSection.Hub },
            // 实时预览顶部常驻（同界面透明度页）：竖屏固定顶栏下、细项单独滚动，
            // 划到圆角/徽标/空状态/间距时预览不被遮挡；宽屏走 aside 左栏。
            // 每个元素左侧带小标注，标明对应哪一项设置，看哪一目了然。
            aside = {
                Spacer(Modifier.height(4.dp))
                FontLayoutPreview(config, detailTitleSize)
            },
            stickyAside = true,
        ) {
        SettingsGroup("界面") {
            SettingsBlock(title = "字体大小", hint = "90%–110%，每步 1%，叠加在系统字体大小之上；主窗口即时生效，弹窗内字号重启后同步。播放器参数/字幕/弹幕有各自字号设置，不受此项覆盖") {
                SettingsStepper(
                    title = "字体大小",
                    value = config.fontScalePercent,
                    unit = "%",
                    range = ThemeConfig.FONT_SCALE_PERCENT_RANGE,
                    onValueChange = { value -> ThemeState.update { it.copy(fontScalePercent = value) } },
                    onReset = { ThemeState.update { it.copy(fontScalePercent = 100) } },
                    canReset = config.fontScalePercent != 100,
                )
            }
            SettingsSwitchRow(
                title = "数字等宽",
                subtitle = "播放参数、时间、码率、流量、集号等数字等宽显示，数值变化时不左右跳动",
                checked = config.tabularNumbers,
                onCheckedChange = { on -> ThemeState.update { it.copy(tabularNumbers = on) } },
            )
            SettingsBlock(
                title = "圆角档位",
                hint = if (config.navigation.enabled) "海报、搜索/历史/收藏与设置分组卡片；导航圆角已独立设置" else "海报、搜索/历史/收藏、设置分组卡片和底部导航栏",
            ) {
                SettingsChoices(CornerStyle.entries.map { it to it.label }, config.corner, { corner ->
                    ThemeState.update { it.copy(corner = corner) }
                })
            }
            SettingsBlock(title = "徽标样式", hint = "海报年份/备注、设置标签等角标的外形；高度、字号、内边距统一不变") {
                SettingsChoices(
                    com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.entries.map { it to it.label },
                    config.badgeStyle,
                    { style -> ThemeState.update { it.copy(badgeStyle = style) } },
                )
            }
            SettingsSwitchRow(
                title = "空状态模板",
                subtitle = "暂无数据、搜索无结果、历史为空等统一圆底图标加标题说明；关闭只显示文字",
                checked = config.emptyStateTemplate,
                onCheckedChange = { on -> ThemeState.update { it.copy(emptyStateTemplate = on) } },
                divider = false,
            )
        }

        SettingsGroup("字号与间距微调", footer = "点击 − / + 单步调整，也可拖动滑条；修改立即生效并自动保存。") {
            SettingsBlock(title = "详情页标题字体大小", hint = "12–36 sp，每步 1 sp；文字片名随全局字号缩放，图片 Logo 不受影响") {
                SettingsStepper(
                    title = "详情页标题字体大小",
                    value = detailTitleSize,
                    unit = "sp",
                    range = ThemeConfig.DETAIL_TITLE_SIZE_RANGE,
                    onValueChange = { value -> ThemeState.update { it.copy(detailTitleSizeSp = value) } },
                    onReset = { ThemeState.update { it.copy(detailTitleSizeSp = null) } },
                    canReset = config.detailTitleSizeSp != null,
                )
            }
            SettingsBlock(title = "首页分类项间距", hint = "分类栏选项之间的横向间距；0–32 dp，每步 1 dp，默认 8 dp") {
                SettingsStepper(
                    title = "首页分类项间距",
                    value = config.homeCategorySpacingDp,
                    unit = "dp",
                    range = ThemeConfig.ITEM_SPACING_RANGE,
                    onValueChange = { value -> ThemeState.update { it.copy(homeCategorySpacingDp = value) } },
                    onReset = { ThemeState.update { it.copy(homeCategorySpacingDp = 8) } },
                    canReset = config.homeCategorySpacingDp != 8,
                )
            }
            SettingsBlock(title = "筛选项间距", hint = "筛选栏每行选项之间的横向间距；0–32 dp，每步 1 dp，默认 8 dp", divider = false) {
                SettingsStepper(
                    title = "筛选项间距",
                    value = config.filterItemSpacingDp,
                    unit = "dp",
                    range = ThemeConfig.ITEM_SPACING_RANGE,
                    onValueChange = { value -> ThemeState.update { it.copy(filterItemSpacingDp = value) } },
                    onReset = { ThemeState.update { it.copy(filterItemSpacingDp = 8) } },
                    canReset = config.filterItemSpacingDp != 8,
                )
            }
        }

        }

        ThemeSection.Motion -> SettingsPage(
            title = "动效与反馈",
            onBack = { section = ThemeSection.Hub },
            aside = previewAside,
        ) {
        SettingsGroup("动效与反馈", footer = "各场景可单独选动画，点开一次选完；速度关掉时全部无动画。") {
            SettingsBlock(title = "界面切换速度", hint = "页面、面板和标签页的切换速度") {
                SettingsChoices(MotionSpeed.entries.map { it to it.label }, config.motion, { speed ->
                    ThemeState.update { it.copy(motion = speed) }
                })
            }
            MotionScene.entries.forEach { scene ->
                SettingsRow(
                    title = "${scene.title}动画",
                    subtitle = scene.subtitle,
                    value = config.sceneMotion[scene].label,
                    onClick = { scenePicker = scene },
                )
            }
            SettingsSwitchRow(
                title = "触感反馈",
                subtitle = "长按、切换分类等操作时轻微振动",
                checked = config.haptics,
                onCheckedChange = { on -> ThemeState.update { it.copy(haptics = on) } },
                divider = false,
            )
        }
        SettingsGroup("界面统一与动效", footer = "改完立即生效。动画时长只有快/中/慢三档，统一由上面的界面切换速度缩放；速度关掉时按压与滑动也不动。") {
            SettingsSwitchRow(
                title = "按压反馈",
                subtitle = "卡片、按钮、胶囊按下轻微缩小变暗，松手回弹；关闭回系统水波纹",
                checked = config.pressFeedback,
                onCheckedChange = { on -> ThemeState.update { it.copy(pressFeedback = on) } },
            )
            SettingsSwitchRow(
                title = "底栏指示器滑动",
                subtitle = "经典底栏选中胶囊滑到新标签；自定义导航的指示器在导航设置里选",
                checked = config.navIndicatorSlide,
                onCheckedChange = { on -> ThemeState.update { it.copy(navIndicatorSlide = on) } },
            )
            SettingsSwitchRow(
                title = "列表边缘渐隐",
                subtitle = "首页、搜索、收藏历史、设置页滚动时，上下边缘渐隐提示还有内容",
                checked = config.listEdgeFade,
                onCheckedChange = { on -> ThemeState.update { it.copy(listEdgeFade = on) } },
            )
            SettingsRow(
                title = "弹窗动画样式",
                subtitle = "居中弹窗进出方式；底弹层始终上滑减速，关则直接出现",
                value = config.dialogMotion.label,
                onClick = { showDialogMotionPicker = true },
                divider = false,
            )
        }

        }

        ThemeSection.HomeTop -> SettingsPage(
            title = "首页右上角",
            onBack = { section = ThemeSection.Hub },
            aside = previewAside,
        ) {
        SettingsGroup(
            "按钮",
            footer = "开关控制显隐，上下箭头调整顺序，改完立即生效。" +
                "自定义站源点开直达接口配置里的自定义站源管理。",
        ) {
            homeTopOrder.forEachIndexed { index, action ->
                val icon = when (action) {
                    HomeTopAction.SEARCH -> Icons.Rounded.Search
                    HomeTopAction.HISTORY -> Icons.Rounded.History
                    HomeTopAction.FAVORITE -> Icons.Rounded.FavoriteBorder
                    HomeTopAction.CUSTOM_SOURCE -> Icons.Rounded.Extension
                }
                SettingsRow(
                    title = action.label,
                    icon = icon,
                    divider = index != homeTopOrder.lastIndex,
                    trailing = {
                        IconButton(
                            onClick = { HomeTopBarPrefs.move(action, -1) },
                            enabled = index > 0,
                        ) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = "上移${action.label}")
                        }
                        IconButton(
                            onClick = { HomeTopBarPrefs.move(action, 1) },
                            enabled = index < homeTopOrder.lastIndex,
                        ) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "下移${action.label}")
                        }
                        Switch(
                            checked = action !in homeTopHidden,
                            onCheckedChange = { HomeTopBarPrefs.setVisible(action, it) },
                            colors = settingsSwitchColors(),
                        )
                    },
                )
            }
        }
        SettingsGroup("其他") {
            SettingsRow(
                title = "恢复默认",
                subtitle = "搜索 · 播放历史 · 我的收藏 · 自定义站源，全部显示",
                onClick = { HomeTopBarPrefs.reset() },
                divider = false,
            )
        }
        }

        ThemeSection.Dialog -> SettingsPage(
            title = "界面透明度",
            onBack = { section = ThemeSection.Hub },
            // 实时预览顶部常驻：竖屏固定在顶栏下、滑轨区单独滚动，划到底也不被遮挡；
            // 宽屏走 aside 左栏固定。样机用与真实弹窗/玻璃卡片/底栏同一套数值
            // （appDialogGlass / wallpaperGlassBrush / MobileRoot 底栏 tint 公式），不是示意图。
            aside = {
                Spacer(Modifier.height(4.dp))
                UiAlphaPreview(dialogAlpha, cardScale, navScale, buttonScale)
            },
            stickyAside = true,
        ) {
        SettingsGroup(
            "弹窗 / 底部弹层 / 菜单",
            footer = "三者共用。背景压暗已去掉，背后页面保持原亮度；" +
                "明暗度只在壁纸开启时生效，调低更透壁纸、调高更实。" +
                "无壁纸时弹窗是主题实底，不受此值影响。",
        ) {
            SettingsBlock(title = "背景明暗度", hint = "0–100%，每步 1%，默认 82%", divider = false) {
                SettingsStepper(
                    title = "背景明暗度",
                    value = (dialogAlpha * 100).toInt(),
                    unit = "%",
                    range = 0..100,
                    onValueChange = { DialogGlassPrefs.set(it / 100f) },
                    onReset = { DialogGlassPrefs.reset() },
                    canReset = dialogAlpha != DialogGlassPrefs.DEFAULT_ALPHA,
                )
            }
        }
        SettingsGroup(
            "玻璃卡片 / 底部导航 / 历史收藏按钮",
            footer = "倍率：100% 是原数值，调低更透、调高更实，改完立即生效。" +
                "玻璃卡片只在壁纸开启时生效（分类胶囊、详情元信息等玻璃面）；" +
                "底部导航默认底栏/侧栏与自定义导航都生效：自定义导航在导航设置的玻璃参数之上再乘这个倍率；" +
                "历史/收藏按钮是单独一条（管理、清空全部、完成、筛选、搜索、全选、删除与底部操作条），" +
                "不跟弹窗明暗和玻璃卡片走，有无壁纸都生效。",
        ) {
            SettingsBlock(title = "玻璃卡片透明度", hint = "0–200%，默认 100%") {
                SettingsStepper(
                    title = "玻璃卡片透明度",
                    value = (cardScale * 100).toInt(),
                    unit = "%",
                    range = 0..200,
                    onValueChange = { UiAlphaPrefs.setCardScale(it / 100f) },
                    onReset = { UiAlphaPrefs.setCardScale(UiAlphaPrefs.DEFAULT_SCALE) },
                    canReset = cardScale != UiAlphaPrefs.DEFAULT_SCALE,
                )
            }
            SettingsBlock(title = "底部导航透明度", hint = "0–200%，默认 100%") {
                SettingsStepper(
                    title = "底部导航透明度",
                    value = (navScale * 100).toInt(),
                    unit = "%",
                    range = 0..200,
                    onValueChange = { UiAlphaPrefs.setNavScale(it / 100f) },
                    onReset = { UiAlphaPrefs.setNavScale(UiAlphaPrefs.DEFAULT_SCALE) },
                    canReset = navScale != UiAlphaPrefs.DEFAULT_SCALE,
                )
            }
            SettingsBlock(title = "历史/收藏按钮透明度", hint = "0–200%，默认 100%，单独一条", divider = false) {
                SettingsStepper(
                    title = "历史/收藏按钮透明度",
                    value = (buttonScale * 100).toInt(),
                    unit = "%",
                    range = 0..200,
                    onValueChange = { UiAlphaPrefs.setButtonScale(it / 100f) },
                    onReset = { UiAlphaPrefs.setButtonScale(UiAlphaPrefs.DEFAULT_SCALE) },
                    canReset = buttonScale != UiAlphaPrefs.DEFAULT_SCALE,
                )
            }
        }
        }

        ThemeSection.Share -> SettingsPage(
            title = "分享主题",
            onBack = { section = ThemeSection.Hub },
            aside = previewAside,
        ) {
        SettingsGroup("分享主题", footer = "把当前配置复制成主题代码发给别人，或导入别人的主题。") {
            SettingsRow(
                title = "导出主题代码",
                icon = Icons.Rounded.ContentCopy,
                iconColor = SettingsTint.Blue,
                onClick = {
                    clipboard.setText(AnnotatedString(ThemeState.exportCode(context)))
                    AppToast.show(context, "主题代码已复制")
                },
            )
            SettingsRow(
                title = "导入主题代码",
                icon = Icons.Rounded.Download,
                iconColor = SettingsTint.Green,
                onClick = { showImport = true },
                divider = false,
            )
        }
        }
    }

    val scene = rememberRetained(scenePicker)
    // 不包 BaseThemeOverlay：弹窗走 DialogGlassOverlay 壁纸同色玻璃，标题色随壁纸文字色，
    // 包实底覆写会把标题写死成浅色主题黑字，压在深色玻璃上看不清

    AppAlertDialog(
                visible = scenePicker != null,
                onDismissRequest = { scenePicker = null },
                title = { Text("${scene?.title}动画") },
                text = {
                    Column {
                        // 弹窗在 BaseThemeOverlay 内，settingsAccent() 本就退化为 primary，
                        // 共享行用 primary 选中底/对勾与原逻辑同色，不额外撞壁纸
                        SceneMotion.entries.forEachIndexed { index, style ->
                            AppDialogOptionRow(
                                title = style.label,
                                description = style.hint,
                                selected = scene?.let { config.sceneMotion[it] } == style,
                                divider = index != SceneMotion.entries.lastIndex,
                                onClick = {
                                    ThemeState.update {
                                        scene?.let { sc -> it.copy(sceneMotion = it.sceneMotion.with(sc, style)) } ?: it
                                    }
                                    scenePicker = null
                                },
                            )
                        }
                    }
                },
                confirmButton = {
                    // 取消单按钮右下紧凑（AppAlertDialog 已右对齐），只收内边距不缩触控区
                    TextButton(
                        onClick = { scenePicker = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) { Text("取消") }
                },
            )

    AppAlertDialog(
        visible = showDialogMotionPicker,
        onDismissRequest = { showDialogMotionPicker = false },
        title = { Text("弹窗动画样式") },
        text = {
            Column {
                com.github.tvbox.osc.mobile.ui.theme.DialogMotion.entries.forEachIndexed { index, style ->
                    AppDialogOptionRow(
                        title = style.label,
                        description = style.hint,
                        selected = config.dialogMotion == style,
                        divider = index != com.github.tvbox.osc.mobile.ui.theme.DialogMotion.entries.lastIndex,
                        onClick = {
                            ThemeState.update { it.copy(dialogMotion = style) }
                            showDialogMotionPicker = false
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { showDialogMotionPicker = false },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) { Text("取消") }
        },
    )

    val pickerColor = rememberRetained(pickerInitial)
    ColorPickerDialog(
        visible = pickerInitial != null,
        initial = pickerColor ?: 0,
        title = "自定义强调色",
        onDismiss = { pickerInitial = null },
        onConfirm = { argb ->
            pickerInitial = null
            ThemeState.setAccent(argb, remember = AccentPresets.nameOf(argb) == null)
        },
        preview = { color -> AccentTonePreview(color) },
    )

    ImportThemeDialog(
        visible = showImport,
        initial = if (showImport) clipboard.getText()?.text?.trim()?.takeIf { it.startsWith("{") }.orEmpty() else "",
        onDismiss = { showImport = false },
        onImport = { code ->
            if (ThemeState.importCode(context, code)) {
                showImport = false
                AppToast.show(context, "已应用主题")
            } else {
                AppToast.show(context, "主题代码无效")
            }
        },
    )

    AppAlertDialog(
                visible = showReset,
                onDismissRequest = { showReset = false },
                title = { Text("恢复默认外观") },
                text = { Text("强调色、深浅模式和界面选项都会恢复默认，最近自定义的颜色会保留。") },
                confirmButton = {
                    TextButton(onClick = {
                        showReset = false
                        ThemeState.reset()
                    }) { Text("恢复", color = MaterialTheme.colorScheme.primary) }
                },
                dismissButton = { TextButton(onClick = { showReset = false }) { Text("取消") } },
            )
}

/**
 * 预览卡：海报、标签、按钮、开关、进度条和底栏，所有选项改动在这里即时可见。
 * 页面本体透壁纸，预览框内部恢复原主题配色，看到的才是主题本身的样子。
 */
@Composable
private fun ThemePreviewCard() {
    com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay {
        ThemePreviewCardContent()
    }
}

@Composable
private fun ThemePreviewCardContent() {
    val scheme = MaterialTheme.colorScheme
    val config = LocalThemeConfig.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(themedShape(AppRadius.Md))
            .background(scheme.surfaceContainer)
            .border(AppStroke, settingsBorder(), themedShape(AppRadius.Md))
            .padding(16.dp),
    ) {
        Text("预览", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("正在热播", "新番", "纪录片").forEachIndexed { index, name ->
                Column(Modifier.weight(1f)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.75f)
                            .clip(themedShape(AppRadius.Sm))
                            .background(
                                Brush.linearGradient(
                                    listOf(scheme.primaryContainer, scheme.primary.copy(alpha = 0.55f + index * 0.15f)),
                                ),
                            ),
                        contentAlignment = Alignment.BottomEnd,
                    ) {
                        if (index == 0) {
                            Text(
                                "更新至 12 集",
                                fontSize = AppType.Caption,
                                color = Color.White,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(AppRadius.Sm))
                                    .background(Color.Black.copy(alpha = 0.4f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(name, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = scheme.onSurface, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PreviewChip("全部", selected = true)
            PreviewChip("电影", selected = false)
            PreviewChip("剧集", selected = false)
            Spacer(Modifier.weight(1f))
            Switch(checked = true, onCheckedChange = null)
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(progress = { 0.62f }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {}) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(AppIcon.Sm))
                Spacer(Modifier.width(4.dp))
                Text("立即播放")
            }
            Spacer(Modifier.width(12.dp))
            // 迷你底栏
            Row(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(themedShape(AppRadius.Lg))
                    .background(scheme.surfaceVariant)
                    .border(AppStroke, scheme.outlineVariant, themedShape(AppRadius.Lg)),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(Icons.Rounded.Home to "首页", Icons.Rounded.Favorite to "收藏", Icons.Rounded.Settings to "设置")
                    .forEachIndexed { index, (icon, label) ->
                        val tint = if (index == 0) scheme.primary else scheme.onSurfaceVariant.copy(alpha = 0.6f)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(icon, null, tint = tint, modifier = Modifier.size(AppIcon.Sm))
                            if (config.navLabels) {
                                Text(label, fontSize = AppType.Caption, lineHeight = 10.sp, color = tint)
                            }
                        }
                    }
            }
        }
    }
}

@Composable
private fun PreviewChip(text: String, selected: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text,
        fontSize = AppType.BodySmall,
        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(AppRadius.Pill))
            .background(if (selected) scheme.primary else scheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Swatch(
    color: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(54.dp)
            .clip(RoundedCornerShape(AppRadius.Sm))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(40.dp)
                // 每颗色盘一圈描边围住：选中 2dp 主色粗圈，未选 1dp outlineVariant 亮圈
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = CircleShape,
                )
                .padding(4.dp)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Check,
                    null,
                    tint = if (color.luminance() > 0.5f) Color.Black else Color.White,
                    modifier = Modifier.size(AppIcon.Sm),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            fontSize = AppType.Caption,
            lineHeight = 12.sp,
            // 选中字体变主色
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/** 色盘入口：彩虹环 + 加号 */
@Composable
private fun PickerSwatch(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(54.dp)
            .clip(RoundedCornerShape(AppRadius.Sm))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(40.dp)
                .border(1.dp, scheme.outlineVariant, CircleShape)
                .padding(4.dp)
                .clip(CircleShape)
                .background(Brush.sweepGradient(HueStops)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(scheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Add, "自定义颜色", tint = scheme.onSurface, modifier = Modifier.size(AppIcon.Sm))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("自定义", fontSize = AppType.Caption, lineHeight = 12.sp, color = scheme.onSurfaceVariant, maxLines = 1)
    }
}

/** 取色时展示这个颜色在浅/深两种底色上实际上屏的样子 */
@Composable
private fun AccentTonePreview(color: Color) {
    val tones = remember(color) { accentTones(color.toArgb()) }
    Spacer(Modifier.height(12.dp))
    Text("实际效果（已按底色自动调整亮度）", fontSize = AppType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(4.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToneSample("浅色模式", Color.White, tones.light, tones.onLight, Modifier.weight(1f))
        ToneSample("深色模式", Color(0xFF0D0D12), tones.dark, tones.onDark, Modifier.weight(1f))
    }
}

@Composable
private fun ToneSample(label: String, canvas: Color, accent: Color, onAccent: Color, modifier: Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(AppRadius.Sm))
            .background(canvas)
            .border(AppStroke, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(AppRadius.Sm))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Aa",
            fontSize = AppType.Caption,
            fontWeight = FontWeight.SemiBold,
            color = onAccent,
            modifier = Modifier
                .clip(RoundedCornerShape(AppRadius.Sm))
                .background(accent)
                .padding(horizontal = 4.dp, vertical = 2.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = AppType.Caption, color = accent, maxLines = 1)
    }
}

@Composable
private fun ImportThemeDialog(visible: Boolean, initial: String, onDismiss: () -> Unit, onImport: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val epoch = rememberOpenEpoch(visible)
    var code by remember(epoch) { mutableStateOf(initial) }
    DialogGlassOverlay {
    val scheme = MaterialTheme.colorScheme
        AppAlertDialog(
            visible = visible,
            onDismissRequest = onDismiss,
            containerColor = scheme.surface,
            title = { Text("导入主题", color = scheme.onSurface) },
            text = {
                Column {
                    Text("粘贴别人分享的主题代码", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    SettingsTextField(
                        value = code,
                        onValueChange = { code = it },
                        singleLine = false,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, color = scheme.onSurface),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { onImport(code) }, enabled = code.isNotBlank()) { Text("应用", color = scheme.primary) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
        )
    }
}


/**
 * 界面透明度实时预览样机：弹窗卡 / 玻璃卡片胶囊 / 底栏胶囊三件，
 * 数值与真实界面同源，滑轨拖动即时反映。
 */
@Composable
private fun UiAlphaPreview(dialogAlpha: Float, cardScale: Float, navScale: Float, buttonScale: Float) {
    val scheme = MaterialTheme.colorScheme
    val wallpaper by WallpaperStore.state.collectAsStateWithLifecycle()
    val fg = wallpaperGlassFg(scheme.onSurface)
    val fgSub = wallpaperGlassFg(scheme.onSurfaceVariant)
    // 与 MobileRoot.BottomNavBar / SideNavRail 同公式
    val navTint = if (wallpaper.isActive) {
        if (wallpaper.useLightText) Color.White.copy(alpha = (0.15f * navScale).coerceIn(0f, 1f))
        else Color.Black.copy(alpha = (0.21f * navScale).coerceIn(0f, 1f))
    } else {
        scheme.surface.copy(alpha = (0.70f * navScale).coerceIn(0f, 1f))
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .appDialogGlass(scheme.surface, RoundedCornerShape(AppRadius.Lg), scheme.outlineVariant)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("弹窗样机", fontSize = AppType.Title, fontWeight = FontWeight.SemiBold, color = fg)
                Text(
                    "明暗度 ${(dialogAlpha * 100).toInt()}% · 背后页面不压暗",
                    fontSize = AppType.BodySmall,
                    color = fgSub,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(wallpaperGlassBrush(scheme.surfaceContainer))
                    .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant), RoundedCornerShape(AppRadius.Lg))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("玻璃卡片 ${(cardScale * 100).toInt()}%", fontSize = AppType.BodySmall, color = fg)
            }
            Row(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(navTint)
                    .border(AppStroke, scheme.outlineVariant, RoundedCornerShape(AppRadius.Lg))
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Home, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(AppIcon.Sm))
                Icon(Icons.Rounded.Search, contentDescription = null, tint = fgSub, modifier = Modifier.size(AppIcon.Sm))
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = fgSub, modifier = Modifier.size(AppIcon.Sm))
                Text("底栏 ${(navScale * 100).toInt()}%", fontSize = AppType.BodySmall, color = fg)
            }
        }
        // 历史/收藏按钮样机：玻璃管理钮 / 实心完成钮 / 红色删除钮，
        // 与 LibraryWide 的 TextPill 同数值同倍率
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(wallpaperGlassBrush(scheme.surfaceContainer.copy(alpha = 0.66f), buttonScale))
                    .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant, buttonScale), RoundedCornerShape(AppRadius.Lg))
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("管理", fontSize = AppType.BodySmall, color = fg)
            }
            Box(
                Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(
                        scheme.onBackground.copy(
                            alpha = (scheme.onBackground.alpha * buttonScale).coerceIn(0f, 1f),
                        ),
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "完成",
                    fontSize = AppType.BodySmall,
                    color = if (scheme.onBackground.luminance() > 0.5f) {
                        Color.Black.copy(alpha = 0.87f)
                    } else Color.White,
                )
            }
            Box(
                Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(
                        SettingsTint.Red.copy(
                            alpha = (SettingsTint.Red.alpha * buttonScale).coerceIn(0f, 1f),
                        ),
                    )
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("删除", fontSize = AppType.BodySmall, color = Color.White)
            }
            Text("按钮 ${(buttonScale * 100).toInt()}%", fontSize = AppType.BodySmall, color = fg)
        }
    }
}

/**
 * 字号与间距实时预览样机：顶部常驻，每行左侧小标注标明对应设置项，
 * 数值与真实界面同源（AppType 阶梯 / tabularFontFeature / CornerStyle.factor /
 * AppBadge 度量 / 分类间距 dp / 空状态模板开关），拖滑轨、切档位即时反映。
 * 字号本身由全局 LocalDensity 缩放，样机文字随主窗口一起缩放，不再二次乘倍率。
 */
@Composable
private fun FontLayoutPreview(config: ThemeConfig, detailTitleSize: Int) {
    val scheme = MaterialTheme.colorScheme
    val fg = wallpaperGlassFg(scheme.onSurface)
    val fgSub = wallpaperGlassFg(scheme.onSurfaceVariant)
    val cardRadius = AppRadius.Md * config.corner.factor
    val badgeShape = when (config.badgeStyle) {
        com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.PILL -> RoundedCornerShape(AppRadius.Pill)
        com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.RECT -> RoundedCornerShape(AppRadius.Sm)
        com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.TEXT -> RoundedCornerShape(0.dp)
    }
    @Composable
    fun Label(text: String) {
        Text(
            text,
            fontSize = AppType.Caption,
            fontWeight = FontWeight.SemiBold,
            color = scheme.primary,
            maxLines = 1,
            modifier = Modifier.width(64.dp),
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(cardRadius))
            .background(wallpaperGlassBrush(scheme.surfaceContainer))
            .border(AppStroke, wallpaperGlassBorder(scheme.outlineVariant), RoundedCornerShape(cardRadius))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("字号 ${config.fontScalePercent}%")
            Column {
                Text("标题 · 长风破浪", fontSize = AppType.Title, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
                Text("正文预览，层级随字号缩放", fontSize = AppType.BodySmall, color = fgSub, maxLines = 1)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(if (config.tabularNumbers) "等宽 · 开" else "等宽 · 关")
            Text(
                "0123456789 · 1.25 Mbps",
                fontSize = AppType.Body,
                color = fg,
                maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(
                    fontFeatureSettings = com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature(),
                ),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("圆角·徽标")
            Text("卡片圆角 ${config.corner.label}", fontSize = AppType.BodySmall, color = fgSub, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            listOf("2026", "HD").forEach { badge ->
                Box(
                    Modifier
                        .height(com.github.tvbox.osc.mobile.ui.theme.AppBadge.Height)
                        .then(
                            if (config.badgeStyle == com.github.tvbox.osc.mobile.ui.theme.BadgeStyle.TEXT) Modifier
                            else Modifier.clip(badgeShape).background(scheme.primary.copy(alpha = 0.18f))
                        )
                        .padding(horizontal = com.github.tvbox.osc.mobile.ui.theme.AppBadge.HorizontalPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(badge, fontSize = com.github.tvbox.osc.mobile.ui.theme.AppBadge.FontSize, color = fg, maxLines = 1)
                }
                Spacer(Modifier.width(4.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("分类间距")
            Row(horizontalArrangement = Arrangement.spacedBy(config.homeCategorySpacingDp.dp)) {
                listOf("最新发布", "有码", "无码").forEach { chip ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(AppRadius.Pill))
                            .background(scheme.primary.copy(alpha = 0.18f))
                            .border(AppStroke, scheme.primary, RoundedCornerShape(AppRadius.Pill))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(chip, fontSize = AppType.Caption, color = fg, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text("${config.homeCategorySpacingDp}dp", fontSize = AppType.Caption, color = fgSub, maxLines = 1)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("空状态")
            if (config.emptyStateTemplate) {
                Box(
                    Modifier.size(28.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = fg, modifier = Modifier.size(AppIcon.Sm))
                }
                Spacer(Modifier.width(8.dp))
            }
            Column {
                Text("暂无数据", fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
                Text("这个分类下暂时没有内容", fontSize = AppType.Caption, color = fgSub, maxLines = 1)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("详情标题")
            Text(
                "长风破浪 ${detailTitleSize}sp",
                fontSize = detailTitleSize.sp,
                lineHeight = (detailTitleSize * 1.3f).sp,
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1,
            )
        }
    }
}
