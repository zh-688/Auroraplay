package com.github.tvbox.osc.util;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 自有设置存储，替代停更的 Prefs+Conceal。
 * 底层一个 SharedPreferences 文件：基础类型原生存，集合与复杂值转 JSON 字符串存。
 * 同步读、apply 写；init 必须在任何 get/put 之前调用（App 启动、备份恢复后）。
 */
public final class Prefs {

    public static final String NAME = "prefs";
    private static final String JSON_PREFIX = "\u0001json:";
    private static final Gson GSON = new Gson();

    private static volatile SharedPreferences preferences;

    private Prefs() {
    }

    public static void init(Context context) {
        preferences = context.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    private static SharedPreferences prefs() {
        SharedPreferences current = preferences;
        if (current == null) throw new IllegalStateException("Prefs.init 未调用");
        return current;
    }

    public static boolean contains(String key) {
        return prefs().contains(key);
    }

    public static boolean delete(String key) {
        prefs().edit().remove(key).apply();
        return true;
    }

    public static boolean put(String key, Object value) {
        SharedPreferences.Editor editor = prefs().edit();
        if (value == null) {
            editor.remove(key);
        } else if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else if (value instanceof Double) {
            editor.putFloat(key, ((Double) value).floatValue());
        } else if (value instanceof String) {
            editor.putString(key, (String) value);
        } else {
            editor.putString(key, JSON_PREFIX + GSON.toJson(value));
        }
        editor.apply();
        return true;
    }

    public static <T> T get(String key) {
        return get(key, null);
    }

    @SuppressWarnings("unchecked")
    public static <T> T get(String key, T defaultValue) {
        SharedPreferences current = prefs();
        if (!current.contains(key)) return defaultValue;
        Object raw = current.getAll().get(key);
        if (raw == null) return defaultValue;
        try {
            Object value = convert(raw, defaultValue);
            return value == null ? defaultValue : (T) value;
        } catch (RuntimeException e) {
            return defaultValue;
        }
    }

    private static Object convert(Object raw, Object defaultValue) {
        if (raw instanceof String && ((String) raw).startsWith(JSON_PREFIX)) {
            String json = ((String) raw).substring(JSON_PREFIX.length());
            if (defaultValue instanceof Collection) return parseStringList(json);
            if (defaultValue == null) {
                JsonElement parsed = JsonParser.parseString(json);
                return parsed.isJsonArray() ? parseStringList(json) : json;
            }
            return GSON.fromJson(json, defaultValue.getClass());
        }
        if (defaultValue == null) return raw;
        if (defaultValue instanceof Number && raw instanceof Number) {
            Number number = (Number) raw;
            if (defaultValue instanceof Integer) return number.intValue();
            if (defaultValue instanceof Long) return number.longValue();
            if (defaultValue instanceof Float) return number.floatValue();
            if (defaultValue instanceof Double) return number.doubleValue();
        }
        if (defaultValue instanceof Collection && raw instanceof Collection) {
            return new ArrayList<>((Collection<?>) raw);
        }
        return defaultValue.getClass().isInstance(raw) ? raw : null;
    }

    private static List<String> parseStringList(String json) {
        List<String> result = new ArrayList<>();
        JsonElement parsed = JsonParser.parseString(json);
        if (!parsed.isJsonArray()) return result;
        for (JsonElement item : parsed.getAsJsonArray()) {
            if (item.isJsonPrimitive()) result.add(item.getAsString());
        }
        return result;
    }

    /** 备份恢复等场景需要直接访问底层文件时使用。 */
    public static Map<String, ?> snapshot() {
        return prefs().getAll();
    }
}
