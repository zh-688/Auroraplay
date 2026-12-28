package com.github.tvbox.osc.mobile.ui.anim

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig
import com.github.tvbox.osc.mobile.ui.theme.MotionSpeed

/**
 * 统一按压反馈：按下缩到 [pressedScale]（卡片/按钮/胶囊 0.97，整行 0.99）并轻微变暗，
 * 松手按快档时长回弹，替代各处强弱不一的 ripple。
 * 开关在主题与外观 → 动效与反馈；关掉回系统 ripple，不会出现没有任何反馈。
 * 播放器内控件不接（不改原布局与手势区），全屏遮罩不接（缩放会露边）。
 */
@Composable
fun Modifier.pressFeedback(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f,
): Modifier {
    val config = LocalThemeConfig.current
    // 开关只决定按压时动不动，不决定有没有这一层：壁纸玻璃上带 graphicsLayer 与不带
    // 合成方式不同，关掉就撤层会让选项胶囊的半透明底色/描边被玻璃层吞掉、只剩文字
    //（动效与反馈页顶部「界面切换速度」实测）。两种状态同层，关时 scale/alpha 恒为 1。
    val enabled = config.pressFeedback && config.motion != MotionSpeed.OFF
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (enabled && pressed) pressedScale else 1f,
        AppMotion.fastSpec(),
        label = "pressScale",
    )
    val alpha by animateFloatAsState(
        if (enabled && pressed) 0.92f else 1f,
        AppMotion.fastSpec(),
        label = "pressAlpha",
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
        this.alpha = alpha
    }
}

@Composable
fun Modifier.pressClickable(
    enabled: Boolean = true,
    pressedScale: Float = 0.97f,
    onClick: () -> Unit,
): Modifier {
    val config = LocalThemeConfig.current
    val source = remember { MutableInteractionSource() }
    val pressOn = config.pressFeedback && config.motion != MotionSpeed.OFF
    // 两种状态修饰链结构一致（都带 pressFeedback 层），只差 indication：
    // 开 = 缩放变暗无水波纹，关 = 系统水波纹。结构随开关变会让胶囊样式跟着变样。
    return this.pressFeedback(source, pressedScale)
        .clickable(
            interactionSource = source,
            indication = if (pressOn) null else LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
        )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.pressCombinedClickable(
    pressedScale: Float = 0.97f,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    val config = LocalThemeConfig.current
    val source = remember { MutableInteractionSource() }
    val pressOn = config.pressFeedback && config.motion != MotionSpeed.OFF
    return this.pressFeedback(source, pressedScale)
        .combinedClickable(
            interactionSource = source,
            indication = if (pressOn) null else LocalIndication.current,
            onClick = onClick, onLongClick = onLongClick,
        )
}

/**
 * 列表滚动边缘渐隐：还能往上滚时顶边渐隐、还能往下滚时底边渐隐（各 24dp），
 * 到头自动消失，不闪。开关在主题与外观 → 动效与反馈，关掉直接原样。
 * 用离屏合成 + DstIn 遮罩，只作用于列表视口本身，不改内容排版；
 * 壁纸背景下渐隐透出的是壁纸而不是一块实色。
 */
fun Modifier.verticalEdgeFade(canScrollUp: Boolean, canScrollDown: Boolean): Modifier = composed {
    val enabled = LocalThemeConfig.current.listEdgeFade
    if (!enabled || (!canScrollUp && !canScrollDown)) {
        this
    } else {
        this
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val fade = 24.dp.toPx().coerceAtMost(size.height / 2f)
                if (canScrollUp) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black),
                            startY = 0f,
                            endY = fade,
                        ),
                        size = Size(size.width, fade),
                        blendMode = BlendMode.DstIn,
                    )
                }
                if (canScrollDown) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Black, Color.Transparent),
                            startY = size.height - fade,
                            endY = size.height,
                        ),
                        topLeft = Offset(0f, size.height - fade),
                        size = Size(size.width, fade),
                        blendMode = BlendMode.DstIn,
                    )
                }
            }
    }
}
