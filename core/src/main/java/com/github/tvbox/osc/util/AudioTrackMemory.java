package com.github.tvbox.osc.util;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 音轨记忆
 */
public class AudioTrackMemory {
    private static AudioTrackMemory instance;
    private final SharedPreferences prefs;
    private static final String PREFS_NAME = "audio_track_prefs";
    private static final String KEY_GROUP_SUFFIX = "_group";
    private static final String KEY_TRACK_SUFFIX = "_track";

    private AudioTrackMemory(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
    public static synchronized AudioTrackMemory getInstance(Context context) {
        if (instance == null) {
            instance = new AudioTrackMemory(context);
        }
        return instance;
    }
    public void save(String playKey, int groupIndex, int trackIndex) {
        LOG.i("echo-AudioTrackMemory save playKey:"+playKey);
        playKey=playKey + "_exo";
        prefs.edit().putInt(playKey + KEY_GROUP_SUFFIX, groupIndex).putInt(playKey + KEY_TRACK_SUFFIX, trackIndex).apply();
    }
}