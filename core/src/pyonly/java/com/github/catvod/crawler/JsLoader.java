package com.github.catvod.crawler;

import java.util.Map;

/**
 * py-only 构建（-PpyOnly=true）的 JsLoader 空壳：js 站源在 ApiConfig
 * 解析时已被过滤，这里只兜底返回空 Spider。py 源的 self.js 桥
 * （PythonJs）不在此列，QuickJS 引擎照常打包。完整版用 src/main 真实现。
 */
public class JsLoader {

    public static final boolean PY_ONLY = true;

    public static void destroy() {
    }

    public synchronized void clear() {
    }

    public static void stopAll() {
    }

    public static void stopSearch() {
    }

    public static void stopSearch(String key) {
    }

    public synchronized Spider getSpider(String key, String api, String ext, String jar) {
        return new SpiderNull();
    }

    public Object[] proxyInvoke(Map<String, String> params) {
        return null;
    }
}
