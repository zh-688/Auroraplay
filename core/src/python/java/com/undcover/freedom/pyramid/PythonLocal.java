package com.undcover.freedom.pyramid;

import org.json.JSONObject;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;

/**
 * self.local: per-siteKey persistent JSON key/value store.
 * Values cross the bridge as JSON text; python side loads/dumps.
 */
public final class PythonLocal {

    private final File file;
    private JSONObject data;

    public PythonLocal(String siteKey, String baseDir) {
        File dir = new File(baseDir, "host-local");
        this.file = new File(dir, digest(siteKey == null ? "" : siteKey) + ".json");
        this.data = load();
    }

    public synchronized String get(String key) {
        return data.has(key) && !data.isNull(key) ? data.optString(key) : null;
    }

    public synchronized void set(String key, String valueJson) throws Exception {
        data.put(key, valueJson);
        save();
    }

    public synchronized void delete(String key) throws Exception {
        data.remove(key);
        save();
    }

    private JSONObject load() {
        try {
            if (file.isFile()) {
                String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                return new JSONObject(text);
            }
        } catch (Exception ignored) {
        }
        return new JSONObject();
    }

    private void save() throws Exception {
        File parent = file.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(file.getPath() + ".tmp");
        Files.write(tmp.toPath(), data.toString().getBytes(StandardCharsets.UTF_8));
        if (!tmp.renameTo(file)) {
            Files.write(file.toPath(), data.toString().getBytes(StandardCharsets.UTF_8));
            tmp.delete();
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
