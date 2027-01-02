package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.github.tvbox.osc.mobile.data.Episode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.github.tvbox.osc.mobile.data.PlaySource
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuEffectsSettings
import com.github.tvbox.osc.player.TrackInfoBean
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.PlayerHelper
import com.github.tvbox.osc.player.MyVideoView

/** 字幕面板内容（沿用旧结构） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubtitleSheetContent(
    session: PlayerSession,
    onDismiss: () -> Unit,
    onlineState: OnlineSubtitleState,
    secondaryOnlineState: OnlineSubtitleState,
    onlineScope: CoroutineScope,
    tab: Int = 0,
    onTabChange: (Int) -> Unit = {},
    onViewContent: (com.github.tvbox.osc.mobile.data.ExternalSubtitle, Boolean) -> Unit,
) {
    // 顶部四页签：功能越加越多，长条滚动找起来费劲；在线搜索常用，放「字幕」页签顶部显眼处
    val tabs = listOf("字幕", "副字幕", "样式", "延时")
    SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
    ) {
        tabs.forEachIndexed { index, label ->
            SegmentedButton(
                selected = tab == index,
                onClick = { onTabChange(index) },
                shape = SegmentedButtonDefaults.itemShape(index, tabs.size),
            ) { Text(label, fontSize = 13.sp) }
        }
    }
    val tracks = session.tracks(TrackKind.Subtitle)
    val external = session.externalTextTracks
    when (tab) {
        // 字幕：在线搜索在顶部（常用），下面是主字幕选择（关闭/外挂/内挂+内容）
        0 -> {
            // 在线字幕四源已原生实现，三版都能搜（曙光不再缺这一块）
            OnlineSubtitleSection(
                session, onlineState, onlineScope,
                localButton = {
                    LocalSubtitleButton(session, onlineScope, asSecondary = false, onDismiss = onDismiss)
                },
                hintTrailing = {
                    // 关主只关主、留在面板：副字幕照常显示，可接着只选副字幕
                    CloseSubtitleButton(selected = !session.subtitleOn) {
                        session.showSubtitle(false)
                    }
                },
            )
        if (external.isNotEmpty() || tracks.isNotEmpty()) PanelSection("已有字幕", compact = true)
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
                ExternalSubtitleActions(
                    deletable = session.addedExternalSubtitles.any { it.url == track.url },
                    onView = { onViewContent(track, false) },
                    onDelete = { session.removeExternalSubtitle(track.url) },
                )
            }
        }
        if (tracks.isEmpty() && external.isEmpty()) {
            Text(
                text = "这个视频没有内挂字幕",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        } else {
            tracks.forEachIndexed { index, track ->
                PanelRow(title = track.label(), selected = track.selected && session.subtitleOn &&
                    external.none { it.url == session.externalSubtitleUrl }, compact = true) {
                    session.selectTrack(TrackKind.Subtitle, track)
                    onDismiss()
                }
            }
        }
        }
        // 副字幕：副选择+内容。主正在用的外挂/在线条目不列（同一条不能既是主又是副）；
        // 主为内挂时 externalSubtitleUrl 为空，外挂全可作副
        1 -> {
        // 与主字幕同排版：搜索框+搜索+本地+关闭，搜到的添加为副字幕
        OnlineSubtitleSection(
            session, secondaryOnlineState, onlineScope,
            localButton = {
                LocalSubtitleButton(session, onlineScope, asSecondary = true, onDismiss = onDismiss)
            },
            hintTrailing = {
                CloseSubtitleButton(selected = session.secondarySubtitleUrl.isBlank()) {
                    session.selectSecondarySubtitle("")
                }
            },
        )
        val secondaryCandidates = external.filter { it.url != session.externalSubtitleUrl }
        if (secondaryCandidates.isEmpty()) {
            Text(
                text = if (external.isEmpty()) {
                    "副字幕从外挂/在线/本地字幕里选，可在上方选择本地字幕文件"
                } else {
                    "现在只有主字幕正在用的这一条，可在上方选择另一条本地字幕作副字幕"
                },
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        } else {
            PanelSection("已有字幕", compact = true)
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
                    ExternalSubtitleActions(
                        deletable = session.addedExternalSubtitles.any { it.url == track.url },
                        onView = { onViewContent(track, true) },
                        onDelete = { session.removeExternalSubtitle(track.url) },
                    )
                }
            }
        }
        }
        // 样式：字号/上移滑轨+颜色/描边
        2 -> {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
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
        // 页签已叫「样式」，不再重复分组标题；胶囊边缘落在边缘线，行距由触摸高自带
        FlowRow(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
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
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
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
        }
    }
}

/**
 * 外挂字幕行右边缘操作区：内容/删除各占固定 48dp 宽、42dp 高，
 * 不可删除的行也留空位，所有行右边缘与标题可用宽一致；主副页签共用。
 */
@Composable
private fun ExternalSubtitleActions(deletable: Boolean, onView: () -> Unit, onDelete: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.width(48.dp).height(42.dp).clickable(onClick = onView),
            contentAlignment = Alignment.Center,
        ) { Text("内容", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary) }
        if (deletable) {
            Box(
                Modifier.width(48.dp).height(42.dp).clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) { Text("删除", fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
        } else {
            Spacer(Modifier.width(48.dp))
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

/**
 * 在线字幕异步操作代次守卫（纯逻辑，可单测）：每次操作 begin 拿令牌，
 * finally 里只有令牌仍是当前一轮才复位 busy 标记，旧一轮被取消/超时
 * 回来不会把新一轮的 searching/adding 误清。
 */
internal class SubtitleOpGuard {
    private var current = 0L

    fun begin(): Long = ++current
    fun isCurrent(token: Long): Boolean = token == current

    /** 结束一轮：仍是当前轮才返回 true（调用方据此复位标记） */
    fun finish(token: Long): Boolean = isCurrent(token)
}

/** 在线字幕总超时：网络请求不可中断，超时只是不再等它，结果丢弃 */
internal const val ONLINE_SUBTITLE_SEARCH_TIMEOUT_MS = 35_000L
internal const val ONLINE_SUBTITLE_ADD_TIMEOUT_MS = 60_000L

/** 在线字幕搜索状态：上提到面板层，搜索区与悬浮「添加」钮共用 */
internal class OnlineSubtitleState {
    var keyword by mutableStateOf("")
    var searching by mutableStateOf(false)
    var searched by mutableStateOf(false)
    /** 本轮搜索失败/超时：结果已清空，与「没搜到」分开提示 */
    var searchFailed by mutableStateOf(false)
    var results by mutableStateOf<List<com.github.tvbox.osc.mobile.data.OnlineSubtitles.Candidate>>(emptyList())
    var picked by mutableStateOf<Set<String>>(emptySet())
    var adding by mutableStateOf(false)
    val searchGuard = SubtitleOpGuard()
    val addGuard = SubtitleOpGuard()
}

/**
 * 面板右下角悬浮的「添加」小钮：不占面板高度（原底部整栏太占空间），
 * 结果几十条时选好直接点，不用滑到列表底。
 * 只在有搜索结果时由面板层挂上；没选时禁用、数量实时更新，语义与以前一致。
 */
@Composable
internal fun androidx.compose.foundation.layout.BoxScope.OnlineSubtitleAddFab(
    session: PlayerSession,
    state: OnlineSubtitleState,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
    asSecondary: Boolean = false,
) {
    val context = LocalContext.current
    val enabled = state.picked.isNotEmpty() && !state.adding && !state.searching
    Button(
        // 搜索与添加互斥：添加中不许再搜（结果被清空会让悬浮钮卸载丢已下载），
        // 搜索中不许添加（结果马上要换）
        enabled = enabled,
        shape = RoundedCornerShape(AppRadius.Pill),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 0.dp),
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(end = 16.dp, bottom = 16.dp)
            .height(40.dp),
        onClick = click@{
            if (state.adding || state.searching) return@click
            state.adding = true
            val token = state.addGuard.begin()
            // 点击瞬间快照所选与片名：之后切页签/关面板/结果变化都不影响这一轮，
            // scope 在面板层不随悬浮钮卸载取消，已下载的不会丢
            val chosen = state.results.filter { (it.source.key + "|" + it.id) in state.picked }
            val titleAtStart = session.title
            scope.launch {
                try {
                    val outcome = withTimeoutOrNull(ONLINE_SUBTITLE_ADD_TIMEOUT_MS) {
                        val added = mutableListOf<com.github.tvbox.osc.mobile.data.ExternalSubtitle>()
                        val addedKeys = mutableListOf<String>()
                        var failed = 0
                        for (candidate in chosen) {
                            val path = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.github.tvbox.osc.mobile.data.OnlineSubtitles.resolve(context, candidate)
                            }
                            if (path.isNotBlank()) {
                                addedKeys += candidate.source.key + "|" + candidate.id
                                added += com.github.tvbox.osc.mobile.data.ExternalSubtitle(
                                    path, candidate.name.ifBlank { candidate.id } + "（" + candidate.source.name + "）",
                                )
                            } else failed++
                        }
                        Triple(added, failed, addedKeys.toList())
                    }
                    when {
                        outcome == null ->
                            AppToast.show(context, "字幕添加超时，已下载部分未套用，换一条试试")
                        session.title != titleAtStart ->
                            // 已换集：旧集字幕不套到新集上
                            AppToast.show(context, "已换集，字幕未添加")
                        outcome.first.isNotEmpty() -> {
                            // 添加成功的清勾选（重开面板不再残留），失败的保留可重试
                            state.picked = state.picked - outcome.third.toSet()
                            session.addExternalSubtitles(outcome.first, asSecondary = asSecondary)
                            AppToast.show(
                                context,
                                "已添加 ${outcome.first.size} 条" +
                                    if (outcome.second > 0) "，${outcome.second} 条失败" else "",
                            )
                            // 副字幕添加后留在面板确认，与本地副字幕一致
                            if (!asSecondary) onDismiss()
                        }
                        else -> AppToast.show(context, "字幕下载失败，换一条试试")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppToast.show(context, "字幕下载失败，换一条试试")
                } finally {
                    // 无论成功/失败/超时/取消都复位；代次守卫防旧轮误清新轮
                    if (state.addGuard.finish(token)) state.adding = false
                }
            }
        },
    ) {
        Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(5.dp))
        Text(if (state.adding) "添加中…" else "添加 ${state.picked.size}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * 字幕搜索默认词智能缩短：长标题整串搜往往搜不到、手动删又慢。
 * 规则：先提取作品编号（字母-数字如 ABC-123，丢弃 -ltx 等后缀）；
 * 无编号则去集名后缀（" · 1"、第X集/EPx）、括号标签与画质词，保留核心片名；
 * 提取结果为空时保留原标题。用户仍可在输入框里改。
 */
internal fun subtitleSearchKeyword(title: String): String {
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

/** 「关闭」与搜索/本地同高同形（42dp 胶囊），选中时主色描边+浅底 */
@Composable
private fun CloseSubtitleButton(selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) scheme.primary.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (selected) scheme.primary else scheme.onSurface,
        ),
        border = androidx.compose.foundation.BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) scheme.primary else scheme.outlineVariant,
        ),
        modifier = Modifier.height(42.dp),
    ) { Text("关闭", fontSize = 14.sp) }
}


/**
 * 本地字幕：系统文件选择器多选，复制到应用私有目录后入外挂列表。
 * 主字幕页签选完直接设为主字幕并关面板；副字幕页签选完设为副字幕、留在面板确认。
 * 不需要存储权限（走系统选择器授权），在线搜索路径不受影响。
 */
@Composable
private fun LocalSubtitleButton(
    session: PlayerSession,
    scope: CoroutineScope,
    asSecondary: Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var importing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty() || importing) return@rememberLauncherForActivityResult
        importing = true
        val titleAtStart = session.title
        scope.launch {
            try {
                val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.github.tvbox.osc.mobile.data.LocalSubtitles.importFiles(context, uris)
                }
                when {
                    session.title != titleAtStart ->
                        AppToast.show(context, "已换集，本地字幕未添加")
                    result.items.isNotEmpty() -> {
                        session.addExternalSubtitles(result.items, asSecondary = asSecondary)
                        AppToast.show(
                            context,
                            "已添加 ${result.items.size} 条本地字幕" +
                                if (result.failed > 0) "，${result.failed} 条失败" else "",
                        )
                        if (!asSecondary) onDismiss()
                    }
                    else -> AppToast.show(
                        context,
                        "本地字幕添加失败，支持 SRT/ASS/SSA/VTT/STL",
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppToast.show(context, "本地字幕添加失败，换个文件试试")
            } finally {
                importing = false
            }
        }
    }
    OutlinedButton(
        enabled = !importing,
        onClick = { picker.launch(arrayOf("*/*")) },
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        modifier = Modifier.height(42.dp),
    ) {
        Text(
            if (importing) "添加中…" else "本地",
            fontSize = 14.sp,
        )
    }
}

/** 在线字幕：四源搜索（高清字幕/迅雷/开放字幕/字幕猫），多选添加。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OnlineSubtitleSection(
    session: PlayerSession,
    state: OnlineSubtitleState,
    scope: CoroutineScope,
    localButton: @Composable () -> Unit,
    hintTrailing: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 3.dp)) {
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
            Row(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(AppRadius.Md))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = AppAlpha.BorderStrong),
                        RoundedCornerShape(AppRadius.Md),
                    )
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.keyword.isEmpty()) {
                        Text(
                            "片名",
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.foundation.text.BasicTextField(
                        value = state.keyword,
                        onValueChange = { state.keyword = it },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focusState ->
                            searchFocused = focusState.isFocused
                            if (focusState.isFocused) {
                                scope.launch {
                                    kotlinx.coroutines.delay(300)
                                    runCatching { searchRowRequester.bringIntoView() }
                                }
                            }
                        },
                    )
                }
                if (state.keyword.isNotEmpty()) {
                    IconButton(onClick = { state.keyword = "" }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.Clear,
                            contentDescription = "清空片名",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            Button(
                // 与添加互斥，理由见底栏
                enabled = !state.searching && !state.adding && state.keyword.isNotBlank(),
                onClick = click@{
                    if (state.searching || state.adding) return@click
                    // 收键盘让结果列表露出来，不用手动关
                    keyboard?.hide()
                    state.searching = true
                    state.searched = false
                    state.searchFailed = false
                    // 发起新搜索先清勾选与旧结果：失败时不留可误添加的旧条目
                    state.picked = emptySet()
                    state.results = emptyList()
                    val token = state.searchGuard.begin()
                    val keyword = state.keyword.trim()
                    val episode = session.episodeTitle
                    // scope 在面板层：切页签卸载搜索区不取消搜索，回来结果还在
                    scope.launch {
                        try {
                            val found = withTimeoutOrNull(ONLINE_SUBTITLE_SEARCH_TIMEOUT_MS) {
                                withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    com.github.tvbox.osc.mobile.data.OnlineSubtitles.search(
                                        context, keyword, episode,
                                    )
                                }
                            }
                            if (state.searchGuard.isCurrent(token)) {
                                if (found == null) {
                                    state.searchFailed = true
                                    AppToast.show(context, "字幕搜索超时，换个片名再试")
                                } else {
                                    state.results = found
                                }
                                state.searched = true
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            if (state.searchGuard.isCurrent(token)) {
                                state.searched = true
                                state.searchFailed = true
                                AppToast.show(context, "字幕搜索失败，换个片名再试")
                            }
                        } finally {
                            if (state.searchGuard.finish(token)) state.searching = false
                        }
                    }
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(42.dp),
            ) { Text(if (state.searching) "搜索中" else "搜索", fontSize = 14.sp) }
            Spacer(Modifier.width(4.dp))
            localButton()
            Spacer(Modifier.width(4.dp))
            hintTrailing()
        }
        if (state.searching) {
            Row(
                Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("正在逐源搜索…", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (state.searched && state.results.isEmpty()) {
            Text(
                if (state.searchFailed) "搜索失败，换个片名再试" else "没搜到字幕，换个片名再试",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp),
            )
        }
        if (state.results.isNotEmpty()) {
            PanelSection("搜索结果", compact = true)
            Text(
                "点选多条，再点添加（第一条设为当前，其余可切换/删除）",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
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
                if (!state.adding && !state.searching) state.picked = if (key in state.picked) state.picked - key else state.picked + key
            }
        }
    }
}
