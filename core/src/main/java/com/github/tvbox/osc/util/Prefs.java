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
 * 自有设置存储，替代停更的 Hawk+Conceal。
 * 底层一个 SharedPreferences 文件：基础类型原生存，集合与复杂值转 JSON 字符串存。
 * 同步读、apply 写；init 必须在任何 get/put 之前调用（App 启动、备份恢复后）。
 *
 * 设置项读写走注册表门面 {@code get(Setting)} / {@code put(Setting, value)}
 * （键名、类型、默认值、范围在 {@link Settings} 一处登记）；
 * 裸键 get/put 只留给数据键（接口/历史/动态拼键等，见 PrefsConfig、PrefsKeys）。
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
        Object raw = readTyped(current, key, defaultValue);
        if (raw == null) return defaultValue;
        try {
            Object value = convert(raw, defaultValue);
            return value == null ? defaultValue : (T) value;
        } catch (RuntimeException e) {
            return defaultValue;
        }
    }

    /**
     * 按默认值类型用类型化 getter 直读单键，不再 getAll() 拷贝全表。
     * 类型对不上时 getter 抛 ClassCastException，捕获后按旧 convert 语义回默认值；
     * 数字跨类型（存 int 读 long 等）依次试，集合/复杂值与字符串同走 getString。
     * 无默认值时依次试各类型，顺序不影响结果（一个键只存一种类型）。
     */
    private static Object readTyped(SharedPreferences current, String key, Object defaultValue) {
        try {
            if (defaultValue instanceof Boolean) return current.getBoolean(key, false);
            if (defaultValue instanceof Number) {
                try { return current.getInt(key, 0); } catch (ClassCastException ignored) { }
                try { return current.getLong(key, 0L); } catch (ClassCastException ignored) { }
                return current.getFloat(key, 0f);
            }
            if (defaultValue != null) {
                try { return current.getString(key, null); }
                catch (ClassCastException e) {
                    if (defaultValue instanceof Collection) return current.getStringSet(key, null);
                    throw e;
                }
            }
            try { return current.getString(key, null); } catch (ClassCastException ignored) { }
            try { return current.getBoolean(key, false); } catch (ClassCastException ignored) { }
            try { return current.getInt(key, 0); } catch (ClassCastException ignored) { }
            try { return current.getLong(key, 0L); } catch (ClassCastException ignored) { }
            try { return current.getFloat(key, 0f); } catch (ClassCastException ignored) { }
            return current.getStringSet(key, null);
        } catch (ClassCastException e) {
            return null;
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

    // ---- 注册表门面：默认值与范围只认 Settings 登记，调用点不再写 ----

    public static <T> T get(Setting<T> setting) {
        T fallback = setting.defaultValue;
        if (fallback instanceof Collection) {
            // 集合默认值每次给副本，调用方改返回值不污染注册表
            @SuppressWarnings("unchecked")
            T copy = (T) new ArrayList<>((Collection<?>) fallback);
            fallback = copy;
        }
        T value = get(setting.key, fallback);
        return setting.clamp(value == null ? fallback : value);
    }

    public static <T> boolean put(Setting<T> setting, T value) {
        return put(setting.key, setting.clamp(value));
    }

    public static boolean delete(Setting<?> setting) {
        return delete(setting.key);
    }

    public static boolean contains(Setting<?> setting) {
        return contains(setting.key);
    }

    /**
     * 按重置组恢复默认：删掉组内全部键，一次 apply。
     * 删后 {@code get(Setting)} 读到的就是注册表默认值；
     * 有内存状态缓存的包装层（PlaybackPrefs 等）删完还要刷新自己的状态。
     */
    public static void resetGroups(Setting.Group... groups) {
        SharedPreferences.Editor editor = prefs().edit();
        for (Setting<?> setting : Settings.all()) {
            for (Setting.Group group : groups) {
                if (setting.group == group) {
                    editor.remove(setting.key);
                    break;
                }
            }
        }
        editor.apply();
    }

    /** 恢复全部设置默认：注册表中 inResetAll 的组全删（壁纸/服务地址/网络/状态除外）。 */
    public static void resetAllSettings() {
        SharedPreferences.Editor editor = prefs().edit();
        for (Setting<?> setting : Settings.all()) {
            if (setting.group.inResetAll) editor.remove(setting.key);
        }
        editor.apply();
    }

    /** 集合值的落盘形态（带标记 JSON 字符串）：备份 DTO 读写列表键时用，与 put(List) 一致。 */
    public static String encodeListValue(List<String> value) {
        return JSON_PREFIX + GSON.toJson(value);
    }

    /** 底层值是集合形态时解出字符串列表，否则返回 null（备份校验类型用）。 */
    public static List<String> decodeListValue(Object raw) {
        if (raw instanceof String && ((String) raw).startsWith(JSON_PREFIX)) {
            return parseStringList(((String) raw).substring(JSON_PREFIX.length()));
        }
        if (raw instanceof Collection) {
            List<String> result = new ArrayList<>();
            for (Object item : (Collection<?>) raw) {
                if (!(item instanceof String)) return null;
                result.add((String) item);
            }
            return result;
        }
        return null;
    }

    /** 备份恢复等场景需要直接访问底层文件时使用。 */
    public static Map<String, ?> snapshot() {
        return prefs().getAll();
    }
}
