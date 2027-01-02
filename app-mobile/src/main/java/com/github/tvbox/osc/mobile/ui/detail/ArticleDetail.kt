package com.github.tvbox.osc.mobile.ui.detail

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.anim.ClearDialogDim

import com.github.tvbox.osc.mobile.ui.adaptive.horizontalSafePadding
import com.github.tvbox.osc.mobile.ui.adaptive.stableStatusBarsPadding
import com.github.tvbox.osc.mobile.ui.adaptive.readableWidth
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Subject
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import com.github.tvbox.osc.mobile.data.DetailArticle
import com.github.tvbox.osc.mobile.data.DetailArticleBlock
import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel

/** 图文视频块定位键：源 + 播放地址 */
fun articleVideoKey(block: DetailArticleBlock): String = "${block.source}|${block.mediaUrl}"

/** 块是否真能画出来：空图/空视频/空文本不占位，未知类型带文字时按正文兜底 */
private fun DetailArticleBlock.isRenderable(): Boolean = when (type) {
    "image" -> url.isNotBlank()
    "video" -> mediaUrl.isNotBlank()
    "heading", "title", "text" -> text.isNotBlank()
    else -> text.isNotBlank() || title.isNotBlank()
}

/**
 * 图文详情页：源返回 vod_content_json 时整页换成
 * 标题 + 内容块（正文/小标题/配图/视频），不铺播放器、不显示页签。
 */
@Composable
fun ArticleDetailPage(
    article: DetailArticle,
    title: String,
    onBack: () -> Unit,
    onOpenImage: (String, String) -> Unit,
    onPlayVideo: (DetailArticleBlock) -> Unit,
    onOpenLink: (VodLinkSpan) -> Unit = {},
    activeVideoKey: String? = null,
    onVideoBounds: (String, androidx.compose.ui.geometry.Rect) -> Unit = { _, _ -> },
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .stableStatusBarsPadding()
                .height(56.dp)
                .padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(AppIcon.Md),
                )
            }
            Text(
                // 详情名为空时用图文自带标题，顶栏不留空白
                text = title.ifBlank { article.title },
                modifier = Modifier.weight(1f),
                fontSize = AppType.Headline,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 横屏/平板：让开挖孔，正文限宽居中，长文行宽保持可读
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .horizontalSafePadding()
                .readableWidth()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
        ) {
            // 正文标题与顶栏标题相同就不重复摆一遍
            if (article.title.isNotBlank() && article.title != title) {
                Text(
                    text = article.title,
                    fontSize = AppType.Display,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.height(16.dp))
            }
            val renderable = article.blocks.filter { it.isRenderable() }
            if (renderable.isEmpty()) {
                // 块全是空内容/不支持的类型时给空状态，不留一整页空白
                com.github.tvbox.osc.mobile.ui.EmptyState(
                    icon = Icons.Rounded.Subject,
                    title = "暂无图文内容",
                    message = "源返回的图文内容为空，或暂不支持显示",
                    compact = true,
                )
            }
            renderable.forEach { block ->
                ArticleBlockView(
                    block = block,
                    active = block.type == "video" && activeVideoKey == articleVideoKey(block),
                    onOpenImage = onOpenImage,
                    onPlayVideo = onPlayVideo,
                    onOpenLink = onOpenLink,
                    onVideoBounds = onVideoBounds,
                )
            }
        }
    }
}

@Composable
private fun ArticleBlockView(
    block: DetailArticleBlock,
    active: Boolean,
    onOpenImage: (String, String) -> Unit,
    onPlayVideo: (DetailArticleBlock) -> Unit,
    onOpenLink: (VodLinkSpan) -> Unit,
    onVideoBounds: (String, androidx.compose.ui.geometry.Rect) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    when (block.type) {
        "image" -> {
            if (block.url.isBlank()) return
            val model = rememberPicModel(block.url)
            val painter = rememberAsyncImagePainter(model)
            val intrinsic = painter.intrinsicSize
            val ratio = if (intrinsic.width > 0f && intrinsic.height > 0f) {
                (intrinsic.width / intrinsic.height).coerceIn(0.4f, 3f)
            } else {
                16f / 9f
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(AppRadius.Sm))
                    .background(com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush(scheme.surfaceContainerHighest.copy(alpha = 0.5f)))
                    .clickable { onOpenImage(block.url, block.alt) },
            ) {
                AsyncImage(
                    model = model,
                    contentDescription = block.alt.ifEmpty { "正文图片" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        "video" -> {
            // 无播放地址不摆点了没反应的黑块
            if (block.mediaUrl.isBlank()) return
            val label = block.title.ifBlank { "正文视频" }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(AppRadius.Sm))
                    .background(Color.Black)
                    .then(if (active) Modifier else Modifier.clickable { onPlayVideo(block) })
                    .onGloballyPositioned { coords -> onVideoBounds(articleVideoKey(block), coords.boundsInWindow()) },
            ) {
                // 选中那块由浮层播放器盖住，其余块只留黑底 + 标题
                val poster = block.poster.ifBlank { block.url }
                if (poster.isNotBlank() && poster != block.url) {
                    AsyncImage(
                        model = rememberPicModel(poster),
                        contentDescription = label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
                }
                if (!active) Box(
                    Modifier
                        .align(Alignment.Center)
                        .size(52.dp)
                        .clip(RoundedCornerShape(AppRadius.Lg))
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(AppIcon.Lg),
                    )
                }
                Text(
                    text = label,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                    fontSize = AppType.BodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        "heading", "title" -> {
            if (block.text.isBlank()) return
            Text(
                text = block.text,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                // 层级越深字越小（原 level>=4 又回到 16sp，比三级标题还大）
                fontSize = when {
                    (block.level ?: 2) <= 1 -> AppType.Headline
                    block.level == 2 -> 16.sp
                    else -> 15.sp
                },
                lineHeight = if ((block.level ?: 2) <= 1) 24.sp else 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
        }

        "text" -> {
            if (block.text.isBlank()) return
            VodLinkText(
                text = block.text,
                modifier = Modifier.padding(bottom = 12.dp),
                fontSize = AppType.Body,
                lineHeight = 24.sp,
                color = scheme.onSurface,
                onOpenLink = onOpenLink,
            )
        }

        // 未知类型（段落/引用等源自有叫法）带文字就按正文显示，不整块吞掉
        else -> {
            val body = block.text.ifBlank { block.title }
            if (body.isBlank()) return
            VodLinkText(
                text = body,
                modifier = Modifier.padding(bottom = 12.dp),
                fontSize = AppType.Body,
                lineHeight = 24.sp,
                color = scheme.onSurface,
                onOpenLink = onOpenLink,
            )
        }
    }
}

/** 正文配图整屏查看 */
@Composable
fun ArticleImageViewer(url: String, alt: String, onDismiss: () -> Unit) {
    // 进出统一淡入淡出（同海报查看）：关闭先播淡出再真正卸载
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        if (!closing) visible = true
    }
    LaunchedEffect(closing) {
        if (closing) {
            visible = false
            kotlinx.coroutines.delay(AppMotion.Duration.toLong())
            onDismiss()
        }
    }
    Dialog(
        onDismissRequest = { closing = true },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
            ClearDialogDim()
        AnimatedVisibility(
            visible = visible,
            enter = if (AppMotion.dialogOff) androidx.compose.animation.EnterTransition.None else AppMotion.scrimEnter(),
            exit = if (AppMotion.dialogOff) androidx.compose.animation.ExitTransition.None else AppMotion.scrimExit(),
        ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable { closing = true },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = rememberPicModel(url),
                contentDescription = alt.ifEmpty { "正文图片" },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        }
    }
}
