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

/** 进入全屏时读取偏好；旋转按钮只覆盖本次全屏，退出后把方向交还给系统。 */
@Composable
internal fun rememberFullscreenRotation(fullscreen: Boolean, videoAspect: Float): () -> Unit {
    val activity = LocalActivity.current
    if (!fullscreen || activity == null) return {}

    var orientation by remember { mutableStateOf(PlaybackPrefs.fullscreenOrientation) }
    val requested = orientation.requestedOrientation(videoAspect)
    HideSystemBars()
    DisposableEffect(activity) {
        onDispose {
            activity.releaseOrientation()
        }
    }
    // 对照紫映 enterFullscreen 里同步 setRequestedOrientation：SideEffect 在组合提交时
    // 立即写方向，不等 LaunchedEffect 的下一帧协程，转屏与隐藏系统栏同帧起步。
    SideEffect { activity.requestedOrientation = requested }
    return {
        orientation = if (activity.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            FullscreenOrientation.LANDSCAPE
        } else {
            FullscreenOrientation.PORTRAIT
        }
    }
}
