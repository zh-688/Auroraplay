package com.github.tvbox.osc.mobile.data

fun EpisodeDisplayMode.episodeLabel(episode: Episode, index: Int): String {
    if (this == EpisodeDisplayMode.SOURCE) return episode.name.ifBlank { "第${index + 1}集" }
    return "第${EpisodeNumber.parse(episode.name) ?: (index + 1)}集"
}
