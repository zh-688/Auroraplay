package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.theme.AppDividerAlpha

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.github.tvbox.osc.mobile.ui.anim.AppDialog
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperDialogScrim

/*
 * 设置里的表单弹窗（新增接口……）：一套统一的高级感外观。
 *
 * - 大圆角卡片 + 顶部一层强调色的淡光晕，头部是彩色图标块 + 标题 + 一句说明；
 * - 输入框是「标签在上、浅色填充、聚焦时强调色描边」，错误直接写在框下面，不再弹 Toast；
 * - 底部两颗等高大按钮：次要「取消」+ 主要「保存」，保存中按钮里转圈；
 * - 宽度最多 520dp 居中（平板横屏不会被拉成一长条），内容超高时中间滚动、头尾固定，键盘弹出时整体让开。
 */

private val CardShape = RoundedCornerShape(AppRadius.Lg)
private val FieldShape = RoundedCornerShape(AppRadius.Md)

@Composable
fun SettingsFormDialog(
    visible: Boolean = true,
    icon: ImageVector,
    iconColor: Color,
    title: String,
    onDismiss: () -> Unit,
    /** null 且 [dismissText] 也为 null = 无底部按钮（点弹窗外/返回关闭，如观看时长） */
    confirmText: String?,
    onConfirm: () -> Unit,
    subtitle: String? = null,
    confirmEnabled: Boolean = true,
    loading: Boolean = false,
    loadingText: String? = null,
    /** null = 只有一颗确认按钮（信息类弹窗：关于、免责声明） */
    dismissText: String? = "取消",
    /** 换掉默认的「图标 + 标题 + 说明」头部（关于页的应用图标头图） */
    header: (@Composable () -> Unit)? = null,
    /** 头部右上角的小动作（如观看时长的清空图标），不占底部按钮区 */
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    AppDialog(
        visible = visible,
        onDismissRequest = { if (!loading) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = !loading),
    ) {
        DialogGlassOverlay {
            val scheme = MaterialTheme.colorScheme
            val accent = scheme.primary
            val screenHeight = LocalConfiguration.current.screenHeightDp
            Box(
                Modifier.fillMaxSize().imePadding().padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .heightIn(max = (screenHeight - 48).coerceAtLeast(320).dp)
                        .shadow(24.dp, CardShape, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.28f))
                        // 容器走弹窗玻璃底（壁纸同色、明暗度可调），不再铺 surface 白卡；
                        // scheme 在 AppDialog 内取，已是 DialogGlassOverlay 玻璃配色
                        .appDialogGlass(
                            solid = scheme.surfaceContainerHigh,
                            shape = CardShape,
                            borderFallback = scheme.outlineVariant,
                        )
                        .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.07f), Color.Transparent), endY = 420f)),
                ) {
                    // 头部
                    Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = if (header != null) 8.dp else 20.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (header != null) {
                            Box(Modifier.weight(1f).padding(top = 12.dp)) { header() }
                        } else {
                            SettingsIconTile(icon, iconColor, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f).padding(top = 1.dp)) {
                                Text(title, fontSize = AppType.Headline, fontWeight = FontWeight.SemiBold, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (subtitle != null) {
                                    Spacer(Modifier.height(3.dp))
                                    Text(subtitle, fontSize = AppType.BodySmall, lineHeight = 17.sp, color = scheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (headerAction != null) {
                            Spacer(Modifier.width(8.dp))
                            headerAction()
                        }
                    }
                    // 表单（超高时只有这里滚动）：下面还有内容时底部渐隐、按钮上方出一条分隔线，不会被硬切一刀
                    val hasFooter = confirmText != null || dismissText != null
                    val scroll = rememberScrollState()
                    val surface = wallpaperDialogScrim(scheme.surfaceContainerHigh)
                    Box(Modifier.weight(1f, fill = false)) {
                        Column(
                            Modifier
                                .verticalScroll(scroll)
                                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = if (hasFooter) 12.dp else 20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            content = content,
                        )
                        if (scroll.canScrollForward) {
                            Box(
                                Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(28.dp)
                                    .background(Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface))),
                            )
                        }
                    }
                    if (hasFooter && (scroll.canScrollForward || scroll.canScrollBackward)) {
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(scheme.outlineVariant.copy(alpha = AppDividerAlpha)))
                    }
                    // 底部按钮（无按钮的信息弹窗整块不渲染，靠点外/返回关闭）
                    if (hasFooter) Row(
                        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (dismissText != null) OutlinedButton(
                            onClick = onDismiss,
                            enabled = !loading,
                            shape = RoundedCornerShape(AppRadius.Md),
                            border = BorderStroke(1.dp, scheme.outlineVariant),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text(dismissText, fontSize = AppType.Title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        if (confirmText != null) Button(
                            onClick = onConfirm,
                            enabled = confirmEnabled && !loading,
                            shape = RoundedCornerShape(AppRadius.Md),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.weight(1.4f).heightIn(min = 48.dp),
                        ) {
                            if (loading) {
                                com.github.tvbox.osc.mobile.ui.AppLoading(inline = true, color = scheme.onPrimary)
                                if (loadingText != null) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(loadingText, fontSize = AppType.Title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            } else {
                                Text(confirmText, fontSize = AppType.Title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 表单输入框：标签在上，浅填充底，聚焦时强调色描边；[error] 非空时描边变红、框下写原因。
 * [trailing] 放在框内右侧（比如一个清空按钮）。
 */
@Composable
fun SettingsFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    supporting: String? = null,
    error: String? = null,
    required: Boolean = false,
    optional: Boolean = false,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 4,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val borderColor by animateColorAsState(
        when {
            error != null -> scheme.error
            focused -> scheme.primary
            else -> scheme.outlineVariant.copy(alpha = 0.0f)
        },
        AppMotion.microSpec(), label = "fieldBorder",
    )
    val fill = if (focused) scheme.primary.copy(alpha = 0.05f) else scheme.onSurface.copy(alpha = 0.05f)
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 2.dp, bottom = 8.dp)) {
            Text(label, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            if (required) Text(" *", fontSize = AppType.BodySmall, color = scheme.error)
            if (optional) Text("  可选", fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant.copy(alpha = 0.8f))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            maxLines = maxLines,
            textStyle = TextStyle(fontSize = AppType.Title, lineHeight = 21.sp, color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            keyboardActions = keyboardActions,
            interactionSource = interaction,
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(FieldShape)
                        .background(fill)
                        .border(if (focused || error != null) 1.5.dp else 1.dp, borderColor, FieldShape)
                        .padding(start = 12.dp, end = if (trailing != null) 4.dp else 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        if (value.isEmpty()) {
                            Text(
                                placeholder,
                                fontSize = AppType.Title,
                                color = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                maxLines = if (singleLine) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                    if (trailing != null) trailing()
                }
            },
        )
        AnimatedVisibility(error != null, enter = fadeIn(AppMotion.spec()) + expandVertically(AppMotion.spec()), exit = fadeOut(AppMotion.spec()) + shrinkVertically(AppMotion.spec())) {
            Row(Modifier.padding(start = 2.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = scheme.error, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(error.orEmpty(), fontSize = AppType.BodySmall, lineHeight = 16.sp, color = scheme.error)
            }
        }
        if (error == null && supporting != null) {
            Text(
                supporting,
                fontSize = AppType.BodySmall,
                lineHeight = 16.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp, top = 8.dp),
            )
        }
    }
}

/** 输入框下方的快捷动作胶囊：粘贴、选择本地文件… */
@Composable
fun SettingsFormChip(icon: ImageVector, text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(accent.copy(alpha = if (enabled) 0.10f else 0.04f))
            .clickable(enabled = enabled, onClick = onClick)
            // 触摸高至少 40dp（图标 18 + 上下内边距原只有约 34）
            .heightIn(min = 40.dp)
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = accent.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(AppIcon.Sm))
        Spacer(Modifier.width(4.dp))
        Text(text, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = accent.copy(alpha = if (enabled) 1f else 0.4f), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/** 一排快捷动作胶囊，放在输入框正下方 */

/** 说明卡片：浅底 + 信息图标，放支持的格式、注意事项 */
@Composable
fun SettingsFormHint(text: String, icon: ImageVector = Icons.Rounded.Info, tags: List<String> = emptyList()) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.onSurface.copy(alpha = 0.04f))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, null, tint = scheme.onSurfaceVariant.copy(alpha = 0.8f), modifier = Modifier.size(AppIcon.Sm).padding(top = 1.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            if (tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    tags.forEach { tag ->
                        Text(
                            tag,
                            fontSize = AppType.Caption,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppRadius.Sm))
                                .background(scheme.onSurface.copy(alpha = 0.06f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(text, fontSize = AppType.BodySmall, lineHeight = 17.sp, color = scheme.onSurfaceVariant)
        }
    }
}

/** 可折叠的一组可选项（高级选项） */
