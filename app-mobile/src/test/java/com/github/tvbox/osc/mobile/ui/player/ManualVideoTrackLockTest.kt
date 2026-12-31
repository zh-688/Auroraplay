package com.github.tvbox.osc.mobile.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 最低码率锁定合同：新集/新片默认锁最低轨，手动选视轨才解锁；同集重载保留
 * 解锁与目标轨描述，切集/换片重新锁定；音轨/字幕选择不解锁。
 */
class ManualVideoTrackLockTest {

    private fun key(title: String) = ManualVideoTrackLock.episodeKeyOf("接口", title)

    @Test fun episodeKeyDistinguishesEpisodeAndInterface() {
        assertEquals(key("片名 · 第1集"), ManualVideoTrackLock.episodeKeyOf("接口", "片名 · 第1集"))
        assertTrue(key("片名 · 第1集") != key("片名 · 第2集"))
        assertTrue(
            ManualVideoTrackLock.episodeKeyOf("接口甲", "片名") !=
                ManualVideoTrackLock.episodeKeyOf("接口乙", "片名"),
        )
        // 分隔符防拼接撞键：「接口+片」与「接+口片」不能同键
        assertTrue(
            ManualVideoTrackLock.episodeKeyOf("接口", "片名") !=
                ManualVideoTrackLock.episodeKeyOf("接", "口片名"),
        )
    }

    @Test fun newEpisodeStartsLockedAndManualVideoPickUnlocks() {
        val lock = ManualVideoTrackLock<String>()
        assertFalse(lock.unlocked)
        assertFalse("首播没有可保留的解锁", lock.onPlay(key("片名 · 第1集")))
        assertFalse(lock.unlocked)
        lock.onManualVideoTrackSelected(key("片名 · 第1集"), "高清轨描述")
        assertTrue(lock.unlocked)
        assertEquals("高清轨描述", lock.descriptor)
    }

    @Test fun sameEpisodeReloadRetainsUnlockAndDescriptor() {
        val lock = ManualVideoTrackLock<String>()
        lock.onPlay(key("片名 · 第1集"))
        lock.onManualVideoTrackSelected(key("片名 · 第1集"), "高清轨描述")
        // 换线路/换解析/软硬解重载：集标识不变，保留解锁并恢复精确目标轨
        assertTrue(lock.onPlay(key("片名 · 第1集")))
        assertTrue(lock.unlocked)
        assertEquals("高清轨描述", lock.descriptor)
        // 再次重载仍保留，不是一次性的
        assertTrue(lock.onPlay(key("片名 · 第1集")))
    }

    @Test fun switchingEpisodeOrTitleRelocksAndClearsDescriptor() {
        val lock = ManualVideoTrackLock<String>()
        lock.onPlay(key("片名 · 第1集"))
        lock.onManualVideoTrackSelected(key("片名 · 第1集"), "高清轨描述")
        // 切下一集：手动选择不带过去，重新锁最低
        assertFalse(lock.onPlay(key("片名 · 第2集")))
        assertFalse(lock.unlocked)
        assertNull(lock.descriptor)
        // 切回上一集也重新锁（只记当前集，不做历史记忆）
        assertFalse(lock.onPlay(key("片名 · 第1集")))
        assertFalse(lock.unlocked)
    }

    @Test fun audioAndSubtitlePicksNeverUnlock() {
        val lock = ManualVideoTrackLock<String>()
        lock.onPlay(key("片名 · 第1集"))
        lock.onNonVideoTrackSelected() // 手动音轨
        lock.onNonVideoTrackSelected() // 手动字幕/字幕开关自动选首条
        assertFalse(lock.unlocked)
        assertFalse(lock.onPlay(key("片名 · 第1集")))
        // 已解锁后选音轨/字幕也不动解锁与描述
        lock.onManualVideoTrackSelected(key("片名 · 第1集"), "高清轨描述")
        lock.onNonVideoTrackSelected()
        assertTrue(lock.unlocked)
        assertEquals("高清轨描述", lock.descriptor)
        assertTrue(lock.onPlay(key("片名 · 第1集")))
    }

    @Test fun unlockWithoutDescriptorStillRetainsOnReload() {
        // 播放器没给出目标描述时同集重载退回自适应解锁，不重新锁回最低
        val lock = ManualVideoTrackLock<String>()
        lock.onPlay(key("片名 · 第1集"))
        lock.onManualVideoTrackSelected(key("片名 · 第1集"), null)
        assertTrue(lock.onPlay(key("片名 · 第1集")))
        assertTrue(lock.unlocked)
        assertNull(lock.descriptor)
    }
}
