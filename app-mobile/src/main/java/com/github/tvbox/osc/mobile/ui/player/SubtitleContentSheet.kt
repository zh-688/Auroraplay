package com.github.tvbox.osc.mobile.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.data.ExternalSubtitle
import com.github.tvbox.osc.mobile.data.HawkKeys
import com.orhanobut.hawk.Hawk
import com.github.tvbox.osc.subtitle.SubtitleLoadSuccessResult
import com.github.tvbox.osc.subtitle.SubtitleLoader

private data class SubtitleCueLine(val startMs: Long, val endMs: Long, val text: String)

/**
 * 字幕内容页状态上提：自动定位/定位当前/搜索控件在面板标题行最右侧，
 * 列表在内容区，两处共用这一份状态（横屏抽屉/竖屏底栏/详情内嵌同一标题行）。
 * [currentIndex] 由列表回写（定位按钮是否可用），[locateRequests] 是点「定位当前」
 * 的计数，列表监听它滚动；其余字段标题行直接读写。
 */
internal class SubtitleContentState {
    var query by mutableStateOf("")
    var searchExpanded by mutableStateOf(false)
    var autoLocate by mutableStateOf(Hawk.get(HawkKeys.SUB_CONTENT_AUTO_LOCATE, true))
    var currentIndex by mutableStateOf(-1)
    var locateRequests by mutableStateOf(0)
        private set

    fun setAutoLocate(value: Boolean) {
        autoLocate = value
        Hawk.put(HawkKeys.SUB_CONTENT_AUTO_LOCATE, value)
    }

    fun requestLocate() {
        locateRequests++
    }

    /** 清空并关闭搜索：恢复标题与右侧控件，列表回到全量 */
    fun closeSearch() {
        query = ""
        searchExpanded = false
    }
}

/**
 * 标题行最右侧控件：自动定位开关 +「定位当前」+ 搜索图标（最右），触控均 ≥40dp。
 * 点搜索后输入框在标题行展开占满可用宽（标题让位由 PlayerPanel 处理）并自动聚焦，
 * 清空/关闭恢复。颜色全走 MaterialTheme：浮层是固定深色 scheme，详情内嵌跟随主题。
 */
@Composable
internal fun RowScope.SubtitleContentHeaderActions(state: SubtitleContentState) {
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state.searchExpanded) {
        if (state.searchExpanded) {
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        }
    }
    if (state.searchExpanded) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { state.query = it },
            singleLine = true,
            placeholder = { Text("搜索字幕内容", fontSize = 13.sp) },
            trailingIcon = {
                IconButton(
                    onClick = {
                        state.closeSearch()
                        keyboard?.hide()
                    },
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Rounded.Clear,
                        contentDescription = "清空并关闭搜索",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            modifier = Modifier.weight(1f).height(48.dp).focusRequester(searchFocus),
        )
    } else {
        Switch(
            checked = state.autoLocate,
            onCheckedChange = { state.setAutoLocate(it) },
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
            // 约束到 40dp 高：触控仍 ≥40dp，又不把标题行撑高（默认最小触控 48dp）
            modifier = Modifier.height(40.dp),
        )
        Spacer(Modifier.width(2.dp))
        Text("自动定位", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
        TextButton(
            onClick = { state.requestLocate() },
            enabled = state.currentIndex >= 0,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            modifier = Modifier.height(40.dp),
        ) { Text("定位当前", fontSize = 12.sp) }
        IconButton(
            onClick = { state.searchExpanded = true },
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                Icons.Rounded.Search,
                contentDescription = "搜索字幕内容",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 字幕全文查看：外挂/在线文本字幕整表（时间 + 文本），可搜索、点条目跳转，
 * 当前播放句高亮；自动定位开关（默认开、持久化）决定是否跟随滚动，
 * 关时手动滑不回跳，可点「定位当前」手动滚过去。解析复用播放用的 SubtitleLoader，
 * 与实际显示同一套格式支持（srt/ass/vtt 等）。
 * 内挂字幕是流内轨道、没有整表文本，进不了这里（面板里已说明）。
 */
@Composable
internal fun SubtitleContentList(
    session: PlayerSession,
    track: ExternalSubtitle,
    secondary: Boolean,
    state: SubtitleContentState,
) {
    var cues by remember(track.url) { mutableStateOf<List<SubtitleCueLine>?>(null) }
    var failed by remember(track.url) { mutableStateOf(false) }
    LaunchedEffect(track.url) {
        SubtitleLoader.loadSubtitle(track.url, object : SubtitleLoader.Callback {
            override fun onSuccess(result: SubtitleLoadSuccessResult?) {
                val captions = result?.timedTextObject?.captions
                if (captions.isNullOrEmpty()) {
                    failed = true
                    return
                }
                cues = captions.values.mapNotNull { cue ->
                    val text = cleanCueText(cue.content)
                    if (text.isBlank()) null
                    else SubtitleCueLine(
                        startMs = (cue.start?.mseconds ?: 0).toLong(),
                        endMs = (cue.end?.mseconds ?: 0).toLong(),
                        text = text,
                    )
                }.sortedBy { it.startMs }
                if (cues.isNullOrEmpty()) failed = true
            }

            override fun onError(exception: Exception?) {
                failed = true
            }
        })
    }
    // 延时与显示一致：正数延后，句子的实际出现时间 = 原始时间 + 延时
    val delay = if (secondary) session.secondarySubtitleDelay else session.subtitleDelay
    val position = session.position
    val all = cues.orEmpty()
    val shown = remember(all, state.query) {
        if (state.query.isBlank()) all else all.filter { it.text.contains(state.query.trim(), ignoreCase = true) }
    }
    val currentIndex = shown.indexOfFirst {
        position in (it.startMs + delay)..(it.endMs + delay).coerceAtLeast(it.startMs + delay)
    }
    val listState = rememberLazyListState()
    // 当前句回写给标题行：「定位当前」是否可用与它一致
    SideEffect { state.currentIndex = currentIndex }
    // 自动定位开且未展开搜索时跟随当前句（打开、当前句变化、关搜索、重新打开开关都会定位）；
    // 开关关或搜索中不自动滚，手动滑不会被下一句拽回去，高亮与点行跳转不受影响
    LaunchedEffect(currentIndex, state.autoLocate, state.searchExpanded) {
        if (state.autoLocate && !state.searchExpanded && currentIndex >= 0) {
            listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }
    // 标题行点「定位当前」：计数变化时滚到当前句（搜索中列表是过滤结果，同样定位）
    LaunchedEffect(state.locateRequests) {
        if (state.locateRequests > 0 && currentIndex >= 0) {
            listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }
    // 控件已移到标题行，列表直接顶到标题行下方，省一行
    Column(Modifier.fillMaxSize()) {
        when {
            failed -> Text(
                "这条字幕读不出内容，换一条试试",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            )
            cues == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            shown.isEmpty() -> Text(
                "没搜到包含「${state.query}」的句子",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            )
            else -> LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(shown, key = { index, cue -> "${cue.startMs}-$index" }) { index, cue ->
                    val current = index == currentIndex
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (current) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                            )
                            .clickable { session.seekTo((cue.startMs + delay).coerceAtLeast(0L)) }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text(
                            formatCueTime(cue.startMs + delay),
                            fontSize = 12.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 10.dp, top = 1.dp),
                        )
                        Text(
                            cue.text,
                            fontSize = 14.sp,
                            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private fun cleanCueText(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    return raw
        .replace(Regex("\\{[\\s\\S]*?\\}"), "")
        .replace(Regex("<[^>]+>"), "")
        .replace("\\N", "\n")
        .replace("\\n", "\n")
        .lines().map { it.trim() }.filter { it.isNotEmpty() }
        .joinToString("\n")
}

private fun formatCueTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0L)) / 1000
    val h = total / 3600
    val m = total / 60 % 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
