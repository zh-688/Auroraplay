package com.github.tvbox.osc.util;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.orhanobut.hawk.Converter;
import com.orhanobut.hawk.DataInfo;

import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hawk 自带 HawkConverter 用 {@code new TypeToken<List<T>>(){}} 捕获类型变量，
 * Gson 2.11 起直接抛 IllegalArgumentException，Hawk.get 吞掉后返回默认值，
 * 所有集合类数据（接口列表、搜索历史等）读回来全是空的。
 * 这里按 DataInfo 里存的元素类用 getParameterized 构造真实泛型类型，
 * 存储格式与 Hawk 原版完全一致，旧数据可直接读回。
 */
public final class HawkGsonConverter implements Converter {

    // DataInfo 字段是包级私有，只能反射读；proguard 已整包 keep hawk，字段名不变。
    private static final Field DATA_TYPE = field("dataType");
    private static final Field KEY_CLAZZ = field("keyClazz");
    private static final Field VALUE_CLAZZ = field("valueClazz");

    private final Gson gson = new Gson();

    private static Field field(String name) {
        try {
            Field field = DataInfo.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public <T> String toString(T value) {
        return gson.toJson(value);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T fromString(String value, DataInfo info) throws Exception {
        char dataType = DATA_TYPE.getChar(info);
        Class<?> keyClazz = (Class<?>) KEY_CLAZZ.get(info);
        Class<?> valueClazz = (Class<?>) VALUE_CLAZZ.get(info);
        if (keyClazz == null) keyClazz = Object.class;
        if (valueClazz == null) valueClazz = Object.class;
        Type target;
        switch (dataType) {
            case '1':
                target = TypeToken.getParameterized(List.class, valueClazz).getType();
                break;
            case '2':
                target = TypeToken.getParameterized(Map.class, keyClazz, valueClazz).getType();
                break;
            case '3':
                target = TypeToken.getParameterized(Set.class, valueClazz).getType();
                break;
            default:
                target = valueClazz;
                break;
        }
        Object result = gson.fromJson(value, target);
        // 与 Hawk 原版返回类型对齐：调用方按 ArrayList/HashMap/HashSet 接收。
        if (result instanceof List) return (T) new ArrayList<>((List<?>) result);
        if (result instanceof Map) return (T) new HashMap<>((Map<?, ?>) result);
        if (result instanceof Set) return (T) new HashSet<>((Set<?>) result);
        return (T) result;
    }
}
