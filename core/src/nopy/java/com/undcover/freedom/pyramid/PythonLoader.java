package com.undcover.freedom.pyramid;

import android.app.Application;

/**
 * 无 py 构建（-PnoPy=true，曙光）的 PythonLoader 空壳：只保留
 * OnlineSubtitles 编译要用的签名，在线字幕入口在曙光已隐藏，
 * 这里永远返回空结果，不带 Chaquopy/Python 运行时。
 */
public class PythonLoader {
    private static final PythonLoader INSTANCE = new PythonLoader();

    public static PythonLoader getInstance() {
        return INSTANCE;
    }

    public String callSubtitleSource(Application app, String filePath, String method,
                                     String requestJson, String configJson) {
        return "{}";
    }
}
