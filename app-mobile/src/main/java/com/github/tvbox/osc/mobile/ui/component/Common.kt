package com.github.tvbox.osc.mobile.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** 状态提示：统一走 EmptyState（圆底图标 + 标题 + 说明 + 操作） */
@Composable
fun StateHint(
    title: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    action: @Composable (() -> Unit)? = null,
) {
    com.github.tvbox.osc.mobile.ui.EmptyState(
        icon = Icons.Rounded.Info,
        title = title,
        modifier = modifier,
        message = detail,
        actions = action,
    )
}
