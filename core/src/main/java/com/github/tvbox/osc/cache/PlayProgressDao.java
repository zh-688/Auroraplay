package com.github.tvbox.osc.cache;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface PlayProgressDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void save(PlayProgress progress);

    @Query("SELECT * FROM playProgress WHERE `key`=:key")
    PlayProgress get(String key);

    /** 启动预载：只取最新 limit 条进内存（updateTime 索引序）。 */
    @Query("SELECT * FROM playProgress ORDER BY updateTime DESC LIMIT :limit")
    List<PlayProgress> getRecent(int limit);

    /** 备份 v2 全量导出/恢复：整表读写。 */
    @Query("SELECT * FROM playProgress")
    List<PlayProgress> getAllRows();

    @Query("DELETE FROM playProgress")
    void deleteAllRows();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<PlayProgress> records);

    /** 超限裁剪最旧的，进度表不再只增不删。 */
    @Query("DELETE FROM playProgress WHERE `key` NOT IN "
            + "(SELECT `key` FROM playProgress ORDER BY updateTime DESC LIMIT :limit)")
    int deleteBeyond(int limit);
}
