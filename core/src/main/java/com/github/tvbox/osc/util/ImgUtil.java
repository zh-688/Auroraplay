package com.github.tvbox.osc.util;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.widget.ImageView;

import com.github.catvod.net.OkHttp;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.HashMap;
import java.util.Map;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.Request;
import okhttp3.Response;

/** 播放器封面加载：唯一调用方 MyVideoView.setArtwork。Compose 侧封面走 Coil。 */
public class ImgUtil {

    public static void load(String url, ImageView view, int roundingRadius, int newWidth, int newHeight, String label, ImageView.ScaleType scaleType) {
        view.setScaleType(scaleType);
        view.setTag(url);
        if (TextUtils.isEmpty(url)) {
            view.setImageDrawable(null);
            return;
        }
        if (url.startsWith("data:")) {
            String data = url.substring(url.indexOf(',') + 1);
            byte[] bytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT);
            view.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
            return;
        }
        Map<String, String> headers = new HashMap<>();
        String header = part(url, "@Headers=");
        if (!TextUtils.isEmpty(header)) {
            try {
                header = URLDecoder.decode(header, "UTF-8");
                JsonObject json = new Gson().fromJson(header, JsonObject.class);
                for (String key : json.keySet()) put(headers, key, json.get(key).getAsString());
            } catch (UnsupportedEncodingException | RuntimeException ignored) {
            }
        }
        put(headers, "Cookie", part(url, "@Cookie="));
        put(headers, "User-Agent", part(url, "@User-Agent="));
        put(headers, "Referer", part(url, "@Referer="));
        String target = url.split("@")[0];
        if (TextUtils.isEmpty(target)) return;
        Request.Builder builder = new Request.Builder().url(target);
        for (Map.Entry<String, String> e : headers.entrySet()) builder.header(e.getKey(), e.getValue());
        OkHttp.client().newCall(builder.build()).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
            }

            @Override
            public void onResponse(Call call, Response response) {
                try (Response r = response) {
                    if (!r.isSuccessful() || r.body() == null) return;
                    try (InputStream in = r.body().byteStream()) {
                        Bitmap bitmap = BitmapFactory.decodeStream(in);
                        if (bitmap == null) return;
                        view.post(() -> {
                            if (url.equals(view.getTag())) view.setImageBitmap(bitmap);
                        });
                    }
                } catch (IOException ignored) {
                }
            }
        });
    }

    private static String part(String url, String key) {
        return url.contains(key) ? url.split(key)[1].split("@")[0] : null;
    }

    private static void put(Map<String, String> headers, String key, String value) {
        if (!TextUtils.isEmpty(key) && !TextUtils.isEmpty(value)) headers.put(key, value.trim());
    }
}
