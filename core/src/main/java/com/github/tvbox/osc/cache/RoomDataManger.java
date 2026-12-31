package com.github.tvbox.osc.cache;

import android.text.TextUtils;

import androidx.annotation.WorkerThread;

import com.github.tvbox.osc.bean.VodInfo;
import com.github.tvbox.osc.data.AppDataBase;
import com.github.tvbox.osc.data.AppDataManager;
import com.github.tvbox.osc.util.LOG;
import com.google.gson.ExclusionStrategy;
import com.github.tvbox.osc.util.HistoryHelper;
import com.google.gson.FieldAttributes;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import com.github.tvbox.osc.util.Prefs;
import com.github.tvbox.osc.util.Settings;
import com.github.tvbox.osc.util.PrefsConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * @author pj567
 * @date :2021/1/7
 * @description:
 */
public class RoomDataManger {
    static ExclusionStrategy vodInfoStrategy = new ExclusionStrategy() {
        @Override
        public boolean shouldSkipField(FieldAttributes field) {
            if (field.getDeclaringClass() == VodInfo.class && field.getName().equals("seriesFlags")) {
                return true;
            }
            if (field.getDeclaringClass() == VodInfo.class && field.getName().equals("seriesMap")) {
                return true;
            }
            return false;
        }

        @Override
        public boolean shouldSkipClass(Class<?> clazz) {
            return false;
        }
    };

    /** 历史 JSON 共用一份 Gson（线程安全）：checkpoint 每 10 秒写一次，不再每次新建 */
    private static final Gson VOD_INFO_GSON =
            new GsonBuilder().addSerializationExclusionStrategy(vodInfoStrategy).create();
    private static final java.lang.reflect.Type VOD_INFO_TYPE = new TypeToken<VodInfo>() {
    }.getType();

    private static Gson getVodInfoGson() {
        return VOD_INFO_GSON;
    }

    public static String currentHistoryApi() {
        return Prefs.get(PrefsConfig.API_URL, "").trim();
    }

    @WorkerThread
    public static void insertVodRecord(String sourceKey, VodInfo vodInfo) {
        insertVodRecord(currentHistoryApi(), sourceKey, vodInfo);
    }

    @WorkerThread
    public static void insertVodRecord(String apiUrl, String sourceKey, VodInfo vodInfo) {
        insertVodRecord(apiUrl, sourceKey, vodInfo, true);
    }

    /**
     * @param mergeSameName 同名合并（history_merge 开时全表扫+逐条解析删同名）：
     *                      只在起播/切集的首写传 true，10 秒 checkpoint 传 false，
     *                      不再每 10 秒全表扫一遍。
     */
    @WorkerThread
    public static void insertVodRecord(String apiUrl, String sourceKey, VodInfo vodInfo, boolean mergeSameName) {
        AppDataBase database = AppDataManager.get();
        database.runInTransaction(() -> saveHistory(database.getVodRecordDao(), apiUrl, sourceKey, vodInfo, mergeSameName));
    }

    private static void saveHistory(VodRecordDao dao, String apiUrl, String sourceKey, VodInfo vodInfo, boolean mergeSameName) {
        if (mergeSameName && Prefs.get(Settings.HISTORY_MERGE)) {
            removeSameNameVodRecords(dao, apiUrl, sourceKey, vodInfo);
        }
        VodRecord record = dao.getVodRecord(apiUrl, sourceKey, vodInfo.id);
        if (record == null) {
            record = new VodRecord();
            record.apiUrl = apiUrl;
        }
        record.sourceKey = sourceKey;
        record.vodId = vodInfo.id;
        record.updateTime = System.currentTimeMillis();
        record.dataJson = getVodInfoGson().toJson(vodInfo);
        dao.insert(record);
    }

    @WorkerThread
    public static VodInfo getVodInfo(String sourceKey, String vodId) {
        return getVodInfo(currentHistoryApi(), sourceKey, vodId);
    }

    @WorkerThread
    public static VodInfo getVodInfo(String apiUrl, String sourceKey, String vodId) {
        VodRecord record = AppDataManager.get().getVodRecordDao().getVodRecord(apiUrl, sourceKey, vodId);
        try {
            if (record != null && record.dataJson != null && !TextUtils.isEmpty(record.dataJson)) {
                VodInfo vodInfo = getVodInfoGson().fromJson(record.dataJson, VOD_INFO_TYPE);
                if (vodInfo.name == null)
                    return null;
                return vodInfo;
            }
        } catch (Exception e) {
            LOG.e("RoomDataManger", e);
        }
        return null;
    }

    @WorkerThread
    public static void deleteVodRecord(String sourceKey, VodInfo vodInfo) {
        AppDataManager.get().getVodRecordDao().delete(currentHistoryApi(), sourceKey, vodInfo.id);
    }

    @WorkerThread
    public static List<VodInfo> getAllVodRecord(int limit) {
        VodRecordDao dao = AppDataManager.get().getVodRecordDao();
        String apiUrl = currentHistoryApi();
        Integer index = Prefs.get(Settings.HISTORY_NUM);
        Integer hisNum = HistoryHelper.getHisNum(index);
        List<VodRecord> recordList = dao.getAll(apiUrl, Integer.MAX_VALUE);
        List<VodInfo> vodInfoList = new ArrayList<>();
        boolean historyMerge = Prefs.get(Settings.HISTORY_MERGE);
        Set<String> historyNames = historyMerge ? new HashSet<String>() : null;
        if (recordList != null) {
            for (VodRecord record : recordList) {
                VodInfo info = null;
                try {
                    if (record.dataJson != null && !TextUtils.isEmpty(record.dataJson)) {
                        info = getVodInfoGson().fromJson(record.dataJson, VOD_INFO_TYPE);
                        info.sourceKey = record.sourceKey;
                        if (info.name == null)
                            info = null;
                    }
                } catch (Exception e) {
                    LOG.e("RoomDataManger", e);
                }
                String name = getVodRecordName(info);
                if (info != null) {
                    if (!historyMerge || TextUtils.isEmpty(name) || historyNames.add(name)) {
                        vodInfoList.add(info);
                    }
                }
            }
        }
        if (dao.getCount(apiUrl) > hisNum) {
            dao.reserver(apiUrl, hisNum);
        }
        int size = Math.min(vodInfoList.size(), Math.min(limit, hisNum));
        return new ArrayList<>(vodInfoList.subList(0, size));
    }

    private static void removeSameNameVodRecords(VodRecordDao dao, String apiUrl, String sourceKey, VodInfo vodInfo) {
        String name = getVodRecordName(vodInfo);
        if (TextUtils.isEmpty(name)) return;
        for (VodRecord record : dao.getAll(apiUrl, Integer.MAX_VALUE)) {
            if (TextUtils.equals(sourceKey, record.sourceKey) && TextUtils.equals(vodInfo.id, record.vodId)) {
                continue;
            }
            try {
                VodInfo history = getVodInfoGson().fromJson(record.dataJson, VOD_INFO_TYPE);
                if (TextUtils.equals(name, getVodRecordName(history))) {
                    dao.delete(record);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static String getVodRecordName(VodInfo vodInfo) {
        return vodInfo == null || vodInfo.name == null ? "" : vodInfo.name.trim();
    }

    @WorkerThread
    public static void setVodCollect(String sourceKey, VodInfo info, boolean saved) {
        AppDataManager.get().runInTransaction(() -> {
            if (saved) insertVodCollect(sourceKey, info);
            else deleteVodCollect(sourceKey, info);
        });
    }

    @WorkerThread
    public static void insertVodCollect(String sourceKey, VodInfo vodInfo) {
        VodCollect record = AppDataManager.get().getVodCollectDao().getVodCollect(sourceKey, vodInfo.id);
        if (record != null) {
            return;
        }
        record = new VodCollect();
        record.sourceKey = sourceKey;
        record.vodId = vodInfo.id;
        record.updateTime = System.currentTimeMillis();
        record.name = vodInfo.name;
        record.pic = vodInfo.pic;
        AppDataManager.get().getVodCollectDao().insert(record);
    }

    @WorkerThread
    public static void deleteVodCollect(int id) {
        AppDataManager.get().getVodCollectDao().delete(id);
    }

    @WorkerThread
    public static void deleteVodCollect(String sourceKey, VodInfo vodInfo) {
        VodCollect record = AppDataManager.get().getVodCollectDao().getVodCollect(sourceKey, vodInfo.id);
        if (record != null) {
            AppDataManager.get().getVodCollectDao().delete(record);
        }
    }
    
    @WorkerThread
    public static void deleteVodCollectAll() {
        AppDataManager.get().getVodCollectDao().deleteAll();
    }

    @WorkerThread
    public static void deleteVodRecordAll() {
        AppDataManager.get().getVodRecordDao().deleteAll(currentHistoryApi());
    }

    @WorkerThread
    public static boolean isVodCollect(String sourceKey, String vodId) {
        VodCollect record = AppDataManager.get().getVodCollectDao().getVodCollect(sourceKey, vodId);
        return record != null;
    }

    @WorkerThread
    public static List<VodCollect> getAllVodCollect() {
        return AppDataManager.get().getVodCollectDao().getAll();
    }
}
