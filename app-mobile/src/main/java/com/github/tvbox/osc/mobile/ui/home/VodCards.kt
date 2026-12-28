package com.github.tvbox.osc.mobile.ui.home

import com.github.tvbox.osc.mobile.ui.anim.pressCombinedClickable

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.github.tvbox.osc.mobile.ui.theme.themedShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperGlassBrush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.github.tvbox.osc.mobile.data.VodItem
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel

/** 海报比例，与 T4Style 的默认 ratio 一致 */
const val POSTER_RATIO = 0.75f

/** 列表卡片里海报的固定宽高 */
private val LIST_IMAGE_WIDTH = 88.dp
private val LIST_IMAGE_HEIGHT = 110.dp

/**
 * 图片：静态占位图标垫底，封面好了直接盖上（自带 180ms 淡入）。
 * 不用 SubcomposeAsyncImage + 每卡转圈：快速滚动时每张新卡都要多一层子组合，
 * 转圈还是每卡一个无限动画；静态占位零动画、零子组合，滚动只剩解码本身。
 * 加载失败/为空同样停在占位图标上，不再单独区分破图图标。
 */
@Composable
fun VodImage(
    item: VodItem,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val scheme = MaterialTheme.colorScheme
    val placeholder: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Rounded.Movie,
                contentDescription = null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(AppIcon.Lg),
            )
        }
    }

    if (item.pic.isBlank()) {
        Box(modifier, contentAlignment = Alignment.Center) { placeholder() }
        return
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        placeholder()
        AsyncImage(
            model = rememberPicModel(item.pic),
            contentDescription = item.name,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 海报网格卡片：年份角标 + 底部备注渐变；ratio/oval 由源声明的 style 决定 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    item: VodItem,
    modifier: Modifier = Modifier,
    ratio: Float = POSTER_RATIO,
    oval: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = if (oval) CircleShape else themedShape(AppRadius.Sm)
    Column(
        modifier.pressCombinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(ratio)
                .clip(shape)
                .background(scheme.surfaceVariant),
        ) {
            VodImage(item, Modifier.fillMaxSize())
            if (item.yearText.isNotBlank() || item.year > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(AppRadius.Sm))
                        .background(Color(0x8A000000))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(item.yearText.ifBlank { "${item.year}" }, color = Color.White, fontSize = AppType.Caption)
                }
            }
            if (item.note.isNotBlank()) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000))),
                        )
                        .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp),
                ) {
                    Text(
                        text = item.note,
                        color = Color.White,
                        fontSize = AppType.Caption,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = item.name,
            fontSize = AppType.BodySmall,
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 横向剧照卡片：16:9 大图 + 一行标题 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BannerCard(
    item: VodItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.pressCombinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(themedShape(AppRadius.Md))
                .background(wallpaperGlassBrush(scheme.surfaceContainerHighest.copy(alpha = 0.35f))),
        ) {
            VodImage(item, Modifier.fillMaxSize())
            if (item.yearText.isNotBlank() || item.year > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(AppRadius.Sm))
                        .background(Color(0xA6000000))
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text(item.yearText.ifBlank { "${item.year}" }, color = Color.White, fontSize = AppType.Caption, fontWeight = FontWeight.SemiBold)
                }
            }
            if (item.note.isNotBlank()) {
                Text(
                    text = item.note,
                    color = Color.White,
                    fontSize = AppType.Caption,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        shadow = Shadow(Color(0xB3000000), blurRadius = 6f, offset = Offset(0f, 1f)),
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 4.dp, bottom = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = item.name,
            fontSize = AppType.Body,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 1.dp),
        )
    }
}

/** 图文列表卡片 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListCard(
    item: VodItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(themedShape(AppRadius.Md))
            .background(scheme.surfaceContainer)
            .pressCombinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp),
    ) {
        Row {
            Box(
                Modifier
                    .size(LIST_IMAGE_WIDTH, LIST_IMAGE_HEIGHT)
                    .clip(themedShape(AppRadius.Sm))
                    .background(scheme.surfaceVariant),
            ) {
                VodImage(item, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.yearText.isNotBlank() || item.year > 0) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = item.yearText.ifBlank { "${item.year}" },
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                if (item.note.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(AppRadius.Sm))
                            .background(scheme.primaryContainer.copy(alpha = 0.5f))
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = item.note,
                            fontSize = AppType.BodySmall,
                            fontWeight = FontWeight.Medium,
                            color = scheme.primary,
                        )
                    }
                }
            }
        }
    }
}

/** 紧凑列表卡片：小图 + 标题 + 元信息 + 右侧备注 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CompactCard(
    item: VodItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(themedShape(AppRadius.Md))
            .background(scheme.surfaceContainerHigh)
            .border(AppStroke, scheme.outlineVariant.copy(alpha = 0.45f), themedShape(AppRadius.Md))
            .pressCombinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(themedShape(AppRadius.Sm))
                    .background(scheme.surfaceVariant),
            ) {
                VodImage(item, Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = metaLine(item)
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = meta,
                        fontSize = AppType.Caption,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.note.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(AppRadius.Pill))
                        .background(scheme.primaryContainer.copy(alpha = 0.7f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = item.note,
                        fontSize = AppType.Caption,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 无图文字卡片 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TextListCard(
    item: VodItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(themedShape(AppRadius.Md))
            .background(wallpaperGlassBrush(scheme.surfaceContainer.copy(alpha = 0.72f)))
            .border(AppStroke, scheme.outlineVariant.copy(alpha = 0.35f), themedShape(AppRadius.Md))
            .pressCombinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.7f)),
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    fontSize = AppType.Body,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = metaLine(item, separator = "  ·  ")
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = meta,
                        fontSize = AppType.Caption,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (item.note.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = item.note,
                    fontSize = AppType.Caption,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(76.dp),
                )
            }
        }
    }
}

/** 宽幅卡片：16:9 大图 + 标题 + 播放入口 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LargeCard(
    item: VodItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .clip(themedShape(AppRadius.Md))
            .background(scheme.surfaceContainer)
            .pressCombinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(scheme.surfaceVariant),
        ) {
            VodImage(item, Modifier.fillMaxSize())
            if (item.note.isNotBlank()) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .clip(RoundedCornerShape(AppRadius.Sm))
                        .background(Color(0xB3000000))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = item.note,
                        color = Color.White,
                        fontSize = AppType.BodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.yearText.isNotBlank() || item.year > 0) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.yearText.ifBlank { "${item.year}" },
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.PlayCircle,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(AppIcon.Lg),
            )
        }
    }
}

/** 卡片副标题：年份 + 类型 */
private fun metaLine(item: VodItem, separator: String = "  "): String {
    val parts = ArrayList<String>(2)
    if (item.yearText.isNotBlank()) parts.add(item.yearText) else if (item.year > 0) parts.add("${item.year}")
    if (item.type.isNotBlank()) parts.add(item.type)
    return parts.joinToString(separator)
}
