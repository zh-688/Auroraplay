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

    @Query("DELETE FROM vodCollect WHERE apiUrl=:apiUrl AND sourceKey=:sourceKey AND vodId=:vodId")
    void delete(String apiUrl, String sourceKey, String vodId);

    /** 只清当前接口的收藏，与历史清空同规则，不动其它接口。 */
    @Query("DELETE FROM vodCollect WHERE apiUrl=:apiUrl")
    void deleteAll(String apiUrl);
}
