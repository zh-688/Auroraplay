package com.github.tvbox.osc.util;

import android.app.Activity;

import com.github.tvbox.osc.util.Prefs;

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
        int autoSize = getSubtitleTextAutoSize(activity);
        int subtitleConfigSize = Prefs.get(PrefsConfig.SUBTITLE_TEXT_SIZE, autoSize);
        return subtitleConfigSize;
    }

    public static void setTextSize(int size) {
        Prefs.put(PrefsConfig.SUBTITLE_TEXT_SIZE, size);
    }

    public static int getTimeDelay() {
        int subtitleConfigTimeDelay = Prefs.get(PrefsConfig.SUBTITLE_TIME_DELAY, 0);
        return subtitleConfigTimeDelay;
    }

    public static void setTimeDelay(int delay) {
        Prefs.put(PrefsConfig.SUBTITLE_TIME_DELAY, delay);
    }

    public static int getExoSubtitleScale() {
        return Prefs.get(PrefsConfig.SUBTITLE_EXO_SCALE, 100);
    }

    public static void setExoSubtitleScale(int scale) {
        Prefs.put(PrefsConfig.SUBTITLE_EXO_SCALE, scale);
    }

    public static float getExoSubtitlePosition() {
        return Prefs.get(PrefsConfig.SUBTITLE_EXO_POSITION, 0.0f);
    }

    public static void setExoSubtitlePosition(float position) {
        Prefs.put(PrefsConfig.SUBTITLE_EXO_POSITION, position);
    }

}
