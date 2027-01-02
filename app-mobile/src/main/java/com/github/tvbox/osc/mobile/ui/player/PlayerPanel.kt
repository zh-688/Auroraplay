package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppSheetHandle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** 面板与页面平级（详情页竖屏）：直角、无遮罩、铺满播放器下方整块区域 */
internal val LocalPlayerPanelInline = staticCompositionLocalOf { false }

/**
 * 播放器所有弹层的统一外壳：
 * 竖屏从底部升起、占屏高 70%；横屏贴右、占半屏宽。
 * - title 非 null：显示标准标题栏；scrollable = true 时内容区自动加滚动和边距。
 * - title = null：面板自带工具栏和滚动（选集、弹幕搜索），内容区整块给出。
 */
@Composable
internal fun PlayerPanel(
    title: String? = null,
    subtitle: String? = null,
    /** 藏标题/副标题文字（字幕、更多设置根页）；无返回键时整行标题栏不占位 */
    hideTitle: Boolean = false,
    scrollable: Boolean = true,
    /** 面板最大高度；非全屏（播放器 16:9 内）时由调用方传入，防止面板越过播放器底边 */
    maxPanelHeight: Dp? = null,
    /** 锚定在播放器下缘时，从屏幕顶端到面板上沿的距离。 */
    anchorTop: Dp? = null,
    /** 进出动画开关（配合宿主两段式关闭，统一 320ms 规范） */
    visible: Boolean = true,
    onBack: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    /** 悬浮在内容区右下角的小按钮（如字幕「添加」）；不占布局高度，内容底部自动留出避让 */
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    /** 标题行最右侧的控件（如字幕内容的自动定位/定位当前/搜索）；null 时标题行与原来一致 */
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    /** true 时标题/副标题让位，[headerActions] 占满标题行可用宽（如展开的搜索输入框） */
    headerActionsExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 按窗口宽高比判横屏：平板横放、折叠屏展开后的横向窗口都走右侧抽屉
    val landscape = com.github.tvbox.osc.mobile.ui.adaptive.windowLayout().landscape
    val scheme = MaterialTheme.colorScheme
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val screenH = LocalConfiguration.current.screenHeightDp.dp
    val useBottom = !landscape
    // 浮层外壳统一深色玻璃（不跟随浅色模式压在视频上）；详情页内嵌面板仍跟随主题
    val panelRadius = PlayerPanelRadius
    // 详情页竖屏：面板直接占住播放器下方那块区域，没有遮罩、没有圆角、不自己升起
    if (LocalPlayerPanelInline.current) {
        Column(
            Modifier
                .fillMaxSize()
                .background(scheme.surface)
                .padding(bottom = navBottom)
                // 键盘弹起时内容区让出键盘高度，搜索栏靠 bringIntoView 滚到键盘上方
                .imePadding()
                // 整块吃掉触点，别穿透到下面还留着的页签内容
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            if ((title != null || headerActions != null) && !(hideTitle && onBack == null && headerActions == null)) {
                PanelHeader(
                    title = title,
                    subtitle = subtitle,
                    hideTitle = hideTitle,
                    onBack = onBack,
                    headerActions = headerActions,
                    headerActionsExpanded = headerActionsExpanded,
                )
            } else if (title != null) {
                Spacer(Modifier.height(4.dp))
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (scrollable) {
                                Modifier
                                    .verticalScroll(rememberScrollState())
                                    .padding(start = 10.dp, end = 10.dp, top = 0.dp, bottom = if (overlay != null) 76.dp else 10.dp)
                            } else {
                                Modifier
                            },
                        ),
                    content = content,
                )
                overlay?.invoke(this)
            }
        }
        return
    }
    // 打开面板的那一下不能被刚出现的遮罩当成“点外面”，否则面板会一闪就关
    var scrimReady by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            scrimReady = false
            delay(220)
            scrimReady = true
        } else {
            scrimReady = false
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val anchoredPanelHeight = anchorTop?.let { (maxHeight - it).coerceAtLeast(0.dp) }
        // 底部可滚动面板按内容自适应高度，上限为屏高比例（内容少不再一大半空着）
        val bottomCap = minOf(
            screenH * (if (landscape) 0.62f else 0.7f),
            maxPanelHeight ?: screenH,
        )
        val adaptiveBottom = useBottom && scrollable && anchoredPanelHeight == null
        // 空白层：透明不压暗画面（与视轨等小菜单一致），只负责点空白关闭
        AnimatedVisibility(
            visible = visible,
            enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None else AppMotion.scrimEnter(),
            exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None else AppMotion.scrimExit(),
            modifier = if (anchorTop != null) {
                Modifier.align(Alignment.TopStart).fillMaxSize().padding(top = anchorTop)
            } else {
                Modifier
            },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        enabled = scrimReady,
                        interactionSource = MutableInteractionSource(),
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }
        // 面板：竖屏底部升起 / 横屏右侧滑入（统一规范）
        AnimatedVisibility(
            visible = visible,
            // 播放器面板是底弹层/侧弹层：弹窗动画关时直接出现/消失
            enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None
                else if (useBottom) AppMotion.sheetEnter() else AppMotion.panelEnter(),
            exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None
                else if (useBottom) AppMotion.sheetExit() else AppMotion.panelExit(),
            modifier = when {
                anchorTop != null -> Modifier.align(Alignment.TopCenter).padding(top = anchorTop)
                useBottom -> Modifier.align(Alignment.BottomCenter)
                else -> Modifier.align(Alignment.CenterEnd)
            },
        ) {
        val floating = anchoredPanelHeight == null
        val panelShape = if (floating) {
            RoundedCornerShape(panelRadius)
        } else {
            RoundedCornerShape(topStart = panelRadius, topEnd = panelRadius)
        }
        Column(
            Modifier
            .then(
                    when {
                        anchoredPanelHeight != null ->
                            Modifier.fillMaxWidth().height(anchoredPanelHeight)
                        adaptiveBottom ->
                            Modifier
                                .padding(start = 12.dp, end = 12.dp, bottom = navBottom + 12.dp)
                                .width(minOf(maxWidth - 48.dp, 560.dp))
                                .heightIn(max = bottomCap)
                        useBottom ->
                            Modifier
                                .padding(start = 12.dp, end = 12.dp, bottom = navBottom + 12.dp)
                                .width(minOf(maxWidth - 48.dp, 560.dp))
                                .height(bottomCap)
                        else ->
                            // 横屏悬浮抽屉：四边留白，不再半屏贴边
                            Modifier
                                .padding(top = 12.dp, end = 12.dp, bottom = 12.dp)
                                .fillMaxHeight()
                                .width(minOf(maxWidth * 0.42f, 420.dp).coerceAtLeast(320.dp).coerceAtMost(maxWidth - 12.dp))
                    },
                )
                .shadow(24.dp, panelShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(panelShape)
                .background(PlayerGlassBrush)
                .border(0.5.dp, PlayerGlassEdge, panelShape)
                .padding(bottom = if (floating) 0.dp else navBottom)
                // 横屏右抽屉/竖屏底部面板：键盘弹起时面板内容让出键盘高度，
                // 不再被键盘盖住（以前字幕搜索栏要手动滑动才看得到）
                .imePadding()
                // 面板空白处吃掉触点，别穿透到遮罩把面板关掉（子控件先消费，不受影响）
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
          MaterialTheme(
            // 只换配色：shapes 透传外层，否则内层 M3 组件回默认圆角阶梯
            shapes = MaterialTheme.shapes,
            colorScheme = darkColorScheme(
                primary = PlayerGlassSelected,
                onPrimary = Color(0xFF2A1D08),
                background = Color(0xFF171512),
                onBackground = Color.White,
                surface = PlayerGlassBg,
                onSurface = Color.White,
                surfaceVariant = Color(0xFF2A2721),
                surfaceContainerLowest = Color(0xFF171512),
                surfaceContainerLow = Color(0xFF211E19),
                surfaceContainer = Color(0xFF26221C),
                surfaceContainerHigh = Color(0xFF2E2921),
                surfaceContainerHighest = Color(0xFF383127),
                onSurfaceVariant = Color.White.copy(alpha = 0.65f),
                outline = Color.White.copy(alpha = 0.35f),
                outlineVariant = Color.White.copy(alpha = 0.18f),
                secondaryContainer = PlayerGlassSelected.copy(alpha = 0.16f),
                onSecondaryContainer = PlayerGlassSelected,
            ),
          ) {
            Column(if (adaptiveBottom) Modifier else Modifier.fillMaxHeight()) {
            // 抓手条：底部面板统一显示；整条横带可下滑关闭（视觉条位置不变，触摸带整幅宽）
            if (useBottom) {
                val dismissThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
                var dragAccum by remember { mutableStateOf(0f) }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .draggable(
                            state = rememberDraggableState { delta ->
                                dragAccum = (dragAccum + delta).coerceAtLeast(0f)
                            },
                            orientation = Orientation.Vertical,
                            onDragStarted = { dragAccum = 0f },
                            onDragStopped = {
                                if (dragAccum >= dismissThresholdPx) onDismiss()
                                dragAccum = 0f
                            },
                        ),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .padding(bottom = 2.dp)
                            .size(width = AppSheetHandle.Width, height = AppSheetHandle.Height)
                            .clip(RoundedCornerShape(AppRadius.Pill))
                            .background(Color.White.copy(alpha = AppAlpha.Handle)),
                    )
                }
            }
            if ((title != null || headerActions != null) && !(hideTitle && onBack == null && headerActions == null)) {
                PanelHeader(
                    title = title,
                    subtitle = subtitle,
                    hideTitle = hideTitle,
                    onBack = onBack,
                    headerActions = headerActions,
                    headerActionsExpanded = headerActionsExpanded,
                )
            } else if (title != null && !useBottom) {
                Spacer(Modifier.height(4.dp))
            }
            Box(Modifier.then(if (adaptiveBottom) Modifier else Modifier.weight(1f)).fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (scrollable) {
                            Modifier
                                .then(
                                    if (adaptiveBottom) {
                                        Modifier.heightIn(
                                            max = (bottomCap - (if (hideTitle) 18.dp else 72.dp)).coerceAtLeast(120.dp),
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .verticalScroll(rememberScrollState())
                                .padding(start = 10.dp, end = 10.dp, top = 0.dp, bottom = if (overlay != null) 76.dp else 10.dp)
                        } else {
                            Modifier
                        },
                    ),
                content = content,
            )
            overlay?.invoke(this)
            }
            }
          }
        }
        }
    }
}

@Composable
private fun PanelHeader(
    title: String?,
    subtitle: String?,
    hideTitle: Boolean = false,
    onBack: (() -> Unit)?,
    headerActions: (@Composable RowScope.() -> Unit)? = null,
    headerActionsExpanded: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    // 右侧控件展开（如搜索输入框 48dp）时上下边距收一档，标题行总高与平时一致，列表不跳
    val expanded = headerActionsExpanded && headerActions != null
    Row(
        Modifier
            .fillMaxWidth()
            .padding(
                // 无返回键时标题落在文字线（内容边距 10 + 行内 12）；右端与行内右线齐
                start = if (onBack != null) 10.dp else 22.dp,
                end = 22.dp,
                top = if (expanded) 6.dp else 10.dp,
                bottom = if (expanded) 6.dp else if (hideTitle) 2.dp else 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(AppRadius.Lg))
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
        }
        if (!expanded) {
            // 标题/副标题（文件名）只占左侧剩余宽，过长省略，不挤右侧控件
            Column(Modifier.weight(1f)) {
                if (!hideTitle && title != null) Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!hideTitle && !subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (headerActions != null) Spacer(Modifier.width(8.dp))
        }
        // 展开时控件自己用 weight(1f) 占满返回键右侧的可用宽；未展开时贴最右
        headerActions?.invoke(this)
    }
}

/**
 * 面板里的一行：左标题，右侧值或勾。
 * 视觉高 compact 38dp / 常规 48dp，行间视觉间隔恒 6dp（上下各 3dp）；
 * 上下 3dp 间隔纳入可点区，触摸高 compact 42dp / 常规 54dp，视觉不变。
 */
@Composable
internal fun PanelRow(
    title: String,
    detail: String? = null,
    selected: Boolean = false,
    icon: ImageVector? = null,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 42.dp else 54.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        Modifier
            .fillMaxWidth()
            // 每项一圈粗亮描边围住（照海报网格弹层），行间 6dp 间距圈不贴
            .heightIn(min = if (compact) 38.dp else 48.dp)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(
                if (selected) scheme.primary.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
                else scheme.surfaceContainerHighest.copy(alpha = 0.35f),
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant,
                shape = RoundedCornerShape(AppRadius.Md),
            )
            .padding(horizontal = 12.dp, vertical = if (compact) 5.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            fontSize = 14.5.sp,
            lineHeight = 20.sp,
            color = if (selected) scheme.primary else scheme.onSurface,
            maxLines = 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!detail.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = detail,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 150.dp),
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.Check,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
      }
    }
}

/**
 * 行间间隔占位：行距已由 PanelRow 上下各 3dp 恒定给出（视觉间隔 6dp），
 * 这里不再叠加高度——以前有分隔处 8dp、无分隔处 6dp，同一面板两种行距。
 * 保留函数让既有调用方不用改，视觉只收 2dp。
 */
@Composable
internal fun PanelDivider() {
    Spacer(Modifier.height(0.dp))
}

@Composable
internal fun PanelSection(title: String, compact: Boolean = false) {
    Text(
        text = title,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            // 文字线：内容边距 10 + 行内 12，与行标题左端齐
            start = 12.dp,
            top = if (compact) 8.dp else 12.dp,
            bottom = if (compact) 4.dp else 6.dp,
        ),
    )
}

/**
 * 小胶囊开关：选中态与设置选项共用 AppChoiceChip，几何固定
 * （视觉高 34dp、触摸高 42dp），不跟首页分类芯片设置走，两处解耦。
 */
@Composable
internal fun PanelChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    com.github.tvbox.osc.mobile.ui.component.AppChoiceChip(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        tonal = true,
        geometry = com.github.tvbox.osc.mobile.ui.theme.AppChipGeometry(height = 34.dp, rowGap = 8.dp),
    )
}

/** 面板里的键值信息行 */
@Composable
internal fun PanelInfo(key: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(
            text = key,
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = scheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun CopyablePanelInfo(key: String, value: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            // 单行地址时触摸高保底 44dp（原约 30dp）
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(AppRadius.Sm))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = key,
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.width(64.dp),
        )
        Text(
            text = value,
            fontSize = 12.sp,
            color = scheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
internal fun PanelSpacer(height: Int = 4) = Spacer(Modifier.height(height.dp))
