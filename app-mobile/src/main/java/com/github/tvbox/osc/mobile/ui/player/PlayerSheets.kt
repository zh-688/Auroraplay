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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.github.tvbox.osc.player.MyVideoView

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
    MyVideoView.SCREEN_SCALE_DEFAULT,
    MyVideoView.SCREEN_SCALE_16_9,
    MyVideoView.SCREEN_SCALE_4_3,
    MyVideoView.SCREEN_SCALE_MATCH_PARENT,
    MyVideoView.SCREEN_SCALE_ORIGINAL,
    MyVideoView.SCREEN_SCALE_CENTER_CROP,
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
    // 在线字幕状态与 scope 提在面板互换层之上：切页签/关字幕面板/底栏卸载
    // 都不取消在途搜索与添加，searching/adding 不会永久卡 true，已下载不丢；
    // 换集（title 变）才换一份新状态
    val onlineScope = rememberCoroutineScope()
    val onlineState = remember(session.title) {
        OnlineSubtitleState().apply { keyword = subtitleSearchKeyword(session.title) }
    }
    // 副字幕搜索独立一份状态，结果/勾选不与主字幕串
    val secondaryOnlineState = remember(session.title) {
        OnlineSubtitleState().apply { keyword = subtitleSearchKeyword(session.title) }
    }
    // 面板之间互换（设置→弹幕样式等）淡入淡出，不再硬切；进出场仍由各面板自己的
    // sheetEnter/panelEnter 负责，AnimatedContent 首帧不播、只管互换。退出中的旧面板
    // 在新面板下层，其遮罩点不到（新面板遮罩整幅盖在上面），状态随淡出结束卸载。
    AnimatedContent(
        targetState = sheet,
        transitionSpec = {
            // 面板互换归弹窗类：弹窗动画关时直接切换
            if (AppMotion.dialogOff) {
                androidx.compose.animation.ContentTransform(
                    androidx.compose.animation.EnterTransition.None,
                    androidx.compose.animation.ExitTransition.None,
                )
            } else {
                AppMotion.softFade()
            }
        },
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
            empty = "暂无音轨信息",
            visible = visible,
            onPick = { session.selectTrack(TrackKind.Audio, it); onDismiss() },
            onDismiss = onDismiss,
        )

        PlayerSheet.VideoTrack -> TrackPopover(
            button = PlaybackPrefs.ChromeButton.VIDEO_TRACK,
            tracks = session.tracks(TrackKind.Video),
            empty = "暂无视轨信息",
            visible = visible,
            onPick = { session.selectTrack(TrackKind.Video, it); onDismiss() },
            onDismiss = onDismiss,
        )

        PlayerSheet.Subtitle -> {
            // 在线字幕搜索状态上提到面板层：「添加所选」要固定在面板底部栏，
            // 不随几十条结果列表滚动，选好直接点，不用滑到底
            var subtitleTab by remember(session.title) { mutableStateOf(0) }
            // 查看字幕全文：面板内切换到列表页，返回键回字幕面板
            var viewing by remember(session.title) {
                mutableStateOf<Pair<com.github.tvbox.osc.mobile.data.ExternalSubtitle, Boolean>?>(null)
            }
            val viewingTrack = viewing
            if (viewingTrack != null) {
                // 控件在标题行、列表在内容区，状态上提到这一层共用；换一条字幕重新建
                val contentState = remember(viewingTrack.first.url) { SubtitleContentState() }
                // 系统返回先退回字幕面板，不整层关面板（与标题栏返回同一动作）
                androidx.activity.compose.BackHandler(enabled = visible && current == sheet) {
                    viewing = null
                }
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
                // 无搜索结果时不显示悬浮钮；有结果但没选时禁用显示「添加 0」，语义不变。
                // 悬浮小钮不占面板高度，结果列表多露一截
                overlay = when {
                    subtitleTab == 0 && onlineState.results.isNotEmpty() ->
                        ({ OnlineSubtitleAddFab(session = session, state = onlineState, scope = onlineScope, onDismiss = onDismiss) })
                    subtitleTab == 1 && secondaryOnlineState.results.isNotEmpty() ->
                        ({ OnlineSubtitleAddFab(session = session, state = secondaryOnlineState, scope = onlineScope, onDismiss = onDismiss, asSecondary = true) })
                    else -> null
                },
            ) {
                SubtitleSheetContent(session = session, onDismiss = onDismiss, onlineState = onlineState, secondaryOnlineState = secondaryOnlineState, onlineScope = onlineScope, tab = subtitleTab, onTabChange = { subtitleTab = it }, onViewContent = { track, secondary -> viewing = track to secondary })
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
            CopyablePanelInfo("播放地址", address) {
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
            onOpen = onOpenSheet,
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

internal fun TrackInfoBean.label(): String = name.ifBlank { "轨道 $trackId" }
