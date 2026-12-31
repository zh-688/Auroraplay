package com.github.tvbox.osc.mobile.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import com.github.tvbox.osc.cache.RoomDataManger
import com.github.tvbox.osc.mobile.data.HistoryItem
import com.github.tvbox.osc.mobile.data.LibraryViewModel
import com.github.tvbox.osc.mobile.data.VodItem

/**
 * 收藏页，读取 Room 的 vodCollect 表（RoomDataManger）。
 * 横屏、竖屏、平板都走海报墙版式（LibraryWide.kt）。
 */
@Composable
fun FavoriteScreen(
    vm: LibraryViewModel,
    onOpenItem: (VodItem) -> Unit,
    onOpenSetting: () -> Unit = {},
) {
    // 离开收藏页停 Room 订阅（后台不再全表扫历史借封面）；回页
    // CinemaFavoriteScreen 的 loadFavorites 重订，与历史页对称。
    DisposableEffect(vm) { onDispose { vm.pauseFavorites() } }
    CinemaFavoriteScreen(vm, onOpenItem, onOpenSetting)
}

/**
 * 历史页，读取 Room 的 vodRecord 表（列化字段，带播放进度）。
 * 横屏、竖屏、平板都走海报墙版式（LibraryWide.kt）。
 */
@Composable
fun HistoryScreen(
    vm: LibraryViewModel,
    onOpenHistory: (HistoryItem) -> Unit,
    historyApi: String = RoomDataManger.currentHistoryApi(),
    onOpenSetting: () -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    // 历史改为进页面才订阅（冷启动不预加载）；接口切换时这里按新接口重新订阅。
    LaunchedEffect(historyApi) { vm.loadHistory(historyApi) }
    // 离开历史页停 Room 订阅（播放写历史不再整表重发）；回页上面 loadHistory 重订
    DisposableEffect(vm) { onDispose { vm.pauseHistory() } }
    if (state.historyApi == historyApi) CinemaHistoryScreen(vm, onOpenHistory, onOpenSetting)
}

/** 相对时间：X天前 / X小时前 / X分钟前 / 刚刚 */
internal fun formatRelativeTime(timeMillis: Long): String {
    val diff = System.currentTimeMillis() - timeMillis
    val days = diff / (24 * 3600_000L)
    val hours = diff / 3600_000L
    val minutes = diff / 60_000L
    return when {
        days > 0 -> "${days}天前"
        hours > 0 -> "${hours}小时前"
        minutes > 0 -> "${minutes}分钟前"
        else -> "刚刚"
    }
}

/** 时长格式：秒 -> HH:MM:SS 或 MM:SS */
internal fun formatDuration(seconds: Long): String {
    if (seconds < 0) return "00:00"
    val hours = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return if (hours > 0) {
        "%02d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
