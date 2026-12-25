package com.github.tvbox.osc.mobile.plugins

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import java.text.NumberFormat
import java.util.Locale

private val StarAmber = Color(0xFFF59E0B)
private val StarAmberDeep = Color(0xFFD97706)

// 内嵌版删除 PluginUiKit 后，星标组件仍需的几个视觉小件原样内联于此。
@Composable
@ReadOnlyComposable
private fun pluginUiDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.4f

@Composable
@ReadOnlyComposable
private fun opaquePluginSurface(): Color {
    val surface = MaterialTheme.colorScheme.surfaceContainer
    return if (surface.alpha >= 0.99f) surface else surface.copy(alpha = 1f)
}

private fun Modifier.pluginAmbientGlow(accent: Color, strength: Float = 0.14f): Modifier = drawBehind {
    drawRect(
        Brush.verticalGradient(
            listOf(accent.copy(alpha = strength * 0.85f), Color.Transparent),
            startY = 0f,
            endY = size.height * 0.65f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(accent.copy(alpha = strength * 1.15f), Color.Transparent),
            center = Offset(size.width, 0f),
            radius = size.width * 0.95f,
        ),
    )
}

@Composable
private fun PluginGlyph(icon: ImageVector, accent: Color, modifier: Modifier = Modifier, size: Dp = 42.dp, radius: Dp = 12.dp) {
    val top = lerp(accent, Color.White, 0.14f)
    val bottom = lerp(accent, Color.Black, 0.08f)
    Box(
        modifier.size(size).clip(themedShape(radius)).background(Brush.linearGradient(listOf(top, bottom))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(size * 0.54f), tint = Color.White)
    }
}

private enum class PluginButtonStyle { Primary, Tonal, Soft, Danger, Ghost }

@Composable
private fun PluginButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PluginButtonStyle = PluginButtonStyle.Primary,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    loading: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val dark = pluginUiDark()
    val (container, content) = when (style) {
        PluginButtonStyle.Primary -> colors.primary to colors.onPrimary
        PluginButtonStyle.Tonal -> colors.primary.copy(alpha = if (dark) 0.22f else 0.11f) to colors.primary
        PluginButtonStyle.Soft -> colors.onSurface.copy(alpha = if (dark) 0.10f else 0.06f) to colors.onSurface
        PluginButtonStyle.Danger -> colors.error to colors.onError
        PluginButtonStyle.Ghost -> Color.Transparent to colors.primary
    }
    val shape = themedShape(height / 2)
    val disabledContainer = if (container == Color.Transparent) Color.Transparent else colors.onSurface.copy(alpha = 0.06f)
    Surface(
        onClick = onClick,
        enabled = enabled && !loading,
        shape = shape,
        color = if (enabled) container else disabledContainer,
        contentColor = if (enabled) content else colors.onSurface.copy(alpha = 0.36f),
        modifier = modifier.heightIn(min = height),
    ) {
        Row(
            Modifier.padding(horizontal = if (height < 40.dp) 14.dp else 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            else if (icon != null) Icon(icon, null, Modifier.size(if (height < 40.dp) 16.dp else 18.dp))
            if (loading || icon != null) Spacer(Modifier.width(7.dp))
            Text(
                text,
                fontSize = if (height < 40.dp) 13.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private enum class PluginTone { Neutral, Accent, Success, Warning, Danger }

@Composable
private fun toneColor(tone: PluginTone): Color = when (tone) {
    PluginTone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    PluginTone.Accent -> MaterialTheme.colorScheme.primary
    PluginTone.Success -> if (pluginUiDark()) Color(0xFF4ADE80) else Color(0xFF16A34A)
    PluginTone.Warning -> if (pluginUiDark()) Color(0xFFFBBF24) else Color(0xFFD97706)
    PluginTone.Danger -> MaterialTheme.colorScheme.error
}

@Composable
private fun PluginChip(text: String, tone: PluginTone = PluginTone.Neutral, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    val color = toneColor(tone)
    val dark = pluginUiDark()
    val background = if (tone == PluginTone.Neutral) MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.10f else 0.06f)
        else color.copy(alpha = if (dark) 0.20f else 0.11f)
    Row(
        modifier.clip(CircleShape).background(background).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(12.dp), tint = color); Spacer(Modifier.width(3.dp)) }
        Text(text, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun formatStarInt(value: Int?): String =
    value?.let { NumberFormat.getIntegerInstance(Locale.US).format(it) } ?: "—"

private fun formatStarPct(progress: Float): String {
    val pct = progress * 100f
    return when {
        pct >= 100f -> "100%"
        pct >= 10f -> String.format(Locale.US, "%.1f%%", pct)
        pct > 0f -> String.format(Locale.US, "%.2f%%", pct)
        else -> "0%"
    }
}

@Composable
private fun StarProgressTrack(
    progress: Float,
    unlocked: Boolean,
    height: Dp = 6.dp,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = pluginUiDark()
    val animated by animateFloatAsState(
        targetValue = if (progress > 0f) progress.coerceAtLeast(0.02f) else 0f,
        animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing),
        label = "star-progress",
    )
    val fillBrush = if (unlocked) {
        val green = toneColor(PluginTone.Success)
        Brush.horizontalGradient(listOf(green, green.copy(alpha = 0.85f)))
    } else {
        Brush.horizontalGradient(listOf(colors.primary, StarAmber))
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(colors.onSurface.copy(alpha = if (dark) 0.12f else 0.08f)),
    ) {
        if (animated > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(fillBrush),
            )
        }
    }
}

/**
 * Shared clickable row highlighting the open-sourced Plugin SDK (unlocked at 500+ stars).
 */
@Composable
private fun PluginSdkOpenRow(
    onOpenSdk: () -> Unit,
    compact: Boolean = false,
    fillHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = pluginUiDark()
    val green = toneColor(PluginTone.Success)
    val shape = themedShape(if (compact) 12.dp else 14.dp)

    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(green.copy(alpha = if (dark) 0.14f else 0.085f))
            .clickable(onClick = onOpenSdk)
            .padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (fillHeight) 11.dp else if (compact) 8.dp else 9.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
        PluginGlyph(
            icon = Icons.Rounded.Code,
            accent = green,
            size = if (compact) 28.dp else 32.dp,
            radius = if (compact) 8.dp else 10.dp,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = if (compact) "插件开发套件已开源" else "插件开发套件同步开源",
                fontSize = if (compact) 12.5.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (compact) "koreplay-plugin-sdk · 调试宿主"
                else "koreplay-plugin-sdk · 调试宿主与审核包工具",
                fontSize = if (compact) 11.sp else 11.5.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier
                .clip(CircleShape)
                .background(green.copy(alpha = if (dark) 0.22f else 0.14f))
                .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 4.dp else 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = if (compact) "SDK" else "插件 SDK",
                fontSize = if (compact) 11.sp else 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = green,
            )
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(12.dp), tint = green)
        }
    }
}

/**
 * 1) App startup prompt dialog — native Koreplay surfaceContainer + ambient glow + soft controls.
 * Adapts cleanly across both landscape and portrait screens; dismissible once or forever ("不再提醒").
 */
@Composable
internal fun OpenSourceStarStartupDialog(
    state: OpenSourceStarState,
    onStar: () -> Unit,
    onDismissOnce: () -> Unit,
    onNeverRemind: () -> Unit,
) {
    if (!state.showStartupPrompt) return
    val colors = MaterialTheme.colorScheme
    val dark = pluginUiDark()
    val context = LocalContext.current
    val accent = if (state.unlocked) toneColor(PluginTone.Success) else StarAmber

    Dialog(
        onDismissRequest = onDismissOnce,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            val landscape = maxWidth > maxHeight && maxWidth >= 560.dp
            Surface(
                modifier = Modifier
                    .widthIn(max = if (landscape) 500.dp else 400.dp)
                    .fillMaxWidth(),
                shape = themedShape(24.dp),
                color = opaquePluginSurface(),
                shadowElevation = 18.dp,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .pluginAmbientGlow(accent, strength = if (dark) 0.16f else 0.12f)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = 20.dp,
                            end = 16.dp,
                            top = if (landscape) 15.dp else 18.dp,
                            bottom = if (landscape) 15.dp else 18.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (landscape) 12.dp else 14.dp),
                ) {
                    // Header row: PluginGlyph + title + status chip + refresh + close
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PluginGlyph(Icons.Rounded.Star, accent, size = 42.dp, radius = 13.dp)
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(start = 12.dp, end = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = if (state.unlocked) "888 星达成 · PC 端开源已解锁" else "Star 满 ${formatStarInt(state.goal)} 解锁 PC 端开源",
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                PluginChip(
                                    text = if (state.unlocked) "已解锁" else "开源计划",
                                    tone = if (state.unlocked) PluginTone.Success else PluginTone.Warning,
                                )
                            }
                            Text(
                                text = "Koreplay Android 源码仓库 · 点亮 Star 助力 PC 端开源",
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { OpenSourceStarRepository.refreshIfStale(force = true) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, "刷新 Star 数", Modifier.size(17.dp), tint = colors.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = onDismissOnce,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(Icons.Rounded.Close, "关闭提示", Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                        }
                    }

                    // Soft tinted stats well
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(end = 4.dp)
                            .clip(themedShape(16.dp))
                            .background(colors.onSurface.copy(alpha = if (dark) 0.06f else 0.04f))
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    formatStarInt(state.count),
                                    fontSize = 25.sp,
                                    lineHeight = 27.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.onSurface,
                                )
                                Text(
                                    " / ${formatStarInt(state.goal)} ★",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                PluginChip(
                                    text = when {
                                        state.unlocked -> "目标达成"
                                        state.remaining != null -> "还差 ${formatStarInt(state.remaining)} ★"
                                        else -> "实时同步中"
                                    },
                                    tone = if (state.unlocked) PluginTone.Success else PluginTone.Accent,
                                )
                                if (state.count != null) {
                                    Text(
                                        formatStarPct(state.progress),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        StarProgressTrack(state.progress, state.unlocked, height = 7.dp)
                    }

                    // Halfway milestone thank-you: open-sourced Plugin SDK entry
                    PluginSdkOpenRow(
                        onOpenSdk = { openOpenSourcePluginSdkRepo(context) },
                        compact = !landscape,
                        modifier = Modifier.padding(end = 4.dp),
                    )

                    // Action buttons
                    if (landscape) {
                        Row(
                            Modifier.fillMaxWidth().padding(end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PluginButton(
                                text = "不再提醒",
                                onClick = onNeverRemind,
                                style = PluginButtonStyle.Soft,
                                height = 40.dp,
                            )
                            PluginButton(
                                text = "稍后再说",
                                onClick = onDismissOnce,
                                style = PluginButtonStyle.Soft,
                                height = 40.dp,
                            )
                            PluginButton(
                                text = "前往 GitHub 点亮 Star",
                                onClick = onStar,
                                modifier = Modifier.weight(1f),
                                style = PluginButtonStyle.Primary,
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                height = 40.dp,
                            )
                        }
                    } else {
                        Column(
                            Modifier.fillMaxWidth().padding(end = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PluginButton(
                                text = "前往 GitHub 点亮 Star",
                                onClick = onStar,
                                modifier = Modifier.fillMaxWidth(),
                                style = PluginButtonStyle.Primary,
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                height = 44.dp,
                            )
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PluginButton(
                                    text = "不再提醒",
                                    onClick = onNeverRemind,
                                    modifier = Modifier.weight(1f),
                                    style = PluginButtonStyle.Soft,
                                    height = 38.dp,
                                )
                                PluginButton(
                                    text = "稍后再说",
                                    onClick = onDismissOnce,
                                    modifier = Modifier.weight(1f),
                                    style = PluginButtonStyle.Soft,
                                    height = 38.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * 3) Native soft-tinted embedded strip (landscape & portrait responsive).
 */
@Composable
internal fun OpenSourceStarUpdateStrip(
    state: OpenSourceStarState,
    onStar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = pluginUiDark()
    val context = LocalContext.current
    val accent = if (state.unlocked) toneColor(PluginTone.Success) else if (dark) StarAmber else StarAmberDeep
    val green = toneColor(PluginTone.Success)
    val shape = themedShape(14.dp)
    val goalText = formatStarInt(state.goal)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.onSurface.copy(alpha = if (dark) 0.07f else 0.045f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        val wide = maxWidth >= 460.dp
        val compact = maxWidth < 320.dp

        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(themedShape(10.dp))
                    .clickable(onClick = onStar),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                PluginGlyph(Icons.Rounded.Star, if (state.unlocked) green else StarAmber, size = 30.dp, radius = 9.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when {
                            state.unlocked -> "已达成 $goalText ★ · PC 端开源已解锁"
                            wide -> "Android 已开源 · 满 $goalText ★ 解锁 PC 端开源"
                            else -> "满 $goalText ★ 解锁 PC 端开源"
                        },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            state.unlocked && state.count != null -> "主仓库当前 ${formatStarInt(state.count)} ★ · 感谢支持开源"
                            state.count != null && state.remaining != null -> "主仓库 ${formatStarInt(state.count)} / $goalText ★ · 还差 ${formatStarInt(state.remaining)} ★"
                            else -> "Android 源码仓库满 $goalText Star 解锁 PC 端源码"
                        },
                        fontSize = 11.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (dark) 0.2f else 0.12f))
                        .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        if (state.unlocked) "查看" else if (compact) "Star" else "去 Star",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                }
            }
            if (state.count != null) {
                StarProgressTrack(state.progress, state.unlocked, height = 4.dp)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(themedShape(10.dp))
                    .background(green.copy(alpha = if (dark) 0.14f else 0.085f))
                    .clickable { openOpenSourcePluginSdkRepo(context) }
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PluginChip("SDK", tone = PluginTone.Success)
                Text(
                    text = if (wide) "koreplay-plugin-sdk · 插件开发套件已同步开源" else "koreplay-plugin-sdk · 插件开发套件",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(13.dp), tint = green)
            }
        }
    }
}

@Composable
internal fun rememberOpenSourceStarState(): OpenSourceStarState {
    val context = LocalContext.current
    LaunchedEffect(context) {
        OpenSourceStarRepository.init(context)
    }
    return OpenSourceStarRepository.state.collectAsState().value
}
