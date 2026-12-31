package com.github.tvbox.osc.mobile.data

/** 首页入口的三种走法，判定只看快照在不在、分类还在不在、快照多旧。 */
internal enum class HomeEntryMode { KeepSnapshot, RevalidateSnapshot, Fresh }

/**
 * 首页快照的时间判定合同（第 1 批关键合同测试抽取）：纯函数，只吃时间戳与
 * 用户可调的三个时长（不联网 quiet / 自动换新 keep / 过期 expire，单位毫秒），
 * 不读时钟、不读设置。HomeViewModel/HomeSnapshotStore 负责取当前值后委托到
 * 这里，边界语义与抽取前逐字一致：
 * - 窗口是左闭右开 [0, window)：正好等于窗口时长就算够旧；时间戳在未来
 *   （年龄为负，改过系统时钟等）一律不算「够新」。
 * - quiet=0 表示不设不联网窗口：播种与快照旧页零流量都不成立。
 */
internal object HomeSnapshotPolicy {

    /** 年龄落在 [0, windowMs) 内才算窗口内够新。 */
    fun withinWindow(ageMs: Long, windowMs: Long): Boolean = ageMs in 0 until windowMs

    /**
     * 能不能靠快照播种跳过 homeContent 的时间部分：认分类上次真正联网确认的
     * 时间 [sortsValidatedAt]，不认快照 savedAt（分类页换新会续 savedAt，认它
     * 播种能一直续命）；同时不能超过自动换新时长，两个时长取更严的那个。
     * 任一时间戳没记过（<=0）都不播种。指纹/分类齐全等非时间条件在调用方。
     */
    fun canSeedByAge(
        shownSnapshotSavedAt: Long,
        sortsValidatedAt: Long,
        nowMs: Long,
        quietMs: Long,
        keepMs: Long,
    ): Boolean {
        if (shownSnapshotSavedAt <= 0 || sortsValidatedAt <= 0) return false
        return withinWindow(nowMs - sortsValidatedAt, minOf(quietMs, keepMs))
    }

    /**
     * 进首页走法：没快照全新加载；有快照、屏幕上有内容、不在文件夹里、当前
     * 分类还在且快照没超过自动换新时长，原样留着；其余停在原分类静默再验证
     * （快照里没有当前分类第一页时屏幕是空的转圈，留着不动永远出不来）。
     */
    fun entryMode(
        fromSnapshot: Boolean,
        hasContent: Boolean,
        folderOpen: Boolean,
        categoryExists: Boolean,
        snapshotAgeMs: Long,
        keepMs: Long,
    ): HomeEntryMode = when {
        !fromSnapshot -> HomeEntryMode.Fresh
        hasContent && !folderOpen && categoryExists &&
            withinWindow(snapshotAgeMs, keepMs) -> HomeEntryMode.KeepSnapshot
        else -> HomeEntryMode.RevalidateSnapshot
    }

    /**
     * 推荐能不能靠快照播种：认推荐自己上次联网确认的时间 [recommendAt]，
     * 超过自动换新时长（正好等于也算超）或没记过（老快照为 0）都不播种、
     * 强制联网重拉。推荐失败保留旧值时这个时间不续，失败久了自然触发重拉，
     * 不被分类确认时间带着续命。
     */
    fun canSeedRecommend(recommendAt: Long, nowMs: Long, keepMs: Long): Boolean =
        recommendAt > 0 && withinWindow(nowMs - recommendAt, keepMs)

    /**
     * 一次 homeContent 回来后，分类/推荐的联网确认时间记多少：
     * - 播种来的（[seeded]）不是联网确认，保持原时间 [previousAt] 不续；
     * - 命中进程内排序缓存的（[cachedAt] > 0）记缓存当初真正联网的时刻，
     *   不记现在——旧缓存（超过不联网窗口）更不能当真联网续期，窗口内
     *   反复命中也不能一格一格往后推；
     * - 其余是真联网，记现在。
     * [cachedAt]/[seeded] 来自 AbsSortXml 的 transient 字段（Lane A 契约：
     * cacheSort 写 cachedAt、seedSortCache 写 seeded）。
     */
    fun validatedAtAfterHome(seeded: Boolean, cachedAt: Long, nowMs: Long, previousAt: Long): Long = when {
        seeded -> previousAt
        cachedAt > 0 -> cachedAt
        else -> nowMs
    }

    /** 留着快照时要不要后台静默换新第一页：够旧（过不联网时长）才拉，零流量窗口内不跑。 */
    fun shouldRefreshQuietly(snapshotAgeMs: Long, quietMs: Long): Boolean =
        snapshotAgeMs >= quietMs

    /** 快照文件过期：超过 expireMs 没更新才算过期，正好等于不算；未来时间戳不算。 */
    fun isExpired(nowMs: Long, modifiedMs: Long, expireMs: Long): Boolean =
        nowMs - modifiedMs > expireMs
}
