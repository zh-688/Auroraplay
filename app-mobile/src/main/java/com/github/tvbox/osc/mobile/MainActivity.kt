package com.github.tvbox.osc.mobile

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.github.tvbox.osc.mobile.bootstrap.StartupFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.github.tvbox.osc.base.App
import com.github.tvbox.osc.base.MediaInfoProvider
import com.github.tvbox.osc.mobile.cache.CachePrefs
import com.github.tvbox.osc.mobile.data.HomeSnapshotStore
import com.github.tvbox.osc.mobile.security.ReleaseIntegrity
import com.github.tvbox.osc.mobile.ui.KoreplayApp
import com.github.tvbox.osc.mobile.ui.UiTimingLog
import com.github.tvbox.osc.mobile.ui.player.PipController
import androidx.compose.ui.graphics.toArgb
import com.github.tvbox.osc.mobile.ui.theme.Canvas
import com.github.tvbox.osc.mobile.ui.theme.NightCanvas
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
import com.github.tvbox.osc.mobile.ui.theme.fontFactor
import com.github.tvbox.osc.mobile.ui.theme.ThemeMode
import com.github.tvbox.osc.util.AppManager
import com.google.gson.JsonObject
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * spider 的弹幕自动匹配（wexautodanmu）通过本地代理的 /media 接口反向查询
 * 壳子当前播放的片名/集数。
 * 不实现 MediaInfoProvider、不注册 AppManager，接口的弹幕匹配就拿不到
 * 上下文、永远返回空。
 */
open class MainActivity : ComponentActivity(), MediaInfoProvider {

    private var uiMounted = false
    private var registeredWithAppManager = false

    /** Compose 首帧是否已经真正画过一遍（开屏保持条件用，主线程读写） */
    private var firstFrameDrawn = false

    /** 首帧等系统栏 inset 派发的已等帧数（兜底上限见 onPreDraw） */
    private var insetWaitFrames = 0

    /** 冷启动时当前接口地址（开屏保持条件每帧查，缓存住不反复读存储） */
    private var splashApiUrl = ""
    private var splashHomeInstant = false

    // targetSdk 37：当前接口是局域网地址时启动后申请一次；拒绝不挡日常使用，接口页切换时还会再问
    private val localNetworkPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) AppToast.show(this, "未授予局域网权限，局域网接口可能无法访问")
    }

    private val saveReport = registerForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val failure = ReleaseIntegrity.startupFailure
        if (uri != null && failure != null) exportStartupReport(failure, uri)
    }

    private fun exportStartupReport(failure: StartupFailure, destination: Uri?) {
        lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val report = failure.report(this@MainActivity)
                    if (destination != null) {
                        val out = contentResolver.openOutputStream(destination, "wt") ?: error("无法打开目标文件")
                        out.bufferedWriter(Charsets.UTF_8).use { it.write(report) }
                        null
                    } else {
                        val dir = File(cacheDir, "diagnostics_share")
                        check(dir.isDirectory || dir.mkdirs()) { "无法创建报告目录" }
                        File(dir, failure.filename).apply { writeText(report) }
                    }
                }
                if (file == null) AppToast.show(this@MainActivity, "诊断报告已保存")
                else {
                    val uri = androidx.core.content.FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", file)
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri("诊断报告", uri) }
                    startActivity(Intent.createChooser(send, "发送启动诊断报告"))
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (e: Exception) { AppToast.show(this@MainActivity, "导出失败：${e.message}", long = true) }
        }
    }

    private fun showStartupFailure(failure: StartupFailure) {
        // 诊断页不走 mountUi：直接放行开屏保持，免得开屏盖住诊断页不退
        firstFrameDrawn = true
        val pad = (20 * resources.displayMetrics.density).toInt()
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
        fun label(value: String, size: Float) = TextView(this).apply { text = value; textSize = size; setTextIsSelectable(true); column.addView(this) }
        fun action(title: String, click: () -> Unit) = Button(this).apply { text = title; setOnClickListener { click() }; column.addView(this) }
        label(failure.message, 21f)
        label("失败阶段：${failure.stage}\n${failure.error.javaClass.simpleName}：${failure.reason.take(600)}", 16f)
        label("请把诊断报告发给开发者，里面包含设备和完整异常堆栈。", 14f)
        action("分享诊断报告") { exportStartupReport(failure, null) }
        action("保存报告到文件") { saveReport.launch(failure.filename) }
        val scroll = ScrollView(this).apply { addView(column) }
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }
        setContentView(scroll)
    }

    companion object {
        /** 当前活着的主实例：三个桌面入口是不同子类，切模式后点新图标
         *  可能在同一任务叠出第二个实例，靠它在 onCreate 拦下。 */
        @Volatile internal var aliveInstance: MainActivity? = null

        private val _externalScriptUris = MutableSharedFlow<List<Uri>>(
            replay = 1,
            extraBufferCapacity = 8,
        )
        val externalScriptUris = _externalScriptUris.asSharedFlow()
    }

    /** Compose 的虚拟详情页承接 TV 独立 DetailActivity 的 finish 语义。 */
    internal var onSpiderFinish: (() -> Boolean)? = null

    /**
     * 主题字号倍率写进资源配置，弹窗/底部面板等独立窗口也能吃到。
     *
     * 密度：不做 AutoSize 式按屏宽硬换算（旧 TV 端适配会把横屏整屏压成 360dp、控件放大好几倍，
     * autosize 依赖已删）；密度由 Compose 根节点按短边计算（见 KoreplayTheme 的 adaptiveDensity），
     * 转屏、折叠屏展开都实时跟随。
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        if (ReleaseIntegrity.failure != null) return
        val factor = ThemeState.config.value.fontFactor.also { ThemeState.appliedFontFactor = it }
        if (factor != 1f) {
            applyOverrideConfiguration(
                Configuration().apply { fontScale = newBase.resources.configuration.fontScale * factor },
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val existing = aliveInstance
        if (existing != null && existing !== this && !existing.isFinishing && !existing.isDestroyed) {
            // 已有主实例在任务里：深链脚本先发布给它，自己立刻退出，
            // 任务前台露出的仍是原实例，不叠第二份界面/播放器。
            publishExternalScriptIntent(intent)
            finishFromUserBack()
            return
        }
        aliveInstance = this
        // 手动 edge-to-edge，不用 androidx enableEdgeToEdge：它会在 decor 里埋一个
        // 隐藏 View，onConfigurationChanged（转屏）时重跑 setUp，按启动时选定的
        // SystemBarStyle 把 isAppearanceLightStatusBars 写回去——浅色模式恒写深色图标，
        // 覆盖详情页黑条声明的浅色图标，时间/电量黑在黑底上看不见（前两轮双通道/
        // 定时刷新都刷在它重写之前，治标不治本）。紫映详情是独立 Activity、窗口隔离，
        // 拾光单 Activity 必须让图标明暗只有一个写者：页面声明仲裁（KoreplayApp applier）。
        // 这里只做与图标无关的三件事：内容铺满、栏透明、挖孔短边；图标初值按深浅模式
        // 写一次防首帧闪色，之后全部归声明仲裁。
        // isDark() 是 @Composable（跟随系统读 isSystemInDarkTheme），onCreate 里不能调，
        // 这里按 mode + 系统 uiMode 等价判断。
        val darkBars = when (ThemeState.config.value.mode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !darkBars
            isAppearanceLightNavigationBars = !darkBars
        }
        // 窗口底色换成主页画布色：开屏的象牙/暖棕只留在开屏本身，退出后
        // 首帧边缘、状态栏/导航栏区域和壁纸未到时露出的都是主页底色，
        // 不再有一帧暖色边框跟冷调主页打架。
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(
                (if (darkBars) NightCanvas else Canvas).toArgb(),
            ),
        )
        super.onCreate(savedInstanceState)
        // 开屏保持 + 退出接管：开屏先留到「首帧已画完且首页快照预读已定型」
        // 才退出。预读偶发慢一拍时，原先首帧先出加载态、快照随后整屏换上
        // 网格，封面再逐张淡入，叠起来就是「进主页先模糊一下再清晰」；
        // 现在那段时间停在开屏 logo 上，退出直接落到定型的主页。
        // 退出仍接管硬切，不播系统/厂商的图标缩放淡出。
        // 注意：setKeepOnScreenCondition 是 AndroidX 开屏库的方法，项目没引
        // 那个库；系统原生开屏（minSdk 35）只有退出监听。保持效果改用
        // 首帧绘制前拦截：快照预读没定型就拦下这一帧的绘制，开屏自然留着，
        // 内容在底下照常排版更新；定型后放行首帧，开屏退出硬切主页。
        // 卓易通等容器不支持时 runCatching 退回系统默认退出，不会卡开屏。
        splashApiUrl = runCatching {
            com.github.tvbox.osc.util.Prefs.get<String>(com.github.tvbox.osc.util.PrefsConfig.API_URL, "")
        }.getOrDefault("")
        splashHomeInstant = runCatching { CachePrefs.homeInstant }.getOrDefault(false)
        runCatching {
            val decor = window.decorView
            decor.viewTreeObserver.addOnPreDrawListener(
                object : android.view.ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        // 走到绘制前说明首帧已经排版完，只差画出来；
                        // 在这里置位，免得拦绘制时等不到 OnDraw 死等。
                        if (!firstFrameDrawn) {
                            firstFrameDrawn = true
                            UiTimingLog.log {
                                "firstFrame prefetchResolved=" +
                                    "${HomeSnapshotStore.prefetchResolved(splashApiUrl)}"
                            }
                        }
                        // 首帧还要等系统栏 inset 派发到齐：inset 未到时各页顶部
                        // 距离按 0 排版，先画出来就是顶部距离小、inset 到齐再
                        // 整体下移。等齐才放行，第一帧即最终距离。
                        // 兜底：容器/分屏等状态栏 inset 本来就是 0 的环境，
                        // 最多等 90 帧（约 1.5 秒）就放行，不卡开屏。
                        val insetsReady = decor.rootWindowInsets?.let {
                            it.getInsets(android.view.WindowInsets.Type.statusBars()).top > 0
                        } ?: false
                        if (splashReadyToExit() && (insetsReady || ++insetWaitFrames > 90)) {
                            if (!insetsReady) {
                                UiTimingLog.log { "firstFrame insetsWaitCap frames=$insetWaitFrames" }
                            }
                            if (decor.viewTreeObserver.isAlive) {
                                decor.viewTreeObserver.removeOnPreDrawListener(this)
                            }
                            return true
                        }
                        // 还没定型：拦下本帧并约下一帧再查，开屏继续留着
                        decor.postInvalidateOnAnimation()
                        return false
                    }
                },
            )
            splashScreen.setOnExitAnimationListener { provider ->
                UiTimingLog.log {
                    "splashExit firstFrame=$firstFrameDrawn " +
                        "prefetchResolved=${HomeSnapshotStore.prefetchResolved(splashApiUrl)}"
                }
                provider.remove()
            }
        }
        UiTimingLog.log {
            "coldCreate homeInstant=$splashHomeInstant apiBlank=${splashApiUrl.isBlank()} " +
                "prefetchResolved=${HomeSnapshotStore.prefetchResolved(splashApiUrl)} " +
                "motion=${ThemeState.config.value.motion}"
        }
        ReleaseIntegrity.startupFailure?.let {
            showStartupFailure(it)
            return
        }
        publishExternalScriptIntent(intent)
        // Compose installs its own callbacks after this one. This callback is the
        // fallback for a back press at the root screen, where finishing is valid.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finishFromUserBack()
            }
        })
        // /media 等本地代理回调靠 AppManager.currentActivity() 找到宿主 Activity
        AppManager.getInstance().addActivity(this)
        registeredWithAppManager = true
        // 内嵌界面挂载失败走启动诊断页，不静默黑屏
        runCatching { mountUi() }
            .onSuccess {
                uiMounted = true
                val apiUrl = runCatching {
                    com.github.tvbox.osc.util.Prefs.get<String>(com.github.tvbox.osc.util.PrefsConfig.API_URL, "")
                }.getOrNull()
                if (com.github.tvbox.osc.mobile.ui.local.LocalNetworkPermission.needsRequest(this, apiUrl)) {
                    localNetworkPermission.launch(
                        com.github.tvbox.osc.mobile.ui.local.LocalNetworkPermission.PERMISSION,
                    )
                }
            }
            .onFailure {
                android.util.Log.e("MainActivity", "ui mount failed", it)
                ReleaseIntegrity.rejectUi(it)
                ReleaseIntegrity.startupFailure?.let(::showStartupFailure)
            }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        publishExternalScriptIntent(intent)
    }

    /** 开屏能不能退：首帧画完，且快照预读定型（没开秒开/没接口直接放行） */
    private fun splashReadyToExit(): Boolean {
        if (!firstFrameDrawn) return false
        if (!splashHomeInstant || splashApiUrl.isBlank()) return true
        return HomeSnapshotStore.prefetchResolved(splashApiUrl)
    }

    private fun mountUi() {
        PipController.attach(this)
        // 首页快照预读已提前到 MobileApp.onPreferencesReady（Prefs 就绪
        // 第一刻），开屏期间读完，这里不再重复启动。
        setContent { KoreplayApp(onDecline = { finishFromUserBack() }) }
        // 首帧真正画过一遍才放开屏：OnDraw 在绘制中回调，置位后下一帧
        // 系统查保持条件时主页已经在窗口里，不会露出没画完的窗口。
        val decor = window.decorView
        decor.viewTreeObserver.addOnDrawListener(object : android.view.ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                if (firstFrameDrawn) return
                firstFrameDrawn = true
                UiTimingLog.log {
                    "firstFrame prefetchResolved=${HomeSnapshotStore.prefetchResolved(splashApiUrl)}"
                }
                decor.post { decor.viewTreeObserver.removeOnDrawListener(this) }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        // 回前台时序埋点：与冷启动同一条日志线，复现时看模糊出现在哪一步之后
        UiTimingLog.log { "resume firstFrame=$firstFrameDrawn hasFocus=${hasWindowFocus()}" }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        UiTimingLog.log { "windowFocus=$hasFocus firstFrame=$firstFrameDrawn" }
    }

    private fun publishExternalScriptIntent(intent: Intent): Boolean {
        val uris = ArrayList<Uri>()
        val scriptMime = intent.type?.lowercase()?.let {
            // 曙光不接 py、极光不接 js：打开方式误投也不进导入流程
            (!NoPy && it == "text/x-python") ||
                (!PyOnly && (it == "text/javascript" ||
                    it == "application/javascript" || it == "application/x-javascript"))
        } == true
        intent.data?.let { if (scriptMime || isScriptUri(it)) uris += it }
        val stream = intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        if (stream != null && (scriptMime || isScriptUri(stream))) uris += stream
        val clipData: ClipData? = intent.clipData
        if (clipData != null) {
            for (index in 0 until clipData.itemCount) {
                clipData.getItemAt(index).uri?.let { if (scriptMime || isScriptUri(it)) uris += it }
            }
        }
        if (uris.isNotEmpty()) _externalScriptUris.tryEmit(uris.distinct())
        return uris.isNotEmpty()
    }

    private fun isScriptUri(uri: Uri): Boolean {
        val path = uri.path.orEmpty().lowercase()
        return (!NoPy && path.endsWith(".py")) || (!PyOnly && path.endsWith(".js"))
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (uiMounted) PipController.onModeChanged(isInPictureInPictureMode)
    }

    override fun onDestroy() {
        if (aliveInstance === this) aliveInstance = null
        onSpiderFinish = null
        if (uiMounted) PipController.detach(this)
        uiMounted = false
        if (registeredWithAppManager) AppManager.getInstance().finishActivity(this)
        super.onDestroy()
    }

    /** 配置类 spider 会先关闭详情宿主，再在首页显示弹窗。 */
    override fun finish() {
        if (ReleaseIntegrity.startupFailure != null) {
            super.finish()
            return
        }
        runOnUiThread {
            if (onSpiderFinish?.invoke() == true) {
                android.util.Log.i("MobileVodClick", "finish=consumed-by-virtual-detail")
            } else {
                // 唯一 Activity 不能像 TV 的独立 DetailActivity 那样直接销毁。
                android.util.Log.w("MainActivity", "Blocked unexpected finish() call without virtual detail")
            }
        }
    }

    internal fun finishFromUserBack() {
        super.finish()
    }

    override fun getMediaInfo(): JsonObject = runCatching {
        val info = JsonObject()
        val vodInfo = App.getInstance().vodInfo
        info.addProperty("state", 3)
        info.addProperty("title", vodInfo?.name.orEmpty())
        val series = vodInfo?.seriesMap?.get(vodInfo.playFlag)
            ?.firstOrNull { it.selected }
            ?: vodInfo?.seriesMap?.values?.firstOrNull()?.firstOrNull()
        info.addProperty("artist", series?.name.orEmpty())
        info.addProperty("artwork", vodInfo?.pic.orEmpty())
        info
    }.getOrDefault(JsonObject())
}


/**
 * 三个桌面入口必须是真 Activity 子类，不能用 activity-alias：
 * alias 不支持 android:theme（写了被系统静默忽略），起始窗口主题
 * 永远取 targetActivity 本体，上一版开屏深浅因此没生效（真机实证）。
 * 子类各带显式浅/深/跟随系统主题，系统画开屏时直接按入口主题出。
 * 组件名与上一版别名相同，桌面图标位置与启用状态延续。
 * 任一时刻只启用与应用内选择对应的一个，同步见 AppNightMode。
 */
class MainActivityLight : MainActivity()
class MainActivityDark : MainActivity()
class MainActivitySystem : MainActivity()
