package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.AppToast

import com.github.tvbox.osc.mobile.ui.adaptive.adaptivePage
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Api
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.tvbox.osc.mobile.ui.wallpaper.BaseThemeOverlay
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import com.github.tvbox.osc.mobile.data.ApiConfigViewModel
import com.github.tvbox.osc.mobile.data.ApiLine
import com.github.tvbox.osc.mobile.data.ApiStatus
import kotlin.math.roundToInt
import com.github.tvbox.osc.mobile.data.LocalScriptSourceStore
import com.github.tvbox.osc.mobile.ui.component.rememberReorderableLazyListState
import com.github.tvbox.osc.mobile.ui.component.reorderDragHandle
import com.github.tvbox.osc.mobile.ui.local.LocalConfig
import com.github.tvbox.osc.mobile.ui.local.rememberLocalScriptMultiPicker
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField

/** 一次「需要所有文件访问权限」的引导：说明为什么、去授权、回来自动继续原操作。 */
private data class StoragePermissionPrompt(
    val message: String,
    val deniedMessage: String,
    val onGranted: () -> Unit,
    val onCancelled: () -> Unit = {},
)

/** 接口配置页，对应 T4ApiConfigPage */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ApiConfigScreen(
    onBack: () -> Unit,
    onApplied: () -> Unit,
    vm: ApiConfigViewModel = viewModel(),
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val activity = context as Activity
    val clipboard = LocalClipboardManager.current
    val lines by vm.lines.collectAsStateWithLifecycle()
    val activeUrl by vm.activeUrl.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf<ApiLine?>(null) }
    var showEdit by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ApiLine?>(null) }
    var confirmClearCustomSources by remember { mutableStateOf(false) }
    var failMessage by remember { mutableStateOf<String?>(null) }
    var failedUrl by remember { mutableStateOf<String?>(null) }

    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    var cardHeight by remember { mutableIntStateOf(0) }
    var showCustomSourceDialog by remember { mutableStateOf(false) }
    var showCustomSourcesDialog by remember { mutableStateOf(false) }
    var storagePrompt by remember { mutableStateOf<StoragePermissionPrompt?>(null) }

    /** 已授权直接做；未授权先弹窗说明，去授权回来自动继续，取消/没授权则回调收尾。 */
    fun withStoragePermission(
        message: String,
        deniedMessage: String,
        onCancelled: () -> Unit = {},
        action: () -> Unit,
    ) {
        if (LocalConfig.hasStoragePermission()) {
            action()
        } else {
            // 已有弹窗时把新操作排在后面，授权回来一起继续，不丢先到的那次。
            val existing = storagePrompt
            storagePrompt = if (existing == null) {
                StoragePermissionPrompt(message, deniedMessage, action, onCancelled)
            } else {
                existing.copy(
                    onGranted = { existing.onGranted(); action() },
                    onCancelled = { existing.onCancelled(); onCancelled() },
                )
            }
        }
    }

    /** 清除全部自定义站源：确认弹窗点「清除」后才走这里（权限引导 → 删除）。 */
    fun clearCustomSources() {
        withStoragePermission(
            message = "清除自定义站源要删除共享存储 Shiguang/sources 目录里的站源文件，需要先开启「所有文件访问」权限。开启后会自动继续清除。",
            deniedMessage = "未开启所有文件访问权限，未清除自定义站源",
        ) {
            vm.removeCustomSources(activity) { ok ->
                if (ok) onApplied()
                AppToast.show(
                    context,
                    when {
                        ok -> "已清除自定义站源"
                        !LocalConfig.hasStoragePermission() ->
                            "未开启所有文件访问权限，未清除自定义站源"
                        else -> "清除自定义站源失败，请重试"
                    },
                )
            }
        }
    }

    fun syncLocalScripts(
        activateIfAvailable: Boolean = true,
        reloadIfActive: Boolean = true,
        showFeedback: Boolean = true,
        force: Boolean = false,
        onDone: (LocalScriptSourceStore.SyncResult) -> Unit = {},
    ) {
        val wasAggregateActive = vm.activeUrl.value == LocalScriptSourceStore.aggregateApi()
        vm.syncLocalScriptSources(
            activity = activity,
            activateIfAvailable = activateIfAvailable,
            reloadIfActive = reloadIfActive,
            force = force,
        ) { result ->
            if (!result.readable && showFeedback) {
                storagePrompt = StoragePermissionPrompt(
                    message = "开启文件访问权限后，应用可直接扫描 ${LocalScriptSourceStore.managedDirectory().absolutePath} 中新增或删除的 .py/.js 站源。",
                    deniedMessage = "未开启文件访问权限，无法扫描本地脚本目录",
                    onGranted = { syncLocalScripts(onDone = onDone) },
                )
                return@syncLocalScriptSources
            }
            val isAggregateActive = vm.activeUrl.value == LocalScriptSourceStore.aggregateApi()
            val switchedOrReloaded = (reloadIfActive && isAggregateActive) ||
                (result.changed && (isAggregateActive || wasAggregateActive)) ||
                (wasAggregateActive != isAggregateActive)
            if (switchedOrReloaded) {
                onApplied()
            }
            if (showFeedback) {
                AppToast.show(context, formatScriptSyncMessage(result))
            }
            onDone(result)
        }
    }

    val storageSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val prompt = storagePrompt.also { storagePrompt = null }
        if (LocalConfig.hasStoragePermission()) {
            prompt?.onGranted?.invoke()
        } else if (prompt != null) {
            prompt.onCancelled()
            if (prompt.deniedMessage.isNotBlank()) AppToast.show(context, prompt.deniedMessage)
        }
    }
    val pickLocalScripts = rememberLocalScriptMultiPicker { uris ->
        vm.importLocalScripts(activity, uris) { count ->
            if (count > 0) onApplied()
            AppToast.show(
                context,
                when {
                    count > 0 -> "已批量导入 $count 个自定义站源"
                    !LocalConfig.hasStoragePermission() -> "未开启所有文件访问权限，未导入站源"
                    else -> "未找到可导入的 .py/.js 文件"
                },
            )
        }
    }

    LaunchedEffect(Unit) {
        vm.refresh()
        syncLocalScripts(activateIfAvailable = false, reloadIfActive = false, showFeedback = false)
    }

    LaunchedEffect(status) {
        val current = status
        if (current is ApiStatus.Fail) {
            failMessage = current.message
            vm.clearStatus()
        } else if (current is ApiStatus.Ok && current.message.isNotBlank()) {
            AppToast.show(context, current.message)
            vm.clearStatus()
        }
    }

    // 横屏/平板：让开挖孔，整页限宽居中
    Column(Modifier.fillMaxSize().adaptivePage()) {
        SettingsTopBar(title = "接口配置", onBack = onBack) {
            SettingsTopIcon(Icons.Rounded.Refresh, "刷新本地 py/js 站源") { syncLocalScripts(force = true) }
            SettingsTopIcon(Icons.Rounded.Link, "添加自定义站源") {
                withStoragePermission(
                    message = "自定义站源保存在共享存储的 Shiguang/sources 目录，添加站源要重写其中的 sources.json，需要先开启「所有文件访问」权限。开启后会自动打开添加窗口。",
                    deniedMessage = "未开启所有文件访问权限，未添加站源",
                ) { showCustomSourceDialog = true }
            }
            SettingsTopIcon(Icons.Rounded.FolderOpen, "批量导入 py/js 站源") {
                withStoragePermission(
                    message = "导入的 py/js 站源会写入共享存储的 Shiguang/sources 目录，需要先开启「所有文件访问」权限。开启后会自动打开文件选择。",
                    deniedMessage = "未开启所有文件访问权限，未导入站源",
                ) { pickLocalScripts() }
            }
            SettingsTopIcon(Icons.Rounded.Add, "新增接口") {
                editing = null
                showEdit = true
            }
        }

        if (lines.isEmpty()) {
            SettingsEmpty(
                icon = Icons.Outlined.Api,
                title = "暂无接口配置",
                detail = "支持 T4 接口链接和本地 py/js 站源",
                action = "添加接口",
                onAction = {
                    editing = null
                    showEdit = true
                },
                modifier = Modifier.padding(top = 60.dp),
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            ) {
                SettingsIntro("点一下切换为当前接口，按住右侧手柄拖动排序，更多操作在 ⋮ 菜单里。")
                Spacer(Modifier.height(12.dp))
                lines.forEachIndexed { index, line ->
                    val current = line.url == activeUrl
                    ApiConfigCard(
                        line = line,
                        current = current,
                        onSelect = {
                            val select = {
                                failedUrl = line.url
                                vm.apply(line, activity) {
                                    onApplied()
                                    val msg = if (LocalScriptSourceStore.isAggregate(line.url) && LocalScriptSourceStore.records().isEmpty()) {
                                        "本地脚本目录已清空，已移除自定义站源"
                                    } else {
                                        "已切换到\"${line.name}\""
                                    }
                                    AppToast.show(context, msg)
                                }
                            }
                            if (LocalScriptSourceStore.needsAllFilesAccess(context, line.url)) {
                                withStoragePermission(
                                    message = "这个本地接口在共享存储里，需要先开启「所有文件访问」权限才能读取。开启后会自动切换到「${line.name}」。",
                                    deniedMessage = "未开启所有文件访问权限，未切换接口",
                                ) { select() }
                            } else {
                                select()
                            }
                        },
                        onEdit = {
                            if (LocalScriptSourceStore.isAggregate(line.url)) {
                                showCustomSourcesDialog = true
                            } else {
                                editing = line
                                showEdit = true
                            }
                        },
                        onRefreshScripts = { syncLocalScripts() },
                        onCopy = {
                            clipboard.setText(AnnotatedString(line.url))
                            AppToast.show(context, "已复制到剪贴板")
                        },
                        onDelete = {
                            // 聚合接口的删除是清除全部自定义站源（含脚本文件），先确认再走权限/删除流程
                            if (LocalScriptSourceStore.isAggregate(line.url)) {
                                confirmClearCustomSources = true
                            } else {
                                deleting = line
                            }
                        },
                        modifier = Modifier
                            .zIndex(if (index == draggingIndex) 1f else 0f)
                            .graphicsLayer {
                                if (index == draggingIndex) translationY = dragDelta
                            }
                            .onSizeChanged { if (index == 0) cardHeight = it.height },
                        dragHandle = {
                            Icon(
                                Icons.Rounded.DragIndicator,
                                contentDescription = "拖动排序",
                                tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .size(22.dp)
                                    .pointerInput(line.raw) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingIndex = index
                                                dragDelta = 0f
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                dragDelta += amount.y
                                            },
                                            onDragEnd = {
                                                val steps = if (cardHeight > 0) {
                                                    (dragDelta / cardHeight).roundToInt()
                                                } else {
                                                    0
                                                }
                                                val target = (index + steps).coerceIn(0, lines.lastIndex)
                                                draggingIndex = -1
                                                dragDelta = 0f
                                                vm.move(index, target)
                                            },
                                            onDragCancel = {
                                                draggingIndex = -1
                                                dragDelta = 0f
                                            },
                                        )
                                    },
                            )
                        },
                    )
                }
            }
        }
    }

    if (showEdit) {
        ApiEditDialog(
            original = editing,
            onDismiss = { showEdit = false },
            onConfirm = { name, url ->
                val target = editing
                val save = {
                    showEdit = false
                    failedUrl = url
                    vm.save(target, name, url, activity) {
                        onApplied()
                        AppToast.show(context, if (target == null) "已添加接口" else "已更新接口")
                    }
                }
                // 保存后会立刻切换的本地接口（共享存储原路径）先引导授权；
                // 导入副本在应用专属目录、只改名字不切换的，都不用拦。
                val willActivate = target == null || target.url == activeUrl
                if (willActivate && LocalScriptSourceStore.needsAllFilesAccess(context, url)) {
                    withStoragePermission(
                        message = "这个本地接口在共享存储里，需要先开启「所有文件访问」权限才能读取。开启后会自动保存并切换。",
                        deniedMessage = "未开启所有文件访问权限，未保存接口",
                    ) { save() }
                } else {
                    save()
                }
            },
        )
    }

    if (showCustomSourceDialog) {
        CustomHttpSourceDialog(
            onDismiss = { showCustomSourceDialog = false },
            onConfirm = { name, key, url, type, ext, header ->
                showCustomSourceDialog = false
                vm.addCustomHttpSource(activity, name, key, url, type, ext, header) { ok ->
                    if (ok) onApplied()
                    AppToast.show(
                        context,
                        when {
                            ok -> "已添加自定义站源"
                            !LocalConfig.hasStoragePermission() -> "未开启所有文件访问权限，未添加站源"
                            else -> "自定义站源参数无效或已存在"
                        },
                    )
                }
            },
        )
    }

    if (showCustomSourcesDialog) {
        CustomSourcesManagerDialog(
            onDismiss = { showCustomSourcesDialog = false },
            onRefresh = { showFeedback, done ->
                syncLocalScripts(
                    activateIfAvailable = showFeedback,
                    reloadIfActive = showFeedback,
                    showFeedback = showFeedback,
                    force = showFeedback,
                    onDone = done,
                )
            },
            onUpdate = { record, done ->
                withStoragePermission(
                    message = "编辑自定义站源要重写共享存储 Shiguang/sources 目录里的 sources.json，需要先开启「所有文件访问」权限。开启后会自动保存这次编辑。",
                    deniedMessage = "", // 管理器收到 done(false) 会自己提示，这里不重复弹
                    onCancelled = { done(false) },
                ) {
                    vm.updateCustomSource(activity, record) { ok ->
                        if (ok) onApplied()
                        done(ok)
                    }
                }
            },
            onDelete = { record, done ->
                withStoragePermission(
                    message = "删除自定义站源要改共享存储 Shiguang/sources 目录里的站源文件，需要先开启「所有文件访问」权限。开启后会自动继续删除。",
                    deniedMessage = "", // 同上，管理器自己提示
                    onCancelled = { done(false) },
                ) {
                    vm.deleteCustomSource(activity, record.id) { ok ->
                        if (ok) onApplied()
                        done(ok)
                    }
                }
            },
            onReorder = { orderedKeys, done ->
                withStoragePermission(
                    message = "保存站源排序要重写共享存储 Shiguang/sources 目录里的 sources.json，需要先开启「所有文件访问」权限。开启后会自动保存这次排序。",
                    deniedMessage = "未开启所有文件访问权限，排序未保存",
                    onCancelled = { done(false) },
                ) {
                    vm.reorderCustomSources(orderedKeys) { ok ->
                        if (ok && vm.activeUrl.value == LocalScriptSourceStore.aggregateApi()) onApplied()
                        done(ok)
                    }
                }
            },
        )
    }

    storagePrompt?.let { prompt ->
        BaseThemeOverlay {
            val dialogScheme = MaterialTheme.colorScheme
            AlertDialog(
                onDismissRequest = {
                    storagePrompt = null
                    prompt.onCancelled()
                },
                containerColor = dialogScheme.surface,
                title = { Text("需要文件访问权限", color = dialogScheme.onSurface) },
                text = {
                    Text(prompt.message, color = dialogScheme.onSurfaceVariant)
                },
                confirmButton = {
                    TextButton(onClick = {
                        runCatching {
                            storageSettingsLauncher.launch(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ),
                            )
                        }.recoverCatching {
                            storageSettingsLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                        }.onFailure {
                            storagePrompt = null
                            prompt.onCancelled()
                            AppToast.show(context, "无法打开权限设置页，请在系统设置中开启文件访问权限")
                        }
                    }) { Text("去授权") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        storagePrompt = null
                        prompt.onCancelled()
                    }) { Text("取消") }
                },
            )
        }
    }

    deleting?.let { line ->
        BaseThemeOverlay {
        val scheme = MaterialTheme.colorScheme
        AlertDialog(
            onDismissRequest = { deleting = null },
            containerColor = scheme.surface,
            title = { Text("删除接口", color = scheme.onSurface) },
            text = { Text("确定要删除接口\"${line.name}\"吗？", color = scheme.onSurfaceVariant) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        vm.remove(line, activity) {
                            onApplied()
                            AppToast.show(context, "已删除接口")
                        }
                    },
                ) {
                    Text("删除", color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleting = null }) { Text("取消") }
            },
        )
        }
    }

    if (confirmClearCustomSources) {
        BaseThemeOverlay {
        val scheme = MaterialTheme.colorScheme
        val customSourceCount = LocalScriptSourceStore.records().size
        AlertDialog(
            onDismissRequest = { confirmClearCustomSources = false },
            containerColor = scheme.surface,
            title = { Text("清除全部自定义站源", color = scheme.onSurface) },
            text = {
                Text(
                    if (customSourceCount > 0) {
                        "确定要清除全部 $customSourceCount 个自定义站源吗？Shiguang/sources 目录里的脚本文件会一并移除，清除后不可恢复。"
                    } else {
                        "确定要清除全部自定义站源吗？Shiguang/sources 目录里的脚本文件会一并移除，清除后不可恢复。"
                    },
                    color = scheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearCustomSources = false
                        clearCustomSources()
                    },
                ) {
                    Text("清除", color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCustomSources = false }) { Text("取消") }
            },
        )
        }
    }

    if (status is ApiStatus.Loading) {
        InterfaceLoadingDialog((status as ApiStatus.Loading).step)
    }

    failMessage?.let { message ->
        BaseThemeOverlay {
            val scheme = MaterialTheme.colorScheme
            AlertDialog(
                onDismissRequest = {
                    failMessage = null
                    vm.refresh()
                },
                containerColor = scheme.surface,
                title = { Text("切换失败", color = scheme.onSurface) },
                text = {
                    Column(
                        Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(message, color = scheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val target = lines.firstOrNull { it.url == (failedUrl ?: activeUrl) }
                            failMessage = null
                            if (target != null) {
                                val retry = {
                                    vm.apply(target, activity, force = true) {
                                        onApplied()
                                        AppToast.show(context, "已切换到\"${target.name}\"")
                                    }
                                }
                                if (LocalScriptSourceStore.needsAllFilesAccess(context, target.url)) {
                                    withStoragePermission(
                                        message = "这个本地接口在共享存储里，需要先开启「所有文件访问」权限才能读取。开启后会自动重试切换到「${target.name}」。",
                                        deniedMessage = "未开启所有文件访问权限，未切换接口",
                                    ) { retry() }
                                } else {
                                    retry()
                                }
                            }
                        },
                    ) {
                        Text("重试", color = scheme.primary)
                    }
                },
                dismissButton = {
                    TextButton(onClick = {
                        failMessage = null
                        vm.refresh()
                    }) { Text("关闭") }
                },
            )
        }
    }
}

@Composable
private fun InterfaceLoadingDialog(step: String) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = {},
        properties = androidx.compose.ui.window.DialogProperties(
            dismissOnBackPress = false, dismissOnClickOutside = false,
        ),
    ) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.material3.CircularProgressIndicator(
                    Modifier.size(18.dp), strokeWidth = 2.dp,
                )
                Text(step, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun ApiConfigCard(
    line: ApiLine,
    current: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onRefreshScripts: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    dragHandle: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    val aggregate = LocalScriptSourceStore.isAggregate(line.url)
    SettingsSurface(
        selected = current,
        onClick = onSelect,
        modifier = modifier.padding(bottom = 10.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsIconTile(
                icon = when {
                    aggregate -> Icons.Rounded.Code
                    line.isUnsupported -> Icons.Rounded.Hub
                    else -> Icons.Rounded.Link
                },
                color = when {
                    aggregate -> SettingsTint.Purple
                    line.isUnsupported -> SettingsTint.Green
                    else -> SettingsTint.Blue
                },
                size = 38.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = line.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (current) {
                        Spacer(Modifier.width(8.dp))
                        SettingsBadge("当前使用")
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = when {
                        aggregate -> "本地 py/js 与自定义站源"
                        line.isUnsupported -> "已不支持的接口 · " + line.url
                        else -> line.url
                    },
                    fontSize = 12.sp,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
            Box(Modifier.padding(horizontal = 4.dp)) { dragHandle() }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = scheme.onSurfaceVariant)
                }
                BaseThemeOverlay {
                    val scheme = MaterialTheme.colorScheme
                    DropdownMenu(
                        expanded = menu,
                        onDismissRequest = { menu = false },
                        containerColor = scheme.surfaceContainerHigh,
                    ) {
                        if (aggregate) DropdownMenuItem(
                            text = { Text("刷新本地脚本", color = scheme.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = scheme.onSurfaceVariant) },
                            onClick = { menu = false; onRefreshScripts() },
                        )
                        DropdownMenuItem(
                            text = { Text("编辑", color = scheme.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = scheme.onSurfaceVariant) },
                            onClick = { menu = false; onEdit() },
                        )
                        DropdownMenuItem(
                            text = { Text("复制链接", color = scheme.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = scheme.onSurfaceVariant) },
                            onClick = { menu = false; onCopy() },
                        )
                        DropdownMenuItem(
                            text = { Text("删除", color = scheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = scheme.error) },
                            onClick = { menu = false; onDelete() },
                        )
                    }
                }
            }
        }
    }
}

private fun formatScriptSyncMessage(result: LocalScriptSourceStore.SyncResult): String = when {
    !result.readable -> "无法读取本地脚本目录，请开启文件访问权限"
    result.added > 0 && result.removed > 0 -> "已同步本地脚本：新增 ${result.added} 个，移除 ${result.removed} 个"
    result.added > 0 -> "已读取 ${result.added} 个新增本地脚本"
    result.removed > 0 && result.total == 0 -> "已移除 ${result.removed} 个本地脚本，目录已清空"
    result.removed > 0 -> "已移除 ${result.removed} 个已删除的本地脚本"
    result.total > 0 -> "已刷新本地脚本目录（共 ${result.total} 个站源）"
    else -> "Shiguang/sources 目录中暂无 .py/.js 文件"
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CustomSourcesManagerDialog(
    onDismiss: () -> Unit,
    onRefresh: (Boolean, (LocalScriptSourceStore.SyncResult) -> Unit) -> Unit,
    onUpdate: (LocalScriptSourceStore.Record, (Boolean) -> Unit) -> Unit,
    onDelete: (LocalScriptSourceStore.Record, (Boolean) -> Unit) -> Unit,
    onReorder: (List<String>, (Boolean) -> Unit) -> Unit,
) {
    var records by remember { mutableStateOf(LocalScriptSourceStore.records()) }
    var editing by remember { mutableStateOf<LocalScriptSourceStore.Record?>(null) }
    var deleting by remember { mutableStateOf<LocalScriptSourceStore.Record?>(null) }
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(
        listState = listState,
        items = records,
        keyOf = { it.id },
        onCommit = { reordered ->
            records = reordered
            onReorder(reordered.map { it.key }) {
                records = LocalScriptSourceStore.records()
            }
        },
    )

    LaunchedEffect(Unit) {
        onRefresh(false) { records = LocalScriptSourceStore.records() }
    }

    BaseThemeOverlay {
        val scheme = MaterialTheme.colorScheme
        val sheetColor = if (scheme.background.luminance() < 0.5f) scheme.surface else Color.White
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val maxSheetHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.85f)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = sheetColor,
            // 默认 insets 会随面板位置增减顶部留白，高面板回弹时高度与锚点互相触发导致无限跳动
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxSheetHeight)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "自定义站源",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.width(8.dp))
                        if (records.isNotEmpty()) {
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(scheme.primaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    "${records.size}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = scheme.onPrimaryContainer,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(
                            onClick = {
                                onRefresh(true) { records = LocalScriptSourceStore.records() }
                            },
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "刷新本地目录",
                                tint = scheme.primary,
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "目录：${LocalScriptSourceStore.managedDirectory().absolutePath}（按住右侧手柄拖动排序，放入或删除 .py/.js 后点右上角刷新）",
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                }
                if (records.isEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 40.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Outlined.Api,
                            null,
                            tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("暂无已添加的自定义站源", fontSize = 14.sp, color = scheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(reorderState.workingItems, key = { it.id }) { record ->
                            val dragging = reorderState.isDragging(record.id)
                            CustomSourceRow(
                                record = record,
                                onEdit = { editing = record },
                                onDelete = { deleting = record },
                                dragging = dragging,
                                modifier = Modifier
                                    .then(if (!dragging) Modifier.animateItem() else Modifier)
                                    .zIndex(if (dragging) 1f else 0f)
                                    .graphicsLayer {
                                        if (dragging) {
                                            translationY = reorderState.dragOffsetY
                                            scaleX = 1.02f
                                            scaleY = 1.02f
                                            shadowElevation = 10f
                                        }
                                    },
                                dragModifier = Modifier.reorderDragHandle(reorderState, record.id),
                            )
                        }
                    }
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.height(46.dp).width(120.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("完成", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }

        editing?.let { record ->
            CustomSourceEditDialog(
                record = record,
                onDismiss = { editing = null },
                onConfirm = { updated ->
                    onUpdate(updated) { ok ->
                        if (ok) {
                            records = LocalScriptSourceStore.records()
                            editing = null
                            AppToast.show(context, "已更新自定义站源")
                        } else {
                            AppToast.show(
                                context,
                                if (LocalConfig.hasStoragePermission()) {
                                    "保存失败，key 可能与其他站源重复"
                                } else {
                                    "未开启所有文件访问权限，未保存编辑"
                                },
                            )
                        }
                    }
                },
            )
        }

        deleting?.let { record ->
            AlertDialog(
                onDismissRequest = { deleting = null },
                containerColor = scheme.surface,
                title = { Text("删除自定义站源", color = scheme.onSurface) },
                text = { Text("确定删除“${record.name}”吗？", color = scheme.onSurfaceVariant) },
                confirmButton = {
                    TextButton(onClick = {
                        onDelete(record) { ok ->
                            deleting = null
                            if (ok) {
                                records = LocalScriptSourceStore.records()
                                AppToast.show(context, "已删除自定义站源")
                            } else if (!LocalConfig.hasStoragePermission()) {
                                AppToast.show(context, "未开启所有文件访问权限，未删除站源")
                            } else {
                                AppToast.show(context, "删除站源失败，请重试")
                            }
                        }
                    }) { Text("删除", color = scheme.error) }
                },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("取消") } },
            )
        }
    }
}

/** 自定义站源列表中的单条卡片。 */
@Composable
private fun CustomSourceRow(
    record: LocalScriptSourceStore.Record,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    dragging: Boolean = false,
    modifier: Modifier = Modifier,
    dragModifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isHttp = record.path.isBlank()
    val badge = when {
        !isHttp && record.type.equals("py", ignoreCase = true) -> "PY"
        !isHttp -> "JS"
        else -> "T${record.siteType ?: 4}"
    }
    Surface(
        color = if (dragging) scheme.surfaceContainerHighest else scheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.then(
            if (dragging) Modifier.border(1.5.dp, scheme.primary.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
            else Modifier,
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        when (badge) {
                            "PY" -> SettingsTint.Blue
                            "JS" -> SettingsTint.Amber
                            else -> SettingsTint.Teal
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(badge, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    record.name,
                    color = scheme.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "key · ${record.key}",
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (isHttp) record.apiUrl.orEmpty() else record.path,
                    color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!record.ext.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "ext · ${record.ext}",
                        color = scheme.primary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Edit, "编辑", tint = scheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Delete, "删除", tint = scheme.error, modifier = Modifier.size(19.dp))
            }
            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 42.dp)
                    .then(dragModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.DragIndicator,
                    contentDescription = "拖动排序",
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CustomSourceEditDialog(
    record: LocalScriptSourceStore.Record,
    onDismiss: () -> Unit,
    onConfirm: (LocalScriptSourceStore.Record) -> Unit,
) {
    val context = LocalContext.current
    var name by remember(record.id) { mutableStateOf(record.name) }
    var key by remember(record.id) { mutableStateOf(record.key) }
    var api by remember(record.id) { mutableStateOf(record.apiUrl.orEmpty()) }
    var ext by remember(record.id) { mutableStateOf(record.ext.orEmpty()) }
    var header by remember(record.id) { mutableStateOf(record.header.orEmpty()) }
    var type by remember(record.id) { mutableIntStateOf(record.siteType ?: 4) }
    val isHttp = record.path.isBlank()

    SourceFormSheet(
        title = "编辑自定义站源",
        subtitle = if (isHttp) "修改接口地址与扩展参数" else "本地脚本仅可修改名称与参数",
        confirmLabel = "保存",
        onDismiss = onDismiss,
        onConfirm = {
            if (name.isBlank() || key.isBlank() || (isHttp && api.isBlank())) {
                AppToast.show(context, "名称、key 和接口地址不能为空")
            } else {
                onConfirm(
                    record.copy(
                        name = name.trim(),
                        key = key.trim(),
                        apiUrl = if (isHttp) api.trim() else null,
                        siteType = if (isHttp) type else record.siteType,
                        ext = ext.trim().takeIf { it.isNotBlank() },
                        header = header.trim().takeIf { it.isNotBlank() },
                    ),
                )
            }
        },
    ) {
        SourceField(
            label = "源名称",
            icon = Icons.Rounded.Dns,
            value = name,
            onValueChange = { name = it },
            placeholder = "给站源起一个名字",
        )
        SourceField(
            label = "源 key",
            icon = Icons.Rounded.Key,
            value = key,
            onValueChange = { key = it },
            placeholder = "唯一标识，不可与其它站源重复",
        )
        SourceField(
            label = if (isHttp) "站源 API" else "脚本文件",
            icon = Icons.Rounded.Link,
            value = if (isHttp) api else record.path,
            onValueChange = { if (isHttp) api = it },
            placeholder = "https://...",
            readOnly = !isHttp,
            singleLine = isHttp,
            minLines = if (isHttp) 1 else 2,
            maxLines = 3,
        )
        if (isHttp) {
            SourceTypeSelector(selected = type, onSelect = { type = it })
        }
        SourceField(
            label = "ext 扩展参数",
            icon = Icons.Rounded.Tune,
            value = ext,
            onValueChange = { ext = it },
            placeholder = "可填 JSON 或文本参数",
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            optional = true,
        )
        SourceField(
            label = "header 请求头",
            icon = Icons.Outlined.Api,
            value = header,
            onValueChange = { header = it },
            placeholder = "{\"User-Agent\":\"...\"}",
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            optional = true,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CustomHttpSourceDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Int, String?, String?) -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var type by remember { mutableIntStateOf(4) }
    var ext by remember { mutableStateOf("") }
    var header by remember { mutableStateOf("") }

    SourceFormSheet(
        title = "添加自定义站源",
        subtitle = "填写一个 HTTP 接口地址，支持 T0 / T1 / T4",
        confirmLabel = "添加",
        onDismiss = onDismiss,
        onConfirm = {
            if (name.isBlank() || key.isBlank() || url.isBlank()) {
                AppToast.show(context, "请填写名称、key 和接口地址")
            } else {
                onConfirm(
                    name.trim(),
                    key.trim(),
                    url.trim(),
                    type,
                    ext.trim().takeIf { it.isNotBlank() },
                    header.trim().takeIf { it.isNotBlank() },
                )
            }
        },
    ) {
        SourceField(
            label = "源名称",
            icon = Icons.Rounded.Dns,
            value = name,
            onValueChange = { name = it },
            placeholder = "给站源起一个名字",
        )
        SourceField(
            label = "源 key",
            icon = Icons.Rounded.Key,
            value = key,
            onValueChange = { key = it },
            placeholder = "唯一标识，不可与其它站源重复",
        )
        SourceField(
            label = "站源 API",
            icon = Icons.Rounded.Link,
            value = url,
            onValueChange = { url = it },
            placeholder = "https://...",
        )
        SourceTypeSelector(selected = type, onSelect = { type = it })
        SourceField(
            label = "ext 扩展参数",
            icon = Icons.Rounded.Tune,
            value = ext,
            onValueChange = { ext = it },
            placeholder = "可填 JSON 或文本参数",
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            optional = true,
        )
        SourceField(
            label = "header 请求头",
            icon = Icons.Outlined.Api,
            value = header,
            onValueChange = { header = it },
            placeholder = "{\"User-Agent\":\"...\"}",
            singleLine = false,
            minLines = 2,
            maxLines = 4,
            optional = true,
        )
    }
}

/** 自定义站源表单的底部弹出容器：标题、可滚动内容、固定底部操作栏。 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SourceFormSheet(
    title: String,
    subtitle: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    BaseThemeOverlay {
        val scheme = MaterialTheme.colorScheme
        val sheetColor = if (scheme.background.luminance() < 0.5f) scheme.surface else Color.White
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val maxSheetHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.85f)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = sheetColor,
            // 默认 insets 会随面板位置增减顶部留白，高面板回弹时高度与锚点互相触发导致无限跳动
            contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        ) {
            Column(Modifier.fillMaxWidth().heightIn(max = maxSheetHeight)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    Text(
                        title,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, fontSize = 12.sp, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    content()
                    Spacer(Modifier.height(4.dp))
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(46.dp),
                    ) {
                        Text("取消", fontSize = 14.sp, color = scheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(confirmLabel, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

/** 带区段标签与图标的输入框。 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SourceField(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    readOnly: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = 1,
    optional: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            if (optional) {
                Spacer(Modifier.width(6.dp))
                Text("可选", fontSize = 11.sp, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(placeholder, fontSize = 13.sp, color = scheme.onSurfaceVariant.copy(alpha = 0.6f)) },
            readOnly = readOnly,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 站源类型选择器：T0 / T1 / T4。 */
@Composable
private fun SourceTypeSelector(selected: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Api, null, tint = scheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("站源类型", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                Triple(0, "T0", "XML"),
                Triple(1, "T1", "JSON"),
                Triple(4, "T4", "HTTP"),
            ).forEach { (value, title, desc) ->
                val active = selected == value
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) scheme.primary else scheme.onSurface.copy(alpha = 0.05f))
                        .border(
                            1.dp,
                            if (active) scheme.primary else scheme.outlineVariant.copy(alpha = 0.7f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelect(value) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) scheme.onPrimary else scheme.onSurface,
                    )
                    Text(
                        desc,
                        fontSize = 11.sp,
                        color = if (active) scheme.onPrimary.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
