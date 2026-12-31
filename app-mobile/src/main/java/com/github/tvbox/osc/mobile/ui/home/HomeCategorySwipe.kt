@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.EmptyState
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.anim.verticalEdgeFade
import com.github.tvbox.osc.mobile.ui.theme.AppType

import androidx.compose.material.icons.rounded.Movie

import androidx.compose.material.icons.Icons

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperSurface
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.data.CategoryItem
import com.github.tvbox.osc.mobile.data.HomeUiState
import com.github.tvbox.osc.mobile.data.ListDisplayStyle
import com.github.tvbox.osc.mobile.data.LoadPhase
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.ui.adaptive.bottomNavClearance
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusTop
import com.github.tvbox.osc.mobile.ui.adaptive.tabContentPadding
import com.github.tvbox.osc.mobile.ui.component.StateHint
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged

/** 左右快速滑动切换上下一个分类 */
internal fun Modifier.swipeToSwitchCategory(
    classes: List<CategoryItem>,
    selectedTypeId: String,
    onSelect: (String) -> Unit,
): Modifier = pointerInput(classes, selectedTypeId) {
    val tracker = VelocityTracker()
    detectHorizontalDragGestures(
        onDragStart = { tracker.resetTracking() },
        onHorizontalDrag = { change, _ ->
            tracker.addPosition(change.uptimeMillis, change.position)
        },
        onDragEnd = {
            val velocityX = tracker.calculateVelocity().x
            val index = classes.indexOfFirst { it.id == selectedTypeId }
            if (abs(velocityX) >= 200f && index >= 0) {
                if (velocityX < 0f && index < classes.lastIndex) {
                    onSelect(classes[index + 1].id)
                } else if (velocityX > 0f && index > 0) {
                    onSelect(classes[index - 1].id)
                }
            }
        },
    )
}
