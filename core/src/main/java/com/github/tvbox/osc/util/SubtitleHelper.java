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
        Integer subtitleConfigSize = Settings.SUBTITLE_TEXT_SIZE_LEGACY.get();
        return subtitleConfigSize != null ? subtitleConfigSize : getSubtitleTextAutoSize(activity);
    }

    public static void setTextSize(int size) {
        Settings.SUBTITLE_TEXT_SIZE_LEGACY.put(size);
    }

    public static int getTimeDelay() {
        int subtitleConfigTimeDelay = Settings.SUBTITLE_TIME_DELAY_LEGACY.get();
        return subtitleConfigTimeDelay;
    }

    public static void setTimeDelay(int delay) {
        Settings.SUBTITLE_TIME_DELAY_LEGACY.put(delay);
    }

    public static int getExoSubtitleScale() {
        return Settings.SUBTITLE_EXO_SCALE_LEGACY.get();
    }

    public static void setExoSubtitleScale(int scale) {
        Settings.SUBTITLE_EXO_SCALE_LEGACY.put(scale);
    }

    public static float getExoSubtitlePosition() {
        return Settings.SUBTITLE_EXO_POSITION_LEGACY.get();
    }

    public static void setExoSubtitlePosition(float position) {
        Settings.SUBTITLE_EXO_POSITION_LEGACY.put(position);
    }

}
