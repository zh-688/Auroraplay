package com.github.catvod.crawler;

import com.github.catvod.crawler.python.IPyLoader;

import java.util.Map;

/**
 * 无 py 构建（-PnoPy=true，曙光）的 pyLoader 空壳：py 站源已在
 * ApiConfig 解析时过滤，这里只兜底返回空 Spider，不启动任何 Python。
 * 完整版/极光用 src/python 真实现。
 */
public class pyLoader implements IPyLoader {
    public static final boolean NO_PY = true;

    @Override
    public void clear() {
    }

    @Override
    public void setConfig(String jsonStr) {
    }

    @Override
    public void setRecentPyKey(String key) {
    }

    @Override
    public Spider getSpider(String key, String cls, String ext) {
        return new SpiderNull();
    }

    @Override
    public Object[] proxyInvoke(Map<String, String> params) {
        return null;
    }

    @Override
    public Object[] proxyInvoke(Map<String, String> params, String key) {
        return null;
    }
}
