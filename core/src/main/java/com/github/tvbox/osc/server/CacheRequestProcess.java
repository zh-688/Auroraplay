package com.github.tvbox.osc.server;

import android.text.TextUtils;

import com.github.tvbox.osc.util.Prefs;

import java.util.Map;


public class CacheRequestProcess implements RequestProcess {

    @Override
    public boolean isRequest(MiniHttpServer.Session session, String fileName) {
        return fileName != null && fileName.startsWith("/cache");
    }

    @Override
    public MiniHttpServer.Response doResponse(MiniHttpServer.Session session, String fileName, Map<String, String> params, Map<String, String> files) {
        if (params == null) params = session.getParms();
        if (files != null && !files.isEmpty()) params.putAll(files);
        String action = params.get("do");
        String key = params.get("key");
        if (TextUtils.isEmpty(key)) return RemoteServer.createPlainTextResponse(MiniHttpServer.Response.Status.OK, "");
        String cacheKey = getKey(params.get("rule"), key);
        if ("get".equals(action)) return RemoteServer.createPlainTextResponse(MiniHttpServer.Response.Status.OK, Prefs.get(cacheKey, ""));
        if ("set".equals(action)) {
            String value = params.get("value");
            Prefs.put(cacheKey, value == null ? "" : value);
        }
        if ("del".equals(action)) Prefs.delete(cacheKey);
        return RemoteServer.createPlainTextResponse(MiniHttpServer.Response.Status.OK, "OK");
    }

    private String getKey(String rule, String key) {
        return "cache_" + (TextUtils.isEmpty(rule) ? "" : rule + "_") + key;
    }
}
