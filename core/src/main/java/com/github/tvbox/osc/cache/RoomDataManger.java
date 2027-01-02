package com.github.tvbox.osc.cache;

import android.text.TextUtils;

import androidx.annotation.WorkerThread;

import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.data.AppDataBase;
import com.github.tvbox.osc.data.AppDataManager;
import com.github.tvbox.osc.util.HistoryHelper;
import com.github.tvbox.osc.util.Prefs;
import com.github.tvbox.osc.util.PrefsConfig;
import com.github.tvbox.osc.util.Settings;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 历史/收藏的存储入口（schema v3：历史列化、收藏带 apiUrl）。
 *
 * <p>调用方接口与旧版保持一致，内部不再整包 JSON：VodInfo 标量字段与
 * VodRecord 列一一映射（seriesFlags/seriesMap 本就不落库）。历史与收藏
 * 都按 (apiUrl, sourceKey, vodId) 隔离接口，同名站源跨接口不串台。
 */
public class RoomDataManger {

    public static String currentHistoryApi() {
        return Prefs.get(PrefsConfig.API_URL, "").trim();
    }

    private static String nz(String value) {
        return value == null ? "" : value;
    }

    // ---- VodInfo <-> VodRecord 列映射 ----

    static VodRecord toRecord(String apiUrl, String sourceKey, VodInfo info) {
        VodRecord record = new VodRecord();
        record.apiUrl = nz(apiUrl);
        record.sourceKey = nz(sourceKey);
        record.vodId = nz(info.id);
        record.updateTime = System.currentTimeMillis();
        record.name = nz(info.name).trim();
        record.pic = info.pic;
        record.note = info.note;
        record.type = info.type;
        record.area = info.area;
        record.lang = info.lang;
        record.actor = info.actor;
        record.director = info.director;
        record.des = info.des;
        record.state = info.state;
        record.last = info.last;
        record.dt = info.dt;
        record.tid = info.tid;
        record.year = info.year;
        record.playFlag = info.playFlag;
        record.playIndex = info.playIndex;
        record.playNote = nz(info.playNote);
        record.watchedEpisodeName = nz(info.watchedEpisodeName);
        record.watchedEpisodeIndex = info.watchedEpisodeIndex;
        record.watchedEpisodeCount = info.watchedEpisodeCount;
        record.playPosition = info.playPosition;
        record.totalDuration = info.totalDuration;
        record.playerCfg = nz(info.playerCfg);
        record.reverseSort = info.reverseSort;
        return record;
    }

    /** 历史行还原 VodInfo（seriesFlags/seriesMap 不落库，保持 null 与旧版一致）。 */
    public static VodInfo toVodInfo(VodRecord record) {
        VodInfo info = new VodInfo();
        info.id = record.vodId;
        info.sourceKey = record.sourceKey;
        info.name = record.name;
        info.pic = record.pic;
        info.note = record.note;
        info.type = record.type;
        info.area = record.area;
        info.lang = record.lang;
        info.actor = record.actor;
        info.director = record.director;
        info.des = record.des;
        info.state = record.state;
        info.last = record.last;
        info.dt = record.dt;
        info.tid = record.tid;
        info.year = record.year;
        info.playFlag = record.playFlag;
        info.playIndex = record.playIndex;
        info.playNote = nz(record.playNote);
        info.watchedEpisodeName = nz(record.watchedEpisodeName);
        info.watchedEpisodeIndex = record.watchedEpisodeIndex;
        info.watchedEpisodeCount = record.watchedEpisodeCount;
        info.playPosition = record.playPosition;
        info.totalDuration = record.totalDuration;
        info.playerCfg = nz(record.playerCfg);
        info.reverseSort = record.reverseSort;
        return info;
    }

    // ---- 历史 ----

    @WorkerThread
    public static void insertVodRecord(String sourceKey, VodInfo vodInfo) {
        insertVodRecord(currentHistoryApi(), sourceKey, vodInfo);
    }

    @WorkerThread
    public static void insertVodRecord(String apiUrl, String sourceKey, VodInfo vodInfo) {
        insertVodRecord(apiUrl, sourceKey, vodInfo, true);
    }

    /**
     * @param mergeSameName 同名合并只在起播/切集的首写传 true，10 秒 checkpoint
     *                      传 false。列化后合并是一条按 name 列的 DELETE，
     *                      不再全表逐条解析。
     */
    @WorkerThread
    public static void insertVodRecord(String apiUrl, String sourceKey, VodInfo vodInfo, boolean mergeSameName) {
        if (vodInfo == null || TextUtils.isEmpty(nz(vodInfo.id).trim())
                || TextUtils.isEmpty(nz(vodInfo.name).trim())) return;
        AppDataBase database = AppDataManager.get();
        database.runInTransaction(() -> {
            VodRecordDao dao = database.getVodRecordDao();
            VodRecord record = toRecord(apiUrl, sourceKey, vodInfo);
            if (mergeSameName && Settings.HISTORY_MERGE.get()) {
                dao.deleteSameName(record.apiUrl, record.name, record.sourceKey, record.vodId);
            }
            dao.insert(record);
            trimHistory(dao, record.apiUrl);
        });
    }

    /** 超上限淘汰最旧（按接口计）；上限 0=不限。收藏表不碰。 */
    private static void trimHistory(VodRecordDao dao, String apiUrl) {
        int limit = HistoryHelper.normalizeHistoryLimit(Settings.HISTORY_LIMIT.get());
        if (HistoryHelper.historyTrimCount(dao.getCount(apiUrl), limit) > 0) {
            dao.reserver(apiUrl, limit);
        }
    }

    /** 改小上限后立即逐接口裁剪（设置页调用，工作线程）。 */
    @WorkerThread
    public static void trimAllHistoryToLimit() {
        trimAllHistoryToLimit(Settings.HISTORY_LIMIT.get());
    }

    /** 按指定上限裁剪：调用方连点改值时按本次选择裁，不被后一次选择串扰。 */
    @WorkerThread
    public static void trimAllHistoryToLimit(int limitValue) {
        int limit = HistoryHelper.normalizeHistoryLimit(limitValue);
        if (limit <= 0) return;
        VodRecordDao dao = AppDataManager.get().getVodRecordDao();
        for (String apiUrl : dao.getApiUrls()) {
            if (HistoryHelper.historyTrimCount(dao.getCount(apiUrl), limit) > 0) {
                dao.reserver(apiUrl, limit);
            }
        }
    }

    @WorkerThread
    public static VodInfo getVodInfo(String sourceKey, String vodId) {
        return getVodInfo(currentHistoryApi(), sourceKey, vodId);
    }

    @WorkerThread
    public static VodInfo getVodInfo(String apiUrl, String sourceKey, String vodId) {
        VodRecord record = AppDataManager.get().getVodRecordDao()
                .getVodRecord(nz(apiUrl), nz(sourceKey), nz(vodId));
        if (record == null || TextUtils.isEmpty(record.name)) return null;
        return toVodInfo(record);
    }

    @WorkerThread
    public static void deleteVodRecord(String sourceKey, VodInfo vodInfo) {
        AppDataManager.get().getVodRecordDao()
                .delete(currentHistoryApi(), nz(sourceKey), nz(vodInfo.id));
    }

    @WorkerThread
    public static List<VodInfo> getAllVodRecord(int limit) {
        VodRecordDao dao = AppDataManager.get().getVodRecordDao();
        String apiUrl = currentHistoryApi();
        int limitCap = HistoryHelper.normalizeHistoryLimit(Settings.HISTORY_LIMIT.get());
        int hisNum = limitCap > 0 ? limitCap : Integer.MAX_VALUE;
        boolean historyMerge = Settings.HISTORY_MERGE.get();
        // 合并开时同名去重可能吃掉名额，需要全量再截；关时 SQL 直接限量。
        int fetch = historyMerge ? Integer.MAX_VALUE : Math.min(limit, hisNum);
        List<VodRecord> recordList = dao.getAll(apiUrl, fetch);
        List<VodInfo> vodInfoList = new ArrayList<>();
        Set<String> historyNames = historyMerge ? new HashSet<>() : null;
        if (recordList != null) {
            for (VodRecord record : recordList) {
                if (TextUtils.isEmpty(record.name)) continue;
                if (historyMerge && !historyNames.add(record.name)) continue;
                vodInfoList.add(toVodInfo(record));
            }
        }
        trimHistory(dao, apiUrl);
        int size = Math.min(vodInfoList.size(), Math.min(limit, hisNum));
        return new ArrayList<>(vodInfoList.subList(0, size));
    }

    @WorkerThread
    public static void deleteVodRecordAll() {
        AppDataManager.get().getVodRecordDao().deleteAll(currentHistoryApi());
    }

    // ---- 收藏（当前接口作用域，与历史同规则） ----

    @WorkerThread
    public static void setVodCollect(String sourceKey, VodInfo info, boolean saved) {
        String apiUrl = currentHistoryApi();
        AppDataManager.get().runInTransaction(() -> {
            if (saved) insertVodCollect(apiUrl, sourceKey, info);
            else deleteVodCollect(apiUrl, sourceKey, info.id);
        });
    }

    @WorkerThread
    public static void insertVodCollect(String sourceKey, VodInfo vodInfo) {
        insertVodCollect(currentHistoryApi(), sourceKey, vodInfo);
    }

    @WorkerThread
    public static void insertVodCollect(String apiUrl, String sourceKey, VodInfo vodInfo) {
        VodCollect record = new VodCollect();
        record.apiUrl = nz(apiUrl);
        record.sourceKey = nz(sourceKey);
        record.vodId = nz(vodInfo.id);
        record.updateTime = System.currentTimeMillis();
        record.name = vodInfo.name;
        record.pic = vodInfo.pic;
        // IGNORE：已收藏保留原行与原排序时间
        AppDataManager.get().getVodCollectDao().insert(record);
    }

    /** 已收藏条目再访详情时刷新封面地址（签名地址过期后旧图拉不到），不改排序时间。 */
    @WorkerThread
    public static void refreshVodCollectPic(String sourceKey, String vodId, String pic) {
        refreshVodCollectPic(currentHistoryApi(), sourceKey, vodId, pic);
    }

    @WorkerThread
    public static void refreshVodCollectPic(String apiUrl, String sourceKey, String vodId, String pic) {
        if (pic == null || pic.isBlank()) return;
        AppDataManager.get().getVodCollectDao()
                .updatePic(nz(apiUrl), nz(sourceKey), nz(vodId), pic);
    }

    /**
     * 收藏刷新参数选择：返回 [pic, name]，无新值的项归一为空串
     * （DAO 的 CASE 保持该列原值）；两项都无新值返回 null 表示不用写库。
     * 名字 trim 后判空，空名字不覆盖旧名；封面保持原样不 trim。
     */
    public static String[] collectRefreshValues(String pic, String name) {
        String newPic = pic == null || pic.isBlank() ? "" : pic;
        String newName = name == null ? "" : name.trim();
        if (newPic.isEmpty() && newName.isEmpty()) return null;
        return new String[]{newPic, newName};
    }

    /** 历史条目再访详情时刷新封面地址（签名过期旧图拉不到），不改排序时间；无历史行则无事发生。 */
    @WorkerThread
    public static void refreshVodRecordPic(String sourceKey, String vodId, String pic) {
        if (pic == null || pic.isBlank()) return;
        AppDataManager.get().getVodRecordDao()
                .updatePic(currentHistoryApi(), nz(sourceKey), nz(vodId), pic);
    }

    /** 已收藏条目再访详情时同时刷新封面与名字，不改排序时间。 */
    @WorkerThread
    public static void refreshVodCollectPicAndName(String sourceKey, String vodId, String pic, String name) {
        refreshVodCollectPicAndName(currentHistoryApi(), sourceKey, vodId, pic, name);
    }

    @WorkerThread
    public static void refreshVodCollectPicAndName(String apiUrl, String sourceKey, String vodId, String pic, String name) {
        String[] values = collectRefreshValues(pic, name);
        if (values == null) return;
        AppDataManager.get().getVodCollectDao()
                .updatePicAndName(nz(apiUrl), nz(sourceKey), nz(vodId), values[0], values[1]);
    }

    @WorkerThread
    public static void deleteVodCollect(String apiUrl, String sourceKey, String vodId) {
        AppDataManager.get().getVodCollectDao().delete(nz(apiUrl), nz(sourceKey), nz(vodId));
    }

    @WorkerThread
    public static void deleteVodCollect(String sourceKey, VodInfo vodInfo) {
        deleteVodCollect(currentHistoryApi(), sourceKey, vodInfo.id);
    }

    /** 只清当前接口的收藏（收藏页看到的就是当前接口的）。 */
    @WorkerThread
    public static void deleteVodCollectAll() {
        deleteVodCollectAll(currentHistoryApi());
    }

    /** 只清指定接口的收藏：调用方在点击时就定下接口，异步执行时切了接口也不误删新接口。 */
    @WorkerThread
    public static void deleteVodCollectAll(String apiUrl) {
        AppDataManager.get().getVodCollectDao().deleteAll(nz(apiUrl));
    }

    @WorkerThread
    public static boolean isVodCollect(String sourceKey, String vodId) {
        return AppDataManager.get().getVodCollectDao()
                .getVodCollect(currentHistoryApi(), nz(sourceKey), nz(vodId)) != null;
    }

    @WorkerThread
    public static List<VodCollect> getAllVodCollect() {
        return AppDataManager.get().getVodCollectDao().getAll(currentHistoryApi());
    }
}
