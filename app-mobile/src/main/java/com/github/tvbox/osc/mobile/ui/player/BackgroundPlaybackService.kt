package com.github.tvbox.osc.mobile.ui.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

internal class BackgroundServiceStateMachine {
    enum class StartDecision {
        START_FOREGROUND_SERVICE,
        REFRESH_RUNNING,
        WAIT_FOR_PENDING_START,
    }

    enum class DisableDecision {
        IGNORE,
        DEFER_UNTIL_STARTED,
        STOP_RUNNING,
    }

    var pendingForegroundStart: Boolean = false
        private set
    var inForeground: Boolean = false
        private set
    var hasServiceInstance: Boolean = false
        private set
    var hasActiveTarget: Boolean = false
        private set

    fun onEnable(): StartDecision {
        hasActiveTarget = true
        return when {
            pendingForegroundStart -> StartDecision.WAIT_FOR_PENDING_START
            hasServiceInstance && inForeground -> StartDecision.REFRESH_RUNNING
            else -> {
                pendingForegroundStart = true
                StartDecision.START_FOREGROUND_SERVICE
            }
        }
    }

    fun onStartForegroundServiceFailed() {
        pendingForegroundStart = false
        hasActiveTarget = false
    }

    fun onDisable(): DisableDecision {
        hasActiveTarget = false
        return when {
            pendingForegroundStart -> DisableDecision.DEFER_UNTIL_STARTED
            hasServiceInstance || inForeground -> DisableDecision.STOP_RUNNING
            else -> DisableDecision.IGNORE
        }
    }

    fun onServiceCreated() {
        hasServiceInstance = true
        inForeground = false
    }

    fun needsForegroundPromotion(action: String?, startAction: String, stopAction: String): Boolean =
        pendingForegroundStart ||
            (action == startAction && !inForeground) ||
            (action != stopAction && hasActiveTarget && !inForeground)

    fun onPromotedToForeground() {
        inForeground = true
        pendingForegroundStart = false
    }

    fun onPromoteFailed() {
        inForeground = false
        pendingForegroundStart = false
    }

    fun shouldStopAfterCommand(isStopAction: Boolean): Boolean =
        !pendingForegroundStart && (isStopAction || !hasActiveTarget)

    fun canStopNow(forceStop: Boolean): Boolean {
        if (pendingForegroundStart) return false
        if (!forceStop && hasActiveTarget) return false
        return true
    }

    fun onStoppedFromForeground(): Boolean {
        val wasForeground = inForeground
        inForeground = false
        return wasForeground
    }

    fun onServiceDestroyed() {
        hasServiceInstance = false
        inForeground = false
    }

    fun reset() {
        pendingForegroundStart = false
        inForeground = false
        hasServiceInstance = false
        hasActiveTarget = false
    }
}

internal class BackgroundPlaybackService : Service() {
    private lateinit var mediaSession: MediaSession
    private val mainHandler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { refreshNotification() }

    // 上次已发布给系统的快照：没变化就不重建通知/元数据/播放状态。
    // 播放中进度由系统按 position+speed+更新时刻自行推算，不需要定时重发；
    // 只在播放/暂停/seek/倍速/切集/时长变化等事件时刷新（见 refreshIfActive）。
    private var hasSnapshot = false
    private var snapshotTitle = ""
    private var snapshotDuration = 0L
    private var snapshotPlaying = false
    private var snapshotBuffering = false
    private var snapshotSpeed = 0f
    private var snapshotPosition = 0L
    private var snapshotActions = 0L

    override fun onCreate() {
        super.onCreate()
        synchronized(stateLock) {
            service = this
            lifecycle.onServiceCreated()
        }
        createNotificationChannel()
        // 框架 MediaSession（minSdk 35 恒可用）：原 MediaSessionCompat 的
        // 回调/元数据/播放状态/通知 MediaStyle 一一对应，行为对齐；
        // androidx.media 旧库整包删除，不再带 support.v4 兼容层。
        @Suppress("DEPRECATION")
        mediaSession = MediaSession(this, "ShiguangPlayback").apply {
            setFlags(
                MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or
                    MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS,
            )
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = updatePlayback { activePlayer()?.play() }
                override fun onPause() = updatePlayback { activePlayer()?.pause() }
                override fun onSkipToNext() = updatePlayback { nextEpisode?.invoke() }
                override fun onSkipToPrevious() = updatePlayback { previousEpisode?.invoke() }
                override fun onSeekTo(pos: Long) = updatePlayback { activePlayer()?.seekTo(pos) }
                override fun onStop() = stopPlayback()
            })
            setSessionActivity(openAppIntent())
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val needsForeground = synchronized(stateLock) {
            lifecycle.needsForegroundPromotion(action, ACTION_START, ACTION_STOP)
        }
        if (needsForeground) {
            promoteToForeground()
        }
        when (action) {
            ACTION_TOGGLE -> activePlayer()?.togglePlay()
            ACTION_NEXT -> nextEpisode?.invoke()
            ACTION_PREVIOUS -> previousEpisode?.invoke()
            ACTION_STOP -> stopPlayback()
        }
        val shouldStop = synchronized(stateLock) {
            lifecycle.shouldStopAfterCommand(isStopAction = action == ACTION_STOP)
        }
        if (shouldStop) {
            stopServiceNow(startId = startId, forceStop = action == ACTION_STOP)
            return START_NOT_STICKY
        }
        refreshNotification(force = true)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        hasSnapshot = false
        if (::mediaSession.isInitialized) {
            mediaSession.isActive = false
            mediaSession.release()
        }
        synchronized(stateLock) {
            if (service === this) {
                service = null
                lifecycle.onServiceDestroyed()
            }
        }
        super.onDestroy()
    }

    private fun promoteToForeground() {
        val notification = buildNotification()
        try {
            // minSdk 29，带类型的 startForeground（API 29+）恒可用
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            synchronized(stateLock) {
                lifecycle.onPromotedToForeground()
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Failed to promote background playback service to foreground", e)
            synchronized(stateLock) {
                lifecycle.onPromoteFailed()
            }
        }
    }

    private fun stopServiceNow(startId: Int? = null, forceStop: Boolean = false) {
        val wasForeground = synchronized(stateLock) {
            if (!lifecycle.canStopNow(forceStop = forceStop)) return
            lifecycle.onStoppedFromForeground()
        }
        mainHandler.removeCallbacks(refresh)
        hasSnapshot = false
        if (wasForeground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        if (startId != null) {
            stopSelf(startId)
        } else {
            stopSelf()
        }
    }

    internal fun stopIfIdle() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            stopServiceNow(startId = null, forceStop = false)
        } else {
            mainHandler.post { stopServiceNow(startId = null, forceStop = false) }
        }
    }

    internal fun refreshFromOwner(force: Boolean = false) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            refreshNotification(force)
        } else if (force) {
            mainHandler.post { refreshNotification(force = true) }
        } else {
            mainHandler.post(refresh)
        }
    }

    private fun refreshNotification(force: Boolean = false) {
        mainHandler.removeCallbacks(refresh)
        if (!::mediaSession.isInitialized) return
        val inFg = synchronized(stateLock) { lifecycle.inForeground }
        if (!inFg) return
        val player = activePlayer() ?: return
        val title = player.title
        val duration = player.duration
        val playing = player.playing
        val buffering = player.buffering && !playing
        val speed = player.speed
        val position = player.position
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            (if (duration > 0) PlaybackState.ACTION_SEEK_TO else 0L) or
            PlaybackState.ACTION_STOP or
            (if (previousEpisode != null) PlaybackState.ACTION_SKIP_TO_PREVIOUS else 0L) or
            (if (nextEpisode != null) PlaybackState.ACTION_SKIP_TO_NEXT else 0L)
        val metadataChanged = !hasSnapshot || title != snapshotTitle || duration != snapshotDuration
        val notificationChanged = metadataChanged || playing != snapshotPlaying ||
            buffering != snapshotBuffering
        // 播放中位置变化不算变化：系统按上次锚点+倍速自行推算。暂停/seek（force）/
        // 倍速/状态/可用动作变化才重发播放状态，暂停和播放都不再定时重建。
        val stateChanged = force || !hasSnapshot || playing != snapshotPlaying ||
            buffering != snapshotBuffering || speed != snapshotSpeed ||
            actions != snapshotActions || (!playing && position != snapshotPosition)
        if (!metadataChanged && !notificationChanged && !stateChanged) return
        if (metadataChanged) {
            mediaSession.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
                    .build(),
            )
        }
        if (stateChanged) {
            mediaSession.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(actions)
                    .setState(
                        when {
                            playing -> PlaybackState.STATE_PLAYING
                            buffering -> PlaybackState.STATE_BUFFERING
                            else -> PlaybackState.STATE_PAUSED
                        },
                        position,
                        // 实际倍速（含长按临时倍速），系统据此推算进度；旧版写死 1f，
                        // 2 倍速时通知进度必然越走越慢、靠定时重建硬掰回来
                        if (playing) speed else 0f,
                    )
                    .build(),
            )
            snapshotPosition = position
        }
        if (notificationChanged) {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        }
        hasSnapshot = true
        snapshotTitle = title
        snapshotDuration = duration
        snapshotPlaying = playing
        snapshotBuffering = buffering
        snapshotSpeed = speed
        snapshotActions = actions
    }

    private fun updatePlayback(action: () -> Unit) {
        action()
        refreshNotification(force = true)
    }

    private fun stopPlayback() {
        activePlayer()?.let {
            it.pause()
            it.disableBackground()
        }
        stopIfIdle()
    }

    private fun buildNotification(): Notification {
        val player = activePlayer()
        // 缓冲中不是暂停：图标给暂停、通知保持 ongoing，免得被划掉误停
        val playing = player?.playing == true || player?.buffering == true
        // 框架 Notification.Builder + MediaStyle，与原 NotificationCompat
        // 同字段同动作顺序（上一集/播放暂停/下一集，紧凑视图 0,1,2）。
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(player?.title?.substringBefore(" · ").orEmpty().ifBlank { "正在播放" })
            .setContentText(player?.title?.substringAfter(" · ", "").orEmpty().ifBlank { "正在后台播放" })
            .setContentIntent(openAppIntent())
            .setDeleteIntent(actionIntent(ACTION_STOP, 4))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .addAction(mediaAction(android.R.drawable.ic_media_previous, "上一集", actionIntent(ACTION_PREVIOUS, 1)))
            .addAction(
                mediaAction(
                    if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (playing) "暂停" else "播放",
                    actionIntent(ACTION_TOGGLE, 2),
                ),
            )
            .addAction(mediaAction(android.R.drawable.ic_media_next, "下一集", actionIntent(ACTION_NEXT, 3)))
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(mediaSession.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
        return builder.build()
    }

    private fun mediaAction(iconRes: Int, title: String, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(Icon.createWithResource(this, iconRes), title, intent).build()

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent().setClassName(this, com.github.tvbox.osc.mobile.ui.theme.launcherEntryClassName(this)).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun actionIntent(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, BackgroundPlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun createNotificationChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "媒体播放", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private class Target(
            val owner: Any,
            val currentTitle: () -> String,
            val isPlaying: () -> Boolean,
            val isBuffering: () -> Boolean,
            val currentSpeed: () -> Float,
            val currentDuration: () -> Long,
            val currentPosition: () -> Long,
            val play: () -> Unit,
            val pause: () -> Unit,
            val seekTo: (Long) -> Unit,
            val disableBackground: () -> Unit,
        ) {
            val title get() = currentTitle()
            val playing get() = isPlaying()
            val buffering get() = isBuffering()
            val speed get() = currentSpeed()
            val duration get() = currentDuration()
            val position get() = currentPosition()
            fun togglePlay() { if (playing || buffering) pause() else play() }
        }

        private const val TAG = "BackgroundPlaybackSvc"
        private const val CHANNEL_ID = "background_playback"
        private const val NOTIFICATION_ID = 2101
        private const val ACTION_START = "com.zh.auroraplay.playback.START"
        private const val ACTION_TOGGLE = "com.zh.auroraplay.playback.TOGGLE"
        private const val ACTION_NEXT = "com.zh.auroraplay.playback.NEXT"
        private const val ACTION_PREVIOUS = "com.zh.auroraplay.playback.PREVIOUS"
        private const val ACTION_STOP = "com.zh.auroraplay.playback.STOP"

        private val stateLock = Any()
        private val lifecycle = BackgroundServiceStateMachine()
        @Volatile private var service: BackgroundPlaybackService? = null
        @Volatile private var player: PlayerSession? = null
        @Volatile private var target: Target? = null
        @Volatile private var previousEpisode: (() -> Unit)? = null
        @Volatile private var nextEpisode: (() -> Unit)? = null

        fun enable(context: Context, session: PlayerSession, previous: () -> Unit, next: () -> Unit) {
            val nextTarget = Target(
                owner = session,
                currentTitle = { session.title },
                // 实时值，不依赖 1s ticker（暂停/后台时 ticker 可能已停）
                isPlaying = { session.livePlaying },
                isBuffering = { session.liveBuffering },
                currentSpeed = { session.effectiveSpeed },
                currentDuration = { session.liveDurationMs },
                currentPosition = { session.livePositionMs },
                play = session::play,
                pause = session::pause,
                seekTo = session::seekTo,
                disableBackground = { session.updateBackgroundPlayback(false) },
            )
            start(context, playerSession = session, nextTarget = nextTarget, previous = previous, next = next)
        }

        private fun start(
            context: Context,
            playerSession: PlayerSession?,
            nextTarget: Target,
            previous: () -> Unit,
            next: () -> Unit,
        ) {
            val appContext = context.applicationContext
            val running: BackgroundPlaybackService?
            val decision: BackgroundServiceStateMachine.StartDecision
            synchronized(stateLock) {
                player = playerSession
                target = nextTarget
                previousEpisode = previous
                nextEpisode = next
                decision = lifecycle.onEnable()
                running = service
            }
            when (decision) {
                BackgroundServiceStateMachine.StartDecision.REFRESH_RUNNING -> {
                    running?.refreshFromOwner(force = true)
                }
                BackgroundServiceStateMachine.StartDecision.WAIT_FOR_PENDING_START -> Unit
                BackgroundServiceStateMachine.StartDecision.START_FOREGROUND_SERVICE -> {
                    try {
                        ContextCompat.startForegroundService(
                            appContext,
                            Intent(appContext, BackgroundPlaybackService::class.java).setAction(ACTION_START),
                        )
                    } catch (e: RuntimeException) {
                        Log.w(TAG, "Failed to start background playback foreground service", e)
                        synchronized(stateLock) {
                            if (target === nextTarget) {
                                player = null
                                target = null
                                previousEpisode = null
                                nextEpisode = null
                            }
                            lifecycle.onStartForegroundServiceFailed()
                        }
                    }
                }
            }
        }

        /**
         * 会话事件（状态变化/切集/seek/倍速）时刷新通知；服务没在跑、
         * 或当前目标不是这个会话时是空操作。force 用于 seek 后重锚进度。
         * 服务尚未创建（pending start）时不丢：onStartCommand 会强制刷新一次。
         */
        fun refreshIfActive(session: PlayerSession, force: Boolean = false) {
            val running = synchronized(stateLock) {
                if (target?.owner !== session) return
                service
            }
            running?.refreshFromOwner(force)
        }

        fun disable(context: Context, session: PlayerSession) {
            disableOwner(context, session)
        }

        private fun disableOwner(context: Context, owner: Any) {
            val running: BackgroundPlaybackService?
            val decision: BackgroundServiceStateMachine.DisableDecision
            synchronized(stateLock) {
                if (target?.owner !== owner) return
                player = null
                target = null
                previousEpisode = null
                nextEpisode = null
                decision = lifecycle.onDisable()
                running = service
            }
            if (decision == BackgroundServiceStateMachine.DisableDecision.STOP_RUNNING) {
                running?.stopIfIdle()
                    ?: context.applicationContext.stopService(
                        Intent(context.applicationContext, BackgroundPlaybackService::class.java),
                    )
            }
        }

        private fun activePlayer(): Target? = target
    }
}
