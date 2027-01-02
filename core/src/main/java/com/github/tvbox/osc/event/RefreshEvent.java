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
    public static final int TYPE_DANMU_REFRESH = 19;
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
    // 其他线程（本地服务工作线程）投递到主线程。类名/字段/常量不变，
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
