package xyz.doikki.videoplayer.player;

import android.os.SystemClock;
import android.util.Log;

import java.util.EnumMap;

/**
 * 起播分段计时（移植紫映）：进详情→详情请求→详情返回→取流请求→地址解析→
 * 首清单→首分片→轨道→就绪→首帧。只记时间戳，常开无感；每段写入播放事件
 * 流水（诊断报告可见）并打 logcat（tag startup-timing），播放参数 OSD
 * 「起播」行可开。每次进详情/切集重新 begin，mark 只记首次到达。
 */
public final class StartupTiming {

    public enum Stage {
        ENTER("进详情"),
        DETAIL_REQ("详情请求"),
        DETAIL_RESP("详情返回"),
        PLAYER_REQ("取流请求"),
        PARSE_DONE("地址解析"),
        PREPARE("准备"),
        MANIFEST("首清单"),
        MANIFEST_BODY("清单体"),
        SEGMENT_REQ("分片请求"),
        SEGMENT("首分片"),
        SEGMENT_DATA("首数据"),
        TRACKS("轨道"),
        READY("就绪"),
        FIRST_FRAME("首帧");

        final String label;

        Stage(String label) {
            this.label = label;
        }
    }

    private static final EnumMap<Stage, Long> TIMES = new EnumMap<>(Stage.class);
    private static volatile long startedAtMs = -1;
    private static volatile boolean segmentBytesFrozen;
    private static volatile boolean segmentDataMarked;
    private static long segmentBytes;
    private static long segmentBytesAtTracks = -1;
    private static String manifestNote;
    private static int segmentOpens;

    private StartupTiming() {
    }

    public static synchronized void begin(String reason) {
        TIMES.clear();
        segmentBytes = 0;
        segmentBytesAtTracks = -1;
        segmentBytesFrozen = false;
        segmentDataMarked = false;
        manifestNote = null;
        segmentOpens = 0;
        startedAtMs = SystemClock.elapsedRealtime();
        TIMES.put(Stage.ENTER, startedAtMs);
        Log.i("startup-timing", "begin reason=" + reason);
    }

    public static synchronized void mark(Stage stage) {
        if (startedAtMs < 0 || stage == null || TIMES.containsKey(stage)) return;
        long now = SystemClock.elapsedRealtime();
        TIMES.put(stage, now);
        if (stage == Stage.SEGMENT_DATA) segmentDataMarked = true;
        if (stage == Stage.TRACKS) {
            segmentBytesAtTracks = segmentBytes;
            segmentBytesFrozen = true;
        }
        Log.i("startup-timing", "stage=" + stage.label + " elapsed=" + (now - startedAtMs) + "ms");
        if (stage == Stage.FIRST_FRAME) {
            String summary = summaryLocked();
            Log.i("startup-timing", "summary " + summary);
            PlaybackEventLog.log("起播 " + summary);
        }
    }

    /** 前景分片读字节累计（清单不计），轨道后冻结。热路径无锁短路。 */
    public static void addSegmentBytes(int count) {
        if (count <= 0 || startedAtMs < 0 || segmentBytesFrozen) return;
        synchronized (StartupTiming.class) {
            if (startedAtMs < 0 || segmentBytesAtTracks >= 0) return;
            segmentBytes += count;
            if (!segmentDataMarked) mark(Stage.SEGMENT_DATA);
        }
    }

    /** 清单分类注记，只记首份（master），variant 不覆盖。 */
    public static synchronized void setManifestNote(String note) {
        if (startedAtMs < 0 || note == null || note.isEmpty() || manifestNote != null) return;
        manifestNote = note;
        Log.i("startup-timing", "manifest " + note);
    }

    public static synchronized void countSegmentOpen() {
        if (startedAtMs >= 0 && !TIMES.containsKey(Stage.FIRST_FRAME)) segmentOpens++;
    }

    public static synchronized boolean hasFirstFrame() {
        return TIMES.containsKey(Stage.FIRST_FRAME);
    }

    public static synchronized boolean hasStage(Stage stage) {
        return stage != null && TIMES.containsKey(stage);
    }

    /** OSD 用：各段累计与段间增量，如 进详情0 详情请求120(+120) … 首帧1800(+300)。 */
    public static synchronized String summary() {
        return startedAtMs < 0 ? "" : summaryLocked();
    }

    private static String summaryLocked() {
        StringBuilder builder = new StringBuilder();
        long previous = 0;
        for (Stage stage : Stage.values()) {
            Long time = TIMES.get(stage);
            if (time == null) continue;
            long elapsed = Math.max(0, time - startedAtMs);
            if (builder.length() > 0) builder.append(' ');
            builder.append(stage.label).append(elapsed);
            if (previous > 0 || stage != Stage.ENTER) {
                builder.append("(+").append(Math.max(0, elapsed - previous)).append(')');
            }
            if (stage == Stage.TRACKS && segmentBytesAtTracks >= 0) {
                builder.append(" 已下").append(segmentBytesAtTracks / 1024).append("KB");
            }
            previous = Math.max(previous, elapsed);
        }
        if (manifestNote != null) builder.append(' ').append(manifestNote);
        if (segmentOpens > 0) builder.append(" 分片open=").append(segmentOpens);
        return builder.toString();
    }
}
