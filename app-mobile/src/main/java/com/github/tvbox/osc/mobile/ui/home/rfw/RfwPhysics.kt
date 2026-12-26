package com.github.tvbox.osc.mobile.ui.home.rfw

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.Density
import kotlin.math.abs
import kotlin.math.round

/*
 * Flutter 手感参数。数值取自 Flutter 框架源码：
 *   kLongPressTimeout = 500ms、kDoubleTapTimeout = 300ms（触摸判定阈值 Flutter 在 Android 上直接取系统值，不改）；
 *   ScrollPhysics 默认弹簧 SpringDescription.withDampingRatio(mass: 0.5, stiffness: 100, ratio: 1.1)；
 *   PageScrollPhysics：松手速度超过容差（约 1/(0.05·dpr) 逻辑像素/秒）就朝速度方向翻一页，否则就近吸附。
 */

/** Flutter 的手势判定参数（逻辑像素 → px） */
internal fun flutterViewConfiguration(base: ViewConfiguration, density: Density): ViewConfiguration =
    object : ViewConfiguration by base {
        override val longPressTimeoutMillis: Long get() = 500L
        override val doubleTapTimeoutMillis: Long get() = 300L
    }

/** Compose spring 按单位质量计：stiffness = k / m = 100 / 0.5 */
private val FlutterPageSpring = spring<Float>(dampingRatio = 1.1f, stiffness = 200f)

/** PageScrollPhysics + ScrollSpringSimulation 的复刻 */
