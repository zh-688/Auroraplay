package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** C7/C8 守卫纯逻辑：文件夹 retry、简介链接复用、首页文件夹打开时机。 */
class FolderVodLinkGuardTest {

    @Test fun folderRetryAllowedAfterFailureEvenWithItems() {
        // 失败提示在、条目还没清干净：retry 不被旧条目挡死
        assertTrue(folderRetryAllowed(loading = false, message = "分类内容加载失败", itemCount = 5))
        assertTrue(folderRetryAllowed(loading = false, message = "这个分类还没有内容", itemCount = 0))
        assertTrue(folderRetryAllowed(loading = false, message = "", itemCount = 0))
        // 加载中不重复发；成功有条目且无提示时 retry 无意义
        assertFalse(folderRetryAllowed(loading = true, message = "分类内容加载失败", itemCount = 0))
        assertFalse(folderRetryAllowed(loading = false, message = "", itemCount = 5))
    }

    @Test fun vodLinkReuseOnlySameLinkLoadedOrLoading() {
        assertTrue(vodLinkReuseAllowed(sameLink = true, loaded = true, loading = false))
        assertTrue(vodLinkReuseAllowed(sameLink = true, loaded = false, loading = true))
        // 换了链接、或关闭后身份已清（sameLink 不成立）：重新拉
        assertFalse(vodLinkReuseAllowed(sameLink = false, loaded = true, loading = false))
        assertFalse(vodLinkReuseAllowed(sameLink = false, loaded = false, loading = true))
        assertFalse(vodLinkReuseAllowed(sameLink = true, loaded = false, loading = false))
    }

    @Test fun homeFolderOpenRejectedWhileSwitchingOrRefreshing() {
        assertTrue(homeFolderOpenAllowed(listSwitching = false, refreshing = false))
        // 切分类/筛选在飞（旧条目留屏）或下拉刷新在飞：条目与分类不一致，拒绝压栈
        assertFalse(homeFolderOpenAllowed(listSwitching = true, refreshing = false))
        assertFalse(homeFolderOpenAllowed(listSwitching = false, refreshing = true))
        assertFalse(homeFolderOpenAllowed(listSwitching = true, refreshing = true))
    }
}
