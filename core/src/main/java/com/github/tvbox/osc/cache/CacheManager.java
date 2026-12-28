package com.github.tvbox.osc.cache;

import android.os.Looper;
import android.util.Log;

import com.github.tvbox.osc.data.AppDataManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Small key/value cache backed by Room.
 *
 * <p>Playback reads are served from memory: progress entries preload in the
 * background at startup, and save/delete update memory synchronously before
 * queueing the database write. This keeps the synchronous ProgressManager
 * interface off main-thread database access. One writer thread preserves
 * call order per key.
 *
 * <p>长会话边界（审计批次D）：内存层是 access-order LRU，上限
 * {@link #MAX_MEMORY_ENTRIES} 条，预载也只读这么多行进内存，不再把进度表
 * 全量行+blob 一次性读进来；脏标记按代次记账，写盘完成且期间没有更新的
 * 写就移除，不再只加不删地随会话无限增长。被淘汰/未预载到的进度在主线程
 * 读取时仍返回 null 并后台回填（与改前非预载键行为一致），下次进入即命中；
 * 上限取 4096 是因为进度值只是 Long，4096 条内存占用不足 1MB，正常用户
 * 的进度条数远到不了这个数，淘汰只兜极端长会话。
 */
public class CacheManager {
    private static final String TAG = "CacheManager";
    private static final String PROGRESS_PREFIX = "vod-progress:";
    private static final int MAX_MEMORY_ENTRIES = 4096;
    /** access-order LRU；所有访问都在 synchronized (MEMORY) 内。 */
    private static final LinkedHashMap<String, Object> MEMORY =
            new LinkedHashMap<>(256, 0.75f, true);
    /** key -> 最近一次 save/delete 的代次；写盘完成且代次未变才移除。 */
    private static final Map<String, Long> DIRTY = new HashMap<>();
    private static long dirtySeq;
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "cache-writer");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile boolean preloadQueued;

    private CacheManager() {
    }

    /** 调用方须持有 MEMORY 锁。超上限淘汰最久未访问的条目。 */
    private static void trimMemoryLocked() {
        Iterator<String> it = MEMORY.keySet().iterator();
        while (MEMORY.size() > MAX_MEMORY_ENTRIES && it.hasNext()) {
            it.next();
            it.remove();
        }
    }

    /** 记一次脏写，返回代次；写盘任务完成时凭代次判断能否清标记。 */
    private static long markDirty(String key) {
        synchronized (DIRTY) {
            long gen = ++dirtySeq;
            DIRTY.put(key, gen);
            return gen;
        }
    }

    private static void clearDirtyIfCurrent(String key, long gen) {
        synchronized (DIRTY) {
            Long current = DIRTY.get(key);
            if (current != null && current == gen) DIRTY.remove(key);
        }
    }

    private static boolean isDirty(String key) {
        synchronized (DIRTY) {
            return DIRTY.containsKey(key);
        }
    }

    public static void preloadProgressCache() {
        if (preloadQueued) return;
        preloadQueued = true;
        WRITER.execute(() -> {
            try {
                List<Cache> rows = AppDataManager.get().getCacheDao()
                        .getByPrefixLimit(PROGRESS_PREFIX, MAX_MEMORY_ENTRIES);
                if (rows == null) return;
                for (Cache row : rows) {
                    if (row == null || row.key == null || row.data == null) continue;
                    Object value = toObject(row.data);
                    if (value == null) continue;
                    // 预载排在写队列里：排在它前面的 save/delete 已落盘，
                    // 但内存里更新的值不能被预载的旧行盖掉，脏键直接跳过。
                    if (isDirty(row.key)) continue;
                    synchronized (MEMORY) {
                        MEMORY.putIfAbsent(row.key, value);
                        trimMemoryLocked();
                    }
                }
            } catch (Exception error) {
                Log.w(TAG, "Progress cache preload failed", error);
            }
        });
    }

    /** Wait for queued writes to land. Worker thread only; used before backup export/restore. */
    public static void flushWrites() {
        CountDownLatch done = new CountDownLatch(1);
        WRITER.execute(done::countDown);
        try {
            if (!done.await(5, TimeUnit.SECONDS)) Log.w(TAG, "Cache flush timed out");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    public static <T> void delete(String key, T body) {
        if (key == null) return;
        synchronized (MEMORY) {
            MEMORY.remove(key);
        }
        long gen = markDirty(key);
        WRITER.execute(() -> {
            try {
                Cache cache = new Cache();
                cache.key = key;
                cache.data = new byte[0];
                AppDataManager.get().getCacheDao().delete(cache);
            } catch (Exception error) {
                Log.w(TAG, "Cache delete failed", error);
            } finally {
                clearDirtyIfCurrent(key, gen);
            }
        });
    }

    public static <T> void save(String key, T body) {
        if (key == null) return;
        synchronized (MEMORY) {
            if (body == null) MEMORY.remove(key);
            else MEMORY.put(key, body);
            trimMemoryLocked();
        }
        long gen = markDirty(key);
        WRITER.execute(() -> {
            try {
                Cache cache = new Cache();
                cache.key = key;
                cache.data = toByteArray(body);
                AppDataManager.get().getCacheDao().save(cache);
            } catch (Exception error) {
                Log.w(TAG, "Cache save failed", error);
            } finally {
                clearDirtyIfCurrent(key, gen);
            }
        });
    }

    public static Object getCache(String key) {
        if (key == null) return null;
        synchronized (MEMORY) {
            Object memory = MEMORY.get(key);
            if (memory != null) return memory;
        }
        if (isDirty(key)) return null;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            WRITER.execute(() -> readIntoMemory(key));
            return null;
        }
        return readIntoMemory(key);
    }

    private static Object readIntoMemory(String key) {
        try {
            Cache cache = AppDataManager.get().getCacheDao().getCache(key);
            if (cache == null || cache.data == null) return null;
            Object value = toObject(cache.data);
            if (value == null) return null;
            if (isDirty(key)) {
                synchronized (MEMORY) {
                    return MEMORY.get(key);
                }
            }
            synchronized (MEMORY) {
                Object existing = MEMORY.putIfAbsent(key, value);
                trimMemoryLocked();
                return existing != null ? existing : value;
            }
        } catch (Exception error) {
            Log.w(TAG, "Cache read failed", error);
            return null;
        }
    }

    private static Object toObject(byte[] data) {
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(data))) {
            return input.readObject();
        } catch (Exception error) {
            Log.w(TAG, "Cache decode failed", error);
            return null;
        }
    }

    private static <T> byte[] toByteArray(T body) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
                output.writeObject(body);
                output.flush();
            }
            return bytes.toByteArray();
        } catch (Exception error) {
            Log.w(TAG, "Cache encode failed", error);
            return new byte[0];
        }
    }
}
