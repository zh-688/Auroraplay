package com.github.catvod.crawler;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import dalvik.system.DexClassLoader;

/**
 * py-only 构建（-PpyOnly=true）的 JarLoader 空壳：不装 jar、不下载，
 * jar 站源在 ApiConfig 解析时已被过滤，这里只兜底返回空 Spider，
 * 保证与完整版同签名、调用方零改动。完整版用 src/main 的真实现。
 */
public class JarLoader {

    public static final boolean PY_ONLY = true;

    public boolean load(String cache) {
        return false;
    }

    public void setRecentJarKey(String key) {
    }

    public void clear() {
    }

    public void parseJar(String key, String jar) {
    }

    public DexClassLoader dex(String jar) {
        return null;
    }

    public Spider getSpider(String key, String api, String ext, String jar) {
        return new SpiderNull();
    }

    public void searchDanmuUi(String name, String episode, boolean longClick) {
    }

    public boolean hasDanmuSearchUi() {
        return false;
    }

    public JSONObject jsonExt(String key, LinkedHashMap<String, String> jxs, String url) {
        return null;
    }

    public JSONObject jsonExtMix(String flag, String key, String name, LinkedHashMap<String, HashMap<String, String>> jxs, String url) {
        return null;
    }

    public Object[] proxyInvoke(Map<String, String> params) {
        return null;
    }
}
