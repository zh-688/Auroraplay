package com.github.tvbox.osc.cache;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * 每集播放进度（schema v3 起类型化，替代旧 cache 表的 Java 序列化 blob）。
 *
 * <p>key 是 PlayerSession 算的 "vod-progress:" + sha256(接口+站源+影片+线路+集)
 * 不透明串，身份语义不变；positionMs 是 INTEGER 列，不再序列化 Long。
 * updateTime 供启动预载取最新一批、超限裁剪最旧的（旧 cache 表无时间列，
 * 预载顺序不保证且只增不删）。
 */
@Entity(tableName = "playProgress", indices = @Index(value = {"updateTime"}))
public class PlayProgress {
    @PrimaryKey
    @NonNull
    public String key = "";
    public long positionMs;
    public long updateTime;
}
