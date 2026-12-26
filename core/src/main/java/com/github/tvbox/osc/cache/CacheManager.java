package com.github.tvbox.osc.cache;

import android.os.Looper;
import android.util.Log;

import com.github.tvbox.osc.data.AppDataManager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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
 */
public class CacheManager {
    private static final String TAG = "CacheManager";
    private static final String PROGRESS_PREFIX = "vod-progress:";
    private static final ConcurrentHashMap<String, Object> MEMORY = new ConcurrentHashMap<>();
    private static final Set<String> DIRTY = new HashSet<>();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "cache-writer");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile boolean preloadQueued;

    private CacheManager() {
    }

    public static void preloadProgressCache() {
        if (preloadQueued) return;
        preloadQueued = true;
        WRITER.execute(() -> {
            try {
                List<Cache> rows = AppDataManager.get().getCacheDao().getByPrefix(PROGRESS_PREFIX);
                if (rows == null) return;
                for (Cache row : rows) {
                    if (row == null || row.key == null || row.data == null) continue;
                    Object value = toObject(row.data);
                    if (value == null) continue;
                    synchronized (DIRTY) {
                        if (!DIRTY.contains(row.key)) MEMORY.putIfAbsent(row.key, value);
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
        synchronized (DIRTY) {
            MEMORY.remove(key);
            DIRTY.add(key);
        }
        WRITER.execute(() -> {
            try {
                Cache cache = new Cache();
                cache.key = key;
                cache.data = new byte[0];
                AppDataManager.get().getCacheDao().delete(cache);
            } catch (Exception error) {
                Log.w(TAG, "Cache delete failed", error);
            }
        });
    }

    public static <T> void save(String key, T body) {
        if (key == null) return;
        synchronized (DIRTY) {
            if (body == null) MEMORY.remove(key);
            else MEMORY.put(key, body);
            DIRTY.add(key);
        }
        WRITER.execute(() -> {
            try {
                Cache cache = new Cache();
                cache.key = key;
                cache.data = toByteArray(body);
                AppDataManager.get().getCacheDao().save(cache);
            } catch (Exception error) {
                Log.w(TAG, "Cache save failed", error);
            }
        });
    }

    public static Object getCache(String key) {
        if (key == null) return null;
        Object memory = MEMORY.get(key);
        if (memory != null) return memory;
        synchronized (DIRTY) {
            if (DIRTY.contains(key)) return null;
        }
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
            synchronized (DIRTY) {
                if (DIRTY.contains(key)) return MEMORY.get(key);
                Object existing = MEMORY.putIfAbsent(key, value);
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
