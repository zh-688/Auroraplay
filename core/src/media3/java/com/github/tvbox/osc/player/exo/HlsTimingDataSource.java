package com.github.tvbox.osc.player.exo;

import android.net.Uri;

import androidx.annotation.Nullable;
import androidx.media3.common.C;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSpec;
import androidx.media3.datasource.TransferListener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.github.tvbox.osc.player.StartupTiming;

/**
 * HLS 起播计时旁路数据源：只观察、不改写。清单请求标记首清单/清单体并
 * tee 一份正文做 CODECS 分类注记（上限 512KB，超限放弃分类）；分片请求
 * 标记分片请求/首分片并累计首数据字节。无后缀清单靠正文头 #EXTM3U 探明，
 * 探头只看已读到的字节、不额外预读，不拖慢首分片。
 */
final class HlsTimingDataSource implements DataSource {

    private static final int MAX_TEE_BYTES = 512 * 1024;

    static final class Factory implements DataSource.Factory {
        private final DataSource.Factory upstream;

        Factory(DataSource.Factory upstream) {
            this.upstream = upstream;
        }

        @Override
        public DataSource createDataSource() {
            return new HlsTimingDataSource(upstream.createDataSource());
        }
    }

    private final DataSource upstream;
    private boolean manifestRequest;
    private boolean sniffed;
    private ByteArrayOutputStream tee;

    private HlsTimingDataSource(DataSource upstream) {
        this.upstream = upstream;
    }

    @Override
    public void addTransferListener(TransferListener transferListener) {
        upstream.addTransferListener(transferListener);
    }

    @Override
    public long open(DataSpec dataSpec) throws IOException {
        String url = dataSpec.uri.toString();
        boolean manifestUrl = isManifestUrl(url);
        // 清单已见过之后的 position=0 请求即分片请求入口（分片 URL 常无后缀）
        if (dataSpec.position == 0 && !manifestUrl
                && StartupTiming.hasStage(StartupTiming.Stage.MANIFEST_BODY)) {
            StartupTiming.mark(StartupTiming.Stage.SEGMENT_REQ);
            StartupTiming.countSegmentOpen();
        }
        long length = upstream.open(dataSpec);
        manifestRequest = manifestUrl || isHlsContentType(upstream.getResponseHeaders());
        sniffed = manifestRequest;
        if (manifestRequest) {
            StartupTiming.mark(StartupTiming.Stage.MANIFEST);
            tee = new ByteArrayOutputStream();
        } else if (StartupTiming.hasStage(StartupTiming.Stage.MANIFEST_BODY)) {
            StartupTiming.mark(StartupTiming.Stage.SEGMENT);
        }
        return length;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        int count = upstream.read(buffer, offset, length);
        if (count == C.RESULT_END_OF_INPUT) {
            finishManifest();
            return count;
        }
        if (count <= 0) return count;
        if (!sniffed) {
            sniffed = true;
            // 无后缀/类型不明的首份响应：正文头是 #EXTM3U 即清单
            if (!StartupTiming.hasStage(StartupTiming.Stage.MANIFEST)
                    && looksLikePlaylist(buffer, offset, count)) {
                manifestRequest = true;
                StartupTiming.mark(StartupTiming.Stage.MANIFEST);
                tee = new ByteArrayOutputStream();
            } else if (StartupTiming.hasStage(StartupTiming.Stage.MANIFEST_BODY)) {
                StartupTiming.mark(StartupTiming.Stage.SEGMENT);
            }
        }
        if (manifestRequest) {
            if (tee != null) {
                if (tee.size() + count <= MAX_TEE_BYTES) {
                    tee.write(buffer, offset, count);
                } else {
                    tee = null;
                    StartupTiming.setManifestNote("清单:过大未分类");
                }
            }
        } else {
            StartupTiming.addSegmentBytes(count);
        }
        return count;
    }

    private void finishManifest() {
        if (!manifestRequest) return;
        manifestRequest = false;
        StartupTiming.mark(StartupTiming.Stage.MANIFEST_BODY);
        if (tee != null) {
            String text = new String(tee.toByteArray(), StandardCharsets.UTF_8);
            StartupTiming.setManifestNote(HlsChunklessCodecs.classify(text)
                    + " 清单" + (tee.size() / 1024) + "KB");
            tee = null;
        }
    }

    @Nullable
    @Override
    public Uri getUri() {
        return upstream.getUri();
    }

    @Override
    public Map<String, List<String>> getResponseHeaders() {
        return upstream.getResponseHeaders();
    }

    @Override
    public void close() throws IOException {
        finishManifest();
        upstream.close();
    }

    private static boolean isManifestUrl(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        int query = lower.indexOf('?');
        String path = query >= 0 ? lower.substring(0, query) : lower;
        return path.endsWith(".m3u8") || path.endsWith(".m3u");
    }

    private static boolean isHlsContentType(Map<String, List<String>> headers) {
        if (headers == null) return false;
        for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
            if (!"Content-Type".equalsIgnoreCase(entry.getKey())) continue;
            for (String value : entry.getValue()) {
                String lower = value.toLowerCase(Locale.ROOT);
                if (lower.contains("mpegurl") || lower.contains("m3u8")) return true;
            }
        }
        return false;
    }

    private static boolean looksLikePlaylist(byte[] buffer, int offset, int count) {
        int i = offset;
        int end = offset + count;
        // 跳过 UTF-8 BOM 与空白
        if (count >= 3 && (buffer[i] & 0xFF) == 0xEF && (buffer[i + 1] & 0xFF) == 0xBB
                && (buffer[i + 2] & 0xFF) == 0xBF) i += 3;
        while (i < end && (buffer[i] == ' ' || buffer[i] == '\n' || buffer[i] == '\r'
                || buffer[i] == '\t')) i++;
        String magic = "#EXTM3U";
        if (end - i < magic.length()) return false;
        for (int j = 0; j < magic.length(); j++) {
            if (buffer[i + j] != (byte) magic.charAt(j)) return false;
        }
        return true;
    }
}
