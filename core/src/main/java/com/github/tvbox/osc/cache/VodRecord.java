package com.github.tvbox.osc.cache;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;

/**
 * 播放历史（schema v3 起列化）。
 *
 * <p>旧版整包 VodInfo 塞 dataJson 一列，列表/同名合并都要全表逐条解析；
 * 现在 VodInfo 的标量字段一列一个（seriesFlags/seriesMap 旧版落库时就剔除，
 * 续播靠 playFlag/playIndex/watched* 快照，列化后不变）。身份是复合主键
 * (apiUrl, sourceKey, vodId)：接口隔离由主键保证，不再靠可空列+唯一索引
 * （SQLite 唯一索引里 NULL 互不相等，老记录会串台/重复）。
 * 排序索引 (apiUrl, updateTime) 供历史列表与保留条数裁剪走索引序。
 */
@Entity(tableName = "vodRecord",
        primaryKeys = {"apiUrl", "sourceKey", "vodId"},
        indices = @Index(value = {"apiUrl", "updateTime"}))
public class VodRecord {
    @NonNull
    public String apiUrl = "";
    @NonNull
    public String sourceKey = "";
    @NonNull
    public String vodId = "";
    public long updateTime;
    /** 入库时已 trim 且非空（无名记录不进历史，见 RoomDataManger）。 */
    @NonNull
    public String name = "";
    public String pic;
    public String note;
    public String type;
    public String area;
    public String lang;
    public String actor;
    public String director;
    public String des;
    public String state;
    public String last;
    public String dt;
    public int tid;
    public int year;
    public String playFlag;
    public int playIndex;
    public String playNote = "";
    public String watchedEpisodeName = "";
    public int watchedEpisodeIndex = -1;
    public int watchedEpisodeCount;
    public long playPosition;
    public long totalDuration;
    public String playerCfg = "";
    public boolean reverseSort;
}
