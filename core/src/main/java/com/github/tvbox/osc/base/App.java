package com.github.tvbox.osc.base;

import android.app.Activity;
import android.app.Application;

import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.cache.CacheManager;
import com.github.tvbox.osc.data.AppDataManager;
import com.github.tvbox.osc.server.ControlManager;
import com.github.tvbox.osc.util.AppManager;
import com.github.tvbox.osc.util.DiagnosticLogger;
import com.github.tvbox.osc.util.OkGoHelper;
import com.github.tvbox.osc.util.Prefs;
import com.github.tvbox.osc.util.Settings;
import com.github.catvod.crawler.JsLoader;

/**
 * @author pj567
 * @date :2020/12/17
 * @description:
 */
// minSdk 26 原生多 dex，不再需要 MultiDexApplication
public class App extends Application {
    private static App instance;

    public static String burl;
    private static String dashData;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        // 尽早安装崩溃日志兜底，确保初始化流程里出的问题也能被记录下来
        DiagnosticLogger.init(this);
        initParams();
        onPreferencesReady();
        // OkHttp 客户端懒建：冷启动不建，首次发请求/取图/播放时才建（见 OkGoHelper）
        OkGoHelper.init();
        // 初始化Web服务器
        ControlManager.init(this);
        //初始化数据库
        AppDataManager.init();
        // 后台预载播放进度缓存，起播取进度只读内存，不在主线程查库
        CacheManager.preloadProgressCache();
        // Runtimes initialize only when the user invokes their capability.
        onClientCreate();
    }

    // 各客户端模块在这里做自己的界面初始化
    protected void onClientCreate() {
    }

    /** Clients may start independent background work once Prefs is available. */
    protected void onPreferencesReady() {
    }

    private void initParams() {
        // 自有设置存储，须在任何 Prefs 读之前初始化
        Prefs.init(this);
        // 调试开关每次启动强制关；其余设置默认值（含内核 PLAY_TYPE=2、
        // 详细运行日志默认关）由注册表 Settings 给出，不再启动播种。
        Prefs.put(Settings.DEBUG_OPEN, false);
    }

    public static App getInstance() {
        return instance;
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        if (com.github.tvbox.osc.security.ExecutionGuard.available("quickjs")) JsLoader.destroy();
    }


    private volatile VodInfo vodInfo;
    public void setVodInfo(VodInfo vodinfo){
        this.vodInfo = vodinfo;
    }
    public VodInfo getVodInfo(){
        return this.vodInfo;
    }


    public Activity getCurrentActivity() {
        return AppManager.getInstance().currentActivity();
    }

    public void setDashData(String data) {
        dashData = data;
    }
    public String getDashData() {
        return dashData;
    }
}
