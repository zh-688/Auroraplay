package com.github.tvbox.osc.cache;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface VodCollectDao {
    /** IGNORE：已收藏时保留原 updateTime，不因重复收藏刷新排序。 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(VodCollect record);

    @Query("SELECT * FROM vodCollect WHERE apiUrl=:apiUrl ORDER BY updateTime DESC")
    List<VodCollect> getAll(String apiUrl);

    @Query("SELECT * FROM vodCollect WHERE apiUrl=:apiUrl ORDER BY updateTime DESC")
    LiveData<List<VodCollect>> observeAll(String apiUrl);

    @Query("SELECT EXISTS(SELECT 1 FROM vodCollect WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId)")
    LiveData<Boolean> observeSaved(String apiUrl, String sourceKey, String vodId);

    @Query("SELECT * FROM vodCollect WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId")
    VodCollect getVodCollect(String apiUrl, String sourceKey, String vodId);

    /** 详情再访时刷新封面：签名封面地址会过期，收藏里存的旧地址拉不到图。 */
    @Query("UPDATE vodCollect SET pic=:pic WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId")
    void updatePic(String apiUrl, String sourceKey, String vodId, String pic);

    /**
     * 详情再访时同时刷新封面与名字（站源改名后收藏名跟着更新）。
     * 任一参数为空串时该列保持原值，空名字不覆盖旧名、空封面不擦旧图。
     */
    @Query("UPDATE vodCollect SET pic=CASE WHEN :pic='' THEN pic ELSE :pic END, "
            + "name=CASE WHEN :name='' THEN name ELSE :name END "
            + "WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId")
    void updatePicAndName(String apiUrl, String sourceKey, String vodId, String pic, String name);

    @Query("DELETE FROM vodCollect WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId")
    void delete(String apiUrl, String sourceKey, String vodId);

    /** 备份 v2 全量导出/恢复：不分接口整表读写（恢复用 REPLACE 整表替换）。 */
    @Query("SELECT * FROM vodCollect")
    List<VodCollect> getAllRows();

    @Query("DELETE FROM vodCollect")
    void deleteAllRows();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<VodCollect> records);

    /** 只清当前接口的收藏，与历史清空同规则，不动其它接口。 */
    @Query("DELETE FROM vodCollect WHERE apiUrl=:apiUrl")
    void deleteAll(String apiUrl);
}
