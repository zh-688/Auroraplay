package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 低成本修复批次 C 的纯逻辑单测：
 * 1) 补页互斥被占时的待补标记（PendingLoadMore）；
 * 2) 收藏订阅停/重订判定（favoritesNeedsResubscribe）。
 * ViewModel 本体（Mutex 循环、Room 订阅取消）依赖 Android/Room，
 * 无法在本地单测里跑，靠代码走查 + 真机验证。
 */
class LowCostFixesCTest {

    // ---- 补页待补标记 ----

    @Test fun noMarkMeansNoRetry() {
        val pending = PendingLoadMore()
        assertFalse(pending.consume(currentGeneration = 3))
    }

    @Test fun markForCurrentGenerationRetriesOnce() {
        // 旧分类补页在飞时新分类（代次 4）主动补页被互斥挡下并记标记；
        // 旧补页释放后代次仍是 4，应重试一次。
        val pending = PendingLoadMore()
        pending.mark(generation = 4)
        assertTrue(pending.consume(currentGeneration = 4))
        // 消费即清除：同一批标记不会第二次触发，避免补页自循环。
        assertFalse(pending.consume(currentGeneration = 4))
    }

    @Test fun staleMarkIsDroppedAfterSwitchingAgain() {
        // 记标记后又切了分类（代次变 5）且新分类没再记标记：旧标记作废。
        val pending = PendingLoadMore()
        pending.mark(generation = 4)
        assertFalse(pending.consume(currentGeneration = 5))
        // 作废也清除，之后回到任何代次都不再触发。
        assertFalse(pending.consume(currentGeneration = 4))
    }

    @Test fun latestMarkWins() {
        // 连切分类时多次被挡：只认最后一次的代次。
        val pending = PendingLoadMore()
        pending.mark(generation = 4)
        pending.mark(generation = 5)
        assertTrue(pending.consume(currentGeneration = 5))
    }

    @Test fun markAfterConsumeWorksAgain() {
        // 一轮消费结束后，下一轮被挡仍能重新记标记并重试。
        val pending = PendingLoadMore()
        pending.mark(generation = 4)
        assertTrue(pending.consume(currentGeneration = 4))
        pending.mark(generation = 6)
        assertTrue(pending.consume(currentGeneration = 6))
    }

    // ---- 收藏订阅重订判定 ----

    @Test fun activeSubscriptionForSameApiIsKept() {
        // 收藏页内重复 loadFavorites：同接口且订阅活着，不重订免全量重发。
        assertFalse(
            favoritesNeedsResubscribe(
                currentApi = "api",
                requestedApi = "api",
                observerActive = true,
            ),
        )
    }

    @Test fun pausedSubscriptionResubscribesOnReturn() {
        // 离开收藏页 pauseFavorites 取消订阅后 observer 不再活跃，
        // 回页 loadFavorites 必须重订（状态保留只是不闪，数据靠重订刷新）。
        assertTrue(
            favoritesNeedsResubscribe(
                currentApi = "api",
                requestedApi = "api",
                observerActive = false,
            ),
        )
    }

    @Test fun apiSwitchAlwaysResubscribes() {
        // 切接口即使旧订阅还活着也要重订，收藏按接口隔离不串台。
        assertTrue(
            favoritesNeedsResubscribe(
                currentApi = "old-api",
                requestedApi = "new-api",
                observerActive = true,
            ),
        )
    }

    @Test fun firstLoadSubscribes() {
        assertTrue(
            favoritesNeedsResubscribe(
                currentApi = null,
                requestedApi = "api",
                observerActive = false,
            ),
        )
    }
}
