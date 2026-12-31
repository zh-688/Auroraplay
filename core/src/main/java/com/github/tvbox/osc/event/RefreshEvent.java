package com.github.tvbox.osc.event;

import android.os.Handler;
import android.os.Looper;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * @author pj567
 * @date :2021/1/6
 * @description:
 */
public class RefreshEvent {
    public static final int TYPE_REFRESH = 0;
    public static final int TYPE_HISTORY_REFRESH = 1;
    public static final int TYPE_QUICK_SEARCH = 2;
    public static final int TYPE_QUICK_SEARCH_SELECT = 3;
    public static final int TYPE_QUICK_SEARCH_WORD = 4;
    public static final int TYPE_QUICK_SEARCH_WORD_CHANGE = 5;
    public static final int TYPE_SEARCH_RESULT = 6;
    public static final int TYPE_QUICK_SEARCH_RESULT = 7;
    public static final int TYPE_API_URL_CHANGE = 8;
    public static final int TYPE_SETTING_SEARCH_TV = 11;
    public static final int TYPE_SUBTITLE_SIZE_CHANGE = 12;
    public static final int TYPE_FILTER_CHANGE = 13;
    public static final int TYPE_HOME_SOURCE_CHANGE = 15;
    public static final int TYPE_SET_DANMU_SETTINGS = 18;
    public static final int TYPE_DANMU_REFRESH = 19;
    public static final int TYPE_PLAY_QUALITY = 20;
    public int type;
    public Object obj;

    public RefreshEvent(int type) {
        this.type = type;
    }

    public RefreshEvent(int type, Object obj) {
        this.type = type;
        this.obj = obj;
    }

    // EventBus 删除后的直连分发（第4批）：全仓只剩弹幕刷新一个订阅者
    // （PlayerSession），发布方只有 RemoteServer 的 /action?do=refresh。
    // 语义对齐原 @Subscribe(ThreadMode.MAIN)：主线程发布同步回调，
    // 其他线程（NanoHTTPD 工作线程）投递到主线程。类名/字段/常量不变，
    // 宿主面（event 包类名+public 接口 keep）不缩水。
    public interface Listener {
        void onRefreshEvent(RefreshEvent event);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static void register(Listener listener) {
        if (listener != null && !LISTENERS.contains(listener)) LISTENERS.add(listener);
    }

    public static void unregister(Listener listener) {
        LISTENERS.remove(listener);
    }

    public static void post(RefreshEvent event) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            dispatch(event);
        } else {
            MAIN.post(() -> dispatch(event));
        }
    }

    private static void dispatch(RefreshEvent event) {
        for (Listener listener : LISTENERS) listener.onRefreshEvent(event);
    }
}
