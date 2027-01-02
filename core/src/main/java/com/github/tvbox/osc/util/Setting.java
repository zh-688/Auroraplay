package com.github.tvbox.osc.util;

import java.util.ArrayList;
import java.util.List;

/**
 * 一个设置项的注册表描述：键名 + 类型 + 默认值 + 数值范围 + 重置组。
 * 全部设置项在 {@link Settings} 一处登记；读写走本类的带类型入口
 * {@code Settings.X.get()} / {@code Settings.X.put(value)}（内部仍落
 * {@link Prefs}），调用点不再写默认值、也不再直碰 Prefs 裸键，
 * 恢复默认按组删键（删后读到的就是这里的默认值）。
 *
 * 默认值允许为 null（stringOrNull / integerOrNull）：表示「没存过」与
 * 「存了默认值」语义不同，靠它做旧键播种判断，删键即回到未设状态。
 */
public final class Setting<T> {

    /** 重置组：各设置页的「恢复默认」按组删键；inResetAll 的组进「恢复全部设置默认」。 */
    public enum Group {
        PLAYBACK(true),
        SUBTITLE_STYLE(true),
        SUBTITLE_DELAY(true),
        SUBTITLE_OTHER(true),
        DANMAKU_STYLE(true),
        DANMAKU_DISPLAY(true),
        DANMAKU_EFFECTS(true),
        APPEARANCE(true),
        HOME_TOP(true),
        LIBRARY(true),
        BROWSE(true),
        CACHE(true),
        LOG(true),
        /** 壁纸自有恢复入口，恢复全部按旧承诺不动。 */
        WALLPAPER(false),
        /** 用户填的服务地址，类同接口，恢复全部不动。 */
        SERVICE(false),
        /** 网络配置（DoH），类同接口，恢复全部不动。 */
        NETWORK(false),
        /** 状态而非设置（上次页签、启动强制项），不进任何恢复。 */
        STATE(false);

        public final boolean inResetAll;

        Group(boolean inResetAll) {
            this.inResetAll = inResetAll;
        }
    }

    public final String key;
    public final Class<T> type;
    public final T defaultValue;
    public final Group group;
    /** 数值范围（含端点）；null 表示不限。读写时都夹到范围内。 */
    public final Double min;
    public final Double max;

    private Setting(String key, Class<T> type, T defaultValue, Group group, Double min, Double max) {
        this.key = key;
        this.type = type;
        this.defaultValue = defaultValue;
        this.group = group;
        this.min = min;
        this.max = max;
    }

    public static Setting<Boolean> bool(String key, boolean defaultValue, Group group) {
        return new Setting<>(key, Boolean.class, defaultValue, group, null, null);
    }

    public static Setting<Integer> integer(String key, int defaultValue, Group group) {
        return new Setting<>(key, Integer.class, defaultValue, group, null, null);
    }

    public static Setting<Integer> integer(String key, int defaultValue, int min, int max, Group group) {
        return new Setting<>(key, Integer.class, defaultValue, group, (double) min, (double) max);
    }

    /** 默认 null = 未设过（旧键播种判断用）。 */
    public static Setting<Integer> integerOrNull(String key, int min, int max, Group group) {
        return new Setting<>(key, Integer.class, null, group, (double) min, (double) max);
    }

    /** 默认 null = 未设过（旧键播种判断用），且无范围。 */
    public static Setting<Integer> integerOrNull(String key, Group group) {
        return new Setting<>(key, Integer.class, null, group, null, null);
    }

    public static Setting<Long> longNum(String key, long defaultValue, Group group) {
        return new Setting<>(key, Long.class, defaultValue, group, null, null);
    }

    public static Setting<Long> longNum(String key, long defaultValue, long min, long max, Group group) {
        return new Setting<>(key, Long.class, defaultValue, group, (double) min, (double) max);
    }

    public static Setting<Float> floatNum(String key, float defaultValue, Group group) {
        return new Setting<>(key, Float.class, defaultValue, group, null, null);
    }

    public static Setting<Float> floatNum(String key, float defaultValue, float min, float max, Group group) {
        return new Setting<>(key, Float.class, defaultValue, group, (double) min, (double) max);
    }

    public static Setting<String> string(String key, String defaultValue, Group group) {
        return new Setting<>(key, String.class, defaultValue, group, null, null);
    }

    /** 默认 null = 未设过（旧键播种判断用）。 */
    public static Setting<String> stringOrNull(String key, Group group) {
        return new Setting<>(key, String.class, null, group, null, null);
    }

    @SuppressWarnings("unchecked")
    public static Setting<List<String>> stringList(String key, Group group) {
        return new Setting<>(key, (Class<List<String>>) (Class<?>) List.class,
                new ArrayList<>(), group, null, null);
    }

    /** 带类型读：键名、默认值、范围只认注册表登记，与旧 Prefs.get(Setting) 完全一致。 */
    public T get() {
        return Prefs.get(this);
    }

    /** 带类型写：写入前按注册范围夹值，与旧 Prefs.put(Setting, value) 完全一致。 */
    public boolean put(T value) {
        return Prefs.put(this, value);
    }

    /** 删键回到未设状态（默认 null 的播种键靠它区分「没存过」）。 */
    public boolean delete() {
        return Prefs.delete(this);
    }

    /** 是否存过值（与读到默认值区分，播种判断用）。 */
    public boolean isSet() {
        return Prefs.contains(this);
    }

    /** 把数值夹进注册范围；非数值或无范围原样返回。 */
    @SuppressWarnings("unchecked")
    public T clamp(T value) {
        if (value == null || !(value instanceof Number)) return value;
        double v = ((Number) value).doubleValue();
        // NaN 与任何数比较都是假，Math.max/min 夹不住它，会一路传到滑杆/播放参数；
        // 无范围的浮点设置 Infinity 同理透传。坏值按注册表默认值
        // （无默认取下限）读回，与类型损坏回默认同一规则。
        if (Double.isNaN(v) || (Double.isInfinite(v) && min == null && max == null)) {
            v = defaultValue instanceof Number ? ((Number) defaultValue).doubleValue()
                    : (min != null ? min : 0.0);
        }
        if (min == null && max == null) {
            if (value instanceof Float) return (T) Float.valueOf((float) v);
            if (value instanceof Double) return (T) Double.valueOf(v);
            return value;
        }
        if (min != null) v = Math.max(min, v);
        if (max != null) v = Math.min(max, v);
        if (value instanceof Integer) return (T) Integer.valueOf((int) v);
        if (value instanceof Long) return (T) Long.valueOf((long) v);
        if (value instanceof Float) return (T) Float.valueOf((float) v);
        if (value instanceof Double) return (T) Double.valueOf(v);
        return value;
    }
}
