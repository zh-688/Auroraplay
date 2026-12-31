package com.github.tvbox.osc.util;

import android.app.Activity;

public class SubtitleHelper {

    public static int getSubtitleTextAutoSize(Activity activity) {
        double screenSqrt = ScreenUtils.getSqrt(activity);
        int subtitleTextSize = 16;
        if (screenSqrt > 7.0 && screenSqrt <= 13.0) {
            subtitleTextSize = 24;
        } else if (screenSqrt > 13.0 && screenSqrt <= 50.0) {
            subtitleTextSize = 36;
        } else if (screenSqrt > 50.0) {
            subtitleTextSize = 46;
        }
        return subtitleTextSize;
    }

    public static int getTextSize(Activity activity) {
        // 注册表默认 null = 没设过，按屏幕尺寸自动
        Integer subtitleConfigSize = Prefs.get(Settings.SUBTITLE_TEXT_SIZE_LEGACY);
        return subtitleConfigSize != null ? subtitleConfigSize : getSubtitleTextAutoSize(activity);
    }

    public static void setTextSize(int size) {
        Prefs.put(Settings.SUBTITLE_TEXT_SIZE_LEGACY, size);
    }

    public static int getTimeDelay() {
        int subtitleConfigTimeDelay = Prefs.get(Settings.SUBTITLE_TIME_DELAY_LEGACY);
        return subtitleConfigTimeDelay;
    }

    public static void setTimeDelay(int delay) {
        Prefs.put(Settings.SUBTITLE_TIME_DELAY_LEGACY, delay);
    }

    public static int getExoSubtitleScale() {
        return Prefs.get(Settings.SUBTITLE_EXO_SCALE_LEGACY);
    }

    public static void setExoSubtitleScale(int scale) {
        Prefs.put(Settings.SUBTITLE_EXO_SCALE_LEGACY, scale);
    }

    public static float getExoSubtitlePosition() {
        return Prefs.get(Settings.SUBTITLE_EXO_POSITION_LEGACY);
    }

    public static void setExoSubtitlePosition(float position) {
        Prefs.put(Settings.SUBTITLE_EXO_POSITION_LEGACY, position);
    }

}
