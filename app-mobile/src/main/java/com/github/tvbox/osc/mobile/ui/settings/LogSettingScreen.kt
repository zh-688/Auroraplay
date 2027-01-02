package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.AppName
import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.theme.AppDividerAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.util.DiagnosticLogger
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

/*
 * 设置 → 日志与诊断。
 *
 * 主从结构（master-detail），和 ApiConfigScreen / NavigationSettingScreen 等二级设置页
 * 使用的是同一套 SettingsPage(aside=...) 原语：
 * - 平板 / 大屏横屏（settingsWide()，≥840dp 且横向）：左栏列表、右栏详情，两栏各自滚动，
 *   选中项在左栏高亮，右栏实时显示完整内容——原生 Mail / 设置应用在大屏上的标准形态。
 * - 手机（不论横竖屏，这台 MuMu 模拟器的横屏宽度仍是手机级别）：单列列表，点击一条记录
 *   原地切换为详情页（AnimatedContent 做 push 过渡），物理返回键先回到列表、再退出本页，
 *   与 NavigationSettingScreen 的 BackHandler 用法一致。
 *
 * 详情页完全替换掉了原来那个用 AlertDialog 糊的预览弹窗：崩溃日志会解析出时间/版本/设备/系统/
 * 内存/线程等结构化信息做成信息卡，下面是等宽字体、可横向滚动、可框选复制的堆栈卡片；运行日志
 * 带关键词筛选（命中高亮 + 计数），方便在几万行里定位某个接口或爬虫源。底部是分享/复制/删除的
 * 操作条，不再需要挤在弹窗的两个按钮里。
 */

private val RowTimeFormat = SimpleDateFormat("M月d日 HH:mm", Locale.getDefault())
private val FullTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
private const val CRASH_SEPARATOR = "--------------------------------\n"

@Composable
fun LogSettingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current

    var allFiles by remember { mutableStateOf<List<DiagnosticLogger.LogFile>>(emptyList()) }
    var selected by remember { mutableStateOf<DiagnosticLogger.LogFile?>(null) }
    var detailText by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var exporting by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }

    val verbose by DiagnosticLogSettings.verbose.collectAsStateWithLifecycle()
    val overlayEnabled by DiagnosticLogSettings.overlayEnabled.collectAsStateWithLifecycle()
    val categoryMask by DiagnosticLogSettings.categoryMask.collectAsStateWithLifecycle()

    suspend fun refresh() {
        allFiles = withContext(Dispatchers.IO) { DiagnosticLogger.listLogFiles() }
    }
    LaunchedEffect(Unit) { refresh() }

    // 选中项变化时重新读取内容；文件不大，20000 字预览足够看清整段堆栈或最近一段运行记录
    LaunchedEffect(selected) {
        val file = selected
        query = ""
        detailText = if (file == null) null else withContext(Dispatchers.IO) { DiagnosticLogger.readPreview(file.file, 20_000) }
    }

    val wide = settingsWide()
    // 手机上：选中详情时物理返回先回列表；大屏分栏时左右两栏同时可见，返回键直接退出整页
    BackHandler(enabled = !wide && selected != null) { selected = null }

    val crashFiles = allFiles.filter { it.crash }
    val runtimeFiles = allFiles.filterNot { it.crash }
    val totalBytes = allFiles.sumOf { it.size }

    fun shareFile(file: DiagnosticLogger.LogFile, subject: String) {
        try {
            context.startActivity(DiagnosticLogger.shareIntent(context, file.file, subject))
        } catch (_: ActivityNotFoundException) {
            AppToast.show(context, "没有找到可以分享的应用")
        }
    }

    fun copyDetail() {
        val text = detailText ?: return
        scope.launch {
            clipboard.setPlainText(text)
            // 详情只读了末尾一段预览，复制的也是这段，别让用户以为复制了整份文件
            AppToast.show(
                context,
                if (text.startsWith("……（前面内容已省略）……")) {
                    "已复制当前预览（文件较长，前面部分已省略；整份请用分享）"
                } else {
                    "已复制到剪贴板"
                },
            )
        }
    }

    fun deleteSelected() {
        val file = selected ?: return
        DiagnosticLogger.delete(file)
        selected = null
        scope.launch {
            delay(300)
            refresh()
            AppToast.show(
                context,
                if (allFiles.any { it.file == file.file }) "删除失败，请重试" else "已删除这份日志",
            )
        }
    }

    fun exportAll() {
        if (exporting) return
        exporting = true
        scope.launch {
            val zip = runCatching {
                withContext(Dispatchers.IO) { DiagnosticLogger.exportZip(context) }
            }.getOrElse { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                exporting = false
                AppToast.show(context, "导出日志失败，请重试")
                return@launch
            }
            exporting = false
            if (zip == null) {
                AppToast.show(context, "没有可导出的日志")
            } else {
                try {
                    context.startActivity(DiagnosticLogger.shareIntent(context, zip, "${AppName}诊断日志"))
                } catch (_: ActivityNotFoundException) {
                    AppToast.show(context, "没有找到可以分享的应用")
                }
            }
        }
    }

    val listPane: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        LogListPane(
            crashFiles = crashFiles,
            runtimeFiles = runtimeFiles,
            selected = selected,
            verbose = verbose,
            categoryMask = categoryMask,
            overlayEnabled = overlayEnabled,
            totalBytes = totalBytes,
            exporting = exporting,
            onVerboseChange = {
                DiagnosticLogSettings.setVerbose(it)
                if (it) scope.launch { delay(1200); refresh() }
            },
            onCategoryChange = { category, enabled -> DiagnosticLogSettings.setCategory(category, enabled) },
            onOverlayEnabledChange = { DiagnosticLogSettings.setOverlayEnabled(it) },
            onSelect = { selected = it },
            onExportAll = ::exportAll,
            onClearAll = { confirmClearAll = true },
        )
    }

    SettingsPage(
        title = if (!wide && selected != null) logDetailTitle(selected!!) else "日志与诊断",
        onBack = { if (!wide && selected != null) selected = null else onBack() },
        intro = if (!wide && selected == null) {
            "闪退抓不到现场、爬虫源不生效又查不出来，都能在这里自己排查。所有内容只留在这台设备上。"
        } else null,
        aside = if (wide) listPane else null,
        bottomBar = if (selected != null) {
            {
                LogDetailActionBar(
                    onShare = { shareFile(selected!!, "${AppName}日志 · ${selected!!.getName()}") },
                    onCopy = ::copyDetail,
                    onDelete = { confirmDeleteSelected = true },
                )
            }
        } else null,
    ) {
        if (wide) {
            if (selected == null) {
                SettingsEmpty(
                    icon = Icons.Rounded.Dns,
                    title = "选择左侧的一条记录",
                    detail = "点击崩溃日志或运行日志条目，即可在这里查看内容、按关键词筛选，或分享给开发者排查。文件较长时只显示末尾一段，整份请用分享。",
                )
            } else {
                LogDetailContent(selected!!, detailText, query) { query = it }
            }
        } else {
            // 日志列表↔详情归「设置页」场景：此前自带 1/3 滑动，设置页关动画时还滑
            val logOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.roundToPx() }
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    AppMotion.scene(
                        AppMotion.sceneStyle(com.github.tvbox.osc.mobile.ui.theme.MotionScene.SETTINGS),
                        forward = targetState != null,
                        systemOffsetPx = logOffsetPx,
                    )
                },
                label = "log_master_detail",
            ) { sel ->
                com.github.tvbox.osc.mobile.ui.wallpaper.TransitionBackdrop(
                    AppMotion.sceneEnabled(com.github.tvbox.osc.mobile.ui.theme.MotionScene.SETTINGS),
                    fill = false,
                ) {
                    if (sel == null) {
                        Column(Modifier.fillMaxWidth()) { listPane(this) }
                    } else {
                        LogDetailContent(sel, detailText, query) { query = it }
                    }
                }
            }
        }
    }

    DialogGlassOverlay {
        AppAlertDialog(
            visible = confirmClearAll,
            onDismissRequest = { confirmClearAll = false },
            title = { Text("清空全部日志？") },
            text = { Text("崩溃日志和运行日志都会被删除，且无法恢复。", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    selected = null
                    DiagnosticLogger.clearAll()
                    scope.launch {
                        delay(300)
                        refresh()
                        AppToast.show(
                            context,
                            if (allFiles.isEmpty()) "已清空全部日志" else "还有日志没删掉，请重试",
                        )
                    }
                }) { Text("清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("取消") } },
        )
    }

    DialogGlassOverlay {
        AppAlertDialog(
            visible = confirmDeleteSelected,
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("删除这份日志？") },
            text = { Text("删除后无法恢复，分享前请确认是否还需要它。", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(onClick = { confirmDeleteSelected = false; deleteSelected() }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text("取消") } },
        )
    }
}

private fun logDetailTitle(file: DiagnosticLogger.LogFile): String = if (file.crash) "崩溃日志详情" else "运行日志详情"

// ---------------------------------------------------------------- 列表（主栏）

@Composable
private fun LogListPane(
    crashFiles: List<DiagnosticLogger.LogFile>,
    runtimeFiles: List<DiagnosticLogger.LogFile>,
    selected: DiagnosticLogger.LogFile?,
    verbose: Boolean,
    categoryMask: Int,
    overlayEnabled: Boolean,
    totalBytes: Long,
    exporting: Boolean,
    onVerboseChange: (Boolean) -> Unit,
    onCategoryChange: (Int, Boolean) -> Unit,
    onOverlayEnabledChange: (Boolean) -> Unit,
    onSelect: (DiagnosticLogger.LogFile) -> Unit,
    onExportAll: () -> Unit,
    onClearAll: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        LogStatusCallout(crashCount = crashFiles.size, totalBytes = totalBytes)

        SettingsGroup(
            title = "导出与清理",
            footer = if (totalBytes > 0) {
                "日志共 ${formatBytes(totalBytes)}。所有日志只保存在这台设备上，不会自动上传；导出或分享前请自行确认接收方。"
            } else {
                "所有日志只保存在这台设备上，不会自动上传；导出或分享前请自行确认接收方。"
            },
        ) {
            SettingsBlock(divider = false) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsPrimaryButton(
                        modifier = Modifier.weight(1.4f),
                        text = if (totalBytes <= 0) "暂无日志可导出" else "导出全部日志",
                        icon = Icons.Rounded.Share,
                        enabled = totalBytes > 0 && !exporting,
                        loading = exporting,
                        onClick = onExportAll,
                    )
                    SettingsSecondaryButton(
                        modifier = Modifier.weight(1f),
                        text = "清空全部",
                        danger = true,
                        icon = Icons.Rounded.DeleteForever,
                        enabled = totalBytes > 0,
                        onClick = onClearAll,
                    )
                }
            }
        }

        SettingsGroup(
            title = "崩溃日志",
            footer = "应用意外退出时自动生成，不需要手动打开任何开关。最多保留最近 20 份，自动清理 14 天前的旧记录。",
        ) {
            if (crashFiles.isEmpty()) {
                // 没记录时紧凑一行，不占大块空状态
                SettingsBlock(divider = false) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = SettingsTint.Green,
                            modifier = Modifier.size(AppIcon.Sm),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "最近没有崩溃记录",
                                fontSize = AppType.Title,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "发生意外退出时会自动出现在这里",
                                fontSize = AppType.BodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                crashFiles.forEachIndexed { index, file ->
                    SelectableLogRow(
                        title = "崩溃于 ${RowTimeFormat.format(Date(file.lastModified))}",
                        subtitle = file.name,
                        value = formatBytes(file.size),
                        icon = Icons.Rounded.BugReport,
                        iconColor = SettingsTint.Red,
                        selected = selected == file,
                        divider = index < crashFiles.lastIndex,
                        onClick = { onSelect(file) },
                    )
                }
            }
        }

        SettingsGroup(
            title = "运行日志（排查爬虫源 / 接口问题）",
            footer = "默认全关，按问题打开对应分类：先开总开关，再开分类——播放问题开播放，加载慢/连不上开网络，列表详情不对开站源。错误始终记录，关分类不会丢报错。排查完成建议关总开关。",
        ) {
            SettingsSwitchRow(
                icon = Icons.Rounded.Terminal,
                iconColor = SettingsTint.Indigo,
                title = "记录详细运行日志",
                subtitle = when {
                    !verbose -> "未开启"
                    categoryMask == 0 -> "总开关已开，还没开分类（错误仍会记录）"
                    else -> "正在记录（已开 ${Integer.bitCount(categoryMask)} 类）"
                },
                checked = verbose,
                divider = true,
                onCheckedChange = onVerboseChange,
            )
            val categories = listOf(
                Triple(DiagnosticLogger.CAT_PLAYBACK, Icons.Rounded.PlayArrow, "播放日志" to "起播、切集、播放地址"),
                Triple(DiagnosticLogger.CAT_NETWORK, Icons.Rounded.Wifi, "网络日志" to "请求失败、DNS、连接问题"),
                Triple(DiagnosticLogger.CAT_SOURCE, Icons.Rounded.Dns, "站源日志" to "分类、列表、详情、搜索返回"),
                Triple(DiagnosticLogger.CAT_UI, Icons.Rounded.Dashboard, "界面日志" to "页面与悬浮窗相关"),
                Triple(DiagnosticLogger.CAT_OTHER, Icons.Rounded.MoreHoriz, "其他日志" to "归不了类的记录"),
            )
            categories.forEachIndexed { index, (category, icon, texts) ->
                SettingsSwitchRow(
                    icon = icon,
                    iconColor = SettingsTint.Indigo,
                    title = texts.first,
                    subtitle = texts.second,
                    checked = categoryMask and (1 shl category) != 0,
                    enabled = verbose,
                    divider = index < categories.lastIndex || runtimeFiles.isNotEmpty(),
                    onCheckedChange = { onCategoryChange(category, it) },
                )
            }
            runtimeFiles.forEachIndexed { index, file ->
                SelectableLogRow(
                    title = "运行日志",
                    subtitle = "${file.name} · 最近写入 ${RowTimeFormat.format(Date(file.lastModified))}",
                    value = formatBytes(file.size),
                    icon = Icons.Rounded.Terminal,
                    iconColor = SettingsTint.Indigo,
                    selected = selected == file,
                    divider = index < runtimeFiles.lastIndex,
                    onClick = { onSelect(file) },
                )
            }
        }

        SettingsGroup(
            title = "悬浮实时日志",
            footer = "开启后一个可拖动的悬浮球会常驻在 App 最上层（设置页之外的任何页面都能看到），点开就是一个按来源分类、实时滚动的日志小窗，边操作边看，不用来回切换到这个设置页。",
        ) {
            SettingsSwitchRow(
                icon = Icons.Rounded.PictureInPictureAlt,
                iconColor = SettingsTint.Purple,
                title = "悬浮实时日志",
                subtitle = if (overlayEnabled) "悬浮球已显示" else "未开启",
                checked = overlayEnabled,
                divider = false,
                onCheckedChange = onOverlayEnabledChange,
            )
        }

    }
}

/** 顶部状态条：运行稳定 / 发现 N 次崩溃，一眼看出要不要紧张 */
@Composable
private fun LogStatusCallout(crashCount: Int, totalBytes: Long) {
    val scheme = MaterialTheme.colorScheme
    val stable = crashCount == 0
    val tint = if (stable) SettingsTint.Green else SettingsTint.Red
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(tint.copy(alpha = 0.10f))
            .border(AppStroke, tint.copy(alpha = 0.22f), RoundedCornerShape(AppRadius.Md))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsIconTile(if (stable) Icons.Rounded.Shield else Icons.Rounded.ErrorOutline, tint, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (stable) "运行稳定" else "发现 $crashCount 次崩溃记录",
                fontSize = AppType.Title,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (stable) "最近没有异常退出，日志共占用 ${formatBytes(totalBytes)}"
                else "点击下方记录查看完整堆栈，日志共占用 ${formatBytes(totalBytes)}",
                fontSize = AppType.BodySmall,
                lineHeight = 16.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/** 可选中的列表行：选中态左侧有强调色色条、标题变色，与详情栏的焦点呼应 */
@Composable
private fun SelectableLogRow(
    title: String,
    subtitle: String,
    value: String,
    icon: ImageVector,
    iconColor: Color,
    selected: Boolean,
    divider: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) accent.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (selected) accent else Color.Transparent),
        )
        Spacer(Modifier.width(12.dp))
        SettingsIconTile(icon, iconColor)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).heightIn(min = 62.dp), contentAlignment = Alignment.CenterStart) {
            Row(
                Modifier.fillMaxWidth().padding(end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        title,
                        fontSize = AppType.Title,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) accent else scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(value, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.size(AppIcon.Sm),
                )
            }
            if (divider) {
                HorizontalDivider(
                    thickness = AppStroke,
                    color = scheme.onSurface.copy(alpha = 0.09f),
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 详情（副栏 / 详情页）

private data class ParsedCrash(val header: List<Pair<String, String>>, val stack: String)

private fun parseCrashReport(raw: String): ParsedCrash {
    val headerPart = raw.substringBefore(CRASH_SEPARATOR)
    val stackPart = raw.substringAfter(CRASH_SEPARATOR, missingDelimiterValue = raw)
    val header = headerPart.lineSequence().mapNotNull { line ->
        val idx = line.indexOf(": ")
        if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 2).trim()
    }.toList()
    return ParsedCrash(header, stackPart.ifBlank { headerPart })
}

private fun iconForHeaderLabel(label: String): ImageVector = when {
    label.contains("时间") -> Icons.Rounded.History
    label.contains("设备") -> Icons.Rounded.PhoneAndroid
    label.contains("系统") -> Icons.Rounded.Android
    label.contains("内存") -> Icons.Rounded.Memory
    label.contains("线程") -> Icons.Rounded.Dns
    label.contains("ABI") -> Icons.Rounded.Memory
    label.contains("版本") || label.contains("包名") -> Icons.Rounded.Info
    else -> Icons.Rounded.FiberManualRecord
}

@Composable
private fun LogDetailContent(
    file: DiagnosticLogger.LogFile,
    rawText: String?,
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        DetailHeaderCard(file)
        when {
            rawText == null -> {
                Box(Modifier.fillMaxWidth().padding(vertical = 56.dp), contentAlignment = Alignment.Center) {
                    com.github.tvbox.osc.mobile.ui.AppLoading()
                }
            }
            file.crash -> {
                val parsed = remember(rawText) { parseCrashReport(rawText) }
                SettingsGroupTitle("设备与运行信息")
                InfoGrid(parsed.header)
                Spacer(Modifier.height(4.dp))
                SettingsGroupTitle("异常堆栈")
                CodeBlock(parsed.stack, query = "")
            }
            else -> {
                val lines = remember(rawText) { rawText.lineSequence().filter { it.isNotBlank() }.toList() }
                val filtered = remember(lines, query) {
                    if (query.isBlank()) lines else lines.filter { it.contains(query, ignoreCase = true) }
                }
                SettingsGroupTitle("筛选运行日志")
                SettingsTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = "按关键词筛选，例如接口域名或源名称",
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            androidx.compose.material3.IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "清除筛选")
                            }
                        }
                    } else null,
                )
                if (query.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "命中 ${filtered.size} / ${lines.size} 行",
                        fontSize = AppType.BodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    SettingsEmpty(icon = Icons.Rounded.Search, title = "没有匹配的内容", detail = "换个关键词再试试")
                } else {
                    val entries = remember(filtered) { filtered.map(::parseRuntimeEntry) }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // 不用 raw 做 key：同一毫秒的相同日志行会重复，key 撞了直接闪退
                        entries.forEach { entry -> RuntimeEntryRow(entry, query) }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 详情页头部：图标 + 类型徽章 + 文件名/时间/大小一行摘要 */
@Composable
private fun DetailHeaderCard(file: DiagnosticLogger.LogFile) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (file.crash) SettingsTint.Red else SettingsTint.Indigo
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        SettingsIconTile(if (file.crash) Icons.Rounded.BugReport else Icons.Rounded.Terminal, tint, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (file.crash) "崩溃日志" else "运行日志", fontSize = AppType.Headline, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                Spacer(Modifier.width(8.dp))
                SettingsBadge(if (file.crash) "CRASH" else "RUNTIME", color = tint)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "${FullTimeFormat.format(Date(file.lastModified))} · ${formatBytes(file.size)} · ${file.name}",
                fontSize = AppType.BodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 崩溃信息的键值网格：时间 / 版本 / 设备 / 系统 / 内存 / 线程，每项配一个小图标 */
@Composable
private fun InfoGrid(items: List<Pair<String, String>>) {
    if (items.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    SettingsSurface {
        Column(Modifier.padding(horizontal = 16.dp)) {
            items.forEachIndexed { index, (label, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        iconForHeaderLabel(label),
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(AppIcon.Sm).padding(top = 1.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(label, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                    Text(value, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = scheme.onSurface, modifier = Modifier.weight(1f))
                }
                if (index < items.lastIndex) SettingsDivider(inset = false)
            }
        }
    }
}

/** 等宽字体代码块：可横向滚动看长行，可框选复制；query 非空时命中的关键词会高亮 */
@Composable
private fun CodeBlock(text: String, query: String) {
    val scheme = MaterialTheme.colorScheme
    val content = remember(text, query) { if (query.isBlank()) AnnotatedString(text) else highlightMatches(text, query) }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.onSurface.copy(alpha = 0.045f))
            .border(AppStroke, scheme.outlineVariant.copy(alpha = AppDividerAlpha), RoundedCornerShape(AppRadius.Md)),
    ) {
        SelectionContainer {
            Text(
                text = content,
                fontFamily = FontFamily.Monospace,
                fontSize = AppType.BodySmall,
                lineHeight = 18.sp,
                color = scheme.onSurface,
                modifier = Modifier
                    .padding(12.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- 运行日志条目（单行可展开卡片）

internal data class RuntimeEntry(val time: String, val tag: String?, val message: String, val raw: String)

/** 匹配 DiagnosticLogger 写入运行日志的行格式："MM-dd HH:mm:ss.SSS [tag] message" 或无 tag 时 "MM-dd HH:mm:ss.SSS message" */
private val RuntimeLinePattern = Regex("""^(\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3})(?: \[([^]]*)])? (.*)$""")

internal fun parseRuntimeEntry(line: String): RuntimeEntry {
    val match = RuntimeLinePattern.matchEntire(line)
    return if (match != null) {
        val (time, tag, message) = match.destructured
        RuntimeEntry(time, tag.ifBlank { null }, message, line)
    } else {
        RuntimeEntry("", null, line, line)
    }
}

/** 来源标签的配色：同一个 tag（list / sort / detail / parse…）每次都落在同一个颜色上，扫一眼就能分组 */
private val RuntimeTagPalette = listOf(
    SettingsTint.Blue, SettingsTint.Teal, SettingsTint.Purple, SettingsTint.Orange,
    SettingsTint.Green, SettingsTint.Pink, SettingsTint.Indigo, SettingsTint.Cyan,
)

internal fun tagColor(tag: String): Color {
    val hash = tag.fold(7) { acc, c -> acc * 31 + c.code }
    val index = ((hash % RuntimeTagPalette.size) + RuntimeTagPalette.size) % RuntimeTagPalette.size
    return RuntimeTagPalette[index]
}

/** 消息里如果带了一段完整 JSON（接口原文常见），解析出来按 2 格缩进重新排版；不是合法 JSON 就返回 null，不影响原文显示 */
private fun prettyJsonSuffix(message: String): String? {
    val start = message.indexOfFirst { it == '{' || it == '[' }
    if (start < 0) return null
    val candidate = message.substring(start).trim()
    if (candidate.length < 2) return null
    return runCatching {
        when (candidate.first()) {
            '{' -> JSONObject(candidate).toString(2)
            '[' -> JSONArray(candidate).toString(2)
            else -> null
        }
    }.getOrNull()
}

/**
 * 单条运行日志：时间 + 来源徽章一行，消息正文默认折叠到 4 行并自动换行（不再是一条横向拉不到头的长条），
 * 超出时给"展开全部"；展开后如果消息里带着一整段 JSON，会在下面再补一块格式化好的版本，方便看字段结构。
 */
@Composable
private fun RuntimeEntryRow(entry: RuntimeEntry, query: String) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    var overflowing by remember { mutableStateOf(false) }
    val highlighted = remember(entry.message, query) {
        if (query.isBlank()) AnnotatedString(entry.message) else highlightMatches(entry.message, query)
    }
    val pretty = remember(entry.message) { prettyJsonSuffix(entry.message) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.onSurface.copy(alpha = 0.035f))
            .border(AppStroke, scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle), RoundedCornerShape(AppRadius.Md))
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(entry.time, fontSize = AppType.Caption, fontFamily = FontFamily.Monospace, color = scheme.onSurfaceVariant)
            entry.tag?.let { tag ->
                Spacer(Modifier.width(8.dp))
                SettingsBadge(tag, color = tagColor(tag))
            }
        }
        Spacer(Modifier.height(4.dp))
        SelectionContainer {
            Text(
                text = highlighted,
                fontFamily = FontFamily.Monospace,
                fontSize = AppType.BodySmall,
                lineHeight = 17.sp,
                color = scheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result -> if (!expanded) overflowing = result.hasVisualOverflow },
            )
        }
        if (overflowing || expanded) {
            Spacer(Modifier.height(4.dp))
            Text(
                if (expanded) "收起" else "展开全部",
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.Medium,
                color = settingsAccent(),
                modifier = Modifier
                    .clip(RoundedCornerShape(AppRadius.Sm))
                    .clickable { expanded = !expanded }
                    .heightIn(min = 40.dp)
                    .padding(horizontal = 4.dp, vertical = 10.dp),
            )
        }
        if (expanded && pretty != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Dns, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
                Text("JSON 内容已格式化", fontSize = AppType.Caption, color = scheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            val prettyHighlighted = remember(pretty, query) {
                if (query.isBlank()) AnnotatedString(pretty) else highlightMatches(pretty, query)
            }
            SelectionContainer {
                Text(
                    text = prettyHighlighted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = AppType.BodySmall,
                    lineHeight = 17.sp,
                    color = scheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadius.Sm))
                        .background(scheme.onSurface.copy(alpha = 0.04f))
                        .padding(8.dp),
                )
            }
        }
    }
}

private fun highlightMatches(text: String, query: String): AnnotatedString = buildAnnotatedString {
    var rest = text
    while (rest.isNotEmpty()) {
        val idx = rest.indexOf(query, ignoreCase = true)
        if (idx < 0) {
            append(rest)
            break
        }
        append(rest.substring(0, idx))
        withStyle(SpanStyle(background = Color(0xFFFFC94A).copy(alpha = 0.55f), fontWeight = FontWeight.SemiBold)) {
            append(rest.substring(idx, idx + query.length))
        }
        rest = rest.substring(idx + query.length)
    }
}

/** 详情页底部操作条：复制 / 删除 / 分享，取代原来挤在弹窗里的两个按钮 */
@Composable
private fun LogDetailActionBar(onShare: () -> Unit, onCopy: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsSecondaryButton(text = "复制", icon = Icons.Rounded.ContentCopy, modifier = Modifier.weight(1f), onClick = onCopy)
        SettingsSecondaryButton(text = "删除", icon = Icons.Rounded.DeleteForever, danger = true, modifier = Modifier.weight(1f), onClick = onDelete)
        Box(Modifier.weight(1.3f)) { SettingsPrimaryButton(text = "分享", onClick = onShare) }
    }
}
