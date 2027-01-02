package com.github.tvbox.osc.util;

import com.github.tvbox.osc.util.Prefs;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

public class HistoryHelper {
    private static final Integer[] hisNumArray = {30,50,100};
    private static final String API_LINE_SPLIT = "\t";

    public static String getHistoryNumName(int index){
        Integer value = getHisNum(index);
        return value + "条";
    }

    /**
     * 历史上限淘汰纯逻辑：limit<=0 表示不限（返回 0 条待删）；
     * 否则超出部分即待删条数。按接口分别计数，调用方传单接口条数。
     */
    public static int historyTrimCount(int count, int limit) {
        if (limit <= 0 || count <= limit) return 0;
        return count - limit;
    }

    /** 上限归一：负数按不限处理。 */
    public static int normalizeHistoryLimit(int limit) {
        return Math.max(0, limit);
    }

    public static int getHisNum(int index){
        Integer value = null;
        if(index>=0 && index < hisNumArray.length){
            value = hisNumArray[index];
        }else{
            value = hisNumArray[0];
        }
        return value;
    }

    public static void setSearchHistory(String title){
        // 读取历史记录
        ArrayList<String> history = Prefs.get(PrefsConfig.SEARCH_HISTORY, new ArrayList<String>());
        history.remove(title);
        history.add(0, title);
        // 最多保留 30 条：整段截断而非只删一条——恢复的备份可能带回远超
        // 30 条的旧列表，只删一条会让它长期超限、每次写入都重写整份 JSON。
        if (history.size() > 30) {
            history.subList(30, history.size()).clear();
        }
        Prefs.put(PrefsConfig.SEARCH_HISTORY, history);
    }

    public static void clearSearchHistory(){
        Prefs.put(PrefsConfig.SEARCH_HISTORY, new ArrayList<String>());
    }

    public static void setApiHistory(String value){
        ArrayList<String> history = Prefs.get(PrefsConfig.API_HISTORY, new ArrayList<String>());
        boolean changed = false;
        if (!history.contains(value)) {
            history.add(0, value);
            changed = true;
        }
        if (history.size() > 30) {
            history.subList(30, history.size()).clear();
            changed = true;
        }
        // 内容没变不重写 Prefs 文件，切换同一接口时少一次落盘。
        if (changed) Prefs.put(PrefsConfig.API_HISTORY, history);
    }

    public static String buildApiLine(String name, String url) {
        String lineName = name == null ? "" : name.trim();
        String lineUrl = url == null ? "" : url.trim();
        if (lineName.isEmpty()) {
            lineName = lineUrl;
        }
        return lineName + API_LINE_SPLIT + lineUrl;
    }

    public static String getApiLineName(String value) {
        if (value == null) return "";
        int splitIndex = value.indexOf(API_LINE_SPLIT);
        String name = splitIndex >= 0 ? value.substring(0, splitIndex) : value;
        return name.trim();
    }

    public static String getApiLineUrl(String value) {
        if (value == null) return "";
        int splitIndex = value.indexOf(API_LINE_SPLIT);
        String url = splitIndex >= 0 ? value.substring(splitIndex + API_LINE_SPLIT.length()) : value;
        return url.trim();
    }

    /** Importing a collection must not erase manually saved or previously imported interfaces. */
    public static ArrayList<String> mergeApiLines(List<String> saved, List<String> imported) {
        LinkedHashMap<String, String> lines = new LinkedHashMap<>();
        for (List<String> group : java.util.Arrays.asList(saved, imported)) {
            for (String line : group) {
                String url = getApiLineUrl(line);
                if (!url.isEmpty() && !lines.containsKey(url)) lines.put(url, line);
            }
        }
        return new ArrayList<>(lines.values());
    }

    public static boolean isApiLineUrl(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        String trimUrl = url.trim();
        ArrayList<String> apiLines = Prefs.get(PrefsConfig.API_LINE_LIST, new ArrayList<String>());
        for (String apiLine : apiLines) {
            if (trimUrl.equals(getApiLineUrl(apiLine))) {
                return true;
            }
        }
        return false;
    }

    public static boolean isApiLineSource(String url) {
        if (url == null || url.trim().isEmpty()) return false;
        String source = Prefs.get(PrefsConfig.API_LINE_SOURCE, "");
        return url.trim().equals(source);
    }

    public static boolean isApiLineHistory(String url) {
        return isApiLineSource(url) || isApiLineUrl(url);
    }

    public static void clearApiLineList() {
        Prefs.put(PrefsConfig.API_LINE_LIST, new ArrayList<String>());
        Prefs.put(PrefsConfig.API_LINE_SOURCE, "");
    }
}
