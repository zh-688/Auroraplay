package com.github.tvbox.osc.mobile.ui.anim

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppSheetHandle
import com.github.tvbox.osc.mobile.ui.theme.dialogShape
import com.github.tvbox.osc.mobile.ui.theme.dialogTopShape

import com.github.tvbox.osc.mobile.ui.theme.AppIcon


import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass
import com.github.tvbox.osc.mobile.ui.theme.isDarkTone
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


/**
 * 去掉 Dialog 窗口自带的背景压暗（dimAmount 置 0 并清 FLAG_DIM_BEHIND）：
 * 弹窗整体背景不再压暗，背后页面保持原亮度。原生 Dialog 的详情/播放器
 * 面板同样调用，与居中弹窗/底部弹层一致。
 */
/** 居中弹窗统一宽度：左右各留 24dp，上限 360dp 紧凑版式（宽屏表单/网格类传 480dp） */
fun Modifier.appDialogWidth(max: androidx.compose.ui.unit.Dp = 360.dp): Modifier =
    this.padding(horizontal = 24.dp).widthIn(min = 280.dp, max = max).fillMaxWidth()

/** 弹窗动画样式开关（主题与外观 → 动效与反馈）：关=弹窗/底弹层直接出现消失 */
@Composable
private fun dialogMotionOff(): Boolean =
    com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig.current.dialogMotion ==
        com.github.tvbox.osc.mobile.ui.theme.DialogMotion.OFF

/** 弹窗内选中行统一圆角，与切换接口/站源选择一致 */
val AppDialogOptionShape = RoundedCornerShape(AppRadius.Md)

@Composable
fun ClearDialogDim() {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.let { window ->
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0f)
        }
    }
}

/**
 * 全 App 统一的底部弹层外壳（批次2先行，批次3 复用同一文件）：
 * 照详情页简介面板写法——全屏 Dialog（decorFitsSystemWindows=false）、
 * 遮罩透明不压暗 + 点空白/返回关闭、
 * AppMotion.sheetEnter/Exit 升起滑出、
 * 两段式挂载（先不可见挂载下一帧再 visible，关闭先播退出再回调卸载）。
 * 不用 ModalBottomSheet：Material 自带动画时长/遮罩变暗与 AppMotion 对不上，
 * 代价是没有下拉拖拽关闭。容器玻璃底（见 appDialogGlass）：壁纸下半透明罩透出壁纸同色，无壁纸回 scheme.surface 实底；文字走 DialogGlassOverlay 壁纸文字色。
 * 顶部圆角 20dp 与居中弹窗统一（28dp 实测整块发笨），保留 32x4 拖拽柄图样与既有面板对齐，
 * 内容边距由各面板按 16dp 给。
 *
 * [content] 收到 close：close { 动作 } 立即执行动作（点选即刻生效，不等动画），
 * 退出动画照常播，播完才回调 [onDismiss] 卸载；宿主 onPick 里不要再顺手关弹窗，
 * 否则提前卸载掐掉退出动画，关闭交给 [onDismiss]。
 * 父级程序化关闭（校验通过后卸载等）同样无退出动画，与原 ModalBottomSheet 一致。
 */
@Composable
fun AppBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(close: (after: () -> Unit) -> Unit) -> Unit,
) {
    DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
        val sheetMotionOff = dialogMotionOff()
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
                // 点选动作立即生效（样式/分类/筛选切换不等 320ms 退出动画），
                // 只延迟卸载让滑出动画播完；动作改的父级状态不卸载本弹层
                after()
                scope.launch {
                    delay(if (sheetMotionOff) 0L else AppMotion.SlowDuration.toLong())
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
                        .isAppearanceLightNavigationBars = !scheme.onSurface.isDarkTone()
                }
            }
            ClearDialogDim()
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
                    enter = if (sheetMotionOff) androidx.compose.animation.EnterTransition.None else AppMotion.sheetEnter(),
                    exit = if (sheetMotionOff) androidx.compose.animation.ExitTransition.None else AppMotion.sheetExit(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    Column(
                        modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            // 弹层最高留 24dp 点空白关闭区：横屏/键盘弹起时内容再高
                            // 也不顶出屏外把标题柄裁掉，内部滚动区随之收缩
                            .heightIn(
                                max = (LocalConfiguration.current.screenHeightDp - 24)
                                    .coerceAtLeast(240).dp,
                            )
                            .appDialogGlass(
                                solid = scheme.surface,
                                shape = dialogTopShape(),
                                borderFallback = scheme.outlineVariant,
                            )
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
                                .padding(vertical = 8.dp)
                                .width(AppSheetHandle.Width)
                                .height(AppSheetHandle.Height)
                                .clip(RoundedCornerShape(AppRadius.Pill))
                                .background(scheme.onSurfaceVariant.copy(alpha = AppAlpha.Handle))
                                .align(Alignment.CenterHorizontally),
                        )
                        content(close)
                    }
                }
            }
        }
    }
}


/**
 * nullable 目标弹窗退出期间保留最后一份内容：目标置空只改 visible，
 * 标题/回调捕获的仍是关闭前那份，退出动画播完才真正卸载。
 */
@Composable
fun <T> rememberRetained(value: T?): T? {
    var retained by remember { mutableStateOf(value) }
    SideEffect { if (value != null) retained = value }
    return value ?: retained
}

/**
 * 每次打开递增的代次。弹窗改 visible 常驻后，内部 remember 不再随卸载重置，
 * 输入框等状态以它为 key，行为回到从前「每次打开都是新的」；关闭期间不变，
 * 退出动画里内容不会先被清空。
 */
@Composable
fun rememberOpenEpoch(visible: Boolean): Int {
    var epoch by remember { mutableIntStateOf(0) }
    LaunchedEffect(visible) { if (visible) epoch++ }
    return epoch
}

/**
 * 全 App 统一的居中弹窗外壳（批次3）：直出直关的 Dialog 改走这里，
 * 进出都是 AppMotion 时长（320ms×动画倍率，关动画即时跟随）+ 淡入 + 0.96→1 缩放，
 * 背景不压暗（窗口 dim 清零）；关闭先播完退出动画才卸载。
 * 两段式挂载：visible 转 true 先以 progress=0 挂载、下一帧才动画到 1；
 * 转 false 动画回 0 后卸载。关闭期间整层拦截点击且忽略重复 dismiss，
 * 确认/取消回调在点击时已立即执行，这里只延迟视觉卸载。
 * 内容以打开代次为 key 重置内部状态（见 [rememberOpenEpoch]）。
 */
@Composable
fun AppDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    DialogGlassOverlay {
        var mounted by remember { mutableStateOf(visible) }
        val progress = remember { Animatable(0f) }
        val epoch = rememberOpenEpoch(visible)
        val dialogMotion = com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig.current.dialogMotion
        LaunchedEffect(visible, dialogMotion) {
            if (visible) {
                mounted = true
                if (dialogMotion == com.github.tvbox.osc.mobile.ui.theme.DialogMotion.OFF) {
                    progress.snapTo(1f)
                } else {
                    withFrameNanos { }
                    progress.animateTo(1f, AppMotion.spec())
                }
            } else if (mounted) {
                if (dialogMotion == com.github.tvbox.osc.mobile.ui.theme.DialogMotion.OFF) {
                    progress.snapTo(0f)
                } else {
                    progress.animateTo(0f, AppMotion.spec())
                }
                mounted = false
            }
        }
        if (mounted) {
            Dialog(
                onDismissRequest = { if (visible) onDismissRequest() },
                // DialogProperties 非 data class，无 copy：新构造传原字段，仅强制全宽窗口
                properties = DialogProperties(
                    dismissOnBackPress = properties.dismissOnBackPress,
                    dismissOnClickOutside = properties.dismissOnClickOutside,
                    securePolicy = properties.securePolicy,
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = properties.decorFitsSystemWindows,
                ),
            ) {
                // 背景不压暗：窗口 dim 清零，背后页面保持原亮度
                ClearDialogDim()
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    // 全屏窗口没有「窗口外」，点空白关闭靠这层遮罩；内容层吞掉卡片内点击不透传
                    Box(
                        Modifier
                            .fillMaxSize()
                            .pointerInput(visible, properties.dismissOnClickOutside) {
                                detectTapGestures {
                                    if (visible && properties.dismissOnClickOutside) onDismissRequest()
                                }
                            },
                    )
                    Box(
                        Modifier
                            // 内容最高留上下各 24dp：横屏长内容不再上下裁出屏外，
                            // 内部滚动/列表区拿到有限高后自行收缩，按钮不被顶走
                            .heightIn(
                                max = (LocalConfiguration.current.screenHeightDp - 48)
                                    .coerceAtLeast(240).dp,
                            )
                            .graphicsLayer {
                                alpha = progress.value
                                // 淡入放大：0.96→1；纯淡入/关：不缩放
                                val scale = if (dialogMotion ==
                                    com.github.tvbox.osc.mobile.ui.theme.DialogMotion.SCALE_FADE
                                ) {
                                    0.96f + 0.04f * progress.value
                                } else {
                                    1f
                                }
                                scaleX = scale
                                scaleY = scale
                            }
                            .pointerInput(Unit) { detectTapGestures { } },
                    ) {
                        key(epoch) { content() }
                    }
                    // 关闭动画期间拦截一切点击，防重复确认/删除
                    if (!visible) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { },
                        )
                    }
                }
            }
        }
    }
}

/**
 * M3 AlertDialog 的统一动画版，紧凑版式：宽统一 appDialogWidth（左右 24dp、上限 360dp）、圆角 20dp、内边距左右 16dp/上 16dp/下 8dp、图标居中（有图标时标题居中）、
 * 图标→标题 12dp、标题→正文 8dp、正文→按钮 4dp、按钮靠右间距 8dp；标题左缩进 12dp 与选项文字对齐；
 * 上下留空按字形算对称：标题字形距顶约 19dp，按钮最小触控高收 40dp 后按钮字形距底约 18dp
 * （原上 20/下 12 加按钮 48dp 触控高，底部字形距底约 33dp，截图实测上下明显不一样）；
 * 标题 18sp 半粗、正文 bodyMedium。容器玻璃底（见 appDialogGlass）：实底统一
 * scheme.surface（与底部弹层同底，调用方不再传 containerColor）作玻璃的
 * 主题底色——壁纸下叠页面玻璃渐变+细描边透出压暗壁纸，无壁纸即 surface 实底。
 * 文字走原主题明暗，不写死。
 * 正文超高时只滚正文，标题与按钮固定。visible 语义同 [AppDialog]。
 */
@Composable
fun AppAlertDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    /** false 只挡点空白关闭，返回键仍走 onDismissRequest（源站脚本 canceledOnTouchOutside 语义） */
    dismissOnClickOutside: Boolean = true,
) {
    AppDialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(dismissOnClickOutside = dismissOnClickOutside),
    ) {
        val scheme = MaterialTheme.colorScheme
        BoxWithConstraints(Modifier.padding(vertical = 24.dp)) {
            // 正文上限按可用高扣掉标题/图标/按钮预留：横屏矮窗下正文自己滚动，
            // 标题与确认按钮始终在屏内（原写死 480dp，横屏总高超屏、按钮被裁出）
            val reserved = 72.dp +
                (if (title != null) 56.dp else 0.dp) +
                (if (icon != null) (if (title != null) 52.dp else 48.dp) else 0.dp)
            val textMaxHeight = if (maxHeight == androidx.compose.ui.unit.Dp.Infinity) {
                480.dp
            } else {
                (maxHeight - reserved).coerceIn(80.dp, 480.dp)
            }
            Surface(
                modifier = Modifier.appDialogWidth(),
                shape = dialogShape(),
                // 底色由内层玻璃复合绘制，Surface 只留形状/阴影/内容色
                color = Color.Transparent,
                shadowElevation = 6.dp,
            ) {
                Column(
                    Modifier
                        .appDialogGlass(
                            solid = scheme.surface,
                            shape = dialogShape(),
                            borderFallback = scheme.outlineVariant,
                        )
                        // 紧凑内边距：左右 16dp、上 16dp、下 8dp（配合按钮 40dp 触控高，上下字形留空对称）
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                ) {
                    if (icon != null) {
                        CompositionLocalProvider(LocalContentColor provides scheme.secondary) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { icon() }
                        }
                    }
                    if (title != null) {
                        if (icon != null) Spacer(Modifier.height(12.dp))
                        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
                            ProvideTextStyle(
                                MaterialTheme.typography.headlineSmall.copy(
                                    fontSize = AppType.Headline,
                                    lineHeight = 24.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            ) {
                                // 长标题最多占两行高、超出内部滚动，不把正文按钮顶出屏外
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 48.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(start = if (icon != null) 0.dp else 12.dp),
                                    contentAlignment = if (icon != null) Alignment.Center else Alignment.CenterStart,
                                ) { title() }
                            }
                        }
                    }
                    if (text != null) {
                        if (icon != null || title != null) Spacer(Modifier.height(8.dp))
                        CompositionLocalProvider(LocalContentColor provides scheme.onSurfaceVariant) {
                            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                                // 不用 weight：带 weight 的 Column 会撑满可用高度，
                                // 按钮下方留一大块空白（二级页动画弹窗实测）。
                                // 正文按内容高，超上限（竖屏 480dp、横屏按可用高扣预留）
                                // 才内部滚动，标题按钮照常固定。
                                Box(
                                    Modifier
                                        .heightIn(max = textMaxHeight)
                                        .verticalScroll(rememberScrollState()),
                                ) { text() }
                            }
                        }
                    }
                    if (icon != null || title != null || text != null) Spacer(Modifier.height(4.dp))
                    // 取消/确认仍右下排布；按钮最小触控高收 40dp（默认 48dp 把底部撑空，
                    // 与顶部留空明显不对称），40dp 仍是常用触控下限
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 44.dp) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            // 按钮文案长短不一导致高度不同时居中对齐，不顶边错位
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (dismissButton != null) {
                                dismissButton()
                                Spacer(Modifier.width(8.dp))
                            }
                            confirmButton()
                        }
                    }
                }
            }
        }
    }
}

/**
 * 选择类弹窗的统一选项行：紧凑行高约 49dp（触控不低于 48dp），标题 15.5sp、
 * 说明 12.5sp；每项一圈描边围住，照海报网格弹层样式——线条粗亮：选中 1.5dp 主色圈+
 * primaryContainer 高亮底+标题/说明变主色+同色对勾，未选 1dp outlineVariant 全亮圈+surface 底。
 * 不画行间横线：横线与选项圈上下贴在一起重合显杂乱
 *（二级页动画弹窗实测），行间靠 6dp 间距分层。[divider] 参数保留兼容旧调用，
 * 不再绘制。颜色全走当前主题（弹窗内即 DialogGlassOverlay
 * 壁纸玻璃配色），明暗自适应。供各选择弹窗/弹层接入，替代各自手写的行。
 */
@Composable
fun AppDialogOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    divider: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(AppDialogOptionShape)
                // 照海报网格弹层：选中高亮底，未选 surface 底，每项一圈粗亮描边围住
                .background(if (selected) scheme.primaryContainer else scheme.surface)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = AppDialogOptionShape,
                )
                .pressClickable(pressedScale = 0.99f, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = AppType.Title,
                    lineHeight = 19.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    // 选中字体变主色（同海报网格弹层）
                    color = if (selected) scheme.primary else scheme.onSurface,
                )
                if (description != null) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        description,
                        fontSize = AppType.BodySmall,
                        lineHeight = 15.sp,
                        color = if (selected) scheme.primary.copy(alpha = 0.75f) else scheme.onSurfaceVariant,
                    )
                }
            }
            if (selected) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(AppIcon.Sm),
                )
            }
        }
    }
}
