package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.NoPy
import com.github.tvbox.osc.mobile.PyOnly
import com.github.tvbox.osc.mobile.ScriptExtLabel
import com.github.tvbox.osc.mobile.ScriptKindLabel
import com.github.tvbox.osc.mobile.ui.theme.AppType

import com.github.tvbox.osc.mobile.ui.theme.AppStroke

import com.github.tvbox.osc.mobile.ui.theme.AppRadius

import com.github.tvbox.osc.mobile.ui.theme.AppIcon
import com.github.tvbox.osc.mobile.ui.theme.AppAlpha


import com.github.tvbox.osc.mobile.ui.anim.AppMotion
import com.github.tvbox.osc.mobile.ui.glass.appDialogGlass

import com.github.tvbox.osc.mobile.ui.anim.AppAlertDialog
import com.github.tvbox.osc.mobile.ui.anim.AppDialog
import com.github.tvbox.osc.mobile.ui.anim.rememberRetained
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.tvbox.osc.mobile.ui.wallpaper.DialogGlassOverlay
import com.github.tvbox.osc.mobile.ui.anim.AppBottomSheet
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import com.github.tvbox.osc.mobile.data.ApiConfigViewModel
import com.github.tvbox.osc.mobile.data.ApiLine
import com.github.tvbox.osc.mobile.data.ApiStatus
import kotlin.math.roundToInt
import com.github.tvbox.osc.mobile.data.LocalScriptSourceStore
import com.github.tvbox.osc.mobile.ui.component.AppDropdownMenu
import com.github.tvbox.osc.mobile.ui.component.AppDropdownMenuItem
import com.github.tvbox.osc.mobile.ui.component.rememberReorderableLazyListState
import com.github.tvbox.osc.mobile.ui.component.reorderDragHandle
import com.github.tvbox.osc.mobile.ui.local.LocalConfig
import com.github.tvbox.osc.mobile.ui.local.LocalNetworkPermission
import com.github.tvbox.osc.mobile.ui.local.rememberLocalScriptMultiPicker
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import kotlinx.coroutines.launch

/** 一次「需要所有文件访问权限」的引导：说明为什么、去授权、回来自动继续原操作。 */
private data class StoragePermissionPrompt(
    val message: String,
    val deniedMessage: String,
    val onGranted: () -> Unit,
    val onCancelled: () -> Unit = {},
)

/** 脚本文件三版共享目录：删文件会连带影响共用同一文件的另一版，确认框要明说。 */
private val SharedScriptDeleteWarning: String = when {
    PyOnly -> "脚本文件与拾光共用，删除后拾光里的同一站源也会消失。"
    NoPy -> "脚本文件与拾光共用，删除后拾光里的同一站源也会消失。"
    else -> "脚本文件与极光/曙光共用，删除后那边的同一站源也会消失。"
}

/** 接口配置页，对应 T4ApiConfigPage */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ApiConfigScreen(
    onBack: () -> Unit,
    onApplied: () -> Unit,
    vm: ApiConfigViewModel = viewModel(),
    // 自定义站源独立页（首页右上角直达/接口页编辑进入），不再用底部弹层
    customSourcesOnly: Boolean = false,
    onOpenCustomSources: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val activity = context as Activity
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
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
                    message = "开启文件访问权限后，应用可直接扫描 ${LocalScriptSourceStore.managedDirectory().absolutePath} 中新增或删除的 ${ScriptExtLabel} 站源。",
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
    // targetSdk 37 局域网权限：切换/保存局域网接口时才申请，授权或拒绝后都继续原操作
    var pendingLanAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val localNetworkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingLanAction.also { pendingLanAction = null }
        if (!granted) AppToast.show(context, "未授予局域网权限，该接口可能无法访问")
        action?.invoke()
    }
    fun withLocalNetworkPermission(url: String, action: () -> Unit) {
        if (LocalNetworkPermission.needsRequest(context, url)) {
            pendingLanAction = action
            localNetworkLauncher.launch(LocalNetworkPermission.PERMISSION)
        } else {
            action()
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
                    else -> "未找到可导入的 $ScriptExtLabel 文件"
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
    // 编辑接口是独立页面：打开时整页替换列表（壁纸透底，不叠在列表上）
    if (!customSourcesOnly && !showEdit) Column(Modifier.fillMaxSize().adaptivePage()) {
        SettingsTopBar(title = "接口配置", onBack = onBack) {
            SettingsTopIcon(Icons.Rounded.Refresh, "刷新本地 $ScriptKindLabel 站源") { syncLocalScripts(force = true) }
            SettingsTopIcon(Icons.Rounded.Link, "添加自定义站源") {
                withStoragePermission(
                    message = "自定义站源保存在共享存储的 Shiguang/sources 目录，添加站源要重写其中的 ${com.github.tvbox.osc.util.LocalConfigSources.SCRIPT_CATALOG_NAME}，需要先开启「所有文件访问」权限。开启后会自动打开添加窗口。",
                    deniedMessage = "未开启所有文件访问权限，未添加站源",
                ) { showCustomSourceDialog = true }
            }
            SettingsTopIcon(Icons.Rounded.FolderOpen, "批量导入 $ScriptKindLabel 站源") {
                withStoragePermission(
                    message = "导入的 ${ScriptKindLabel} 站源会写入共享存储的 Shiguang/sources 目录，需要先开启「所有文件访问」权限。开启后会自动打开文件选择。",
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
                detail = "支持 T4 接口链接和本地 $ScriptKindLabel 站源",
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
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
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
                            val selectWithLan = { withLocalNetworkPermission(line.url) { select() } }
                            if (LocalScriptSourceStore.needsAllFilesAccess(context, line.url)) {
                                withStoragePermission(
                                    message = "这个本地接口在共享存储里，需要先开启「所有文件访问」权限才能读取。开启后会自动切换到「${line.name}」。",
                                    deniedMessage = "未开启所有文件访问权限，未切换接口",
                                ) { selectWithLan() }
                            } else {
                                selectWithLan()
                            }
                        },
                        onEdit = {
                            if (LocalScriptSourceStore.isAggregate(line.url)) {
                                onOpenCustomSources()
                            } else {
                                editing = line
                                showEdit = true
                            }
                        },
                        onRefreshScripts = { syncLocalScripts() },
                        onCopy = {
                            scope.launch {
                                clipboard.setPlainText(line.url)
                                AppToast.show(context, "已复制到剪贴板")
                            }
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
                            // 触摸区 44x48（图标仍 22），手指不用对准小图标
                            Box(
                                Modifier
                                    .size(width = 44.dp, height = 48.dp)
                                    .pointerInput(line.raw, index, lines.size) {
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
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.DragIndicator,
                                    contentDescription = "拖动排序",
                                    tint = scheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showEdit) ApiEditPage(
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
            val saveWithLan = { if (willActivate) withLocalNetworkPermission(url) { save() } else save() }
            if (willActivate && LocalScriptSourceStore.needsAllFilesAccess(context, url)) {
                withStoragePermission(
                    message = "这个本地接口在共享存储里，需要先开启「所有文件访问」权限才能读取。开启后会自动保存并切换。",
                    deniedMessage = "未开启所有文件访问权限，未保存接口",
                ) { saveWithLan() }
            } else {
                saveWithLan()
            }
        },
    )

    if (showCustomSourceDialog) {
        CustomHttpSourceDialog(
            onDismiss = { showCustomSourceDialog = false },
            onConfirm = { name, key, url, type, ext, header ->
                showCustomSourceDialog = false
                withLocalNetworkPermission(url) {
                vm.addCustomHttpSource(activity, name, key, url, type, ext, header) { ok ->
                    if (ok) onApplied()
                    AppToast.show(
                        context,
                        when {
                            ok -> "已添加自定义站源"
                            !LocalConfig.hasStoragePermission() -> "未开启所有文件访问权限，未添加站源"
                            else -> "添加失败，key 可能与本地脚本站源重复"
                        },
                    )
                }
                }
            },
        )
    }

    if (customSourcesOnly) {
        CustomSourcesManagerPage(
            onBack = onBack,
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
                    message = "编辑自定义站源要重写共享存储 Shiguang/sources 目录里的 ${com.github.tvbox.osc.util.LocalConfigSources.SCRIPT_CATALOG_NAME}，需要先开启「所有文件访问」权限。开启后会自动保存这次编辑。",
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
            onToggleHidden = { record, done ->
                withStoragePermission(
                    message = "隐藏/显示自定义站源要重写共享存储 Shiguang/sources 目录里的目录表，需要先开启「所有文件访问」权限。开启后会自动继续。",
                    deniedMessage = "",
                    onCancelled = { done(false) },
                ) {
                    vm.setCustomSourceHidden(activity, record, !record.hidden) { ok ->
                        if (ok) onApplied()
                        done(ok)
                    }
                }
            },
            // 点「更换脚本文件」先走权限引导（同批量导入：授权回来自动打开文件选择），
            // 保存时再走一遍 onReplace 的引导兜底，权限中途被关也不会丢这次编辑。
            onPickReplacement = { launchPicker ->
                withStoragePermission(
                    message = "更换脚本文件要把新文件写入共享存储 Shiguang/sources 目录并删除旧文件，需要先开启「所有文件访问」权限。开启后会自动打开文件选择。",
                    deniedMessage = "未开启所有文件访问权限，未更换脚本文件",
                ) { launchPicker() }
            },
            onReplace = { record, uri, done ->
                withStoragePermission(
                    message = "更换脚本文件要把新文件写入共享存储 Shiguang/sources 目录并删除旧文件，需要先开启「所有文件访问」权限。开启后会自动保存这次更换。",
                    deniedMessage = "", // 同上，管理器自己提示
                    onCancelled = {
                        done(
                            LocalScriptSourceStore.ReplaceResult(
                                LocalScriptSourceStore.ReplaceStatus.NO_PERMISSION,
                            ),
                        )
                    },
                ) {
                    vm.replaceCustomSourceFile(activity, record, uri) { result ->
                        if (result.ok) onApplied()
                        done(result)
                    }
                }
            },
            onReorder = { orderedKeys, done ->
                withStoragePermission(
                    message = "保存站源排序要重写共享存储 Shiguang/sources 目录里的 ${com.github.tvbox.osc.util.LocalConfigSources.SCRIPT_CATALOG_NAME}，需要先开启「所有文件访问」权限。开启后会自动保存这次排序。",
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

    val prompt = rememberRetained(storagePrompt)
    if (prompt != null) {
        DialogGlassOverlay {
            val dialogScheme = MaterialTheme.colorScheme
            AppAlertDialog(
                visible = storagePrompt != null,
                onDismissRequest = {
                    storagePrompt = null
                    prompt.onCancelled()
                },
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

    val line = rememberRetained(deleting)
    if (line != null) {
        DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
        AppAlertDialog(
            visible = deleting != null,
            onDismissRequest = { deleting = null },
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

    DialogGlassOverlay {
        val scheme = MaterialTheme.colorScheme
        val customSourceCount = rememberRetained(
            if (confirmClearCustomSources) LocalScriptSourceStore.records().size else null,
        ) ?: 0
        AppAlertDialog(
            visible = confirmClearCustomSources,
            onDismissRequest = { confirmClearCustomSources = false },
            title = { Text("清除全部自定义站源", color = scheme.onSurface) },
            text = {
                Text(
                    if (customSourceCount > 0) {
                        "确定要清除全部 $customSourceCount 个自定义站源吗？Shiguang/sources 目录里的脚本文件会一并移除，清除后不可恢复。$SharedScriptDeleteWarning"
                    } else {
                        "确定要清除全部自定义站源吗？Shiguang/sources 目录里的脚本文件会一并移除，清除后不可恢复。$SharedScriptDeleteWarning"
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

    val loadingStep = rememberRetained((status as? ApiStatus.Loading)?.step)
    InterfaceLoadingDialog(
        visible = status is ApiStatus.Loading,
        step = loadingStep.orEmpty(),
        onCancel = {
            // 弹窗先关，底层加载在后台作废并恢复原接口，不留半状态。
            vm.cancelActivation()
            AppToast.show(context, "已取消切换，正在恢复原接口")
        },
    )

    val message = rememberRetained(failMessage)
    if (message != null) {
        DialogGlassOverlay {
            val scheme = MaterialTheme.colorScheme
            AppAlertDialog(
                visible = failMessage != null,
                onDismissRequest = {
                    failMessage = null
                    vm.refresh()
                },
                title = { Text("切换失败", color = scheme.onSurface) },
                text = {
                    Column(
                        Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(message, color = scheme.onSurfaceVariant, fontSize = AppType.BodySmall)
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
private fun InterfaceLoadingDialog(visible: Boolean, step: String, onCancel: () -> Unit) {
    AppDialog(
        visible = visible,
        onDismissRequest = onCancel,
        properties = androidx.compose.ui.window.DialogProperties(
            // 返回键可取消切换；点弹窗外不取消，防误触。
            dismissOnBackPress = true, dismissOnClickOutside = false,
        ),
    ) {
        val scheme = MaterialTheme.colorScheme
        Surface(shape = RoundedCornerShape(AppRadius.Lg), color = Color.Transparent, shadowElevation = 6.dp) {
            Column(
                Modifier
                    .appDialogGlass(
                        solid = scheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(AppRadius.Lg),
                        borderFallback = scheme.outlineVariant,
                    )
                    .padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    androidx.compose.material3.CircularProgressIndicator(
                        Modifier.size(18.dp), strokeWidth = 2.dp,
                    )
                    Text(step, fontSize = AppType.Body, color = scheme.onSurface)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "取消后将恢复原接口",
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onCancel) {
                        Text("取消", color = scheme.primary)
                    }
                }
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
        modifier = modifier.padding(bottom = 8.dp),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                        fontSize = AppType.Title,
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
                        aggregate -> "本地 $ScriptKindLabel 与自定义站源"
                        line.isUnsupported -> "已不支持的接口 · " + line.url
                        else -> line.url
                    },
                    fontSize = AppType.BodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                )
            }
            // 编辑直接放卡片上，不用先开菜单
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "编辑", tint = scheme.onSurfaceVariant)
            }
            dragHandle()
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作", tint = scheme.onSurfaceVariant)
                }
                DialogGlassOverlay {
                    val scheme = MaterialTheme.colorScheme
                    AppDropdownMenu(
                        expanded = menu,
                        onDismissRequest = { menu = false },
                    ) {
                        if (aggregate) AppDropdownMenuItem(
                            text = { Text("刷新本地脚本", color = scheme.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = scheme.onSurfaceVariant) },
                            onClick = { menu = false; onRefreshScripts() },
                        )
                        AppDropdownMenuItem(
                            text = { Text("复制链接", color = scheme.onSurface) },
                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = scheme.onSurfaceVariant) },
                            onClick = { menu = false; onCopy() },
                        )
                        AppDropdownMenuItem(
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
    else -> "Shiguang/sources 目录中暂无 $ScriptExtLabel 文件"
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun CustomSourcesManagerPage(
    onBack: () -> Unit,
    onRefresh: (Boolean, (LocalScriptSourceStore.SyncResult) -> Unit) -> Unit,
    onUpdate: (LocalScriptSourceStore.Record, (Boolean) -> Unit) -> Unit,
    onDelete: (LocalScriptSourceStore.Record, (Boolean) -> Unit) -> Unit,
    onToggleHidden: (LocalScriptSourceStore.Record, (Boolean) -> Unit) -> Unit,
    onReorder: (List<String>, (Boolean) -> Unit) -> Unit,
    onPickReplacement: (() -> Unit) -> Unit,
    onReplace: (LocalScriptSourceStore.Record, Uri, (LocalScriptSourceStore.ReplaceResult) -> Unit) -> Unit,
) {
    var records by remember { mutableStateOf(LocalScriptSourceStore.records()) }
    // 顶部分类页签：null=全部；所选分类被删空时自动回全部（effectiveFilter）。
    var filter by remember { mutableStateOf<LocalScriptSourceStore.Category?>(null) }
    val counts = records.groupingBy { LocalScriptSourceStore.categoryOf(it) }.eachCount()
    val effectiveFilter = filter?.takeIf { (counts[it] ?: 0) > 0 }
    val displayed = if (effectiveFilter == null) records
        else records.filter { LocalScriptSourceStore.categoryOf(it) == effectiveFilter }
    var togglingHiddenId by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<LocalScriptSourceStore.Record?>(null) }
    var deleting by remember { mutableStateOf<LocalScriptSourceStore.Record?>(null) }
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(
        listState = listState,
        items = displayed,
        keyOf = { it.id },
        onCommit = { reordered ->
            // 分类筛选下拖动只换这一类内部顺序，合并回全表再落盘。
            val merged = LocalScriptSourceStore.mergeSubsetOrder(records, reordered)
            records = merged
            onReorder(merged.map { it.key }) {
                records = LocalScriptSourceStore.records()
            }
        },
    )

    LaunchedEffect(Unit) {
        onRefresh(false) { records = LocalScriptSourceStore.records() }
    }
    // 切分类回列表顶部，别停在上一类的滚动位置看空白。
    LaunchedEffect(filter) { listState.scrollToItem(0) }
    // 所选分类被删空就重置回全部，之后该分类再有新源也不会自动跳回筛选。
    LaunchedEffect(counts) {
        if (filter != null && (counts[filter] ?: 0) == 0) filter = null
    }

    // 独立页面（不再是底部弹层）：顶栏返回+刷新，目录说明在顶栏下，列表占满剩余高度；
    // 背景透根层壁纸，文字走壁纸文字色，卡片靠描边分层。
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().adaptivePage()) {
        SettingsTopBar(
            title = if (records.isEmpty()) "自定义站源" else "自定义站源 · ${records.size}",
            onBack = onBack,
        ) {
            SettingsTopIcon(Icons.Rounded.Refresh, "刷新本地目录") {
                onRefresh(true) { records = LocalScriptSourceStore.records() }
            }
        }
        Text(
            "目录：${LocalScriptSourceStore.managedDirectory().absolutePath}（按住右侧手柄拖动排序，放入或删除 ${ScriptExtLabel} 后点右上角刷新）",
            fontSize = AppType.BodySmall,
            lineHeight = 17.sp,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(8.dp))
        if (records.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsChip("全部 ${records.size}", effectiveFilter == null, onClick = { filter = null })
                listOf(
                    LocalScriptSourceStore.Category.PY to "PY",
                    LocalScriptSourceStore.Category.JS to "JS",
                    LocalScriptSourceStore.Category.REMOTE to "远程",
                ).forEach { (category, label) ->
                    val count = counts[category] ?: 0
                    if (count > 0) {
                        SettingsChip("$label $count", effectiveFilter == category, onClick = { filter = category })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
                if (records.isEmpty()) {
                    com.github.tvbox.osc.mobile.ui.EmptyState(
                        icon = Icons.Outlined.Api,
                        title = "暂无已添加的自定义站源",
                        message = "在接口配置页右上角可添加自定义站源，或批量导入 $ScriptExtLabel 脚本；把脚本放进上方目录后点右上角刷新也会出现在这里。",
                        compact = true,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(reorderState.workingItems, key = { it.id }) { record ->
                            val dragging = reorderState.isDragging(record.id)
                            CustomSourceRow(
                                record = record,
                                onEdit = { editing = record },
                                onDelete = { deleting = record },
                                onToggleHidden = {
                                    if (togglingHiddenId == null) {
                                    togglingHiddenId = record.id
                                    onToggleHidden(record) { ok ->
                                        togglingHiddenId = null
                                        records = LocalScriptSourceStore.records()
                                        AppToast.show(
                                            context,
                                            when {
                                                ok && record.hidden -> "已显示「${record.name}」"
                                                ok -> "已隐藏「${record.name}」，切换到别的源后首页与搜索不再显示"
                                                !LocalConfig.hasStoragePermission() ->
                                                    "未开启所有文件访问权限，未更改隐藏状态"
                                                else -> "更改隐藏状态失败，请重试"
                                            },
                                        )
                                    }
                                    }
                                },
                                dragging = dragging,
                                modifier = Modifier
                                    .then(if (!dragging) Modifier.animateItem(fadeInSpec = AppMotion.spec(), placementSpec = AppMotion.itemPlacementSpec(), fadeOutSpec = AppMotion.spec()) else Modifier)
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
        }

        editing?.let { record ->
            CustomSourceEditDialog(
                record = record,
                onDismiss = { editing = null },
                onPickReplacement = onPickReplacement,
                onConfirm = { updated, replacementUri ->
                    if (replacementUri == null) {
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
                    } else {
                        onReplace(updated, replacementUri) { result ->
                            when (result.status) {
                                LocalScriptSourceStore.ReplaceStatus.SUCCESS -> {
                                    records = LocalScriptSourceStore.records()
                                    editing = null
                                    AppToast.show(context, "已更换脚本文件")
                                }
                                // 失败都留在编辑页，已选文件和已填内容保留，可改选或重试。
                                LocalScriptSourceStore.ReplaceStatus.IN_USE -> AppToast.show(
                                    context,
                                    "所选文件已是站源「${result.conflictName.orEmpty()}」在用的文件，未更换",
                                )
                                LocalScriptSourceStore.ReplaceStatus.INVALID_FILE -> AppToast.show(
                                    context,
                                    "所选文件不是可读取的 $ScriptExtLabel 脚本，未保存",
                                )
                                LocalScriptSourceStore.ReplaceStatus.NO_PERMISSION -> AppToast.show(
                                    context,
                                    "未开启所有文件访问权限，未保存编辑",
                                )
                                LocalScriptSourceStore.ReplaceStatus.FAILED -> AppToast.show(
                                    context,
                                    if (LocalConfig.hasStoragePermission()) {
                                        "保存失败，key 可能与其他站源重复"
                                    } else {
                                        "未开启所有文件访问权限，未保存编辑"
                                    },
                                )
                            }
                        }
                    }
                },
            )
        }

        val record = rememberRetained(deleting)
        if (record != null) {
            AppAlertDialog(
                visible = deleting != null,
                onDismissRequest = { deleting = null },
                title = { Text("删除自定义站源", color = scheme.onSurface) },
                text = {
                    Text(
                        if (record.path.isBlank()) "确定删除“${record.name}”吗？"
                        else "确定删除“${record.name}”吗？$SharedScriptDeleteWarning",
                        color = scheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        deleting = null
                        onDelete(record) { ok ->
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

/** 自定义站源列表中的单条卡片。 */
@Composable
private fun CustomSourceRow(
    record: LocalScriptSourceStore.Record,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleHidden: () -> Unit,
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
        shape = RoundedCornerShape(AppRadius.Md),
        // 独立页透壁纸时 surfaceContainer 透明，靠描边分层（拖动时主色描边）
        modifier = modifier.border(
            if (dragging) 1.5.dp else 1.dp,
            if (dragging) scheme.primary.copy(alpha = 0.8f) else scheme.outlineVariant,
            RoundedCornerShape(AppRadius.Md),
        ),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .alpha(if (record.hidden) 0.45f else 1f)
                    .size(40.dp)
                    .clip(RoundedCornerShape(AppRadius.Md))
                    .background(
                        when (badge) {
                            "PY" -> SettingsTint.Blue
                            "JS" -> SettingsTint.Amber
                            else -> SettingsTint.Teal
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(badge, fontSize = AppType.BodySmall, fontWeight = FontWeight.SemiBold, color = Color.White)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f).alpha(if (record.hidden) 0.55f else 1f)) {
                Text(
                    if (record.hidden) "${record.name} · 已隐藏" else record.name,
                    color = scheme.onSurface,
                    fontSize = AppType.Title,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    if (isHttp) {
                        record.apiUrl.orEmpty()
                    } else {
                        val fileName = record.path.substringAfterLast('/')
                        val keyTail = record.key.takeLast(6)
                        if (keyTail.isBlank()) fileName else "$fileName · key …$keyTail"
                    },
                    color = scheme.onSurfaceVariant,
                    fontSize = AppType.BodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!record.ext.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "ext · ${record.ext}",
                        color = scheme.primary,
                        fontSize = AppType.BodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onToggleHidden, modifier = Modifier.size(44.dp)) {
                Icon(
                    if (record.hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    if (record.hidden) "显示站源" else "隐藏站源",
                    tint = if (record.hidden) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(AppIcon.Sm),
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Edit, "编辑", tint = scheme.onSurfaceVariant, modifier = Modifier.size(AppIcon.Sm))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.Delete, "删除", tint = scheme.error, modifier = Modifier.size(AppIcon.Sm))
            }
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 48.dp)
                    .then(dragModifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.DragIndicator,
                    contentDescription = "拖动排序",
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(AppIcon.Sm),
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
    onPickReplacement: (() -> Unit) -> Unit,
    onConfirm: (LocalScriptSourceStore.Record, Uri?) -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var name by remember(record.id) { mutableStateOf(record.name) }
    var key by remember(record.id) { mutableStateOf(record.key) }
    var api by remember(record.id) { mutableStateOf(record.apiUrl.orEmpty()) }
    var ext by remember(record.id) { mutableStateOf(record.ext.orEmpty()) }
    var header by remember(record.id) { mutableStateOf(record.header.orEmpty()) }
    var type by remember(record.id) { mutableIntStateOf(record.siteType ?: 4) }
    val isHttp = record.path.isBlank()
    // 待更换的新脚本：选好只在编辑页显示，保存才真正替换，取消不生效。
    var replacementUri by remember(record.id) { mutableStateOf<Uri?>(null) }
    var replacementName by remember(record.id) { mutableStateOf<String?>(null) }
    // 名称自动跟随过的新文件名；再改选文件时只跟随自动值，用户手改过的名称不动。
    var autoFollowedName by remember(record.id) { mutableStateOf<String?>(null) }
    val oldFileName = record.path.substringAfterLast('/')
    val oldBaseName = oldFileName.substringBeforeLast('.', oldFileName)
    val pickReplacement = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val pickedName = LocalScriptSourceStore.pickedScriptName(context, uri)
            val conflictName = LocalScriptSourceStore.replacementConflictName(context, record.id, uri)
            when {
                pickedName.isNullOrBlank() || !LocalScriptSourceStore.isScriptFileName(pickedName) || (PyOnly && pickedName.endsWith(".js", ignoreCase = true)) || (NoPy && pickedName.endsWith(".py", ignoreCase = true)) ->
                    AppToast.show(context, when { PyOnly -> "极光只支持 .py 脚本文件"; NoPy -> "曙光只支持 .js 脚本文件"; else -> "请选择 .py 或 .js 脚本文件" })
                conflictName != null ->
                    AppToast.show(context, "所选文件已是站源「$conflictName」在用的文件，未更换")
                else -> {
                    replacementUri = uri
                    replacementName = pickedName
                    val newBaseName = pickedName.substringBeforeLast('.', pickedName)
                    if (newBaseName.isNotBlank() &&
                        (name.trim() == oldBaseName || name.trim() == oldFileName ||
                            name.trim() == autoFollowedName)
                    ) {
                        name = newBaseName
                        autoFollowedName = newBaseName
                    }
                }
            }
        }
    }

    SourceFormSheet(
        title = "编辑自定义站源",
        subtitle = if (isHttp) "修改接口地址与扩展参数" else "可修改名称、参数，或更换脚本文件",
        confirmLabel = "保存",
        onDismiss = onDismiss,
        onConfirm = {
            if (name.isBlank() || key.isBlank() || (isHttp && api.isBlank())) {
                AppToast.show(context, if (isHttp) "名称、key 和接口地址不能为空" else "名称和 key 不能为空")
            } else if (isHttp && !api.trim().startsWith("http://", true) && !api.trim().startsWith("https://", true)) {
                AppToast.show(context, "接口地址要以 http:// 或 https:// 开头")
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
                    replacementUri,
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
        if (isHttp) {
            SourceField(
                label = "站源 API",
                icon = Icons.Rounded.Link,
                value = api,
                onValueChange = { api = it },
                placeholder = "https://...",
            )
            SourceTypeSelector(selected = type, onSelect = { type = it })
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SourceField(
                    label = "脚本文件",
                    icon = Icons.Rounded.Link,
                    value = replacementName ?: record.path,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = replacementName != null,
                    minLines = if (replacementName != null) 1 else 2,
                    maxLines = 3,
                )
                OutlinedButton(
                    onClick = { onPickReplacement { pickReplacement.launch(arrayOf("*/*")) } },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(AppRadius.Md),
                ) {
                    Icon(
                        Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(AppIcon.Sm),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("更换脚本文件", fontSize = AppType.Body, fontWeight = FontWeight.Medium)
                }
                if (replacementName != null) {
                    Text(
                        "已选择新文件，保存后将替换「$oldFileName」并删除旧文件；取消则不生效。",
                        fontSize = AppType.BodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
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
            } else if (!url.trim().startsWith("http://", true) && !url.trim().startsWith("https://", true)) {
                AppToast.show(context, "接口地址要以 http:// 或 https:// 开头")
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
    // 标题+副标题说明保留；无关闭叉，点空白/返回/「取消」关闭，遮罩不压暗。
    // 确认成功由父级直接卸载（校验失败要留在面板里），不播退出动画，与原先一致。
    AppBottomSheet(onDismiss = onDismiss) { close ->
        val scheme = MaterialTheme.colorScheme
        val maxSheetHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.85f)
        Column(Modifier.fillMaxWidth().heightIn(max = maxSheetHeight)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text(
                        title,
                        fontSize = AppType.Headline,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, fontSize = AppType.BodySmall, color = scheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                }
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    content()
                    Spacer(Modifier.height(4.dp))
                }
                HorizontalDivider(color = scheme.onSurface.copy(alpha = AppAlpha.DividerOnSurface))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { close {} },
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(AppRadius.Md),
                    ) {
                        Text("取消", fontSize = AppType.Body, color = scheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = onConfirm,
                        modifier = Modifier.weight(1f).height(50.dp),
                        shape = RoundedCornerShape(AppRadius.Md),
                    ) {
                        Text(confirmLabel, fontSize = AppType.Body, fontWeight = FontWeight.Medium)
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
            Icon(icon, null, tint = scheme.primary, modifier = Modifier.size(AppIcon.Sm))
            Spacer(Modifier.width(4.dp))
            Text(label, fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            if (optional) {
                Spacer(Modifier.width(4.dp))
                Text("可选", fontSize = AppType.Caption, color = scheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(4.dp))
        SettingsTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            readOnly = readOnly,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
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
            Icon(Icons.Outlined.Api, null, tint = scheme.primary, modifier = Modifier.size(AppIcon.Sm))
            Spacer(Modifier.width(4.dp))
            Text("站源类型", fontSize = AppType.BodySmall, fontWeight = FontWeight.Medium, color = scheme.onSurface)
        }
        Spacer(Modifier.height(4.dp))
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
                        .clip(RoundedCornerShape(AppRadius.Md))
                        .background(if (active) scheme.primary else scheme.onSurface.copy(alpha = 0.05f))
                        .border(
                            AppStroke,
                            if (active) scheme.primary else scheme.outlineVariant.copy(alpha = AppAlpha.BorderStrong),
                            RoundedCornerShape(AppRadius.Md),
                        )
                        .clickable { onSelect(value) }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title,
                        fontSize = AppType.Title,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) scheme.onPrimary else scheme.onSurface,
                    )
                    Text(
                        desc,
                        fontSize = AppType.Caption,
                        color = if (active) scheme.onPrimary.copy(alpha = 0.8f) else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
