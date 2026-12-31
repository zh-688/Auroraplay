package com.github.tvbox.osc.util;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.github.tvbox.osc.base.App;

/** 宿主提示桥：jar/py/js 宿主入口统一转到应用胶囊提示，未注册时兜底系统 Toast。 */
public final class HostToast {
    public interface ShowHandler {
        void show(Context context, CharSequence text, boolean longDuration);
    }

    private static volatile ShowHandler handler;

    private HostToast() {
    }

    public static void register(ShowHandler value) {
        handler = value;
    }

    public static void show(CharSequence text) {
        show(text, false);
    }

    public static void show(CharSequence text, boolean longDuration) {
        if (text == null || text.length() == 0) return;
        Context context = App.getInstance();
        if (context == null) return;
        ShowHandler current = handler;
        if (current != null) {
            current.show(context, text, longDuration);
            return;
        }
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(context, text,
                        longDuration ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show());
    }
}
