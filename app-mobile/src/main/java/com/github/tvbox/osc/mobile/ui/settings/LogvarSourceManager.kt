package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.rememberOpenEpoch
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay

/** 同一份管理界面用于设置页和搜索面板，保存后立即生效。 */
@Composable
internal fun LogvarSourceManager(onChanged: () -> Unit = {}) {
    var sources by remember { mutableStateOf(LogvarSources.load()) }
    var editing by remember { mutableStateOf<LogvarSource?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<LogvarSource?>(null) }

    fun save(updated: List<LogvarSource>) {
        LogvarSources.save(updated)
        sources = updated
        onChanged()
    }

    SettingsGroup(
        title = "LogVar 弹幕地址",
        footer = "填写 LogVar 服务的根地址，可添加多个，不限数量。保存后在弹幕搜索的「自定义」中勾选接口；自动匹配使用列表中的第一个地址。",
        action = "添加地址",
        onAction = { editing = null; editorOpen = true },
    ) {
        if (sources.isEmpty()) {
            SettingsBlock(divider = false) { Text("尚未添加 LogVar 地址，弹幕搜索的「自定义」里没有可选的源。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        sources.forEachIndexed { index, source ->
            SettingsRow(
                title = source.name,
                subtitle = source.url,
                divider = index != sources.lastIndex,
                onClick = { editing = source; editorOpen = true },
                trailing = {
                    IconButton(onClick = { deleting = source }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "删除 ${source.name}")
                    }
                },
            )
        }
    }

    val original = editing
    val epoch = rememberOpenEpoch(editorOpen)
    var name by remember(epoch) { mutableStateOf(original?.name.orEmpty()) }
    var url by remember(epoch) { mutableStateOf(original?.url.orEmpty()) }
    var error by remember(epoch) { mutableStateOf<String?>(null) }
    DialogGlassOverlay {
    AppAlertDialog(
        visible = editorOpen,
        onDismissRequest = { editorOpen = false },
        title = { Text(if (original == null) "添加 LogVar 地址" else "编辑 LogVar 地址") },
        text = {
            Column { // 外层 AppAlertDialog 正文已滚动，内层再滚会无限高闪退
                SettingsTextField(name, { name = it }, placeholder = "名称（选填）")
                Spacer(Modifier.height(12.dp))
                SettingsTextField(
                    url, { url = it; error = null }, placeholder = "https://example.com",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Text("填写服务根地址，保留密钥等路径，不要填写搜索或弹幕请求的完整链接。", modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, modifier = Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton = { TextButton(onClick = { editorOpen = false }) { Text("取消") } },
        confirmButton = {
            TextButton(onClick = {
                val normalized = LogvarSources.normalizeUrl(url)
                when {
                    normalized == null -> error = "请填写有效的 http:// 或 https:// 服务根地址"
                    sources.any { it.id != original?.id && it.url == normalized } -> error = "该地址已存在"
                    else -> {
                        val label = name.trim().ifBlank { "LogVar 接口" }
                        val entry = original?.copy(name = label, url = normalized) ?: LogvarSources.create(label, normalized)
                        save(if (original == null) sources + entry else sources.map { if (it.id == entry.id) entry else it })
                        editorOpen = false
                    }
                }
            }) { Text("保存") }
        },
    )
    }
    deleting?.let { source ->
        DialogGlassOverlay {
            AppAlertDialog(
                visible = true,
                onDismissRequest = { deleting = null },
                title = { Text("删除 LogVar 地址") },
                text = { Text("确定删除「${source.name}」吗？删除后弹幕搜索的「自定义」里不再有这个源。") },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
                confirmButton = {
                    TextButton(onClick = {
                        deleting = null
                        save(sources.filterNot { it.id == source.id })
                    }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                },
            )
        }
    }
}

@Composable
internal fun LogvarSourceManageDialog(visible: Boolean, onChanged: () -> Unit, onDismiss: () -> Unit) {
    val epoch = rememberOpenEpoch(visible)
    DialogGlassOverlay {
    AppAlertDialog(
        visible = visible,
        onDismissRequest = onDismiss,
        title = { Text("LogVar 弹幕接口管理") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                androidx.compose.runtime.key(epoch) { LogvarSourceManager(onChanged) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } },
    )
    }
}
