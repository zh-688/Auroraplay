package com.github.tvbox.osc.mobile.ui.player

/**
 * 最低码率视轨锁定的会话状态合同（第 1 批关键合同测试抽取）：新集/新片起播
 * 默认锁最低轨，用户手动选视轨后解锁；只存会话内存、不落 Prefs，手动选择
 * 不带到下一集。同集重载（软硬解/DV/换解析/换线路/直播刷新）按集标识保留
 * 解锁与精确目标轨描述，切集/换片标识变化自动重新锁定并清掉描述。
 * 音轨/字幕手动选择不解除锁定。播放器侧的锁轨/恢复动作由 PlayerSession 按
 * [onPlay] 的返回值执行，这里只管状态，不碰播放器。
 *
 * [T] 是目标轨描述类型（生产为 MobileDecodeTrackSelector 的描述类），
 * 泛型化是为了纯逻辑可测，不把 Media3 类型带进状态机。
 */
internal class ManualVideoTrackLock<T> {

    var unlocked: Boolean = false
        private set

    /** 同集重载恢复精确手动目标轨；没有描述时调用方退回自适应解锁，不重新锁最低。 */
    var descriptor: T? = null
        private set

    private var episodeKey: String? = null

    /**
     * 起播一集：返回是否保留此前手动解锁（同集重载且此前已手动选轨）。
     * 不保留时重新锁定、记下新集标识、清掉旧目标轨描述。
     */
    fun onPlay(episodeKey: String): Boolean {
        val retain = unlocked && this.episodeKey == episodeKey
        if (!retain) {
            unlocked = false
            this.episodeKey = episodeKey
            descriptor = null
        }
        return retain
    }

    /** 手动视轨选择已真正生效（播放器接受）后解锁，并记下集标识与目标轨描述。 */
    fun onManualVideoTrackSelected(episodeKey: String?, descriptor: T?) {
        unlocked = true
        this.episodeKey = episodeKey
        this.descriptor = descriptor
    }

    /** 手动音轨/字幕选择（含字幕开关自动选首条）：不解除视轨锁定，状态原样不动。 */
    fun onNonVideoTrackSelected() = Unit

    companion object {
        /** 集标识：同一详情页内标题含集名，换线路/重载不变，切集/换片必变。 */
        fun episodeKeyOf(historyApi: String, title: String): String =
            historyApi + "\u0000" + title
    }
}
