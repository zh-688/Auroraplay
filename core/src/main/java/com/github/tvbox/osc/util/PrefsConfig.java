package com.github.tvbox.osc.util;

/**
 * Prefs 里的数据键（非设置）：接口/站源/历史等用户数据，不进设置注册表，
 * 恢复默认永不删。设置项在 {@link Settings} 登记，不要往这里加设置键。
 * 键名字符串与历史版本逐字一致，改名等于数据丢失（备份按旧键名恢复）。
 */
public class PrefsConfig {
    /** 当前接口地址 */
    public static final String API_URL = "api_url";
    /** 接口地址历史 */
    public static final String API_HISTORY = "api_history";
    /** 接口线路列表 */
    public static final String API_LINE_LIST = "api_line_list";
    /** 接口线路来源 */
    public static final String API_LINE_SOURCE = "api_line_source";
    /** 当前首页站源 key */
    public static final String HOME_API = "home_api";
    /** 默认解析名 */
    public static final String DEFAULT_PARSE = "parse_default";
    /** 搜索历史 */
    public static final String SEARCH_HISTORY = "search_history";
    /** 远程 TVBox 主机（第三方播放器推送目标） */
    public static final String REMOTE_TVBOX = "remote_tvbox_host";

    /** 每个接口地址记住的首页站源：api_home_ + 接口地址 MD5。键名逐字不变，改名等于设置丢失。 */
    public static String apiHome(String md5) {
        return "api_home_" + md5;
    }

    /** JS 运行时 local 存储：jsRuntime_ + 命名空间 + "_" + 键。键名逐字不变。 */
    public static String jsRuntime(String namespace, String key) {
        return "jsRuntime_" + namespace + "_" + key;
    }
}
