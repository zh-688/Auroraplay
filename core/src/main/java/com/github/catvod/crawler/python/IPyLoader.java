package com.github.catvod.crawler.python;

import com.github.catvod.crawler.Spider;

import java.util.Map;

public interface IPyLoader {
    void clear();
    void setConfig(String jsonStr);
    void setRecentPyKey(String key);
    Spider getSpider(String key, String cls, String ext);
    Object[] proxyInvoke(Map<String, String> params);
    Object[] proxyInvoke(Map<String, String> params, String key);
    /** 后台预热 Python 运行时（不创建任何 spider）；默认无操作。 */
    default void warmUp() {
    }
}
