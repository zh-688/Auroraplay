package com.github.catvod;

import com.github.tvbox.osc.server.ControlManager;
import com.github.tvbox.osc.server.RemoteServer;

public class Proxy {

    private static int port = RemoteServer.serverPort;

    public static void set(int port) {
        Proxy.port = port;
    }

    public static int getPort() {
        // 本地服务按需启动：py/js/jar 首次取代理地址时才起，不占冷启动。
        try {
            ControlManager.get().getAddress(true);
        } catch (Throwable ignored) {
        }
        return port > 0 ? port : RemoteServer.serverPort;
    }

    public static String getUrl(boolean local) {
        return "http://" + (local ? "127.0.0.1" : getIp()) + ":" + getPort() + "/proxy";
    }

    private static String getIp() {
        try {
            return RemoteServer.getLocalIPAddress(com.github.tvbox.osc.base.App.getInstance());
        } catch (Throwable th) {
            return "127.0.0.1";
        }
    }
}
