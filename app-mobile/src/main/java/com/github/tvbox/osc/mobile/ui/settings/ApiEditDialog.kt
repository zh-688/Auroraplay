package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon

import com.github.tvbox.osc.mobile.ui.AppToast

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.tvbox.osc.mobile.NoPy
import com.github.tvbox.osc.mobile.PyOnly
import com.github.tvbox.osc.mobile.data.ApiLine
import com.github.tvbox.osc.mobile.ui.adaptive.adaptivePage
import kotlinx.coroutines.launch

/**
 * 新增 / 编辑接口独立页面（不再弹窗）：顶栏返回 + 表单滚动 + 底部取消/保存，
 * 背景透根层壁纸，文字走壁纸文字色，与自定义站源独立页同一套版式。
 */
@Composable
fun ApiEditPage(
    original: ApiLine?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    // 换一条接口进来时表单按新条目重置；页面关闭即卸载，不带上次输入
    var name by remember(original?.raw) { mutableStateOf(original?.name.orEmpty()) }
    var url by remember(original?.raw) { mutableStateOf(original?.url.orEmpty()) }
    var nameError by remember(original?.raw) { mutableStateOf<String?>(null) }
    var urlError by remember(original?.raw) { mutableStateOf<String?>(null) }
    val localConfig = com.github.tvbox.osc.mobile.ui.local.rememberLocalConfigActions("选择点播配置文件") { api, fileName ->
        url = api
        urlError = null
        if (name.isBlank()) name = fileName
    }

    fun submit() {
        nameError = if (name.isBlank()) "给这条线路起个名字，方便在列表里认出来" else null
        urlError = if (url.isBlank()) (if (PyOnly) "填写接口链接" else "填写接口链接，或者选择一个本地配置文件") else null
        if (nameError == null && urlError == null) {
            onConfirm(name.trim(), url.trim())
            localConfig.onSaved(url.trim())
        }
    }

    BackHandler { onDismiss() }

    Column(Modifier.fillMaxSize().adaptivePage()) {
        SettingsTopBar(
            title = if (original == null) "新增接口" else "编辑接口",
            onBack = onDismiss,
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                if (PyOnly) "支持 TVBox 配置链接（py 站源）" else "支持 TVBox 配置链接和本地配置包",
                fontSize = AppType.BodySmall,
                color = scheme.onSurfaceVariant,
            )
            SettingsFormField(
                label = "线路名称",
                value = name,
                onValueChange = { name = it; nameError = null },
                placeholder = "例如：家里用的",
                error = nameError,
                required = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Column {
                SettingsFormField(
                    label = "接口链接",
                    value = url,
                    onValueChange = { url = it; urlError = null },
                    placeholder = if (PyOnly) "https://…" else "https://… 或本地路径",
                    error = urlError,
                    required = true,
                    singleLine = false,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    trailing = if (url.isEmpty()) null else ({
                        IconButton(onClick = { url = "" }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Cancel, "清空", tint = scheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(AppIcon.Sm))
                        }
                    }),
                )
                if (!PyOnly) LocalConfigReadMode(
                    mode = localConfig.mode,
                    onModeChange = localConfig.onModeChange,
                    enabled = !localConfig.busy,
                    modifier = Modifier.padding(top = 12.dp),
                )
                ConfigSourceActions(
                    showLocal = !PyOnly,
                    modifier = Modifier.padding(top = 8.dp),
                    localEnabled = !localConfig.busy,
                    onPaste = {
                        scope.launch {
                            val text = clipboard.plainText()
                            if (text.isNullOrBlank()) {
                                AppToast.show(context, "剪贴板为空")
                            } else {
                                url = text.trim()
                                urlError = null
                            }
                        }
                    },
                    onLocal = localConfig.choose,
                )
            }
            if (PyOnly) SettingsFormHint(
                "极光只保留 py 站源：接口里 jar/js 站点不会显示，本地配置包请用拾光添加。",
                tags = listOf("JSON", "py"),
            ) else SettingsFormHint(
                "“本地配置”按上方方式读取所选文件。导入副本时如需 jar、${if (NoPy) "js" else "py"} 等配套资源，会提示选择完整文件夹。" +
                    "两种读取方式都支持长按首页左上角强制刷新。",
                tags = listOf("JSON", "clan://", "本地"),
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                enabled = !localConfig.busy,
                shape = RoundedCornerShape(AppRadius.Md),
                border = BorderStroke(1.dp, scheme.outlineVariant),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = scheme.onSurface),
                modifier = Modifier.weight(1f).height(50.dp),
            ) { Text("取消", fontSize = AppType.Title, fontWeight = FontWeight.Medium) }
            Button(
                onClick = ::submit,
                enabled = !localConfig.busy,
                shape = RoundedCornerShape(AppRadius.Md),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier.weight(1.4f).height(50.dp),
            ) {
                Text(
                    if (original == null) "添加" else "保存",
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
