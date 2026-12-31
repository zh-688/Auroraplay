package com.github.tvbox.osc.api;

import static org.junit.Assert.assertEquals;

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
    public void usableSitesCount() {
        JsonObject config = json("{\"sites\":["
                + "{\"key\":\"a\",\"type\":3,\"api\":\"csp_A\"},"
                + "{\"key\":\"b\",\"type\":0,\"api\":\"https://example.com/api\"},"
                + "{\"key\":\"c\",\"type\":3,\"api\":\"/spider/c/3\"}"
                + "]}");
        assertEquals(2, ApiConfig.usableSiteCount(config));
    }
}
