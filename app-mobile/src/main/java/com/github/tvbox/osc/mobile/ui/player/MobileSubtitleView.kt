package com.github.tvbox.osc.mobile.ui.player

import android.content.Context
import android.graphics.Color
import android.widget.FrameLayout
import androidx.media3.common.text.Cue
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import xyz.doikki.videoplayer.player.VideoView
import xyz.doikki.videoplayer.render.MeasureHelper

/** Keeps bitmap and styled text cues within the same viewport as the video. */
internal class MobileSubtitleView(context: Context) : FrameLayout(context) {
    internal val output = SubtitleView(context)
    private val measureHelper = MeasureHelper()
    private var videoWidth = 0
    private var videoHeight = 0
    private var screenScale = VideoView.SCREEN_SCALE_DEFAULT

    init {
        isClickable = false
        isFocusable = false
        output.isClickable = false
        // 0% 就是最低部：不留手势条安全距，也不用 Media3 默认的
        // bottomPaddingFraction 0.08（画面高度 8%，横屏约 29dp、竖屏约 64dp，
        // 以前显示 0% 字幕却明显不在最低部）。文字基线直接贴视频视口底边
        //（SubtitlePainter 关字体内边距并补 descent 按基线锚定，
        // 0% 时 g/y 下伸尾巴会被底边裁掉，上移 1% 避开）；
        // 上移百分比在此基础上线性叠加，与外挂字幕 layoutExternalSubtitle 同一公式。
        output.setBottomPaddingFraction(0f)
        addView(output)
    }

    fun setCues(cues: List<Cue>) = output.setCues(cues)

    fun clear() = output.setCues(null)

    fun setVideoGeometry(width: Int, height: Int, scale: Int) {
        if (videoWidth == width && videoHeight == height && screenScale == scale) return
        videoWidth = width
        videoHeight = height
        screenScale = scale
        measureHelper.setVideoSize(width, height)
        measureHelper.setScreenScale(scale)
        requestLayout()
    }

    fun setSubtitleSize(size: Int) =
        output.setFractionalTextSize(SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * size / 24f, true)

    /**
     * 字幕整体上移多少（画面高度的比例）。官方 SubtitleView 的 bottomPaddingFraction 是离底边的距离，
     * 不是「离顶部的位置」：以前填的 0.78 / 0.60 会把字幕抬到画面顶上，而且「中」比「高」还高。
     * 低 = 0 保留 PGS / ASS 自带的位置。
     */
    fun setSubtitlePosition(level: Int) {
        output.setBottomPaddingFraction(subtitleLift(level))
    }

    fun setSubtitleOffset(percent: Int) {
        output.setBottomPaddingFraction(percent.coerceIn(0, 60) / 100f)
    }

    /**
     * 视频视口高（px），外挂字幕百分比与内挂同一基数。
     * 按当前视频几何现算，不读 output.measuredHeight：用外挂字幕时本视图
     * 是 GONE、不参与测量，measuredHeight 是详情小窗等旧尺寸的残值，
     * 拿它算黑边会把外挂字幕垫高一截。
     */
    internal fun viewportHeightPx(hostWidth: Int, hostHeight: Int): Int {
        if (hostWidth <= 0 || hostHeight <= 0) return 0
        if (screenScale == VideoView.SCREEN_SCALE_MATCH_PARENT) return hostHeight
        return measureHelper.doMeasure(
            MeasureSpec.makeMeasureSpec(hostWidth, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(hostHeight, MeasureSpec.EXACTLY),
        )[1].coerceIn(0, hostHeight)
    }

    /** 视频视口底边距 host 底边的黑边高（px），外挂字幕贴视频底而非 host 底 */
    internal fun viewportBottomGapPx(hostWidth: Int, hostHeight: Int): Int =
        ((hostHeight - viewportHeightPx(hostWidth, hostHeight)) / 2).coerceAtLeast(0)

    fun setSubtitleStyle(color: Int, stroke: Boolean) {
        output.setStyle(CaptionStyleCompat(color, Color.TRANSPARENT, Color.TRANSPARENT,
            if (stroke) CaptionStyleCompat.EDGE_TYPE_OUTLINE else CaptionStyleCompat.EDGE_TYPE_NONE,
            Color.BLACK, null))
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(width, height)
        val size = if (screenScale == VideoView.SCREEN_SCALE_MATCH_PARENT) intArrayOf(width, height)
            else measureHelper.doMeasure(widthMeasureSpec, heightMeasureSpec)
        output.measure(MeasureSpec.makeMeasureSpec(size[0], MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(size[1], MeasureSpec.EXACTLY))
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val x = (width - output.measuredWidth) / 2
        val y = (height - output.measuredHeight) / 2
        output.layout(x, y, x + output.measuredWidth, y + output.measuredHeight)
    }
}

/** 字幕位置档位对应的上移量（画面高度的比例）：低 0、中 0.10、高 0.20。内挂和外挂字幕共用 */
internal fun subtitleLift(level: Int): Float = when (level) {
    1 -> 0.10f
    2 -> 0.20f
    else -> 0f
}
