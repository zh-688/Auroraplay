package com.github.tvbox.osc.player.render;

import android.graphics.Bitmap;
import android.view.View;

import androidx.annotation.NonNull;

import com.github.tvbox.osc.player.MobileExoPlayer;

/**
 * 渲染面抽象：SurfaceView 与 TextureView 两种真实实现共用。
 * 旧 doikki 的 IRenderView/RenderViewFactory 两层已删，创建由
 * MyVideoView 按渲染类型设置直接 new，不再走工厂。
 */
public interface VideoRenderView {

    /** 绑定播放器，内部把自己的 Surface 交给 Media3。 */
    void attachToPlayer(@NonNull MobileExoPlayer player);

    void setVideoSize(int videoWidth, int videoHeight);

    void setVideoRotation(int degree);

    /** MyMyVideoView.SCREEN_SCALE_* */
    void setScaleType(int scaleType);

    View getView();

    /** 截图；SurfaceView 不支持返回 null（抓帧走 PixelCopy）。 */
    Bitmap doScreenShot();

    void release();
}
