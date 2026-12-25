package com.github.tvbox.osc.mobile.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.runtime.Composable

/** 设置 → 本地备份：导出 / 导入本机备份文件，执行逻辑在 BackupActions.kt。 */
@Composable
fun LocalBackupScreen(
    onBack: () -> Unit,
    onLocalBackup: () -> Unit,
    onLocalRestore: () -> Unit,
) {
    SettingsPage(
        title = "本地备份",
        onBack = onBack,
        intro = "把接口配置、收藏、播放历史和设置导出成一个备份文件，保存在本机或你选择的位置；换机或重装后用同一份文件恢复。",
    ) {
        SettingsGroup(title = "备份与恢复") {
            SettingsRow(
                icon = Icons.Rounded.Backup,
                iconColor = SettingsTint.Blue,
                title = "立即备份到本机",
                subtitle = "选择保存位置，导出备份文件",
                onClick = onLocalBackup,
            )
            SettingsRow(
                icon = Icons.Rounded.Restore,
                iconColor = SettingsTint.Green,
                title = "从备份恢复",
                subtitle = "选择备份文件，覆盖当前数据并重启",
                divider = false,
                onClick = onLocalRestore,
            )
        }
    }
}
