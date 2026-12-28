package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.github.tvbox.osc.mobile.data.Episode
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.github.tvbox.osc.mobile.data.PlaySource
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuEffectsSettings
import com.github.tvbox.osc.player.TrackInfoBean
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.PlayerHelper
import xyz.doikki.videoplayer.player.VideoView

enum class PlayerSheet {
    None,
    Speed,
    Audio,
    VideoTrack,
    Subtitle,
    Url,
    DanmakuSearch,
    DanmakuSettings,
    DanmakuStyle,
    DanmakuDelay,
    Scale,
    Engine,
    Disc,
    Episodes,
    Settings,
    Parse,
}

/** 占一片区域的整块面板；倍速、比例、音轨这类小菜单仍是贴着播放器弹的浮层 */
internal fun PlayerSheet.isPagePanel(): Boolean = when (this) {
    PlayerSheet.None,
    PlayerSheet.Speed,
    PlayerSheet.Scale,
    PlayerSheet.Audio,
    PlayerSheet.VideoTrack,
    -> false

    else -> true
}

/** 默认档位 */
private val SpeedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)

private val ScaleOptions = listOf(
    VideoView.SCREEN_SCALE_DEFAULT,
    VideoView.SCREEN_SCALE_16_9,
    VideoView.SCREEN_SCALE_4_3,
    VideoView.SCREEN_SCALE_MATCH_PARENT,
    VideoView.SCREEN_SCALE_ORIGINAL,
    VideoView.SCREEN_SCALE_CENTER_CROP,
)

/**
 * 非全屏时面板不得越过播放器底边：竖屏详情页播放器高 = 屏宽 * 9/16；
 * 横屏分栏时播放器只占左栏，面板改走右侧抽屉，不再按这个高度截断
 */
@Composable
private fun playerMaxHeight(): Dp? {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    if (config.screenWidthDp > config.screenHeightDp) return null
    return config.screenWidthDp.dp * 9f / 16f
}

/** 小菜单跟随触发按钮所在区弹出：按钮拖到哪区，菜单就从哪边冒出 */
private fun menuAnchor(button: PlaybackPrefs.ChromeButton, bottomOffset: Dp): Pair<Alignment, Dp> =
    when (PlaybackPrefs.chromeZone(button)) {
        PlaybackPrefs.ChromeZone.TOP_LEFT -> Alignment.TopStart to 58.dp
        PlaybackPrefs.ChromeZone.TOP_RIGHT -> Alignment.TopEnd to 58.dp
        PlaybackPrefs.ChromeZone.MID_LEFT -> Alignment.CenterStart to 0.dp
        PlaybackPrefs.ChromeZone.MID_RIGHT -> Alignment.CenterEnd to 0.dp
        PlaybackPrefs.ChromeZone.BOTTOM_LEFT -> Alignment.BottomStart to bottomOffset
        PlaybackPrefs.ChromeZone.BOTTOM_RIGHT -> Alignment.BottomEnd to bottomOffset
    }

@Composable
internal fun PlayerSheets(
    sheet: PlayerSheet,
    session: PlayerSession,
    fullscreen: Boolean,
    sources: List<PlaySource>,
    sourceIndex: Int,
    episodes: List<Pair<Int, Episode>>,
    episodeIndex: Int,
    onSelectSource: (Int) -> Unit,
    onSelectEpisode: (Int) -> Unit,
    /** 多画质：播放器选集面板里播放源下面一行；空则不显示 */
    qualities: List<com.github.tvbox.osc.mobile.data.QualityItem> = emptyList(),
    qualityIndex: Int = 0,
    onSelectQuality: (Int) -> Unit = {},
    /** 选集倒序：与详情页共用 DetailViewModel 的状态 */
    reversed: Boolean = false,
    onToggleReversed: () -> Unit = {},
    showKey: String = "",
    onToggleFullscreen: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleOrientation: () -> Unit,
    onOpenSheet: (PlayerSheet) -> Unit,
    onDismiss: () -> Unit,
    visible: Boolean = true,
    sheetAnchorTop: Dp? = null,
) {
    // 面板之间互换（设置→弹幕样式等）淡入淡出，不再硬切；进出场仍由各面板自己的
    // sheetEnter/panelEnter 负责，AnimatedContent 首帧不播、只管互换。退出中的旧面板
    // 在新面板下层，其遮罩点不到（新面板遮罩整幅盖在上面），状态随淡出结束卸载。
    AnimatedContent(
        targetState = sheet,
        transitionSpec = { AppMotion.softFade() },
        label = "playerSheetSwap",
        modifier = Modifier.fillMaxSize(),
    ) { current ->
    when (current) {
        PlayerSheet.None -> Unit

        PlayerSheet.Speed -> ProMenuPopover(
            alignment = menuAnchor(PlaybackPrefs.ChromeButton.SPEED, (-80).dp).first,
            offsetY = menuAnchor(PlaybackPrefs.ChromeButton.SPEED, (-80).dp).second,
            visible = visible,
            onDismiss = onDismiss,
            items = SpeedOptions.map { value ->
                ProOption(
                    title = formatSpeedLabel(value),
                    selected = kotlin.math.abs(session.speed - value) < 0.001f,
                    onClick = {
                        session.updateSpeed(value)
                        onDismiss()
                    },
                )
            },
        )

        PlayerSheet.Audio -> TrackPopover(
            button = PlaybackPrefs.ChromeButton.AUDIO_TRACK,
            tracks = session.tracks(TrackKind.Audio),
            empty = "只有一条音轨",
            visible = visible,
            onPick = { session.selectTrack(TrackKind.Audio, it); onDismiss() },
            onDismiss = onDismiss,
        )

        PlayerSheet.VideoTrack -> TrackPopover(
            button = PlaybackPrefs.ChromeButton.VIDEO_TRACK,
            tracks = session.tracks(TrackKind.Video),
            empty = "只有一条视轨",
            visible = visible,
            onPick = { session.selectTrack(TrackKind.Video, it); onDismiss() },
            onDismiss = onDismiss,
        )

        PlayerSheet.Subtitle -> {
            // 在线字幕搜索状态上提到面板层：「添加所选」要固定在面板底部栏，
            // 不随几十条结果列表滚动，选好直接点，不用滑到底
            val onlineState = remember(session.title) {
                OnlineSubtitleState().apply { keyword = subtitleSearchKeyword(session.title) }
            }
            // 查看字幕全文：面板内切换到列表页，返回键回字幕面板
            var viewing by remember(session.title) {
                mutableStateOf<Pair<com.github.tvbox.osc.mobile.data.ExternalSubtitle, Boolean>?>(null)
            }
            val viewingTrack = viewing
            if (viewingTrack != null) {
                // 控件在标题行、列表在内容区，状态上提到这一层共用；换一条字幕重新建
                val contentState = remember(viewingTrack.first.url) { SubtitleContentState() }
                PlayerPanel(
                    title = "字幕内容",
                    subtitle = viewingTrack.first.label.ifBlank { if (viewingTrack.second) "副字幕" else "外挂字幕" },
                    scrollable = false,
                    anchorTop = sheetAnchorTop,
                    visible = visible,
                    onBack = { viewing = null },
                    onDismiss = onDismiss,
                    headerActions = { SubtitleContentHeaderActions(contentState) },
                    headerActionsExpanded = contentState.searchExpanded,
                ) {
                    SubtitleContentList(session = session, track = viewingTrack.first, secondary = viewingTrack.second, state = contentState)
                }
            } else PlayerPanel(
                title = "字幕",
                hideTitle = true,
                anchorTop = sheetAnchorTop,
                visible = visible,
                onDismiss = onDismiss,
                // 无搜索结果时不显示底栏（与以前按钮只在有结果时出现一致）；
                // 有结果但没选时按钮禁用显示「添加所选（0）」，语义不变
                footer = if (onlineState.results.isNotEmpty()) {
                    { OnlineSubtitleAddBar(session = session, state = onlineState, onDismiss = onDismiss) }
                } else {
                    null
                },
            ) {
                SubtitleSheetContent(session = session, onDismiss = onDismiss, onlineState = onlineState, onViewContent = { track, secondary -> viewing = track to secondary })
            }
        }

        PlayerSheet.Url -> PlayerPanel(
            "播放地址",
            anchorTop = sheetAnchorTop,
            visible = visible,
            onDismiss = onDismiss,
        ) {
            val context = LocalContext.current
            val address = session.playerInfo().firstOrNull { it.first == "地址" }?.second.orEmpty()
            PanelInfo("影片", session.title)
            PanelDivider()
            CopyablePanelInfo("地址", address) {
                if (address.isNotBlank()) {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("播放地址", address))
                    AppToast.show(context, "播放地址已复制")
                }
            }
            val headers = session.requestHeaders()
            if (headers.isNotEmpty()) {
                PanelDivider()
                PanelInfo("请求头", "${headers.size} 项")
                headers.forEach { (key, value) -> PanelInfo(key, value) }
            }
        }

        PlayerSheet.DanmakuSearch -> PlayerPanel(
            title = "弹幕搜索",
            scrollable = false,
            anchorTop = sheetAnchorTop,
            visible = visible,
            onDismiss = onDismiss,
        ) {
            DanmakuSearchSheet(session = session, showKey = showKey, onDismiss = onDismiss, visible = visible && current == sheet)
        }

        PlayerSheet.DanmakuSettings -> PlayerPanel(
            "弹幕设置",
            anchorTop = sheetAnchorTop,
            visible = visible,
            onDismiss = onDismiss,
        ) {
            DanmakuSettingsContent(session = session, onOpenStyle = { onOpenSheet(PlayerSheet.DanmakuStyle) })
        }

        PlayerSheet.DanmakuStyle -> PlayerPanel(
            "弹幕外观",
            subtitle = "配色、色池与字体，改动即时生效",
            anchorTop = sheetAnchorTop,
            visible = visible,
            onBack = { onOpenSheet(PlayerSheet.DanmakuSettings) },
            onDismiss = onDismiss,
        ) {
            // 系统返回先退回弹幕设置，不整层关面板（与标题栏返回同一动作）
            androidx.activity.compose.BackHandler(enabled = visible && current == sheet) {
                onOpenSheet(PlayerSheet.DanmakuSettings)
            }
            val style = com.github.tvbox.osc.mobile.ui.danmaku.rememberDanmakuStyleState { session.refreshDanmakuStyle() }
            com.github.tvbox.osc.mobile.ui.danmaku.DanmakuStyleEditor(style, Modifier.padding(horizontal = 8.dp))
        }

        PlayerSheet.DanmakuDelay -> PlayerPanel(
            "弹幕时延",
            anchorTop = sheetAnchorTop,
            visible = visible,
            onDismiss = onDismiss,
        ) {
            DanmakuDelayContent(session = session, onDismiss = onDismiss)
        }

        PlayerSheet.Scale -> ProMenuPopover(
            alignment = menuAnchor(PlaybackPrefs.ChromeButton.SCALE, (-80).dp).first,
            offsetY = menuAnchor(PlaybackPrefs.ChromeButton.SCALE, (-80).dp).second,
            visible = visible,
            onDismiss = onDismiss,
            items = ScaleOptions.map { value ->
                ProOption(
                    title = PlayerHelper.getScaleName(value),
                    selected = session.scale == value,
                    onClick = {
                        session.updateScale(value)
                        onDismiss()
                    },
                )
            },
        )

        PlayerSheet.Engine -> PlayerPanel(
            title = "播放与解码", anchorTop = sheetAnchorTop, visible = visible, onDismiss = onDismiss,
        ) {
            PanelSection("视频解码")
            listOf(0 to "自动", 1 to "硬解", 2 to "软解").forEach { (mode, label) ->
                PanelRow(label, selected = session.videoDecode == mode) { session.updateVideoDecode(mode) }
            }
            PanelSection("音频解码")
            listOf(0 to "自动", 1 to "系统解码").forEach { (mode, label) ->
                PanelRow(label, selected = session.audioDecode == mode) { session.updateAudioDecode(mode) }
            }
            PanelSection("Dolby Vision 输出")
            listOf(0 to "自动检测", 2 to "兼容输出").forEach { (mode, label) ->
                PanelRow(label, selected = session.dolbyVisionOutput == mode) {
                    session.updateDolbyVisionOutput(mode)
                }
            }
        }

        PlayerSheet.Disc -> PlayerPanel(
            title = "光盘标题与章节", anchorTop = sheetAnchorTop, visible = visible, onDismiss = onDismiss,
        ) {
            if (session.discEditions.isEmpty() && session.discChapters.isEmpty()) {
                PanelInfo("光盘", "当前媒体没有可用的光盘标题或章节")
            }
            if (session.discEditions.isNotEmpty()) {
                PanelSection("标题 / 播放列表")
                session.discEditions.forEach { edition ->
                    PanelRow(edition.label, selected = edition.selected,
                        detail = discTime(edition.durationUs)) { session.selectDiscEdition(edition) }
                }
            }
            if (session.discChapters.isNotEmpty()) {
                PanelSection("章节")
                session.discChapters.forEach { chapter ->
                    PanelRow(chapter.label, selected = chapter.selected, detail = discTime(chapter.timeUs)) {
                        session.selectDiscChapter(chapter)
                        onDismiss()
                    }
                }
            }
        }

        PlayerSheet.Episodes -> PlayerPanel(
            title = null,
            scrollable = false,
            anchorTop = sheetAnchorTop,
            visible = visible,
            onDismiss = onDismiss,
        ) {
            EpisodePanel(
                sources = sources,
                sourceIndex = sourceIndex,
                episodeIndex = episodeIndex,
                onSelectSource = onSelectSource,
                onPickEpisode = onSelectEpisode,
                onDismiss = onDismiss,
                allowDisplayModeSwitch = true,
                qualities = qualities,
                qualityIndex = qualityIndex,
                onSelectQuality = onSelectQuality,
                reversed = reversed,
                onToggleReversed = onToggleReversed,
            )
        }

        PlayerSheet.Settings -> PlayerSettingsPanel(
            session = session,
            fullscreen = fullscreen,
            onOpen = onOpenSheet,
            onToggleFullscreen = onToggleFullscreen,
            onToggleLock = onToggleLock,
            onToggleOrientation = onToggleOrientation,
            onDismiss = onDismiss,
            maxPanelHeight = if (fullscreen) null else playerMaxHeight(),
            anchorTop = sheetAnchorTop,
            visible = visible,
            backEnabled = current == sheet,
        )

        PlayerSheet.Parse -> PlayerParsePanel(
            session = session,
            anchorTop = sheetAnchorTop,
            maxPanelHeight = if (fullscreen) null else playerMaxHeight(),
            visible = visible,
            onDismiss = onDismiss,
        )
    }
    }
}

private fun discTime(timeUs: Long): String {
    if (timeUs < 0) return ""
    val seconds = timeUs / 1_000_000
    return "%02d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
}

@Composable
private fun TrackPopover(
    button: PlaybackPrefs.ChromeButton,
    tracks: List<TrackInfoBean>,
    empty: String,
    onPick: (TrackInfoBean) -> Unit,
    onDismiss: () -> Unit,
    visible: Boolean = true,
) {
    // 与倍速/画面同一套深色玻璃菜单：加宽单列，轨道名换行显示全，不截断
    ProMenuPopover(
        alignment = menuAnchor(button, (-80).dp).first,
        offsetY = menuAnchor(button, (-80).dp).second,
        visible = visible,
        onDismiss = onDismiss,
        wide = true,
        items = if (tracks.isEmpty()) {
            listOf(ProOption(title = empty, selected = false, onClick = onDismiss))
        } else {
            tracks.map { track ->
                ProOption(
                    title = track.label(),
                    detail = track.language.takeIf { it.isNotBlank() },
                    selected = track.selected,
                    onClick = { onPick(track) },
                )
            }
        },
    )
}

/** 字幕面板内容（沿用旧结构） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleSheetContent(
    session: PlayerSession,
    onDismiss: () -> Unit,
    onlineState: OnlineSubtitleState,
    onViewContent: (com.github.tvbox.osc.mobile.data.ExternalSubtitle, Boolean) -> Unit,
) {
    // 顶部四页签：功能越加越多，长条滚动找起来费劲；在线搜索常用，放「字幕」页签顶部显眼处
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("字幕", "副字幕", "样式", "延时")
    SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 2.dp),
    ) {
        tabs.forEachIndexed { index, label ->
            SegmentedButton(
                selected = tab == index,
                onClick = { tab = index },
                shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
            ) { Text(label, fontSize = 13.sp) }
        }
    }
    val tracks = session.tracks(TrackKind.Subtitle)
    val external = session.externalTextTracks
    when (tab) {
        // 字幕：在线搜索在顶部（常用），下面是主字幕选择（关闭/外挂/内挂+内容）
        0 -> {
            OnlineSubtitleSection(session, onlineState)
            PanelSection("主字幕", compact = true)
        PanelRow(title = "关闭字幕", selected = !session.subtitleOn, compact = true) {
            session.showSubtitle(false)
            onDismiss()
        }
        external.forEachIndexed { index, track ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    PanelRow(title = track.label.ifBlank { "外挂字幕 ${index + 1}" },
                        selected = session.subtitleOn && track.url == session.externalSubtitleUrl,
                        compact = true) {
                        session.selectExternalSubtitle(track.url)
                        onDismiss()
                    }
                }
                TextButton(onClick = { onViewContent(track, false) }) {
                    Text("内容", fontSize = 12.sp)
                }
                if (session.addedExternalSubtitles.any { it.url == track.url }) {
                    TextButton(onClick = { session.removeExternalSubtitle(track.url) }) {
                        Text("删除", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            if (index != external.lastIndex || tracks.isNotEmpty()) PanelDivider()
        }
        if (tracks.isEmpty() && external.isEmpty()) {
            Text(
                text = "这个视频没有内挂字幕",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            )
        } else {
            tracks.forEachIndexed { index, track ->
                PanelRow(title = track.label(), selected = track.selected && session.subtitleOn &&
                    external.none { it.url == session.externalSubtitleUrl }, compact = true) {
                    session.selectTrack(TrackKind.Subtitle, track)
                    onDismiss()
                }
                if (index != tracks.lastIndex) PanelDivider()
            }
            Text(
                text = "内挂字幕是流内轨道，不能查看全文；外挂/在线字幕点「内容」看整表",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        }
        }
        // 副字幕：副选择+内容。主正在用的外挂/在线条目不列（同一条不能既是主又是副）；
        // 主为内挂时 externalSubtitleUrl 为空，外挂全可作副
        1 -> {
        PanelSection("副字幕", compact = true)
        PanelRow(title = "关闭副字幕", selected = session.secondarySubtitleUrl.isBlank(), compact = true) {
            session.selectSecondarySubtitle("")
        }
        val secondaryCandidates = external.filter { it.url != session.externalSubtitleUrl }
        if (secondaryCandidates.isEmpty()) {
            Text(
                text = if (external.isEmpty()) {
                    "副字幕从外挂/在线字幕里选，先在「字幕」页签在线搜索添加一条"
                } else {
                    "现在只有主字幕正在用的这一条，先在「字幕」页签在线搜索添加另一条，再选作副字幕"
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
        } else {
            secondaryCandidates.forEachIndexed { index, track ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        PanelRow(
                            title = track.label.ifBlank { "外挂字幕 ${index + 1}" },
                            selected = session.secondarySubtitleUrl == track.url,
                            compact = true,
                        ) {
                            session.selectSecondarySubtitle(track.url)
                        }
                    }
                    TextButton(onClick = { onViewContent(track, true) }) {
                        Text("内容", fontSize = 12.sp)
                    }
                }
                if (index != secondaryCandidates.lastIndex) PanelDivider()
            }
        }
        }
        // 样式：字号/上移滑轨+颜色/描边
        2 -> {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            ProSettingSlider(
                compact = true,
                label = "字幕字号",
                value = session.subtitleSize.toFloat(),
                range = 12f..72f,
                valueLabel = "${session.subtitleSize}",
                onReset = { session.setSubtitleTextSize(24) },
                onChange = { session.setSubtitleTextSize(it.toInt(), persist = false) },
                onCommit = { session.setSubtitleTextSize(it.toInt()) },
            )
            ProSettingSlider(
                compact = true,
                label = "字幕上移",
                value = session.subtitleOffsetPercent.toFloat(),
                range = 0f..60f,
                valueLabel = "${session.subtitleOffsetPercent}%",
                onReset = { session.applySubtitleOffset(0) },
                onChange = { session.applySubtitleOffset(it.toInt(), persist = false) },
                onCommit = { session.applySubtitleOffset(it.toInt()) },
            )
        }
        PanelSection("样式", compact = true)
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(0 to "白", 1 to "黄", 2 to "粉").forEach { (style, label) ->
                PanelChip(label, session.subtitleColor == style) { session.applySubtitleColor(style) }
            }
            PanelChip("描边", session.subtitleStroke) { session.toggleSubtitleStroke() }
        }
        }
        // 延时：主副各一条滑轨（-10~+10s、步进 0.1s、零点吸附），拖动即时生效、松手落定；
        // 沿用现有 shift 路径（session 状态 + 渲染层延时），重置即归零
        else -> {
        PanelSection("时间轴", compact = true)
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            ProSettingSlider(
                compact = true,
                resetLabel = "归零",
                label = "主字幕延时",
                value = session.subtitleDelay / 1000f,
                range = -10f..10f,
                valueLabel = formatDelay(session.subtitleDelay),
                onReset = { session.shiftSubtitle(-session.subtitleDelay) },
                onChange = { session.shiftSubtitle(delaySliderMs(it) - session.subtitleDelay) },
                onCommit = { session.shiftSubtitle(delaySliderMs(it) - session.subtitleDelay) },
            )
            ProSettingSlider(
                compact = true,
                resetLabel = "归零",
                label = "副字幕延时",
                value = session.secondarySubtitleDelay / 1000f,
                range = -10f..10f,
                valueLabel = formatDelay(session.secondarySubtitleDelay),
                onReset = { session.shiftSecondarySubtitle(-session.secondarySubtitleDelay) },
                onChange = { session.shiftSecondarySubtitle(delaySliderMs(it) - session.secondarySubtitleDelay) },
                onCommit = { session.shiftSecondarySubtitle(delaySliderMs(it) - session.secondarySubtitleDelay) },
            )
        }
        if (session.secondarySubtitleUrl.isBlank()) {
            Text(
                text = "先在「副字幕」页签选一条副字幕，副延时才作用到画面（与主字幕分别控制）",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        }
    }
}

private fun formatDelay(ms: Long): String =
    if (ms == 0L) "0s" else "%+.1fs".format(ms / 1000f)

/** 延时滑轨取值：步进 0.1s，零点附近吸附归零（±0.12s 内算 0，免得手抖停在 ±0.1） */
private fun delaySliderMs(valueSeconds: Float): Long {
    if (kotlin.math.abs(valueSeconds) <= 0.12f) return 0L
    return (kotlin.math.round(valueSeconds * 10f).toLong() * 100L).coerceIn(-10_000L, 10_000L)
}

/** 在线字幕搜索状态：上提到面板层，搜索区与固定底栏「添加所选」共用 */
private class OnlineSubtitleState {
    var keyword by mutableStateOf("")
    var searching by mutableStateOf(false)
    var searched by mutableStateOf(false)
    var results by mutableStateOf<List<com.github.tvbox.osc.mobile.data.OnlineSubtitles.Candidate>>(emptyList())
    var picked by mutableStateOf<Set<String>>(emptySet())
    var adding by mutableStateOf(false)
}

/**
 * 面板底部固定栏的「添加所选」：结果几十条时选好直接点，不用滑到列表底。
 * 只在有搜索结果时由面板层挂上；没选时禁用、数量实时更新，语义与以前一致。
 */
@Composable
private fun OnlineSubtitleAddBar(session: PlayerSession, state: OnlineSubtitleState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
    )
    Button(
        enabled = state.picked.isNotEmpty() && !state.adding,
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 12.dp),
        onClick = {
            state.adding = true
            val chosen = state.results.filter { (it.source.key + "|" + it.id) in state.picked }
            scope.launch {
                val added = mutableListOf<com.github.tvbox.osc.mobile.data.ExternalSubtitle>()
                var failed = 0
                for (candidate in chosen) {
                    val path = withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.github.tvbox.osc.mobile.data.OnlineSubtitles.resolve(context, candidate)
                    }
                    if (path.isNotBlank()) {
                        added += com.github.tvbox.osc.mobile.data.ExternalSubtitle(
                            path, candidate.name.ifBlank { candidate.id } + "（" + candidate.source.name + "）",
                        )
                    } else failed++
                }
                state.adding = false
                if (added.isNotEmpty()) {
                    session.addExternalSubtitles(added)
                    AppToast.show(context, "已添加 ${added.size} 条" + if (failed > 0) "，$failed 条失败" else "")
                    onDismiss()
                } else {
                    AppToast.show(context, "字幕下载失败，换一条试试")
                }
            }
        },
    ) { Text(if (state.adding) "添加中…" else "添加所选（${state.picked.size}）") }
}

/**
 * 字幕搜索默认词智能缩短：长标题整串搜往往搜不到、手动删又慢。
 * 规则：先提取番号（FC2-PPV-数字、字母-数字如 NPJS-296，丢弃 -ltx 等后缀）；
 * 无番号则去集名后缀（" · 1"、第X集/EPx）、括号标签与画质词，保留核心片名；
 * 提取结果为空时保留原标题。用户仍可在输入框里改。
 */
private fun subtitleSearchKeyword(title: String): String {
    val raw = title.trim()
    if (raw.isEmpty()) return raw
    Regex("""(?i)FC2[-_ ]?(PPV[-_ ]?)?(\d{5,})""").find(raw)?.let { m ->
        return if (m.groupValues[1].isNotEmpty()) "FC2-PPV-" + m.groupValues[2] else "FC2-" + m.groupValues[2]
    }
    Regex("""(?i)\b([A-Z]{2,6})-(\d{2,5})\b""").find(raw)?.let { m ->
        return m.groupValues[1].uppercase() + "-" + m.groupValues[2]
    }
    var core = raw.substringBefore(" · ").trim()
    core = core.replace(Regex("""[【\[(（][^】\])）]*[】\])）]"""), " ")
    core = core.replace(Regex("""(?i)\b(1080p|720p|480p|2160p|4k|8k|hd|fhd|uhd)\b"""), " ")
    core = core.replace(Regex("""\s*(第\s*\d+\s*[集话期]|EP\s*\d+|E\d{1,3})\s*$""", RegexOption.IGNORE_CASE), "")
    core = core.replace(Regex("""\s+"""), " ").trim(' ', '-', '_', '·')
    return core.ifBlank { raw }
}

/** 在线字幕：四源搜索（高清字幕/迅雷/开放字幕/字幕猫），多选添加。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnlineSubtitleSection(session: PlayerSession, state: OnlineSubtitleState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    PanelSection("在线字幕", compact = true)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
        // 点搜索框键盘弹起后，把整行（输入框+搜索按钮）自动滚到键盘上方，
        // 不用再手动滑动找搜索栏；面板 imePadding 已让出键盘高度。
        val searchRowRequester = remember { BringIntoViewRequester() }
        var searchFocused by remember { mutableStateOf(false) }
        val keyboard = LocalSoftwareKeyboardController.current
        val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
        // 键盘动画落定、insets 变化后再补滚一次，聚焦瞬间滚的时机太早
        LaunchedEffect(imeBottom, searchFocused) {
            if (searchFocused && imeBottom > 0.dp) {
                runCatching { searchRowRequester.bringIntoView() }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.bringIntoViewRequester(searchRowRequester),
        ) {
            TextField(
                value = state.keyword,
                onValueChange = { state.keyword = it },
                singleLine = true,
                placeholder = { Text("片名", fontSize = 13.sp) },
                trailingIcon = if (state.keyword.isNotEmpty()) {
                    {
                        IconButton(onClick = { state.keyword = "" }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.Clear,
                                contentDescription = "清空片名",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(AppRadius.Md),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).height(52.dp).onFocusChanged { focusState ->
                    searchFocused = focusState.isFocused
                    if (focusState.isFocused) {
                        scope.launch {
                            kotlinx.coroutines.delay(300)
                            runCatching { searchRowRequester.bringIntoView() }
                        }
                    }
                },
            )
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = !state.searching && state.keyword.isNotBlank(),
                onClick = {
                    // 收键盘让结果列表露出来，不用手动关
                    keyboard?.hide()
                    state.searching = true
                    state.searched = false
                    scope.launch {
                        state.results = withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.github.tvbox.osc.mobile.data.OnlineSubtitles.search(
                                context, state.keyword.trim(), session.episodeTitle,
                            )
                        }
                        state.picked = emptySet()
                        state.searching = false
                        state.searched = true
                    }
                },
            ) { Text(if (state.searching) "搜索中" else "搜索") }
        }
        if (state.searching) {
            Row(
                Modifier.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("正在逐源搜索…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (state.searched && state.results.isEmpty()) {
            Text(
                "没搜到字幕，换个片名再试",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        }
        if (state.results.isNotEmpty()) {
            Text(
                "点选多条，再点添加（第一条设为当前，其余可切换/删除）",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 6.dp),
            )
        }
        state.results.forEach { candidate ->
            val key = candidate.source.key + "|" + candidate.id
            PanelRow(
                title = candidate.name.ifBlank { candidate.id },
                detail = listOfNotNull(
                    "来源：" + candidate.source.name,
                    candidate.format.takeIf { it.isNotBlank() }?.uppercase(),
                    candidate.language.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                selected = key in state.picked,
                compact = true,
            ) {
                if (!state.adding) state.picked = if (key in state.picked) state.picked - key else state.picked + key
            }
        }
    }
}

/** 弹幕设置：开关 + 带重置的滑条，拖动实时预览、松手持久化 */
@Composable
private fun DanmakuSettingsContent(session: PlayerSession, onOpenStyle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val style = com.github.tvbox.osc.mobile.ui.danmaku.rememberDanmakuStyleState { session.refreshDanmakuStyle() }
    // 拖动期间的全部当前值：任何一根滑条变化都用整组值做引擎预览
    var lines by remember { mutableStateOf(DanmuHelper.getMaxLine()) }
    var scale by remember { mutableStateOf(DanmuHelper.getSizeScale()) }
    var speed by remember { mutableStateOf(DanmuHelper.getSpeed()) }
    var alpha by remember { mutableStateOf(DanmuHelper.getAlpha()) }
    var stroke by remember { mutableStateOf(DanmuHelper.getStroke()) }

    fun preview() = session.previewDanmakuSettings(lines, scale, speed, alpha, stroke)
    fun commit() = session.commitDanmakuSettings(lines, scale, speed, alpha, stroke)

    Column {
        Text(
            text = "拖动实时生效，松手保存",
            fontSize = 11.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 6.dp),
        )
        com.github.tvbox.osc.mobile.ui.danmaku.DanmakuStylePreview(style, stroke = stroke.toFloat())
        Spacer(Modifier.height(6.dp))
        // 随机色与渐变色互斥：打开一个自动关掉另一个
        ProSwitchRow(
            title = "随机彩色",
            checked = style.colorMode == com.github.tvbox.osc.player.danmu.DanmuStyle.COLOR_RANDOM,
        ) { value ->
            style.selectMode(
                if (value) com.github.tvbox.osc.player.danmu.DanmuStyle.COLOR_RANDOM
                else com.github.tvbox.osc.player.danmu.DanmuStyle.COLOR_ORIGINAL,
            )
        }
        ProSwitchRow(
            title = "渐变彩色",
            checked = style.colorMode == com.github.tvbox.osc.player.danmu.DanmuStyle.COLOR_GRADIENT,
        ) { value ->
            style.selectMode(
                if (value) com.github.tvbox.osc.player.danmu.DanmuStyle.COLOR_GRADIENT
                else com.github.tvbox.osc.player.danmu.DanmuStyle.COLOR_ORIGINAL,
            )
        }
        PanelRow(
            title = "外观、色池与字体",
            detail = com.github.tvbox.osc.mobile.ui.danmaku.DanmakuFontStore.nameOf(style.font),
            icon = androidx.compose.material.icons.Icons.Rounded.Palette,
            onClick = onOpenStyle,
        )
        DanmakuEffectsSettings(onChanged = { session.refreshDanmakuStyle() })

        ProSettingSlider(
            label = "显示行数",
            value = lines.toFloat(),
            range = 1f..10f,
            valueLabel = "$lines 行",
            onReset = {
                lines = 6
                preview()
                commit()
            },
            onChange = {
                lines = it.toInt()
                preview()
            },
            onCommit = { commit() },
        )

        ProSettingSlider(
            label = "字体大小",
            value = scale,
            range = 0.5f..2f,
            valueLabel = "${(scale * 100).toInt()}%",
            onReset = {
                scale = 1f
                preview()
                commit()
            },
            onChange = {
                scale = it
                preview()
            },
            onCommit = { commit() },
        )

        ProSettingSlider(
            label = "弹幕速度",
            value = speed,
            range = 0.5f..2.5f,
            valueLabel = "${(speed * 100).toInt()}%",
            onReset = {
                speed = 1f
                preview()
                commit()
            },
            onChange = {
                speed = it
                preview()
            },
            onCommit = { commit() },
        )

        ProSettingSlider(
            label = "不透明度",
            value = alpha,
            range = 0.1f..1f,
            valueLabel = "${(alpha * 100).toInt()}%",
            onReset = {
                alpha = 1f
                preview()
                commit()
            },
            onChange = {
                alpha = it
                preview()
            },
            onCommit = { commit() },
        )

        ProSettingSlider(
            label = "弹幕描边",
            value = stroke.toFloat(),
            range = 0f..7f,
            valueLabel = stroke.toString(),
            onReset = {
                stroke = 0
                preview()
                commit()
            },
            onChange = {
                stroke = it.toInt()
                preview()
            },
            onCommit = { commit() },
        )

    }
}

/** 弹幕时延：提前/延后 + 分钟/秒微调 + 快捷档 */
@Composable
private fun DanmakuDelayContent(session: PlayerSession, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val initial = session.danmakuOffsetMs
    var ahead by remember { mutableStateOf(initial >= 0) }
    var minutes by remember { mutableStateOf((kotlin.math.abs(initial) / 60_000L).toInt()) }
    var seconds by remember {
        mutableStateOf(String.format("%.1f", (kotlin.math.abs(initial) % 60_000L) / 1000f))
    }

    fun currentOffsetMs(): Long {
        val total = (minutes.coerceIn(0, 120) * 60_000L) + ((seconds.toFloatOrNull() ?: 0f) * 1000).toLong()
        return (if (ahead) total else -total).coerceIn(-7_200_000L, 7_200_000L)
    }

    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "可以直接按分钟和秒调整整体弹幕时间，正值提前，负值延后。",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        // 当前值卡
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadius.Md))
                .background(scheme.surfaceContainerHighest)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = session.formatDanmakuOffset(currentOffsetMs()),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "支持 0 到 120 分钟，秒数精确到 0.1 秒",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(14.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = ahead,
                onClick = { ahead = true },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("提前", fontSize = 13.sp) }
            SegmentedButton(
                selected = !ahead,
                onClick = { ahead = false },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("延后", fontSize = 13.sp) }
        }
        Spacer(Modifier.height(12.dp))
        DelayAdjustCard(
            title = "分钟",
            subtitle = "可以直接输入自定义分钟数",
            valueLabel = "$minutes 分钟",
            onMinus = { if (minutes > 0) minutes-- },
            onPlus = { if (minutes < 120) minutes++ },
        ) { value -> minutes = (value.toIntOrNull() ?: 0).coerceIn(0, 120) }
        Spacer(Modifier.height(12.dp))
        DelayAdjustCard(
            title = "秒",
            subtitle = "可以直接输入自定义秒数",
            valueLabel = "$seconds 秒",
            onMinus = {
                val current = ((seconds.toFloatOrNull() ?: 0f) - 0.1f).coerceAtLeast(0f)
                seconds = String.format("%.1f", current)
            },
            onPlus = {
                val current = ((seconds.toFloatOrNull() ?: 0f) + 0.1f).coerceAtMost(59.9f)
                seconds = String.format("%.1f", current)
            },
        ) { value ->
            seconds = String.format("%.1f", (value.toFloatOrNull() ?: 0f).coerceIn(0f, 59.9f))
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "延后1分" to -60_000L,
                "延后10秒" to -10_000L,
                "重置" to 0L,
                "提前10秒" to 10_000L,
                "提前1分" to 60_000L,
            ).forEach { (label, offset) ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(AppRadius.Pill))
                        .background(scheme.secondaryContainer)
                        .clickable {
                            if (offset == 0L) {
                                ahead = true
                                minutes = 0
                                seconds = "0.0"
                            } else {
                                ahead = offset > 0
                                minutes = (kotlin.math.abs(offset) / 60_000L).toInt()
                                seconds = String.format("%.1f", (kotlin.math.abs(offset) % 60_000L) / 1000f)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(label, fontSize = 13.sp, color = scheme.onSecondaryContainer)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                Text("取消", fontSize = 13.sp)
            }
            Spacer(Modifier.width(12.dp))
            Button(
                onClick = {
                    session.setDanmakuOffset(currentOffsetMs())
                    onDismiss()
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("确认", fontSize = 13.sp)
            }
        }
    }
}

/** 分钟/秒微调卡：标题 + 当前值 + 加减钮 + 数字输入框 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DelayAdjustCard(
    title: String,
    subtitle: String,
    valueLabel: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onInput: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val cardRequester = remember { BringIntoViewRequester() }
    Column(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(cardRequester)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(valueLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onMinus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "减少", modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onPlus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = "增加", modifier = Modifier.size(22.dp))
            }
        }
        TextField(
            value = text,
            onValueChange = { value ->
                text = value
                onInput(value)
            },
            singleLine = true,
            placeholder = { Text(if (title == "分钟") "输入分钟数" else "输入秒数，可带小数", fontSize = 13.sp) },
            suffix = { Text(if (title == "分钟") "分" else "秒", fontSize = 13.sp) },
            shape = RoundedCornerShape(AppRadius.Md),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
            modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
                if (state.isFocused) {
                    scope.launch {
                        kotlinx.coroutines.delay(300)
                        runCatching { cardRequester.bringIntoView() }
                    }
                }
            },
        )
    }
}

internal fun TrackInfoBean.label(): String = name.ifBlank { "轨道 $trackId" }
