package com.github.tvbox.osc.player;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Parcelable;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.tvbox.osc.player.render.SurfaceRenderView;
import com.github.tvbox.osc.player.render.TextureRenderView;
import com.github.tvbox.osc.player.render.VideoRenderView;
import com.github.tvbox.osc.util.ImgUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 拾光播放视图：一层直用 Media3（大工程 2）。
 *
 * <p>旧 doikki VideoView + MyVideoView 两层合并为这一个类，内部直接
 * 持 {@link MobileExoPlayer}（其内是官方 Media3 ExoPlayer），不再有
 * PlayerFactory/RenderViewFactory/VideoViewConfig/VideoViewManager
 * 全局配置层：渲染类型（Surface/Texture）与画面比例由会话层经
 * PlayerHelper/设置直接下发，默认值与旧全局配置一致（音频焦点开、
 * 比例默认、Surface 渲染与 PLAY_RENDER 默认值 1 对齐）。
 *
 * <p>布局几何与合并前逐项一致：黑色播放容器 MATCH_PARENT，渲染层
 * MATCH_PARENT + Gravity.CENTER 垫底，封面层在其上一层 MATCH_PARENT
 * 居中；弹幕/字幕层由会话层挂在宿主里，不在本类。
 */
public class MyVideoView extends FrameLayout
        implements MobileExoPlayer.PlayerEventListener {

    public interface DanmuSeekListener {
        void onDanmuSeek(long position);
    }

    /** 逐帧弹幕引擎用：播放、暂停、倍速变化时立刻通知，不必等下一次位置采样 */
    public interface DanmuPlaybackListener {
        void onDanmuPlay();

        void onDanmuPause();

        void onDanmuSpeed(float speed);

        void onDanmuRelease();
    }

    /** 渲染类型：与设置 PLAY_RENDER 取值一致 */
    public static final int RENDER_TEXTURE = 0;
    public static final int RENDER_SURFACE = 1;

    public static final int SCREEN_SCALE_DEFAULT = 0;
    public static final int SCREEN_SCALE_16_9 = 1;
    public static final int SCREEN_SCALE_4_3 = 2;
    public static final int SCREEN_SCALE_MATCH_PARENT = 3;
    public static final int SCREEN_SCALE_ORIGINAL = 4;
    public static final int SCREEN_SCALE_CENTER_CROP = 5;

    //播放器的各种状态
    public static final int STATE_ERROR = -1;
    public static final int STATE_IDLE = 0;
    public static final int STATE_PREPARING = 1;
    public static final int STATE_PREPARED = 2;
    public static final int STATE_PLAYING = 3;
    public static final int STATE_PAUSED = 4;
    public static final int STATE_PLAYBACK_COMPLETED = 5;
    public static final int STATE_BUFFERING = 6;
    public static final int STATE_BUFFERED = 7;
    public static final int STATE_START_ABORT = 8;//开始播放中止

    public static final int PLAYER_NORMAL = 10;        // 普通播放器
    public static final int PLAYER_TINY_SCREEN = 12;   // 小屏播放器（保留常量兼容旧回调值）

    protected MobileExoPlayer mMediaPlayer;
    /** 真正承载播放器视图的容器 */
    protected FrameLayout mPlayerContainer;
    protected VideoRenderView mRenderView;

    protected int mCurrentScreenScaleType = SCREEN_SCALE_DEFAULT;
    protected int mRenderType = RENDER_SURFACE;
    protected int[] mVideoSize = {0, 0};
    protected boolean mIsMute;//是否静音

    protected String mUrl;//当前播放视频的地址
    protected String mProgressKey = null;
    protected Map<String, String> mHeaders;//当前视频地址的请求头
    protected boolean mIsLive;
    protected long mCurrentPosition;//当前正在播放视频的位置
    protected int mCurrentPlayState = STATE_IDLE;//当前播放器的状态
    protected int mCurrentPlayerState = PLAYER_NORMAL;

    /** 监听系统中音频焦点改变，见{@link #setEnableAudioFocus(boolean)} */
    protected boolean mEnableAudioFocus = true;
    @Nullable
    protected AudioFocusHelper mAudioFocusHelper;

    protected List<OnStateChangeListener> mOnStateChangeListeners;

    /** 进度管理器，设置之后播放器会记录播放进度，以便下次播放恢复进度 */
    @Nullable
    protected ProgressManager mProgressManager;

    /** 循环播放 */
    protected boolean mIsLooping;

    private ImageView artworkView;
    private DanmuSeekListener danmuSeekListener;
    private DanmuPlaybackListener danmuPlaybackListener;

    public MyVideoView(@NonNull Context context) {
        this(context, null);
    }

    public MyVideoView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public MyVideoView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        // 旧 XML styleable（looping/比例/背景色）全仓无布局使用，已随
        // player 模块删除；配置一律由会话层代码下发。
        initView();
    }

    protected void initView() {
        mPlayerContainer = new FrameLayout(getContext());
        mPlayerContainer.setBackgroundColor(Color.BLACK);
        LayoutParams params = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        this.addView(mPlayerContainer, params);
    }

    @Nullable
    public MobileExoPlayer getMediaPlayer() {
        return mMediaPlayer;
    }

    /** Media3 本体（initPlayer 前为 null），界面/字幕/后台直用。 */
    @Nullable
    public androidx.media3.exoplayer.ExoPlayer getExoPlayer() {
        return mMediaPlayer == null ? null : mMediaPlayer.getExoPlayer();
    }

    /** 渲染类型下发（PlayerHelper 按 PLAY_RENDER 设置调用，起播前生效）。 */
    public void setRenderType(int renderType) {
        mRenderType = renderType == RENDER_TEXTURE ? RENDER_TEXTURE : RENDER_SURFACE;
    }

    public void setArtwork(String url) {
        if (TextUtils.isEmpty(url)) {
            clearArtwork();
            return;
        }
        if (artworkView == null) {
            artworkView = new ImageView(getContext());
            artworkView.setBackgroundColor(Color.BLACK);
            artworkView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            artworkView.setClickable(false);
            artworkView.setFocusable(false);
            int index = mRenderView == null ? 0 : Math.min(1, mPlayerContainer.getChildCount());
            mPlayerContainer.addView(artworkView, index, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
        }
        artworkView.setVisibility(VISIBLE);
        ImgUtil.load(url, artworkView, 0, 0, 0, "", ImageView.ScaleType.FIT_CENTER);
    }

    public void clearArtwork() {
        if (artworkView != null) {
            artworkView.setVisibility(GONE);
            artworkView.setImageDrawable(null);
        }
    }

    /** SurfaceView 渲染层，供 PixelCopy 抓帧 */
    @Nullable
    public SurfaceView getSurfaceView() {
        return mRenderView instanceof SurfaceView ? (SurfaceView) mRenderView : null;
    }

    /** 收起/恢复画面层，SurfaceView 不吃 alpha */
    public void setRenderViewVisible(boolean visible) {
        if (mRenderView != null) {
            mRenderView.getView().setVisibility(visible ? VISIBLE : GONE);
        }
    }

    /**
     * 开始播放，注意：调用此方法后必须调用{@link #release()}释放播放器，否则会导致内存泄漏
     */
    public void start() {
        if (isInIdleState() || isInStartAbortState()) {
            startPlay();
        } else if (mCurrentPlayState == STATE_PREPARING) {
            // 起播中点播放：把 playWhenReady 打开（预置画面压住时靠它恢复）
            if (mMediaPlayer != null) mMediaPlayer.start();
        } else if (mCurrentPlayState == STATE_ERROR) {
            // 出错后点播放是重试：保留出错前位置重新准备，不从头播
            if (mMediaPlayer != null && !TextUtils.isEmpty(mUrl)) {
                replay(false);
            } else {
                startPlay();
            }
        } else if (mCurrentPlayState == STATE_PLAYBACK_COMPLETED) {
            // 播完后点播放从头重播（无自动下一集时此前点了没反应）
            if (mMediaPlayer != null && !TextUtils.isEmpty(mUrl)) replay(true);
            else startPlay();
        } else if (isInPlaybackState()) {
            startInPlaybackState();
        }
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuPlay();
    }

    protected boolean startPlay() {
        //监听音频焦点改变
        if (mEnableAudioFocus) {
            mAudioFocusHelper = new AudioFocusHelper(this);
        }
        //读取播放进度
        if (mProgressManager != null) {
            mCurrentPosition = mProgressManager.getSavedProgress(mProgressKey == null ? mUrl : mProgressKey);
        }
        initPlayer();
        addDisplay();
        startPrepare(false);
        return true;
    }

    protected void initPlayer() {
        // 切集/换线经 releaseForReuse 保留下来的实例直接复用，只换数据源；
        // 内核恒为 Media3，不存在跨内核复用。真释放后 mMediaPlayer 为 null 走新建。
        if (mMediaPlayer == null) {
            mMediaPlayer = new MobileExoPlayer(getContext());
        }
        mMediaPlayer.setPlayerEventListener(this);
        mMediaPlayer.setLive(mIsLive);
        mMediaPlayer.initPlayer();
        setOptions();
    }

    /** 初始化之后的配置项 */
    protected void setOptions() {
        mMediaPlayer.setLooping(mIsLooping);
        float volume = mIsMute ? 0.0f : 1.0f;
        mMediaPlayer.setVolume(volume, volume);
    }

    protected void addDisplay() {
        if (mRenderView != null) {
            mPlayerContainer.removeView(mRenderView.getView());
            mRenderView.release();
        }
        mRenderView = mRenderType == RENDER_TEXTURE
                ? new TextureRenderView(getContext())
                : new SurfaceRenderView(getContext());
        mRenderView.attachToPlayer(mMediaPlayer);
        LayoutParams params = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER);
        mPlayerContainer.addView(mRenderView.getView(), 0, params);
    }

    protected void startPrepare(boolean reset) {
        startPrepare(reset, false);
    }

    protected void startPrepare(boolean reset, boolean rebindRenderView) {
        if (reset) {
            mMediaPlayer.reset();
            //重新设置option，media player reset之后，option会失效
            setOptions();
            if (rebindRenderView && mRenderView != null) {
                mRenderView.attachToPlayer(mMediaPlayer);
            }
        }
        if (prepareDataSource()) {
            mMediaPlayer.setStartPosition(mCurrentPosition);
            mMediaPlayer.prepareAsync();
            setPlayState(STATE_PREPARING);
            setPlayerState(PLAYER_NORMAL);
        } else {
            // 空地址不是静默黑屏：进错误态，上层提示换线、点播放可重试
            setPlayState(STATE_ERROR);
        }
    }

    protected boolean prepareDataSource() {
        if (!TextUtils.isEmpty(mUrl)) {
            mMediaPlayer.setDataSource(mUrl, mHeaders);
            return true;
        }
        return false;
    }

    protected void startInPlaybackState() {
        mMediaPlayer.start();
        setPlayState(STATE_PLAYING);
        if (mAudioFocusHelper != null && !isMute()) {
            mAudioFocusHelper.requestFocus();
        }
        mPlayerContainer.setKeepScreenOn(true);
    }

    /** 暂停播放 */
    public void pause() {
        // Explicit pause cancels pending focus recovery even if playback is already paused
        // by the system or is still preparing.
        if (mAudioFocusHelper != null) mAudioFocusHelper.abandonFocus();
        pauseForAudioFocusLoss();
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuPause();
    }

    /** System focus loss keeps its request alive so a subsequent gain may resume playback. */
    void pauseForAudioFocusLoss() {
        // 起播/缓冲中也要能暂停：此前只认 isPlaying，准备期切后台暂停无效、
        // 准备完成会在后台自己播起来。playWhenReady 先关，状态记暂停，
        // 准备完成回调只改 PREPARED 不会把声音放出来。
        if (mMediaPlayer != null
                && mCurrentPlayState != STATE_IDLE
                && mCurrentPlayState != STATE_ERROR
                && mCurrentPlayState != STATE_PLAYBACK_COMPLETED
                && mCurrentPlayState != STATE_START_ABORT) {
            mMediaPlayer.pause();
            if (isInPlaybackState() || mCurrentPlayState == STATE_PREPARING) {
                setPlayState(STATE_PAUSED);
            }
            mPlayerContainer.setKeepScreenOn(false);
        }
    }

    /** 继续播放 */
    public void resume() {
        if (isInPlaybackState() && !mMediaPlayer.isPlaying()) {
            assert mRenderView != null;
            View renderView = mRenderView.getView();
            if (renderView instanceof SurfaceView) {
                final SurfaceView surfaceView = (SurfaceView) renderView;
                final SurfaceHolder holder = surfaceView.getHolder();
                if (holder.getSurface() != null && holder.getSurface().isValid()) {
                    mMediaPlayer.setDisplay(holder);
                    resumePlay();
                } else {
                    holder.addCallback(new SurfaceHolder.Callback() {
                        @Override
                        public void surfaceCreated(SurfaceHolder holder) {
                            if (mRenderView != null) {
                                mRenderView.setScaleType(mCurrentScreenScaleType);
                                mRenderView.setVideoSize(mVideoSize[0], mVideoSize[1]);
                            }
                            mMediaPlayer.setDisplay(holder);
                            resumePlay();
                            // 移除回调，避免重复调用
                            holder.removeCallback(this);
                        }

                        @Override
                        public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
                        }

                        @Override
                        public void surfaceDestroyed(SurfaceHolder holder) {
                        }
                    });
                }
            } else {
                resumePlay();
            }
        }
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuPlay();
    }

    private void resumePlay() {
        mMediaPlayer.start();
        setPlayState(STATE_PLAYING);
        if (mAudioFocusHelper != null && !isMute()) {
            mAudioFocusHelper.requestFocus();
        }
        mPlayerContainer.setKeepScreenOn(true);
    }

    /** 释放播放器（真释放，退出详情时调用） */
    public void release() {
        releaseInternal(false);
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuRelease();
    }

    /**
     * 切集/换线/重载用的软释放：停旧源、拆渲染层、存进度、回 IDLE，
     * 但保留播放器实例供下一集复用（状态在下次 initPlayer 时逐项重置）。
     * 退出详情必须走 {@link #release()} 真释放，否则解码器与内部线程常驻。
     * 弹幕照常拆（下一集重建），只保留播放器实例复用。
     */
    public void releaseForReuse() {
        releaseInternal(true);
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuRelease();
    }

    private void releaseInternal(boolean keepPlayer) {
        if (mAudioFocusHelper != null) {
            mAudioFocusHelper.abandonFocus();
            mAudioFocusHelper = null;
        }
        if (!keepPlayer && isInIdleState() && mMediaPlayer != null) {
            // 软释放后已回 IDLE 但实例还留着等复用；退出时真释放不能被 IDLE 跳过，
            // 否则换剧等待中退出会泄漏播放器。进度已在软释放时保存，这里只释放实例。
            mMediaPlayer.release();
            mMediaPlayer = null;
        }
        if (!isInIdleState()) {
            if (mMediaPlayer != null) {
                // 停源前先抓真实位置：mCurrentPosition 只是上次轮询/seek 的缓存，
                // seek 后立刻切集会把进度存回拖动前的位置。播完已清零不覆盖。
                if (mCurrentPlayState != STATE_PLAYBACK_COMPLETED) {
                    long live = mMediaPlayer.getCurrentPosition();
                    if (live > 0) mCurrentPosition = live;
                }
                if (keepPlayer) {
                    // 先摘事件监听再停源，旧源的状态回调不得把 IDLE 冲回缓冲/播放；
                    // 下次 initPlayer 会重新挂监听。reset 只停源清队列，不清选择器状态。
                    mMediaPlayer.setPlayerEventListener(null);
                    mMediaPlayer.reset();
                } else {
                    //释放播放器
                    mMediaPlayer.release();
                    mMediaPlayer = null;
                }
            }
            //释放renderView
            if (mRenderView != null) {
                mPlayerContainer.removeView(mRenderView.getView());
                mRenderView.release();
                mRenderView = null;
            }
            //关闭屏幕常亮
            mPlayerContainer.setKeepScreenOn(false);
            //保存播放进度
            saveProgress();
            //重置播放进度
            mCurrentPosition = 0;
            //切换状态
            setPlayState(STATE_IDLE);
        }
        mVideoSize[0] = 0;
        mVideoSize[1] = 0;
    }

    protected void saveProgress() {
        if (mProgressManager != null && mCurrentPosition > 0) {
            mProgressManager.saveProgress(mProgressKey == null ? mUrl : mProgressKey, mCurrentPosition);
        }
    }

    protected boolean isInPlaybackState() {
        return mMediaPlayer != null
                && mCurrentPlayState != STATE_ERROR
                && mCurrentPlayState != STATE_IDLE
                && mCurrentPlayState != STATE_PREPARING
                && mCurrentPlayState != STATE_START_ABORT
                && mCurrentPlayState != STATE_PLAYBACK_COMPLETED;
    }

    protected boolean isInIdleState() {
        return mCurrentPlayState == STATE_IDLE;
    }

    private boolean isInStartAbortState() {
        return mCurrentPlayState == STATE_START_ABORT;
    }

    /**
     * 重新播放
     *
     * @param resetPosition 是否从头开始播放
     */
    public void replay(boolean resetPosition) {
        if (resetPosition) {
            mCurrentPosition = 0;
        }
        if (mMediaPlayer == null) {
            start();
            return;
        }
        if (mMediaPlayer.keepRenderViewOnReset()) {
            mMediaPlayer.reset();
            setOptions();
            mMediaPlayer.setOptions();
            startPrepare(false);
        } else {
            startPrepare(true, true);
        }
    }

    public long getDuration() {
        if (isInPlaybackState()) {
            return mMediaPlayer.getDuration();
        }
        return 0;
    }

    public long getCurrentPosition() {
        if (isInPlaybackState()) {
            mCurrentPosition = mMediaPlayer.getCurrentPosition();
            return mCurrentPosition;
        }
        return 0;
    }

    public void seekTo(long pos) {
        if (isSeekable()) {
            mMediaPlayer.seekTo(pos);
            mCurrentPosition = Math.max(0L, pos);
            if (danmuSeekListener != null) danmuSeekListener.onDanmuSeek(pos);
        }
    }

    /** 当前内核已就绪且允许调整进度。 */
    public boolean isSeekable() {
        return isInPlaybackState() && mMediaPlayer.isSeekable();
    }

    public boolean isPlaying() {
        return isInPlaybackState() && mMediaPlayer.isPlaying();
    }

    public int getBufferedPercentage() {
        return mMediaPlayer != null ? mMediaPlayer.getBufferedPercentage() : 0;
    }

    public void setMute(boolean isMute) {
        this.mIsMute = isMute;
        if (mMediaPlayer != null) {
            float volume = isMute ? 0.0f : 1.0f;
            mMediaPlayer.setVolume(volume, volume);
        }
    }

    public boolean isMute() {
        return mIsMute;
    }

    @Override
    public void onPrepared() {
        if (mCurrentPosition > 0 && mMediaPlayer.isSeekable()
                && !mMediaPlayer.isStartPositionApplied()) {
            mMediaPlayer.seekTo(mCurrentPosition);
        }
        setPlayState(STATE_PREPARED);
        if (!isMute() && mAudioFocusHelper != null) {
            mAudioFocusHelper.requestFocus();
        }
    }

    @Override
    public void onInfo(int what, int extra) {
        switch (what) {
            case MobileExoPlayer.MEDIA_INFO_BUFFERING_START:
                setPlayState(STATE_BUFFERING);
                break;
            case MobileExoPlayer.MEDIA_INFO_BUFFERING_END:
                setPlayState(STATE_BUFFERED);
                break;
            case MobileExoPlayer.MEDIA_INFO_RENDERING_START: // 视频/音频开始渲染
                setPlayState(STATE_PLAYING);
                mPlayerContainer.setKeepScreenOn(true);
                break;
            case MobileExoPlayer.MEDIA_INFO_VIDEO_ROTATION_CHANGED:
                if (mRenderView != null) mRenderView.setVideoRotation(extra);
                break;
        }
    }

    @Override
    public void onError() {
        mPlayerContainer.setKeepScreenOn(false);
        setPlayState(STATE_ERROR);
    }

    @Override
    public void onCompletion() {
        mPlayerContainer.setKeepScreenOn(false);
        mCurrentPosition = 0;
        if (mProgressManager != null) {
            //播放完成，清除进度
            mProgressManager.saveProgress(mProgressKey == null ? mUrl : mProgressKey, 0);
        }
        setPlayState(STATE_PLAYBACK_COMPLETED);
    }

    public int getCurrentPlayState() {
        return mCurrentPlayState;
    }

    public long getTcpSpeed() {
        return mMediaPlayer != null ? mMediaPlayer.getTcpSpeed() : 0;
    }

    public void setSpeed(float speed) {
        if (mMediaPlayer != null) {
            mMediaPlayer.setSpeed(speed);
        }
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuSpeed(getSpeed());
    }

    public float getSpeed() {
        return mMediaPlayer != null ? mMediaPlayer.getSpeed() : 1f;
    }

    public void setUrl(String url) {
        setUrl(url, null);
    }

    public void setUrl(String url, Map<String, String> headers) {
        mUrl = url;
        mHeaders = headers;
        mVideoSize[0] = 0;
        mVideoSize[1] = 0;
    }

    public void setProgressKey(String key) {
        mProgressKey = key;
    }

    /** 设置当前请求的直播属性，需在 start 前调用。 */
    public void setLive(boolean live) {
        mIsLive = live;
        if (mMediaPlayer != null) {
            mMediaPlayer.setLive(live);
        }
    }

    /**
     * 设置音量 0.0f-1.0f 之间
     *
     * @param v1 左声道音量
     * @param v2 右声道音量
     */
    public void setVolume(float v1, float v2) {
        if (mMediaPlayer != null) {
            mMediaPlayer.setVolume(v1, v2);
        }
    }

    public void setProgressManager(@Nullable ProgressManager progressManager) {
        this.mProgressManager = progressManager;
    }

    /** 循环播放，默认不循环播放 */
    public void setLooping(boolean looping) {
        mIsLooping = looping;
        if (mMediaPlayer != null) {
            mMediaPlayer.setLooping(looping);
        }
    }

    /**
     * 是否开启AudioFocus监听，默认开启，用于监听其它地方是否获取音频焦点，
     * 如果有其它地方获取了音频焦点，此播放器将做出相应反应，见 AudioFocusHelper。
     */
    public void setEnableAudioFocus(boolean enableAudioFocus) {
        mEnableAudioFocus = enableAudioFocus;
    }

    @Override
    public void onVideoSizeChanged(int videoWidth, int videoHeight) {
        mVideoSize[0] = videoWidth;
        mVideoSize[1] = videoHeight;

        if (mRenderView != null) {
            mRenderView.setScaleType(mCurrentScreenScaleType);
            mRenderView.setVideoSize(videoWidth, videoHeight);
        }
    }

    /** 设置视频比例 */
    public void setScreenScaleType(int screenScaleType) {
        mCurrentScreenScaleType = screenScaleType;
        if (mRenderView != null) {
            mRenderView.setScaleType(screenScaleType);
        }
    }

    /** 设置镜像旋转，暂不支持SurfaceView */
    public void setMirrorRotation(boolean enable) {
        if (mRenderView != null) {
            mRenderView.getView().setScaleX(enable ? -1 : 1);
        }
    }

    /** 截图，暂不支持SurfaceView */
    @Nullable
    public Bitmap doScreenShot() {
        if (mRenderView != null) {
            return mRenderView.doScreenShot();
        }
        return null;
    }

    /** 获取视频宽高,其中width: mVideoSize[0], height: mVideoSize[1] */
    public int[] getVideoSize() {
        return mVideoSize;
    }

    /** 旋转视频画面 @param rotation 角度 */
    public void setRotation(float rotation) {
        if (mRenderView != null) {
            mRenderView.setVideoRotation((int) rotation);
        }
    }

    protected void setPlayState(int playState) {
        mCurrentPlayState = playState;
        if (mOnStateChangeListeners != null) {
            for (OnStateChangeListener l : new ArrayList<>(mOnStateChangeListeners)) {
                if (l != null) {
                    l.onPlayStateChanged(playState);
                }
            }
        }
    }

    protected void setPlayerState(int playerState) {
        mCurrentPlayerState = playerState;
        if (mOnStateChangeListeners != null) {
            for (OnStateChangeListener l : new ArrayList<>(mOnStateChangeListeners)) {
                if (l != null) {
                    l.onPlayerStateChanged(playerState);
                }
            }
        }
    }

    public interface OnStateChangeListener {
        void onPlayerStateChanged(int playerState);

        void onPlayStateChanged(int playState);
    }

    public void addOnStateChangeListener(@NonNull OnStateChangeListener listener) {
        if (mOnStateChangeListeners == null) {
            mOnStateChangeListeners = new ArrayList<>();
        }
        mOnStateChangeListeners.add(listener);
    }

    public void setDanmuSeekListener(DanmuSeekListener listener) {
        danmuSeekListener = listener;
    }

    public void setDanmuPlaybackListener(DanmuPlaybackListener listener) {
        danmuPlaybackListener = listener;
    }

    @Override
    protected Parcelable onSaveInstanceState() {
        //activity切到后台后可能被系统回收，故在此处进行进度保存
        saveProgress();
        return super.onSaveInstanceState();
    }
}
