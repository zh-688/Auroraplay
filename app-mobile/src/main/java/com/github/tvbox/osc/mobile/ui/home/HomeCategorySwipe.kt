@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.tvbox.osc.mobile.ui.home




import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import com.github.tvbox.osc.mobile.data.CategoryItem
import kotlin.math.abs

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
