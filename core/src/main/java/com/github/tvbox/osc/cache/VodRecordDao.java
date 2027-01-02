package com.github.tvbox.osc.cache;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface VodRecordDao {
    /** 复合主键 REPLACE 即整行 upsert（checkpoint 每 10 秒覆盖同一行）。 */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(VodRecord record);

    @Query("SELECT * FROM vodRecord WHERE apiUrl=:apiUrl ORDER BY updateTime DESC LIMIT :size")
    List<VodRecord> getAll(String apiUrl, int size);

    @Query("SELECT * FROM vodRecord WHERE apiUrl=:apiUrl ORDER BY updateTime DESC")
    LiveData<List<VodRecord>> observeHistory(String apiUrl);

    @Query("SELECT * FROM vodRecord WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId")
    VodRecord getVodRecord(String apiUrl, String sourceKey, String vodId);

    /** 再访详情刷新历史封面（签名地址过期后旧图拉不到）；地址没变不写，避免触发整表重发。pic 为 NULL 时显式判空才能补上。 */
    @Query("UPDATE vodRecord SET pic=:pic WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId AND (pic IS NULL OR pic != :pic)")
    int updatePic(String apiUrl, String sourceKey, String vodId, String pic);

    @Query("DELETE FROM vodRecord WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId")
    void delete(String apiUrl, String sourceKey, String vodId);

    /**
     * 同名合并：删同接口下同名（入库已 trim）的其它行。
     * 旧版全表读出逐条解析 dataJson 比名字，现在一列索引外扫描直接删。
     */
    @Query("DELETE FROM vodRecord WHERE apiUrl=:apiUrl AND name=:name "
            + "AND NOT (sourceKey=:sourceKey AND vodId=:vodId)")
    int deleteSameName(String apiUrl, String name, String sourceKey, String vodId);

    /** 备份 v2 全量导出/恢复：不分接口整表读写。 */
    @Query("SELECT * FROM vodRecord")
    List<VodRecord> getAllRows();

    @Query("DELETE FROM vodRecord")
    void deleteAllRows();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<VodRecord> records);

    @Query("SELECT COUNT(*) FROM vodRecord WHERE apiUrl=:apiUrl")
    int getCount(String apiUrl);

    /** 全部有历史的接口（改小上限时逐接口裁剪用）。 */
    @Query("SELECT DISTINCT apiUrl FROM vodRecord")
    List<String> getApiUrls();

    @Query("DELETE FROM vodRecord WHERE apiUrl=:apiUrl")
    void deleteAll(String apiUrl);

    /** 保留最新 size 条，其余删除（行值 IN 走 (apiUrl, updateTime) 索引序）。 */
    @Query("DELETE FROM vodRecord WHERE apiUrl=:apiUrl AND (sourceKey, vodId) NOT IN "
            + "(SELECT sourceKey, vodId FROM vodRecord WHERE apiUrl=:apiUrl "
            + "ORDER BY updateTime DESC LIMIT :size)")
    int reserver(String apiUrl, int size);
}
