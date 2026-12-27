package com.github.tvbox.osc.mobile.ui.anim

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.github.tvbox.osc.mobile.ui.theme.isDarkTone
import com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 全 App 统一的底部弹层外壳（批次2先行，批次3 复用同一文件）：
 * 照详情页简介面板写法——全屏 Dialog（decorFitsSystemWindows=false）、
 * 透明遮罩不压暗只保留点空白/返回关闭、AppMotion.sheetEnter/Exit 升起滑出、
 * 两段式挂载（先不可见挂载下一帧再 visible，关闭先播退出再回调卸载）。
 * 不用 ModalBottomSheet：Material 自带动画时长/遮罩变暗与 AppMotion 对不上，
 * 代价是没有下拉拖拽关闭。容器实底 scheme.surface（壁纸下由 BaseThemeOverlay
 * 恢复原主题），顶部保留 40x4 拖拽柄图样与既有面板对齐，内容边距由各面板按 16dp 给。
 *
 * [content] 收到 close：close { 动作 } 先播退出动画再执行动作并回调 [onDismiss]，
 * 点选即关的面板用它，退出动画才播得出来；直接改父级状态卸载则无退出动画。
 * 父级程序化关闭（校验通过后卸载等）同样无退出动画，与原 ModalBottomSheet 一致。
 */
@Composable
fun AppBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(close: (after: () -> Unit) -> Unit) -> Unit,
) {
    BaseThemeOverlay {
        val scheme = MaterialTheme.colorScheme
        val scope = rememberCoroutineScope()
        var visible by remember { mutableStateOf(false) }
        var closing by remember { mutableStateOf(false) }
        // 两段式挂载：先不可见挂载、下一帧再 visible，出现动画才播得出来
        LaunchedEffect(Unit) {
            withFrameNanos { }
            if (!closing) visible = true
        }
        val close: (after: () -> Unit) -> Unit = { after ->
            if (!closing) {
                closing = true
                visible = false
                scope.launch {
                    delay(AppMotion.Duration.toLong())
                    after()
                    onDismiss()
                }
            }
        }
        Dialog(
            onDismissRequest = { close {} },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            // 弹窗有独立 Window，底部图标应跟随面板底色，而不是后面的页面
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let { window ->
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    window.isNavigationBarContrastEnforced = false
                    WindowCompat.getInsetsController(window, window.decorView)
                        .isAppearanceLightNavigationBars = !scheme.surface.isDarkTone()
                }
            }
            Box(Modifier.fillMaxSize()) {
                // 遮罩透明不压暗，只保留点空白关闭
                Box(
                    Modifier
                        .fillMaxSize()
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                        ) { close {} },
                )
                AnimatedVisibility(
                    visible = visible,
                    enter = AppMotion.sheetEnter(),
                    exit = AppMotion.sheetExit(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Column(
                        modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .background(scheme.surface)
                            // 拦截点击，不透传到遮罩误关
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                            ) { }
                            // 导航栏与键盘取并集：键盘弹起时面板整体抬到键盘上方，不重复叠加
                            .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
                    ) {
                        Box(
                            Modifier
                                .padding(vertical = 12.dp)
                                .width(40.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(scheme.onSurfaceVariant.copy(alpha = 0.3f))
                                .align(Alignment.CenterHorizontally),
                        )
                        content(close)
                    }
                }
            }
        }
    }
}
