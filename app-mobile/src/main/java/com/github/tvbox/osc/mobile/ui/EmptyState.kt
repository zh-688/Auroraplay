package com.github.tvbox.osc.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.theme.AppIcon
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppType
import com.github.tvbox.osc.mobile.ui.theme.LocalThemeConfig

/**
 * 空/错误态统一模板（全站一套尺寸字号）：圆底图标 72dp（compact 52dp，设置预览小档 36dp）+
 * 标题 18sp（compact 15.5sp，预览 14sp）SemiBold + 说明 12.5sp（预览 11sp）行高 1.45 +
 * 主按钮胶囊 44dp。走 MaterialTheme 配色，深浅色与壁纸下都可读。
 * 开关在主题与外观 → 字号与间距「空状态模板」：关掉只剩标题+说明+按钮。
 * [primaryActionLabel]/[onPrimaryAction] 是模板主按钮；复杂操作仍可用 [actions]。
 * [error]=true 是错误变体：圆底与图标改 error 色（其余尺寸/字号/按钮与空态一致），
 * 加载失败类页面统一走它 + 主按钮「重试」，不再各写 Text+TextButton。
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    compact: Boolean = false,
    /** 错误变体：图标圆底与图标走 scheme.error，区分「没内容」与「加载失败」 */
    error: Boolean = false,
    /** 设置页预览小档：真组件同结构同配色，只缩尺寸与兄弟预览同密度，不用于真实页面 */
    preview: Boolean = false,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    actions: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val template = LocalThemeConfig.current.emptyStateTemplate
    val scrollState = rememberScrollState()
    Column(
        modifier
            .fillMaxWidth()
            // 横屏高度矮、文案长时整块可滚，按钮不会被裁到屏外够不着；
            // 预览小档不滚（设置页里嵌套滚动会抢手势）
            .then(if (preview) Modifier else Modifier.verticalScroll(scrollState))
            .padding(
                horizontal = if (preview) 12.dp else if (compact) 20.dp else 36.dp,
                vertical = if (preview) 0.dp else 16.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (template) {
            Box(
                Modifier
                    .size(if (preview) 36.dp else if (compact) 52.dp else 72.dp)
                    .clip(CircleShape)
                    .background(
                        com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush(
                            (if (error) scheme.error else scheme.primary)
                                .copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (error) scheme.error else scheme.primary,
                    modifier = Modifier.size(if (preview) AppIcon.Sm else if (compact) AppIcon.Md else AppIcon.Lg),
                )
            }
            Spacer(Modifier.height(if (preview) 6.dp else if (compact) 12.dp else 16.dp))
        }
        Text(
            title,
            color = scheme.onSurface,
            fontSize = if (preview) AppType.Body else if (compact) AppType.Title else AppType.Headline,
            lineHeight = AppType.titleLineHeight(if (preview) AppType.Body else if (compact) AppType.Title else AppType.Headline),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (!message.isNullOrBlank()) {
            Spacer(Modifier.height(if (preview) 4.dp else 8.dp))
            Text(
                message,
                color = scheme.onSurfaceVariant,
                fontSize = if (preview) AppType.Caption else AppType.BodySmall,
                lineHeight = AppType.bodyLineHeight(if (preview) AppType.Caption else AppType.BodySmall),
                textAlign = TextAlign.Center,
                maxLines = 8,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 420.dp),
            )
        }
        if (primaryActionLabel != null && onPrimaryAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onPrimaryAction,
                shape = RoundedCornerShape(AppRadius.Pill),
                modifier = Modifier.heightIn(min = 44.dp),
            ) {
                Text(primaryActionLabel, fontSize = AppType.Body, fontWeight = FontWeight.SemiBold)
            }
        }
        if (actions != null) {
            Spacer(Modifier.height(16.dp))
            actions()
        }
    }
}

/**
 * 加载指示统一：页面级 36dp 主色描边 3dp，行内/按钮内 18dp 描边 2dp。
 * 位置由调用方居中（页面级一律居中，不再各放各的）。
 */
@Composable
fun AppLoading(modifier: Modifier = Modifier, inline: Boolean = false, color: Color? = null) {
    CircularProgressIndicator(
        modifier = modifier.size(if (inline) 18.dp else 36.dp),
        strokeWidth = if (inline) 2.dp else 3.dp,
        color = color ?: MaterialTheme.colorScheme.primary,
    )
}
