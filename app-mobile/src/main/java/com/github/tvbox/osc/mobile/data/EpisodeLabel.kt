package com.github.tvbox.osc.mobile.data

fun EpisodeDisplayMode.episodeLabel(episode: Episode, index: Int): String {
    // 集号匹配总开关关时选集直接显示原名，不按序号编「第N集」
    if (this == EpisodeDisplayMode.SOURCE || !EpisodeNumber.matchEnabled) {
        return episode.name.ifBlank { "第${index + 1}集" }
    }
    return "第${EpisodeNumber.parse(episode.name) ?: (index + 1)}集"
}
