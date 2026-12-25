package com.github.tvbox.osc.mobile.bootstrap;

import android.content.Context;
import android.content.res.AssetManager;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 内嵌版：ui/media3/python/java/quickjs 全部随正式包一起发布，不再有外置插件的
 * 安装、验签与动态加载。保留这个类只是给既有调用点一个恒真答案。
 */
public final class CapabilityBootstrap {
    private static final Set<String> EMBEDDED = new LinkedHashSet<>();
    static {
        EMBEDDED.add("ui");
        EMBEDDED.add("media3");
        EMBEDDED.add("python");
        EMBEDDED.add("java");
        EMBEDDED.add("quickjs");
    }

    private CapabilityBootstrap() {}

    public static AssetManager assets() { return null; }
    public static synchronized int mountedAssetPackCount() { return 0; }
    public static synchronized boolean hasCapability(String id) { return true; }
    public static synchronized Set<String> installedCapabilities() { return new LinkedHashSet<>(EMBEDDED); }
    public static synchronized Set<String> extensionIds() { return Collections.emptySet(); }
    public static synchronized Map<String, String> pluginFailures() { return new LinkedHashMap<>(); }
    public static synchronized Map<String, String> nativeLoadWarnings() { return new LinkedHashMap<>(); }
    public static String libraryPath(String name) { return null; }
    public static synchronized void install(Context context) {}
    public static synchronized void mountAssets(Context context) {}
    static boolean rejectOptionalPlayer(String id, Throwable cause) { return false; }
}
