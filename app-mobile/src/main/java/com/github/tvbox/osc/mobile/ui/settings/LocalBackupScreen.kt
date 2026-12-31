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
        intro = "把接口与站源、设置、历史收藏、主题壁纸导出成一个备份文件，保存在本机或你选择的位置；备份和恢复时都可以勾选分类，换机或重装后用同一份文件恢复。",
    ) {
        SettingsGroup(title = "备份与恢复") {
            SettingsRow(
                icon = Icons.Rounded.Backup,
                iconColor = SettingsTint.Blue,
                title = "立即备份到本机",
                subtitle = "勾选要备份的分类，再选择保存位置",
                onClick = onLocalBackup,
            )
            SettingsRow(
                icon = Icons.Rounded.Restore,
                iconColor = SettingsTint.Green,
                title = "从备份恢复",
                subtitle = "选择备份文件，勾选要恢复的分类并重启",
                divider = false,
                onClick = onLocalRestore,
            )
        }
    }
}
