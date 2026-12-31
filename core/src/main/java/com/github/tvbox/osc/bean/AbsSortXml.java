package com.github.tvbox.osc.bean;

import java.io.Serializable;
import java.util.List;

/**
 * @author pj567
 * @date :2020/12/18
 * @description:
 */
public class AbsSortXml implements Serializable {
    public String sourceKey;

    /** Request/parse failure, distinct from a successful response with no categories. */
    public transient boolean requestFailed;

    /** Categories loaded, but the separate home recommendation request failed. */
    public transient boolean recommendFailed;

    /**
     * 入缓存时刻（System.currentTimeMillis）。cacheSort 写入真联网结果时
     * 打上；seedSortCache 播种时打的是播种时刻。0 表示未经缓存路径
     * （直接回包/旧对象）。供首页判断缓存年龄、是否该真联网续期。
     */
    public transient long cachedAtMs;

    /**
     * true 表示这份分类是冷启动快照播种的（seedSortCache），不是真联网
     * homeContent 的结果；真联网结果经 cacheSort 写入时为 false。
     * 首页据此区分“快照顶着”与“已真联网续期”，别把播种当续期。
     */
    public transient boolean seeded;

    public MovieSort classes;

    public Movie list;

    public List<Movie.Video> videoList;
}
