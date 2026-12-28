package com.github.tvbox.osc.mobile.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import com.github.tvbox.osc.subtitle.SubtitleLoadSuccessResult
import com.github.tvbox.osc.subtitle.SubtitleLoader

private data class SubtitleCueLine(val startMs: Long, val endMs: Long, val text: String)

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
) {
    var cues by remember(track.url) { mutableStateOf<List<SubtitleCueLine>?>(null) }
    var failed by remember(track.url) { mutableStateOf(false) }
    var query by remember(track.url) { mutableStateOf("") }
    var searchExpanded by remember(track.url) { mutableStateOf(false) }
    var autoLocate by remember {
        mutableStateOf(Hawk.get(HawkKeys.SUB_CONTENT_AUTO_LOCATE, true))
    }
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
    val shown = remember(all, query) {
        if (query.isBlank()) all else all.filter { it.text.contains(query.trim(), ignoreCase = true) }
    }
    val currentIndex = shown.indexOfFirst {
        position in (it.startMs + delay)..(it.endMs + delay).coerceAtLeast(it.startMs + delay)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // 自动定位开且未展开搜索时跟随当前句（打开、当前句变化、关搜索、重新打开开关都会定位）；
    // 开关关或搜索中不自动滚，手动滑不会被下一句拽回去，高亮与点行跳转不受影响
    LaunchedEffect(currentIndex, autoLocate, searchExpanded) {
        if (autoLocate && !searchExpanded && currentIndex >= 0) {
            listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(searchExpanded) {
        if (searchExpanded) {
            runCatching { searchFocus.requestFocus() }
            keyboard?.show()
        }
    }
    Column(Modifier.fillMaxSize()) {
        // 顶部一行：左自动定位开关，右「定位当前」+ 搜索图标（最右）；
        // 点搜索展开输入框占满整行，清空/关闭收起并恢复全量
        if (searchExpanded) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text("搜索字幕内容", fontSize = 13.sp) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                query = ""
                                searchExpanded = false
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
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Switch(
                    checked = autoLocate,
                    onCheckedChange = {
                        autoLocate = it
                        Hawk.put(HawkKeys.SUB_CONTENT_AUTO_LOCATE, it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                Text("自动定位", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = {
                        if (currentIndex >= 0) scope.launch {
                            listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
                        }
                    },
                    enabled = currentIndex >= 0,
                    modifier = Modifier.height(40.dp),
                ) { Text("定位当前", fontSize = 12.sp) }
                IconButton(
                    onClick = { searchExpanded = true },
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
                "没搜到包含「$query」的句子",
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
