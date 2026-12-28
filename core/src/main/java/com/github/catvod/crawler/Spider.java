package com.github.catvod.crawler;

import android.content.Context;

import com.github.catvod.net.OkHttp;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import okhttp3.Call;
import okhttp3.Dns;
import okhttp3.OkHttpClient;

public class Spider {

    public static JSONObject empty = new JSONObject();
    public String siteKey;

    protected static Context mContext;

    public void init(Context context) {
        mContext = context;
    }

    public void init(Context context, String extend) {
        init(context);
    }

    public void initApi(SpiderApi api) {
    }

    /**
     * 首页数据内容
     *
     * @param filter 是否开启筛选
     * @return
     */
    public String homeContent(boolean filter) {
        return "";
    }

    /**
     * 首页最近更新数据 如果上面的homeContent中不包含首页最近更新视频的数据 可以使用这个接口返回
     *
     * @return
     */
    public String homeVideoContent() {
        return "";
    }

    /**
     * 分类数据
     *
     * @param tid
     * @param pg
     * @param filter
     * @param extend
     * @return
     */
    public String categoryContent(String tid, String pg, boolean filter, HashMap<String, String> extend) {
        return "";
    }

    /**
     * 详情数据
     *
     * @param ids
     * @return
     */
    public String detailContent(List<String> ids) {
        return "";
    }

    /**
     * 搜索数据内容
     *
     * @param key
     * @param quick
     * @return
     */
    public String searchContent(String key, boolean quick) {
        return "";
    }

    public String searchContent(String key, boolean quick, String pg) {
        return searchContent(key, quick);
    }

    /**
     * 播放信息
     *
     * @param flag
     * @param id
     * @return
     */
    public String playerContent(String flag, String id, List<String> vipFlags) {
        return "";
    }

    /**
     * webview解析时使用 可自定义判断当前加载的 url 是否是视频
     *
     * @param url
     * @return
     */
    public boolean isVideoFormat(String url) {
        return false;
    }

    /**
     * 是否手动检测webview中加载的url
     *
     * @return
     */
    public boolean manualVideoCheck() {
        return false;
    }

    public static Dns safeDns() {
        return OkHttp.dns();
    }

    public static OkHttpClient client() {
        return OkHttp.client();
    }

    /**
     * 取消请求tag
     */
    public void cancelByTag() {

    }

    /**
     * 只取消搜索发出的请求
     */
    public void cancelSearch() {

    }

    // ---- 搜索真取消登记表（审计批次D）----
    // 爬虫 searchContent 是同步阻塞调用，协程 cancel / 线程 interrupt 都掐不断
    // 里面正在等的 OkHttp 请求。SourceViewModel 在调 searchContent 前用
    // beginSearchScope(sourceKey) 标记当前线程，宿主网络层（py 的 self.net /
    // 旧 fetch）把在飞 Call 登记进来，暂停/超时按 sourceKey 真 cancel。
    // jar 爬虫自己发的请求没登记、掐不断，只能等它自己超时返回（见汇报）。
    private static final ThreadLocal<String> SEARCH_SCOPE = new ThreadLocal<>();
    private static final Map<String, Set<Call>> SEARCH_CALLS = new ConcurrentHashMap<>();

    /** 标记当前线程正在为 sourceKey 跑搜索，返回旧标记供恢复。 */
    public static String beginSearchScope(String sourceKey) {
        String previous = SEARCH_SCOPE.get();
        if (sourceKey == null || sourceKey.isEmpty()) SEARCH_SCOPE.remove();
        else SEARCH_SCOPE.set(sourceKey);
        return previous;
    }

    /** 当前线程的搜索作用域（不在搜索里返回 null）；py batch/map 的子线程靠它把作用域传下去。 */
    public static String currentSearchScope() {
        return SEARCH_SCOPE.get();
    }

    public static void endSearchScope(String previous) {
        if (previous == null) SEARCH_SCOPE.remove();
        else SEARCH_SCOPE.set(previous);
    }

    /** 宿主网络层发请求前登记；不在搜索作用域里则不登记、返回 false。 */
    public static boolean registerSearchCall(Call call) {
        String key = SEARCH_SCOPE.get();
        if (key == null || call == null) return false;
        SEARCH_CALLS.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet()).add(call);
        return true;
    }

    public static void unregisterSearchCall(Call call) {
        if (call == null) return;
        for (Set<Call> calls : SEARCH_CALLS.values()) calls.remove(call);
    }

    /** 掐断某个源搜索中登记的全部在飞请求，返回掐了几个。 */
    public static int cancelSearchCalls(String sourceKey) {
        if (sourceKey == null) return 0;
        Set<Call> calls = SEARCH_CALLS.remove(sourceKey);
        if (calls == null) return 0;
        int count = 0;
        for (Call call : calls) {
            try {
                call.cancel();
                count++;
            } catch (Throwable ignored) {
            }
        }
        return count;
    }

    /** 掐断全部源搜索中登记的在飞请求（暂停/换词/清空时用）。 */
    public static void cancelAllSearchCalls() {
        for (String key : SEARCH_CALLS.keySet()) cancelSearchCalls(key);
    }

    /**
     * 销毁
     */
    public void destroy() {}

    /**
     * 爬虫代理
     * @param params
     * @return
     */
    public Object[] proxyLocal(Map< String, String > params) {
        return null;
    }

    public Object[] proxy(Map<String, String> params) {
        return proxyLocal(params);
    }

    public String action(String action) {
        return null;
    }

    /** Optional source extension protocol; old jars need not implement it. */
    public String callExtension(String method, Map<String, Object> args) throws Exception {
        java.lang.reflect.Method target;
        Object result;
        if ("comment".equals(method) || "commentContent".equals(method)) {
            try {
                target = getClass().getMethod(method, List.class, String.class);
                result = target.invoke(this, args.get("ids"), String.valueOf(args.get("pg")));
            } catch (NoSuchMethodException missing) {
                try {
                    target = getClass().getMethod(method, List.class);
                    result = target.invoke(this, args.get("ids"));
                } catch (NoSuchMethodException noSingleIds) {
                    target = getClass().getMethod(method, Map.class);
                    result = target.invoke(this, args);
                }
            }
        } else {
            target = getClass().getMethod(method, Map.class);
            result = target.invoke(this, args);
        }
        if (result instanceof Map) return new JSONObject((Map<?, ?>) result).toString();
        return result == null ? null : result.toString();
    }
}
