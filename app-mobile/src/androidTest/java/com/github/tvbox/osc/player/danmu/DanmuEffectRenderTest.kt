package com.github.tvbox.osc.player.danmu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.TextPaint
import androidx.test.platform.app.InstrumentationRegistry
import com.github.tvbox.osc.util.DanmuAvatarPool
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Test

/** 离屏把每种特效皮肤画成图，检查底板、行首标记、演员名字和文字有没有错位（与逐帧引擎同一套画法） */
class DanmuEffectRenderTest {

    private val width = 1080

    @Test
    fun renderAllSkins() {
        render(44f, "danmu-effects-large.png")
        render(28f, "danmu-effects-small.png")
    }

    private fun render(fontSize: Float, fileName: String) {
        val rowHeight = (fontSize * 3.4f).toInt()

        val avatar = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        Canvas(avatar).drawColor(Color.rgb(96, 148, 208))
        DanmuAvatarPool.setCast(
            listOf(
                DanmuAvatarPool.Actor("陈坤", "test://chenkun"),
                DanmuAvatarPool.Actor("周迅", "test://zhouxun"),
                DanmuAvatarPool.Actor("一个特别长的演员名字", "test://long"),
            ),
        )
        DanmuAvatarPool.putBitmap("test://chenkun", avatar)

        val bitmap = Bitmap.createBitmap(width, rowHeight * 10, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(44, 48, 56))

        // 每行一套：皮肤 + 用哪个演员当徽章
        val rows = mutableListOf<Pair<DanmuEffect, Int>>()
        DanmuEffect.values().forEach { rows += it to 0 }
        rows += DanmuEffect.BADGE to 1 // 没头像，走首字兜底
        rows += DanmuEffect.BADGE to 2 // 超长名字，看截断
        rows += DanmuEffect.HEART to 0
        rows += DanmuEffect.SWORD to 0

        val text = "这段剧情太上头了哈哈"
        rows.forEachIndexed { index, (effect, actorIndex) ->
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
            paint.textSize = fontSize
            val layout = effect.layout(paint, fontSize, actorIndex)
            val itemWidth = paint.measureText(text) + layout.horizontal()
            val itemHeight = fontSize + layout.vertical()
            val left = fontSize
            val top = rowHeight * index + fontSize

            effect.drawFrame(canvas, paint, layout, left, top, itemWidth, itemHeight, 255)
            paint.style = Paint.Style.FILL
            paint.alpha = 255
            if (effect.wantsGradient()) {
                paint.color = Color.WHITE
                paint.shader = effect.textShader(
                    left + layout.textLeft, top + layout.padTop, itemWidth - layout.horizontal(),
                )
            } else {
                paint.shader = null
                paint.color = effect.textColor()
            }
            canvas.drawText(text, left + layout.textLeft, top + layout.padTop - paint.ascent(), paint)
            paint.shader = null
            effect.drawOverlay(
                canvas, paint, layout, left, top, itemWidth, itemHeight, 700L, actorIndex, 255,
            )
        }

        val dir = InstrumentationRegistry.getInstrumentation()
            .targetContext.getExternalFilesDir(null)
        val file = File(dir, fileName)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(file.length() > 0)
    }
}
