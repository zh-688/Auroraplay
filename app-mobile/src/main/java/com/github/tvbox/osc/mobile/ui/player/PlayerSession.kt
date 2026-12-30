package com.github.tvbox.osc.mobile.ui.player

import com.github.tvbox.osc.mobile.data.HawkKeys
import com.github.tvbox.osc.mobile.data.SubtitlePrefs

import com.github.tvbox.osc.mobile.ui.AppToast

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.ConnectivityManager
import android.os.Handler
import android.widget.Toast
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.PixelCopy
import android.view.View
import android.widget.FrameLayout
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.github.tvbox.osc.api.DanmakuApi
import com.github.tvbox.osc.bean.DanmuSearchResult
import com.github.tvbox.osc.cache.CacheManager
import com.github.tvbox.osc.mobile.data.ExternalSubtitle
import com.github.tvbox.osc.mobile.data.PlayRequest
import com.github.tvbox.osc.mobile.data.PlaybackHistory
import com.github.tvbox.osc.mobile.data.WatchTimeStore
import com.github.tvbox.osc.mobile.data.playback.MobilePlayResolver
import com.github.tvbox.osc.player.ExoPlayer
import com.github.tvbox.osc.player.MyVideoView
import com.github.tvbox.osc.player.TrackInfoBean
import com.github.tvbox.osc.player.danmu.DanmuController
import com.github.tvbox.osc.player.danmu.DanmuLoadController
import com.github.tvbox.osc.player.danmu.FrameDanmakuView
import com.github.tvbox.osc.player.danmu.FrameDanmuController
import com.github.tvbox.osc.player.danmu.DanmuStateListener
import com.github.tvbox.osc.subtitle.widget.SimpleSubtitleView
import com.github.tvbox.osc.event.RefreshEvent
import com.github.tvbox.osc.util.DanmuHelper
import com.github.tvbox.osc.util.HawkConfig
import com.github.tvbox.osc.util.MD5
import com.github.tvbox.osc.util.PlayerHelper
import com.orhanobut.hawk.Hawk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okio.ByteString.Companion.encodeUtf8
import kotlin.math.abs
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import org.json.JSONObject
import xyz.doikki.videoplayer.player.PlaybackEventLog
import xyz.doikki.videoplayer.player.ProgressManager
import xyz.doikki.videoplayer.player.VideoView


/** 音轨 / 视轨 / 内挂字幕 */
enum class TrackKind { Audio, Video, Subtitle }

/** 播放顺序 */
enum class RepeatMode(val label: String) {
    Order("顺序播放"),
    Loop("列表循环"),
    One("单集循环"),
}

/**
 * 一个播放会话：视频、弹幕、字幕三块视图都挂在它自己的宿主里。
 * 内嵌和全屏只是宿主尺寸不同，播放器实例始终是同一个，切全屏不重播。
 */
private const val PLAYBACK_ERROR_HINT = "播放出错，换条线路试试"

/** 播放参数 OSD 里需要视频轨格式的行（可见才取格式快照） */
private val VIDEO_FORMAT_KEYS = setOf("resolution", "frame_rate", "bitrate", "video_codec")
private val AUDIO_FORMAT_KEYS = setOf("audio_codec", "audio_spec")
private val TRACK_ROW_KEYS = setOf("video_track", "audio_track", "subtitle")

class PlayerSession(context: Context) {

    private fun xyz.doikki.videoplayer.player.AbstractPlayer?.installedExo(): ExoPlayer? =
        this as? ExoPlayer

    private val appContext = context.applicationContext

    /** 视频 + 弹幕 + 字幕，交给 Compose 的 AndroidView 承载 */
    val host = FrameLayout(context)

    val videoView = MyVideoView(context)

    /** 弹幕渲染引擎按设置挑：逐帧引擎跟随屏幕刷新，旧引擎保留作对照和回退 */
    private val frameDanmaku = DanmuHelper.useFrameEngine()
    private val danmakuView: android.view.View =
        if (frameDanmaku) FrameDanmakuView(context) else MobileDanmakuView(context)
    private val subtitleView = SimpleSubtitleView(context)
    /** 副字幕：第二层外挂文本渲染，与主字幕同屏；内挂轨只有一条解码通道，不能作副字幕 */
    private val secondarySubtitleView = SimpleSubtitleView(context)
    internal val exoSubtitleView = MobileSubtitleView(context)
    private var subtitleGeneration = 0
    private var aiCueJob: kotlinx.coroutines.Job? = null
    private var aiCueGeneration = 0
    private var aiCueKey: String? = null
    private var aiCueTranslated = false
    internal var externalSubtitleUrl by mutableStateOf("")
        private set
    /** 副字幕当前条（外挂/在线文本字幕），空 = 未开副字幕；切集清空需重选 */
    internal var secondarySubtitleUrl by mutableStateOf("")
        private set
    /** 在线字幕多选添加的（可删除），与源站外挂合并显示 */
    internal val addedExternalSubtitles = mutableStateListOf<ExternalSubtitle>()
    /** 本集在线字幕恢复模式：online/internal/off，空 = 无记录；决定起播字幕开关 */
    private var restoredSubtitleMode = ""
    internal val externalTextTracks: List<ExternalSubtitle>
        get() {
            val fromRequest = request?.let { active ->
                active.externalSubtitles.ifEmpty {
                    if (active.subtitle.isBlank()) emptyList() else listOf(ExternalSubtitle(active.subtitle))
                }.filterNot { isPgsSubtitle(it.url) }
            }.orEmpty()
            return (fromRequest + addedExternalSubtitles).distinctBy { it.url }
        }
    private var audioModeOverridden = false
    /**
     * 最低码率视轨锁定：新集/新片起播默认锁最低轨，用户手动选视轨后解锁。
     * 只存会话内存、不落 Hawk，手动选择不带到下一集；同集重载（软硬解/DV/换解析/
     * 换线路/直播刷新）按集标识保留解锁，切集/换片标识变化自动重新锁定。
     */
    private var manualVideoTrackUnlocked = false
    private var manualVideoTrackEpisodeKey: String? = null
    /** 同集重载恢复精确手动目标轨；只存会话内存，不落 Hawk。 */
    private var manualVideoTrackDescriptor:
        xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.ManualVideoTrackDescriptor? = null
    private var subtitleColorValue = android.graphics.Color.WHITE
    private var boundSubtitlePlayer: Any? = null
    private var danmuController: DanmuController? = null

    /** WS 实时弹幕：弹幕地址为 ws:// 时起连接，逐条推入弹幕层 */
    private var wsDanmaku: WsDanmakuService? = null

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var autoMatchKey: String? = null
    /** 预置画面：prepared 后立刻暂停，停在首帧 */
    private var pauseOnPrepared = false

    private val main = Handler(Looper.getMainLooper())
    private val watchTimer = PlaybackWatchTimer()
    private var watchTimeActive = false
    /** 前台有可见的进度/OSD 表面（控件/播放参数/屏显/迷你进度），由 PlayerHost 上报 */
    private var uiRefreshVisible = false
    /** Activity 是否在前台（ON_START/ON_STOP）；小窗期间仍是 STARTED，不算切后台 */
    private var foreground = true
    private val ticker = object : Runnable {
        override fun run() {
            updateWatchTime()
            syncProgress()
            scheduleTicker()
        }
    }

    /**
     * 1s ticker 门控。播放中（前台/后台播放/小窗）与准备/缓冲期照常跑：片尾自动
     * 下一集、历史检查点、观看时长、状态自愈都靠它。暂停时只有前台且控件/播放
     * 参数/屏显/迷你进度可见才跑（刷新缓冲百分比与网速）；暂停且 OSD 不可见、
     * 或切后台且没在播时停，不再每秒空转。恢复靠状态变化/回前台/界面重新可见时
     * [kickTicker] 立即补跑一拍再按门控决定去留。
     */
    private fun scheduleTicker() {
        main.removeCallbacks(ticker)
        val state = videoView.currentPlayState
        val alive = state != VideoView.STATE_IDLE &&
            state != VideoView.STATE_ERROR &&
            state != VideoView.STATE_PLAYBACK_COMPLETED
        if (!alive) return
        val advancing = videoView.isPlaying ||
            state == VideoView.STATE_PREPARING ||
            state == VideoView.STATE_BUFFERING
        if (advancing || (foreground && uiRefreshVisible)) {
            main.postDelayed(ticker, 1_000L)
        }
    }

    /** 立即同步一拍，之后由 ticker 自己按门控决定是否继续 */
    private fun kickTicker() {
        main.removeCallbacks(ticker)
        main.post(ticker)
    }

    /** PlayerHost 上报进度/OSD 表面显隐；变可见时立刻补一拍，免得数值停在旧值 */
    fun setUiRefreshVisible(visible: Boolean) {
        if (uiRefreshVisible == visible) return
        uiRefreshVisible = visible
        if (visible && foreground) kickTicker() else scheduleTicker()
    }

    var title by mutableStateOf("")
        private set
    var playing by mutableStateOf(false)
        private set
    var position by mutableLongStateOf(0L)
        private set
    var duration by mutableLongStateOf(0L)
        private set
    var buffered by mutableIntStateOf(0)
        private set
    /** 1s 轮询计数：暂停时 position/buffered 不变，靠它让播放参数 OSD 每秒重取实际码率 */
    var osdTick by mutableIntStateOf(0)
        private set
    var playState by mutableIntStateOf(VideoView.STATE_IDLE)
        private set
    var speed by mutableFloatStateOf(if (PlaybackPrefs.rememberSpeed) Hawk.get<Float>(HawkConfig.PLAY_SPEED, 1f) else 1f)
        private set
    var scale by mutableIntStateOf(Hawk.get<Int>(HawkConfig.PLAY_SCALE, 0))
        private set
    val engine: Int = 2
    /** 当前地址的解析器名，空 = 直连 */
    var parseFrom by mutableStateOf("")
        private set
    /** 能不能换解析：只有接口按解析列表（jx / VIP flag）解析的才算 */
    var canReparse by mutableStateOf(false)
        private set
    /** 换解析进行中，解析面板显示进度 */
    var reparseBusy by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set

    /** 出错后过一会儿还在错才提示：本地代理冷启动那次失败通常会被播放器自己重试掉 */
    private val errorWatchdog = Runnable {
        if (videoView.currentPlayState == VideoView.STATE_ERROR) {
            // A failed signed live URL must be resolved again, not opened in a loop.
            if (request?.isLive == true && !liveRecoveryAttempted) {
                liveRecoveryAttempted = true
                if (refreshLivePlayback()) return@Runnable
            }
            message = PLAYBACK_ERROR_HINT
        }
    }
    private var liveRecoveryAttempted = false
    private var pendingLiveRefresh: PlayRequest? = null
    var hasDanmaku by mutableStateOf(false)
        private set
    var danmakuOn by mutableStateOf(DanmuHelper.isOpen())
        private set
    var subtitleOn by mutableStateOf(false)
        private set
    /** 主字幕延时与设置页共用同一状态源（SubtitlePrefs 落盘），播放器里调完设置页同步 */
    var subtitleDelay: Long
        get() = SubtitlePrefs.delayMs
        set(value) { SubtitlePrefs.setDelayMs(value) }
    /** 副字幕延时，与主字幕分别控制；与设置页共用默认值，切集保留 */
    var secondarySubtitleDelay: Long
        get() = SubtitlePrefs.secondaryDelayMs
        set(value) { SubtitlePrefs.setSecondaryDelayMs(value) }
    var videoDecode by mutableIntStateOf(PlaybackPrefs.videoDecode)
        private set
    var audioDecode by mutableIntStateOf(PlaybackPrefs.audioDecode)
        private set
    var subtitlePosition by mutableIntStateOf(Hawk.get<Int>(HawkKeys.SUB_POS, 0))
        private set
    var subtitleOffsetPercent: Int
        get() = SubtitlePrefs.offsetPercent
        set(value) { SubtitlePrefs.setOffsetPercent(value) }
    var subtitleSize: Int
        get() = SubtitlePrefs.size
        set(value) { SubtitlePrefs.setSize(value) }
    var subtitleColor: Int
        get() = SubtitlePrefs.color
        set(value) { SubtitlePrefs.setColor(value) }
    var subtitleStroke: Boolean
        get() = SubtitlePrefs.stroke
        set(value) { SubtitlePrefs.setStroke(value) }
    var danmakuLines by mutableIntStateOf(DanmuHelper.getMaxLine())
        private set
    var danmakuScale by mutableFloatStateOf(DanmuHelper.getSizeScale())
        private set
    var danmakuSpeed by mutableFloatStateOf(DanmuHelper.getSpeed())
        private set
    var danmakuAlpha by mutableFloatStateOf(DanmuHelper.getAlpha())
        private set
    var danmakuStroke by mutableIntStateOf(DanmuHelper.getStroke())
        private set
    var danmakuMargin by mutableIntStateOf(DanmuHelper.getMargin())
        private set
    var muted by mutableStateOf(false)
    /** 视频本身宽高比，0 表示还没拿到 */
    var videoAspect by mutableFloatStateOf(0f)
        private set
    var videoSizeText by mutableStateOf("")
        private set
    /** 实时网速，字节/秒 */
    var tcpSpeed by mutableLongStateOf(0L)
        private set
    /** 本次播放已耗流量（字节）：当前一集起播以来播放器实际下载量，与网速同源计数，不估算 */
    var sessionTrafficBytes by mutableLongStateOf(0L)
        private set
    private var trafficBaselineBytes = 0L
    private var trafficEpisodeKey: String? = null
    /**
     * 此次播放时间（毫秒）：当前一集实际播放累计，暂停/缓冲不计；
     * 倍速按真实时间计（2 倍速看 10 分钟内容记 5 分钟），与观看统计同源同口径。
     * 切集重置，同集换线路/重载继续累加，与本次流量完全对齐。
     */
    var sessionPlayedMs by mutableLongStateOf(0L)
        private set
    var mirrored by mutableStateOf(false)
        private set
    var flipY by mutableStateOf(false)
        private set
    /** 纯音频：画面变透明，声音继续 */
    var audioOnly by mutableStateOf(false)
        private set
    /** 当前播放请求提供的封面、歌手和歌词行，供纯音频视觉层使用。 */
    var mediaPoster by mutableStateOf("")
        private set
    var singer by mutableStateOf("")
        private set
    var currentLyric by mutableStateOf("")
        private set
    var nextLyric by mutableStateOf("")
        private set
    var backgroundPlayback by mutableStateOf(Hawk.get<Boolean>(HawkKeys.BG_PLAY, false))
        private set
    var sleepMinutes by mutableIntStateOf(0)
        private set
    var skipIntro by mutableIntStateOf(0)
        private set
    var skipOutro by mutableIntStateOf(0)
        private set
    var repeat by mutableStateOf(RepeatMode.Order)
        private set
    var longPressSpeed by mutableFloatStateOf(PlaybackPrefs.longPressSpeed)
        private set
    var boostActive by mutableStateOf(false)
        private set
    var osdTime by mutableStateOf(Hawk.get<Boolean>(HawkKeys.OSD_TIME, true))
        private set
    var osdSpeed by mutableStateOf(Hawk.get<Boolean>(HawkKeys.OSD_SPEED, true))
        private set
    var osdProgress by mutableStateOf(Hawk.get<Boolean>(HawkKeys.OSD_PROGRESS, true))
        private set
    var osdTitle by mutableStateOf(Hawk.get<Boolean>(HawkKeys.OSD_TITLE, true))
        private set
    var osdFontSize by mutableIntStateOf(Hawk.get<Int>(HawkKeys.OSD_FONT, 12))
        private set
    /** 0 总是显示，1 仅非全屏，2 总是隐藏 */
    var bottomProgress by mutableIntStateOf(Hawk.get<Int>(HawkKeys.BOTTOM_PROGRESS, 0))
        private set
    private var sleepTask: Runnable = Runnable { }
    private var introApplied = false
    private var outroStopped = false

    /** 播完一集，交给页面决定下一集 */
    var onCompleted: (() -> Unit)? = null

    /** The detail owner can renew the current episode through playerContent. */
    var onRefreshLive: ((PlayRequest) -> Boolean)? = null







    /**
     * spider 的弹幕匹配是异步的：匹配完成后通过
     * /action?do=refresh&type=danmaku 发事件通知壳子用新地址重新加载。
     */
    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onRefreshEvent(event: RefreshEvent) {
        if (event.type != RefreshEvent.TYPE_DANMU_REFRESH) return
        val path = event.obj as? String ?: return
        val req = request ?: return
        if (path.isBlank()) return
        loadDanmaku(
            danmu = path,
            title = req.title.substringBefore(" · ").trim(),
            episode = req.title.substringAfter(" · ", "").trim(),
        )
    }

    private var request: PlayRequest? = null
    private var resumePosition = 0L
    private data class LyricLine(val at: Long, val text: String)
    private var lyricLines: List<LyricLine> = emptyList()

    var onHistoryProgress: ((media: PlayRequest, position: Long, duration: Long) -> Unit)? = null
    private var mediaRequest: PlayRequest? = null
    private var history: PlaybackHistory.Session? = null

    private fun progressKey(request: PlayRequest): String {
        val entry = request.historyEntry
        val identity = if (entry == null) request.url else listOf(
            entry.sourceKey, entry.id, entry.playFlag, entry.watchedEpisodeName, entry.playIndex
        ).joinToString("\u0000")
        return "vod-progress:" + "${request.historyApi}\u0000$identity".encodeUtf8().sha256().hex()
    }

    private val progress = object : ProgressManager() {
        override fun saveProgress(url: String, progress: Long) {
            // Live playback has no ProgressManager. The previous VOD can still
            // save here while play() switches this.request to the next stream.
            val media = mediaRequest ?: return
            if (url != progressKey(media)) return
            CacheManager.save(url, progress)
            history?.save(progress, duration)
            if (duration > 0) onHistoryProgress?.invoke(media, progress.coerceAtLeast(0L), duration)
        }

        override fun getSavedProgress(url: String): Long {
            // 设置里关掉「记忆播放进度」：每次从头播，进度照常保存
            if (request?.isLive == true || !PlaybackPrefs.resumeProgress) return 0L
            if (resumePosition > 0) return resumePosition
            val cache = CacheManager.getCache(url)
            return when (cache) {
                is Long -> cache
                is String -> cache.toLongOrNull() ?: 0L
                else -> 0L
            }
        }
    }

    /** 耳机拔出 / 蓝牙断开：外放之前先停住 */
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (PlaybackPrefs.noisyPause && videoView.isPlaying) {
                pause()
                message = "耳机已断开，已暂停"
            }
        }
    }

    /** 本次起播使用的渲染方式：设置页改了，下次起播才换 */
    private var activeRender = PlaybackPrefs.render

    /** 当前流量是否计费（移动数据），同一会话只提示一次 */
    private var meteredHinted = false

    /** 弹幕时延，毫秒；正值提前，负值延后 */
    var danmakuOffsetMs by mutableLongStateOf(Hawk.get<Long>(HawkKeys.DANMAKU_OFFSET, 0L))
        private set

    init {
        WatchTimeStore.initialize(appContext)
        EventBus.getDefault().register(this)
        host.setBackgroundColor(android.graphics.Color.BLACK)
        host.addView(videoView, FrameLayout.LayoutParams(-1, -1))
        danmakuView.isClickable = false
        danmakuView.isFocusable = false
        host.addView(danmakuView, FrameLayout.LayoutParams(-1, -1))
        subtitleView.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        subtitleView.setPadding(48, 0, 48, 0)
        subtitleView.setTextSize(subtitleSize.toFloat())
        subtitleView.visibility = View.GONE
        subtitleView.isClickable = false
        host.addView(
            subtitleView,
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL),
        )
        secondarySubtitleView.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        secondarySubtitleView.setPadding(48, 0, 48, 0)
        secondarySubtitleView.setTextSize(subtitleSize * 0.85f)
        secondarySubtitleView.visibility = View.GONE
        secondarySubtitleView.isClickable = false
        host.addView(
            secondarySubtitleView,
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL),
        )
        exoSubtitleView.visibility = View.GONE
        host.addView(exoSubtitleView, FrameLayout.LayoutParams(-1, -1))
        // 外挂字幕的留白按画面高度算：转屏、进出全屏后重新算一次
        host.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) layoutExternalSubtitle()
        }
        exoSubtitleView.setSubtitleSize(subtitleSize)
        applySubtitleOffset(subtitleOffsetPercent, persist = false)
        applySubtitleColor(subtitleColor)
        applySubtitleStroke()
        val danmuListener = DanmuStateListener { has -> hasDanmaku = has }
        danmuController = if (danmakuView is FrameDanmakuView) {
            danmakuView.setStatsEnabled(
                (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            )
            FrameDanmuController(videoView, danmuListener, danmakuView)
        } else {
            DanmuLoadController(videoView, danmuListener, danmakuView as MobileDanmakuView)
        }
        danmuController?.setTimeOffset(danmakuOffsetMs)
        videoView.setProgressManager(progress)
        videoView.setScreenScaleType(scale)
        videoView.addOnStateChangeListener(object : VideoView.OnStateChangeListener {
            override fun onPlayerStateChanged(playerState: Int) = Unit

            override fun onPlayStateChanged(state: Int) {
                // Settle the previous state before completion can start the next episode.
                updateWatchTime(playing = shouldCountWatchTime(state))
                playState = state
                // 本地代理冷启动时首包可能失败一次，播放器随后自己就播起来了；别把错误留在画面上
                if (state != VideoView.STATE_ERROR && message == PLAYBACK_ERROR_HINT) message = ""
                // doikki 的 Exo 封装在 seek 完成后只发 BUFFERED 不再发 PLAYING，
                // 这里用底层真实状态兜底，否则拖动快进后播放按钮会永远停在暂停
                playing = state == VideoView.STATE_PLAYING ||
                    (state == VideoView.STATE_BUFFERED && videoView.isPlaying)
                if (playing) history?.start()
                when (state) {
                    VideoView.STATE_PREPARED -> {
                        applyPlaybackSpeed()
                        duration = videoView.duration.coerceAtLeast(0L)
                        syncVideoSize()
                        bindSubtitle()
                        danmuController?.startIfReady()
                        if (resumePosition > 0 && request?.isLive != true && videoView.isSeekable) {
                            seekPlayerTo(resumePosition)
                        }
                        resumePosition = 0
                    }
                    VideoView.STATE_ERROR -> {
                        // 本地代理/分片首包偶尔失败一次，播放器自己会重试成功；
                        // 先不弹提示，等一会儿确认还是播不起来再报
                        message = ""
                        main.removeCallbacks(errorWatchdog)
                        main.postDelayed(errorWatchdog, 1500L)
                    }
                    VideoView.STATE_PLAYBACK_COMPLETED -> when {
                        request?.isLive == true -> {
                            // A live connection ending is not the end of an episode/quality.
                            if (!liveRecoveryAttempted) {
                                liveRecoveryAttempted = true
                                if (!refreshLivePlayback()) message = PLAYBACK_ERROR_HINT
                            } else message = PLAYBACK_ERROR_HINT
                        }
                        repeat == RepeatMode.One -> videoView.replay(true)
                        PlaybackPrefs.autoNext -> onCompleted?.invoke()
                        else -> message = "播放完毕"
                    }
                }
                // 预置画面：doikki 的 pause 只有真在播时才吃，没吃住就等下一次
                if (pauseOnPrepared && videoView.isPlaying) finishPrime()
                // 每次状态变化都推进一次弹幕加载。check() 若发生在起播前
                // （切集/搜索/自动匹配都是），pendingPrepare 要等到真正播放才开始，
                // 这里不补刀的话弹幕永远出不来
                danmuController?.startIfReady()
                // 状态变化立即补一拍同步，之后按门控决定是否继续 1s 轮询；
                // 后台通知也只在状态变化时刷新，不再靠定时重建
                kickTicker()
                BackgroundPlaybackService.refreshIfActive(this@PlayerSession)
            }
        })
        ContextCompat.registerReceiver(
            appContext,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /** 快进快退步长，毫秒（设置 → 播放设置） */
    val seekStepMs: Long get() = PlaybackPrefs.seekStep * 1000L

    /** 后台通知/MediaSession 读实时值，不依赖 1s ticker 是否在跑 */
    internal val livePositionMs: Long get() = videoView.currentPosition.coerceAtLeast(0L)
    internal val liveDurationMs: Long get() = videoView.duration.coerceAtLeast(0L)
    internal val livePlaying: Boolean get() = videoView.isPlaying
    internal val liveBuffering: Boolean
        get() = videoView.currentPlayState == VideoView.STATE_BUFFERING ||
            videoView.currentPlayState == VideoView.STATE_PREPARING
    /** 当前实际倍速（含长按临时倍速），系统按它推算通知进度 */
    internal val effectiveSpeed: Float get() = if (boostActive) longPressSpeed else speed

    fun skipBack() = skip(-seekStepMs)

    fun skipForward() = skip(seekStepMs)

    /** 换集/换片时 +1（重载、切画质），起播自动全屏按它判断「新的一次起播」 */
    var playToken by mutableIntStateOf(0)
        private set

    /** 起播：同一个 videoView 反复换地址，不新建实例 */
    fun play(request: PlayRequest) {
        updateWatchTime(playing = false, flush = true)
        clearSubtitleOutput()
        val previous = this.request
        // 集标识：同一详情页内标题含集名，换线路/重载不变，切集/换片必变。
        val episodeKey = request.historyApi + "\u0000" + request.title
        val retainVideoTrackUnlock = manualVideoTrackUnlocked &&
            manualVideoTrackEpisodeKey == episodeKey
        if (!retainVideoTrackUnlock) {
            manualVideoTrackUnlocked = false
            manualVideoTrackEpisodeKey = episodeKey
            manualVideoTrackDescriptor = null
        }
        val continuingLiveRecovery = pendingLiveRefresh?.title == request.title
        pendingLiveRefresh = null
        if (!continuingLiveRecovery) liveRecoveryAttempted = false
        this.request = request
        parseFrom = request.parseFrom.trim()
        canReparse = request.origin != null
        if (request.autoplay && previous?.title != request.title) playToken++
        pauseOnPrepared = !request.autoplay
        title = request.title
        mediaPoster = request.poster.trim()
        singer = request.singer.trim()
        lyricLines = parseLrc(request.lrc)
        currentLyric = ""
        nextLyric = lyricLines.firstOrNull()?.text.orEmpty()
        audioModeOverridden = false
        audioOnly = request.audioOnly || isAudioUrl(request.url)
        applyAudioOnlyView()
        message = ""
        if (parseFrom.isNotBlank()) toast("解析来自：$parseFrom")
        main.removeCallbacks(errorWatchdog)
        // 续播定位（历史/收藏点进来）：Room 记录的 playPosition 作为起播位置。
        // 尊重「记忆播放进度」开关；与 doikki 的 URL 缓存 getSavedProgress 互相兜底，
        // PREPARED 时统一 seek（缓存丢了这个仍生效）。切画质分支会再覆盖成当前进度。
        resumePosition = if (!request.isLive && PlaybackPrefs.resumeProgress) {
            request.startPositionMs.coerceAtLeast(0L)
        } else {
            0L
        }
        // 切画质：同集只换地址，起播前记住进度，
        // STATE_PREPARED 后 seek 回去；换集时标题不同，自然不走这段。
        // 带续播定位（startPositionMs）时以续播为准，不被"当前进度"覆盖。
        if (!request.isLive && request.startPositionMs <= 0 && previous != null && previous.historyApi == request.historyApi &&
            previous.title == request.title && (request.historyEntry == null || progressKey(previous) == progressKey(request)) &&
            previous.url != request.url && videoView.currentPlayState != VideoView.STATE_IDLE
        ) {
            resumePosition = videoView.currentPosition
        }
        PlayerHelper.updateCfg(videoView)
        activeRender = PlaybackPrefs.render
        // 换成 SurfaceView 后左右翻转失效，状态也一起清掉
        if (!canMirror && mirrored) {
            mirrored = false
            applyFlip()
        }
        videoView.setEnableAudioFocus(PlaybackPrefs.audioFocus)
        hintMeteredNetwork(request.url)
        // 本地代理和 spider 的弹幕自动匹配（wexautodanmu → /media）都从
        // App.getVodInfo() 读当前片名/集数，必须在起播前注入
        runCatching {
            val info = com.github.tvbox.osc.bean.VodInfo()
            info.name = request.title.substringBefore(" · ").trim()
            val episodeName = request.title.substringAfter(" · ", "").trim()
            val series = com.github.tvbox.osc.bean.VodInfo.VodSeries()
            series.name = episodeName
            series.url = request.url
            series.selected = true
            info.pic = ""
            info.playFlag = "mobile"
            info.playIndex = 0
            info.seriesMap = LinkedHashMap()
            info.seriesMap["mobile"] = listOf(series)
            com.github.tvbox.osc.base.App.getInstance().setVodInfo(info)
        }
        val captured = request
        // doikki 的 start() 在已播放状态只会继续旧流，setUrl 不会触发重新 prepare；
        // 切集/换线路必须先软释放回 IDLE（保留播放器实例复用），
        // start() 才会走 startPlay() 用新地址起播
        if (videoView.currentPlayState != VideoView.STATE_IDLE) {
            releasePlayer()
        }
        videoView.setLive(request.isLive)
        videoView.setProgressManager(if (request.isLive) null else progress)
        videoView.setScreenScaleType(scale)
        mediaRequest = request
        history = PlaybackHistory.Session(request)
        videoView.setProgressKey(progressKey(request))
        android.util.Log.i("Tvbox-runtime", "echo-play-headers: " + request.headers)
        // 本次流量口径：切集/换片/进详情播新一集时重置基线；同集换线路、重载、切画质、
        // 切解码继续累加（流量确实花了）。基线在旧流已释放、新流未起播时记，不串集。
        if (trafficEpisodeKey != episodeKey) {
            trafficEpisodeKey = episodeKey
            trafficBaselineBytes = xyz.doikki.videoplayer.exo.ExoMediaPlayer.downloadedBytesTotal()
            sessionTrafficBytes = 0L
            sessionPlayedMs = 0L
        }
        val playHeaders = HashMap(request.headers)
        videoView.setUrl(request.url, playHeaders)
        videoView.start()
        // 新播放器默认锁定最低码率视轨；同集重载且此前已手动选轨时恢复精确目标轨，
        // 没有目标描述时才退回自适应解锁，不重新锁回最低。
        if (retainVideoTrackUnlock) {
            val exo = videoView.mediaPlayer.installedExo()
            val descriptor = manualVideoTrackDescriptor
            if (descriptor != null) {
                exo?.restoreManualVideoTrack(descriptor)
            } else {
                exo?.unlockLowestVideoBitrate()
            }
        }
        // start() 已创建视频层，按实际渲染方式选择弹幕绘制线程。
        (danmakuView as? FrameDanmakuView)?.setSurfaceMode(videoView.surfaceView != null)
        // release 之后画面层是新建的，纯音频状态要再套一次
        applyAudioOnlyView()
        // 只预置画面：静音起播再暂停，避免抓首帧时出声
        if (pauseOnPrepared) videoView.setMute(true)
        // 只预置画面：缓冲期 pause 会被忽略，按拍轮询到真压住为止（最多约 5 秒）
        if (pauseOnPrepared) primePause(0)
        // spider 的 wexautodanmu 匹配依赖 title/episode 上下文，分别使用片名和集名，
        // 必须分开传，episode 传空会导致接口匹配拿不到剧名集数而返回空
        loadDanmaku(
            danmu = request.danmaku,
            title = request.title.substringBefore(" · ").trim(),
            episode = request.title.substringAfter(" · ", "").trim(),
            onFailed = {
                // 接口推送的弹幕加载失败（空结果/0 条）→ 回退自动匹配
                if (this@PlayerSession.request === captured) autoMatchDanmaku(captured, fromFallback = true)
            },
            onLoaded = { count ->
                if (request.danmaku.isNotBlank() && this@PlayerSession.request === captured) {
                    showLoadedToast(count, autoLoad = true)
                }
            },
        )
        autoMatchDanmaku(request)
        danmakuOn = DanmuHelper.isOpen()
        introApplied = false
        outroStopped = false
        val key = skipKey(request.title)
        skipIntro = Hawk.get<Int>(HawkKeys.skipIntro(key), 0)
        skipOutro = Hawk.get<Int>(HawkKeys.skipOutro(key), 0)
        if (skipIntro == 0 && skipOutro == 0) {
            // 旧版按「剧名 · 集名」存
            val episodeKey = request.title.ifBlank { request.url }
            skipIntro = Hawk.get<Int>(HawkKeys.skipIntro(episodeKey), 0)
            skipOutro = Hawk.get<Int>(HawkKeys.skipOutro(episodeKey), 0)
        }
        repeat = runCatching {
            RepeatMode.valueOf(Hawk.get<String>(HawkKeys.PLAY_REPEAT, RepeatMode.Order.name))
        }.getOrDefault(RepeatMode.Order)
        kickTicker()
        // 切集/换片标题变了，后台通知立刻跟上（服务没在跑时是空操作）
        BackgroundPlaybackService.refreshIfActive(this)
    }

    /**
     * 弹幕加载统一入口：
     * 地址是 ws:// / danmaku: 前缀 → 走 WS 实时弹幕连接；
     * 其余照旧 check→Parser 拉取解析。切集/换线路时旧连接在这里统一断开。
     */
    private fun loadDanmaku(
        danmu: String,
        title: String,
        episode: String,
        onFailed: (() -> Unit)? = null,
        onLoaded: ((Int) -> Unit)? = null,
    ) {
        val shifted = applyDanmakuOffset(danmu)
        val controller = danmuController
        if (controller == null) {
            onFailed?.invoke()
            return
        }
        if (DanmuLoadController.isWsDanmakuUrl(shifted)) {
            // 先 check（进 live 模式：挂上 hasDanmaku、清掉旧弹幕层、不触发解析）
            controller.check(shifted, title, episode, null)
            connectWsDanmaku(shifted)
            return
        }
        wsDanmaku?.close()
        val callback = if (onFailed != null || onLoaded != null) {
            object : DanmuLoadController.LoadCallback {
                override fun onFailed() {
                    onFailed?.invoke()
                }

                override fun onLoaded(count: Int) {
                    onLoaded?.invoke(count)
                }
            }
        } else null
        controller.check(shifted, title, episode, callback)
    }

    /** 移动数据起播提醒：每个播放会话只提示一次，本地/局域网地址不算 */
    private fun hintMeteredNetwork(url: String) {
        if (meteredHinted || !PlaybackPrefs.cellularHint) return
        val lower = url.lowercase()
        if (!lower.startsWith("http") || lower.contains("://127.0.0.1") || lower.contains("://localhost")) return
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        if (!cm.isActiveNetworkMetered) return
        meteredHinted = true
        AppToast.show(appContext, "正在使用移动数据播放，注意流量消耗")
    }

    /** 小窗里弹幕挤成一团，按设置收起；字幕保留。显隐归弹幕开关管，这里只动透明度 */
    fun onPipModeChanged(inPip: Boolean) {
        val hide = inPip && PlaybackPrefs.pipHideDanmaku
        // 逐帧引擎收起绘制层，同时保留弹幕内容和时钟。
        val frame = danmakuView as? FrameDanmakuView
        if (frame != null) frame.setSuppressed(hide) else danmakuView.alpha = if (hide) 0f else 1f
    }

    /** 预置画面：播起来再压住，停在首帧；seek 一拍确保解码器出过一帧 */
    private fun finishPrime() {
        videoView.pause()
        if (videoView.isPlaying) return
        pauseOnPrepared = false
        seekPlayerTo(videoView.currentPosition.coerceAtLeast(1L))
    }

    /** 预置画面：反复试到真的暂停住（缓冲期 pause 会被 doikki 忽略） */
    private fun primePause(attempt: Int) {
        if (!pauseOnPrepared) return
        if (attempt > 40) {
            pauseOnPrepared = false
            return
        }
        main.postDelayed({
            if (!pauseOnPrepared) return@postDelayed
            if (videoView.isPlaying) finishPrime()
            if (pauseOnPrepared) primePause(attempt + 1)
        }, 300)
    }

    /** 起连 WS 实时弹幕；每条消息解码后立即推入弹幕层 */
    private fun connectWsDanmaku(url: String) {
        val context = appContext
        if (wsDanmaku == null) {
            wsDanmaku = WsDanmakuService(
                context = context,
                onDanmaku = { content, mode, color, fontSize ->
                    danmuController?.addLiveDanmaku(content, mode, color, fontSize)
                },
                isActive = { danmuController != null },
            )
        }
        wsDanmaku?.connect(url)
        danmakuOn = DanmuHelper.isOpen()
    }

    fun togglePlay() {
        pauseOnPrepared = false
        videoView.setMute(muted)
        if (videoView.isPlaying) videoView.pause() else videoView.start()
        kickTicker()
    }

    fun play() {
        pauseOnPrepared = false
        videoView.setMute(muted)
        if (!videoView.isPlaying) videoView.start()
        kickTicker()
    }

    fun pause() {
        pauseOnPrepared = false
        if (videoView.isPlaying) videoView.pause()
        kickTicker()
    }

    /** 切到后台（且没开后台播放、没进小窗）时暂停，回前台接着播 */
    private var pausedByBackground = false

    fun onBackground() {
        foreground = false
        // Background audio and picture-in-picture keep counting while actually playing.
        updateWatchTime(flush = true)
        if (backgroundPlayback || !videoView.isPlaying) {
            // 后台播放照常跑 ticker（片尾/历史/观看时长）；后台暂停则停掉，不空转
            scheduleTicker()
            return
        }
        pausedByBackground = true
        pause()
        // 停 ticker 前把位置/历史同步到暂停点，之后后台不再每秒醒
        syncProgress()
        scheduleTicker()
    }

    fun onForeground() {
        foreground = true
        if (pausedByBackground) {
            pausedByBackground = false
            play()
        }
        // 回前台立刻补一拍，进度/OSD 不停在切后台时的旧值
        kickTicker()
    }

    fun toggleBackgroundPlayback() {
        updateBackgroundPlayback(!backgroundPlayback)
    }

    fun updateBackgroundPlayback(enabled: Boolean) {
        backgroundPlayback = enabled
        PlaybackPrefs.backgroundPlay = enabled
        if (!enabled) BackgroundPlaybackService.disable(appContext, this)
    }


    fun seekTo(ms: Long) {
        if (request?.isLive == true || !videoView.isSeekable) return
        // 时长还没拿到时不要钳位，否则会被压回 0
        val target = if (duration > 0) ms.coerceIn(0L, duration) else ms
        seekPlayerTo(target)
        position = target
        // 通知进度靠系统按锚点推算，seek 后必须重锚，否则通知进度停在旧位置
        BackgroundPlaybackService.refreshIfActive(this, force = true)
    }

    fun skip(ms: Long) = seekTo(videoView.currentPosition + ms)

    fun updateSpeed(value: Float) {
        speed = value
        Hawk.put(HawkConfig.PLAY_SPEED, value)
        applyPlaybackSpeed()
        BackgroundPlaybackService.refreshIfActive(this)
    }

    private fun applyPlaybackSpeed() {
        videoView.setSpeed(if (boostActive) longPressSpeed else speed)
    }

    /** 画面比例走 doikki 的 scale 类型 */
    fun updateScale(type: Int) {
        scale = type
        Hawk.put(HawkConfig.PLAY_SCALE, type)
        videoView.setScreenScaleType(type)
        syncVideoSize()
    }

    fun toggleMute() {
        muted = !muted
        videoView.setMute(muted)
    }

    fun tracks(kind: TrackKind): List<TrackInfoBean> {
        val player = videoView.mediaPlayer ?: return emptyList()
        val info = when {
            player is ExoPlayer -> player.trackInfo
            else -> null
        } ?: return emptyList()
        return when (kind) {
            TrackKind.Audio -> info.audio
            TrackKind.Video -> info.video
            TrackKind.Subtitle -> info.subtitle
        }
    }

    /**
     * 手动视轨接续：不 pause、不 seek，只改后续分片目标，已缓冲旧轨播完再接新轨；
     * 目标不在当前 selection 内时由播放器 override 回退（那一次重置）。
     * 音轨/字幕保持原行为：切轨后补一次 seek 回到原位置。
     */
    fun selectTrack(kind: TrackKind, bean: TrackInfoBean) {
        val player = videoView.mediaPlayer ?: return
        val key = MD5.string2MD5(request?.url.orEmpty())
        if (kind == TrackKind.Video && player is ExoPlayer) {
            updateWatchTime(playing = false)
            val applied = player.setTrack(bean, key, true)
            if (applied) {
                manualVideoTrackUnlocked = true
                manualVideoTrackEpisodeKey = request?.let {
                    it.historyApi + "\u0000" + it.title
                }
                manualVideoTrackDescriptor = player.manualVideoTrackDescriptor
            }
            return
        }
        val at = videoView.currentPosition
        val wasPlaying = videoView.isPlaying
        updateWatchTime(playing = false)
        player.pause()
        when {
            // 手动音轨/字幕、字幕开关自动选首条字幕都不解除视轨锁定。
            player is ExoPlayer -> player.setTrack(bean, key, false)
        }
        if (kind == TrackKind.Subtitle) {
            externalSubtitleUrl = ""
            subtitleView.reset()
            subtitleOn = true
            updateSubtitleVisibility()
            // 改用内挂字幕也记下来，同集再播不把在线字幕又套回来
            persistOnlineSubtitleChoice(mode = "internal")
        }
        main.postDelayed({
            updateWatchTime(playing = false)
            if (videoView.mediaPlayer !== player) return@postDelayed
            player.seekTo(at)
            if (wasPlaying) player.start()
        }, 200)
    }

    /** 字幕开关：内挂只切显示，外挂字幕走 SimpleSubtitleView */
    fun showSubtitle(show: Boolean) {
        subtitleOn = show
        updateSubtitleVisibility()
        // 手动关闭记下来，同集再播不自动恢复在线字幕；重新打开且当前是在线条则恢复 online
        if (!show) {
            persistOnlineSubtitleChoice(mode = "off")
        } else if (addedExternalSubtitles.any { it.url == externalSubtitleUrl }) {
            persistOnlineSubtitleChoice(mode = "online")
        }
        if (show && externalSubtitleUrl.isBlank()) {
            val internal = tracks(TrackKind.Subtitle)
            if (internal.isNotEmpty() && !beanSelected(internal)) {
                selectTrack(TrackKind.Subtitle, internal.first())
            }
        }
    }

    fun setSubtitleTextSize(size: Int) = setSubtitleTextSize(size, persist = true)

    fun setSubtitleTextSize(size: Int, persist: Boolean) {
        SubtitlePrefs.setSize(size, persist)
        subtitleView.setTextSize(subtitleSize.toFloat())
        secondarySubtitleView.setTextSize(subtitleSize * 0.85f)
        exoSubtitleView.setSubtitleSize(subtitleSize)
        // 字号变了 descent 补偿跟着变，贴底位置按新字号重算
        layoutExternalSubtitle()
    }

    /**
     * 字幕位置，0 低 / 1 中 / 2 高。内挂字幕（Exo）和外挂字幕（SimpleSubtitleView）用同一组比例，
     * 都按画面高度算：以前外挂字幕写的是固定像素（72 / 160 / 280），竖屏小窗里「高」会跑到画面中间以上，
     * 内挂字幕的比例又填反了，两种字幕同一档位置差得很远。
     */
    fun applySubtitlePosition(level: Int) {
        subtitlePosition = level.coerceIn(0, 2)
        Hawk.put(HawkKeys.SUB_POS, subtitlePosition)
        applySubtitleOffset((subtitleLift(subtitlePosition) * 100).toInt())
    }

    /** Relative to the original cue position; legacy low/middle/high map to 0/10/20%. */
    fun applySubtitleOffset(percent: Int, persist: Boolean = true) {
        SubtitlePrefs.setOffsetPercent(percent, persist)
        layoutExternalSubtitle()
        exoSubtitleView.setSubtitleOffset(subtitleOffsetPercent)
    }

    private fun layoutExternalSubtitle() {
        val height = host.height.takeIf { it > 0 } ?: run {
            subtitleView.setPadding(48, 0, 48, 0)
            subtitleView.translationY = 0f
            secondarySubtitleView.translationY = 0f
            return
        }
        // 0% = 最低部：文字基线贴视频视口底边，不留手势条安全距；
        // 上移百分比按视频视口高线性叠加。内挂字幕同一公式
        //（bottomPaddingFraction=0 + bottomPosition=百分比，SubtitlePainter
        // 同样补 descent 按基线锚定）。
        // 此前只把行高框底边贴到视口底：框内含 descent（给 g/y 下伸字母留的）
        // 加字体内边距，中文字形底边在基线上，看着离底还有一截，到不了最低部。
        // 字体内边距已在 SimpleSubtitleView 关掉，这里再减 descent；
        // 减完为负（0% 且无黑边）时 padding 不能为负，改用 translationY 下移。
        // 代价：0% 时下伸字母尾巴会被画面底裁掉，上移 1% 即可避开。
        val viewportHeight = exoSubtitleView.viewportHeightPx(host.width, height)
            .takeIf { it > 0 } ?: height
        val base = exoSubtitleView.viewportBottomGapPx(host.width, height) +
            (viewportHeight * subtitleOffsetPercent / 100f).toInt()
        applySubtitleBottom(subtitleView, base - subtitleView.paint.fontMetrics.descent.toInt())
        // 副字幕叠在主字幕上方：主字幕约两行高 + 间距，字号/上移跟随主字幕，
        // 基线锚定与主字幕同一套（减副字幕自己的 descent）
        val density = host.resources.displayMetrics.density
        val secondaryBottom = base + (subtitleSize * 2.8f * density).toInt() -
            secondarySubtitleView.paint.fontMetrics.descent.toInt()
        applySubtitleBottom(secondarySubtitleView, secondaryBottom)
    }

    /** 底距为负时 padding 钳到 0、超出部分用 translationY 下移补齐 */
    private fun applySubtitleBottom(view: SimpleSubtitleView, bottom: Int) {
        val padding = bottom.coerceAtLeast(0)
        if (view.paddingBottom != padding) view.setPadding(48, 0, 48, padding)
        view.translationY = (-bottom).coerceAtLeast(0).toFloat()
    }

    /** 字幕颜色，0 白 / 1 黄 / 2 粉 */
    fun applySubtitleColor(style: Int) {
        subtitleColor = style
        val color = when (subtitleColor) {
            1 -> android.graphics.Color.parseColor("#FFE873")
            2 -> android.graphics.Color.parseColor("#FFB6C1")
            else -> android.graphics.Color.WHITE
        }
        subtitleView.setTextColor(color)
        secondarySubtitleView.setTextColor(color)
        subtitleColorValue = color
        exoSubtitleView.setSubtitleStyle(color, subtitleStroke)
    }

    /** 字幕描边：内挂走 Media3 EDGE_TYPE_OUTLINE，外挂/副字幕走 SimpleSubtitleView 描边层 */
    fun toggleSubtitleStroke() {
        subtitleStroke = !subtitleStroke
        applySubtitleStroke()
    }

    /** 把当前描边状态应用到三层字幕；进播放时调用一次，设置页预先改的才生效 */
    private fun applySubtitleStroke() {
        exoSubtitleView.setSubtitleStyle(subtitleColorValue, subtitleStroke)
        subtitleView.setStrokeEnabled(subtitleStroke)
        secondarySubtitleView.setStrokeEnabled(subtitleStroke)
    }

    /** 请求头，播放地址页展示用 */
    fun requestHeaders(): List<Pair<String, String>> =
        request?.headers?.map { it.key to it.value }.orEmpty()

    /** 主字幕时间轴偏移，正数延后；只动主字幕（外挂层 + 内挂轨），副字幕延时独立 */
    fun shiftSubtitle(deltaMs: Long) {
        subtitleDelay = (subtitleDelay + deltaMs).coerceIn(-10_000L, 10_000L)
        subtitleView.setSubtitleDelay(subtitleDelay.toInt())
        videoView.mediaPlayer.installedExo()?.setInternalSubtitleDelay(subtitleDelay.toInt())
    }

    /** 副字幕时间轴偏移，正数延后；只动副字幕层 */
    fun shiftSecondarySubtitle(deltaMs: Long) {
        secondarySubtitleDelay = (secondarySubtitleDelay + deltaMs).coerceIn(-10_000L, 10_000L)
        secondarySubtitleView.setSubtitleDelay(secondarySubtitleDelay.toInt())
    }

    fun cycleDanmakuLines() {
        val next = if (DanmuHelper.getMaxLine() >= 6) 1 else DanmuHelper.getMaxLine() + 1
        DanmuHelper.setMaxLine(next)
        danmakuLines = next
        danmuController?.applySettings(false)
    }

    fun cycleDanmakuScale() {
        val steps = listOf(0.6f, 0.8f, 1f, 1.2f, 1.5f, 1.8f)
        val next = steps.firstOrNull { it > DanmuHelper.getSizeScale() + 0.01f } ?: steps.first()
        DanmuHelper.setSizeScale(next)
        danmakuScale = next
        danmuController?.applySettings(false)
    }

    fun cycleDanmakuSpeed() {
        val steps = listOf(1f, 1.25f, 1.5f, 1.75f, 2f, 0.75f)
        val next = steps.firstOrNull { it > DanmuHelper.getSpeed() + 0.01f } ?: steps.first()
        DanmuHelper.setSpeed(next)
        danmakuSpeed = next
        danmuController?.applySettings(false)
    }

    /** 外部改完 DanmuHelper 后实时应用到引擎（不重载弹幕） */
    fun refreshDanmakuSettings() {
        danmakuLines = DanmuHelper.getMaxLine()
        danmakuScale = DanmuHelper.getSizeScale()
        danmakuSpeed = DanmuHelper.getSpeed()
        danmakuAlpha = DanmuHelper.getAlpha()
        danmakuStroke = DanmuHelper.getStroke()
        danmakuMargin = DanmuHelper.getMargin()
        danmuController?.applySettings(false)
    }

    /** 配色/色池/字体/描边样式改动后调用：屏幕上的弹幕即时重画，不重载 */
    fun refreshDanmakuStyle() {
        danmuController?.applyStyleSettings()
    }

    /**
     * 弹幕设置滑条拖动中的实时预览：参数直推引擎，不落盘、不重载。
     * margin 面板里没有滑条，保持当前值。
     */
    fun previewDanmakuSettings(lines: Int, scale: Float, speed: Float, alpha: Float, stroke: Int) {
        danmuController?.applyLiveSettings(lines, speed, alpha, scale, stroke, DanmuHelper.getMargin())
        danmakuLines = lines
        danmakuScale = scale
        danmakuSpeed = speed
        danmakuAlpha = alpha
        danmakuStroke = stroke
    }

    /** 松手提交：这才写 Hawk 持久化；引擎值已实时生效，无需再应用 */
    fun commitDanmakuSettings(lines: Int, scale: Float, speed: Float, alpha: Float, stroke: Int) {
        DanmuHelper.setMaxLine(lines)
        DanmuHelper.setSizeScale(scale)
        DanmuHelper.setSpeed(speed)
        DanmuHelper.setAlpha(alpha)
        DanmuHelper.setStroke(stroke)
        danmakuLines = lines
        danmakuScale = scale
        danmakuSpeed = speed
        danmakuAlpha = alpha
        danmakuStroke = stroke
    }

    fun cycleDanmakuStroke() {
        val steps = listOf(0, 2, 3, 5, 7)
        val next = steps.firstOrNull { it > DanmuHelper.getStroke() } ?: steps.first()
        DanmuHelper.setStroke(next)
        danmakuStroke = next
        danmuController?.applySettings(false)
    }

    fun cycleDanmakuMargin() {
        val steps = listOf(0, 8, 16, 24, 32)
        val next = steps.firstOrNull { it > DanmuHelper.getMargin() } ?: steps.first()
        DanmuHelper.setMargin(next)
        danmakuMargin = next
        danmuController?.applySettings(false)
    }

    fun cycleDanmakuAlpha() {
        val steps = listOf(0.3f, 0.5f, 0.7f, 0.9f, 1f)
        val next = steps.firstOrNull { it > DanmuHelper.getAlpha() + 0.01f } ?: steps.first()
        DanmuHelper.setAlpha(next)
        danmakuAlpha = next
        danmuController?.applySettings(false)
    }

    fun toggleDanmaku(): Boolean {
        // 还没起播时控制器是空的，只翻开关，下次起播按它加载
        val on = danmuController?.toggle() ?: !DanmuHelper.isOpen()
        danmakuOn = on
        DanmuHelper.setOpen(on)
        return on
    }

    /** 当前集名，弹幕搜索带上去匹配更准 */
    var episodeTitle by mutableStateOf("")
        private set

    fun updateEpisodeTitle(name: String) {
        episodeTitle = name
    }

    /** 当前用的弹幕接口，面板里展示 */
    fun danmakuApiLabel(): String {
        val custom = com.github.tvbox.osc.api.DanmakuApi.getDisplayApiUrl()
        return if (custom.isBlank()) "未配置" else custom
    }

    /** LogVar 接口按集号查：集名先归一成数字，「01-4K」才不会变成 14 */
    private fun episodeQuery(name: String): String {
        val text = name.trim()
        return com.github.tvbox.osc.mobile.data.EpisodeNumber.parse(text)?.toString() ?: text
    }

    /** 搜弹幕，结果和错误都交给 UI */
    fun searchDanmaku(
        name: String,
        episode: String,
        onResult: (List<DanmuSearchResult>, String) -> Unit,
    ) {
        val keyword = name.trim()
        if (keyword.isEmpty()) {
            onResult(emptyList(), "片名为空")
            return
        }
        DanmakuApi.searchList(keyword, episodeQuery(episode), object : DanmakuApi.SearchListCallback {
            override fun onSuccess(results: List<DanmuSearchResult>) = onResult(results, "")

            override fun onError(msg: String) {
                message = msg
                onResult(emptyList(), msg.ifBlank { "搜索失败" })
            }
        })
    }

    /** 选中一条搜索结果，下载并装载弹幕 */
    fun useDanmaku(result: DanmuSearchResult) {
        DanmakuApi.loadSearchResult(result, object : DanmakuApi.SearchResultCallback {
            override fun onSuccess(danmu: String) {
                request?.danmaku = danmu
                danmakuOn = true
                DanmuHelper.setOpen(true)
                loadDanmaku(
                    danmu = danmu,
                    title = title,
                    episode = "",
                    onLoaded = { count -> showLoadedToast(count) },
                )
            }

            override fun onError(msg: String) {
                message = msg
            }
        })
    }

    /**
     * 弹幕搜索面板：直接装载一整段弹幕 XML。
     * 记下原文，弹幕时延改变时在 XML 层平移时间再装载，不修改弹幕引擎。
     * 装载前先开弹幕，因为关闭弹幕时直接 check 不会解析。
     */
    fun loadDanmakuXml(xml: String) {
        if (xml.isBlank()) {
            message = "未找到有效弹幕"
            return
        }
        val danmakuWasOn = DanmuHelper.isOpen()
        request?.danmaku = xml
        danmakuOn = true
        DanmuHelper.setOpen(true)
        if (!danmakuWasOn) DanmakuToast.show(appContext, "已自动开启弹幕")
        loadDanmaku(
            danmu = xml,
            title = title,
            episode = "",
            onLoaded = { count -> showLoadedToast(count) },
        )
    }

    fun setDanmakuOffset(ms: Long) {
        danmakuOffsetMs = ms.coerceIn(-7_200_000L, 7_200_000L)
        Hawk.put(HawkKeys.DANMAKU_OFFSET, danmakuOffsetMs)
        danmuController?.setTimeOffset(danmakuOffsetMs)
        message = if (danmakuOffsetMs == 0L) "弹幕时延已重置" else "弹幕时延：${formatDanmakuOffset(danmakuOffsetMs)}"
    }

    /** 时延走引擎时钟偏移，XML/http 都生效，不再改文本 */
    private fun applyDanmakuOffset(xml: String): String = xml

    /** "提前 1分30秒" 一类的短标签，时延按钮和提示共用 */
    fun formatDanmakuOffset(ms: Long): String {
        if (ms == 0L) return "无"
        val ahead = ms > 0
        val total = (abs(ms) / 1000L)
        val minutes = total / 60
        val seconds = total % 60
        val label = buildString {
            if (minutes > 0) append("${minutes}分")
            if (seconds > 0 || minutes == 0L) append("${seconds}秒")
        }
        return if (ahead) "提前 $label" else "延后 $label"
    }

    /**
     * 接口没带弹幕时自动匹配：走壳子的 LogVar 接口。
     * 全部落空提示「未找到匹配的弹幕」，同一集的相同提示去重。
     */
    private fun autoMatchDanmaku(request: PlayRequest, fromFallback: Boolean = false) {
        if (!fromFallback && request.danmaku.isNotBlank()) return
        val showName = request.title.substringBefore(" · ").trim()
        val episodeName = request.title.substringAfter(" · ", "").trim()
        if (showName.isBlank()) return
        // 集名可能都叫“正片”，用播放地址区分每一集，切集才会重新匹配
        val matchKey = request.url.ifBlank { request.title }
        if (autoMatchKey == matchKey) return
        autoMatchKey = matchKey
        android.util.Log.i("DanmakuAuto", "start title=${request.title} url=${request.url}")
        val captured = request
        autoMatchShellDanmaku(captured, matchKey)
    }

    private fun autoMatchShellDanmaku(captured: PlayRequest, matchKey: String) {
        if (!DanmakuApi.canSearch()) return
        val showName = captured.title.substringBefore(" · ").trim()
        DanmakuApi.search(showName, episodeQuery(captured.title.substringAfter(" · ", "")), object : DanmakuApi.SearchCallback {
            override fun onFound(url: String) {
                // 还在播这一集才挂，防止快速切集后旧匹配回来
                if (this@PlayerSession.request !== captured) return
                useAutoMatchedDanmaku(url)
            }

            override fun onNotFound() = showAutoMatchToastOnce(matchKey, "未找到匹配的弹幕")
        })
    }

    /** 自动匹配到的弹幕（http 地址、xml 或 ws:// 均可，loadDanmaku 统一分流） */
    fun useAutoMatchedDanmaku(danmu: String) {
        if (danmu.isBlank()) return
        request?.danmaku = danmu
        // 自动匹配不硬开弹幕：用户关掉过就保持关（弹幕已备好，打开开关即可显示）
        danmakuOn = DanmuHelper.isOpen()
        loadDanmaku(
            danmu = danmu,
            title = title,
            episode = "",
            onFailed = { showAutoMatchToastOnce(autoMatchKey, "未找到有效弹幕") },
            onLoaded = { count -> showLoadedToast(count) },
        )
    }

    /** 自动匹配提示去重：同一集同一文案只弹一次 */
    private var lastAutoMatchToastKey: String? = null

    private fun showAutoMatchToastOnce(key: String?, message: String) {
        val text = message.trim()
        if (text.isEmpty()) return
        val toastKey = "$key::$text"
        if (lastAutoMatchToastKey == toastKey) return
        lastAutoMatchToastKey = toastKey
        android.util.Log.i("DanmakuToast", text)
        DanmakuToast.show(appContext, text)
    }

    /**
     * 弹幕加载成功提示：地址加载「已自动加载」，
     * 自动匹配/搜索选中「已加载」；0 条不提示。
     */
    private fun showLoadedToast(count: Int, autoLoad: Boolean = false) {
        if (count <= 0) return
        val text = if (autoLoad) "已自动加载 $count 条弹幕" else "已加载 $count 条弹幕"
        android.util.Log.i("DanmakuToast", text)
        DanmakuToast.show(appContext, text)
    }

    fun clearMessage() {
        message = ""
    }

    /**
     * 换剧时立刻停掉上一部的播放和弹幕。
     * 不停的话旧剧会一直播到新剧解析完成起播，用户会看到旧剧画面残留。
     */







    fun stopForSwitch() {
        main.removeCallbacks(errorWatchdog)
        liveRecoveryAttempted = false
        pendingLiveRefresh = null
        clearSubtitleOutput()
        releasePlayer()
        wsDanmaku?.close()
        danmuController?.reset()
        hasDanmaku = false
        position = 0L
        duration = 0L
        buffered = 0
        tcpSpeed = 0L
        trafficEpisodeKey = null
        sessionTrafficBytes = 0L
        sessionPlayedMs = 0L
    }

    fun release() {
        onRefreshLive = null
        clearSubtitleOutput()
        backgroundPlayback = false
        BackgroundPlaybackService.disable(appContext, this)
        runCatching { appContext.unregisterReceiver(noisyReceiver) }
        ioScope.cancel()
        wsDanmaku?.close()
        wsDanmaku = null
        EventBus.getDefault().unregister(this)
        main.removeCallbacksAndMessages(null)
        danmuController?.destroy()
        danmuController = null
        runCatching { subtitleView.destroy() }
        runCatching { secondarySubtitleView.destroy() }
        // 退出详情：真释放播放器，不留复用实例。
        releasePlayer(hard = true)
    }

    private fun beanSelected(list: List<TrackInfoBean>) = list.any { it.selected }

    private fun bindSubtitle() {
        val player = videoView.mediaPlayer ?: return
        val firstBind = boundSubtitlePlayer !== player
        boundSubtitlePlayer = player
        subtitleView.bindToMediaPlayer(player)
        secondarySubtitleView.bindToMediaPlayer(player)
        if (firstBind) {
            externalSubtitleUrl = request?.subtitle.orEmpty()
            // 源站没给外挂字幕时，恢复这一集之前添加的在线字幕（文件已落盘，只记选择）。
            // 手动关闭/改用内挂的集只把条目带回面板，不自动套上；文件失效静默修剪。
            if (externalSubtitleUrl.isBlank()) restoreOnlineSubtitleChoice()
            if (!audioModeOverridden && player is ExoPlayer) {
                val info = player.trackInfo
                audioOnly = request?.audioOnly == true || isAudioUrl(request?.url.orEmpty()) ||
                    (info.audio.isNotEmpty() && info.video.isEmpty())
                applyAudioOnlyView()
            }
        }
        val external = externalSubtitleUrl
        val externalPgs = player is ExoPlayer && isPgsSubtitle(external)
        if (external.isNotBlank() && !externalPgs && firstBind) selectExternalSubtitle(external)
        if (player is ExoPlayer) {
            val generation = subtitleGeneration
            player.setOnCuesListener { cues ->
                handleInternalCues(cues.orEmpty(), generation)
            }
            player.setInternalSubtitleDelay(subtitleDelay.toInt())
            if (externalPgs) player.setExternalPgsSubtitle(external)
        }
        val internal = tracks(TrackKind.Subtitle).isNotEmpty()
        if (firstBind) {
            subtitleOn = when (restoredSubtitleMode) {
                "off" -> false
                "online" -> external.isNotBlank()
                "internal" -> internal
                else -> internal || external.isNotBlank()
            }
        }
        updateSubtitleVisibility()
    }

    /**
     * 在线字幕按集键：historyApi+源+片+集名，不含线路 playFlag，
     * 同集换线路/换解码重载仍恢复同一条，换集集名必变不误套；直播不记。
     */
    private fun onlineSubtitleEpisodeKey(): String {
        val req = request ?: return ""
        if (req.isLive || req.title.isBlank()) return ""
        val entry = req.historyEntry
        val identity = if (entry == null) {
            req.title
        } else {
            listOf(
                entry.sourceKey, entry.id,
                (entry.watchedEpisodeName ?: "").ifBlank { entry.playIndex.toString() },
            ).joinToString("\u0000")
        }
        return "online-subtitle:" + "${req.historyApi}\u0000$identity".encodeUtf8().sha256().hex()
    }

    private fun persistOnlineSubtitleChoice(mode: String) {
        if (addedExternalSubtitles.isEmpty()) return
        com.github.tvbox.osc.mobile.data.OnlineSubtitles.saveChoice(
            episodeKey = onlineSubtitleEpisodeKey(),
            items = addedExternalSubtitles.toList(),
            selectedUrl = externalSubtitleUrl,
            mode = mode,
        )
        restoredSubtitleMode = mode
    }

    /** 同集再播恢复在线字幕条目与当前条；文件被删/失效静默修剪，整集无可用则删记录 */
    private fun restoreOnlineSubtitleChoice() {
        val key = onlineSubtitleEpisodeKey()
        val saved = com.github.tvbox.osc.mobile.data.OnlineSubtitles.savedChoice(key) ?: return
        val existing = saved.items.filter { item ->
            item.url.startsWith("http://") || item.url.startsWith("https://") ||
                java.io.File(item.url.removePrefix("file://")).let { it.isFile && it.length() > 0 }
        }
        if (existing.isEmpty()) {
            com.github.tvbox.osc.mobile.data.OnlineSubtitles.clearChoice(key)
            return
        }
        addedExternalSubtitles.clear()
        addedExternalSubtitles.addAll(existing)
        restoredSubtitleMode = saved.mode
        if (saved.mode == "online") {
            val selected = existing.firstOrNull { it.url == saved.selectedUrl } ?: existing.first()
            externalSubtitleUrl = selected.url
        }
        if (existing.size != saved.items.size) {
            // 修剪结果写回，下次不用再判失效文件
            com.github.tvbox.osc.mobile.data.OnlineSubtitles.saveChoice(
                key, existing, externalSubtitleUrl, saved.mode,
            )
        }
    }

    /** 多选添加：全部入列，第一条设为当前，其余在字幕面板切换 */
    internal fun addExternalSubtitles(items: List<ExternalSubtitle>) {
        val fresh = items.filter { item -> addedExternalSubtitles.none { it.url == item.url } }
        addedExternalSubtitles.addAll(fresh)
        items.firstOrNull()?.let { selectExternalSubtitle(it.url) }
    }

    /** 删除已添加的在线字幕；删的是当前条则切到下一条，没有则关闭 */
    internal fun removeExternalSubtitle(url: String) {
        addedExternalSubtitles.removeAll { it.url == url }
        if (secondarySubtitleUrl == url) selectSecondarySubtitle("")
        if (externalSubtitleUrl == url) {
            val next = externalTextTracks.firstOrNull()
            if (next != null) selectExternalSubtitle(next.url) else {
                externalSubtitleUrl = ""
                subtitleView.reset()
                subtitleOn = false
                updateSubtitleVisibility()
            }
        }
        // 删除结果同步到按集记录；删光了整集记录一并清掉，下次不再恢复
        if (addedExternalSubtitles.isEmpty()) {
            com.github.tvbox.osc.mobile.data.OnlineSubtitles.clearChoice(onlineSubtitleEpisodeKey())
            restoredSubtitleMode = ""
        } else {
            persistOnlineSubtitleChoice(
                mode = if (addedExternalSubtitles.any { it.url == externalSubtitleUrl }) {
                    "online"
                } else {
                    restoredSubtitleMode.ifBlank { "off" }
                },
            )
        }
    }

    internal fun selectExternalSubtitle(url: String) {
        // 同一条不能既是主又是副
        if (secondarySubtitleUrl == url) selectSecondarySubtitle("")
        externalSubtitleUrl = url
        subtitleView.text = ""
        subtitleView.setSubtitlePath(url)
        subtitleOn = true
        updateSubtitleVisibility()
        // 在线添加的条目记为本集当前选择；源站外挂不记（源每次都会给）
        if (addedExternalSubtitles.any { it.url == url }) {
            persistOnlineSubtitleChoice(mode = "online")
        }
    }

    /** 选副字幕（外挂/在线文本条），传空关闭副字幕；主字幕不受影响 */
    internal fun selectSecondarySubtitle(url: String) {
        if (url.isNotBlank() && url == externalSubtitleUrl) return
        secondarySubtitleUrl = url
        secondarySubtitleView.text = ""
        if (url.isBlank()) {
            secondarySubtitleView.reset()
        } else {
            secondarySubtitleView.setSubtitlePath(url)
            secondarySubtitleView.setSubtitleDelay(secondarySubtitleDelay.toInt())
            subtitleOn = true
        }
        updateSubtitleVisibility()
    }

    private fun handleInternalCues(cues: List<androidx.media3.common.text.Cue>, generation: Int) {
        if (generation != subtitleGeneration) return
        exoSubtitleView.post {
            if (generation == subtitleGeneration) exoSubtitleView.setCues(cues)
        }
    }

    private fun isPgsSubtitle(uri: String): Boolean =
        android.net.Uri.parse(uri).path?.endsWith(".sup", ignoreCase = true) == true

    private fun updateSubtitleVisibility() {
        val useExo = videoView.mediaPlayer is ExoPlayer &&
            (externalSubtitleUrl.isBlank() || isPgsSubtitle(externalSubtitleUrl))
        exoSubtitleView.visibility = if (subtitleOn && useExo) View.VISIBLE else View.GONE
        subtitleView.visibility = if (subtitleOn && !useExo) View.VISIBLE else View.GONE
        secondarySubtitleView.visibility =
            if (subtitleOn && secondarySubtitleUrl.isNotBlank()) View.VISIBLE else View.GONE
        layoutExternalSubtitle()
    }

    private fun clearSubtitleOutput() {
        subtitleGeneration++
        boundSubtitlePlayer = null
        externalSubtitleUrl = ""
        addedExternalSubtitles.clear()
        restoredSubtitleMode = ""
        subtitleOn = false
        subtitleView.reset()
        secondarySubtitleUrl = ""
        // 副延时是设置页与播放器共用的默认值，切集不清空（副字幕条目本身仍清空重选）
        secondarySubtitleView.reset()
        secondarySubtitleView.text = ""
        secondarySubtitleView.visibility = View.GONE
        exoSubtitleView.clear()
        exoSubtitleView.visibility = View.GONE
        subtitleView.text = ""
        subtitleView.visibility = View.GONE
    }

    /** 底部软硬解按钮显示的当前档位名 */
    fun videoDecodeLabel(): String = when (videoDecode) {
        xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.HARDWARE -> "硬解"
        xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.SOFTWARE -> "软解"
        else -> "自动"
    }

    /**
     * 底部按钮两态切换：当前实际软解就切硬解，否则切软解；
     * 自动档保留在播放与解码面板/设置里选。切换保留进度重载当前集，
     * 让新解码器立刻生效，不用退出重进。
     */
    fun toggleVideoDecode() {
        val actual = videoView.mediaPlayer.installedExo()?.getPlaybackParams(setOf("decode_mode"))?.get("decode_mode")
        val target = if (videoDecode == xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.SOFTWARE ||
            (videoDecode == xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.AUTO && actual == "软解")
        ) {
            xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.HARDWARE
        } else {
            xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.SOFTWARE
        }
        updateVideoDecode(target)
    }

    fun updateVideoDecode(mode: Int) {
        if (mode == videoDecode) return
        PlaybackPrefs.videoDecode = mode
        videoDecode = PlaybackPrefs.videoDecode
        videoView.mediaPlayer.installedExo()?.setDecodeModes(audioDecode, videoDecode)
        message = "已切换${videoDecodeLabel()}"
        val current = request ?: return
        play(current.copy(startPositionMs = videoView.currentPosition, autoplay = videoView.isPlaying))
        // A decoder-policy restart must retain progress even when history resume is off.
        resumePosition = request?.startPositionMs?.coerceAtLeast(0L) ?: 0L
    }

    fun updateAudioDecode(mode: Int) {
        PlaybackPrefs.audioDecode = mode
        audioDecode = PlaybackPrefs.audioDecode
        videoView.mediaPlayer.installedExo()?.setDecodeModes(audioDecode, videoDecode)
    }

    private fun syncVideoSize() {
        if (audioOnly) {
            exoSubtitleView.setVideoGeometry(0, 0, scale)
            return
        }
        val size = videoView.videoSize
        if (size != null && size.size >= 2 && size[1] > 0) {
            val aspect = size[0].toFloat() / size[1]
            if (aspect > 0f) {
                videoAspect = aspect
                videoSizeText = "${size[0]}×${size[1]}"
                exoSubtitleView.setVideoGeometry(size[0], size[1], scale)
                // 视频视口几何变了，外挂字幕贴底位置按新视口重算
                layoutExternalSubtitle()
            }
        }
    }

    /** 截当前画面存相册 */
    fun screenshot() {
        val surface = videoView.surfaceView
        if (surface == null) {
            val bitmap = runCatching { videoView.doScreenShot() }.getOrNull()
            if (bitmap == null) {
                message = "当前渲染方式不支持截图"
                return
            }
            saveScreenshot(bitmap)
            return
        }
        if (surface.width <= 0 || surface.height <= 0) {
            message = "画面还没准备好"
            return
        }
        val bitmap = android.graphics.Bitmap.createBitmap(
            surface.width, surface.height, android.graphics.Bitmap.Config.ARGB_8888,
        )
        PixelCopy.request(surface, bitmap, { result ->
            if (result == PixelCopy.SUCCESS) {
                saveScreenshot(bitmap)
            } else {
                bitmap.recycle()
                message = "截图失败"
            }
        }, main)
    }

    private fun saveScreenshot(bitmap: android.graphics.Bitmap) {
        main.post {
            val ok = runCatching { saveToGallery(bitmap) }.getOrDefault(false)
            bitmap.recycle()
            message = if (ok) "截图已保存到相册" else "截图保存失败"
        }
    }

    private fun saveToGallery(bitmap: android.graphics.Bitmap): Boolean {
        val name = "shiguang_${System.currentTimeMillis()}.jpg"
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                android.os.Environment.DIRECTORY_PICTURES + "/拾光",
            )
        }
        val uri = appContext.contentResolver.insert(
            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values,
        ) ?: return false
        appContext.contentResolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
        } ?: return false
        return true
    }

    /** 左右镜像 */
    fun toggleMirror() {
        mirrored = !mirrored
        applyFlip()
    }

    /** 上下镜像：转 180° 再左右镜像就是上下翻 */
    fun toggleFlipY() {
        flipY = !flipY
        applyFlip()
    }

    /** 左右翻转靠 scaleX(-1)，SurfaceView 渲染时不生效 */
    val canMirror: Boolean get() = activeRender == 0

    private fun applyFlip() {
        videoView.setRotation(if (flipY) 180f else 0f)
        videoView.setMirrorRotation(mirrored != flipY)
    }

    /** 纯音频模式 */
    fun toggleAudioOnly() {
        audioModeOverridden = true
        audioOnly = !audioOnly
        applyAudioOnlyView()
    }

    /** 纯音频时连画面层一起收起：SurfaceView 不受 alpha 影响 */
    private fun applyAudioOnlyView() {
        host.setBackgroundColor(if (audioOnly) android.graphics.Color.TRANSPARENT else android.graphics.Color.BLACK)
        danmakuView.alpha = if (audioOnly) 0f else 1f
        videoView.alpha = if (audioOnly) 0f else 1f
        videoView.setRenderViewVisible(!audioOnly)
        syncVideoSize()
    }

    private fun isAudioUrl(raw: String): Boolean {
        val path = raw.substringBefore('?').substringBefore('#').lowercase()
        return listOf(".mp3", ".flac", ".m4a", ".aac", ".wav", ".ogg", ".opus")
            .any(path::endsWith) || path.startsWith("mp3://")
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        if (raw.isBlank() || raw.trimStart().startsWith("http://") || raw.trimStart().startsWith("https://")) {
            return emptyList()
        }
        val pattern = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
        return raw.lineSequence().flatMap { line ->
            val matches = pattern.findAll(line).toList()
            if (matches.isEmpty()) return@flatMap emptySequence()
            val text = line.substring(matches.last().range.last + 1).trim()
            if (text.isBlank()) return@flatMap emptySequence()
            matches.asSequence().mapNotNull { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
                val seconds = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                val fraction = match.groupValues[3].toLongOrNull() ?: 0L
                val millis = if (match.groupValues[3].length <= 2) fraction * 10 else fraction
                LyricLine((minutes * 60 + seconds) * 1000 + millis, text)
            }
        }.sortedBy { it.at }.toList()
    }

    private fun updateCurrentLyric(at: Long) {
        if (lyricLines.isEmpty()) {
            if (currentLyric.isNotEmpty()) currentLyric = ""
            if (nextLyric.isNotEmpty()) nextLyric = ""
            return
        }
        val currentIndex = lyricLines.indexOfLast { it.at <= at }
        val line = lyricLines.getOrNull(currentIndex)?.text.orEmpty()
        val upcoming = lyricLines.getOrNull(currentIndex + 1)?.text.orEmpty()
        if (line != currentLyric) currentLyric = line
        if (upcoming != nextLyric) nextLyric = upcoming
    }

    /** 重载当前视频，进度归零 */
    fun reload() {
        val current = request ?: return
        liveRecoveryAttempted = false
        if (refreshLivePlayback()) return
        releasePlayer()
        if (!current.isLive) progress.saveProgress(progressKey(current), 0L)
        play(current.copy(startPositionMs = 0L))
    }

    private fun refreshLivePlayback(): Boolean {
        val current = request?.takeIf { it.isLive } ?: return false
        val refresh = onRefreshLive ?: return false
        pendingLiveRefresh = current
        if (!refresh(current)) {
            pendingLiveRefresh = null
            return false
        }
        // The owner may resolve, fail or switch playback synchronously.
        // Do not release a newly started player or overwrite its final state.
        if (pendingLiveRefresh !== current || request !== current) return true
        main.removeCallbacks(errorWatchdog)
        releasePlayer()
        resumePosition = 0L
        message = "正在重新获取直播地址…"
        return true
    }

    /** A failed source request produces no new PlayRequest; finish the waiting state too. */
    fun onLiveResolutionState(resolving: Boolean, resolved: PlayRequest?) {
        val pending = pendingLiveRefresh ?: return
        if (!resolving && resolved?.requestId == pending.requestId && resolved.url == pending.url) {
            pendingLiveRefresh = null
            message = PLAYBACK_ERROR_HINT
        }
    }

    /** 系统 toast：解析相关的提示不盖在播放器画面里 */
    private fun toast(text: String) {
        if (text.isBlank()) return
        main.post { AppToast.show(appContext, text) }
    }

    /** 换解析：用原始页面地址重跑指定解析器，成功后接着播当前位置 */
    internal fun reparse(target: MobilePlayResolver.ParseTarget) {
        val current = request ?: return
        val origin = current.origin
        if (origin == null) {
            toast("当前地址不支持换解析")
            return
        }
        if (reparseBusy) return
        reparseBusy = true
        toast("正在解析…")
        val position = videoView.currentPosition
        ioScope.launch {
            val outcome = runCatching {
                MobilePlayResolver.reparse(
                    pageUrl = origin.pageUrl,
                    sourceKey = origin.sourceKey,
                    flag = origin.flag,
                    headers = current.headers,
                    click = origin.click,
                    target = target,
                )
            }
            main.post {
                reparseBusy = false
                if (request !== current) return@post
                outcome.fold(
                    onSuccess = { resolved ->
                        play(current.copy(
                            url = resolved.url,
                            headers = resolved.headers,
                            parseFrom = resolved.from,
                            startPositionMs = position,
                        ))
                        if (resolved.from.isBlank()) toast("已切到直连")
                    },
                    onFailure = { error ->
                        toast(error.message?.takeIf(String::isNotBlank) ?: "换解析失败")
                    },
                )
            }
        }
    }

    /** 定时关闭，分钟；0 表示取消 */
    fun setSleepTimer(minutes: Int) {
        sleepMinutes = minutes
        main.removeCallbacks(sleepTask)
        if (minutes > 0) {
            sleepTask = Runnable {
                videoView.pause()
                message = "定时关闭：已暂停"
                sleepMinutes = 0
            }
            main.postDelayed(sleepTask, minutes * 60_000L)
        }
    }

    /** 片头片尾按剧名存，同一部剧的各集共用 */
    private fun skipKey(name: String): String =
        name.substringBefore(" · ").trim().ifBlank { request?.url.orEmpty() }

    /** 跳过片头片尾，秒 */
    fun setSkip(introSeconds: Int, outroSeconds: Int) {
        skipIntro = introSeconds.coerceIn(0, 600)
        skipOutro = outroSeconds.coerceIn(0, 600)
        val key = skipKey(title)
        if (key.isNotBlank()) {
            Hawk.put(HawkKeys.skipIntro(key), skipIntro)
            Hawk.put(HawkKeys.skipOutro(key), skipOutro)
        }
        // 改完重判一次：片头还没过就跳过去，片尾已经在区间里算触发过
        introApplied = false
        outroStopped = skipOutro > 0 && duration > 0 && position >= duration - skipOutro * 1000L
        message = "已设置片头 ${skipIntro}s / 片尾 ${skipOutro}s"
    }

    fun updateRepeat(mode: RepeatMode) {
        repeat = mode
        Hawk.put(HawkKeys.PLAY_REPEAT, mode.name)
    }

    fun updateLongPressSpeed(value: Float) {
        longPressSpeed = value
        PlaybackPrefs.longPressSpeed = value
    }

    /** 长按临时倍速，松手恢复 */
    fun applyBoost(active: Boolean) {
        if (active == boostActive) return
        boostActive = active
        applyPlaybackSpeed()
        BackgroundPlaybackService.refreshIfActive(this)
        message = if (active) "${longPressSpeed}x 快进中" else ""
    }

    fun setOsd(time: Boolean? = null, speed: Boolean? = null, progress: Boolean? = null, title: Boolean? = null) {
        time?.let { osdTime = it; Hawk.put(HawkKeys.OSD_TIME, it) }
        speed?.let { osdSpeed = it; Hawk.put(HawkKeys.OSD_SPEED, it) }
        progress?.let { osdProgress = it; Hawk.put(HawkKeys.OSD_PROGRESS, it) }
        title?.let { osdTitle = it; Hawk.put(HawkKeys.OSD_TITLE, it) }
    }

    fun updateOsdFontSize(size: Int) {
        osdFontSize = size.coerceIn(8, 24)
        Hawk.put(HawkKeys.OSD_FONT, osdFontSize)
    }

    fun updateBottomProgress(mode: Int) {
        bottomProgress = mode.coerceIn(0, 2)
        Hawk.put(HawkKeys.BOTTOM_PROGRESS, bottomProgress)
    }

    /**
     * 播放参数 OSD 的行：只返回总开关开着、且逐行开关选中的行，顺序固定。
     * 格式/解码/缓冲来自内核，网速/进度/倍速/轨道名来自会话状态。
     */
    fun playbackParamRows(surface: PlaybackPrefs.ParamsSurface): List<Pair<String, String>> {
        // 订阅 1s 轮询：暂停/seek 后也重取实际轨码率，不停在切轨前的值
        @Suppress("UNUSED_EXPRESSION") osdTick
        if (!PlaybackPrefs.paramsOsdOn) return emptyList()
        // 只算可见行：顺序与开关一次取齐，后面每行先判可见再算
        val rows = PlaybackPrefs.paramRowOrder(surface)
            .filter { PlaybackPrefs.paramRowVisible(surface, it) }
        if (rows.isEmpty()) return emptyList()
        val visible = rows.mapTo(HashSet()) { it.key }
        val exoPlayer = videoView.mediaPlayer.installedExo()
        // 实际轨格式一次快照：内核行计算与单轨声明判断共用，不重复扫描轨道组。
        // 单轨行任一可见就要两轨格式（判声明是否分离要看另一轨）。
        val showVideoBitrate = "video_bitrate" in visible
        val showAudioBitrate = "audio_bitrate" in visible
        val needVideoFormat = showVideoBitrate || showAudioBitrate ||
            visible.any { it in VIDEO_FORMAT_KEYS }
        val needAudioFormat = showVideoBitrate || showAudioBitrate ||
            visible.any { it in AUDIO_FORMAT_KEYS }
        val videoFormat = if (needVideoFormat) exoPlayer?.actualTrackFormat(C.TRACK_TYPE_VIDEO) else null
        val audioFormat = if (needAudioFormat) exoPlayer?.actualTrackFormat(C.TRACK_TYPE_AUDIO) else null
        val exo = exoPlayer?.getPlaybackParams(visible, videoFormat, audioFormat).orEmpty()
        val values = HashMap(exo)
        if ("resolution" in visible && videoSizeText.isNotBlank()) {
            values.putIfAbsent("resolution", videoSizeText)
        }
        if ("startup" in visible) {
            values["startup"] = xyz.doikki.videoplayer.player.StartupTiming.summary().ifBlank { "未知" }
        }
        if ("network" in visible) values["network"] = formatOsdSpeed(tcpSpeed)
        if ("traffic" in visible) values["traffic"] = formatTrafficBytes(sessionTrafficBytes)
        if ("played_time" in visible) values["played_time"] = formatTime(sessionPlayedMs)
        // 屏幕实时刷新率：只在该行可见时取样（本函数仅参数 OSD 显示时每秒调用），
        // 取当前显示模式刷新率，自适应切换 60/90/120 时随之跳变；取不到显示未知。
        if ("refresh_rate" in visible) {
            val hz = host.display?.refreshRate ?: 0f
            values["refresh_rate"] = when {
                hz <= 0f -> "未知"
                kotlin.math.abs(hz - kotlin.math.round(hz)) < 0.05f -> "${kotlin.math.round(hz).toInt()} Hz"
                else -> "%.1f Hz".format(java.util.Locale.ROOT, hz)
            }
        }
        // 视频/音频单独码率：分离声明值优先；混流源无分离声明时用内核同名键的
        // 按轨实测兜底（内核负责标注「实测」），都没有显示未知，绝不估算，
        // 也不拿总码率拆分冒充单轨。声明标签每轨只算一次，格式用上面同一份快照。
        if (showVideoBitrate) {
            values["video_bitrate"] = declaredTrackBitrateLabel(
                videoFormat, video = true, otherFormat = audioFormat,
            ) ?: exo["video_bitrate"]?.takeIf { it.isNotBlank() } ?: "未知"
        }
        if (showAudioBitrate) {
            values["audio_bitrate"] = declaredTrackBitrateLabel(
                audioFormat, video = false, otherFormat = videoFormat,
            ) ?: exo["audio_bitrate"]?.takeIf { it.isNotBlank() } ?: "未知"
        }
        if ("position" in visible) values["position"] = "${formatTime(position)}/${formatTime(duration)}"
        if ("speed" in visible) values["speed"] = formatSpeedLabel(speed)
        // 三轨共用一次 trackInfo 快照：原来每行各调 tracks() 全量重建三轨列表
        if (visible.any { it in TRACK_ROW_KEYS }) {
            val info = (videoView.mediaPlayer as? ExoPlayer)?.trackInfo
            fun selectedLabel(list: List<TrackInfoBean>?): String =
                list?.firstOrNull { it.selected }?.label().orEmpty()
            if ("video_track" in visible) {
                selectedLabel(info?.video).takeIf { it.isNotBlank() }?.let { values["video_track"] = it }
            }
            if ("audio_track" in visible) {
                selectedLabel(info?.audio).takeIf { it.isNotBlank() }?.let { values["audio_track"] = it }
            }
            if ("subtitle" in visible) {
                values["subtitle"] = when {
                    !subtitleOn -> "关闭"
                    else -> selectedLabel(info?.subtitle).ifBlank {
                        if (externalSubtitleUrl.isNotBlank()) "外挂字幕" else "无"
                    }
                }
            }
        }
        return rows.map { it.label to (values[it.key] ?: "未知") }
    }

    /**
     * 单轨声明码率标签，无分离声明返回 null（交给按轨实测/未知兜底）。
     * 混流源的 variant 格式 bitrate/averageBitrate 是音视频总声明
     * （BANDWIDTH/AVERAGE-BANDWIDTH），拆不开，不能冒充单轨声明。麻烦在
     * variant 格式映射回视轨后往往只剩视频字段（分辨率/视频编码），音频字段
     * 被剥掉，看着像纯视频格式，光看本轨分不出来——所以要结合另一轨判断：
     * 另一轨存在却没有自己的声明码率时，本轨声明无法证明是单轨的（混流总和
     * 正是这个形态：视频 401 Kbps = 总码率、音频无声明），不认，改走实测。
     * HLS 的 BANDWIDTH 按规范含音频，独立音轨时也含，不认视频声明。
     * 只有分离表示（DASH 音/视频 Representation 各有声明、独立音轨声明、
     * 无另一轨的单轨文件）的声明才是单轨声明；宁可实测，不拿总和冒充。
     * 格式与视轨名码率标签一致：≥1 Mbps 显示两位小数 Mbps，其余整数 Kbps。
     */
    private fun declaredTrackBitrateLabel(format: Format?, video: Boolean, otherFormat: Format?): String? {
        if (format == null) return null
        val codecs = format.codecs.orEmpty().lowercase(java.util.Locale.ROOT)
        val hasVideo = (format.width > 0 && format.height > 0) ||
            format.sampleMimeType?.startsWith("video/") == true ||
            listOf("avc", "hev", "hvc", "vp09", "vp9", "av01", "mp4v", "dvh").any { it in codecs }
        val hasAudio = format.channelCount > 0 || format.sampleRate > 0 ||
            format.sampleMimeType?.startsWith("audio/") == true ||
            listOf("mp4a", "ac-3", "ec-3", "opus", "vorbis").any { it in codecs }
        if (hasVideo && hasAudio) return null
        if (video && !hasVideo) return null
        if (!video && !hasAudio) return null
        val bitrate = if (format.bitrate > 0) format.bitrate else format.averageBitrate
        if (bitrate <= 0) return null
        if (otherFormat != null) {
            val otherBitrate = if (otherFormat.bitrate > 0) otherFormat.bitrate else otherFormat.averageBitrate
            if (video) {
                val container = format.containerMimeType.orEmpty().lowercase(java.util.Locale.ROOT)
                if ("mpegurl" in container) return null
                if (otherBitrate <= 0 || otherBitrate == bitrate) return null
            } else if (otherBitrate > 0 && bitrate == otherBitrate) {
                // 音频声明与视频声明一模一样，只能是总和被复制到了音轨格式上，不认
                return null
            }
        }
        return if (bitrate >= 1_000_000) {
            "%.2f Mbps".format(java.util.Locale.ROOT, bitrate / 1_000_000.0)
        } else {
            "${bitrate / 1000} Kbps"
        }
    }

    /** 播放信息，设置面板用 */
    fun playerInfo(): List<Pair<String, String>> {
        val player = videoView.mediaPlayer
        val size = videoView.videoSize
        val videoLabel = tracks(TrackKind.Video).firstOrNull { it.selected }?.label().orEmpty()
        return listOf(
            "内核" to "EXO",
            "分辨率" to if (size != null && size.size >= 2) "${size[0]}x${size[1]}" else "未知",
            "视轨" to videoLabel.ifBlank { "默认" },
            "音轨" to (tracks(TrackKind.Audio).size.toString() + " 条"),
            "字幕" to (tracks(TrackKind.Subtitle).size.toString() + " 条"),
            "倍速" to formatSpeedLabel(speed),
            "缓冲" to "$buffered%",
            "地址" to (request?.url.orEmpty()),
        ) + player.installedExo()?.playbackDiagnostics.orEmpty().map { it.key to it.value }
    }

    /** 完整诊断报告：设备 + 设置 + 轨道 + 诊断快照 + 事件流水，用户复制/分享给开发者 */
    fun diagnosticReport(): String {
        val player = videoView.mediaPlayer
        val builder = StringBuilder()
        builder.append("【设备】")
            .append(android.os.Build.MANUFACTURER).append(' ').append(android.os.Build.MODEL)
            .append("，Android ").append(android.os.Build.VERSION.RELEASE)
            .append("（API ").append(android.os.Build.VERSION.SDK_INT).append("）")
            .append("，芯片 ").append(android.os.Build.HARDWARE).append('\n')
        builder.append("【应用版本】")
            .append(try {
                val pm = com.github.tvbox.osc.base.App.getInstance().packageManager
                val pkg = com.github.tvbox.osc.base.App.getInstance().packageName
                pm.getPackageInfo(pkg, android.content.pm.PackageManager.PackageInfoFlags.of(0)).let { "${it.versionName} (${it.longVersionCode})" }
            } catch (e: Exception) { "未知" })
            .append('\n')
        builder.append("【播放内核】EXO")
        when {
            player is ExoPlayer -> builder
                .append("，音频解码 ").append(player.describeAudioDecodeMode())
                .append("，视频解码 ")
                .append(Hawk.get(ExoPlayer.VIDEO_DECODE_KEY, 0).let {
                    when (it) {
                        xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.HARDWARE -> "硬解"
                        xyz.doikki.videoplayer.exo.MobileDecodeTrackSelector.SOFTWARE -> "软解"
                        else -> "自动"
                    }
                })
        }
        builder.append('\n')
        builder.append("【影片】").append(title).append('\n')
        builder.append("【画面】")
        val size = videoView.videoSize
        if (size != null && size.size >= 2) builder.append(size[0]).append('x').append(size[1]) else builder.append("未知")
        builder.append("，倍速 ").append(formatSpeedLabel(speed))
        builder.append('\n')
        for (kind in listOf(TrackKind.Audio, TrackKind.Video, TrackKind.Subtitle)) {
            val list = tracks(kind)
            builder.append("【").append(when (kind) {
                TrackKind.Audio -> "音轨"; TrackKind.Video -> "视轨"; TrackKind.Subtitle -> "字幕"
            }).append("】")
            if (list.isEmpty()) builder.append("无")
            list.forEachIndexed { index, bean ->
                if (index > 0) builder.append("；")
                builder.append(bean.label())
                if (bean.selected) builder.append("（当前选中）")
            }
            builder.append('\n')
        }
        val diag = when {
            player is ExoPlayer -> player.playbackDiagnostics
            else -> emptyMap()
        }
        for ((key, value) in diag) builder.append('【').append(key).append('】').append(value).append('\n')
        val events = PlaybackEventLog.dump("")
        if (events.isNotBlank()) builder.append("【事件流水】\n").append(events)
        return builder.toString()
    }

    private fun shouldCountWatchTime(state: Int = videoView.currentPlayState): Boolean =
        request != null && !pauseOnPrepared &&
            (state == VideoView.STATE_PLAYING || state == VideoView.STATE_BUFFERED) &&
            videoView.isPlaying && videoView.duration > 0

    private fun updateWatchTime(playing: Boolean = shouldCountWatchTime(), flush: Boolean = false) {
        val deltaMs = watchTimer.update(SystemClock.elapsedRealtime(), playing)
        if (deltaMs > 0) sessionPlayedMs += deltaMs
        val historyApi = request?.historyApi ?: return
        if (deltaMs > 0) {
            val entry = request?.historyEntry
            WatchTimeStore.addWatchedTime(historyApi, deltaMs, WatchTimeStore.vodKey(entry?.sourceKey, entry?.id))
        }
        val stopped = watchTimeActive && !playing
        watchTimeActive = playing
        if (flush || stopped) WatchTimeStore.flush(historyApi)
    }

    private fun seekPlayerTo(positionMs: Long) {
        if (request?.isLive == true || !videoView.isSeekable) return
        // A seek changes media position, never the amount of time actually watched.
        updateWatchTime(playing = false)
        videoView.seekTo(positionMs)
    }

    /**
     * 默认软释放：切集/换线/重载/换剧只停旧源，播放器实例留给下一集复用；
     * hard=true 仅退出详情（release）时真释放。
     */
    private fun releasePlayer(hard: Boolean = false) {
        updateWatchTime(playing = false, flush = true)
        if (playing) position = videoView.currentPosition
        if (hard) videoView.release() else videoView.releaseForReuse()
    }

    private fun syncProgress() {
        osdTick++
        val exo = videoView.mediaPlayer.installedExo()
        syncVideoSize()
        tcpSpeed = videoView.tcpSpeed.coerceAtLeast(0L)
        if (trafficEpisodeKey != null) {
            sessionTrafficBytes = (xyz.doikki.videoplayer.exo.ExoMediaPlayer.downloadedBytesTotal() - trafficBaselineBytes).coerceAtLeast(0L)
        }
        duration = videoView.duration.coerceAtLeast(0L)
        position = videoView.currentPosition.coerceAtLeast(0L)
        if (playing) history?.checkpoint(position, duration)
        updateCurrentLyric(position)
        // 片头：起播后跳过去；已经播过片头位置就不再回跳（中途才设置片头时不拉回）
        if (request?.isLive != true && !introApplied && skipIntro > 0 && duration > 0) {
            if (position >= skipIntro * 1000L + 500) {
                introApplied = true
            } else if (position > 300) {
                introApplied = true
                seekPlayerTo(skipIntro * 1000L)
            }
        }
        // 片尾：进区间停住，有下一集交给页面续播（跳过片尾）
        if (request?.isLive != true && skipOutro > 0 && !outroStopped && duration > 0 &&
            position >= duration - skipOutro * 1000L
        ) {
            outroStopped = true
            videoView.pause()
            message = "已到片尾"
            if (PlaybackPrefs.autoNext) onCompleted?.invoke()
            return
        }
        buffered = videoView.bufferedPercentage
        playing = videoView.isPlaying
    }
}
