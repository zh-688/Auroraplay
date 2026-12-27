package com.github.tvbox.osc.mobile

import com.github.tvbox.osc.mobile.ui.AppToast

import android.graphics.Color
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
import com.github.tvbox.osc.mobile.security.ReleaseIntegrity
import com.github.tvbox.osc.mobile.ui.KoreplayApp
import com.github.tvbox.osc.mobile.ui.player.PipController
import com.github.tvbox.osc.mobile.ui.theme.ThemeState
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
class MainActivity : ComponentActivity(), MediaInfoProvider, me.jessyan.autosize.internal.CancelAdapt {

    private var uiMounted = false
    private var registeredWithAppManager = false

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
     * 密度：core 带进来的 AutoSize（TV 端屏幕适配用）会把「当前屏宽」硬换算成 360dp，横屏启动或
     * 转屏后回到前台时整屏只剩 360dp 宽、控件放大好几倍。移动端实现
     * [me.jessyan.autosize.internal.CancelAdapt] 退出 AutoSize，密度改由 Compose 根节点按短边计算
     * （见 KoreplayTheme 的 adaptiveDensity），转屏、折叠屏展开都实时跟随。
     */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        if (ReleaseIntegrity.failure != null) return
        val factor = ThemeState.config.value.fontScale.factor.also { ThemeState.appliedFontFactor = it }
        if (factor != 1f) {
            applyOverrideConfiguration(
                Configuration().apply { fontScale = newBase.resources.configuration.fontScale * factor },
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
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
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode =
                android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            // 无缝转屏：默认 ROTATION_ANIMATION_ROTATE 会截取旧窗口画面缩放旋转
            // 再与新布局交叉淡化——全屏返回详情时，长画幅视频在快照里先被缩放
            // 成小窗、再与落回布局叠出「缩小再扩大一下」，状态栏也等转屏动画
            // 结束才出现。前几轮改落回首帧尺寸/系统栏恢复时机都治不了这一层，
            // 因为缩放发生在系统动画里、不在应用帧序里。SEAMLESS 不截快照，
            // 内容直接按新方向重绘随屏幕转，状态栏与落回布局同帧出现；
            // 本应用自己处理 configChanges、转屏只重组不重建，正适合无缝模式。
            rotationAnimation =
                android.view.WindowManager.LayoutParams.ROTATION_ANIMATION_SEAMLESS
        }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !darkBars
            isAppearanceLightNavigationBars = !darkBars
        }
        super.onCreate(savedInstanceState)
        ReleaseIntegrity.startupFailure?.let {
            showStartupFailure(it)
            return
        }
        com.github.tvbox.osc.mobile.plugins.OpenSourceStarRepository.init(this)
        if (com.github.tvbox.osc.mobile.BuildConfig.DEBUG && intent?.getBooleanExtra("debug_skip_star_startup", false) == true) {
            com.github.tvbox.osc.mobile.plugins.OpenSourceStarRepository.dismissStartupForSession()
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
            .onSuccess { uiMounted = true }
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

    private fun mountUi() {
        PipController.attach(this)
        // 冷启动：首页快照趁 Compose 首帧之前在后台读好
        runCatching {
            if (com.github.tvbox.osc.mobile.cache.CachePrefs.homeInstant) {
                com.github.tvbox.osc.mobile.data.HomeSnapshotStore.prefetchLatest(
                    com.orhanobut.hawk.Hawk.get(com.github.tvbox.osc.util.HawkConfig.API_URL, ""),
                )
            }
        }
        setContent { KoreplayApp(onDecline = { finishFromUserBack() }) }
    }

    private fun publishExternalScriptIntent(intent: Intent): Boolean {
        val uris = ArrayList<Uri>()
        val scriptMime = intent.type?.lowercase()?.let {
            it == "text/x-python" || it == "text/javascript" ||
                it == "application/javascript" || it == "application/x-javascript"
        } == true
        intent.data?.let { if (scriptMime || isScriptUri(it)) uris += it }
        val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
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
        return path.endsWith(".py") || path.endsWith(".js")
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (uiMounted) PipController.onModeChanged(isInPictureInPictureMode)
    }

    override fun onDestroy() {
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
