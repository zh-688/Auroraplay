package com.github.tvbox.osc.cache;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;

/**
 * 收藏（schema v3 起补 apiUrl）。
 *
 * <p>旧版只有 (sourceKey, vodId)：两个接口有同名站源+同 id 时收藏串台，
 * 在 A 接口收藏、切到 B 接口也显示已收藏。身份改为复合主键
 * (apiUrl, sourceKey, vodId)，与历史同一套隔离规则；
 * 排序索引 (apiUrl, updateTime) 供收藏列表走索引序。
 */
@Entity(tableName = "vodCollect",
        primaryKeys = {"apiUrl", "sourceKey", "vodId"},
        indices = @Index(value = {"apiUrl", "updateTime"}))
public class VodCollect {
    @NonNull
    public String apiUrl = "";
    @NonNull
    public String sourceKey = "";
    @NonNull
    public String vodId = "";
    public long updateTime;
    public String name;
    public String pic;
}
