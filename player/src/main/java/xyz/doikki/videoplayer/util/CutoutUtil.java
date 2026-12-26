package xyz.doikki.videoplayer.util;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Rect;
import android.view.DisplayCutout;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;

import java.util.List;

/**
 * 刘海屏工具。minSdk 29 后系统 DisplayCutout API（API 28+）恒可用，
 * 原华为/OPPO/vivo/小米的厂商反射探测（只在 Android 9 以下走）已删。
 */
public final class CutoutUtil {

    private CutoutUtil() {
    }

    /**
     * 是否为允许全屏界面显示内容到刘海区域的刘海屏机型（与AndroidManifest中配置对应）
     */
    public static boolean allowDisplayToCutout(Activity activity) {
        // 全屏界面默认会保留黑边，不允许显示内容到刘海区域
        Window window = activity.getWindow();
        WindowInsets windowInsets = window.getDecorView().getRootWindowInsets();
        if (windowInsets == null) {
            return false;
        }
        DisplayCutout displayCutout = windowInsets.getDisplayCutout();
        if (displayCutout == null) {
            return false;
        }
        List<Rect> boundingRects = displayCutout.getBoundingRects();
        return boundingRects.size() > 0;
    }

    /**
     * 适配刘海屏：允许或禁止内容显示到刘海区域
     */
    public static void adaptCutoutAboveAndroidP(Context context, boolean isAdapt) {
        Activity activity = PlayerUtils.scanForActivity(context);
        if (activity == null) return;
        WindowManager.LayoutParams lp = activity.getWindow().getAttributes();
        if (isAdapt) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        } else {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
        }
        activity.getWindow().setAttributes(lp);
    }

    /**
     * 适配刘海屏：允许或禁止内容显示到刘海区域
     */
    public static void adaptCutoutAboveAndroidP(Dialog dialog, boolean isAdapt) {
        WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
        if (isAdapt) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        } else {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
        }
        dialog.getWindow().setAttributes(lp);
    }
}
