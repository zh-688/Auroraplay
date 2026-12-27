package com.github.tvbox.osc.mobile.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity

enum class SystemBarIconPriority { Wallpaper, Home, Page }

/** 转场中保留的退出页面不再控制窗口图标，所有权立即交给目标页面。 */
internal val LocalSystemBarIconClaimsEnabled = compositionLocalOf { true }

/** Higher layers win even when a background is recreated during a page transition. */
object SystemBarIcons {
    /** null = 不声明这一栏，交给其他声明或默认；状态栏与导航栏分别取胜者。 */
    data class Appearance(val lightStatusIcons: Boolean?, val lightNavigationIcons: Boolean?)

    class Claim(lightIcons: Boolean?) {
        internal var appearance by mutableStateOf(Appearance(lightIcons, lightIcons))
        internal var priority by mutableStateOf(SystemBarIconPriority.Page)
    }

    val claims = mutableStateListOf<Claim>()
    private val observers = mutableSetOf<() -> Unit>()

    /** Equal priorities retain the order in which their pages were mounted. */
    val effective: Appearance
        get() = Appearance(
            lightStatusIcons = pick { it.lightStatusIcons },
            lightNavigationIcons = pick { it.lightNavigationIcons },
        )

    private fun pick(selector: (Appearance) -> Boolean?): Boolean? =
        claims.asReversed()
            .filter { selector(it.appearance) != null }
            .maxByOrNull { it.priority.ordinal }
            ?.let { selector(it.appearance) }

    internal fun update(claim: Claim, appearance: Appearance, priority: SystemBarIconPriority) {
        val changed = claim.appearance != appearance || claim.priority != priority || claim !in claims
        claim.appearance = appearance
        claim.priority = priority
        if (claim !in claims) claims.add(claim)
        if (changed) notifyObservers()
    }

    internal fun remove(claim: Claim) {
        if (claims.remove(claim)) notifyObservers()
    }

    /** 声明未变但窗口状态可能被系统重置时，强制按当前声明重写图标明暗。 */
    internal fun refresh() = notifyObservers()

    internal fun observe(observer: () -> Unit): () -> Unit {
        observers.add(observer)
        return { observers.remove(observer) }
    }

    private fun notifyObservers() {
        observers.toList().forEach { it() }
    }
}

/**
 * 声明当前页面背景该用浅色还是深色系统栏图标，状态栏与导航栏一起切换。
 * 值变化原地更新，保持栈内位置。
 */
@Composable
fun SystemBarIconClaim(lightIcons: Boolean) {
    SystemBarIconClaim(lightStatusIcons = lightIcons, lightNavigationIcons = lightIcons)
}

@Composable
fun SystemBarIconClaim(
    lightStatusIcons: Boolean?,
    lightNavigationIcons: Boolean?,
    priority: SystemBarIconPriority = SystemBarIconPriority.Page,
) {
    if (!LocalSystemBarIconClaimsEnabled.current) return
    val claim = remember { SystemBarIcons.Claim(lightStatusIcons) }
    SideEffect {
        SystemBarIcons.update(claim, SystemBarIcons.Appearance(lightStatusIcons, lightNavigationIcons), priority)
    }
    DisposableEffect(claim) {
        onDispose { SystemBarIcons.remove(claim) }
    }
}

/** Updates and removals apply before the next draw, including child effects in this composition. */
@Composable
internal fun SystemBarIconApplier(
    defaultLightIcons: Boolean,
    apply: (lightStatusIcons: Boolean, lightNavigationIcons: Boolean) -> Unit,
) {
    val currentDefault = rememberUpdatedState(defaultLightIcons)
    val currentApply = rememberUpdatedState(apply)
    // 订阅方向与状态栏 inset：退出全屏时释放隐藏的刷新发生在转屏和系统栏恢复动画之前，
    // 系统会在这段过程里按窗口默认样式（enableEdgeToEdge 的 light 风格=深色图标）重置明暗，
    // 把刷新覆盖掉，结果黑条已显示但时间/电量是黑图标看不见。方向或 inset 变化触发重组，
    // 下面的 SideEffect 在变化后的帧里按当前声明重写，盖过系统重置。
    @Suppress("UNUSED_VARIABLE") val orientation = LocalConfiguration.current.orientation
    @Suppress("UNUSED_VARIABLE") val statusBarTop = WindowInsets.statusBars.getTop(LocalDensity.current)
    val applyCurrent = remember {
        {
            val appearance = SystemBarIcons.effective
            currentApply.value(
                appearance.lightStatusIcons ?: currentDefault.value,
                appearance.lightNavigationIcons ?: currentDefault.value,
            )
        }
    }
    DisposableEffect(applyCurrent) {
        val stopObserving = SystemBarIcons.observe(applyCurrent)
        onDispose { stopObserving() }
    }
    SideEffect { applyCurrent() }
}

/** 背景色明暗粗判：均亮 < 0.5 视为深色底（浅色图标） */
internal fun Color.isDarkTone(): Boolean = (red + green + blue) / 3f < 0.5f
