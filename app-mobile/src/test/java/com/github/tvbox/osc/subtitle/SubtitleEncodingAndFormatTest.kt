package com.github.tvbox.osc.subtitle

import com.github.tvbox.osc.subtitle.format.FormatASS
import com.github.tvbox.osc.subtitle.format.FormatSRT
import com.github.tvbox.osc.subtitle.model.Subtitle
import com.github.tvbox.osc.subtitle.model.Time
import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 外挂字幕合同：自写编码探测认中文/日韩/BOM，SRT/ASS 时间与正文不串。 */
class SubtitleEncodingAndFormatTest {

    private fun decoded(bytes: ByteArray): String =
        String(bytes, Charset.forName(SubtitleLoader.detectEncoding(bytes)))

    @Test fun bomWinsBeforeContentGuessing() {
        assertEquals("UTF-8", SubtitleLoader.detectEncoding(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "字幕".toByteArray()))
        assertEquals("UTF-16LE", SubtitleLoader.detectEncoding("字幕".toByteArray(Charset.forName("UTF-16LE")).let { byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + it }))
        assertEquals("UTF-16BE", SubtitleLoader.detectEncoding("字幕".toByteArray(Charset.forName("UTF-16BE")).let { byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + it }))
    }

    @Test fun chineseJapaneseAndKoreanBytesDecodeBackToOriginalText() {
        val cases = listOf(
            "中文测试字幕，这是第一行对白。" to "GB18030",
            "繁體中文測試字幕，這是第一行對白。" to "Big5",
            "字幕テストです、これは日本語です。" to "Shift_JIS",
            "이것은 자막 테스트입니다" to "EUC-KR",
        )
        for ((text, charset) in cases) {
            assertEquals(charset, text, decoded(text.toByteArray(Charset.forName(charset))))
        }
    }

    @Test fun utf8AndPlainAsciiStayUtf8() {
        assertEquals("UTF-8", SubtitleLoader.detectEncoding("中文 UTF-8".toByteArray(Charsets.UTF_8)))
        assertEquals("UTF-8", SubtitleLoader.detectEncoding("plain subtitle".toByteArray(Charsets.US_ASCII)))
    }

    @Test fun srtKeepsMultilineTimesAndDuplicateStartCaptions() {
        val text = """
            1
            00:00:01,250 --> 00:00:03,500
            第一行
            第二行

            2
            00:00:01,250 --> 00:00:04,000
            同一开始时间

        """.trimIndent()
        val parsed = FormatSRT().parseFile("a.srt", ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
        assertTrue(parsed.built)
        assertEquals(2, parsed.captions.size)
        assertEquals(1_250, parsed.captions[1_250]?.start?.mseconds)
        assertEquals(3_500, parsed.captions[1_250]?.end?.mseconds)
        assertEquals("第一行<br />第二行<br />", parsed.captions[1_250]?.content)
        assertEquals("同一开始时间<br />", parsed.captions[1_251]?.content)
    }

    @Test fun assKeepsCommasInTextAndStripsOverrideTags() {
        val text = """
            [Script Info]
            Title: test
            Script Type: v4.00+

            [V4+ Styles]
            Format: Name, Fontname, Fontsize, PrimaryColour, BackColour, Bold, Italic, Underline, Alignment
            Style: Default, Arial, 20, &H00FFFFFF, &H00000000, 0, 0, 0, 2
            Style: Alt, Arial, 18, &H00FFFFFF, &H00000000, 0, 0, 0, 8

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.25,0:00:03.50,Default,,0,0,0,,{\an8}你好, 世界\N第二行
            Dialogue: 0,0:00:01.25,0:00:04.00,Alt,,0,0,0,,同开始

            [Fonts]
        """.trimIndent()
        val parsed = FormatASS().parseFile("a.ass", ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
        assertTrue(parsed.built)
        assertEquals(2, parsed.captions.size)
        assertEquals(1_250, parsed.captions[1_250]?.start?.mseconds)
        assertEquals(3_500, parsed.captions[1_250]?.end?.mseconds)
        assertEquals("你好, 世界<br />第二行", parsed.captions[1_250]?.content)
        assertEquals("同开始", parsed.captions[1_251]?.content)
        assertEquals("Default", parsed.captions[1_250]?.style?.iD)
        assertEquals("Alt", parsed.captions[1_251]?.style?.iD)
    }

    private fun cue(startMs: Int, endMs: Int, text: String) = Subtitle().apply {
        start = Time(startMs)
        end = Time(endMs)
        content = text
    }

    @Test fun finderBoundariesGapsAndEmpty() {
        val cues = listOf(cue(1_000, 3_000, "一"), cue(4_000, 5_000, "二"))
        // 起止含端点，句间空档与首尾之外无字幕
        assertEquals("一", SubtitleFinder.find(1_000, cues)?.content)
        assertEquals("一", SubtitleFinder.find(3_000, cues)?.content)
        assertNull(SubtitleFinder.find(3_500, cues))
        assertEquals("二", SubtitleFinder.find(5_000, cues)?.content)
        assertNull(SubtitleFinder.find(999, cues))
        assertNull(SubtitleFinder.find(5_001, cues))
        assertNull(SubtitleFinder.find(1_000, emptyList()))
        assertNull(SubtitleFinder.find(1_000, null))
    }

    @Test fun delayIsAbsoluteShiftNotAccumulated() {
        // 引擎口径：查找位置 = 播放位置 - 延时（正数延后），原始时间轴不改写。
        // 同一绝对延时重复下发结果不变，调回 0 立刻回到原句——旧累加实现回不去。
        val cues = listOf(cue(1_000, 3_000, "一"))
        fun at(positionMs: Long, delayMs: Long) =
            SubtitleFinder.find(positionMs - delayMs, cues)?.content
        assertEquals("一", at(1_200, 0))
        assertNull(at(1_200, 500)) // 延后 0.5s：1.2s 时还没轮到
        assertEquals("一", at(1_600, 500))
        assertEquals("一", at(1_600, 500)) // 重复下发同一绝对值不叠加
        assertEquals("一", at(700, -500)) // 提前 0.5s：0.7s 就出现
        assertEquals("一", at(1_200, 0)) // 调回 0 回原位
        // 延时不改写字幕本身的时间
        assertEquals(1_000, cues[0].start.mseconds)
        assertEquals(3_000, cues[0].end.mseconds)
    }
}
