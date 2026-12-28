@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.tvbox.osc.mobile.ui.home

import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import coil3.compose.SubcomposeAsyncImage
import com.github.tvbox.osc.mobile.ui.image.rememberPicModel
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.tvbox.osc.mobile.data.HomeTopAction
import com.github.tvbox.osc.mobile.data.HomeTopBarPrefs
import com.github.tvbox.osc.mobile.ui.theme.AppIcon
import com.github.tvbox.osc.mobile.ui.theme.AppRadius
import com.github.tvbox.osc.mobile.ui.theme.AppType
import com.github.tvbox.osc.mobile.ui.wallpaper.wallpaperSurface

/** 顶栏高度，不含状态栏 */
val TopBarHeight = 56.dp

/** 顶栏：接口入口 + 站源名 + 右上角按钮（搜索/历史/收藏/自定义站源，顺序显隐可在主题与外观里配）。 */
@Composable
fun HomeTopBar(
    sourceName: String,
    logoUrl: String,
    onLogoClick: () -> Unit,
    onLogoLongClick: () -> Unit,
    onTitleClick: () -> Unit,
    onSearch: () -> Unit,
    onHistory: () -> Unit = {},
    onFavorite: () -> Unit = {},
    onCustomSource: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(wallpaperSurface(scheme.background))
            .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .height(TopBarHeight)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val hasLogo = logoUrl.isNotBlank()
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(AppRadius.Sm))
                .then(if (hasLogo) Modifier else Modifier.background(scheme.primaryContainer))
                .combinedClickable(
                    onClick = onLogoClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLogoLongClick()
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (hasLogo) {
                SubcomposeAsyncImage(
                    // 32dp 的容器很小，动图 logo 按 120px 解码，避免被降采样成静态单帧
                    model = rememberPicModel(logoUrl, sizePx = 120),
                    contentDescription = "接口配置",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                    loading = { },
                    error = {
                        Icon(
                            Icons.Rounded.LiveTv,
                            contentDescription = "接口配置",
                            tint = scheme.primary,
                            modifier = Modifier.size(AppIcon.Sm),
                        )
                    },
                )
            } else {
                Icon(
                    Icons.Rounded.LiveTv,
                    contentDescription = "接口配置",
                    tint = scheme.primary,
                    modifier = Modifier.size(AppIcon.Sm),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .weight(1f)
                .clickable(onClick = onTitleClick),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = sourceName.ifBlank { "T4" },
                style = MaterialTheme.typography.titleMedium,
                fontSize = AppType.Title,
                // 与一级页标题同一字重；站源名是功能标题，字号保持 16 不挤图标
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(velocity = 30.dp),
            )
        }
        // 右上角按钮按配置顺序/显隐渲染，统一 40x40 点击区（图标 24 居中）
        val topOrder by HomeTopBarPrefs.order.collectAsStateWithLifecycle()
        val topHidden by HomeTopBarPrefs.hidden.collectAsStateWithLifecycle()
        HomeTopBarPrefs.visible(topOrder, topHidden).forEach { action ->
            val (icon, description, onClick) = when (action) {
                HomeTopAction.SEARCH -> Triple(Icons.Rounded.Search, "搜索", onSearch)
                HomeTopAction.HISTORY -> Triple(Icons.Rounded.History, "播放历史", onHistory)
                HomeTopAction.FAVORITE -> Triple(Icons.Rounded.FavoriteBorder, "我的收藏", onFavorite)
                HomeTopAction.CUSTOM_SOURCE -> Triple(Icons.Rounded.Extension, "自定义站源", onCustomSource)
            }
            Box(
                Modifier.size(40.dp).clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = description,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(AppIcon.Md),
                )
            }
        }
    }
}

/** 分类栏右侧的图标按钮，保持 24x32 的点击区 */
@Composable
fun BarIcon(
    icon: ImageVector,
    contentDescription: String?,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    size: Dp = 20.dp,
) {
    Box(
        Modifier
            .size(width = 24.dp, height = 32.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(size))
    }
}
