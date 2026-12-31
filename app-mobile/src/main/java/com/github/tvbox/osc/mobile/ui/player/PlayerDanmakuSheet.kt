package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.github.tvbox.osc.mobile.data.Episode
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.github.tvbox.osc.mobile.data.PlaySource
import com.github.tvbox.osc.mobile.ui.danmaku.DanmakuEffectsSettings
import com.github.tvbox.osc.player.TrackInfoBean
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.PlayerHelper
import com.github.tvbox.osc.player.MyVideoView

/** 弹幕设置：开关 + 带重置的滑条，拖动实时预览、松手持久化 */
@Composable
internal fun DanmakuSettingsContent(session: PlayerSession, onOpenStyle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val style = com.github.tvbox.osc.mobile.ui.danmaku.rememberDanmakuStyleState { session.refreshDanmakuStyle() }
    // 拖动期间的全部当前值：任何一根滑条变化都用整组值做引擎预览
    var lines by remember { mutableStateOf(DanmuHelper.getMaxLine()) }
    var scale by remember { mutableStateOf(DanmuHelper.getSizeScale()) }
    var speed by remember { mutableStateOf(DanmuHelper.getSpeed()) }
    var alpha by remember { mutableStateOf(DanmuHelper.getAlpha()) }
    var stroke by remember { mutableStateOf(DanmuHelper.getStroke()) }

    fun preview() = session.previewDanmakuSettings(lines, scale, speed, alpha, stroke)
    fun commit() = session.commitDanmakuSettings(lines, scale, speed, alpha, stroke)

    Column {
        Text(
            text = "拖动实时生效，松手保存",
            fontSize = 11.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 6.dp),
        )
        com.github.tvbox.osc.mobile.ui.danmaku.DanmakuStylePreview(
            style,
            lines = lines,
            scale = scale,
            speed = speed,
            alpha = alpha,
            stroke = stroke.toFloat(),
        )
        Spacer(Modifier.height(6.dp))
        com.github.tvbox.osc.mobile.ui.danmaku.DanmakuColorSwitches(style)
        PanelRow(
            title = "外观、色池与字体",
            detail = com.github.tvbox.osc.mobile.ui.danmaku.DanmakuFontStore.nameOf(style.font),
            icon = androidx.compose.material.icons.Icons.Rounded.Palette,
            onClick = onOpenStyle,
        )
        DanmakuEffectsSettings(onChanged = { session.refreshDanmakuStyle() })

        com.github.tvbox.osc.mobile.ui.danmaku.DanmakuDisplaySliders(
            lines = lines,
            scale = scale,
            speed = speed,
            alpha = alpha,
            stroke = stroke,
            onChange = { l, sc, sp, a, st ->
                lines = l; scale = sc; speed = sp; alpha = a; stroke = st
                preview()
            },
            onCommit = { commit() },
        )
    }
}

/** 弹幕时延：提前/延后 + 分钟/秒微调 + 快捷档 */
@Composable
internal fun DanmakuDelayContent(session: PlayerSession, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val initial = session.danmakuOffsetMs
    var ahead by remember { mutableStateOf(initial >= 0) }
    var minutes by remember { mutableStateOf((kotlin.math.abs(initial) / 60_000L).toInt()) }
    var seconds by remember {
        mutableStateOf(String.format("%.1f", (kotlin.math.abs(initial) % 60_000L) / 1000f))
    }

    fun currentOffsetMs(): Long {
        val total = (minutes.coerceIn(0, 120) * 60_000L) + ((seconds.toFloatOrNull() ?: 0f) * 1000).toLong()
        return (if (ahead) total else -total).coerceIn(-7_200_000L, 7_200_000L)
    }

    val offsetNow = currentOffsetMs()
    LaunchedEffect(offsetNow) {
        kotlinx.coroutines.delay(300)
        if (offsetNow != session.danmakuOffsetMs) session.setDanmakuOffset(offsetNow)
    }
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "调整即时生效，正值提前，负值延后。",
            fontSize = 12.sp,
            color = scheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        // 当前值卡
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadius.Md))
                .background(scheme.surfaceContainerHighest)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = session.formatDanmakuOffset(currentOffsetMs()),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "支持 0 到 120 分钟，秒数精确到 0.1 秒",
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(14.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = ahead,
                onClick = { ahead = true },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("提前", fontSize = 13.sp) }
            SegmentedButton(
                selected = !ahead,
                onClick = { ahead = false },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("延后", fontSize = 13.sp) }
        }
        Spacer(Modifier.height(12.dp))
        DelayAdjustCard(
            title = "分钟",
            subtitle = "可以直接输入自定义分钟数",
            valueLabel = "$minutes 分钟",
            onMinus = { if (minutes > 0) minutes-- },
            onPlus = { if (minutes < 120) minutes++ },
        ) { value -> minutes = (value.toIntOrNull() ?: 0).coerceIn(0, 120) }
        Spacer(Modifier.height(12.dp))
        DelayAdjustCard(
            title = "秒",
            subtitle = "可以直接输入自定义秒数",
            valueLabel = "$seconds 秒",
            onMinus = {
                val current = ((seconds.toFloatOrNull() ?: 0f) - 0.1f).coerceAtLeast(0f)
                seconds = String.format("%.1f", current)
            },
            onPlus = {
                val current = ((seconds.toFloatOrNull() ?: 0f) + 0.1f).coerceAtMost(59.9f)
                seconds = String.format("%.1f", current)
            },
        ) { value ->
            seconds = String.format("%.1f", (value.toFloatOrNull() ?: 0f).coerceIn(0f, 59.9f))
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "延后1分" to -60_000L,
                "延后10秒" to -10_000L,
                "重置" to 0L,
                "提前10秒" to 10_000L,
                "提前1分" to 60_000L,
            ).forEach { (label, offset) ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(AppRadius.Pill))
                        .background(scheme.secondaryContainer)
                        .clickable {
                            if (offset == 0L) {
                                ahead = true
                                minutes = 0
                                seconds = "0.0"
                            } else {
                                ahead = offset > 0
                                minutes = (kotlin.math.abs(offset) / 60_000L).toInt()
                                seconds = String.format("%.1f", (kotlin.math.abs(offset) % 60_000L) / 1000f)
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(label, fontSize = 13.sp, color = scheme.onSecondaryContainer)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { session.setDanmakuOffset(currentOffsetMs()); onDismiss() }, modifier = Modifier.fillMaxWidth()) {
            Text("完成", fontSize = 13.sp)
        }
    }
}

/** 分钟/秒微调卡：标题 + 当前值 + 加减钮 + 数字输入框 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DelayAdjustCard(
    title: String,
    subtitle: String,
    valueLabel: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onInput: (String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val cardRequester = remember { BringIntoViewRequester() }
    Column(
        Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(cardRequester)
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(valueLabel, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onMinus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "减少", modifier = Modifier.size(22.dp))
            }
            IconButton(onClick = onPlus, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = "增加", modifier = Modifier.size(22.dp))
            }
        }
        TextField(
            value = text,
            onValueChange = { value ->
                text = value
                onInput(value)
            },
            singleLine = true,
            placeholder = { Text(if (title == "分钟") "输入分钟数" else "输入秒数，可带小数", fontSize = 13.sp) },
            suffix = { Text(if (title == "分钟") "分" else "秒", fontSize = 13.sp) },
            shape = RoundedCornerShape(AppRadius.Md),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
            modifier = Modifier.fillMaxWidth().onFocusChanged { state ->
                if (state.isFocused) {
                    scope.launch {
                        kotlinx.coroutines.delay(300)
                        runCatching { cardRequester.bringIntoView() }
                    }
                }
            },
        )
    }
}
