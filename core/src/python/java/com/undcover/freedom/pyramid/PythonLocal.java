package com.undcover.freedom.pyramid;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * self.local: per-siteKey persistent JSON key/value store.
 * Values cross the bridge as JSON text; python side loads/dumps.
 *
 * <p>每个 spider 实例 bind 时都新建一个本类实例，同 siteKey 多实例
 * 并发是常态（搜索/播放/代理各一份）。旧实现构造时整表载入内存、
 * set 时整表覆盖写回：A 写 token、B 写 cookie，后写者用自己那份
 * 旧表把先写者的键抹掉；get 也读不到别人刚写的值。
 *
 * <p>现改为同文件全局锁 + 每次操作锁内重读文件再合并：内存不留
 * 权威副本，set/delete 只改自己那个键，其余键以文件现状为准；
 * get 同样重读，跨实例立刻可见。落盘走唯一 tmp + rename 原子
 * 替换，读者永远看到完整旧表或完整新表；rename 失败抛错，不再
 * 退回直接覆盖写（那会在崩溃/并发下截断文件）。锁只在本进程内
 * 有效——self.local 本就只有本 app 一个写者。
 */
public final class PythonLocal {

    /** 同一文件一把锁，跨实例共享；键为规范路径，条目数随 siteKey 数有界。 */
    private static final ConcurrentHashMap<String, Object> FILE_LOCKS =
            new ConcurrentHashMap<String, Object>();

    private final File file;
    private final Object lock;

    public PythonLocal(String siteKey, String baseDir) {
        File dir = new File(baseDir, "host-local");
        this.file = new File(dir, digest(siteKey == null ? "" : siteKey) + ".json");
        this.lock = lockFor(file);
    }

    static Object lockFor(File file) {
        String key;
        try {
            key = file.getCanonicalPath();
        } catch (IOException e) {
            key = file.getAbsolutePath();
        }
        Object existing = FILE_LOCKS.get(key);
        if (existing != null) return existing;
        Object created = new Object();
        Object raced = FILE_LOCKS.putIfAbsent(key, created);
        return raced != null ? raced : created;
    }

    public String get(String key) {
        synchronized (lock) {
            JSONObject data = load();
            return data.has(key) && !data.isNull(key) ? data.optString(key) : null;
        }
    }

    public void set(String key, String valueJson) throws Exception {
        synchronized (lock) {
            save(mergeSet(load(), key, valueJson));
        }
    }

    public void delete(String key) throws Exception {
        synchronized (lock) {
            save(mergeDelete(load(), key));
        }
    }

    /** 纯合并：只动目标键，其余键原样保留（写前重读的表为准）。 */
    static JSONObject mergeSet(JSONObject base, String key, String valueJson) throws Exception {
        base.put(key, valueJson);
        return base;
    }

    static JSONObject mergeDelete(JSONObject base, String key) {
        base.remove(key);
        return base;
    }

    /** 文件不存在/损坏按空表（与旧行为一致，损坏时下次写重建）。 */
    static JSONObject parse(String text) {
        try {
            return text == null || text.trim().isEmpty()
                    ? new JSONObject() : new JSONObject(text);
        } catch (Exception ignored) {
            return new JSONObject();
        }
    }

    private JSONObject load() {
        try {
            if (file.isFile()) {
                return parse(new String(Files.readAllBytes(file.toPath()),
                        StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
        }
        return new JSONObject();
    }

    private void save(JSONObject data) throws Exception {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        // 唯一 tmp：并发写者（锁外异常路径/跨进程）不共用一个 tmp 互相踩。
        File tmp = new File(file.getPath() + ".tmp." + UUID.randomUUID().toString());
        try {
            Files.write(tmp.toPath(), data.toString().getBytes(StandardCharsets.UTF_8));
            if (tmp.renameTo(file)) return;
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    private static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < 8; i++) out.append(String.format("%02x", hash[i]));
            return out.toString();
        } catch (Exception error) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
