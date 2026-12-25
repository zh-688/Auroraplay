package com.github.tvbox.osc.mobile

import android.util.Log
import android.webkit.WebView
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.mobile.bootstrap.RestoreRestartActivity
import com.github.tvbox.osc.server.ControlManager
import com.github.tvbox.osc.util.HawkConfig
import com.orhanobut.hawk.Hawk
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import okio.Path.Companion.toPath

class MobileApp : App() {

    override fun onCreate() {
        if (RestoreRestartActivity.isRestartProcess(this)) return
        // 先把 WebView provider 初始化好，顺序必须在 super.onCreate() 之前。
        runCatching { android.webkit.WebSettings.getDefaultUserAgent(this) }
            .onSuccess { Log.i("WebViewBoot", "provider ready") }
            .onFailure { Log.e("WebViewBoot", "provider init failed", it) }
        super.onCreate()
    }

    override fun onClientCreate() {
        // 本地配置包（clan://）和 do=py 播放地址都依赖 9978 这个本机服务
        runCatching { ControlManager.get().startServer() }
        // 调试包打开 WebView DevTools（chrome://inspect / adb forward）
        if (BuildConfig.DEBUG) {
            runCatching { WebView.setWebContentsDebuggingEnabled(true) }
        }
        // 用 Ktor 引擎：Coil 的 okhttp 集成要 4.x，core 的 OkGo 要 3.x，同包名冲突
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                // 目录沿用 Coil 默认的 coil3_disk_cache，旧图不丢；上限由「存储与缓存」页设置（默认 512MB，重启生效）。
                // MobileApp 属于本体，不能引用界面插件里的 CachePrefs，按同一个键名读。
                .diskCache {
                    val mb = runCatching { Hawk.get("kp_cache_image_mb", 512) }.getOrNull() ?: 512
                    coil3.disk.DiskCache.Builder()
                        .directory(java.io.File(context.cacheDir, "coil3_disk_cache").absolutePath.toPath())
                        .maxSizeBytes(mb.coerceIn(64, 4096) * 1024L * 1024L)
                        .build()
                }
                .components {
                    // 带时间戳/签名的海报地址按去掉这些参数后的地址做缓存键，见 StableImageKeys
                    add(StableImageKeys)
                    add(KtorNetworkFetcherFactory(httpClient = { HttpClient(Android) }))
                    // assets 里的 SVG 直接按原文件渲染
                    add(coil3.svg.SvgDecoder.Factory())
                    // Android 9+ 的 GIF / 动图 WebP 用系统解码器。不能先注册 GifDecoder：
                    // 它会抢先接管 GIF，MovieDrawable 在极小绘制边界下可能创建出 0 尺寸位图。
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        add(coil3.gif.AnimatedImageDecoder.Factory())
                    } else {
                        add(coil3.gif.GifDecoder.Factory())
                    }
                }
                .build()
        }
    }

    override fun onPreferencesReady() {
        // 点播默认 SurfaceView 渲染，可在「设置 → 播放设置」改成 TextureView
        if (!Hawk.contains(HawkConfig.PLAY_RENDER)) Hawk.put(HawkConfig.PLAY_RENDER, 1)
    }

}
