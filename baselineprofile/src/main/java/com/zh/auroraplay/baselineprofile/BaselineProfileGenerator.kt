package com.zh.auroraplay.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 拾光 Baseline Profile 生成旅程。
 *
 * 只走不依赖具体站源内容的路径：冷启动到首页、首页滑动、进搜索页再返回、
 * 进设置页再返回。详情/播放依赖站源与网络，自动化点选不稳定，不纳入；
 * 首页与设置覆盖了 Compose 首帧、列表、导航这些启动热路径。
 *
 * 采集时目标包是插件派生的 nonMinifiedRelease（未混淆），与正式包同包名
 * com.zh.auroraplay、同签名覆盖安装，数据保留；生成结束后需重装正式包。
 *
 * 注意：包内现存的 baseline-prof.txt / startup-prof.txt 是 2026-12-26
 * 采集的，之后已有一百五十余个提交（Python 3.13、minSdk 35、播放器复用
 * 等），热路径早就变了，旧 profile 只能算聊胜于无。重采必须连真机跑
 * （Android 13+ 免 root，手机/平板均可），VM 与 CI 都采不了；完整步骤见
 * docs/开发构建与发布.md「重采 Baseline / Startup Profile」一节。
 * 代码改动攒一批后重采一次即可，不必每批都采。
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    /** 冷启动路径，同时作为 Startup Profile（DEX 布局优化）采集。 */
    @Test
    fun startup() = rule.collect(
        packageName = TARGET_PACKAGE,
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait()
        waitHomeReady()
    }

    /** 首页滑动 + 搜索/设置往返，补启动之后的常用路径。 */
    @Test
    fun homeJourney() = rule.collect(
        packageName = TARGET_PACKAGE,
        includeInStartupProfile = false,
    ) {
        startActivityAndWait()
        waitHomeReady()

        // 首页上下滑动，覆盖海报列表的组合与图片加载路径
        val centerX = device.displayWidth / 2
        val lowerY = device.displayHeight * 3 / 4
        val upperY = device.displayHeight / 3
        device.swipe(centerX, lowerY, centerX, upperY, 20)
        device.waitForIdle()
        device.swipe(centerX, upperY, centerX, lowerY, 20)
        device.waitForIdle()

        // 进搜索页再返回（找不到入口时跳过，不让整轮采集失败）
        device.findObject(By.desc("搜索"))?.click()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()

        // 进设置页再返回；底部导航的 contentDescription 是入口名
        device.findObject(By.desc("设置"))?.click()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }

    /**
     * 等首页就绪，最多 10 秒。锚点取「搜索/设置/首页」任一：
     * 搜索入口可被顶部快捷入口配置收进「更多」，只等它会在那种配置下
     * 白等满 10 秒；底部导航的「设置/首页」描述恒在（除非用户把它们
     * 从导航里隐藏，那时退回等搜索）。等不到也不让整轮采集失败，
     * 固定等一小会儿让首帧与首页快照画完即可。
     */
    private fun MacrobenchmarkScope.waitHomeReady() {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            val ready = listOf("搜索", "设置", "首页").any { desc ->
                device.findObject(By.desc(desc)) != null
            }
            if (ready) break
            Thread.sleep(200)
        }
        device.waitForIdle()
    }

    private companion object {
        const val TARGET_PACKAGE = "com.zh.auroraplay"
    }
}
