package com.github.catvod.crawler.js;

import androidx.annotation.Keep;
import com.github.tvbox.osc.util.PrefsConfig;
import com.github.tvbox.osc.util.LOG;
import com.github.tvbox.osc.util.Prefs;
import com.whl.quickjs.wrapper.Function;

public class local {@Keep@Function
    public void delete(String str, String str2) {
        try {
            Prefs.delete(PrefsConfig.jsRuntime(str, str2));
        } catch (Exception e) {
            LOG.e("local", e);
        }
    }@Keep@Function
    public String get(String str, String str2) {
        try {
            return Prefs.get(PrefsConfig.jsRuntime(str, str2), "");
        } catch (Exception e) {
            Prefs.delete(str);
            return str2;
        }
    }@Keep@Function
    public void set(String str, String str2, String str3) {
        try {
            Prefs.put(PrefsConfig.jsRuntime(str, str2), str3);
        } catch (Exception e) {
            LOG.e("local", e);
        }
    }
}