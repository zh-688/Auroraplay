package com.undcover.freedom.pyramid;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.util.TypedValue;
import android.view.WindowManager;

import com.chaquo.python.PyObject;
import com.github.tvbox.osc.base.App;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

/**
 * self.dialog bridge: blocking AlertDialog on the current activity,
 * options {title, message, fields[{name,label,type,value,required,
 * options[{label,value}]}], buttons[{id,label,close}]}. Result and
 * callback events are {button, values}; a callback may return a
 * patch {message, values, close}. Runs the python callback on the
 * calling worker thread, never the UI thread.
 */
public final class PythonDialog {

    private volatile AlertDialog dialog;
    private volatile boolean closed;

    public String show(String optionsJson, PyObject callback) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw new IllegalStateException("dialog requires a worker thread");
        }
        if (closed) throw new IllegalStateException("Dialog owner is closed");
        Activity activity = App.getInstance().getCurrentActivity();
        if (activity == null || activity.isFinishing()) {
            throw new IllegalStateException("No foreground activity for dialog");
        }
        JSONObject options = new JSONObject(optionsJson);
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<String> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Map<String, EditText> inputs = new LinkedHashMap<>();
        Map<String, Map<String, String>> choiceValues = new LinkedHashMap<>();

        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                LinearLayout layout = new LinearLayout(activity);
                layout.setOrientation(LinearLayout.VERTICAL);
                // 内边距与 AppAlertDialog 对齐（左右 16dp）
                int pad = (int) (16 * activity.getResources().getDisplayMetrics().density);
                layout.setPadding(pad, pad / 2, pad, 0);
                String message = options.optString("message");
                TextView messageView = null;
                if (!message.isEmpty()) {
                    messageView = new TextView(activity);
                    messageView.setText(message);
                    layout.addView(messageView);
                }
                JSONArray fields = options.optJSONArray("fields");
                if (fields != null) {
                    for (int i = 0; i < fields.length(); i++) {
                        JSONObject field = fields.getJSONObject(i);
                        String name = field.getString("name");
                        String type = field.optString("type", "text");
                        TextView label = new TextView(activity);
                        label.setText(field.optString("label", name));
                        layout.addView(label);
                        EditText edit = new EditText(activity);
                        edit.setSingleLine(!"multiline".equals(type));
                        if ("password".equals(type)) {
                            edit.setInputType(InputType.TYPE_CLASS_TEXT
                                    | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                        } else if ("number".equals(type)) {
                            edit.setInputType(InputType.TYPE_CLASS_NUMBER
                                    | InputType.TYPE_NUMBER_FLAG_DECIMAL);
                        }
                        Map<String, String> choices = new LinkedHashMap<>();
                        JSONArray fieldOptions = field.optJSONArray("options");
                        if (fieldOptions != null) {
                            for (int j = 0; j < fieldOptions.length(); j++) {
                                JSONObject option = fieldOptions.getJSONObject(j);
                                choices.put(option.optString("label", option.optString("value")),
                                        option.optString("value"));
                            }
                        }
                        choiceValues.put(name, choices);
                        Object value = field.opt("value");
                        if (value != null && value != JSONObject.NULL) {
                            edit.setText(String.valueOf(value));
                        }
                        inputs.put(name, edit);
                        layout.addView(edit);
                    }
                }
                ScrollView scroll = new ScrollView(activity);
                scroll.addView(layout);
                AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                        .setTitle(options.optString("title"))
                        .setView(scroll)
                        .setCancelable(options.optBoolean("cancelable", true))
                        .setOnCancelListener(d -> {
                            result.set(null);
                            done.countDown();
                        });
                JSONArray buttons = options.optJSONArray("buttons");
                if (buttons == null || buttons.length() == 0) {
                    buttons = new JSONArray().put(new JSONObject()
                            .put("id", "ok").put("label", "OK").put("close", true));
                }
                TextView finalMessageView = messageView;
                for (int i = 0; i < Math.min(3, buttons.length()); i++) {
                    JSONObject button = buttons.getJSONObject(i);
                    String id = button.getString("id");
                    boolean close = button.optBoolean("close", true);
                    android.content.DialogInterface.OnClickListener listener = (d, which) -> {
                        // AlertDialog dismisses itself; handle off-UI below.
                        new Thread(() -> handleButton(id, close, inputs, choiceValues,
                                callback, result, failure, done, finalMessageView)).start();
                    };
                    if (i == 0) builder.setPositiveButton(button.optString("label", id), listener);
                    else if (i == 1) builder.setNegativeButton(button.optString("label", id), listener);
                    else builder.setNeutralButton(button.optString("label", id), listener);
                }
                dialog = builder.create();
                // 外壳与 AppAlertDialog 对齐：圆角 20dp（AppRadius.Lg）、不压暗、
                // 底色走 activity 主题 colorBackground（明暗跟随 MobileTheme）。
                // 本弹窗是阻塞式 latch + 回调 patch 语义且在 core 模块（无 Compose，
                // app-mobile 反向依赖 core），迁 Compose 外壳要新建跨模块桥并重做
                // patch/close 时序，风险大于收益，只对齐视觉数值，标题保留作语义。
                if (dialog.getWindow() != null) {
                    float density = activity.getResources().getDisplayMetrics().density;
                    TypedValue bg = new TypedValue();
                    activity.getTheme().resolveAttribute(
                            android.R.attr.colorBackground, bg, true);
                    GradientDrawable shape = new GradientDrawable();
                    shape.setCornerRadius(20 * density);
                    shape.setColor(bg.type >= TypedValue.TYPE_FIRST_COLOR_INT
                            && bg.type <= TypedValue.TYPE_LAST_COLOR_INT
                            ? bg.data : 0xFFFFFFFF);
                    dialog.getWindow().setBackgroundDrawable(shape);
                    dialog.getWindow().clearFlags(
                            WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    dialog.getWindow().setDimAmount(0f);
                }
                dialog.show();
            } catch (Throwable error) {
                failure.set(error);
                done.countDown();
            }
        });
        done.await();
        if (failure.get() != null) throw new Exception(String.valueOf(failure.get()));
        return result.get();
    }

    private void handleButton(String id, boolean close, Map<String, EditText> inputs,
                              Map<String, Map<String, String>> choiceValues,
                              PyObject callback, AtomicReference<String> result,
                              AtomicReference<Throwable> failure, CountDownLatch done,
                              TextView messageView) {
        try {
            JSONObject values = readValues(inputs, choiceValues);
            String event = new JSONObject().put("button", id).put("values", values).toString();
            if (callback == null) {
                result.set(event);
                done.countDown();
                return;
            }
            Object update = callback.call(event);
            JSONObject patch = update == null ? new JSONObject()
                    : new JSONObject(String.valueOf(update));
            boolean shouldClose = patch.optBoolean("close", close);
            if (patch.has("message") && messageView != null) {
                String text = patch.optString("message");
                new Handler(Looper.getMainLooper()).post(() -> messageView.setText(text));
            }
            if (shouldClose) {
                result.set(new JSONObject().put("button", id)
                        .put("values", readValues(inputs, choiceValues)).toString());
                done.countDown();
            }
            // Non-closing patch: dialog already dismissed by AlertDialog;
            // reopening is out of scope, treat as completed with event.
            if (!shouldClose) {
                result.set(event);
                done.countDown();
            }
        } catch (Throwable error) {
            failure.set(error);
            done.countDown();
        }
    }

    private JSONObject readValues(Map<String, EditText> inputs,
                                  Map<String, Map<String, String>> choiceValues) throws Exception {
        // EditText reads must happen on UI thread; snapshot via latch.
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<JSONObject> out = new AtomicReference<>(new JSONObject());
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                JSONObject values = new JSONObject();
                for (Map.Entry<String, EditText> entry : inputs.entrySet()) {
                    String text = entry.getValue().getText().toString();
                    Map<String, String> choices = choiceValues.get(entry.getKey());
                    values.put(entry.getKey(),
                            choices != null && choices.containsKey(text) ? choices.get(text) : text);
                }
                out.set(values);
            } catch (Exception ignored) {
            } finally {
                latch.countDown();
            }
        });
        latch.await();
        return out.get();
    }

    public void close() {
        closed = true;
        AlertDialog current = dialog;
        if (current != null) {
            new Handler(Looper.getMainLooper()).post(current::dismiss);
        }
    }
}
