package com.github.tvbox.osc.mobile

import com.github.tvbox.osc.mobile.data.PrefsKeys

import android.util.Log
import android.webkit.WebView
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.memoryCacheMaxSizePercentWhileInBackground
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.mobile.bootstrap.RestoreRestartActivity
import com.github.tvbox.osc.util.PrefsConfig
import com.github.tvbox.osc.util.Prefs
import okio.Path.Companion.toPath

class MobileApp : App() {

    override fun onCreate() {
        if (RestoreRestartActivity.isRestartProcess(this)) return
        // WebView provider 改为首次嗅探/网页源真正创建 WebView 时再初始化，
        // 不再占冷启动；本地服务同样由首次取地址（proxyUrl/clan/本地包）时按需启动。
        super.onCreate()
        val processStart = runCatching { android.os.Process.getStartElapsedRealtime() }.getOrDefault(0L)
        if (processStart > 0L) {
            Log.i("ColdStart", "app init ${android.os.SystemClock.elapsedRealtime() - processStart} ms")
        }
    }

    override fun onClientCreate() {
        // 视频磁盘缓存上限与开关和设置页共用同一个键，播放前注入；
        // 上限重启生效，开关在设置页切换时即时注入、重新进入播放生效。
        runCatching {
            val mb = Prefs.get(PrefsKeys.CACHE_VIDEO_MB, 512).coerceIn(64, 4096)
            xyz.doikki.videoplayer.exo.ExoMediaSourceHelper.setDiskCacheMaxBytes(mb * 1024L * 1024L)
            xyz.doikki.videoplayer.exo.ExoMediaSourceHelper.setDiskCacheEnabled(
                Prefs.get(PrefsKeys.CACHE_VIDEO_DISK, true)
            )
        }
        // 调试包打开 WebView DevTools（chrome://inspect / adb forward）
        if (BuildConfig.DEBUG) {
            runCatching { WebView.setWebContentsDebuggingEnabled(true) }
        }
        // 封面走 Coil 官方 OkHttp 网络包，但每次请求现取自有媒体客户端（代理/DNS/宽松证书与播放一致）
        SingletonImageLoader.setSafe { context ->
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
                // 目录沿用 Coil 默认的 coil3_disk_cache，旧图不丢；上限由「存储与缓存」页设置（默认 512MB，重启生效）。
                // 键名与设置页共用 PrefsKeys 单一定义。
                .diskCache {
                    val mb = runCatching { Prefs.get(PrefsKeys.CACHE_IMAGE_MB, 512) }.getOrNull() ?: 512
                    coil3.disk.DiskCache.Builder()
                        .directory(java.io.File(context.cacheDir, "coil3_disk_cache").absolutePath.toPath())
                        .maxSizeBytes(mb.coerceIn(64, 4096) * 1024L * 1024L)
                        .build()
                }
                .components {
                    // 带时间戳/签名的海报地址按去掉这些参数后的地址做缓存键，见 StableImageKeys
                    add(ImageRetry)
                    add(StableImageKeys)
                    add(OkHttpNetworkFetcherFactory(callFactory = { OkHttpImageCallFactory }))
                    // assets 里的 SVG 直接按原文件渲染
                    add(coil3.svg.SvgDecoder.Factory())
                    // GIF / 动图 WebP 用系统解码器（minSdk 29 恒可用）。不能先注册 GifDecoder：
                    // 它会抢先接管 GIF，MovieDrawable 在极小绘制边界下可能创建出 0 尺寸位图。
                    add(coil3.gif.AnimatedImageDecoder.Factory())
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

    override fun onPreferencesReady() {
        // 点播默认 SurfaceView 渲染，可在「设置 → 播放设置」改成 TextureView
        if (!Prefs.contains(PrefsConfig.PLAY_RENDER)) Prefs.put(PrefsConfig.PLAY_RENDER, 1)
    }

}
