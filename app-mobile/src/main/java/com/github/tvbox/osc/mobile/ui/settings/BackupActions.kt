package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.AppName
import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppAlpha
import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.tvbox.osc.mobile.ui.anim.pressClickable
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained
import com.github.tvbox.osc.mobile.data.LocalScriptSourceStore
import com.github.tvbox.osc.mobile.data.backup.BackupCategory
import com.github.tvbox.osc.mobile.data.backup.BackupSummary
import com.github.tvbox.osc.mobile.data.backup.LocalBackupManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BackupActions(val backup: () -> Unit, val restore: () -> Unit)

sealed interface BackupUiState {
    data object Idle : BackupUiState
    data class Busy(val message: String) : BackupUiState
    data class Preview(val uri: Uri, val name: String, val summary: BackupSummary) : BackupUiState
    data class Saved(val name: String, val summary: BackupSummary) : BackupUiState
    data object Restored : BackupUiState
    data class Failed(val title: String, val message: String) : BackupUiState
}

class BackupViewModel(application: Application) : AndroidViewModel(application) {
    private val mutableState = MutableStateFlow<BackupUiState>(BackupUiState.Idle)
    val state = mutableState.asStateFlow()

    fun dismiss() {
        if (state.value !is BackupUiState.Busy && state.value != BackupUiState.Restored) {
            mutableState.value = BackupUiState.Idle
        }
    }

    fun pickerUnavailable() {
        mutableState.value = BackupUiState.Failed("无法选择文件", "未找到系统文件选择器")
    }

    fun storageSettingsUnavailable() {
        mutableState.value = BackupUiState.Failed(
            "无法打开权限设置",
            "请到系统设置 → 应用 → ${AppName} → 权限，开启「所有文件访问」后重新恢复",
        )
    }

    fun backup(uri: Uri, categories: Set<BackupCategory>) = execute("正在备份…", "备份失败") { context ->
        val summary = LocalBackupManager.export(context, uri, categories)
        BackupUiState.Saved(documentName(context, uri), summary)
    }

    fun inspect(uri: Uri) = execute("正在检查备份…", "备份文件不可用") { context ->
        val summary = LocalBackupManager.inspect(context, uri)
        BackupUiState.Preview(uri, documentName(context, uri), summary)
    }

    fun restore(categories: Set<BackupCategory>) {
        val preview = state.value as? BackupUiState.Preview ?: return
        execute("正在恢复，请稍候…", "恢复失败") { context ->
            LocalBackupManager.restore(context, preview.uri, categories)
            BackupUiState.Restored
        }
    }

    private fun execute(busy: String, failure: String, action: (Context) -> BackupUiState) {
        if (state.value is BackupUiState.Busy || state.value == BackupUiState.Restored) return
        mutableState.value = BackupUiState.Busy(busy)
        viewModelScope.launch {
            mutableState.value = try {
                withContext(Dispatchers.IO) { action(getApplication<Application>()) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("LocalBackup", failure, error)
                BackupUiState.Failed(failure, error.message?.takeIf { it.isNotBlank() } ?: "文件读写失败，请重试")
            }
            // 恢复结束立即退出旧进程，避免旧任务继续写回内存中的设置。
            if (state.value == BackupUiState.Restored) restartAfterRestore(getApplication())
        }
    }

    private fun documentName(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "${AppName}备份"
}

@Composable
fun rememberBackupActions(): BackupActions {
    val context = LocalContext.current
    val model: BackupViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, model, context) {
        val observer = LifecycleEventObserver { _, event ->
            // 后台启动被系统拦截时，回到前台后再次完成重启。
            if (event == Lifecycle.Event.ON_RESUME && model.state.value == BackupUiState.Restored) {
                restartAfterRestore(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    // 备份分类勾选：每次打开默认全选；选完保存位置后按这份勾选导出。
    var showBackupCategories by remember { mutableStateOf(false) }
    var backupSelection by remember { mutableStateOf(BackupCategory.ALL) }
    val pendingBackupSelection = remember { mutableStateOf(BackupCategory.ALL) }
    // 恢复分类勾选：只显示备份里实际有的分类，默认全选，换一份备份重新全选。
    var restoreSelection by remember { mutableStateOf(BackupCategory.ALL) }
    LaunchedEffect(state) {
        (state as? BackupUiState.Preview)?.let { restoreSelection = it.summary.categories.toSet() }
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.shiguang.backup")) { uri ->
        uri?.let { model.backup(it, pendingBackupSelection.value) }
    }
    // 导入不按后缀过滤、只验内容格式：新 .shiguangbackup 与旧 .korebackup 都能恢复。
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::inspect)
    }
    // 备份含本地 py/js 站源时恢复要写、导出要读共享存储目录；权限不在时先去
    // 系统设置授权，回来已授权就自动继续刚才那一步，不让用户重新选文件/重选位置。
    // 没授权就回来时弹窗原样保留，可以再点一次「去授权」或取消。
    val pendingAfterGrant = remember { mutableStateOf<(() -> Unit)?>(null) }
    val showExportPermission = remember { mutableStateOf(false) }
    val storageSettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Environment.isExternalStorageManager()) {
            val pending = pendingAfterGrant.value.also { pendingAfterGrant.value = null }
            showExportPermission.value = false
            pending?.invoke()
        }
    }
    fun launchStorageSettings() {
        runCatching {
            storageSettings.launch(
                Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                ),
            )
        }.recoverCatching {
            storageSettings.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }.onFailure {
            pendingAfterGrant.value = null
            showExportPermission.value = false
            model.storageSettingsUnavailable()
        }
    }
    fun launchExportPicker() {
        try {
            val time = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            exportPicker.launch("${AppName}_$time.shiguangbackup")
        } catch (_: ActivityNotFoundException) {
            model.pickerUnavailable()
        }
    }

    // 状态机共用一个弹窗：Busy→结果只换内容不重播进出，回到 Idle 播退出，内容保留关闭前那份
    val shownState = rememberRetained(state.takeIf { it != BackupUiState.Idle })
    if (shownState != null) {
        val current = shownState
        val needsStoragePermission = current is BackupUiState.Preview &&
            BackupCategory.SOURCES in restoreSelection &&
            current.summary.needsAllFilesAccess && !Environment.isExternalStorageManager()
        SettingsFormDialog(
            visible = state != BackupUiState.Idle,
            icon = when (current) {
                is BackupUiState.Busy -> Icons.Rounded.Backup
                is BackupUiState.Preview -> Icons.Rounded.Restore
                is BackupUiState.Failed -> Icons.Rounded.ErrorOutline
                else -> Icons.Rounded.CloudDone
            },
            iconColor = when (current) {
                is BackupUiState.Busy -> SettingsTint.Blue
                is BackupUiState.Failed -> SettingsTint.Red
                else -> SettingsTint.Green
            },
            title = when (current) {
                is BackupUiState.Busy -> current.message
                is BackupUiState.Preview -> "恢复这个备份？"
                is BackupUiState.Saved -> "备份已保存"
                is BackupUiState.Failed -> current.title
                else -> "恢复完成"
            },
            subtitle = when (current) {
                is BackupUiState.Busy -> "请不要离开此页面"
                is BackupUiState.Preview -> current.name
                is BackupUiState.Saved -> current.name
                BackupUiState.Restored -> "数据已恢复"
                else -> null
            },
            confirmText = when (current) {
                is BackupUiState.Busy -> "处理中"
                is BackupUiState.Preview -> if (needsStoragePermission) "去授权并恢复" else "恢复并重启"
                is BackupUiState.Saved -> "完成"
                is BackupUiState.Failed -> "知道了"
                else -> "重新启动"
            },
            confirmEnabled = current !is BackupUiState.Busy &&
                (current !is BackupUiState.Preview || restoreSelection.isNotEmpty()),
            loading = current is BackupUiState.Busy,
            dismissText = if (current is BackupUiState.Preview) "取消" else null,
            onConfirm = {
                when (current) {
                    is BackupUiState.Preview -> {
                        if (needsStoragePermission) {
                            val selection = restoreSelection
                            pendingAfterGrant.value = { model.restore(selection) }
                            launchStorageSettings()
                        } else {
                            model.restore(restoreSelection)
                        }
                    }
                    is BackupUiState.Saved, is BackupUiState.Failed -> model.dismiss()
                    BackupUiState.Restored -> restartAfterRestore(context)
                    else -> Unit
                }
            },
            onDismiss = {
                when (current) {
                    is BackupUiState.Preview -> {
                        pendingAfterGrant.value = null
                        model.dismiss()
                    }
                    is BackupUiState.Saved, is BackupUiState.Failed -> model.dismiss()
                    // Busy 处理中、Restored 必须重启：背景点击/返回键不关闭
                    else -> Unit
                }
            },
        ) {
            when (current) {
                is BackupUiState.Busy ->
                    Text("完成后会在这里显示结果。", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = AppType.BodySmall)
                is BackupUiState.Preview -> {
                    BackupSummaryCard(current.summary)
                    BackupCategoryPicker(current.summary.categories, restoreSelection) { category ->
                        restoreSelection = if (category in restoreSelection) {
                            restoreSelection - category
                        } else {
                            restoreSelection + category
                        }
                    }
                    if (restoreSelection.isEmpty()) {
                        SettingsFormHint(
                            "至少勾选一类才能恢复。",
                            icon = Icons.Rounded.ErrorOutline,
                            tags = listOf("还没选"),
                        )
                    }
                    SettingsFormHint(
                        "勾选的分类会被备份里的内容整体替换（备份里没有的也会清掉），没勾选的保持不动，且无法撤销。恢复完成后会自动重启应用。",
                        icon = Icons.Rounded.ErrorOutline,
                        tags = listOf("即将覆盖"),
                    )
                    // 历史收藏靠接口地址对上号：只恢复一边时另一边的旧记录不会被删，
                    // 但可能暂时点开播不了，把话说在前面，不静默。
                    val libraryOnly = BackupCategory.LIBRARY in restoreSelection &&
                        BackupCategory.SOURCES !in restoreSelection
                    val sourcesOnly = BackupCategory.SOURCES in restoreSelection &&
                        BackupCategory.LIBRARY !in restoreSelection
                    if (libraryOnly || sourcesOnly) {
                        SettingsFormHint(
                            if (libraryOnly) {
                                "只恢复历史收藏、不恢复接口时，历史里的接口地址可能和当前接口对不上，点开可能播不了；以后把接口恢复回来就会重新对上，记录不会被删。"
                            } else {
                                "只恢复接口、不恢复历史收藏时，现有历史收藏里旧接口的记录可能和新接口对不上，点开可能播不了；记录不会被删。"
                            },
                            icon = Icons.Rounded.ErrorOutline,
                            tags = listOf("注意"),
                        )
                    }
                    if (needsStoragePermission) {
                        SettingsFormHint(
                            "备份含本地 ${com.github.tvbox.osc.mobile.ScriptKindLabel} 站源，需要先开启「所有文件访问」权限才能写回 Shiguang/sources。点「去授权并恢复」开启后会自动继续。",
                            icon = Icons.Rounded.ErrorOutline,
                            tags = listOf("需要授权"),
                        )
                    }
                }
                is BackupUiState.Saved -> Text(
                    "已保存：${current.summary.categories.joinToString("、") { it.label }}。" +
                        "以后可以在“从备份恢复”里选择这份文件重新导入。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = AppType.BodySmall,
                    lineHeight = 19.sp,
                )
                BackupUiState.Restored -> Text(
                    "点击“重新启动”完成本次恢复，应用会立即重启一次。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = AppType.BodySmall,
                    lineHeight = 19.sp,
                )
                is BackupUiState.Failed ->
                    Text(current.message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = AppType.BodySmall, lineHeight = 19.sp)
                BackupUiState.Idle -> Unit
            }
        }
    }

    // 备份前先勾分类（默认全选），确认后再走权限引导/保存位置选择。
    SettingsFormDialog(
        visible = showBackupCategories,
        icon = Icons.Rounded.Backup,
        iconColor = SettingsTint.Blue,
        title = "备份哪些内容？",
        subtitle = "没勾选的不会写入备份文件",
        confirmText = "选择保存位置",
        confirmEnabled = backupSelection.isNotEmpty(),
        onConfirm = {
            showBackupCategories = false
            pendingBackupSelection.value = backupSelection
            // 勾了本地站源且没权限：先引导授权，别等选完保存位置才报错。
            // 没勾站源或没有站源照常导出，不打扰。
            val hasLocalScripts = LocalScriptSourceStore.records().isNotEmpty() ||
                LocalScriptSourceStore.managedDirectory().exists()
            if (BackupCategory.SOURCES in backupSelection && hasLocalScripts &&
                !Environment.isExternalStorageManager()
            ) {
                showExportPermission.value = true
            } else {
                launchExportPicker()
            }
        },
        dismissText = "取消",
        onDismiss = { showBackupCategories = false },
    ) {
        BackupCategoryPicker(BackupCategory.entries, backupSelection) { category ->
            backupSelection = if (category in backupSelection) {
                backupSelection - category
            } else {
                backupSelection + category
            }
        }
        if (backupSelection.isEmpty()) {
            SettingsFormHint(
                "至少勾选一类才能备份。",
                icon = Icons.Rounded.ErrorOutline,
                tags = listOf("还没选"),
            )
        }
    }

    SettingsFormDialog(
        visible = showExportPermission.value,
        icon = Icons.Rounded.Backup,
        iconColor = SettingsTint.Blue,
        title = "需要文件访问权限",
        subtitle = "本地 ${com.github.tvbox.osc.mobile.ScriptKindLabel} 站源在共享存储目录",
        confirmText = "去授权并导出",
        onConfirm = {
            pendingAfterGrant.value = { launchExportPicker() }
            launchStorageSettings()
        },
        dismissText = "取消",
        onDismiss = {
            pendingAfterGrant.value = null
            showExportPermission.value = false
        },
    ) {
            SettingsFormHint(
                "本地 ${com.github.tvbox.osc.mobile.ScriptKindLabel} 站源在 Shiguang/sources，需要先开启「所有文件访问」权限才能把它们一起备份。" +
                    "点「去授权并导出」开启后会自动打开保存位置选择；不授权直接导出会失败或漏掉站源。",
                icon = Icons.Rounded.ErrorOutline,
                tags = listOf("需要授权"),
            )
    }

    return remember(model, exportPicker, importPicker) {
        BackupActions(
            backup = {
                // 先勾备份分类（每次打开默认全选），权限引导在确认勾选之后。
                backupSelection = BackupCategory.ALL
                showBackupCategories = true
            },
            restore = {
                try {
                    importPicker.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    model.pickerUnavailable()
                }
            },
        )
    }
}

/**
 * 备份/恢复分类勾选：每个分类一整行、都围一圈，选中粗亮描边 + 高亮底 + 彩色字 + 对勾，
 * 与设置里的选项胶囊同一套样式（深浅色都走主题色）。名称下面一句大白话说明包含什么。
 */
@Composable
private fun BackupCategoryPicker(
    categories: List<BackupCategory>,
    selected: Set<BackupCategory>,
    onToggle: (BackupCategory) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = settingsAccent()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        categories.forEach { category ->
            val checked = category in selected
            val shape = RoundedCornerShape(AppRadius.Md)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        if (checked) {
                            accent.copy(alpha = com.github.tvbox.osc.mobile.ui.theme.AppSelectedAlpha)
                        } else {
                            settingsIdleFill()
                        },
                    )
                    .border(
                        if (checked) 1.5.dp else com.github.tvbox.osc.mobile.ui.theme.AppStroke,
                        when {
                            checked -> accent
                            settingsOnWallpaper() -> settingsBorder()
                            else -> scheme.outlineVariant.copy(alpha = AppAlpha.BorderStrong)
                        },
                        shape,
                    )
                    .pressClickable(pressedScale = 0.99f) { onToggle(category) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        category.label,
                        fontSize = AppType.Body,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (checked) accent else scheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        category.description,
                        fontSize = AppType.Caption,
                        lineHeight = 16.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    if (checked) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private fun formatBackupTime(time: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(time))

/**
 * 备份内容摘要卡：时间 + 三个关键数字一行，恢复确认弹窗统一用这个展示，
 * 不再是几行平铺的纯文本。
 */
@Composable
internal fun BackupSummaryCard(summary: BackupSummary) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.Md))
            .background(scheme.onSurface.copy(alpha = 0.035f))
            .padding(12.dp),
    ) {
        Text(formatBackupTime(summary.createdAt), fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
        Spacer(Modifier.height(4.dp))
        Text(
            "包含：" + summary.categories.joinToString("、") { it.label },
            fontSize = AppType.Caption,
            lineHeight = 16.sp,
            color = scheme.onSurfaceVariant,
        )
        val hasStats = BackupCategory.LIBRARY in summary.categories ||
            summary.preferences > 0 || summary.files > 0
        if (hasStats) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (BackupCategory.LIBRARY in summary.categories) {
                    BackupSummaryStat("${summary.collections}", "收藏")
                    BackupSummaryStat("${summary.records}", "播放历史")
                }
                if (summary.preferences > 0) BackupSummaryStat("${summary.preferences}", "设置项")
                if (summary.files > 0) BackupSummaryStat("${summary.files}", "配套文件")
            }
        }
    }
}

@Composable
private fun BackupSummaryStat(value: String, label: String) {
    Column {
        Text(value, fontSize = AppType.Headline, fontWeight = FontWeight.SemiBold, color = settingsAccent())
        Text(label, fontSize = AppType.Caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

