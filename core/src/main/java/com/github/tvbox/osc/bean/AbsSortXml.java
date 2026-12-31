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

    public MovieSort classes;

    public Movie list;

    public List<Movie.Video> videoList;
}
