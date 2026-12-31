package com.github.tvbox.osc.mobile.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppType
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import com.github.tvbox.osc.mobile.ui.wallpaper.LocalWallpaperBaseScheme

/** 年份角标黑底透明度 / 备注渐变底端透明度：三套海报卡统一这一处 */
private const val PosterBadgeAlpha = 0.54f
private const val PosterGradientAlpha = 0.87f

/**
 * 海报卡的共享几何：首页海报卡、资料库海报墙、搜索网格卡三套共用
 * 画框（比例 + 圆角随圆角风格 + 占位实底）、年份角标、底部备注渐变、
 * 标题/元信息字号，不再各写一份漂移。各卡自己的东西（资料库编辑缩放
 * 与选中圈、搜索文件夹标识、首页椭圆样式）仍留在各卡里，经参数进来。
 *
 * 占位底取原主题实色：壁纸激活时 colorScheme 的 surface 系全透明，
 * 海报解码完之前透出模糊壁纸看着像糊卡；实底与无壁纸时一致。
 */
@Composable
fun PosterFrame(
    ratio: Float,
    modifier: Modifier = Modifier,
    shape: Shape = themedShape(AppRadius.Sm),
    scale: Float = 1f,
    borderWidth: Dp = 0.dp,
    borderColor: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(ratio)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(LocalWallpaperBaseScheme.current?.surfaceVariant ?: scheme.surfaceVariant)
            .border(borderWidth, borderColor, shape),
        content = content,
    )
}

/** 年份角标：走 [AppBadge]，外形随「徽标样式」设置（胶囊/圆角矩形/纯文字） */
@Composable
fun PosterYearBadge(text: String, modifier: Modifier = Modifier) {
    AppBadge(
        text = text,
        modifier = modifier,
        background = Color.Black.copy(alpha = PosterBadgeAlpha),
        foreground = Color.White,
    )
}

/** 底部备注：透明→黑渐变 + 右对齐 Caption，与画框同宽贴底 */
@Composable
fun BoxScope.PosterNoteOverlay(note: String) {
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = PosterGradientAlpha)),
                ),
            )
            .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Text(
            text = note,
            color = Color.White,
            fontSize = AppType.Caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 海报标题：画框下 4dp + BodySmall Medium 单行截断 */
@Composable
fun PosterTitle(title: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = title,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 海报元信息行：标题下 2dp + BodySmall；[accent] 为进度/时间这类强调行 */
@Composable
fun PosterMetaText(text: String, accent: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Spacer(Modifier.height(2.dp))
    Text(
        text = text,
        fontSize = AppType.BodySmall,
        fontWeight = if (accent) FontWeight.Medium else FontWeight.Normal,
        color = if (accent) scheme.primary else scheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}
