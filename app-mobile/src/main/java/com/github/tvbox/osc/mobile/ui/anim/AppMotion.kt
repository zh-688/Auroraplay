package com.github.tvbox.osc.mobile.ui.anim

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.PathEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Path
import com.github.tvbox.osc.mobile.ui.theme.DialogMotion
import com.github.tvbox.osc.mobile.ui.theme.MotionScene
import com.github.tvbox.osc.mobile.ui.theme.SceneMotion
import com.github.tvbox.osc.mobile.ui.theme.ThemeState

/**
 * 全 App 统一的界面切换动画规范。
 *
 * 之前各处混用：默认弹簧纯位移、自造 160ms 曲线、硬切、瞬间弹出，
 * 现在所有页面/子页面/弹层切换共用同一时长与缓动（Material emphasized：
 * 快出慢收），只是几何不同——页面左右滑、底部面板升起、右侧面板滑入、
 * 底部 tab 淡入淡出。
 */
object AppMotion {
    // 时长只剩三档：快 160（微交互/按压/选中色）/ 中 260（页面/弹窗/标签，
    // 「系统」样式也在这一档）/ 慢 360（底弹层/面板/数据条）。全部随
    // 「动效与反馈 → 界面切换速度」缩放，速度关 = 0；分场景转场样式
    // （SceneMotion）只选怎么动（移多远/淡不淡/缩不缩），不另设时长。
    const val FastMillis = 160
    const val MediumMillis = 260
    const val SlowMillis = 360

    private fun scaled(base: Int): Int =
        (base * ThemeState.config.value.motion.factor).toInt()

    /** 任意基准时长按界面切换速度缩放；速度关 = 0。硬编码时长（氛围交叉淡入等）走这里，不许绕过总闸 */
    fun scaledMillis(base: Int): Int = scaled(base)

    /** 界面切换速度是否关闭（总闸）：关 = 全部界面动画时长为 0 */
    val speedOff: Boolean get() = ThemeState.config.value.motion.factor == 0f

    /** 某场景当前选的转场样式 */
    fun sceneStyle(scene: MotionScene): SceneMotion = ThemeState.config.value.sceneMotion[scene]

    /** 某场景是否真的会播动画：速度开且该场景样式不是关闭 */
    fun sceneEnabled(scene: MotionScene): Boolean =
        !speedOff && sceneStyle(scene) != SceneMotion.OFF

    /** 弹窗/底弹层动画是否关闭（弹窗样式关，或速度总闸关） */
    val dialogOff: Boolean
        get() = speedOff || ThemeState.config.value.dialogMotion == DialogMotion.OFF

    /** 中档时长（毫秒）：页面与弹窗进出 */
    val Duration: Int get() = scaled(MediumMillis)
    val FastDuration: Int get() = scaled(FastMillis)
    val SlowDuration: Int get() = scaled(SlowMillis)

    /** 统一缓动：Material emphasized（快出慢收，底弹层上滑减速同走这条） */
    val Easing = CubicBezierEasing(0.20f, 0.0f, 0.0f, 1.0f)

    fun <T> spec(): TweenSpec<T> = tween(durationMillis = Duration, easing = Easing)
    fun <T> fastSpec(): TweenSpec<T> = tween(durationMillis = FastDuration, easing = Easing)
    fun <T> slowSpec(): TweenSpec<T> = tween(durationMillis = SlowDuration, easing = Easing)

    /** 已有独立时长语义处（自定义导航 NavMotion、底栏显隐）收口到这里，缓动统一 */
    fun <T> specWith(durationMillis: Int): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = Easing)

    /** 微交互时长 = 快档 */
    val MicroDuration: Int get() = FastDuration

    fun <T> microSpec(): TweenSpec<T> = fastSpec()

    /** 列表 animateItem 的位移：保留默认弹簧手感，动画关闭时直接落位不滑 */
    fun itemPlacementSpec(): FiniteAnimationSpec<IntOffset> =
        if (Duration == 0) snap()
        else spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = IntOffset(1, 1))

    /**
     * 页面前进：新页从右缘整幅滑入，旧页左移 1/4 视差。
     * 不叠淡入：整页 alpha 会给详情页（含 SurfaceView 播放器）加一层离屏合成，
     * 滑动中掉帧；纯位移走图层平移，最顺。
     */
    fun pageForward(): ContentTransform =
        slideInHorizontally(spec()) { it } togetherWith
            slideOutHorizontally(spec()) { -it / 4 }

    /** 页面返回：旧页从右缘整幅滑出，露出的旧页从 -1/4 位置复位（同样不淡入） */
    fun pageBackward(): ContentTransform =
        slideInHorizontally(spec()) { -it / 4 } togetherWith
            slideOutHorizontally(spec()) { it }

    /**
     * 仿系统默认 Activity 转场（@android:style/Animation.Activity）的 Compose
     * 复刻：单 Activity 没法真播窗口动画，借它的样子——新页只右移 96dp 起步
     * （不是整页滑入）、alpha 延迟 50ms 后 83ms 线性淡入，旧页左移 96dp 不淡出，
     * 缓动用它那条 fast_out_extra_slow_in 曲线。原先连它的 450ms 时长也照搬，
     * 结果同一速度档下只有「系统」比滑动/淡入/缩放慢一截、设置里标的 260ms
     * 对不上；现时长统一走中档 260ms 基准随速度缩放（关 0 / 快速 156 /
     * 标准 260 / 舒缓 364），与其它样式的区别只剩位移距离、淡入时机和曲线。
     */
    private val SystemEasing = PathEasing(
        Path().apply {
            moveTo(0f, 0f)
            cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
            cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
        },
    )

    private fun systemDuration(baseMillis: Int): Int =
        (baseMillis * ThemeState.config.value.motion.factor).toInt()

    fun systemPageForward(offsetPx: Int): ContentTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            tween(Duration, easing = SystemEasing),
        ) { offsetPx } + fadeIn(
            tween(systemDuration(83), delayMillis = systemDuration(50), easing = LinearEasing),
        ),
        initialContentExit = slideOutHorizontally(
            tween(Duration, easing = SystemEasing),
        ) { -offsetPx },
        targetContentZIndex = 1f,
    )

    /** 系统默认关闭转场：详情页右移 96dp、alpha 延迟 35ms 后 83ms 淡出；下层页从 -96dp 复位 */
    fun systemPageBackward(offsetPx: Int): ContentTransform = ContentTransform(
        targetContentEnter = slideInHorizontally(
            tween(Duration, easing = SystemEasing),
        ) { -offsetPx },
        initialContentExit = slideOutHorizontally(
            tween(Duration, easing = SystemEasing),
        ) { offsetPx } + fadeOut(
            tween(systemDuration(83), delayMillis = systemDuration(35), easing = LinearEasing),
        ),
        targetContentZIndex = -1f,
    )

    /** 底部 tab 切换：淡出后淡入（Material fadeThrough），不左右滑 */
    fun tabSwitch(): ContentTransform =
        fadeIn(tween(durationMillis = Duration, delayMillis = Duration / 3, easing = Easing)) togetherWith
            fadeOut(tween(durationMillis = Duration * 2 / 3, easing = Easing))

    /** 底部升起的面板（播放器竖屏弹层、底部选集面板）：慢档上滑减速 */
    fun sheetEnter(): EnterTransition = slideInVertically(slowSpec()) { it } + fadeIn(slowSpec())

    fun sheetExit(): ExitTransition = slideOutVertically(slowSpec()) { it } + fadeOut(slowSpec())

    /**
     * 详情简介（内嵌与弹窗形态）：纯淡入淡出，不位移、不改高度。
     * 之前整块下滑/上滑被否（不好看，且滑动中壁纸对齐测量易错位）；
     * 面板内壁纸与根层同取景，淡入时壁纸本身不变、只有文字浮现，
     * 下层页签文字只在淡入途中短暂透出，落位后被不透明壁纸层盖住。
     */
    fun introFadeEnter(): EnterTransition = fadeIn(spec())

    fun introFadeExit(): ExitTransition = fadeOut(spec())

    /** 右侧滑入的面板（播放器横屏弹层、剧情侧板） */
    fun panelEnter(): EnterTransition = slideInHorizontally(spec()) { it } + fadeIn(spec())

    fun panelExit(): ExitTransition = slideOutHorizontally(spec()) { it } + fadeOut(spec())

    /**
     * 详情页竖屏的平级面板：整块从播放器下缘刚性下滑落位、收回时上滑回下缘。
     * 不用 expand/shrink 高度动画：高度逐帧变会让面板内壁纸的 Crop 裁切和
     * 文字排版跟着挤压重排，看着发涩；也不叠淡入，半透明会透出下层页签文字。
     * 纯位移走图层平移，面板内容与壁纸相对位置全程不变（宿主负责 clipToBounds
     * 把滑出槽位的那截裁掉，不压到页签行和播放器）。简介不走这套（纯淡入，
     * 见 introFadeEnter），只有播放器平级面板（视轨/字幕等）用。
     */
    fun inlineEnter(): EnterTransition = slideInVertically(spec()) { -it }

    fun inlineExit(): ExitTransition = slideOutVertically(spec()) { -it }

    /** 弹层遮罩 */
    fun scrimEnter(): EnterTransition = fadeIn(spec())

    fun scrimExit(): ExitTransition = fadeOut(spec())

    /** 纯淡入淡出（海报查看、覆盖内容互换） */
    fun softFade(): ContentTransform = fadeIn(spec()) togetherWith fadeOut(spec())

    /** 缩放淡入：新页从 96% 放大落位，旧页缩到 98% 淡出 */
    fun scaleFade(): ContentTransform =
        (fadeIn(spec()) + scaleIn(spec(), initialScale = 0.96f)) togetherWith
            (fadeOut(spec()) + scaleOut(spec(), targetScale = 0.98f))

    /**
     * 按分场景设置选转场。[forward] 是前进方向，[systemOffsetPx] 是系统转场的
     * 96dp 位移（像素）。[tab] 为底部导航切换：纯淡入沿用原有的淡出后淡入，
     * 其余场景纯淡入是同时淡入淡出。关闭 = 无动画直接切换。
     */
    fun scene(
        style: SceneMotion,
        forward: Boolean,
        systemOffsetPx: Int,
        tab: Boolean = false,
    ): ContentTransform = when (style) {
        SceneMotion.SYSTEM ->
            if (forward) systemPageForward(systemOffsetPx) else systemPageBackward(systemOffsetPx)
        SceneMotion.SLIDE -> if (forward) pageForward() else pageBackward()
        SceneMotion.FADE -> if (tab) tabSwitch() else softFade()
        SceneMotion.SCALE_FADE -> scaleFade()
        SceneMotion.OFF -> ContentTransform(EnterTransition.None, ExitTransition.None)
    }
}
