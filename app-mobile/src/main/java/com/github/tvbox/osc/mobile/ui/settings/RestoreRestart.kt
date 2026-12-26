package com.github.tvbox.osc.mobile.ui.settings

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.Context
import com.github.tvbox.osc.mobile.bootstrap.RestoreRestartActivity

fun restartAfterRestore(context: Context) {
    runCatching { RestoreRestartActivity.restart(context) }.onFailure {
        AppToast.show(context, "无法重新启动，请关闭应用后重新打开", long = true)
    }
}
