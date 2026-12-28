package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.AppToast

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.tvbox.osc.mobile.ui.player.PipController
import com.github.tvbox.osc.mobile.ui.player.FullscreenOrientation
import com.github.tvbox.osc.mobile.ui.player.PlaybackPrefs
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.PlayerHelper
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

/** 设置页入口副标题：渲染 · 自动画中画 */
fun playbackSubtitle(): String = buildList {
    add(PlayerHelper.getRenderName(PlaybackPrefs.render))
    add("EXO")
    if (PlaybackPrefs.autoPip) add("自动画中画")
    if (PlaybackPrefs.backgroundPlay) add("后台播放")
}.joinToString(" · ")

/** 持久化开关：写 Hawk 的同时驱动界面重组 */
private class Pref<T>(initial: T, private val write: (T) -> Unit) {
    var value by mutableStateOf(initial)
        private set

    fun set(next: T) {
        value = next
        write(next)
    }
}

private data class Choice<T>(val value: T, val label: String)

private val BufferChoices = listOf(
    Choice(0, "标准"),
    Choice(1, "快速起播"),
    Choice(2, "流畅优先"),
    Choice(3, "自定义"),
)
private val BufferHints = listOf(
    "Exo 默认参数，适合大多数线路",
    "攒够 1 秒就开播，切集更快；网络差时更容易卡",
    "预读最多 3 分钟，起播稍慢，弱网和高码率更稳",
    "起播、重缓冲、向前缓冲、已播保留、内存上限自己调，下次起播生效",
)
/** 内存占用上限档位 MB，0 不限 */
private val BufferMemoryTiers = listOf(0, 32, 64, 128, 256, 512)
private fun formatBufferSeconds(ms: Int): String =
    if (ms % 1_000 == 0) "${ms / 1_000} 秒" else "${ms / 1_000}.${(ms % 1_000) / 100} 秒"

private val ScaleChoices = (0..5).map { Choice(it, PlayerHelper.getScaleName(it)) }
private val SeekChoices = listOf(5, 10, 15, 30).map { Choice(it, "${it}秒") }
private val LongPressChoices = listOf(2f, 3f, 4f).map { Choice(it, "${it.toInt()}.0x") }
/** 播放设置的二级页：枢纽页只放分组入口，细项都在各自页面里 */
private enum class PlaybackSection { Hub, Render, Buffer, Behavior, Gesture, Subtitle, Danmaku, Pip, Background }

/**
 * 设置 → 播放设置：枢纽页（界面 / 播放 / 字幕与弹幕 / 小窗与后台）+ 二级页。
 * 改动在下次起播时生效（手势、画中画开关即时生效）。
 */
@Composable
fun PlaybackSettingScreen(onBack: () -> Unit, onOpenEpisodeRules: () -> Unit = {}, onOpenChromeButtons: () -> Unit = {}, onOpenDetailChromeButtons: () -> Unit = {}, onOpenPlaybackParams: () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    // 与播放器内「后台播放」同一行为：开启时申请通知权限，拒绝不拦后台播放，只是通知栏不显示媒体通知
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    var resetKey by remember { mutableIntStateOf(0) }
    var showReset by remember { mutableStateOf(false) }

    val render = remember(resetKey) { Pref(PlaybackPrefs.render) { PlaybackPrefs.render = it } }
    val buffer = remember(resetKey) { Pref(PlaybackPrefs.bufferMode) { PlaybackPrefs.bufferMode = it } }
    val bufferStart = remember(resetKey) { Pref(PlaybackPrefs.bufferStartMs) { PlaybackPrefs.bufferStartMs = it } }
    val bufferRebuffer = remember(resetKey) { Pref(PlaybackPrefs.bufferRebufferMs) { PlaybackPrefs.bufferRebufferMs = it } }
    val bufferForward = remember(resetKey) { Pref(PlaybackPrefs.bufferForwardMs) { PlaybackPrefs.bufferForwardMs = it } }
    val bufferBack = remember(resetKey) { Pref(PlaybackPrefs.bufferBackMs) { PlaybackPrefs.bufferBackMs = it } }
    val bufferMemory = remember(resetKey) { Pref(PlaybackPrefs.bufferMemoryMb) { PlaybackPrefs.bufferMemoryMb = it } }
    val bufferPriority = remember(resetKey) { Pref(PlaybackPrefs.bufferPriority) { PlaybackPrefs.bufferPriority = it } }
    val bufferForwardCustom = remember(resetKey) { Pref(PlaybackPrefs.bufferForwardCustom) { PlaybackPrefs.bufferForwardCustom = it } }
    val bufferForwardMin = remember(resetKey) { Pref(PlaybackPrefs.bufferForwardMinMs) { PlaybackPrefs.bufferForwardMinMs = it } }
    val bufferForwardMax = remember(resetKey) { Pref(PlaybackPrefs.bufferForwardMaxMs) { PlaybackPrefs.bufferForwardMaxMs = it } }
    val diskCache = remember(resetKey) {
        Pref(com.github.tvbox.osc.mobile.cache.CachePrefs.videoDiskCache) {
            com.github.tvbox.osc.mobile.cache.CachePrefs.videoDiskCache = it
        }
    }
    val videoDecode = remember(resetKey) { Pref(PlaybackPrefs.videoDecode) { PlaybackPrefs.videoDecode = it } }
    val dvOutput = remember(resetKey) { Pref(PlaybackPrefs.dolbyVisionOutput) { PlaybackPrefs.dolbyVisionOutput = it } }
    val scale = remember(resetKey) { Pref(PlaybackPrefs.scale) { PlaybackPrefs.scale = it } }
    val autoPip = remember(resetKey) {
        Pref(PlaybackPrefs.autoPip) {
            PlaybackPrefs.autoPip = it
            PipController.refresh()
        }
    }
    val pipActions = remember(resetKey) {
        Pref(PlaybackPrefs.pipActions) {
            PlaybackPrefs.pipActions = it
            PipController.refresh()
        }
    }
    val pipHideDanmaku = remember(resetKey) { Pref(PlaybackPrefs.pipHideDanmaku) { PlaybackPrefs.pipHideDanmaku = it } }
    val bgPlay = remember(resetKey) { Pref(PlaybackPrefs.backgroundPlay) { PlaybackPrefs.backgroundPlay = it } }
    val audioFocus = remember(resetKey) { Pref(PlaybackPrefs.audioFocus) { PlaybackPrefs.audioFocus = it } }
    val noisyPause = remember(resetKey) { Pref(PlaybackPrefs.noisyPause) { PlaybackPrefs.noisyPause = it } }
    val autoNext = remember(resetKey) { Pref(PlaybackPrefs.autoNext) { PlaybackPrefs.autoNext = it } }
    val autoPlay = remember(resetKey) { Pref(PlaybackPrefs.autoPlay) { PlaybackPrefs.autoPlay = it } }
    val playerBg = remember(resetKey) { Pref(PlaybackPrefs.playerBackground) { PlaybackPrefs.playerBackground = it } }
    val resume = remember(resetKey) { Pref(PlaybackPrefs.resumeProgress) { PlaybackPrefs.resumeProgress = it } }
    val rememberSpeed = remember(resetKey) { Pref(PlaybackPrefs.rememberSpeed) { PlaybackPrefs.rememberSpeed = it } }
    val autoFullscreen = remember(resetKey) { Pref(PlaybackPrefs.autoFullscreen) { PlaybackPrefs.autoFullscreen = it } }
    val fullscreenOrientation = remember(resetKey) {
        Pref(PlaybackPrefs.fullscreenOrientation) { PlaybackPrefs.fullscreenOrientation = it }
    }
    val cellularHint = remember(resetKey) { Pref(PlaybackPrefs.cellularHint) { PlaybackPrefs.cellularHint = it } }
    val danmakuToast = remember(resetKey) { Pref(PlaybackPrefs.danmakuToast) { PlaybackPrefs.danmakuToast = it } }
    val frameDanmaku = remember(resetKey) { Pref(DanmuHelper.useFrameEngine()) { DanmuHelper.setFrameEngine(it) } }
    val doubleTap = remember(resetKey) { Pref(PlaybackPrefs.doubleTap) { PlaybackPrefs.doubleTap = it } }
    val seekStep = remember(resetKey) { Pref(PlaybackPrefs.seekStep) { PlaybackPrefs.seekStep = it } }
    val longPress = remember(resetKey) { Pref(PlaybackPrefs.longPressSpeed) { PlaybackPrefs.longPressSpeed = it } }
    val gestureSeek = remember(resetKey) { Pref(PlaybackPrefs.gestureSeek) { PlaybackPrefs.gestureSeek = it } }
    val gestureLevel = remember(resetKey) { Pref(PlaybackPrefs.gestureLevel) { PlaybackPrefs.gestureLevel = it } }

    // 画中画能力：设备不支持 / 被用户在系统里关掉；从系统设置回来时重新检查
    val pipSupported = remember { PipController.isSupported(context) }
    var pipAllowed by remember { mutableStateOf(PipController.isAllowedBySystem(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) pipAllowed = PipController.isAllowedBySystem(context)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    var section by remember { mutableStateOf(PlaybackSection.Hub) }
    // 枢纽页滚动位置上提到这一层：进二级页（内部 section 或按钮/参数/集号外部页）再返回不回顶部。
    // rememberSaveable 配合 MobileRoot 的 SaveableStateProvider，外部页返回时也能恢复。
    val hubScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
    androidx.activity.compose.BackHandler(enabled = section != PlaybackSection.Hub) {
        section = PlaybackSection.Hub
    }

    when (section) {
        PlaybackSection.Hub -> SettingsPage(
            title = "播放设置",
            onBack = onBack,
            actions = { SettingsTopAction("恢复默认", onClick = { showReset = true }) },
            scrollState = hubScrollState,
        ) {
        SettingsGroup("界面") {
            val hiddenCount = PlaybackPrefs.ChromeButton.entries.count { !PlaybackPrefs.chromeVisible(it) }
            SettingsRow(
                title = "按钮显示与排序",
                icon = Icons.Rounded.DashboardCustomize,
                iconColor = SettingsTint.Blue,
                subtitle = if (hiddenCount == 0) "全屏全部显示，按住手柄拖动排序" else "全屏已隐藏 $hiddenCount 项，按住手柄拖动排序",
                onClick = onOpenChromeButtons,
            )
            val detailHiddenCount = PlaybackPrefs.detailChromeButtons.count {
                !PlaybackPrefs.detailChromeVisible(it)
            }
            SettingsRow(
                title = "详情页按钮",
                icon = Icons.Rounded.PictureInPictureAlt,
                iconColor = SettingsTint.Indigo,
                subtitle = if (detailHiddenCount == 0) {
                    "详情页全部显示，与全屏互不影响"
                } else {
                    "详情页已隐藏 $detailHiddenCount 项，与全屏互不影响"
                },
                onClick = onOpenDetailChromeButtons,
            )
            val shownInline = PlaybackPrefs.ParamRow.entries.count {
                PlaybackPrefs.paramRowVisible(PlaybackPrefs.ParamsSurface.INLINE, it)
            }
            val shownFullscreen = PlaybackPrefs.ParamRow.entries.count {
                PlaybackPrefs.paramRowVisible(PlaybackPrefs.ParamsSurface.FULLSCREEN, it)
            }
            SettingsRow(
                title = "播放参数",
                icon = Icons.Rounded.Visibility,
                iconColor = SettingsTint.Cyan,
                subtitle = if (PlaybackPrefs.paramsOsdOn) {
                    "已开启，详情 $shownInline 行 · 全屏 $shownFullscreen 行"
                } else {
                    "已关闭，点开选要显示的行"
                },
                onClick = onOpenPlaybackParams,
                divider = false,
            )
        }

        SettingsGroup("播放") {
            SettingsRow(
                title = "渲染与解码",
                icon = Icons.Rounded.Tune,
                iconColor = SettingsTint.Purple,
                subtitle = PlayerHelper.getRenderName(render.value) + " · " +
                    listOf("自动解码", "硬解", "软解").getOrElse(videoDecode.value) { "自动解码" },
                onClick = { section = PlaybackSection.Render },
            )
            SettingsRow(
                title = "缓冲策略",
                icon = Icons.Rounded.Bolt,
                iconColor = SettingsTint.Amber,
                subtitle = BufferChoices.getOrElse(buffer.value) { BufferChoices[0] }.label +
                    (if (buffer.value == 3) " · 起播 " + formatBufferSeconds(bufferStart.value) else "") +
                    (if (diskCache.value) " · 磁盘缓存开" else " · 磁盘缓存关"),
                onClick = { section = PlaybackSection.Buffer },
            )
            SettingsRow(
                title = "播放行为",
                icon = Icons.Rounded.PlayCircle,
                iconColor = SettingsTint.Green,
                subtitle = buildList {
                    if (autoPlay.value) add("自动播放")
                    if (autoNext.value) add("自动下一集")
                    if (resume.value) add("记忆进度")
                    if (autoFullscreen.value) add("自动全屏")
                }.joinToString(" · ").ifEmpty { "全部手动" },
                onClick = { section = PlaybackSection.Behavior },
            )
            SettingsRow(
                title = "手势与操作",
                icon = Icons.Rounded.Gesture,
                iconColor = SettingsTint.Orange,
                subtitle = (if (doubleTap.value == 0) "双击播放/暂停" else "双击两侧快退快进") +
                    " · 步长 " + seekStep.value + "秒",
                onClick = { section = PlaybackSection.Gesture },
                divider = false,
            )
        }

        SettingsGroup("字幕与弹幕") {
            SettingsRow(
                title = "在线字幕源",
                icon = Icons.Rounded.Subtitles,
                iconColor = SettingsTint.Pink,
                subtitle = "已开启 " + com.github.tvbox.osc.mobile.data.OnlineSubtitles.sources
                    .count { com.github.tvbox.osc.mobile.data.OnlineSubtitles.enabled(it) } +
                    "/" + com.github.tvbox.osc.mobile.data.OnlineSubtitles.sources.size + " 个源",
                onClick = { section = PlaybackSection.Subtitle },
            )
            SettingsRow(
                title = "弹幕",
                icon = Icons.Rounded.TextFields,
                iconColor = SettingsTint.Teal,
                subtitle = (if (danmakuToast.value) "提示开启" else "提示关闭") +
                    " · " + (if (frameDanmaku.value) "逐帧引擎" else "旧引擎"),
                onClick = { section = PlaybackSection.Danmaku },
            )
            SettingsRow(
                title = "集号匹配规则",
                icon = Icons.Rounded.Tag,
                iconColor = SettingsTint.Indigo,
                subtitle = "自定义正则 + 预制规则 + 自动兜底",
                onClick = onOpenEpisodeRules,
                divider = false,
            )
        }

        SettingsGroup("小窗与后台") {
            SettingsRow(
                title = "画中画",
                icon = Icons.Rounded.PictureInPictureAlt,
                iconColor = SettingsTint.Indigo,
                subtitle = if (autoPip.value) "自动画中画开启" else "自动画中画关闭",
                onClick = { section = PlaybackSection.Pip },
            )
            SettingsRow(
                title = "后台与音频",
                icon = Icons.Rounded.Headphones,
                iconColor = SettingsTint.Pink,
                subtitle = if (bgPlay.value) "后台播放开启" else "退后台暂停",
                onClick = { section = PlaybackSection.Background },
                divider = false,
            )
        }
        }

        PlaybackSection.Render -> SettingsPage(
            title = "渲染与解码",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup(footer = "渲染在下次起播时生效。") {
            SettingsBlock(title = "Exo 渲染方式") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RenderCard(
                        title = "SurfaceView",
                        tag = "推荐",
                        points = listOf("独立图层，功耗更低", "HDR、高帧率更稳", "小窗缩放更顺滑"),
                        selected = render.value == 1,
                        onClick = { render.set(1) },
                        modifier = Modifier.weight(1f),
                    )
                    RenderCard(
                        title = "TextureView",
                        tag = "兼容",
                        points = listOf("支持左右翻转", "和界面一起做动画", "个别机型黑屏时用"),
                        selected = render.value == 0,
                        onClick = { render.set(0) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            SettingsBlock(title = "EXO 视频解码", hint = "软解走系统软件解码器，底部按钮也可切换") {
                SettingsChoices(listOf(0 to "自动", 1 to "硬解", 2 to "软解"), videoDecode.value, videoDecode::set)
            }
            SettingsBlock(title = "Dolby Vision 输出", hint = "兼容输出按影片配置使用兼容基础层或软件映射") {
                SettingsChoices(listOf(0 to "自动检测", 2 to "兼容输出"), dvOutput.value, dvOutput::set)
            }
            SettingsBlock(title = "默认画面比例", divider = false) {
                SettingsChoices(ScaleChoices.map { it.value to it.label }, scale.value, { scale.set(it) }, columns = 3)
            }
        }

        }

        PlaybackSection.Buffer -> SettingsPage(
            title = "缓冲策略",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup(footer = "下次起播时生效。") {
            SettingsSwitchRow(
                title = "磁盘缓存",
                icon = Icons.Rounded.Bolt,
                iconColor = SettingsTint.Amber,
                subtitle = "播放时下载的分片同时写入磁盘，拖回已播位置直接读磁盘不用重新下载；" +
                    "关闭后纯内存缓冲、不写磁盘，已缓存文件保留。重新进入播放生效，上限在「存储与缓存」里调",
                checked = diskCache.value,
                onCheckedChange = diskCache::set,
            )
            SettingsBlock(title = "策略", hint = BufferHints.getOrElse(buffer.value) { BufferHints[0] }, divider = false) {
                SettingsChoices(BufferChoices.map { it.value to it.label }, buffer.value, { buffer.set(it) }, columns = 4)
                if (buffer.value == 3) {
                    SettingsSlider(
                        title = "起播缓冲",
                        valueLabel = formatBufferSeconds(bufferStart.value),
                        value = bufferStart.value.toFloat(),
                        onValueChange = { bufferStart.set((it / 500).toInt() * 500) },
                        range = 500f..5_000f,
                        steps = 8,
                    )
                    SettingsSlider(
                        title = "重缓冲",
                        valueLabel = formatBufferSeconds(bufferRebuffer.value),
                        value = bufferRebuffer.value.toFloat(),
                        onValueChange = { bufferRebuffer.set((it / 500).toInt() * 500) },
                        range = 500f..10_000f,
                        steps = 18,
                    )
                    SettingsBlock(
                        title = "向前缓冲",
                        hint = if (bufferForwardCustom.value) {
                            "自己填下限和上限秒数：缓冲低于下限开始下载，攒到上限停"
                        } else {
                            "滑杆选上限，下限自动取上限的一半"
                        },
                        divider = false,
                        horizontalInset = false,
                    ) {
                        SettingsChoices(
                            listOf(false to "滑杆档位", true to "自定义上下限"),
                            bufferForwardCustom.value,
                            { bufferForwardCustom.set(it) },
                            columns = 2,
                        )
                        if (!bufferForwardCustom.value) {
                            SettingsSlider(
                                title = "向前缓冲范围",
                                valueLabel = "${bufferForward.value / 2_000}~${bufferForward.value / 1_000} 秒",
                                value = bufferForward.value.toFloat(),
                                onValueChange = { bufferForward.set((it / 5_000).toInt() * 5_000) },
                                range = 10_000f..180_000f,
                                steps = 33,
                            )
                        } else {
                            var minText by remember(resetKey, bufferForwardMin.value) {
                                mutableStateOf((bufferForwardMin.value / 1_000).toString())
                            }
                            var maxText by remember(resetKey, bufferForwardMax.value) {
                                mutableStateOf((bufferForwardMax.value / 1_000).toString())
                            }
                            val minSec = minText.toIntOrNull()
                            val maxSec = maxText.toIntOrNull()
                            val forwardError = when {
                                minSec == null || maxSec == null -> "上下限都要填整数秒"
                                minSec !in 1..300 -> "下限要在 1~300 秒之间"
                                maxSec !in 2..600 -> "上限要在 2~600 秒之间"
                                minSec >= maxSec -> "下限要小于上限"
                                else -> null
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SettingsTextField(
                                    value = minText,
                                    onValueChange = { input ->
                                        minText = input.filter { it.isDigit() }.take(3)
                                        val v = minText.toIntOrNull()
                                        val m = maxText.toIntOrNull()
                                        if (v != null && m != null && v in 1..300 && m in 2..600 && v < m) {
                                            bufferForwardMin.set(v * 1_000)
                                        }
                                    },
                                    label = "下限（秒）",
                                    isError = forwardError != null,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                Text("~", color = scheme.onSurfaceVariant)
                                SettingsTextField(
                                    value = maxText,
                                    onValueChange = { input ->
                                        maxText = input.filter { it.isDigit() }.take(3)
                                        val v = minText.toIntOrNull()
                                        val m = maxText.toIntOrNull()
                                        if (v != null && m != null && v in 1..300 && m in 2..600 && v < m) {
                                            bufferForwardMax.set(m * 1_000)
                                        }
                                    },
                                    label = "上限（秒）",
                                    isError = forwardError != null,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Text(
                                forwardError ?: "已保存 ${bufferForwardMin.value / 1_000}~${bufferForwardMax.value / 1_000} 秒，下次起播生效",
                                fontSize = AppType.BodySmall,
                                color = if (forwardError != null) scheme.error else scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    SettingsSlider(
                        title = "内存占用上限",
                        valueLabel = if (bufferMemory.value == 0) "不限" else "${bufferMemory.value} MB",
                        value = BufferMemoryTiers.indexOf(bufferMemory.value).coerceAtLeast(0).toFloat(),
                        onValueChange = {
                            bufferMemory.set(BufferMemoryTiers[it.toInt().coerceIn(0, BufferMemoryTiers.lastIndex)])
                        },
                        range = 0f..BufferMemoryTiers.lastIndex.toFloat(),
                        steps = BufferMemoryTiers.size - 2,
                    )
                    if (bufferMemory.value > 0) {
                        SettingsBlock(
                            title = "时间与内存谁优先",
                            hint = if (bufferPriority.value == 0) {
                                "时间优先：先攒够向前缓冲下限时长，之后时长和内存谁先到顶停谁，起播更稳"
                            } else {
                                "内存优先：内存到顶立即停下载，哪怕时长还没攒够，省内存但弱网更容易卡"
                            },
                            divider = false,
                            horizontalInset = false,
                        ) {
                            SettingsChoices(
                                listOf(0 to "时间优先", 1 to "内存优先"),
                                bufferPriority.value,
                                { bufferPriority.set(it) },
                                columns = 2,
                            )
                        }
                    }
                    SettingsSlider(
                        title = "已播数据保留",
                        valueLabel = if (bufferBack.value == 0) "不保留" else "${bufferBack.value / 1_000} 秒",
                        value = bufferBack.value.toFloat(),
                        onValueChange = { bufferBack.set((it / 5_000).toInt() * 5_000) },
                        range = 0f..60_000f,
                        steps = 11,
                    )
                }
            }
        }

        }

        PlaybackSection.Behavior -> SettingsPage(
            title = "播放行为",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup() {
            SettingsSwitchRow(
                title = "自动播放",
                icon = Icons.Rounded.PlayArrow,
                iconColor = SettingsTint.Blue,
                subtitle = "进详情页直接开播第一集；关闭后停在封面，点一下播放键再播",
                checked = autoPlay.value,
                onCheckedChange = autoPlay::set,
            )
            SettingsSwitchRow(
                title = "显示播放背景",
                icon = Icons.Rounded.Image,
                iconColor = SettingsTint.Cyan,
                subtitle = "起播和切集的加载过程中用封面垫底；关闭后只显示黑底和加载圈",
                checked = playerBg.value,
                onCheckedChange = playerBg::set,
            )
            SettingsSwitchRow(
                title = "自动播放下一集",
                icon = Icons.Rounded.PlayCircle,
                iconColor = SettingsTint.Green,
                subtitle = "本集播完接着播下一集；单集循环不受影响",
                checked = autoNext.value,
                onCheckedChange = autoNext::set,
            )
            SettingsSwitchRow(
                title = "记忆播放进度",
                subtitle = "再次打开同一集从上次的位置继续",
                checked = resume.value,
                onCheckedChange = resume::set,
            )
            SettingsSwitchRow(
                title = "记忆播放倍速",
                subtitle = "关闭后每次打开播放器都从 1.0x 开始",
                checked = rememberSpeed.value,
                onCheckedChange = rememberSpeed::set,
            )
            SettingsSwitchRow(
                title = "起播自动全屏",
                subtitle = "点开新的一集，出画面后直接进入全屏",
                checked = autoFullscreen.value,
                onCheckedChange = autoFullscreen::set,
            )
            SettingsBlock(title = "默认全屏方向", hint = "自动按视频宽高选择方向") {
                SettingsChoices(
                    FullscreenOrientation.entries.map { it to it.label },
                    fullscreenOrientation.value,
                    fullscreenOrientation::set,
                )
            }
            SettingsSwitchRow(
                title = "移动网络提醒",
                subtitle = "用流量起播时提示一次",
                checked = cellularHint.value,
                onCheckedChange = cellularHint::set,
                divider = false,
            )
        }

        }

        PlaybackSection.Gesture -> SettingsPage(
            title = "手势与操作",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup() {
            SettingsBlock(title = "双击画面") {
                SettingsChoices(listOf(0 to "播放 / 暂停", 1 to "两侧快退快进"), doubleTap.value, { doubleTap.set(it) })
            }
            SettingsBlock(title = "快进快退步长", hint = "播放按钮两侧和双击两侧共用") {
                SettingsChoices(SeekChoices.map { it.value to it.label }, seekStep.value, { seekStep.set(it) })
            }
            SettingsBlock(title = "长按倍速", hint = "按住画面临时加速，松手恢复") {
                SettingsChoices(LongPressChoices.map { it.value to it.label }, longPress.value, { longPress.set(it) })
            }
            SettingsSwitchRow(
                title = "左右滑动调节进度",
                icon = Icons.Rounded.Gesture,
                iconColor = SettingsTint.Orange,
                subtitle = "关闭后只能拖进度条",
                checked = gestureSeek.value,
                onCheckedChange = gestureSeek::set,
            )
            SettingsSwitchRow(
                title = "上下滑动调节亮度和音量",
                subtitle = "左侧亮度，右侧音量；中间上下滑切全屏不受影响",
                checked = gestureLevel.value,
                onCheckedChange = gestureLevel::set,
                divider = false,
            )
        }
        }

        PlaybackSection.Subtitle -> SettingsPage(
            title = "在线字幕源",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup(footer = "共 4 个可直接用的源，关掉的不参与搜索。") {
            com.github.tvbox.osc.mobile.data.OnlineSubtitles.sources.forEach { source ->
                var on by remember(resetKey, source.key) {
                    mutableStateOf(com.github.tvbox.osc.mobile.data.OnlineSubtitles.enabled(source))
                }
                SettingsSwitchRow(
                    title = source.name,
                    subtitle = null,
                    checked = on,
                    onCheckedChange = {
                        on = it
                        com.github.tvbox.osc.mobile.data.OnlineSubtitles.setEnabled(source, it)
                    },
                )
            }
        }

        }

        PlaybackSection.Danmaku -> SettingsPage(
            title = "弹幕",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup() {
            SettingsSwitchRow(
                title = "弹幕提示",
                icon = Icons.Rounded.Subtitles,
                iconColor = SettingsTint.Pink,
                subtitle = "关闭后弹幕加载、搜索、自动匹配、连接等提示都不再弹出",
                checked = danmakuToast.value,
                onCheckedChange = danmakuToast::set,
            )
            SettingsSwitchRow(
                title = "逐帧弹幕引擎",
                subtitle = "跟随屏幕刷新逐帧绘制，高刷屏更顺滑；关闭改用旧引擎，下次打开播放器生效",
                checked = frameDanmaku.value,
                onCheckedChange = frameDanmaku::set,
                divider = false,
            )

        }

        SettingsGroup(
            "集号匹配",
            footer = "从集名里认出这是第几集，弹幕自动匹配靠它。认不准的集名可以在里面加一条自己的正则。",
        ) {
            SettingsRow(
                title = "集号匹配规则",
                subtitle = "自定义正则 + 预制规则 + 自动兜底",
                icon = Icons.Rounded.Tag,
                iconColor = SettingsTint.Indigo,
                onClick = onOpenEpisodeRules,
            )
        }

        }

        PlaybackSection.Pip -> SettingsPage(
            title = "画中画",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup() {
            if (!pipSupported || !pipAllowed) {
                SettingsBlock {
                    if (!pipSupported) {
                        SettingsNotice("当前设备不支持画中画")
                    } else {
                        SettingsNotice("画中画权限已在系统中关闭", action = "去开启") { PipController.openSystemSettings(context) }
                    }
                }
            }
            SettingsSwitchRow(
                title = "自动画中画",
                icon = Icons.Rounded.PictureInPictureAlt,
                iconColor = SettingsTint.Indigo,
                subtitle = "播放中回到桌面或切走应用，自动缩成小窗继续播",
                checked = autoPip.value,
                enabled = pipSupported,
                onCheckedChange = autoPip::set,
            )
            SettingsSwitchRow(
                title = "小窗控制按钮",
                subtitle = "上一集 / 播放暂停 / 下一集，没有上下集时换成快退快进",
                checked = pipActions.value,
                enabled = pipSupported,
                onCheckedChange = pipActions::set,
            )
            SettingsSwitchRow(
                title = "小窗隐藏弹幕",
                subtitle = "小窗里弹幕会挡住大半画面",
                checked = pipHideDanmaku.value,
                enabled = pipSupported,
                onCheckedChange = pipHideDanmaku::set,
                divider = false,
            )
        }

        }

        PlaybackSection.Background -> SettingsPage(
            title = "后台与音频",
            onBack = { section = PlaybackSection.Hub },
        ) {
        SettingsGroup() {
            SettingsSwitchRow(
                title = "后台播放",
                icon = Icons.Rounded.Headphones,
                iconColor = SettingsTint.Pink,
                subtitle = "锁屏或退到后台继续出声，通知栏可控制；关闭则退后台暂停",
                checked = bgPlay.value,
                onCheckedChange = { enabled ->
                    if (enabled &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    bgPlay.set(enabled)
                },
            )
            SettingsSwitchRow(
                title = "与其他应用互斥",
                subtitle = "其他应用开始放声音、来电时自动暂停",
                checked = audioFocus.value,
                onCheckedChange = audioFocus::set,
            )
            SettingsSwitchRow(
                title = "耳机断开时暂停",
                subtitle = "拔出耳机或蓝牙断开，避免突然外放",
                checked = noisyPause.value,
                onCheckedChange = noisyPause::set,
                divider = false,
            )
        }

        }

    }

    DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
            AppAlertDialog(
                visible = showReset,
                onDismissRequest = { showReset = false },
                containerColor = scheme.surface,
                title = { Text("恢复默认播放设置", color = scheme.onSurface) },
                text = { Text("渲染方式、内核、画中画、手势等选项都会恢复默认。", color = scheme.onSurfaceVariant) },
                confirmButton = {
                    TextButton(onClick = {
                        showReset = false
                        PlaybackPrefs.reset()
                        com.github.tvbox.osc.mobile.cache.CachePrefs.videoDiskCache = true
                        PipController.refresh()
                        resetKey++
                        AppToast.show(context, "已恢复默认")
                    }) { Text("恢复", color = scheme.primary) }
                },
                dismissButton = { TextButton(onClick = { showReset = false }) { Text("取消") } },
            )
    }
}

/** 渲染方式二选一：卡片里直接列出各自的长处，选的时候不用查资料 */
@Composable
private fun RenderCard(
    title: String,
    tag: String,
    points: List<String>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val accent = settingsAccent()
    val shape = RoundedCornerShape(AppRadius.Md)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.14f) else settingsIdleFill())
            .border(if (selected) 1.5.dp else 1.dp, if (selected) accent else settingsBorder(), shape)
            .clickable {
                if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                fontSize = AppType.BodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) accent else scheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, null, tint = accent, modifier = Modifier.size(AppIcon.Sm))
            }
        }
        Spacer(Modifier.height(4.dp))
        SettingsBadge(tag, color = if (selected) accent else scheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        points.forEach { point ->
            Text(
                "· $point",
                fontSize = AppType.Caption,
                lineHeight = 16.sp,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

