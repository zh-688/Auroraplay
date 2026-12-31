package com.github.catvod.utils;

import com.github.tvbox.osc.util.HostToast;

/** FongMi/catvod 宿主提示入口，jar 源调用时统一走拾光胶囊提示。 */
public final class Notify {
    private Notify() {
    }

    public static void show(String text) {
        HostToast.show(text, false);
    }

    public static void showLong(String text) {
        HostToast.show(text, true);
    }
}
