package com.github.tvbox.osc.cache;

import android.os.Looper;
import android.util.Log;

import com.github.tvbox.osc.data.AppDataManager;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 每集播放进度的内存层 + 异步落盘，底层是类型化的 playProgress 表。
 *
 * <p>替代旧 CacheManager：旧版是通用 key/value + Java 序列化 blob（227 行），
 * 实际只存进度 Long（字幕路径那处只写不读，已删）。现在值就是 long，
 * 表里是 INTEGER 列。语义保持不变：启动后台预载最新一批，起播取进度只读
 * 内存（主线程不查库），save 先更新内存再排队写盘，单写线程保序。
 *
 * <p>内存 access-order LRU 上限 {@link #MAX_MEMORY_ENTRIES} 条，预载也只读
 * 这么多；落盘表同样裁剪到这个数（启动预载时删最旧的），不再只增不删。
 * 被淘汰/未预载到的进度在主线程读取时返回 0 并后台回填，下次进入即命中。
 * 脏标记按代次记账，写盘完成且期间没有更新的写就移除。
 */
public class ProgressStore {
    private static final String TAG = "ProgressStore";
    private static final int MAX_MEMORY_ENTRIES = 4096;
    /** access-order LRU；所有访问都在 synchronized (MEMORY) 内。 */
    private static final LinkedHashMap<String, Long> MEMORY =
            new LinkedHashMap<>(256, 0.75f, true);
    /** key -> 最近一次 save 的代次；写盘完成且代次未变才移除。 */
    private static final Map<String, Long> DIRTY = new HashMap<>();
    /** key -> 尚未落盘的最新进度：内存层被淘汰后 get 也能读到，不回 0 丢续播。 */
    private static final Map<String, Long> DIRTY_VALUES = new HashMap<>();
    /** 主线程 get 未命中时已排队的回填读：同 key 不重复排队查库。 */
    private static final java.util.Set<String> PENDING_READS = new java.util.HashSet<>();
    private static long dirtySeq;
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "progress-writer");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile boolean preloadQueued;

    private ProgressStore() {
    }

    /** 调用方须持有 MEMORY 锁。超上限淘汰最久未访问的条目。 */
    private static void trimMemoryLocked() {
        Iterator<String> it = MEMORY.keySet().iterator();
        while (MEMORY.size() > MAX_MEMORY_ENTRIES && it.hasNext()) {
            it.next();
            it.remove();
        }
    }

    private static long markDirty(String key, long value) {
        synchronized (DIRTY) {
            long gen = ++dirtySeq;
            DIRTY.put(key, gen);
            DIRTY_VALUES.put(key, value);
            return gen;
        }
    }

    private static void clearDirtyIfCurrent(String key, long gen) {
        synchronized (DIRTY) {
            Long current = DIRTY.get(key);
            if (current != null && current == gen) {
                DIRTY.remove(key);
                DIRTY_VALUES.remove(key);
            }
        }
    }

    private static boolean isDirty(String key) {
        synchronized (DIRTY) {
            return DIRTY.containsKey(key);
        }
    }

    /** 未落盘的最新进度；不脏返回 null。 */
    private static Long dirtyValue(String key) {
        synchronized (DIRTY) {
            return DIRTY_VALUES.get(key);
        }
    }

    public static void preload() {
        if (preloadQueued) return;
        preloadQueued = true;
        WRITER.execute(() -> {
            try {
                PlayProgressDao dao = AppDataManager.get().getPlayProgressDao();
                dao.deleteBeyond(MAX_MEMORY_ENTRIES);
                List<PlayProgress> rows = dao.getRecent(MAX_MEMORY_ENTRIES);
                if (rows == null) return;
                for (PlayProgress row : rows) {
                    if (row == null || row.key == null) continue;
                    // 预载排在写队列里：排在它前面的 save 已落盘，
                    // 但内存里更新的值不能被预载的旧行盖掉，脏键直接跳过。
                    if (isDirty(row.key)) continue;
                    synchronized (MEMORY) {
                        MEMORY.putIfAbsent(row.key, row.positionMs);
                        trimMemoryLocked();
                    }
                }
            } catch (Exception error) {
                // 失败不占着已预载标记：下次 preload 调用还能重试，
                // 不然一次数据库抖动让整个进程都读不到预载进度。
                preloadQueued = false;
                Log.w(TAG, "Progress preload failed", error);
            }
        });
    }

    /** Wait for queued writes to land. Worker thread only; used before backup export/restore. */
    public static void flushWrites() {
        CountDownLatch done = new CountDownLatch(1);
        WRITER.execute(done::countDown);
        try {
            if (!done.await(5, TimeUnit.SECONDS)) Log.w(TAG, "Progress flush timed out");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    public static void save(String key, long positionMs) {
        if (key == null) return;
        long value = Math.max(0L, positionMs);
        synchronized (MEMORY) {
            MEMORY.put(key, value);
            trimMemoryLocked();
        }
        long gen = markDirty(key, value);
        WRITER.execute(() -> {
            try {
                PlayProgress row = new PlayProgress();
                row.key = key;
                row.positionMs = value;
                row.updateTime = System.currentTimeMillis();
                AppDataManager.get().getPlayProgressDao().save(row);
            } catch (Exception error) {
                Log.w(TAG, "Progress save failed", error);
            } finally {
                clearDirtyIfCurrent(key, gen);
            }
        });
    }

    /** 已保存进度（毫秒）；无记录/未预载到返回 0。 */
    public static long get(String key) {
        if (key == null) return 0L;
        synchronized (MEMORY) {
            Long memory = MEMORY.get(key);
            if (memory != null) return memory;
        }
        Long dirty = dirtyValue(key);
        if (dirty != null) return dirty;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            // 同 key 只排一次回填读：无记录的 key 每次 get 都排队查库的话，
            // 列表反复取进度会把单写线程队列塞满、拖慢真正的进度落盘。
            synchronized (PENDING_READS) {
                if (!PENDING_READS.add(key)) return 0L;
            }
            WRITER.execute(() -> {
                try {
                    readIntoMemory(key);
                } finally {
                    synchronized (PENDING_READS) {
                        PENDING_READS.remove(key);
                    }
                }
            });
            return 0L;
        }
        return readIntoMemory(key);
    }

    private static long readIntoMemory(String key) {
        try {
            PlayProgress row = AppDataManager.get().getPlayProgressDao().get(key);
            if (row == null) return 0L;
            Long dirty = dirtyValue(key);
            if (dirty != null) return dirty;
            synchronized (MEMORY) {
                Long existing = MEMORY.putIfAbsent(key, row.positionMs);
                trimMemoryLocked();
                return existing != null ? existing : row.positionMs;
            }
        } catch (Exception error) {
            Log.w(TAG, "Progress read failed", error);
            return 0L;
        }
    }
}
