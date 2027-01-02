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
        if (bytes.length == 0 || bytes.length > com.github.catvod.net.OkHttp.MAX_BODY_BYTES) {
            throw new IOException("字幕文件为空或过大");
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
        // 不打完整地址：签名链接 query 带令牌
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
        // HTTP 非 2xx 是失败不是字幕：以前不查状态码，404 页面被当
        // 字幕解析成空结果静默无字幕，开关还显示开启（假成功）。
        if (!response.isSuccessful()) {
            int code = response.code();
            response.close();
            throw new IOException("字幕下载失败（HTTP " + code + "）");
        }
        byte[] bytes = com.github.catvod.net.OkHttp.readBytesCapped(response.body(), com.github.catvod.net.OkHttp.MAX_BODY_BYTES);
        response.close();
        if (bytes.length == 0) throw new IOException("字幕文件为空");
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
            // 响应头文件名是远程可控输入：只留文件名段，防 ../ 穿越
            filename = new File(filename.replace('\\', '/')).getName();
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
        File file = new File(localSubtitlePath);
        if (!file.exists() || file.length() == 0) {
            throw new IOException("字幕文件不存在或为空");
        }
        if (file.length() > com.github.catvod.net.OkHttp.MAX_BODY_BYTES) {
            throw new IOException("字幕文件过大");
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
     * 字幕编码探测（体积批删 juniversalchardet；系统 ICU 的 CharsetDetector
     * 不是 Android 公开 API，编译不过，改自写候选试解）。
     * 顺序：BOM 先判；严格 UTF-8 通过直接 UTF-8；其余依次严格试解
     * GB18030/Big5/Shift_JIS/EUC-KR/windows-1252，按候选编码的主文字
     * 记分选最高，同分靠前优先（中文网字幕以 GBK 为主），全失败兜底 UTF-8。
     */
    static String detectEncoding(byte[] bytes) {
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
        String[] candidates = {"GB18030", "Big5", "Shift_JIS", "EUC-KR", "windows-1252"};
        String best = null;
        int bestScore = Integer.MIN_VALUE;
        for (String name : candidates) {
            if (!Charset.isSupported(name)) continue;
            try {
                String text = Charset.forName(name).newDecoder()
                        .onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString();
                int score = scoreDecoded(name, text);
                if (score > bestScore) {
                    bestScore = score;
                    best = name;
                }
            } catch (CharacterCodingException ignored) {
            }
        }
        return best != null ? best : "UTF-8";
    }

    /**
     * 按候选编码的主文字记分。旧口径假名/谚文 3 分、汉字 1 分，
     * GBK 中文被 EUC-KR 误解出的谚文会反超正确汉字；现在中文候选认汉字、
     * 日文候选认假名、韩文候选认谚文，串到别家文字重罚。
     */
    private static int scoreDecoded(String candidate, String text) {
        int hanzi = 0;
        int kana = 0;
        int hangul = 0;
        int bad = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c >= 0x3040 && c <= 0x30FF) kana++;
            else if (c >= 0xAC00 && c <= 0xD7A3) hangul++;
            else if (c >= 0x4E00 && c <= 0x9FFF) hanzi++;
            else if ((c < 0x20 && c != '\n' && c != '\r' && c != '\t')
                    || (c >= 0xE000 && c <= 0xF8FF)) bad++;
        }
        int score;
        if ("Shift_JIS".equals(candidate)) score = kana * 6 + hanzi - hangul * 6;
        else if ("EUC-KR".equals(candidate)) score = hangul * 4 - kana * 6;
        else if ("windows-1252".equals(candidate)) score = 0;
        else score = hanzi * 3 - kana * 6 - hangul * 6; // GB18030 / Big5
        return score - bad * 5;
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

    /** 解析结果为空（无一条字幕）按失败抛，不再静默假成功。 */
    private static TimedTextObject requireCaptions(TimedTextObject result) throws IOException {
        if (result == null || result.captions == null || result.captions.isEmpty()) {
            throw new IOException("字幕解析为空，没有可用字幕");
        }
        return result;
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
                // 同起始时刻多条（双语分行）不互相覆盖，与 SRT/ASS 同口径错开 1ms
                int key = line.start.mseconds;
                while (result.captions.containsKey(key)) key++;
                result.captions.put(key, line);
            });
            result.built = true;
            return requireCaptions(result);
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
            return requireCaptions(new FormatSRT().parseFile(fileName, newInputStream));
        } else if (".ass".equalsIgnoreCase(ext) || ".ssa".equalsIgnoreCase(ext)) {
            return requireCaptions(new FormatASS().parseFile(fileName, newInputStream));
        } else if (".stl".equalsIgnoreCase(ext)) {
            return requireCaptions(new FormatSTL().parseFile(fileName, newInputStream));
        }
        TimedTextFileFormat[] arr = {new FormatSRT(), new FormatASS(), new FormatSTL()};
        for(TimedTextFileFormat oneFormat : arr) {
            try {
                // 逐格式试：空结果也算没解析成，换下一种格式继续试
                return requireCaptions(oneFormat.parseFile(fileName, newInputStream));
            } catch (Exception e) {
                // InputStream 已被上一格式读过，重置后给下一格式
                newInputStream = new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
                continue;
            }
        }
        throw new IOException("字幕解析为空，没有可用字幕");
    }

    public interface Callback {
        void onSuccess(SubtitleLoadSuccessResult SubtitleLoadSuccessResult);

        void onError(Exception exception);
    }
}
