package com.github.tvbox.osc.data;

import androidx.room.Database;
import androidx.room.RoomDatabase;

import com.github.tvbox.osc.cache.PlayProgress;
import com.github.tvbox.osc.cache.PlayProgressDao;
import com.github.tvbox.osc.cache.VodCollect;
import com.github.tvbox.osc.cache.VodCollectDao;
import com.github.tvbox.osc.cache.VodRecord;
import com.github.tvbox.osc.cache.VodRecordDao;

/**
 * 拾光本地库，schema v3（存储批 2 一次到位）：
 * vodRecord 历史列化、vodCollect 补 apiUrl、playProgress 类型化进度，
 * 旧 cache 序列化 blob 表删除。版本与文件名/重置策略见 AppDataManager。
 */
@Database(entities = {VodRecord.class, VodCollect.class, PlayProgress.class}, version = 3)
public abstract class AppDataBase extends RoomDatabase {
    public abstract VodRecordDao getVodRecordDao();

    public abstract VodCollectDao getVodCollectDao();

    public abstract PlayProgressDao getPlayProgressDao();
}
