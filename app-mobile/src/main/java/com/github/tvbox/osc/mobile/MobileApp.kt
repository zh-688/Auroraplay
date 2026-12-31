package com.github.tvbox.osc.mobile

import android.util.Log
import android.webkit.WebView
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.memoryCacheMaxSizePercentWhileInBackground
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.mobile.bootstrap.RestoreRestartActivity
import com.github.tvbox.osc.mobile.cache.CachePrefs
import com.github.tvbox.osc.mobile.data.HomeSnapshotStore
import com.github.tvbox.osc.mobile.data.backup.LocalBackupManager
import com.github.tvbox.osc.mobile.data.backup.RestoreGate
import com.github.tvbox.osc.mobile.data.backup.RestoreJournal
import com.github.tvbox.osc.mobile.ui.settings.restartAfterRestore
import com.github.tvbox.osc.mobile.ui.AppToast
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.mobile.ui.theme.applyAppNightMode
import com.github.tvbox.osc.util.HostToast
import com.github.tvbox.osc.util.Prefs
import com.github.tvbox.osc.util.PrefsConfig
import com.github.tvbox.osc.util.Settings
import okio.Path.Companion.toPath

class MobileApp : App() {

    override fun onCreate() {
        if (RestoreRestartActivity.isRestartProcess(this)) return
        // 上次恢复中途被杀会留下 journal：任何初始化前先关后台写入闸门，
        // 数据库/Prefs 就绪后（super.onCreate）界面起来前同步整轮重跑，
        // 不让混合态被读到、也不让旧进度盖回。无 journal 时零成本。
        val gateHeld = RestoreJournal.acquireGateIfPending(this)
        // WebView provider 改为首次嗅探/网页源真正创建 WebView 时再初始化，
        // 不再占冷启动；本地服务同样由首次取地址（proxyUrl/clan/本地包）时按需启动。
        super.onCreate()
        when (LocalBackupManager.recoverPendingRestore(this)) {
            LocalBackupManager.RestoreRecovery.RECOVERED -> {
                // 与正常恢复一致重启进程，清掉内存里的旧设置；闸门锁死
                // 到进程被杀为止，窗口期后台写入不盖回恢复结果。
                RestoreGate.latchClosed()
                AppToast.show(this, "已完成上次未完成的恢复，正在重新启动", long = true)
                restartAfterRestore(this)
            }
            LocalBackupManager.RestoreRecovery.FAILED_WILL_RETRY -> {
                if (gateHeld) RestoreGate.release()
                AppToast.show(this, "上次恢复未完成，下次打开将自动重试", long = true)
            }
            LocalBackupManager.RestoreRecovery.QUARANTINED -> {
                if (gateHeld) RestoreGate.release()
                AppToast.show(this, "上次恢复未能完成，请重新选择备份文件恢复", long = true)
            }
            else -> if (gateHeld) RestoreGate.release()
        }
        val processStart = runCatching { android.os.Process.getStartElapsedRealtime() }.getOrDefault(0L)
        if (processStart > 0L) {
            Log.i("ColdStart", "app init ${android.os.SystemClock.elapsedRealtime() - processStart} ms")
        }
    }

    override fun onPreferencesReady() {
        // jar/py/js 宿主提示统一走拾光胶囊，不再各弹系统 Toast。
        HostToast.register { context, text, longDuration ->
            AppToast.show(context, text, longDuration)
        }
        // 应用内深浅选择同步系统 per-app night mode：开屏/Toast/原生弹窗
        // 不再跟手机系统深浅走，选浅色全浅色、选深色全深色、跟随系统才跟系统。
        applyAppNightMode(this, ThemeState.config.value.mode)
        // 首页快照预读放在 Prefs 就绪的第一刻：后面还有 OkHttp/本地服务/
        // 数据库/界面挂载一串初始化，开屏这段时间正好让后台线程把快照
        // 文件读完解好，HomeViewModel 创建时直接铺上、首帧就是上次的
        // 首页。此前在 mountUi 里 setContent 前一刻才启动预读，线程刚起
        // 首帧就到了，prefetchedNow 多半还没读完，首帧先出加载态、快照
        // 随后整屏换上网格，开屏到主页多一次跳变。
        runCatching {
            if (CachePrefs.homeInstant) {
                HomeSnapshotStore.prefetchLatest(Prefs.get(PrefsConfig.API_URL, ""))
            }
        }
    }

    override fun onClientCreate() {
        // 视频磁盘缓存上限与开关和设置页共用同一个键，播放前注入；
        // 上限重启生效，开关在设置页切换时即时注入、重新进入播放生效。
        runCatching {
            val mb = CachePrefs.videoCacheMb
            com.github.tvbox.osc.player.exo.ExoMediaSourceHelper.setDiskCacheMaxBytes(mb * 1024L * 1024L)
            com.github.tvbox.osc.player.exo.ExoMediaSourceHelper.setDiskCacheEnabled(
                CachePrefs.videoDiskCache
            )
        }
        // 调试包打开 WebView DevTools（chrome://inspect / adb forward）
        if (BuildConfig.DEBUG) {
            runCatching { WebView.setWebContentsDebuggingEnabled(true) }
        }
        // 封面走 Coil 官方 OkHttp 网络包，但每次请求现取自有媒体客户端（代理/DNS/宽松证书与播放一致）
        // ImageRetry 短路前查磁盘缓存要拿到 DiskCache 实例：拦截器链拿不到 loader，
        // 这里把惰性引用注入——loader 建好时先注入 provider，磁盘缓存第一次被
        // 真正用到时才建实例并回填，顺序上不会让短路查不到（见 ImageRetry 注）。
        var imageDiskCache: coil3.disk.DiskCache? = null
        SingletonImageLoader.setSafe { context ->
            ImageRetry.diskCacheProvider = { imageDiskCache }
            ImageLoader.Builder(context)
                // 内存层显式封顶：堆的 15%、32~96MB 之间（默认 20% memoryClass，
                // 大堆机型上会涨到一百多 MB 跟播放器抢内存）。退后台只留 1/4，
                // 回前台不用全从磁盘重解码；内存真吃紧时 onTrimMemory 直接清。
                .memoryCache {
                    val cap = (Runtime.getRuntime().maxMemory() * 15 / 100)
                        .coerceIn(32L * 1024 * 1024, 96L * 1024 * 1024)
                    MemoryCache.Builder().maxSizeBytes(cap).build()
                }
                .memoryCacheMaxSizePercentWhileInBackground(0.25)
                // 目录沿用 Coil 默认的 coil3_disk_cache，旧图不丢；上限由「存储与缓存」页设置（注册表默认 512MB，重启生效）。
                .diskCache {
                    imageDiskCache ?: run {
                        val mb = runCatching { CachePrefs.imageCacheMb }.getOrNull() ?: Settings.CACHE_IMAGE_MB.defaultValue
                        coil3.disk.DiskCache.Builder()
                            .directory(java.io.File(context.cacheDir, "coil3_disk_cache").absolutePath.toPath())
                            .maxSizeBytes(mb * 1024L * 1024L)
                            .build()
                            .also { imageDiskCache = it }
                    }
                }
                .components {
                    // 带时间戳/签名的海报地址按去掉这些参数后的地址做缓存键，见 StableImageKeys
                    add(ImageRetry)
                    add(StableImageKeys)
                    add(OkHttpNetworkFetcherFactory(callFactory = { OkHttpImageCallFactory }))
                    // assets 里的 SVG 直接按原文件渲染
                    add(coil3.svg.SvgDecoder.Factory())
                    // GIF / 动图 WebP / 动图 HEIF 用自实现系统解码器（AnimatedImageDecoder，
                    // minSdk 35 恒有 ImageDecoder；coil-gif 已删，见该文件头注）。
                    add(AnimatedImageDecoder.Factory())
                }
                .build()
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // 前台内存临界/已退后台被系统点名时放掉封面内存层（磁盘层不动，
        // 回来从磁盘解码）；UI_HIDDEN 的常规收缩交给上面的后台比例。
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            runCatching { SingletonImageLoader.get(this).memoryCache?.clear() }
        }
    }

    // 点播渲染默认 SurfaceView 由注册表 PLAY_RENDER 默认值 1 给出，
    // 不再启动播种（此前 core 侧默认 0 靠播种盖住，现已统一）。

}
