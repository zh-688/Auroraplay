package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.anim.ClearDialogDim

import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.EmptyState

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.tvbox.osc.mobile.data.Episode
import com.github.tvbox.osc.mobile.data.EpisodeDisplayMode
import com.github.tvbox.osc.mobile.data.episodeLabel
import com.github.tvbox.osc.mobile.ui.detail.icon
import com.github.tvbox.osc.util.Settings
import com.github.tvbox.osc.mobile.data.PlaySource

/**
 * 最长那条集名大概占多宽：网盘那种长文件名据此把格子放宽，别让名字只剩半截。
 * 只量字符数最多的几十条，换线路才重算一次。
 */
@Composable
internal fun episodePanelColumns(
    mode: EpisodeDisplayMode?, automaticCards: Boolean, episodes: List<Episode>, maxWidth: Dp, pageSize: Int,
    fontSize: TextUnit = 13.sp, extra: Dp = 22.dp,
): GridCells {
    if (mode == EpisodeDisplayMode.SHORT) return GridCells.Adaptive(82.dp)
    if (mode != null || automaticCards) return GridCells.Fixed(1)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val samples = remember(episodes) {
        episodes.asSequence().map { it.name }.sortedByDescending { it.length }.take(24).toList()
    }
    val widest = remember(samples, fontSize, measurer) {
        val style = TextStyle(fontSize = fontSize)
        samples.maxOfOrNull { measurer.measure(it, style).size.width } ?: 0
    }
    val cap = (maxWidth * 0.64f).coerceAtLeast(82.dp)
    val cellMin = (with(density) { widest.toDp() } + extra).coerceIn(82.dp, cap)
    return GridCells.Fixed((maxWidth.value / cellMin.value).toInt().coerceIn(1, pageSize.coerceAtLeast(1)))
}

/**
 * 选集面板：工具栏（合集 + 倒序/跳顶部/跳底部/跳当前/关闭）→ 播放源 chips → 分页 chips → 集数网格。
 * 网格列数按最长集名的目标宽度自适应（60/72/88/104dp），格子高 54、圆角 10。
 * 源自带集元数据时改用带剧照/标题/简介的富卡片列表。
 */
@Composable
internal fun EpisodePanel(
    sources: List<PlaySource>,
    sourceIndex: Int,
    episodeIndex: Int,
    onSelectSource: (Int) -> Unit,
    onPickEpisode: (Int) -> Unit,
    onDismiss: () -> Unit,
    toolbarActions: @Composable () -> Unit = {},
    /** 多画质：播放源条下面一行画质 chips，空则不显示 */
    qualities: List<com.github.tvbox.osc.mobile.data.QualityItem> = emptyList(),
    qualityIndex: Int = 0,
    onSelectQuality: (Int) -> Unit = {},
    allowDisplayModeSwitch: Boolean = false,
    hasSheetHeader: Boolean = false,
    /** 倒序与详情页共用同一状态（DetailViewModel.reversed），两处切换互相跟随 */
    reversed: Boolean = false,
    onToggleReversed: () -> Unit = {},
) {
    var preference by remember(allowDisplayModeSwitch) {
        mutableStateOf(if (allowDisplayModeSwitch) {
            val saved = Settings.EPISODE_PANEL_DISPLAY_MODE.get()
            EpisodeDisplayMode.entries.firstOrNull { it.name == saved }
        } else null)
    }
    val displayMode = if (allowDisplayModeSwitch) (preference ?: EpisodeDisplayMode.SHORT) else null
    val modeButton: @Composable () -> Unit = {
        if (displayMode != null) {
            val next = displayMode.next()
            val switch: () -> Unit = {
                preference = next
                Settings.EPISODE_PANEL_DISPLAY_MODE.put(next.name)
            }
            val label = "切换为${next.label}"
            ToolbarIcon(displayMode.icon(), label, onClick = switch)
        }
    }
    val scheme = MaterialTheme.colorScheme
    // 长按集数看完整集名
    var fullName by remember { mutableStateOf<Pair<String, String>?>(null) }
    val source = sources.getOrNull(sourceIndex)
    val episodes = source?.episodes.orEmpty()
    val paging = rememberEpisodePanelPaging(sourceIndex, source?.flag, episodes.size, episodeIndex, reversed, displayMode)
    val page = paging.page
    val pageCount = paging.pageCount
    val pageItems = paging.items
    BoxWithConstraints(Modifier.fillMaxSize()) {
    // Use the space left below the sheet header; dialog configuration can differ from the host.
    val compactControls = hasSheetHeader && maxHeight < 300.dp
    Column(Modifier.fillMaxSize().testTag("playerEpisodePanel")) {
        // 工具栏
        Row(
            modifier = if (hasSheetHeader) {
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(AppRadius.Md))
                    .background(scheme.surfaceContainerLow).horizontalScroll(rememberScrollState()).height(36.dp)
            } else Modifier.fillMaxWidth().height(45.dp).padding(horizontal = 14.dp),
            horizontalArrangement = if (hasSheetHeader) Arrangement.SpaceEvenly else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!hasSheetHeader) {
                Text("合集", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                if (episodes.isNotEmpty()) {
                    Text(
                        "  共 ${episodes.size} 集",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            modeButton()
            ToolbarIcon(
                icon = if (reversed) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                label = if (reversed) "切换为正序" else "切换为倒序",
            ) { onToggleReversed() }
            ToolbarIcon(Icons.Rounded.VerticalAlignTop, "跳至顶部") { paging.jumpTo(0) }
            ToolbarIcon(Icons.Rounded.VerticalAlignBottom, "跳至底部") { paging.jumpTo(episodes.lastIndex) }
            ToolbarIcon(Icons.Rounded.MyLocation, "跳至当前") { paging.jumpTo(paging.currentPosition) }
            toolbarActions()
        }

        if (compactControls) {
            CompactEpisodeOptions(
                sources = sources, sourceIndex = sourceIndex, onSelectSource = onSelectSource,
                qualities = qualities, qualityIndex = qualityIndex, onSelectQuality = onSelectQuality,
                episodeCount = episodes.size, page = page, pageCount = pageCount, reversed = reversed,
                onSelectPage = { paging.jumpTo(it * EpisodesPerPage) },
            )
        }
        // 播放源 chips
        if (!compactControls && sources.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(scheme.surfaceContainerHighest.copy(alpha = 0.5f))
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                sources.forEachIndexed { index, source ->
                    val selected = index == sourceIndex
                    Row(
                        Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(AppRadius.Md))
                            .background(if (selected) scheme.primaryContainer else Color.Transparent)
                            .clickable { onSelectSource(index) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = source.flag.ifBlank { "线路${index + 1}" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp),
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                        if (source.episodes.isEmpty()) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = scheme.error.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }

        // 画质行：播放源条下面的条形 chips；单画质不显示
        if (!compactControls && qualities.size > 1) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(scheme.surfaceContainerHighest.copy(alpha = 0.5f))
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "画质",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                )
                qualities.forEachIndexed { index, quality ->
                    val selected = index == qualityIndex
                    Row(
                        Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(AppRadius.Md))
                            .background(if (selected) scheme.primaryContainer else Color.Transparent)
                            .clickable { onSelectQuality(index) }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = quality.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp),
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 分页 chips（超过 50 集才显示）
        if (!compactControls && episodes.size > EpisodesPerPage) {
            LazyRow(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .background(scheme.surfaceContainerHighest.copy(alpha = 0.5f))
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("episodePanelRangeBar"),
                state = rememberSelectionRowState(page),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(pageCount) { index ->
                    val label = episodeRangeLabel(index, episodes.size, reversed)
                    val selected = index == page
                    Box(
                        Modifier
                            .padding(end = 8.dp)
                            .clip(RoundedCornerShape(AppRadius.Md))
                            .background(if (selected) scheme.primaryContainer else Color.Transparent)
                            .selectable(selected = selected, onClick = { paging.jumpTo(index * EpisodesPerPage) })
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // 集数网格
        if (episodes.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Rounded.PlayCircle, "暂无集数", compact = true)
            }
            return@Column
        }

        // 紧凑网格：每格至少 82dp，集名太长（网盘文件名）时按最长那条放宽
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            // 源自带视觉元数据 = 富卡片单列；否则自适应网格
            val automaticCards = displayMode == null && episodes.any { it.hasVisualMetadata }
            val columns = episodePanelColumns(displayMode, automaticCards, episodes, maxWidth, pageItems.size)
            LazyVerticalGrid(
                state = paging.grid,
                columns = columns,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 7.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(pageItems, key = { it }) { originalIndex ->
                    val episode = episodes[originalIndex]
                    val isCurrent = originalIndex == episodeIndex
                    if (automaticCards) {
                        RichEpisodeCell(
                            title = episode.name.ifBlank { "第${originalIndex + 1}集" },
                            description = episode.displaySubtitle,
                            still = episode.displayImage,
                            isCurrent = isCurrent,
                            onClick = {
                                onPickEpisode(originalIndex)
                                onDismiss()
                            },
                            onLongClick = {
                                fullName = "第 ${originalIndex + 1} 集" to
                                    episode.name.ifBlank { "第${originalIndex + 1}集" }
                            },
                        )
                        return@items
                    }
                    Row(
                        Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(AppRadius.Sm))
                            .background(
                                if (isCurrent) scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
                                else scheme.surfaceContainerHighest.copy(alpha = 0.35f),
                            )
                            .border(
                                width = if (isCurrent) 1.5.dp else 0.5.dp,
                                color = if (isCurrent) scheme.primary else scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle),
                                shape = RoundedCornerShape(AppRadius.Sm),
                            )
                            .combinedClickable(
                                onClick = {
                                    onPickEpisode(originalIndex)
                                    onDismiss()
                                },
                                onLongClick = {
                                    fullName = "第 ${originalIndex + 1} 集" to
                                        episode.name.ifBlank { "第${originalIndex + 1}集" }
                                },
                            )
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = if (displayMode == EpisodeDisplayMode.SOURCE) Arrangement.Start else Arrangement.Center,
                    ) {
                        if (isCurrent) {
                            Icon(
                                Icons.Rounded.PlayCircle,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = displayMode?.episodeLabel(episode, originalIndex)
                                ?: com.github.tvbox.osc.mobile.data.EpisodeNumber.label(episode.name, originalIndex),
                            fontSize = 13.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) scheme.primary else scheme.onSurface,
                            style = androidx.compose.ui.text.TextStyle(
                                fontFeatureSettings = com.github.tvbox.osc.mobile.ui.theme.tabularFontFeature()),
                            maxLines = 1,
                            softWrap = false,
                            overflow = if (isCurrent) TextOverflow.Clip else TextOverflow.Ellipsis,
                            textAlign = if (displayMode == EpisodeDisplayMode.SOURCE) TextAlign.Start else TextAlign.Center,
                            // 只有正在播的那集跑马灯，其余保持截断
                            modifier = if (isCurrent) Modifier.basicMarquee() else Modifier,
                        )
                    }
                }
            }
        }
    }
    fullName?.let { (label, name) -> EpisodeNameCard(label, name, onDismiss = { fullName = null }, handleBack = true) }
    }
}

private data class CompactEpisodeOption(
    val key: String,
    val label: String,
    val selected: Boolean = false,
    val warning: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

/** Keep the controls on one rail so short landscape sheets retain room for episodes. */
@Composable
private fun CompactEpisodeOptions(
    sources: List<PlaySource>,
    sourceIndex: Int,
    onSelectSource: (Int) -> Unit,
    qualities: List<com.github.tvbox.osc.mobile.data.QualityItem>,
    qualityIndex: Int,
    onSelectQuality: (Int) -> Unit,
    episodeCount: Int,
    page: Int,
    pageCount: Int,
    reversed: Boolean,
    onSelectPage: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val options = buildList {
        if (sources.isNotEmpty()) {
            add(CompactEpisodeOption("sources-label", "播放源"))
            sources.forEachIndexed { index, source ->
                add(CompactEpisodeOption("source-" + index, source.flag.ifBlank { "线路" + (index + 1) },
                    selected = index == sourceIndex, warning = source.episodes.isEmpty(),
                    onClick = { onSelectSource(index) }))
            }
        }
        if (qualities.size > 1) {
            add(CompactEpisodeOption("qualities-label", "画质"))
            qualities.forEachIndexed { index, quality ->
                add(CompactEpisodeOption("quality-" + index, quality.name, selected = index == qualityIndex,
                    onClick = { onSelectQuality(index) }))
            }
        }
        if (episodeCount > EpisodesPerPage) {
            add(CompactEpisodeOption("pages-label", "分集"))
            repeat(pageCount) { index ->
                val label = episodeRangeLabel(index, episodeCount, reversed)
                add(CompactEpisodeOption("page-" + index, label, selected = index == page,
                    onClick = { onSelectPage(index) }))
            }
        }
    }
    if (options.isEmpty()) return

    var focusKey by remember { mutableStateOf(if (page > 0) "page-" + page else "source-" + sourceIndex) }
    var previousSource by remember { mutableIntStateOf(sourceIndex) }
    var previousQuality by remember { mutableIntStateOf(qualityIndex) }
    var previousPage by remember { mutableIntStateOf(page) }
    var previousReversed by remember { mutableStateOf(reversed) }
    LaunchedEffect(sourceIndex, qualityIndex, page, reversed) {
        focusKey = when {
            sourceIndex != previousSource -> "source-" + sourceIndex
            qualityIndex != previousQuality -> "quality-" + qualityIndex
            page != previousPage || reversed != previousReversed -> "page-" + page
            else -> focusKey
        }
        previousSource = sourceIndex
        previousQuality = qualityIndex
        previousPage = page
        previousReversed = reversed
    }
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)
            .clip(RoundedCornerShape(AppRadius.Lg)).background(scheme.surfaceContainerLow)
            .padding(4.dp).testTag("compactEpisodeOptions"),
        state = rememberSelectionRowState(options.indexOfFirst { it.key == focusKey }),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(options.size, key = { options[it].key }) { index ->
            val option = options[index]
            val pick = option.onClick
            if (pick == null) {
                Text(option.label, Modifier.padding(start = 8.dp, end = 4.dp), fontSize = 11.sp,
                    color = scheme.onSurfaceVariant)
            } else {
                Row(
                    Modifier.heightIn(min = 34.dp).widthIn(max = 220.dp).clip(RoundedCornerShape(AppRadius.Md))
                        .background(if (option.selected) scheme.primaryContainer else Color.Transparent)
                        .selectable(selected = option.selected, onClick = pick)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(option.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (option.selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false))
                    if (option.warning) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.WarningAmber, null, Modifier.size(14.dp), tint = scheme.error.copy(alpha = .85f))
                    }
                }
            }
        }
    }
}

/** 长按集数：整条集名摊开看，网盘那种上百字也放得下，字可以选中复制。
 *  卡片走播放器暖炭玻璃（PlayerGlassBrush/Edge），不吃当前主题——播放器面板里的
 *  主题是玻璃半透明的，跟着主题走会糊成一片；背后不压黑遮罩，只留点空白关闭。 */
@Composable
internal fun EpisodeNameCard(label: String, name: String, onDismiss: () -> Unit, closeSignal: Int = 0, handleBack: Boolean = false) {
    // 进出统一淡入淡出：关闭先播淡出再真正卸载（面板内/详情 Dialog 两处共用）
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        if (!closing) visible = true
    }
    LaunchedEffect(closing) {
        if (closing) {
            visible = false
            kotlinx.coroutines.delay(AppMotion.Duration.toLong())
            onDismiss()
        }
    }
    LaunchedEffect(closeSignal) {
        if (closeSignal > 0) closing = true
    }
    // 面板内嵌时系统返回只关卡片，不连带关选集面板；Dialog 版由窗口自己处理返回
    androidx.activity.compose.BackHandler(enabled = handleBack && !closing) { closing = true }
    AnimatedVisibility(
        visible = visible,
        enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None else AppMotion.scrimEnter(),
        exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None else AppMotion.scrimExit(),
    ) {
    val labelColor = Color(0xFFB3A898)
    val bodyColor = Color(0xFFF5EFE6)
    Box(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { closing = true },
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .widthIn(max = 380.dp)
                .clip(RoundedCornerShape(AppRadius.Lg))
                .background(PlayerGlassBrush)
                .border(0.5.dp, PlayerGlassEdge, RoundedCornerShape(AppRadius.Lg))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Text(label, fontSize = 12.sp, color = labelColor)
            Spacer(Modifier.height(8.dp))
            Box(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Text(name, fontSize = 15.sp, lineHeight = 22.sp, color = bodyColor)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("点空白处关闭", fontSize = 11.sp, color = labelColor.copy(alpha = 0.8f))
        }
    }
    }
}

/** 面板之外的长按（详情页集卡）：卡片放进独立窗口 */
@Composable
internal fun EpisodeNameOverlay(label: String, name: String, onDismiss: () -> Unit) {
    // 返回键也要先播淡出：Dialog 的 onDismissRequest 转成卡片的关闭信号
    var closeSignal by remember { mutableIntStateOf(0) }
    Dialog(
        onDismissRequest = { closeSignal++ },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
            ClearDialogDim()
        EpisodeNameCard(label, name, onDismiss, closeSignal)
    }
}

@Composable
private fun ToolbarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
    // 热区 40dp（原 32 偏小）；36dp 紧凑工具栏里自动收至行高
    IconButton(onClick = onClick, modifier = Modifier.size(40.dp)) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
    }
}


/** 带剧照/标题/简介的富集卡 */
@Composable
private fun RichEpisodeCell(
    title: String,
    description: String,
    still: String,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Sm))
            .background(
                if (isCurrent) scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
                else scheme.surfaceContainerHighest.copy(alpha = 0.35f),
            )
            .border(
                width = if (isCurrent) 1.5.dp else 0.5.dp,
                color = if (isCurrent) scheme.primary else scheme.outlineVariant.copy(alpha = AppAlpha.BorderSubtle),
                shape = RoundedCornerShape(AppRadius.Sm),
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 100.dp, height = 75.dp)
                .clip(RoundedCornerShape(AppRadius.Sm))
                .background(scheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            if (still.isNotEmpty()) {
                coil3.compose.AsyncImage(
                    model = com.github.tvbox.osc.mobile.ui.image.rememberPicModel(still),
                    contentDescription = title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    androidx.compose.material.icons.Icons.Rounded.PlayCircle,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isCurrent) scheme.primary else scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
