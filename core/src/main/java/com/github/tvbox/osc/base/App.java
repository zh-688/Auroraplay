package com.github.tvbox.osc.base;

import android.app.Activity;
import android.app.Application;

import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.cache.CacheManager;
import com.github.tvbox.osc.data.AppDataManager;
import com.github.tvbox.osc.server.ControlManager;
import com.github.tvbox.osc.util.AppManager;
import com.github.tvbox.osc.util.DiagnosticLogger;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.HawkGsonConverter;
import com.github.tvbox.osc.util.OkGoHelper;
import com.orhanobut.hawk.Hawk;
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

    /** Clients may start independent background work once Hawk is available. */
    protected void onPreferencesReady() {
    }

    private void initParams() {
        // Hawk
        // 自带转换器与 Gson 2.11+ 不兼容（集合读回全空），换 HawkGsonConverter
        Hawk.init(this).setConverter(new HawkGsonConverter()).build();
        Hawk.put(HawkConfig.DEBUG_OPEN, false);
        if (!Hawk.contains(HawkConfig.PLAY_TYPE)) {
            Hawk.put(HawkConfig.PLAY_TYPE, 2);
        } else if (Hawk.get(HawkConfig.PLAY_TYPE, 2) == 0) {
            Hawk.put(HawkConfig.PLAY_TYPE, 2);
        }
        // 详细运行日志默认关闭：排查爬虫源 / 接口问题时用户自己去「设置 → 日志与诊断」打开
        if (!Hawk.contains(HawkConfig.DIAGNOSTIC_LOG_VERBOSE)) Hawk.put(HawkConfig.DIAGNOSTIC_LOG_VERBOSE, false);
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
