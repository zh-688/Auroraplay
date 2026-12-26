package com.undcover.freedom.pyramid;

import com.whl.quickjs.wrapper.QuickJSContext;

import org.json.JSONObject;

/**
 * self.js.eval bridge: evaluate a script in a fresh QuickJS context
 * (the same engine JS spiders run on) and return its value as JSON.
 */
public final class PythonJs {

    private PythonJs() {
    }

    public static String eval(String source, String optionsJson) {
        QuickJSContext ctx = QuickJSContext.create();
        try {
            Object result = ctx.evaluate(
                    "JSON.stringify(eval(" + JSONObject.quote(source == null ? "" : source) + "))");
            return result == null ? "null" : String.valueOf(result);
        } finally {
            try {
                ctx.destroy();
            } catch (Throwable ignored) {
            }
        }
    }
}
