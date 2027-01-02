package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.github.tvbox.osc.mobile.ui.player.ChromeMarginPreview
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs

/**
 * 设置 → 播放设置 → 按钮显示与排序（全屏）：开关显隐 + 按住手柄拖动。
 * 按全屏五区（右上/左中/右中/左下/右下，左上是标题不设按钮区）小标题分组，拖过小标题即换区，
 * 播放界面对应位置按组内顺序显示（左中/右中是两侧竖列）。
 * 详情页（非全屏）另有一套，见 [DetailChromeButtonSettingScreen]，两边互不影响。
 *
 * 拖动中不立刻改顺序，只显示落点线、松手才落位：行一旦跨组就会换父容器重组，
 * 手势节点随之销毁、拖动被迫中断（旧实现只能一区一区跳的原因）。拖到屏幕上下
 * 边缘自动滚动列表，可一次从右上拖到右下。
 */
@Composable
fun ChromeButtonSettingScreen(onBack: () -> Unit) {
    var order by remember { mutableStateOf(PlaybackPrefs.chromeOrder()) }
    var zones by remember {
        mutableStateOf(PlaybackPrefs.ChromeButton.entries.associateWith { PlaybackPrefs.chromeZone(it) })
    }
    var hiddenTick by remember { mutableIntStateOf(0) }
    var fontTick by remember { mutableIntStateOf(0) }
    var expandedFontKey by remember { mutableStateOf<String?>(null) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    // 手指在窗口中的绝对 Y、手指相对行中心的抓取偏移；行中心始终跟手指走
    var pointerY by remember { mutableFloatStateOf(0f) }
    var grabDelta by remember { mutableFloatStateOf(0f) }
    var dragStartSlotTop by remember { mutableFloatStateOf(0f) }
    var scrollAtDragStart by remember { mutableIntStateOf(0) }
    // 落点：dropZone 为空表示还没定；dropBeforeKey 为空表示落到该区末尾
    var dropZone by remember { mutableStateOf<PlaybackPrefs.ChromeZone?>(null) }
    var dropBeforeKey by remember { mutableStateOf<String?>(null) }
    // 页面在窗口中的上下界，边缘自动滚动判定用
    var pageTop by remember { mutableFloatStateOf(0f) }
    var pageBottom by remember { mutableFloatStateOf(0f) }
    // 每个小标题/空区提示/按钮行/手柄在窗口中的纵向范围，拖动时按手指位置判定落点
    val bounds = remember { mutableMapOf<String, ClosedFloatingPointRange<Float>>() }
    // bounds 记录时的滚动量：自动滚动后布局还没跟上时，用它把手指 Y 换算回 bounds 坐标系
    var boundsScroll by remember { mutableIntStateOf(0) }
    val pageScrollState = rememberScrollState()
    val density = LocalDensity.current
    val headerBandPx = with(density) { 48.dp.toPx() }
    // 竖屏顶部常驻预览占约 230dp，边缘自动滚动的上判定线下移到预览下方，
    // 手指拖到滚动区上沿就开始上滚，不必压到预览上；宽屏预览在左栏，判定线不变
    val edgeTopPx = with(density) { (if (settingsWide()) 124.dp else 354.dp).toPx() }
    val edgeBottomPx = with(density) { 84.dp.toPx() }

    fun zoneOf(button: PlaybackPrefs.ChromeButton) = zones[button] ?: button.defaultZone

    fun move(button: PlaybackPrefs.ChromeButton, targetZone: PlaybackPrefs.ChromeZone, before: PlaybackPrefs.ChromeButton?) {
        if (before == button) return
        val nextOrder = order.toMutableList()
        nextOrder.remove(button)
        val insertAt = when {
            before != null -> nextOrder.indexOf(before).coerceAtLeast(0)
            else -> nextOrder.size
        }
        nextOrder.add(insertAt, button)
        order = nextOrder
        zones = zones + (button to targetZone)
        PlaybackPrefs.setChromeOrder(nextOrder)
        PlaybackPrefs.setChromeZone(button, targetZone)
    }

    /** 只算落点不落位；任意 Y 都能映射到一个落点，拖动全程不断档 */
    fun updateDropTarget(button: PlaybackPrefs.ChromeButton, fingerY: Float) {
        val y = fingerY + (pageScrollState.value - boundsScroll)
        // 落在某个按钮行上：插到它前面并换成它所在的区；落在行下半部则插到它后面
        for (other in order) {
            if (other == button) continue
            val range = bounds["btn:" + other.key] ?: continue
            if (y in range) {
                val after = y > (range.start + range.endInclusive) / 2f
                if (after) {
                    val zoneButtons = order.filter { zoneOf(it) == zoneOf(other) }
                    val nextInZone = zoneButtons.getOrNull(zoneButtons.indexOf(other) + 1)
                    dropZone = zoneOf(other)
                    dropBeforeKey = nextInZone?.takeIf { it != button }?.key
                } else {
                    dropZone = zoneOf(other)
                    dropBeforeKey = other.key
                }
                return
            }
        }
        // 落在小标题或空区提示上：进该区（小标题=区首，空区=该区唯一位置）
        for (zone in PlaybackPrefs.ChromeZone.entries) {
            val header = bounds["zone:" + zone.key]
            if (header != null && y in header) {
                dropZone = zone
                dropBeforeKey = order.firstOrNull { zoneOf(it) == zone && it != button }?.key
                return
            }
            val empty = bounds["empty:" + zone.key]
            if (empty != null && y in empty) {
                dropZone = zone
                dropBeforeKey = null
                return
            }
        }
        // 组间空隙等没命中的位置：归到手指上方最近一区的末尾；比第一区还靠上则进第一区区首
        var chosen = PlaybackPrefs.ChromeZone.entries.first()
        var before: PlaybackPrefs.ChromeButton? =
            order.firstOrNull { zoneOf(it) == chosen && it != button }
        for (zone in PlaybackPrefs.ChromeZone.entries) {
            val header = bounds["zone:" + zone.key] ?: continue
            if (y >= header.start) {
                chosen = zone
                before = null
            }
        }
        dropZone = chosen
        dropBeforeKey = before?.key
    }

    fun endDrag(button: PlaybackPrefs.ChromeButton, commit: Boolean) {
        if (commit) {
            val zone = dropZone
            val before = dropBeforeKey?.let { k -> order.firstOrNull { it.key == k } }
            if (zone != null) {
                val zoneButtons = order.filter { zoneOf(it) == zone }
                val alreadyThere = zoneOf(button) == zone && when {
                    before != null -> zoneButtons.getOrNull(zoneButtons.indexOf(button) + 1) == before
                    else -> zoneButtons.lastOrNull() == button
                }
                if (!alreadyThere) move(button, zone, before)
            }
        }
        draggingKey = null
        dropZone = null
        dropBeforeKey = null
    }

    // 拖到上下边缘自动滚动：手指不动、内容在指下走，每帧重算落点
    LaunchedEffect(draggingKey) {
        val key = draggingKey ?: return@LaunchedEffect
        val button = order.firstOrNull { it.key == key } ?: return@LaunchedEffect
        var lastFrame = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val dt = (now - lastFrame).coerceIn(1L, 50L)
            lastFrame = now
            val topEdge = pageTop + edgeTopPx
            val bottomEdge = pageBottom - edgeBottomPx
            // 越贴边滚得越快，上限约 1.2px/ms
            val speed = when {
                pointerY < topEdge ->
                    -1.2f * ((topEdge - pointerY) / edgeTopPx).coerceIn(0.15f, 1f)
                pointerY > bottomEdge ->
                    1.2f * ((pointerY - bottomEdge) / edgeBottomPx).coerceIn(0.15f, 1f)
                else -> 0f
            }
            if (speed != 0f) {
                val consumed = pageScrollState.scrollBy(speed * dt)
                if (consumed != 0f) updateDropTarget(button, pointerY)
            }
        }
    }

    SettingsPage(
        title = "播放界面按钮",
        onBack = onBack,
        // 单列排布拖动语义才连续，宽屏也不拆两栏
        columns = false,
        // 顶部常驻实时预览：拖边距滑杆时标题/选项/电池/播放参数同步移动，
        // 下面的设置项单独滚动，预览不被遮挡（宽屏时预览在左栏常驻）
        aside = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    "实时预览",
                    fontSize = AppType.Caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
                ChromeMarginPreview()
            }
        },
        stickyAside = true,
        scrollState = pageScrollState,
        modifier = Modifier.onGloballyPositioned { coords ->
            pageTop = coords.positionInWindow().y
            pageBottom = pageTop + coords.size.height
        },
    ) {
        SettingsGroup {
            SettingsSwitchRow(
                title = "文字按钮",
                subtitle = "选项按钮显示文字不显示图标；播放/暂停、上下集仍是图标",
                checked = PlaybackPrefs.chromeTextLabels.also { hiddenTick },
                onCheckedChange = {
                    PlaybackPrefs.chromeTextLabels = it
                    hiddenTick++
                },
                divider = true,
            )
            SettingsBlock(divider = false) {
                SettingsSlider(
                    title = "按钮字号",
                    valueLabel = "${PlaybackPrefs.chromeFontSizeUnified}sp",
                    value = PlaybackPrefs.chromeFontSizeUnified.toFloat(),
                    range = 9f..20f,
                    steps = 10,
                    onValueChange = {
                        PlaybackPrefs.chromeFontSizeUnified = it.toInt()
                        fontTick++
                    },
                    divider = true,
                )
                SettingsSlider(
                    title = "标题字号",
                    valueLabel = "${PlaybackPrefs.chromeTitleFontSize}sp",
                    value = PlaybackPrefs.chromeTitleFontSize.toFloat(),
                    range = 12f..24f,
                    steps = 11,
                    onValueChange = {
                        PlaybackPrefs.chromeTitleFontSize = it.toInt()
                        fontTick++
                    },
                )
            }
        }
        SettingsGroup(
            title = "边距",
            footer = "上/下中心距离分别是顶部/底部选项文字中心到屏幕上/下边的距离（电池" +
                "随顶栏走，进度条随底栏走，下角播放参数随下中心距离跟随）；标题上边距单独管" +
                "标题顶到屏幕上边的距离，播放参数上边距单独管上角参数到屏幕上边的距离，都不随" +
                "上中心距离；其余四项是可见边缘到屏幕边的距离，选项按钮边距管左右两侧与" +
                "左中/右中竖栏。拖动时顶部预览同步移动，进全屏即按新边距排版；" +
                "恢复播放设置默认会一并恢复这八项。",
        ) {
            SettingsBlock(divider = false) {
                SettingsSlider(
                    title = "上中心距离",
                    valueLabel = "${PlaybackPrefs.chromeTopCenterDistanceDp}dp",
                    value = PlaybackPrefs.chromeTopCenterDistanceDp.toFloat(),
                    range = 12f..36f,
                    steps = 23,
                    onValueChange = { PlaybackPrefs.chromeTopCenterDistanceDp = it.toInt() },
                    divider = true,
                )
                SettingsSlider(
                    title = "下中心距离",
                    valueLabel = "${PlaybackPrefs.chromeBottomCenterDistanceDp}dp",
                    value = PlaybackPrefs.chromeBottomCenterDistanceDp.toFloat(),
                    range = 12f..36f,
                    steps = 23,
                    onValueChange = { PlaybackPrefs.chromeBottomCenterDistanceDp = it.toInt() },
                    divider = true,
                )
                SettingsSlider(
                    title = "标题左边距",
                    valueLabel = "${PlaybackPrefs.chromeTitleMarginDp}dp",
                    value = PlaybackPrefs.chromeTitleMarginDp.toFloat(),
                    range = 8f..32f,
                    steps = 23,
                    onValueChange = { PlaybackPrefs.chromeTitleMarginDp = it.toInt() },
                    divider = true,
                )
                SettingsSlider(
                    title = "标题上边距",
                    valueLabel = "${PlaybackPrefs.chromeTitleTopMarginDp}dp",
                    value = PlaybackPrefs.chromeTitleTopMarginDp.toFloat(),
                    range = 0f..40f,
                    steps = 39,
                    onValueChange = { PlaybackPrefs.chromeTitleTopMarginDp = it.toInt() },
                    divider = true,
                )
                SettingsSlider(
                    title = "选项按钮边距",
                    valueLabel = "${PlaybackPrefs.chromeOptionMarginDp}dp",
                    value = PlaybackPrefs.chromeOptionMarginDp.toFloat(),
                    range = 8f..32f,
                    steps = 23,
                    onValueChange = { PlaybackPrefs.chromeOptionMarginDp = it.toInt() },
                    divider = true,
                )
                SettingsSlider(
                    title = "电池右边距",
                    valueLabel = "${PlaybackPrefs.chromeBatteryMarginDp}dp",
                    value = PlaybackPrefs.chromeBatteryMarginDp.toFloat(),
                    range = 8f..32f,
                    steps = 23,
                    onValueChange = { PlaybackPrefs.chromeBatteryMarginDp = it.toInt() },
                    divider = true,
                )
                SettingsSlider(
                    title = "播放参数边距",
                    valueLabel = "${PlaybackPrefs.chromeParamsMarginDp}dp",
                    value = PlaybackPrefs.chromeParamsMarginDp.toFloat(),
                    range = 8f..32f,
                    steps = 23,
                    onValueChange = { PlaybackPrefs.chromeParamsMarginDp = it.toInt() },
                    divider = true,
                )
                SettingsSlider(
                    title = "播放参数上边距",
                    valueLabel = "${PlaybackPrefs.chromeParamsTopMarginDp}dp",
                    value = PlaybackPrefs.chromeParamsTopMarginDp.toFloat(),
                    range = 40f..88f,
                    steps = 47,
                    onValueChange = { PlaybackPrefs.chromeParamsTopMarginDp = it.toInt() },
                )
                var showMarginReset by remember { mutableStateOf(false) }
                SettingsSecondaryButton(
                    text = "恢复边距默认",
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    onClick = { showMarginReset = true },
                )
                SettingsResetConfirm(
                    visible = showMarginReset,
                    title = "恢复边距默认",
                    message = "只恢复上/下中心距离、标题左边距、标题上边距、选项按钮边距、电池右边距、" +
                        "播放参数边距和播放参数上边距；按钮显隐、顺序和分区不受影响。",
                    onDismiss = { showMarginReset = false },
                ) { PlaybackPrefs.resetChromeMargins() }
            }
        }
        PlaybackPrefs.ChromeZone.entries.forEach { zone ->
            val zoneButtons = order.filter { zoneOf(it) == zone }
            SettingsGroup(
                title = zone.label,
                footer = if (zone == PlaybackPrefs.ChromeZone.BOTTOM_RIGHT) {
                    "按住右侧手柄上下拖动：组内拖动调顺序，拖过小标题换到对应位置（左中/右中在屏幕两侧竖排），" +
                        "拖到屏幕上下边缘会自动滚动，可一次拖到任意区，松手落位；只管全屏，" +
                        "详情页按钮在播放设置的「详情页按钮」里单独设置。" +
                        "上下集默认在中央、时钟/源站卡默认在原位，拖到其它区才挪走。" +
                        "关掉的按钮不再显示，返回、播放/暂停、进度条始终保留。" +
                        "点按钮名字可单独调它的字号，没单独调的跟随上面的统一字号；" +
                        "字号只影响文字按钮，时钟/电量和源站卡始终按字号缩放，详情页按钮共用同一套字号。"
                } else {
                    null
                },
            ) {
                // 小标题本身的落点范围由 SettingsGroup 渲染，这里用组内首行上方的一条感应带近似：
                // 空区时整组只有提示行，拖到提示行即进该区。
                if (zoneButtons.isEmpty()) {
                    val targeted = draggingKey != null && dropZone == zone
                    Text(
                        "暂无按钮，拖一个到这里",
                        fontSize = AppType.Body,
                        color = if (targeted) settingsAccent()
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coords ->
                                val top = coords.positionInWindow().y
                                bounds["empty:" + zone.key] = top..(top + coords.size.height)
                                bounds["zone:" + zone.key] = (top - headerBandPx)..top
                                boundsScroll = pageScrollState.value
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                zoneButtons.forEachIndexed { index, button ->
                  key(button.key) {
                    val dragging = draggingKey == button.key
                    val showDropLineTop = draggingKey != null && !dragging && dropBeforeKey == button.key
                    val showDropLineBottom = draggingKey != null && !dragging &&
                        dropBeforeKey == null && dropZone == zone && index == zoneButtons.lastIndex
                    // 拖动中顺序不变，槽位只随滚动平移；行中心跟手指走
                    val rowTranslation = if (dragging) {
                        val slotTop = dragStartSlotTop - (pageScrollState.value - scrollAtDragStart)
                        val slotHeight = bounds["btn:" + button.key]
                            ?.let { it.endInclusive - it.start } ?: 0f
                        (pointerY - grabDelta) - (slotTop + slotHeight / 2f)
                    } else {
                        0f
                    }
                    Column {
                        if (showDropLineTop) DropLine()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .zIndex(if (dragging) 2f else 0f)
                                .graphicsLayer {
                                    translationY = rowTranslation
                                    if (dragging) {
                                        shadowElevation = 14f
                                        shape = RoundedCornerShape(AppRadius.Md)
                                        clip = true
                                    }
                                }
                                .background(
                                    if (dragging) MaterialTheme.colorScheme.surface else Color.Transparent,
                                    RoundedCornerShape(AppRadius.Md),
                                )
                                .onGloballyPositioned { coords ->
                                    // positionInWindow 含 graphicsLayer 位移，减掉才是布局槽位
                                    val top = coords.positionInWindow().y - rowTranslation
                                    bounds["btn:" + button.key] = top..(top + coords.size.height)
                                    if (index == 0) {
                                        bounds["zone:" + zone.key] = (top - headerBandPx)..top
                                    }
                                    boundsScroll = pageScrollState.value
                                }
                                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                Modifier
                                    .weight(1f)
                                    .clickable {
                                        expandedFontKey =
                                            if (expandedFontKey == button.key) null else button.key
                                    }
                                    .padding(vertical = 4.dp),
                            ) {
                                Text(
                                    button.label,
                                    fontSize = AppType.Title,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    if (PlaybackPrefs.chromeFontSizeIsCustom(button)) {
                                        "字号 ${PlaybackPrefs.chromeFontSize(button)}sp · 单独"
                                    } else {
                                        "字号 ${PlaybackPrefs.chromeFontSize(button)}sp"
                                    }.also { fontTick },
                                    fontSize = AppType.Caption,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = PlaybackPrefs.chromeVisible(button).also { hiddenTick },
                                onCheckedChange = {
                                    PlaybackPrefs.setChromeVisible(button, it)
                                    hiddenTick++
                                },
                                colors = settingsSwitchColors(),
                            )
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .onGloballyPositioned { coords ->
                                        val top = coords.positionInWindow().y
                                        bounds["handle:" + button.key] = top..(top + coords.size.height)
                                    }
                                    .pointerInput(button.key) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                draggingKey = button.key
                                                val handleTop = bounds["handle:" + button.key]?.start ?: 0f
                                                pointerY = handleTop + offset.y
                                                val range = bounds["btn:" + button.key]
                                                dragStartSlotTop = range?.start ?: pointerY
                                                scrollAtDragStart = pageScrollState.value
                                                val center = range
                                                    ?.let { (it.start + it.endInclusive) / 2f }
                                                    ?: pointerY
                                                grabDelta = pointerY - center
                                                updateDropTarget(button, pointerY)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                // 手柄窗口位置（含行位移）+ 本地坐标 = 手指绝对 Y，
                                                // 行重排/滚动都不会让它跳变
                                                val handleTop = bounds["handle:" + button.key]?.start
                                                    ?: (pointerY - change.position.y)
                                                pointerY = handleTop + change.position.y
                                                updateDropTarget(button, pointerY)
                                            },
                                            onDragEnd = { endDrag(button, commit = true) },
                                            onDragCancel = { endDrag(button, commit = false) },
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.DragIndicator,
                                    contentDescription = "拖动排序或换区",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(AppIcon.Md),
                                )
                            }
                        }
                        if (expandedFontKey == button.key && draggingKey == null) {
                            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
                                SettingsSlider(
                                    title = "${button.label}字号",
                                    valueLabel = "${PlaybackPrefs.chromeFontSize(button)}sp",
                                    value = PlaybackPrefs.chromeFontSize(button).toFloat(),
                                    range = 9f..20f,
                                    steps = 10,
                                    onValueChange = {
                                        PlaybackPrefs.setChromeFontSize(button, it.toInt())
                                        fontTick++
                                    },
                                )
                                if (PlaybackPrefs.chromeFontSizeIsCustom(button)) {
                                    SettingsSecondaryButton(
                                        text = "恢复跟随统一字号",
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        onClick = {
                                            PlaybackPrefs.setChromeFontSize(button, null)
                                            fontTick++
                                        },
                                    )
                                }
                            }
                        }
                        if (showDropLineBottom) DropLine()
                    }
                    if (index != zoneButtons.lastIndex) SettingsDivider()
                  }
                }
            }
        }
    }
}

/**
 * 设置 → 播放设置 → 详情页按钮：只管详情页（非全屏）的按钮显隐与行内顺序，
 * 与全屏的「按钮显示与排序」互不影响。
 * 位置保持详情页原排布，拖动只调同一行/同一菜单内的先后（画中画、上下集位置固定）。
 * 拖动方式与全屏页一致：拖动中只显示落点线，松手落位，拖到边缘自动滚动。
 */
@Composable
fun DetailChromeButtonSettingScreen(onBack: () -> Unit) {
    var pageOrder by remember { mutableStateOf(PlaybackPrefs.detailPageOrder()) }
    var pageHiddenTick by remember { mutableIntStateOf(0) }
    var order by remember { mutableStateOf(PlaybackPrefs.detailChromeOrder()) }
    var hiddenTick by remember { mutableIntStateOf(0) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var pointerY by remember { mutableFloatStateOf(0f) }
    var grabDelta by remember { mutableFloatStateOf(0f) }
    var dragStartSlotTop by remember { mutableFloatStateOf(0f) }
    var scrollAtDragStart by remember { mutableIntStateOf(0) }
    // 落点：dropBeforeKey 为空表示落到列表末尾
    var dropBeforeKey by remember { mutableStateOf<String?>(null) }
    var pageTop by remember { mutableFloatStateOf(0f) }
    var pageBottom by remember { mutableFloatStateOf(0f) }
    val bounds = remember { mutableMapOf<String, ClosedFloatingPointRange<Float>>() }
    var boundsScroll by remember { mutableIntStateOf(0) }
    val pageScrollState = rememberScrollState()
    val density = LocalDensity.current
    val edgeTopPx = with(density) { 124.dp.toPx() }
    val edgeBottomPx = with(density) { 84.dp.toPx() }

    fun move(button: PlaybackPrefs.ChromeButton, before: PlaybackPrefs.ChromeButton?) {
        if (before == button) return
        val nextOrder = order.toMutableList()
        nextOrder.remove(button)
        val insertAt = if (before != null) {
            nextOrder.indexOf(before).coerceAtLeast(0)
        } else {
            nextOrder.size
        }
        nextOrder.add(insertAt, button)
        order = nextOrder
        PlaybackPrefs.setDetailChromeOrder(nextOrder)
    }

    /** 只算落点不落位：手指上方最近一行的下半部之后、或下一行之前 */
    fun updateDropTarget(button: PlaybackPrefs.ChromeButton, fingerY: Float) {
        val y = fingerY + (pageScrollState.value - boundsScroll)
        for (other in order) {
            if (other == button) continue
            val range = bounds["btn:" + other.key] ?: continue
            if (y < (range.start + range.endInclusive) / 2f) {
                dropBeforeKey = other.key
                return
            }
        }
        dropBeforeKey = null
    }

    fun endDrag(button: PlaybackPrefs.ChromeButton, commit: Boolean) {
        if (commit) {
            val before = dropBeforeKey?.let { k -> order.firstOrNull { it.key == k } }
            val alreadyThere = when {
                before != null -> order.getOrNull(order.indexOf(button) + 1) == before
                else -> order.lastOrNull() == button
            }
            if (!alreadyThere) move(button, before)
        }
        draggingKey = null
        dropBeforeKey = null
    }

    // 拖到上下边缘自动滚动：手指不动、内容在指下走，每帧重算落点
    LaunchedEffect(draggingKey) {
        val key = draggingKey ?: return@LaunchedEffect
        val button = order.firstOrNull { it.key == key } ?: return@LaunchedEffect
        var lastFrame = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val dt = (now - lastFrame).coerceIn(1L, 50L)
            lastFrame = now
            val topEdge = pageTop + edgeTopPx
            val bottomEdge = pageBottom - edgeBottomPx
            val speed = when {
                pointerY < topEdge ->
                    -1.2f * ((topEdge - pointerY) / edgeTopPx).coerceIn(0.15f, 1f)
                pointerY > bottomEdge ->
                    1.2f * ((pointerY - bottomEdge) / edgeBottomPx).coerceIn(0.15f, 1f)
                else -> 0f
            }
            if (speed != 0f) {
                val consumed = pageScrollState.scrollBy(speed * dt)
                if (consumed != 0f) updateDropTarget(button, pointerY)
            }
        }
    }

    SettingsPage(
        title = "详情页按钮",
        onBack = onBack,
        // 单列排布拖动语义才连续，宽屏也不拆两栏
        columns = false,
        scrollState = pageScrollState,
        modifier = Modifier.onGloballyPositioned { coords ->
            pageTop = coords.positionInWindow().y
            pageBottom = pageTop + coords.size.height
        },
    ) {
        SettingsGroup(
            title = "详情页播放器按钮",
            footer = "只影响详情页里的播放器；全屏按钮在「按钮显示与排序」里单独设置，两边互不影响。" +
                "关掉的按钮不再显示，返回、标题、播放/暂停、进度条始终保留。" +
                "按住右侧手柄上下拖动调顺序，拖到屏幕上下边缘会自动滚动，松手落位；" +
                "位置保持原排布，排序只影响同一行内的先后，画中画和上下集位置固定。" +
                "解析线路、弹幕时延等只在条件满足时出现。文字按钮开关在「按钮显示与排序」里，详情与全屏共用。",
        ) {
            order.forEachIndexed { index, button ->
              key(button.key) {
                val dragging = draggingKey == button.key
                val showDropLineTop = draggingKey != null && !dragging && dropBeforeKey == button.key
                val showDropLineBottom = draggingKey != null && !dragging &&
                    dropBeforeKey == null && index == order.lastIndex
                val rowTranslation = if (dragging) {
                    val slotTop = dragStartSlotTop - (pageScrollState.value - scrollAtDragStart)
                    val slotHeight = bounds["btn:" + button.key]
                        ?.let { it.endInclusive - it.start } ?: 0f
                    (pointerY - grabDelta) - (slotTop + slotHeight / 2f)
                } else {
                    0f
                }
                Column {
                    if (showDropLineTop) DropLine()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .zIndex(if (dragging) 2f else 0f)
                            .graphicsLayer {
                                translationY = rowTranslation
                                if (dragging) {
                                    shadowElevation = 14f
                                    shape = RoundedCornerShape(AppRadius.Md)
                                    clip = true
                                }
                            }
                            .background(
                                if (dragging) MaterialTheme.colorScheme.surface else Color.Transparent,
                                RoundedCornerShape(AppRadius.Md),
                            )
                            .onGloballyPositioned { coords ->
                                val top = coords.positionInWindow().y - rowTranslation
                                bounds["btn:" + button.key] = top..(top + coords.size.height)
                                boundsScroll = pageScrollState.value
                            }
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f).clickable {
                                PlaybackPrefs.setDetailChromeVisible(
                                    button, !PlaybackPrefs.detailChromeVisible(button),
                                )
                                hiddenTick++
                            }.padding(vertical = 4.dp),
                        ) {
                            Text(
                                button.label,
                                fontSize = AppType.Title,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Switch(
                            checked = PlaybackPrefs.detailChromeVisible(button).also { hiddenTick },
                            onCheckedChange = {
                                PlaybackPrefs.setDetailChromeVisible(button, it)
                                hiddenTick++
                            },
                            colors = settingsSwitchColors(),
                        )
                        Box(
                            Modifier
                                .size(40.dp)
                                .onGloballyPositioned { coords ->
                                    val top = coords.positionInWindow().y
                                    bounds["handle:" + button.key] = top..(top + coords.size.height)
                                }
                                .pointerInput(button.key) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            draggingKey = button.key
                                            val handleTop = bounds["handle:" + button.key]?.start ?: 0f
                                            pointerY = handleTop + offset.y
                                            val range = bounds["btn:" + button.key]
                                            dragStartSlotTop = range?.start ?: pointerY
                                            scrollAtDragStart = pageScrollState.value
                                            val center = range
                                                ?.let { (it.start + it.endInclusive) / 2f }
                                                ?: pointerY
                                            grabDelta = pointerY - center
                                            updateDropTarget(button, pointerY)
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val handleTop = bounds["handle:" + button.key]?.start
                                                ?: (pointerY - change.position.y)
                                            pointerY = handleTop + change.position.y
                                            updateDropTarget(button, pointerY)
                                        },
                                        onDragEnd = { endDrag(button, commit = true) },
                                        onDragCancel = { endDrag(button, commit = false) },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = "拖动排序",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(AppIcon.Md),
                            )
                        }
                    }
                    if (showDropLineBottom) DropLine()
                }
                if (index != order.lastIndex) SettingsDivider()
              }
            }
        }
        SettingsGroup(
            title = "详情页页面按钮",
            footer = "详情页页签行右侧的按钮：刷新详情绕过缓存重新请求详情，刷新播放地址只重新解析当前集。" +
                "关掉的不显示，用上下箭头调顺序。",
        ) {
            pageOrder.forEachIndexed { index, button ->
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        button.label,
                        fontSize = AppType.Title,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).clickable {
                            PlaybackPrefs.setDetailPageVisible(
                                button, !PlaybackPrefs.detailPageVisible(button),
                            )
                            pageHiddenTick++
                        }.padding(vertical = 4.dp),
                    )
                    Switch(
                        checked = PlaybackPrefs.detailPageVisible(button).also { pageHiddenTick },
                        onCheckedChange = {
                            PlaybackPrefs.setDetailPageVisible(button, it)
                            pageHiddenTick++
                        },
                        colors = settingsSwitchColors(),
                    )
                    IconButton(
                        onClick = {
                            val next = pageOrder.toMutableList()
                            val item = next.removeAt(index)
                            next.add(index - 1, item)
                            pageOrder = next
                            PlaybackPrefs.setDetailPageOrder(next)
                        },
                        enabled = index > 0,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "上移",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcon.Md),
                        )
                    }
                    IconButton(
                        onClick = {
                            val next = pageOrder.toMutableList()
                            val item = next.removeAt(index)
                            next.add(index + 1, item)
                            pageOrder = next
                            PlaybackPrefs.setDetailPageOrder(next)
                        },
                        enabled = index < pageOrder.lastIndex,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "下移",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(AppIcon.Md),
                        )
                    }
                }
                if (index != pageOrder.lastIndex) SettingsDivider()
            }
        }
    }
}

/** 拖动落点线 */
@Composable
private fun DropLine() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 1.dp)
            .height(2.5.dp)
            .background(settingsAccent(), RoundedCornerShape(2.dp)),
    )
}
