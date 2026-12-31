package com.github.tvbox.osc.subtitle;

import android.net.Uri;
import androidx.media3.extractor.text.SubtitleParser;
import androidx.media3.extractor.text.webvtt.WebvttParser;
import com.github.tvbox.osc.subtitle.model.Subtitle;
import com.github.tvbox.osc.subtitle.model.Time;
import android.text.TextUtils;
import android.util.Base64;
import android.util.Log;

import com.github.tvbox.osc.subtitle.exception.FatalParsingException;
import com.github.tvbox.osc.subtitle.format.FormatASS;
import com.github.tvbox.osc.subtitle.format.FormatSRT;
import com.github.tvbox.osc.subtitle.format.FormatSTL;
import com.github.tvbox.osc.subtitle.format.TimedTextFileFormat;
import com.github.tvbox.osc.subtitle.model.TimedTextObject;
import com.github.tvbox.osc.subtitle.runtime.AppTaskExecutor;
import com.github.tvbox.osc.util.FileUtils;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.UnicodeReader;
import com.github.tvbox.osc.util.OkGoHelper;

import java.util.HashMap;
import java.util.Map;

import android.icu.text.CharsetDetector;
import android.icu.text.CharsetMatch;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.io.Reader;
import java.net.URLDecoder;

import okhttp3.Response;

/**
 * @author AveryZhong.
 */

public class SubtitleLoader {
    private static final String TAG = SubtitleLoader.class.getSimpleName();

    private SubtitleLoader() {
        throw new AssertionError("No instance for you.");
    }

    public static void loadSubtitle(final String path, final Callback callback) {
        if (TextUtils.isEmpty(path)) {
            return;
        }
        if (path.startsWith("http://")
                || path.startsWith("https://")) {
            loadFromRemoteAsync(path, callback);
        } else if (path.startsWith("data:")) {
            loadFromDataAsync(path, callback);
        } else {
            loadFromLocalAsync(path, callback);
        }
    }

    private static void loadFromDataAsync(final String dataPath, final Callback callback) {
        AppTaskExecutor.deskIO().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final SubtitleLoadSuccessResult result = loadFromData(dataPath);
                    if (callback != null) {
                        AppTaskExecutor.mainThread().execute(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(result);
                            }
                        });
                    }
                } catch (final Exception e) {
                    LOG.e("SubtitleLoader", e);
                    if (callback != null) {
                        AppTaskExecutor.mainThread().execute(new Runnable() {
                            @Override
                            public void run() {
                                callback.onError(e);
                            }
                        });
                    }
                }
            }
        });
    }

    private static void loadFromRemoteAsync(final String remoteSubtitlePath,
                                            final Callback callback) {
        AppTaskExecutor.deskIO().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final SubtitleLoadSuccessResult subtitleLoadSuccessResult = loadFromRemote(remoteSubtitlePath);
                    if (callback != null) {
                        AppTaskExecutor.mainThread().execute(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(subtitleLoadSuccessResult);
                            }
                        });
                    }

                } catch (final Exception e) {
                    LOG.e("SubtitleLoader", e);
                    if (callback != null) {
                        AppTaskExecutor.mainThread().execute(new Runnable() {
                            @Override
                            public void run() {
                                callback.onError(e);
                            }
                        });
                    }

                }
            }
        });
    }

    private static void loadFromLocalAsync(final String localSubtitlePath,
                                           final Callback callback) {
        AppTaskExecutor.deskIO().execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final SubtitleLoadSuccessResult subtitleLoadSuccessResult = loadFromLocal(localSubtitlePath);
                    if (callback != null) {
                        AppTaskExecutor.mainThread().execute(new Runnable() {
                            @Override
                            public void run() {
                                callback.onSuccess(subtitleLoadSuccessResult);
                            }
                        });
                    }

                } catch (final Exception e) {
                    LOG.e("SubtitleLoader", e);
                    if (callback != null) {
                        AppTaskExecutor.mainThread().execute(new Runnable() {
                            @Override
                            public void run() {
                                callback.onError(e);
                            }
                        });
                    }

                }
            }
        });
    }

    public SubtitleLoadSuccessResult loadSubtitle(String path) {
        if (TextUtils.isEmpty(path)) {
            return null;
        }
        try {
            if (path.startsWith("http://")
                    || path.startsWith("https://")) {
                return loadFromRemote(path);
            } else if (path.startsWith("data:")) {
                return loadFromData(path);
            } else {
                return loadFromLocal(path);
            }
        } catch (Exception e) {
            LOG.e("SubtitleLoader", e);
        }
        return null;
    }

    private static SubtitleLoadSuccessResult loadFromData(final String dataPath)
            throws IOException, FatalParsingException {
        int comma = dataPath.indexOf(',');
        if (comma < 0) throw new IOException("Invalid subtitle data URI");
        int fragment = dataPath.indexOf('#', comma + 1);
        String metadata = dataPath.substring(5, comma).toLowerCase();
        String encoded = dataPath.substring(comma + 1, fragment < 0 ? dataPath.length() : fragment);
        byte[] bytes;
        if (metadata.contains(";base64")) {
            bytes = Base64.decode(encoded, Base64.DEFAULT);
        } else {
            bytes = Uri.decode(encoded).getBytes("UTF-8");
        }
        String fileName = fragment < 0 ? "subtitle.ass" : Uri.decode(dataPath.substring(fragment + 1));
        if (!FileUtils.hasExtension(fileName)) {
            fileName += metadata.contains("vtt") ? ".vtt" : ".ass";
        }
        String content = new String(bytes, "UTF-8");
        SubtitleLoadSuccessResult result = new SubtitleLoadSuccessResult();
        result.timedTextObject = loadAndParse(bytes, fileName);
        result.fileName = fileName;
        result.content = content;
        result.subtitlePath = dataPath;
        return result;
    }

    private static SubtitleLoadSuccessResult loadFromRemote(final String remoteSubtitlePath)
            throws IOException, FatalParsingException, Exception {
        Log.d(TAG, "parseRemote: remoteSubtitlePath = " + remoteSubtitlePath);
        String referer = "";
        if (remoteSubtitlePath.contains("alicloud") || remoteSubtitlePath.contains("aliyundrive")) {
            referer = "https://www.aliyundrive.com/";
        } else if (remoteSubtitlePath.contains("assrt.net")) {
            referer = "https://secure.assrt.net/";
        }
        String ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/94.0.4606.54 Safari/537.36";
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", referer);
        headers.put("User-Agent", ua);
        Response response = OkGoHelper.executeGet(remoteSubtitlePath.split("#")[0], headers);
        byte[] bytes = com.github.catvod.net.OkHttp.readBytesCapped(response.body(), com.github.catvod.net.OkHttp.MAX_LARGE_BODY_BYTES);
        String content = new String(bytes, detectEncoding(bytes));
        String filename = "";
        String contentDispostion = response.header("content-disposition", "");
        String[] cd = contentDispostion.split(";");
        if (cd.length > 1) {
            String filenameInfo = cd[1];
            filenameInfo = filenameInfo.trim();
            if (filenameInfo.startsWith("filename=")) {
                filename = filenameInfo.replace("filename=", "");
                filename = filename.replace("\"", "");
            } else if (filenameInfo.startsWith("filename*=")) {
                filename = filenameInfo.substring(filenameInfo.lastIndexOf("''")+2);
            }
            filename = filename.trim();
            filename = URLDecoder.decode(filename);
        }
        String filePath = filename;
        if (filename == null || filename.length() < 1) {
            Uri uri = Uri.parse(remoteSubtitlePath);
            filePath = uri.getPath();
        }
        if (!filePath.contains(".") && remoteSubtitlePath.contains("#")) {
            filePath = remoteSubtitlePath.split("#")[1];
            filePath = URLDecoder.decode(filePath);
        }
        SubtitleLoadSuccessResult subtitleLoadSuccessResult = new SubtitleLoadSuccessResult();
        subtitleLoadSuccessResult.timedTextObject = loadAndParse(content.getBytes(StandardCharsets.UTF_8), filePath);
        subtitleLoadSuccessResult.fileName = filePath;
        subtitleLoadSuccessResult.content = content;
        subtitleLoadSuccessResult.subtitlePath = remoteSubtitlePath;
        return subtitleLoadSuccessResult;
    }

    private static SubtitleLoadSuccessResult loadFromLocal(final String localSubtitlePath)
            throws IOException, FatalParsingException {
        Log.d(TAG, "parseLocal: localSubtitlePath = " + localSubtitlePath);
        File file = new File(localSubtitlePath);
        if (!file.exists()) {
            Log.d(TAG, "parseLocal: localSubtitlePath = " + localSubtitlePath + " file not exsits");
            return null;
        }
        byte[] bytes = FileUtils.readSimple(file);
        String content = new String(bytes, detectEncoding(bytes));
        String filePath = file.getPath();
        SubtitleLoadSuccessResult subtitleLoadSuccessResult = new SubtitleLoadSuccessResult();
        subtitleLoadSuccessResult.timedTextObject = loadAndParse(content.getBytes(StandardCharsets.UTF_8), filePath);
        String fileName = filePath.substring(filePath.lastIndexOf("/") + 1);
        subtitleLoadSuccessResult.fileName = fileName;
        subtitleLoadSuccessResult.subtitlePath = localSubtitlePath;
        return subtitleLoadSuccessResult;
    }

    /**
     * 字幕编码探测（体积批：删 juniversalchardet，改系统 ICU，minSdk 35 恒可用）。
     * 顺序：BOM 先判（UTF-16 的字节也可能凑成合法 UTF-8，必须抢在前面）；
     * 严格 UTF-8 校验通过直接 UTF-8（纯 ASCII/短 UTF-8 字幕旧探测常给不出
     * 结果靠兜底，这里确定性命中，也防 ICU 把 UTF-8 中文误判成 GBK）；
     * 其余（GBK/Big5/Shift_JIS/EUC-KR/windows-125x 等）交 ICU CharsetDetector，
     * 探测失败/结果不支持时兜底 UTF-8，与旧行为一致。
     */
    private static String detectEncoding(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return "UTF-8";
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return "UTF-16LE";
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return "UTF-16BE";
        }
        if (isValidUtf8(bytes)) return "UTF-8";
        try {
            CharsetDetector detector = new CharsetDetector();
            detector.setText(bytes);
            CharsetMatch match = detector.detect();
            if (match != null && !TextUtils.isEmpty(match.getName())
                    && Charset.isSupported(match.getName())) {
                return match.getName();
            }
        } catch (RuntimeException e) {
            LOG.e("SubtitleLoader", e);
        }
        return "UTF-8";
    }

    private static boolean isValidUtf8(byte[] bytes) {
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes));
            return true;
        } catch (CharacterCodingException e) {
            return false;
        }
    }

    private static TimedTextObject loadAndParse(final byte[] bytes, final String filePath)
            throws IOException, FatalParsingException {
        String fileName = filePath.substring(filePath.lastIndexOf("/") + 1);
        String ext = "";
        if (fileName.lastIndexOf(".") > 0) {
            ext = fileName.substring(fileName.lastIndexOf("."));
        }
        Log.d(TAG, "parse: name = " + fileName + ", ext = " + ext);
        String header = new String(bytes, 0, Math.min(bytes.length, 9), StandardCharsets.UTF_8);
        if (".vtt".equalsIgnoreCase(ext) || header.startsWith("WEBVTT") || header.startsWith("\uFEFFWEBVTT")) {
            TimedTextObject result = new TimedTextObject();
            new WebvttParser().parse(bytes, SubtitleParser.OutputOptions.allCues(), group -> {
                StringBuilder text = new StringBuilder();
                for (androidx.media3.common.text.Cue cue : group.cues) {
                    if (TextUtils.isEmpty(cue.text)) continue;
                    if (text.length() > 0) text.append("<br />");
                    text.append(TextUtils.htmlEncode(cue.text.toString()));
                }
                if (text.length() == 0) return;
                Subtitle line = new Subtitle();
                line.start = new Time((int) (group.startTimeUs / 1000));
                line.end = new Time((int) (group.endTimeUs / 1000));
                line.content = text.toString();
                result.captions.put(line.start.mseconds, line);
            });
            result.built = true;
            return result;
        }
        // UnicodeReader 按 BOM 解码后统一转回 UTF-8 字节流给各格式解析器
        // （Android 默认字符集恒为 UTF-8，与旧 commons-io ReaderInputStream 等价，依赖已删）
        String text;
        try (Reader reader = new UnicodeReader(new ByteArrayInputStream(bytes))) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            int n;
            while ((n = reader.read(buf)) != -1) sb.append(buf, 0, n);
            text = sb.toString();
        }
        InputStream newInputStream = new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        if (".srt".equalsIgnoreCase(ext)) {
            return new FormatSRT().parseFile(fileName, newInputStream);
        } else if (".ass".equalsIgnoreCase(ext)) {
            return new FormatASS().parseFile(fileName, newInputStream);
        } else if (".stl".equalsIgnoreCase(ext)) {
            return new FormatSTL().parseFile(fileName, newInputStream);
        } else if (".ttml".equalsIgnoreCase(ext)) {
            return new FormatSTL().parseFile(fileName, newInputStream);
        }
        TimedTextFileFormat[] arr = {new FormatSRT(), new FormatASS(), new FormatSTL(), new FormatSTL()};
        for(TimedTextFileFormat oneFormat : arr) {
            try {
                TimedTextObject obj = oneFormat.parseFile(fileName, newInputStream);
                return obj;
            } catch (Exception e) {
                continue;
            }
        }
        return null;
    }

    public interface Callback {
        void onSuccess(SubtitleLoadSuccessResult SubtitleLoadSuccessResult);

        void onError(Exception exception);
    }
}
