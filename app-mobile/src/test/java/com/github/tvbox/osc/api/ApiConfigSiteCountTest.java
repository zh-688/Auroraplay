package com.github.tvbox.osc.api;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.Test;

/** 有效站源为 0 的配置不能报成功：计数规则与 parseJson 共用。 */
public class ApiConfigSiteCountTest {

    private JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    public void emptyOrMissingSitesCountZero() {
        assertEquals(0, ApiConfig.usableSiteCount(json("{}")));
        assertEquals(0, ApiConfig.usableSiteCount(json("{\"sites\":[]}")));
        assertEquals(0, ApiConfig.usableSiteCount(null));
    }

    @Test
    public void incompleteAndRelativeSpiderSitesDoNotCount() {
        JsonObject config = json("{\"sites\":["
                + "{\"key\":\"a\",\"type\":3},"
                + "{\"key\":\"b\",\"type\":3,\"api\":\"/spider/b/3\"},"
                + "{\"type\":3,\"api\":\"csp_C\"}"
                + "]}");
        assertEquals(0, ApiConfig.usableSiteCount(config));
    }

    @Test
    public void emptyKeyOrApiSitesDoNotCount() {
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\" \",\"type\":3,\"api\":\"csp_A\"}"), false));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":3,\"api\":\" \"}"), false));
    }

    @Test
    public void pyOnlyKeepsPyAndDirectSitesDropsJarJs() {
        // py-only 版：type3 只留 .py，jar（csp_）/js 源过滤；直连 type0/1 保留
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":3,\"api\":\"./a.py\"}"), true));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"b\",\"type\":3,\"api\":\"csp_B\"}"), true));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"c\",\"type\":3,\"api\":\"./c.js\"}"), true));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"d\",\"type\":0,\"api\":\"https://example.com/api\"}"), true));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"e\",\"type\":1,\"api\":\"https://example.com/api\"}"), true));
        // 完整版不过滤 jar/js
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"b\",\"type\":3,\"api\":\"csp_B\"}"), false));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"c\",\"type\":3,\"api\":\"./c.js\"}"), false));
    }

    @Test
    public void noPyDropsPyKeepsJarJsDirect() {
        // 无 py 版（曙光）：type3 的 .py 源过滤，jar/js/直连保留
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":3,\"api\":\"./a.py\"}"), false, true));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"b\",\"type\":3,\"api\":\"csp_B\"}"), false, true));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"c\",\"type\":3,\"api\":\"./c.js\"}"), false, true));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"d\",\"type\":0,\"api\":\"https://example.com/api\"}"), false, true));
    }

    @Test
    public void usableSitesCount() {
        JsonObject config = json("{\"sites\":["
                + "{\"key\":\"a\",\"type\":3,\"api\":\"csp_A\"},"
                + "{\"key\":\"b\",\"type\":0,\"api\":\"https://example.com/api\"},"
                + "{\"key\":\"c\",\"type\":3,\"api\":\"/spider/c/3\"}"
                + "]}");
        assertEquals(2, ApiConfig.usableSiteCount(config));
    }

    @Test
    public void variantFilterMatchesDispatchClassification() {
        // 大小写与 x.py.js：过滤口径必须和 getCSP 分发一致
        assertTrue(ApiConfig.isPyApi("./A.PY"));
        assertTrue(ApiConfig.isJsApi("./a.py.js"));
        assertFalse(ApiConfig.isPyApi("./a.py.js"));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":3,\"api\":\"./a.py.js\"}"), true));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":3,\"api\":\"./a.py.js\"}"), false, true));
        assertTrue(ApiConfig.isUsableSite(json("{\"key\":\"b\",\"type\":3,\"api\":\"./B.PY\"}"), true));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"b\",\"type\":3,\"api\":\"./B.PY\"}"), false, true));
    }

    @Test
    public void malformedSitesSegmentCountsZero() {
        // sites 段写坏（非数组）整份按无可用站源，不抛异常拖垮加载入口
        assertEquals(0, ApiConfig.usableSiteCount(json("{\"sites\":\"x\"}")));
        assertEquals(0, ApiConfig.usableSiteCount(json("{\"sites\":{}}")));
        assertEquals(0, ApiConfig.usableSiteCount(json("{\"sites\":null}")));
    }

    @Test
    public void malformedSiteEntriesAreSkippedNotFatal() {
        // 单条写坏只跳过这一条：非对象条目不影响同配置里的好站源计数
        JsonObject config = json("{\"sites\":[1,\"x\",null,true,"
                + "{\"key\":\"a\",\"type\":3,\"api\":\"csp_A\"}"
                + "]}");
        assertEquals(1, ApiConfig.usableSiteCount(config));
    }

    @Test
    public void wrongTypedSiteFieldsDoNotCount() {
        // key/api 非基本类型、type 非数字：按不可用跳过，不抛异常
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":{},\"type\":3,\"api\":\"csp_A\"}"), false));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":3,\"api\":[]}"), false));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":\"abc\",\"api\":\"csp_A\"}"), false));
        assertFalse(ApiConfig.isUsableSite(json("{\"key\":\"a\",\"type\":true,\"api\":\"csp_A\"}"), false));
        assertFalse(ApiConfig.isUsableSite(null, false));
    }
}
