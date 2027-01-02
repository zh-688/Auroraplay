package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.rememberOpenEpoch
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained
import com.github.tvbox.osc.mobile.ui.AppToast

import androidx.compose.animation.AnimatedVisibility
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.cache.CacheCategory
import com.github.tvbox.osc.mobile.cache.CacheCenter
import com.github.tvbox.osc.mobile.cache.CacheKind
import com.github.tvbox.osc.mobile.cache.CachePrefs
import com.github.tvbox.osc.mobile.cache.CacheReport
import com.github.tvbox.osc.mobile.cache.CacheStats
import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.readableWidth
import com.github.tvbox.osc.mobile.ui.adaptive.windowLayout
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/*
 * 存储与缓存：一屏看清缓存占了多少、各自是什么、清了会怎样，以及缓存到底帮了多少忙。
 *
 * 两套布局，同一套组件：
 * - 竖屏（手机、竖放平板）：单列。概览卡（环形图 + 图例 + 设备存储 + 一键清理）→ 首页与快照 → 缓存上限 → 清理与维护 → 分类明细。
 * - 宽屏（平板横放、折叠屏展开、手机横放 ≥720dp）：左右分栏、各自滚动。
 *   左栏是固定的「存储概览」控制台，右栏是首页与快照、缓存上限、清理与维护和两列分类卡片。
 */

private class KindLook(val title: String, val detail: String, val icon: ImageVector, val color: Color, val consequence: String)

private fun lookOf(kind: CacheKind): KindLook = when (kind) {
    CacheKind.Image -> KindLook("图片", "海报、剧照、头像和站源图标", Icons.Rounded.Image, Color(0xFF14B8A6),
        "图片会在下次显示时重新下载。")
    CacheKind.Video -> KindLook("视频", "播放时落盘的分片，拖回已播位置可直接读", Icons.Rounded.Movie, Color(0xFFF97316),
        "已缓存分片会删除，下次播放重新下载。")
    CacheKind.Home -> KindLook("首页快照", "冷启动先显示的分类和列表", Icons.Rounded.Bolt, Color(0xFF8B5CF6),
        "下次冷启动要等接口返回才显示首页。")
    CacheKind.Detail -> KindLook("详情缓存", "详情页的简介、线路和选集（磁盘）", Icons.Rounded.Bolt, Color(0xFF14B8A6),
        "下次进详情要重新请求，内存缓存不受影响。")
    CacheKind.Spider -> KindLook("爬虫包", when { com.github.tvbox.osc.mobile.PyOnly -> "py 源脚本"; com.github.tvbox.osc.mobile.NoPy -> "jar / js 源脚本"; else -> "jar / py / js 源脚本" }, Icons.Rounded.Extension, Color(0xFFF59E0B),
        "源脚本会重新下载，首页随后重新加载。")
    CacheKind.Network -> KindLook("网络请求", "接口响应和内置网页缓存", Icons.Rounded.Public, Color(0xFF6366F1),
        "接口和网页需要重新请求，可能稍慢一次。")
    CacheKind.Temp -> KindLook("临时文件", "字幕、下载与备份残留", Icons.Rounded.Folder, Color(0xFF94A3B8),
        "都是可以放心删的残留。")
    CacheKind.Wallpaper -> KindLook("壁纸", "正在用和历史壁纸，在壁纸设置里管理", Icons.Rounded.Wallpaper, Color(0xFFEC4899), "")
    CacheKind.UserFiles -> KindLook("字体与图标", "弹幕字体、导航图标和诊断日志，只统计不清", Icons.Rounded.Folder, Color(0xFF0EA5E9), "")
}

/** 宽屏内容最大宽度：超宽屏（大平板、外接显示器）不再无限拉开，两栏居中 */
private val WideMaxWidth = SettingsWideWidth

/** 页面要用到的一次扫描结果 */
private class CacheUi(
    val report: CacheReport?,
    val stats: CacheStats.Totals?,
    /** 正在跑的清理：smart / custom / 某个类别名 */
    val busy: String?,
)

@Composable
fun CacheManageScreen(onBack: () -> Unit, onSpiderCleared: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<CacheReport?>(null) }
    var stats by remember { mutableStateOf<CacheStats.Totals?>(null) }
    /** 正在跑的清理：smart / custom / 某个类别名 */
    var busy by remember { mutableStateOf<String?>(null) }
    var confirmKind by remember { mutableStateOf<CacheKind?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }

    suspend fun rescan() {
        try {
            report = CacheCenter.scan(context)
            stats = withContext(Dispatchers.IO) { CacheStats.snapshot() }
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (_: Exception) {
            AppToast.show(context, "扫描缓存失败，点右上角可重试")
        }
    }
    LaunchedEffect(Unit) { rescan() }

    fun runClean(label: String, block: suspend () -> Pair<Long, Boolean>) {
        if (busy != null) return
        busy = label
        scope.launch {
            val result = runCatching { block() }
            val (freed, reload) = result.getOrDefault(0L to false)
            // 失败别报「已经很干净了」，也别覆盖上次清理记录；没释放出空间同样不记。
            if (result.isSuccess && freed > 0) {
                withContext(Dispatchers.IO) {
                    CachePrefs.lastCleanAt = System.currentTimeMillis()
                    CachePrefs.lastCleanBytes = freed
                }
            }
            rescan()
            busy = null
            AppToast.show(
                context,
                when {
                    result.isFailure -> "清理失败，请重试"
                    freed > 0 -> "已释放 ${formatBytes(freed)}"
                    else -> "已经很干净了"
                },
            )
            if (reload) onSpiderCleared()
        }
    }

    val ui = CacheUi(report, stats, busy)
    val onSmart: () -> Unit = { runClean("smart") { CacheCenter.smartClean(context) to false } }
    val onCustom: () -> Unit = { pickerOpen = true }
    val onClear: (CacheKind) -> Unit = { confirmKind = it }

    val layout = windowLayout()
    // 横屏且够宽（平板横放、折叠屏展开、手机横放）或者本身就很宽（大平板竖放）时走左右分栏
    val wide = layout.widthDp >= com.github.tvbox.osc.mobile.ui.theme.AppBreakpoint.SettingsHub &&
        (layout.landscape || layout.widthDp >= com.github.tvbox.osc.mobile.ui.theme.AppBreakpoint.Expanded)

    Column(Modifier.fillMaxSize().horizontalSafePadding()) {
        Box(Modifier.readableWidth(if (wide) WideMaxWidth else com.github.tvbox.osc.mobile.ui.adaptive.ReadableWidth)) {
            SettingsTopBar(
                title = "存储与缓存",
                onBack = onBack,
                actions = {
                    SettingsTopIcon(Icons.Rounded.Refresh, "重新扫描") {
                        if (busy == null) scope.launch { report = null; rescan() }
                    }
                },
            )
        }
        if (wide) {
            WideBody(ui, shortHeight = layout.shortHeight, onSmart = onSmart, onCustom = onCustom, onClear = onClear)
        } else {
            CompactBody(ui, onSmart = onSmart, onCustom = onCustom, onClear = onClear)
        }
    }

    val kind = rememberRetained(confirmKind)
    if (kind != null) {
        val look = lookOf(kind)
        val size = report?.of(kind)?.bytes ?: 0L
        DialogGlassOverlay {
            val scheme = MaterialTheme.colorScheme
            AppAlertDialog(
                visible = confirmKind != null,
                onDismissRequest = { confirmKind = null },
                icon = { SettingsIconTile(look.icon, look.color, 40.dp) },
                title = { Text("清理${look.title}？", color = scheme.onSurface) },
                text = {
                    Column {
                        Text("将释放 ${formatBytes(size)}。${look.consequence}", color = scheme.onSurfaceVariant, fontSize = AppType.Body, lineHeight = 20.sp)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmKind = null
                        runClean(kind.name) {
                            CacheCenter.clear(context, setOf(kind)).let { it.freed to it.reloadHome }
                        }
                    }) { Text("清理", color = scheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmKind = null }) { Text("取消") } },
            )
        }
    }

    val candidates = report?.categories.orEmpty().filter { !it.kind.protected && it.bytes > 0 }
    // 默认勾选不需要重新下载就能恢复的；爬虫包清了首页要重载，让用户自己决定
    val epoch = rememberOpenEpoch(pickerOpen)
    var picked by remember(epoch) { mutableStateOf(candidates.map { it.kind }.filter { it != CacheKind.Spider && it != CacheKind.Home }.toSet()) }
    DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
        val total = candidates.filter { it.kind in picked }.sumOf { it.bytes }
        AppAlertDialog(
            visible = pickerOpen,
            onDismissRequest = { pickerOpen = false },
            title = { Text("自选清理", color = scheme.onSurface) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    if (candidates.isEmpty()) {
                        Text("没有可以清理的缓存。", color = scheme.onSurfaceVariant)
                    }
                    candidates.forEach { category ->
                        val look = lookOf(category.kind)
                        val checked = category.kind in picked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadius.Md))
                                .clickable { picked = if (checked) picked - category.kind else picked + category.kind }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { picked = if (it) picked + category.kind else picked - category.kind },
                                colors = CheckboxDefaults.colors(checkedColor = look.color),
                            )
                            Box(Modifier.size(8.dp).clip(CircleShape).background(look.color))
                            Spacer(Modifier.width(8.dp))
                            Text(look.title, fontSize = AppType.Title, color = scheme.onSurface, modifier = Modifier.weight(1f))
                            Text(formatBytes(category.bytes), fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
                        }
                    }
                    AnimatedVisibility(CacheKind.Spider in picked, enter = fadeIn(AppMotion.spec()), exit = fadeOut(AppMotion.spec())) {
                        Text(
                            "爬虫包清理后会重新下载，首页随后重新加载。",
                            fontSize = AppType.BodySmall,
                            color = scheme.error,
                            modifier = Modifier.padding(start = 12.dp, top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = picked.isNotEmpty(),
                    onClick = {
                        pickerOpen = false
                        val kinds = picked
                        runClean("custom") { CacheCenter.clear(context, kinds).let { it.freed to it.reloadHome } }
                    },
                ) { Text(if (picked.isEmpty()) "清理" else "清理 ${formatBytes(total)}", color = scheme.error) }
            },
            dismissButton = { TextButton(onClick = { pickerOpen = false }) { Text("取消") } },
        )
    }
}

// ---------------------------------------------------------------- 布局

/** 竖屏：单列，宽度上限沿用设置页的 720dp 阅读宽度 */
@Composable
private fun CompactBody(ui: CacheUi, onSmart: () -> Unit, onCustom: () -> Unit, onClear: (CacheKind) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .readableWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
    ) {
        OverviewHero(ui, wide = false, shortHeight = false, onSmart = onSmart, onCustom = onCustom)

        SectionHeader("首页与快照", "打开先看什么、多久换新")
        HomeSnapshotPanel(ui)

        SectionHeader("缓存上限", "最多占多大，超出先淘汰最久没用的")
        CacheLimitsPanel(ui.report)

        SectionHeader("清理与维护", "什么能放心删、什么不动")
        MaintainPanel()

        SectionHeader("分类明细", categoryMeta(ui.report))
        CategoryList(ui, onClear)

        CacheFootnote()
    }
}

/**
 * 宽屏：左栏「存储概览」控制台，右栏明细；两栏各自滚动，左栏的清理按钮始终在手边。
 * 右栏够宽时分类排两列卡片、策略并排两块。
 */
@Composable
private fun WideBody(
    ui: CacheUi,
    shortHeight: Boolean,
    onSmart: () -> Unit,
    onCustom: () -> Unit,
    onClear: (CacheKind) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().readableWidth(WideMaxWidth)) {
        val hPad = if (maxWidth >= com.github.tvbox.osc.mobile.ui.theme.AppBreakpoint.Large.dp) 28.dp else 16.dp
        val gap = if (maxWidth >= com.github.tvbox.osc.mobile.ui.theme.AppBreakpoint.Large.dp) 24.dp else 16.dp
        val side = (maxWidth * 0.34f).coerceIn(320.dp, 420.dp)
        val main = maxWidth - side - gap - hPad * 2
        Row(
            Modifier.fillMaxSize().padding(horizontal = hPad),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            Column(
                Modifier
                    .width(side)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(top = 8.dp, bottom = 28.dp),
            ) {
                OverviewHero(ui, wide = true, shortHeight = shortHeight, onSmart = onSmart, onCustom = onCustom)
                CacheFootnote()
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
            ) {
                SectionHeader("首页与快照", "打开先看什么、多久换新", first = true)
                HomeSnapshotPanel(ui)

                SectionHeader("缓存上限", "最多占多大，超出先淘汰最久没用的")
                CacheLimitsPanel(ui.report)

                SectionHeader("清理与维护", "什么能放心删、什么不动")
                MaintainPanel()

                SectionHeader("分类明细", categoryMeta(ui.report))
                CategoryGrid(ui, columns = if (main >= 560.dp) 2 else 1, onClear = onClear)
            }
        }
    }
}

/** 分区标题：比设置页的灰色小标题更醒目，右侧带一句说明 */
@Composable
private fun SectionHeader(title: String, meta: String? = null, first: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = if (first) 8.dp else 28.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            title,
            fontSize = AppType.Headline,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
        )
        if (meta != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                meta,
                fontSize = AppType.BodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(bottom = 2.dp),
            )
        }
    }
}

private fun categoryMeta(report: CacheReport?): String = when (report) {
    null -> "正在扫描…"
    else -> "${report.categories.count { it.bytes > 0 }} 类有内容 · 共 ${formatBytes(report.total)}"
}

@Composable
private fun CacheFootnote() {
    SettingsFootnote(
        "缓存只存在这台设备上。首页快照只存分类和列表文字、不存图片；" +
            "智能清理只删过期快照和临时残留，不动图片、视频、源脚本和壁纸。",
    )
}

// ---------------------------------------------------------------- 概览

@Composable
private fun OverviewHero(
    ui: CacheUi,
    wide: Boolean,
    shortHeight: Boolean,
    onSmart: () -> Unit,
    onCustom: () -> Unit,
) {
    val accent = settingsAccent()
    val report = ui.report
    // 壁纸上强调色就是文字色，光晕压淡一些，不然整块发灰
    val glow = if (settingsOnWallpaper()) 0.06f else 0.14f
    SettingsSurface {
        Column(
            Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            listOf(accent.copy(alpha = glow), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.55f,
                        ),
                    )
                    drawRect(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = glow), Color.Transparent),
                            center = Offset(size.width, 0f),
                            radius = size.width * 0.9f,
                        ),
                    )
                }
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            HeroHeader(report)
            Spacer(Modifier.height(if (wide) 20.dp else 16.dp))
            if (wide) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    StorageDonut(
                        report,
                        diameter = if (shortHeight) 156.dp else 204.dp,
                        stroke = if (shortHeight) 14.dp else 18.dp,
                        numberSize = if (shortHeight) 30.sp else 38.sp,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Legend(report, columns = 2)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StorageDonut(report, diameter = 136.dp, stroke = 13.dp, numberSize = 28.sp)
                    Spacer(Modifier.width(16.dp))
                    Legend(report, columns = 1, limit = 5, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(20.dp))
            DeviceStorageBar(report)
            Spacer(Modifier.height(16.dp))
            ReclaimCallout(report)
            Spacer(Modifier.height(16.dp))
            HeroActions(report, ui.busy, onSmart, onCustom)
            Spacer(Modifier.height(12.dp))
            LastCleanLine(report)
        }
    }
}

@Composable
private fun HeroHeader(report: CacheReport?) {
    val scheme = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                "存储概览",
                fontSize = AppType.Title,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (report == null) "正在扫描本机缓存…" else "扫描于 ${relativeTime(report.scannedAt)}",
                fontSize = AppType.Caption,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        StatusPill(report)
    }
}

/** 右上角状态：扫描中 / 可释放多少 / 状态良好 */
@Composable
private fun StatusPill(report: CacheReport?) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    val label: String
    val color: Color
    when {
        report == null -> { label = "扫描中"; color = scheme.onSurfaceVariant }
        report.reclaimable > 0 -> { label = "可释放 ${formatBytes(report.reclaimable)}"; color = accent }
        else -> { label = "状态良好"; color = SettingsTint.Green }
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(AppRadius.Pill))
            .background(color.copy(alpha = 0.13f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (report == null) {
            CircularProgressIndicator(Modifier.size(10.dp), strokeWidth = 1.5.dp, color = color)
        } else {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

/** 环形占用图：按类别分段、段间留缝，扫描完从 12 点方向顺时针展开；中间是总量 */
@Composable
private fun StorageDonut(report: CacheReport?, diameter: Dp, stroke: Dp, numberSize: TextUnit) {
    val scheme = MaterialTheme.colorScheme
    val track = scheme.onSurface.copy(alpha = 0.07f)
    val reveal by animateFloatAsState(
        targetValue = if (report == null) 0f else 1f,
        animationSpec = AppMotion.slowSpec(),
        label = "donutReveal",
    )
    val segments = remember(report) {
        report?.categories?.filter { it.bytes > 0 }?.sortedByDescending { it.bytes }.orEmpty()
    }
    val total = report?.total?.coerceAtLeast(1L) ?: 1L
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val topLeft = Offset(s / 2, s / 2)
            val arcSize = Size(size.width - s, size.height - s)
            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(s),
            )
            val gap = if (segments.size > 1) 2.4f else 0f
            val usable = 360f - gap * segments.size
            val limit = -90f + 360f * reveal
            var start = -90f
            segments.forEach { category ->
                val sweep = (category.bytes.toFloat() / total * usable).coerceAtLeast(0.8f)
                val end = minOf(start + sweep, limit)
                if (end > start) {
                    val base = lookOf(category.kind).color
                    drawArc(
                        color = if (category.kind.protected) base.copy(alpha = 0.45f) else base,
                        startAngle = start,
                        sweepAngle = end - start,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(s, cap = StrokeCap.Butt),
                    )
                }
                start += sweep + gap
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("缓存占用", fontSize = AppType.Caption, color = scheme.onSurfaceVariant)
            AnimatedBytes(report?.total, numberSize, scheme.onSurface, scheme.onSurfaceVariant)
            Text(
                if (report == null) " " else "${segments.size} 类",
                fontSize = AppType.Caption,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/** 大号数字：数值滚动过去，单位跟着换 */
@Composable
private fun AnimatedBytes(bytes: Long?, numberSize: TextUnit, color: Color, unitColor: Color) {
    val animated by animateFloatAsState(
        targetValue = (bytes ?: 0L).toFloat(),
        animationSpec = AppMotion.slowSpec(),
        label = "cacheTotal",
    )
    val (number, unit) = splitBytes(animated.toLong())
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            if (bytes == null) "——" else number,
            fontSize = numberSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-1).sp,
            color = color,
            maxLines = 1,
            style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = tabularFontFeature()),
        )
        Spacer(Modifier.width(3.dp))
        Text(
            unit,
            fontSize = numberSize * 0.42f,
            fontWeight = FontWeight.SemiBold,
            color = unitColor,
            maxLines = 1,
            modifier = Modifier.padding(bottom = (numberSize.value * 0.2f).dp),
        )
    }
}

private class LegendEntry(val title: String, val color: Color, val bytes: Long)

/** 图例：按占用从大到小；[limit] 超出的合并成「其他」 */
@Composable
private fun Legend(report: CacheReport?, columns: Int, modifier: Modifier = Modifier, limit: Int? = null) {
    val scheme = MaterialTheme.colorScheme
    if (report == null) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(if (columns == 1) 4 else 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(columns) { PulseBox(Modifier.weight(1f).height(14.dp)) }
                }
            }
        }
        return
    }
    val sorted = report.categories.filter { it.bytes > 0 }.sortedByDescending { it.bytes }
    if (sorted.isEmpty()) {
        Text("一点缓存都没有", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, modifier = modifier)
        return
    }
    val entries = sorted.map { c ->
        val look = lookOf(c.kind)
        LegendEntry(look.title, if (c.kind.protected) look.color.copy(alpha = 0.45f) else look.color, c.bytes)
    }.let { all ->
        if (limit != null && all.size > limit) {
            all.take(limit - 1) + LegendEntry("其他", scheme.onSurfaceVariant.copy(alpha = 0.5f), all.drop(limit - 1).sumOf { it.bytes })
        } else {
            all
        }
    }
    val total = report.total
    if (columns == 1) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(entry.color))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        entry.title,
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        formatBytes(entry.bytes),
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = tabularFontFeature()),
                    )
                }
            }
        }
    } else {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            entries.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { entry ->
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(width = 4.dp, height = 26.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(entry.color),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(entry.title, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${formatBytes(entry.bytes)} · ${percent(entry.bytes, total)}",
                                    fontSize = AppType.BodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = tabularFontFeature()),
                                )
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 设备存储：本应用缓存在整机里占多少，放在一条细条上，一眼看出是不是它把手机撑满了 */
@Composable
private fun DeviceStorageBar(report: CacheReport?) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    val deviceTotal = report?.deviceTotal ?: 0L
    val used = if (report == null) 0L else (report.deviceTotal - report.deviceFree).coerceAtLeast(0L)
    val app = (report?.total ?: 0L).coerceAtMost(used)
    val other = used - app
    val denominator = deviceTotal.coerceAtLeast(1L).toFloat()
    val appFraction by animateFloatAsState(app / denominator, AppMotion.slowSpec(), label = "deviceApp")
    val otherFraction by animateFloatAsState(other / denominator, AppMotion.slowSpec(), label = "deviceOther")
    if (report == null || deviceTotal <= 0L) return

    val track = scheme.onSurface.copy(alpha = 0.07f)
    val otherColor = scheme.onSurface.copy(alpha = 0.22f)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SdStorage, null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("设备存储", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(
                "剩余 ${formatBytes(report.deviceFree)} / ${formatBytes(deviceTotal)}",
                fontSize = AppType.BodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = tabularFontFeature()),
            )
        }
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(AppRadius.Sm)),
        ) {
            drawRect(track)
            // 缓存通常只占整机的零点几，给个最小宽度，不然看不见
            val appWidth = if (app > 0) maxOf(size.width * appFraction, 3.dp.toPx()) else 0f
            drawRect(accent, size = Size(appWidth, size.height))
            drawRect(
                otherColor,
                topLeft = Offset(appWidth + 1.dp.toPx(), 0f),
                size = Size(size.width * otherFraction, size.height),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LegendDot(accent, "本应用缓存 ${percent(app, deviceTotal)}")
            LegendDot(otherColor, "其他占用 ${formatBytes(other)}")
        }
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = AppType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** 可释放空间提示：智能清理会删什么、不会动什么 */
@Composable
private fun ReclaimCallout(report: CacheReport?) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    val hasReclaim = report != null && report.reclaimable > 0
    val tint = if (hasReclaim) accent else SettingsTint.Green
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.onSurface.copy(alpha = 0.04f))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (hasReclaim) Icons.Rounded.AutoAwesome else Icons.Rounded.Shield,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(AppIcon.Sm),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    report == null -> "正在计算可释放空间…"
                    hasReclaim -> "可安全释放 ${formatBytes(report.reclaimable)}"
                    else -> "没有过期内容需要清理"
                },
                fontSize = AppType.Body,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (report == null) {
                    "只统计过期资料和残留文件"
                } else {
                    "只删过期资料和残留文件 · ${formatBytes(report.protectedBytes)} 受保护内容不受影响"
                },
                fontSize = AppType.Caption,
                lineHeight = 15.sp,
                color = scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroActions(report: CacheReport?, busy: String?, onSmart: () -> Unit, onCustom: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    val smartEnabled = report != null && busy == null && report.reclaimable > 0
    val customEnabled = report != null && busy == null &&
        report.categories.any { !it.kind.protected && it.bytes > 0 }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = onSmart,
            enabled = smartEnabled,
            shape = RoundedCornerShape(AppRadius.Md),
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.weight(1.3f).heightIn(min = 48.dp),
        ) {
            if (busy == "smart") {
                com.github.tvbox.osc.mobile.ui.AppLoading(inline = true, color = scheme.onPrimary)
            } else {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(AppIcon.Sm))
                Spacer(Modifier.width(4.dp))
                Text("智能清理", fontSize = AppType.Title, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        OutlinedButton(
            onClick = onCustom,
            enabled = customEnabled,
            shape = RoundedCornerShape(AppRadius.Md),
            contentPadding = PaddingValues(horizontal = 12.dp),
            border = BorderStroke(1.dp, scheme.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        ) {
            if (busy == "custom") {
                com.github.tvbox.osc.mobile.ui.AppLoading(inline = true, color = accent)
            } else {
                Icon(Icons.Rounded.Tune, null, Modifier.size(AppIcon.Sm))
                Spacer(Modifier.width(4.dp))
                Text("自选清理", fontSize = AppType.Title, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun LastCleanLine(report: CacheReport?) {
    val lastAt = remember(report) { CachePrefs.lastCleanAt }
    val lastBytes = remember(report) { CachePrefs.lastCleanBytes }
    val auto = remember(report) { CachePrefs.autoMaintain }
    Text(
        when {
            lastAt > 0 -> "上次清理 ${relativeTime(lastAt)} · 释放 ${formatBytes(lastBytes)}"
            auto -> "已开启自动维护，每天清一次过期内容"
            else -> "还没有清理过"
        },
        fontSize = AppType.BodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 细进度条，宽度平滑过渡 */
@Composable
private fun ShareBar(fraction: Float, color: Color, height: Dp = 6.dp) {
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = AppMotion.slowSpec(),
        label = "shareBar",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)),
    ) {
        if (animated > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(height / 2))
                    .background(color),
            )
        }
    }
}

// ---------------------------------------------------------------- 分类

/** 竖屏：一整块列表 */
@Composable
private fun CategoryList(ui: CacheUi, onClear: (CacheKind) -> Unit) {
    SettingsSurface {
        val current = ui.report
        if (current == null) {
            repeat(6) { index -> SkeletonRow(divider = index < 5) }
        } else {
            val rows = current.categories
            val max = rows.maxOfOrNull { it.bytes }?.coerceAtLeast(1L) ?: 1L
            rows.forEachIndexed { index, category ->
                CategoryRow(
                    category = category,
                    fraction = category.bytes.toFloat() / max,
                    share = percent(category.bytes, current.total),
                    working = ui.busy == category.kind.name,
                    enabled = ui.busy == null,
                    divider = index < rows.lastIndex,
                    onClear = { onClear(category.kind) },
                )
            }
        }
    }
}

/** 宽屏：卡片网格，同一行的卡片等高 */
@Composable
private fun CategoryGrid(ui: CacheUi, columns: Int, onClear: (CacheKind) -> Unit) {
    val gap = 12.dp
    val current = ui.report
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        if (current == null) {
            repeat(3) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(columns) { SkeletonCard(Modifier.weight(1f)) }
                }
            }
        } else {
            val total = current.total.coerceAtLeast(1L)
            current.categories.chunked(columns).forEach { chunk ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    chunk.forEach { category ->
                        CategoryCard(
                            category = category,
                            share = category.bytes.toFloat() / total,
                            shareLabel = percent(category.bytes, current.total),
                            working = ui.busy == category.kind.name,
                            enabled = ui.busy == null,
                            onClear = { onClear(category.kind) },
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: CacheCategory,
    share: Float,
    shareLabel: String,
    working: Boolean,
    enabled: Boolean,
    onClear: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val look = lookOf(category.kind)
    val barColor = if (category.kind.protected) look.color.copy(alpha = 0.5f) else look.color
    SettingsSurface(modifier) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.alpha(if (category.kind.protected) 0.7f else 1f)) { SettingsIconTile(look.icon, look.color, 38.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            look.title,
                            fontSize = AppType.Title,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        CategoryBadge(category, look.color)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        look.detail,
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ClearAction(category, look, working, enabled, onClear)
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.padding(end = 8.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        formatBytes(category.bytes),
                        fontSize = AppType.Display,
                        fontWeight = FontWeight.SemiBold,
                        color = if (category.bytes > 0) scheme.onSurface else scheme.onSurfaceVariant,
                        maxLines = 1,
                        style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = tabularFontFeature()),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        shareLabel,
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    if (category.items > 0) {
                        Text(
                            "${category.items} 项",
                            fontSize = AppType.BodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                ShareBar(if (category.bytes > 0) share.coerceAtLeast(0.015f) else 0f, barColor)
            }
        }
    }
}

@Composable
private fun CategoryBadge(category: CacheCategory, color: Color) {
    when {
        category.kind.protected -> {
            Spacer(Modifier.width(4.dp))
            SettingsBadge("受保护", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        category.reclaimable > 0 -> {
            Spacer(Modifier.width(4.dp))
            SettingsBadge("可释放 ${formatBytes(category.reclaimable)}", color = color)
        }
    }
}

/** 行尾操作：受保护显示锁，清理中转圈，其余是删除按钮 */
@Composable
private fun ClearAction(category: CacheCategory, look: KindLook, working: Boolean, enabled: Boolean, onClear: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        when {
            category.kind.protected -> Icon(
                Icons.Rounded.Lock,
                contentDescription = "受保护",
                tint = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(AppIcon.Sm),
            )
            working -> com.github.tvbox.osc.mobile.ui.AppLoading(inline = true, color = look.color)
            else -> IconButton(onClick = onClear, enabled = enabled && category.bytes > 0) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "清理${look.title}",
                    tint = if (enabled && category.bytes > 0) scheme.onSurfaceVariant else scheme.onSurfaceVariant.copy(alpha = 0.3f),
                    modifier = Modifier.size(AppIcon.Sm),
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(
    category: CacheCategory,
    fraction: Float,
    share: String,
    working: Boolean,
    enabled: Boolean,
    divider: Boolean,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val look = lookOf(category.kind)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.alpha(if (category.kind.protected) 0.7f else 1f)) { SettingsIconTile(look.icon, look.color, 34.dp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        look.title,
                        fontSize = AppType.Title,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    CategoryBadge(category, look.color)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    if (category.items > 0) "${look.detail} · ${category.items} 项" else look.detail,
                    fontSize = AppType.BodySmall,
                    lineHeight = 16.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                ShareBar(
                    if (category.bytes > 0) fraction.coerceIn(0.02f, 1f) else 0f,
                    if (category.kind.protected) look.color.copy(alpha = 0.5f) else look.color,
                    height = 4.dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    formatBytes(category.bytes),
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.SemiBold,
                    color = if (category.bytes > 0) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 1,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = tabularFontFeature()),
                )
                if (category.bytes > 0) {
                    Text(share, fontSize = AppType.Caption, color = scheme.onSurfaceVariant, maxLines = 1)
                }
            }
            ClearAction(category, look, working, enabled, onClear)
        }
        if (divider) SettingsDivider(start = 62.dp)
    }
}

/** 扫描中的呼吸灰块 */
@Composable
private fun PulseBox(modifier: Modifier, radius: Dp = 4.dp) {
    val pulseAnim by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.05f,
        targetValue = 0.11f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    // 速度关：骨架灰块静止不呼吸
    val pulse = if (com.github.tvbox.osc.mobile.ui.anim.AppMotion.speedOff) 0.08f else pulseAnim
    Box(modifier.clip(RoundedCornerShape(radius)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = pulse)))
}

@Composable
private fun SkeletonRow(divider: Boolean) {
    Column {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PulseBox(Modifier.size(34.dp), radius = 9.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                PulseBox(Modifier.width(88.dp).height(14.dp))
                Spacer(Modifier.height(8.dp))
                PulseBox(Modifier.fillMaxWidth(0.7f).height(10.dp))
            }
            Spacer(Modifier.width(12.dp))
            PulseBox(Modifier.width(48.dp).height(14.dp))
        }
        if (divider) SettingsDivider(start = 62.dp)
    }
}

@Composable
private fun SkeletonCard(modifier: Modifier) {
    SettingsSurface(modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PulseBox(Modifier.size(38.dp), radius = 10.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    PulseBox(Modifier.width(96.dp).height(14.dp))
                    Spacer(Modifier.height(8.dp))
                    PulseBox(Modifier.fillMaxWidth(0.75f).height(10.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            PulseBox(Modifier.width(80.dp).height(20.dp))
            Spacer(Modifier.height(12.dp))
            PulseBox(Modifier.fillMaxWidth().height(6.dp))
        }
    }
}

// ---------------------------------------------------------------- 策略分组

/** 首页与快照：秒开开关、换新规则、快照占用与冷启动实测放一处，说明与实际行为一致 */
@Composable
private fun HomeSnapshotPanel(ui: CacheUi) {
    var homeInstant by remember { mutableStateOf(CachePrefs.homeInstant) }
    var quietMin by remember { mutableStateOf(CachePrefs.snapshotQuietMin) }
    var keepHours by remember { mutableStateOf(CachePrefs.snapshotKeepHours) }
    var maxFiles by remember { mutableStateOf(CachePrefs.snapshotMaxFiles) }
    var expireDays by remember { mutableStateOf(CachePrefs.snapshotExpireDays) }
    var detailCache by remember { mutableStateOf(CachePrefs.detailCache) }
    var detailCacheMin by remember { mutableStateOf(CachePrefs.detailCacheMin) }
    var detailDiskCache by remember { mutableStateOf(CachePrefs.detailDiskCache) }
    var detailDiskHours by remember { mutableStateOf(CachePrefs.detailDiskHours) }
    val home = ui.report?.of(CacheKind.Home)
    val stats = ui.stats
    val instant = stats?.homeInstantMs ?: -1L
    val live = stats?.homeLiveMs ?: -1L
    SettingsSurface {
        SettingsSwitchRow(
            title = "首页秒开",
            subtitle = "冷启动、切接口和切站源先显示上次快照，没网也能看上次的；关掉则每次等联网加载，快照仍会保存",
            icon = Icons.Rounded.Bolt,
            iconColor = SettingsTint.Purple,
            checked = homeInstant,
            onCheckedChange = { homeInstant = it; CachePrefs.homeInstant = it },
        )
        SettingsBlock(
            title = "多久换新",
            // 不联网时长设得比自动换新还长时，实际按更严的自动换新算（HomeSnapshotPolicy
            // 取两者较小值），说明和下面三格都按实际走法写，不出现「24 小时到 1 小时」。
            hint = when {
                quietMin == 0 ->
                    "每次进首页都后台下好存着，下拉刷新或切换才显示；超过${keepLabel(keepHours)}自动悄悄换成最新。"
                quietMin >= keepHours * 60 ->
                    "${keepLabel(keepHours)}内不联网，超过自动悄悄换成最新。" +
                        "（不联网时长比自动换新还长，实际按自动换新算）"
                else ->
                    "${quietLabel(quietMin)}内不联网；${quietLabel(quietMin)}到${keepLabel(keepHours)}后台下好存着，" +
                        "下拉刷新或切换才显示；超过${keepLabel(keepHours)}自动悄悄换成最新。"
            },
            divider = true,
        ) {
            Row(
                Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (quietMin == 0) {
                    FreshnessChip("每次进首页", "后台存好 · 下拉看", Modifier.weight(1f))
                } else if (quietMin >= keepHours * 60) {
                    FreshnessChip("${keepLabel(keepHours)}内", "直接看 · 零流量", Modifier.weight(1f))
                } else {
                    FreshnessChip("${quietLabel(quietMin)}内", "直接看 · 零流量", Modifier.weight(1f))
                    FreshnessChip("${quietLabel(quietMin)}到${keepLabel(keepHours)}", "后台存好 · 下拉看", Modifier.weight(1f))
                }
                FreshnessChip("超过${keepLabel(keepHours)}", "自动换新", Modifier.weight(1f))
            }
        }
        SnapshotSettingRow("不联网时长", "不到这个时长不联网", quietLabel(quietMin),
            CachePrefs.snapshotQuietMinOptions.map { it to quietLabel(it) }, quietMin, "分钟", 0, 1440,
            onSelect = { quietMin = it; CachePrefs.snapshotQuietMin = it })
        SnapshotSettingRow("自动换新时长", "超过就直接换成最新", keepLabel(keepHours),
            CachePrefs.snapshotKeepHoursOptions.map { it to keepLabel(it) }, keepHours, "小时", 1, 720,
            onSelect = { keepHours = it; CachePrefs.snapshotKeepHours = it })
        SettingsBlock(
            title = "快照占用",
            hint = "每站源一份，增量合并：新加载的分类覆盖同分类，没加载的保留旧的；" +
                "最多 $maxFiles 份，$expireDays 天过期。只存文字，不存图片。",
            divider = true,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        ui.report == null -> "正在扫描…"
                        home == null || home.bytes <= 0L -> "还没有快照"
                        else -> "${formatBytes(home.bytes)} · ${home.items} 份"
                    },
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    when {
                        stats == null -> ""
                        instant > 0 && live > 0 -> "上次冷启动 首页 ${formatDuration(instant)} · 最新 ${formatDuration(live)}"
                        instant > 0 -> "上次冷启动 首页 ${formatDuration(instant)}"
                        live > 0 -> "上次冷启动无快照 · 最新 ${formatDuration(live)}"
                        else -> "冷启动后统计出现时间"
                    },
                    fontSize = AppType.BodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SnapshotSettingRow("最多保留份数", "超出删最久没用的", "$maxFiles 份",
            CachePrefs.snapshotMaxFilesOptions.map { it to "$it 份" }, maxFiles, "份", 1, 200,
            onSelect = { maxFiles = it; CachePrefs.snapshotMaxFiles = it })
        SnapshotSettingRow("过期删除", "超过没更新就删", "$expireDays 天",
            CachePrefs.snapshotExpireDaysOptions.map { it to "$it 天" }, expireDays, "天", 1, 365,
            onSelect = { expireDays = it; CachePrefs.snapshotExpireDays = it })
        SettingsSwitchRow(
            title = "详情内存缓存",
            subtitle = "时长内重进同一详情直接显示线路选集，不联网不跑流量；只存内存，关应用就清。播放链接带签名，时长别设太久",
            icon = Icons.Rounded.Bolt,
            iconColor = SettingsTint.Teal,
            checked = detailCache,
            onCheckedChange = { detailCache = it; CachePrefs.detailCache = it },
            divider = true,
        )
        if (detailCache) {
            SnapshotSettingRow("详情内存时长", "超过改读磁盘或重新请求", quietLabel(detailCacheMin),
                CachePrefs.detailCacheMinOptions.map { it to quietLabel(it) }, detailCacheMin, "分钟", 1, 720,
                onSelect = { detailCacheMin = it; CachePrefs.detailCacheMin = it })
        }
        SettingsSwitchRow(
            title = "详情磁盘缓存",
            subtitle = "详情存磁盘，关应用/重启后重进不联网；内存先、磁盘后，两层都开最快。" +
                "播放链接过期时用详情页的刷新按钮重拿",
            icon = Icons.Rounded.Bolt,
            iconColor = SettingsTint.Teal,
            checked = detailDiskCache,
            onCheckedChange = { detailDiskCache = it; CachePrefs.detailDiskCache = it },
            divider = detailDiskCache,
        )
        if (detailDiskCache) {
            SnapshotSettingRow("详情磁盘时长", "超过重新请求详情", keepLabel(detailDiskHours),
                CachePrefs.detailDiskHoursOptions.map { it to keepLabel(it) }, detailDiskHours, "小时", 1, 720,
                onSelect = { detailDiskHours = it; CachePrefs.detailDiskHours = it }, divider = false)
        }
    }
}

/** 快照单项设置：一行显示当前值，点开选档位或自定义输入，不占大块空间 */
@Composable
private fun SnapshotSettingRow(
    title: String, hint: String, valueLabel: String,
    options: List<Pair<Int, String>>, selected: Int, unit: String,
    minValue: Int, maxValue: Int, onSelect: (Int) -> Unit, divider: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    var custom by remember(open) { mutableStateOf(if (selected in options.map { it.first }) "" else selected.toString()) }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = AppType.Title, color = MaterialTheme.colorScheme.onSurface)
                Text(hint, fontSize = AppType.BodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(valueLabel, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = settingsAccent())
            Text("  ›", fontSize = AppType.Title, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (divider) Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppAlpha.Divider)))
    }
    if (open) {
        DialogGlassOverlay {
            val scheme = MaterialTheme.colorScheme
            AppAlertDialog(
                visible = open,
                onDismissRequest = { open = false },
                title = { Text(title, color = scheme.onSurface) },
                text = {
                    Column {
                        Text(hint, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        SettingsChoices(options = options, selected = selected,
                            onSelect = { onSelect(it); open = false }, columns = 3)
                        Spacer(Modifier.height(12.dp))
                        SettingsTextField(
                            value = custom,
                            onValueChange = { custom = it.filter { c -> c.isDigit() }.take(4) },
                            placeholder = "自定义（$minValue–$maxValue $unit）",
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = custom.toIntOrNull()?.let { it in minValue..maxValue } == true,
                        onClick = { custom.toIntOrNull()?.let(onSelect); open = false },
                    ) { Text("确定") }
                },
                dismissButton = {
                    TextButton(onClick = { open = false }) { Text("取消") }
                },
            )
        }
    }
}

private fun quietLabel(min: Int): String = when {
    min == 0 -> "每次换新"
    min == 30 -> "半小时"
    min == 60 -> "1 小时"
    min in 1..59 -> "$min 分钟"
    min % 60 == 0 -> "${min / 60} 小时"
    else -> "${min / 60} 小时 ${min % 60} 分"
}

private fun keepLabel(hours: Int): String = when {
    hours < 24 -> "$hours 小时"
    hours == 24 -> "一天"
    hours % 24 == 0 -> "${hours / 24} 天"
    else -> "${hours / 24} 天 ${hours % 24} 小时"
}

@Composable
private fun FreshnessChip(title: String, caption: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.onSurface.copy(alpha = 0.04f))
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(title, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(caption, fontSize = AppType.Caption, lineHeight = 14.sp, color = scheme.onSurfaceVariant, maxLines = 2)
    }
}

/** 缓存上限：图片、视频一行式点开选档，网络固定，三项合计一处看清 */
@Composable
private fun CacheLimitsPanel(report: CacheReport?) {
    var imageMb by remember { mutableStateOf(CachePrefs.imageCacheMb) }
    var imageKeyMode by remember { mutableStateOf(CachePrefs.imageKeyMode) }
    var videoMb by remember { mutableStateOf(CachePrefs.videoCacheMb) }
    val activeImageMb = report?.imageMaxBytes?.takeIf { it > 0 }?.let { (it / (1024 * 1024)).toInt() }
    val scheme = MaterialTheme.colorScheme
    SettingsSurface {
        CacheLimitRow(
            title = "图片缓存上限",
            hint = buildString {
                append("封面等图片，超出先淘汰最久没看过的")
                if (activeImageMb != null && activeImageMb != imageMb) append("；重启后生效，当前 ${mbLabel(activeImageMb)}")
            },
            valueMb = imageMb,
            options = CachePrefs.imageMbOptions,
            onSelect = { imageMb = it; CachePrefs.imageCacheMb = it },
        )
        SettingsBlock(
            title = "图片缓存编号算法",
            hint = "老算法参数全去掉，签名变了也不重复下载，可能串图；新算法只去认准的签名，不串图，没认准的签名变了会多下载。切换后新图按新编号存，旧缓存自然淘汰。",
            divider = true,
        ) {
            SettingsChoices(
                options = listOf(0 to "老算法（默认）", 1 to "新算法"),
                selected = imageKeyMode,
                onSelect = { imageKeyMode = it; CachePrefs.imageKeyMode = it },
                columns = 2,
            )
        }
        CacheLimitRow(
            title = "视频缓存上限",
            hint = "播放分片落盘，超出先淘汰最久没播的，重启后生效；开关在播放设置 → 缓冲策略",
            valueMb = videoMb,
            options = CachePrefs.videoMbOptions,
            onSelect = { videoMb = it; CachePrefs.videoCacheMb = it },
        )
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("网络请求缓存", fontSize = AppType.Title, color = scheme.onSurface)
                    Text("接口响应和内置网页，固定上限不可调", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
                }
                Text(mbLabel(CachePrefs.NETWORK_MB), fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadius.Md))
                    .background(scheme.onSurface.copy(alpha = 0.04f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("三项上限合计", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(
                    mbLabel(imageMb + videoMb + CachePrefs.NETWORK_MB),
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.SemiBold,
                    color = settingsAccent(),
                )
            }
        }
    }
}

/** 缓存上限单项：一行当前值，点开弹窗选档，和快照设置行同式 */
@Composable
private fun CacheLimitRow(title: String, hint: String, valueMb: Int, options: List<Int>, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { open = true }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = AppType.Title, color = MaterialTheme.colorScheme.onSurface)
                Text(hint, fontSize = AppType.BodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(mbLabel(valueMb), fontSize = AppType.Body, fontWeight = FontWeight.SemiBold, color = settingsAccent())
            Text("  ›", fontSize = AppType.Title, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppAlpha.Divider)))
    }
    if (open) {
        DialogGlassOverlay {
            val scheme = MaterialTheme.colorScheme
            AppAlertDialog(
                visible = open,
                onDismissRequest = { open = false },
                title = { Text(title, color = scheme.onSurface) },
                text = {
                    Column {
                        Text(hint, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        SettingsChoices(options = options.map { it to mbLabel(it) }, selected = valueMb,
                            onSelect = { onSelect(it); open = false }, columns = 4)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { open = false }) { Text("关闭") }
                },
            )
        }
    }
}

/** 清理与维护：自动维护开关与智能清理范围一处说清，手动清理入口在上方概览和分类明细 */
@Composable
private fun MaintainPanel() {
    var autoMaintain by remember { mutableStateOf(CachePrefs.autoMaintain) }
    SettingsSurface {
        SettingsSwitchRow(
            title = "自动维护",
            subtitle = "应用启动后每天最多一次，只删两周没用的首页快照和临时残留，不动图片、视频和源脚本",
            icon = Icons.Rounded.TaskAlt,
            iconColor = SettingsTint.Green,
            checked = autoMaintain,
            onCheckedChange = { autoMaintain = it; CachePrefs.autoMaintain = it },
        )
        SettingsBlock(
            title = "手动清理",
            hint = "智能清理和自选清理在上方存储概览；单类清理在下方分类明细。壁纸受保护，在壁纸设置里管理。",
            divider = false,
        ) {}
    }
}

// ---------------------------------------------------------------- 格式

internal fun formatBytes(bytes: Long): String {
    val (number, unit) = splitBytes(bytes)
    return "$number $unit"
}

private fun splitBytes(bytes: Long): Pair<String, String> {
    if (bytes < 1024) return bytes.coerceAtLeast(0).toString() to "B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var value = bytes / 1024.0
    var index = 0
    while (value >= 1024 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    // 1023.6 KB 四舍五入会显示成 1024 KB，进一位显示 1.00 MB
    if (value >= 1023.5 && index < units.lastIndex) {
        value /= 1024
        index++
    }
    val text = when {
        value >= 100 -> String.format(Locale.US, "%.0f", value)
        value >= 10 -> String.format(Locale.US, "%.1f", value)
        else -> String.format(Locale.US, "%.2f", value)
    }
    return text to units[index]
}

private fun percent(part: Long, total: Long): String {
    if (total <= 0) return "0%"
    val p = part * 100.0 / total
    return when {
        p <= 0.0 -> "0%"
        p >= 10 -> String.format(Locale.US, "%.0f%%", p)
        p >= 0.1 -> String.format(Locale.US, "%.1f%%", p)
        else -> "<0.1%"
    }
}

private fun mbLabel(mb: Int): String = if (mb >= 1024 && mb % 1024 == 0) "${mb / 1024} GB" else "$mb MB"

private fun formatDuration(ms: Long): String =
    if (ms < 1000) "$ms ms" else String.format(Locale.US, "%.1f s", ms / 1000.0)

private fun relativeTime(at: Long): String {
    val diff = System.currentTimeMillis() - at
    val minute = 60_000L
    return when {
        diff < minute -> "刚刚"
        diff < 60 * minute -> "${diff / minute} 分钟前"
        diff < 24 * 60 * minute -> "${diff / (60 * minute)} 小时前"
        else -> "${diff / (24 * 60 * minute)} 天前"
    }
}
