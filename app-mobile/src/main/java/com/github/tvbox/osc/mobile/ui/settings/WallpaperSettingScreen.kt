package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained
import com.github.tvbox.osc.mobile.ui.AppToast

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.github.tvbox.osc.mobile.ui.wallpaper.GradientDirection
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperHistoryItem
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperPresets
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperStore
import com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperType
import java.io.File
import kotlinx.coroutines.launch
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

/** 壁纸设置的二级页：枢纽页只放开关与分组入口，细项都在各自页面里（同播放设置） */
private enum class WallpaperSection { Hub, Source, History, Effect }

/**
 * 壁纸设置页：枢纽（启用开关 / 壁纸库 / 沉浸式详情 / 来源与图片 / 历史壁纸 / 效果与文字）+ 二级页。
 * 本页与其它二级页一致透根层壁纸；组件来自 SettingsKit。
 */
@Composable
fun WallpaperSettingScreen(
    onBack: () -> Unit,
    onOpenLibrary: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by WallpaperStore.state.collectAsStateWithLifecycle()

    var showClearHistory by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<WallpaperHistoryItem?>(null) }
    var urlInput by remember(state.networkUrl) { mutableStateOf(state.networkUrl) }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = WallpaperStore.setLocalImage(context, uri)
                AppToast.show(context, if (ok) "已设置壁纸" else "选择图片失败")
            }
        }
    }

    var section by remember { mutableStateOf(WallpaperSection.Hub) }
    var showReset by remember { mutableStateOf(false) }
    // 枢纽页滚动位置上提到这一层：进二级页再返回不回顶部（同播放设置）
    val hubScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    androidx.activity.compose.BackHandler(enabled = section != WallpaperSection.Hub) {
        section = WallpaperSection.Hub
    }

    SettingsResetConfirm(showReset, "恢复默认壁纸", "会关闭壁纸并清掉本地/网络壁纸路径，恢复默认设置。", { showReset = false }) {
        WallpaperStore.resetToDefault(); AppToast.show(context, "已恢复壁纸默认")
    }
    SettingsSectionTransition(section, WallpaperSection.Hub) { currentSection ->
    when (currentSection) {
        WallpaperSection.Hub -> SettingsPage(
            title = "壁纸",
            onBack = onBack,
            actions = {
                SettingsTopAction("恢复默认", onClick = { showReset = true })
            },
            scrollState = hubScrollState,
        ) {
            SettingsGroup(footer = "开启后首页、设置和各配置页铺上壁纸，本页也一样，调整效果当场可见。") {
                SettingsSwitchRow(
                    title = "启用壁纸",
                    icon = Icons.Rounded.Wallpaper,
                    iconColor = SettingsTint.Indigo,
                    checked = state.enabled,
                    onCheckedChange = { WallpaperStore.setEnabled(it) },
                )
                SettingsRow(
                    title = "壁纸库",
                    icon = Icons.Rounded.PhotoLibrary,
                    iconColor = SettingsTint.Pink,
                    subtitle = "精选、AI 绘画、电脑壁纸等在线壁纸，点一下设为背景",
                    onClick = onOpenLibrary,
                    divider = false,
                )
            }

            SettingsGroup("图片与效果") {
                SettingsRow(
                    title = "来源与图片",
                    icon = Icons.Rounded.Wallpaper,
                    iconColor = SettingsTint.Indigo,
                    subtitle = state.type.label + (if (state.enabled) "" else " · 未启用，可先选好再开启"),
                    onClick = { section = WallpaperSection.Source },
                )
                if (state.history.isNotEmpty()) {
                    SettingsRow(
                        title = "历史壁纸",
                        icon = Icons.Rounded.History,
                        iconColor = SettingsTint.Cyan,
                        subtitle = "${state.history.size} 张，点击切换、长按删除",
                        onClick = { section = WallpaperSection.History },
                    )
                }
                SettingsRow(
                    title = "效果与文字",
                    icon = Icons.Rounded.BlurOn,
                    iconColor = SettingsTint.Purple,
                    subtitle = "不透明度${(state.opacity * 100).toInt()}% · 模糊${state.blur.toInt()} · " +
                        "遮罩${(state.darkOverlay * 100).toInt()}% · " +
                        (if (state.textMode == 0) "浅色文字" else "深色文字"),
                    onClick = { section = WallpaperSection.Effect },
                    divider = false,
                )
            }

            SettingsGroup(
                "详情页",
                footer = "沉浸详情版式，背景图用详情页封面；启用壁纸时让位给壁纸。",
            ) {
                SettingsSwitchRow(
                    title = "沉浸式详情",
                    icon = Icons.Rounded.PhotoLibrary,
                    iconColor = SettingsTint.Teal,
                    subtitle = "详情页铺满封面大图 + 暗色玻璃版式",
                    checked = com.github.tvbox.osc.mobile.ui.detail.DetailBackgroundPrefs.immersive,
                    onCheckedChange = { com.github.tvbox.osc.mobile.ui.detail.DetailBackgroundPrefs.immersive = it },
                    divider = false,
                )
            }

        }

        WallpaperSection.Source -> SettingsPage(
            title = "来源与图片",
            onBack = { section = WallpaperSection.Hub },
        ) {
        SettingsGroup("壁纸来源") {
            SettingsBlock(divider = false) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WallpaperType.entries.forEach { type ->
                        TypeChip(
                            type = type,
                            selected = state.type == type,
                            modifier = Modifier.weight(1f),
                            onClick = { WallpaperStore.setType(type) },
                        )
                    }
                }
            }
        }

        when (state.type) {
            WallpaperType.LOCAL -> SettingsGroup("本地图片") {
                if (state.localPath.isNotEmpty()) {
                    CurrentImageRow(
                        model = File(state.localPath).takeIf { it.exists() },
                        title = state.localPath.substringAfterLast('/'),
                        subtitle = "本地文件",
                        onClear = { WallpaperStore.resetLocalPath() },
                    )
                }
                SettingsBlock(divider = false) {
                    SettingsSecondaryButton(
                        text = if (state.localPath.isEmpty()) "选择图片" else "更换图片",
                        icon = Icons.Rounded.AddPhotoAlternate,
                        onClick = { pickImage.launch("image/*") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            WallpaperType.NETWORK -> SettingsGroup("网络图片") {
                if (state.cachedNetworkPath.isNotEmpty() && File(state.cachedNetworkPath).exists()) {
                    CurrentImageRow(
                        model = File(state.cachedNetworkPath),
                        title = "已缓存",
                        subtitle = state.networkUrl,
                        onClear = {
                            urlInput = ""
                            WallpaperStore.resetNetworkUrl()
                        },
                    )
                }
                SettingsBlock(title = "图片地址") {
                    SettingsTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        placeholder = "输入图片 URL",
                        leadingIcon = { Icon(Icons.Rounded.Link, null, modifier = Modifier.size(AppIcon.Sm)) },
                        trailingIcon = {
                            if (state.isDownloading) {
                                com.github.tvbox.osc.mobile.ui.AppLoading(inline = true)
                            } else {
                                IconButton(onClick = {
                                    val url = urlInput.trim()
                                    if (!isValidWallpaperUrl(url)) {
                                        AppToast.show(context, "图片地址无效，要以 http:// 或 https:// 开头")
                                    } else {
                                        scope.launch {
                                            WallpaperStore.setNetworkUrl(context, url)
                                            val now = WallpaperStore.state.value
                                            when {
                                                now.networkUrl != url -> Unit // 已被更新的操作顶掉，不报结果
                                                now.cachedNetworkPath.isNotEmpty() && File(now.cachedNetworkPath).exists() ->
                                                    AppToast.show(context, "已设置壁纸")
                                                else -> AppToast.show(context, "地址已保存，图片下载失败，联网后会再加载")
                                            }
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.Check, "应用", modifier = Modifier.size(AppIcon.Sm))
                                }
                            }
                        },
                    )
                }
                SettingsBlock(title = "预设壁纸", divider = false) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WallpaperPresets.networkWallpapers.forEach { preset ->
                            SettingsChip(
                                label = preset.name,
                                selected = state.networkUrl == preset.url,
                                onClick = {
                                    scope.launch {
                                        WallpaperStore.setNetworkUrl(context, preset.url, preset.name)
                                        urlInput = preset.url
                                        val now = WallpaperStore.state.value
                                        if (now.networkUrl == preset.url &&
                                            now.cachedNetworkPath.isNotEmpty() && File(now.cachedNetworkPath).exists()
                                        ) {
                                            AppToast.show(context, "已选择: ${preset.name}")
                                        } else if (now.networkUrl == preset.url) {
                                            AppToast.show(context, "已选择: ${preset.name}，图片下载失败，联网后会再加载")
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            WallpaperType.GRADIENT -> SettingsGroup("渐变色") {
                SettingsBlock(title = "渐变方向") {
                    SettingsChoices(
                        options = GradientDirection.entries.map { it to it.label },
                        selected = state.gradientDirection,
                        onSelect = { WallpaperStore.setGradientDirection(it) },
                        columns = 2,
                    )
                }
                SettingsBlock(title = "预设渐变", divider = false) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        WallpaperPresets.gradients.forEach { preset ->
                            val selected = state.gradientColors == preset.colors
                            Box(
                                Modifier
                                    .width(80.dp)
                                    .height(60.dp)
                                    .clip(RoundedCornerShape(AppRadius.Md))
                                    .background(
                                        Brush.linearGradient(
                                            0f to preset.colors[0],
                                            0.5f to preset.colors[1],
                                            1f to preset.colors[2],
                                        ),
                                    )
                                    .then(
                                        if (selected) {
                                            Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(AppRadius.Md))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable {
                                        WallpaperStore.setGradientColors(preset.colors)
                                        AppToast.show(context, "已选择: ${preset.name}")
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    preset.name,
                                    fontSize = AppType.Caption,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }

        }

        WallpaperSection.History -> SettingsPage(
            title = "历史壁纸",
            onBack = { section = WallpaperSection.Hub },
        ) {
        if (state.history.isEmpty()) {
            SettingsEmpty(
                icon = Icons.Rounded.History,
                title = "暂无历史壁纸",
                detail = "设置过的壁纸会出现在这里",
            )
        } else {
            SettingsGroup(
                "历史壁纸",
                action = "清空",
                onAction = { showClearHistory = true },
                footer = "点击切换，长按删除",
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.history.forEach { item ->
                        HistoryThumb(
                            item = item,
                            isCurrent = isCurrentWallpaper(state, item),
                            onTap = {
                                WallpaperStore.switchToHistoryItem(item)
                                AppToast.show(context, "已切换壁纸")
                            },
                            onLongPress = { deleteTarget = item },
                        )
                    }
                }
            }
        }

        }

        WallpaperSection.Effect -> SettingsPage(
            title = "效果与文字",
            onBack = { section = WallpaperSection.Hub },
        ) {
        SettingsGroup("效果") {
            SettingsBlock {
                SettingsSlider(
                    title = "壁纸不透明度",
                    valueLabel = "${(state.opacity * 100).toInt()}%",
                    value = state.opacity,
                    range = 0.1f..1.0f,
                    steps = 8,
                    onValueChange = { WallpaperStore.setOpacity(it) },
                    divider = true,
                )
                SettingsSlider(
                    title = "模糊程度",
                    valueLabel = state.blur.toInt().toString(),
                    value = state.blur,
                    range = 0f..30f,
                    steps = 29,
                    onValueChange = { WallpaperStore.setBlur(it) },
                    divider = true,
                )
                SettingsSlider(
                    title = "深色遮罩",
                    valueLabel = "${(state.darkOverlay * 100).toInt()}%",
                    value = state.darkOverlay,
                    range = 0f..0.8f,
                    steps = 7,
                    onValueChange = { WallpaperStore.setDarkOverlay(it) },
                )
            }
            SettingsBlock(
                title = "文字颜色",
                hint = if (state.textMode == 0) "适合深色壁纸，文字和图标显示为白色" else "适合浅色壁纸，文字和图标显示为黑色",
                divider = false,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextModeChip(
                        label = "浅色文字",
                        avatarBg = Color.Black.copy(alpha = 0.87f),
                        avatarFg = Color.White,
                        selected = state.textMode == 0,
                        onClick = { WallpaperStore.setTextMode(0) },
                        modifier = Modifier.weight(1f),
                    )
                    TextModeChip(
                        label = "深色文字",
                        avatarBg = Color(0xFFE0E0E0),
                        avatarFg = Color.Black.copy(alpha = 0.87f),
                        selected = state.textMode == 1,
                        onClick = { WallpaperStore.setTextMode(1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        }
    }
    }

    // 清空历史确认（弹窗恢复原主题实底，页面本体透壁纸）
    DialogGlassOverlay {
    val dialogScheme = MaterialTheme.colorScheme
    AppAlertDialog(
        visible = showClearHistory,
        onDismissRequest = { showClearHistory = false },
        title = { Text("清空历史", color = dialogScheme.onSurface) },
        text = { Text("确定要清空所有历史壁纸吗？", color = dialogScheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(onClick = {
                WallpaperStore.clearHistory()
                showClearHistory = false
                AppToast.show(context, "已清空历史")
            }) { Text("确定", color = dialogScheme.primary) }
        },
        dismissButton = {
            TextButton(onClick = { showClearHistory = false }) { Text("取消") }
        },
    )
    }

    // 删除单条历史确认
    val target = rememberRetained(deleteTarget)
    DialogGlassOverlay {
    val dialogScheme = MaterialTheme.colorScheme
    AppAlertDialog(
        visible = deleteTarget != null,
        onDismissRequest = { deleteTarget = null },
        title = { Text("删除壁纸", color = dialogScheme.onSurface) },
        text = { Text("确定要删除\"${target?.name ?: "壁纸"}\"吗？", color = dialogScheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(onClick = {
                target?.let { WallpaperStore.removeHistoryItem(it) }
                deleteTarget = null
                AppToast.show(context, "已删除")
            }) { Text("删除", color = dialogScheme.primary) }
        },
        dismissButton = {
            TextButton(onClick = { deleteTarget = null }) { Text("取消") }
        },
    )
    }
}

/** 当前历史项是否是正在使用的壁纸 */
private fun isCurrentWallpaper(
    state: com.github.tvbox.osc.mobile.ui.wallpaper.WallpaperState,
    item: WallpaperHistoryItem,
): Boolean {
    if (!state.enabled) return false
    if (state.type != item.typeName) return false
    return when (item.typeName) {
        WallpaperType.LOCAL -> state.localPath == item.path
        WallpaperType.NETWORK -> state.cachedNetworkPath == item.path || state.networkUrl == item.originalUrl
        WallpaperType.GRADIENT -> false
    }
}

@Composable
private fun HistoryThumb(
    item: WallpaperHistoryItem,
    isCurrent: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .width(70.dp)
            .height(100.dp)
            .clip(RoundedCornerShape(AppRadius.Sm))
            .then(
                if (isCurrent) {
                    Modifier
                        .border(3.dp, scheme.primary, RoundedCornerShape(AppRadius.Sm))
                } else Modifier,
            )
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
                )
            },
    ) {
        when (item.typeName) {
            WallpaperType.GRADIENT -> Box(
                Modifier
                    .fillMaxSize()
                    .background(scheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Gradient, null, tint = scheme.onSurfaceVariant) }
            else -> {
                if (File(item.path).exists()) {
                    AsyncImage(
                        model = File(item.path),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(scheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.ImageNotSupported, null, tint = scheme.onSurfaceVariant) }
                }
            }
        }
        // 名称条
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.54f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            Text(
                item.name ?: "壁纸",
                color = Color.White,
                fontSize = AppType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        // 选中标记
        if (isCurrent) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(16.dp)
                    .background(scheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
            }
        }
    }
}

/** 当前图片：缩略图 + 名称 + 清除 */
@Composable
private fun CurrentImageRow(model: File?, title: String, subtitle: String, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(AppRadius.Sm))
                    .background(scheme.onSurface.copy(alpha = 0.06f)),
                contentAlignment = Alignment.Center,
            ) {
                if (model != null) {
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Rounded.ImageNotSupported, null, tint = scheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = AppType.Body, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Rounded.Close, "清除", modifier = Modifier.size(AppIcon.Sm), tint = scheme.onSurfaceVariant)
            }
        }
        SettingsDivider()
    }
}

@Composable
private fun TypeChip(
    type: WallpaperType,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    val icon = when (type) {
        WallpaperType.LOCAL -> Icons.Rounded.Folder
        WallpaperType.NETWORK -> Icons.Rounded.Cloud
        WallpaperType.GRADIENT -> Icons.Rounded.Gradient
    }
    val shape = RoundedCornerShape(AppRadius.Md)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha) else settingsIdleFill())
            .border(if (selected) 1.5.dp else 1.dp, if (selected) accent else settingsBorder(), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (selected) accent else scheme.onSurfaceVariant, modifier = Modifier.size(AppIcon.Md))
        Spacer(Modifier.height(4.dp))
        Text(
            type.label,
            fontSize = AppType.BodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) accent else scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TextModeChip(
    label: String,
    avatarBg: Color,
    avatarFg: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        leading = {
            Box(
                Modifier
                    .size(16.dp)
                    .background(avatarBg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("A", color = avatarFg, fontSize = AppType.Caption, fontWeight = FontWeight.SemiBold)
            }
        },
    )
}

/** 网络壁纸地址先校验再保存：必须是带主机名的 http/https 地址，校验不过不报成功 */
private fun isValidWallpaperUrl(url: String): Boolean {
    if (url.isEmpty()) return false
    val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    return (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
}
