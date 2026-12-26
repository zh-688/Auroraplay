package com.github.tvbox.osc.mobile.bootstrap;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Process;

import com.github.tvbox.osc.mobile.MainActivity;

public final class RestoreRestartActivity extends Activity {
    private static final String PROCESS_SUFFIX = ":restore_restart";
    private static final String EXTRA_PREVIOUS_PID = "previous_process_id";

    public static boolean isRestartProcess(Context context) {
        // minSdk 29，Application.getProcessName()（API 28+）恒可用，旧的进程列表与 /proc 回退已删
        String expected = context.getPackageName() + PROCESS_SUFFIX;
        return expected.equals(Application.getProcessName());
    }

    public static void restart(Context context) {
        Intent intent = new Intent(context, RestoreRestartActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_PREVIOUS_PID, Process.myPid());
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int previousPid = getIntent().getIntExtra(EXTRA_PREVIOUS_PID, -1);
        if (!isRestartProcess(this) || previousPid <= 0 || previousPid == Process.myPid()) {
            finish();
            return;
        }
        Process.killProcess(previousPid);
        Intent intent = new Intent(this, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
        Process.killProcess(Process.myPid());
    }
}
