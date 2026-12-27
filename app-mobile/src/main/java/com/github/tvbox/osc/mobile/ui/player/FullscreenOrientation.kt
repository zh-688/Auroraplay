package com.github.tvbox.osc.mobile.ui.player

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.github.tvbox.osc.mobile.ui.adaptive.releaseOrientation
import com.github.tvbox.osc.mobile.ui.theme.HideSystemBars

internal enum class FullscreenOrientation(val label: String) {
    AUTO("自动"), LANDSCAPE("横屏"), PORTRAIT("竖屏");

    fun requestedOrientation(videoAspect: Float): Int = when (this) {
        LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        AUTO -> if (videoAspect > 0f && videoAspect < 1f) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
}

/**
 * 进入全屏时读取偏好；旋转按钮只覆盖本次全屏，退出后把方向交还给系统。
 *
 * [exiting] 是退出保持期：竖屏详情进的横屏全屏，退出时不立刻把方向交还传感器
 * （UNSPECIFIED 要等传感器判定，转屏起步慢且时机不定），而是像紫映
 * getExitFullscreenOrientation 那样明确请求 USER_PORTRAIT，系统转屏动画立刻起步；
 * 保持期内系统栏继续隐藏，播放器仍铺满窗口随系统动画转回竖屏，转完才落回
 * 详情布局。保持期结束本组合退出，onDispose 交还方向，用户之后可自由转屏。
 */
@Composable
internal fun rememberFullscreenRotation(
    fullscreen: Boolean,
    videoAspect: Float,
    exiting: Boolean = false,
    exitRotate: Boolean = true,
): () -> Unit {
    val activity = LocalActivity.current
    if ((!fullscreen && !exiting) || activity == null) return {}

    var orientation by remember { mutableStateOf(PlaybackPrefs.fullscreenOrientation) }
    val requested = if (exiting) {
        ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
    } else {
        orientation.requestedOrientation(videoAspect)
    }
    // 全屏与退出保持期全程隐藏系统栏，落回详情本组合退出时恢复
    // （08abe43 行为；提前恢复的几轮实验实测更差，已回退）。
    HideSystemBars()
    DisposableEffect(activity) {
        onDispose {
            activity.releaseOrientation()
        }
    }
    // 对照紫映 enterFullscreen 里同步 setRequestedOrientation：SideEffect 在组合提交时
    // 立即写方向，不等 LaunchedEffect 的下一帧协程，转屏与隐藏系统栏同帧起步。
    // 退出保持期前两帧不写方向：等控件藏匿帧呈现后再请求竖屏，否则系统
    // 转屏画面会把还画着的全屏按钮一起缩放旋转（见 DetailScreen exitRotate）
    SideEffect { if (!exiting || exitRotate) activity.requestedOrientation = requested }
    return {
        orientation = if (activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            FullscreenOrientation.LANDSCAPE
        } else {
            FullscreenOrientation.PORTRAIT
        }
    }
}
