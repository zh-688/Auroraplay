package com.github.tvbox.osc.player;

import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.github.tvbox.osc.util.ImgUtil;

import xyz.doikki.videoplayer.player.AbstractPlayer;
import xyz.doikki.videoplayer.player.VideoView;

public class MyVideoView extends VideoView {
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

    private ImageView artworkView;
    private DanmuSeekListener danmuSeekListener;
    private DanmuPlaybackListener danmuPlaybackListener;


    public MyVideoView(@NonNull Context context) {
        super(context, null);
    }

    public MyVideoView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs, 0);
    }

    public MyVideoView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public AbstractPlayer getMediaPlayer() {
        return mMediaPlayer;
    }

    public void setArtwork(String url) {
        if (TextUtils.isEmpty(url)) {
            clearArtwork();
            return;
        }
        if (artworkView == null) {
            artworkView = new ImageView(getContext());
            artworkView.setBackgroundColor(android.graphics.Color.BLACK);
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
    public android.view.SurfaceView getSurfaceView() {
        return mRenderView instanceof android.view.SurfaceView ? (android.view.SurfaceView) mRenderView : null;
    }

    /** 收起/恢复画面层，SurfaceView 不吃 alpha */
    public void setRenderViewVisible(boolean visible) {
        if (mRenderView != null) {
            mRenderView.getView().setVisibility(visible ? VISIBLE : GONE);
        }
    }

    @Override
    public void seekTo(long pos) {
        super.seekTo(pos);
        if (danmuSeekListener != null) danmuSeekListener.onDanmuSeek(pos);
    }

    @Override
    public void resume() {
        super.resume();
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuPlay();
    }

    @Override
    public void start() {
        super.start();
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuPlay();
    }

    @Override
    public void setSpeed(float speed) {
        super.setSpeed(speed);
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuSpeed(getSpeed());
    }

    @Override
    public void pause() {
        super.pause();
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuPause();
    }

    @Override
    public void release() {
        super.release();
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuRelease();
    }

    /** 切集软释放：弹幕照常拆（下一集重建），只保留播放器实例复用。 */
    @Override
    public void releaseForReuse() {
        super.releaseForReuse();
        if (danmuPlaybackListener != null) danmuPlaybackListener.onDanmuRelease();
    }

    public void setDanmuSeekListener(DanmuSeekListener listener) {
        danmuSeekListener = listener;
    }

    public void setDanmuPlaybackListener(DanmuPlaybackListener listener) {
        danmuPlaybackListener = listener;
    }
}
