package com.undcover.freedom.pyramid;

import android.util.Base64;

import com.chaquo.python.PyObject;

import org.json.JSONObject;

import java.util.Iterator;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * WebSocket bridge for new-style python spiders (self.net.connect).
 * Events are delivered to the python callback as one JSON string:
 * {type: open|message|closed|failure, content, binary, code, reason}.
 * Binary message content is base64; the python side decodes it.
 */
public final class PythonWs {

    private PythonWs() {
    }

    public static final class Handle {
        private volatile WebSocket socket;

        public boolean send(String data) {
            WebSocket ws = socket;
            return ws != null && ws.send(data == null ? "" : data);
        }

        public boolean sendBytes(byte[] data) {
            WebSocket ws = socket;
            return ws != null && ws.send(ByteString.of(data == null ? new byte[0] : data));
        }

        public void close() {
            WebSocket ws = socket;
            if (ws != null) ws.close(1000, null);
        }

        public void cancel() {
            WebSocket ws = socket;
            if (ws != null) ws.cancel();
        }
    }

    public static Handle connect(String url, String headersJson, PyObject callback) throws Exception {
        Request.Builder builder = new Request.Builder().url(url);
        if (headersJson != null && !headersJson.isEmpty()) {
            JSONObject headers = new JSONObject(headersJson);
            Iterator<String> keys = headers.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                builder.header(key, headers.optString(key));
            }
        }
        Handle handle = new Handle();
        OkHttpClient client = com.github.catvod.net.OkHttp.client()
                .newBuilder()
                .pingInterval(30, TimeUnit.SECONDS)
                .build();
        handle.socket = client.newWebSocket(builder.build(), new WebSocketListener() {
            @Override
            public void onOpen(WebSocket webSocket, Response response) {
                emit(callback, "open", null, false, response.code(), null);
            }

            @Override
            public void onMessage(WebSocket webSocket, String text) {
                emit(callback, "message", text, false, 0, null);
            }

            @Override
            public void onMessage(WebSocket webSocket, ByteString bytes) {
                emit(callback, "message",
                        Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP),
                        true, 0, null);
            }

            @Override
            public void onClosed(WebSocket webSocket, int code, String reason) {
                emit(callback, "closed", null, false, code, reason);
            }

            @Override
            public void onFailure(WebSocket webSocket, Throwable error, Response response) {
                emit(callback, "failure", null, false,
                        response == null ? 0 : response.code(),
                        error == null ? "" : String.valueOf(error.getMessage()));
            }
        });
        return handle;
    }

    private static void emit(PyObject callback, String type, String content,
                             boolean binary, int code, String reason) {
        try {
            JSONObject event = new JSONObject();
            event.put("type", type);
            if (content != null) event.put("content", content);
            event.put("binary", binary);
            event.put("code", code);
            if (reason != null) event.put("reason", reason);
            callback.call(event.toString());
        } catch (Throwable ignored) {
            // A spider callback failure must not kill the OkHttp thread.
        }
    }
}
