package com.github.catvod.crawler.js;

import androidx.annotation.Keep;
import com.github.tvbox.osc.util.HawkConfig;
import com.github.tvbox.osc.util.LOG;
import com.orhanobut.hawk.Hawk;
import com.whl.quickjs.wrapper.Function;

public class local {@Keep@Function
    public void delete(String str, String str2) {
        try {
            Hawk.delete(HawkConfig.jsRuntime(str, str2));
        } catch (Exception e) {
            LOG.e("local", e);
        }
    }@Keep@Function
    public String get(String str, String str2) {
        try {
            return Hawk.get(HawkConfig.jsRuntime(str, str2), "");
        } catch (Exception e) {
            Hawk.delete(str);
            return str2;
        }
    }@Keep@Function
    public void set(String str, String str2, String str3) {
        try {
            Hawk.put(HawkConfig.jsRuntime(str, str2), str3);
        } catch (Exception e) {
            LOG.e("local", e);
        }
    }
}