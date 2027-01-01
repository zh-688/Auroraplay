package com.github.tvbox.osc.mobile.ui.settings

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import com.github.tvbox.osc.mobile.AppName

/** 新剪贴板接口（LocalClipboard）的纯文本读写，替代已弃用的 LocalClipboardManager。 */
internal suspend fun Clipboard.setPlainText(text: String) {
    setClipEntry(ClipEntry(ClipData.newPlainText(AppName, text)))
}

internal suspend fun Clipboard.plainText(): String? {
    val data = getClipEntry()?.clipData ?: return null
    if (data.itemCount == 0) return null
    return data.getItemAt(0).text?.toString()
}
