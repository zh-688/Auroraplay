package com.github.tvbox.osc.cache;

/**
 * 待删（存储批 2）：旧通用 key/value + Java 序列化 blob 机器已整体删除，
 * 播放进度改走类型化的 {@link ProgressStore} + playProgress 表。
 * 本文件只剩垫片保证旧引用不崩，随 Cache.java/CacheDao.java 一起
 * 在删除清单里等 apply 一次清掉；新代码不要再引用。
 *
 * @deprecated 用 {@link ProgressStore}
 */
@Deprecated
public class CacheManager {
    private CacheManager() {
    }

    public static void preloadProgressCache() {
        ProgressStore.preload();
    }

    public static void flushWrites() {
        ProgressStore.flushWrites();
    }

    public static <T> void save(String key, T body) {
        if (body instanceof Number) ProgressStore.save(key, ((Number) body).longValue());
        // 非数字值（旧字幕路径那种只写不读的）直接丢弃，不再落 blob。
    }

    public static Object getCache(String key) {
        long value = ProgressStore.get(key);
        return value > 0 ? value : null;
    }

    public static <T> void delete(String key, T body) {
        ProgressStore.save(key, 0L);
    }
}
