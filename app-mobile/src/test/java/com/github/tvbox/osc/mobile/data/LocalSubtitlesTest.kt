package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalSubtitlesTest {
    @Test fun supportedExtensionsAreCaseInsensitive() {
        assertEquals("srt", LocalSubtitles.normalizedExtension("movie.SRT"))
        assertEquals("ass", LocalSubtitles.normalizedExtension("movie.ass"))
        assertEquals("vtt", LocalSubtitles.normalizedExtension("movie.vtt"))
        assertEquals("stl", LocalSubtitles.normalizedExtension("movie.stl"))
    }

    @Test fun ssaIsStoredAsAssForExistingParser() {
        assertEquals("ass", LocalSubtitles.normalizedExtension("movie.ssa"))
    }

    @Test fun unsupportedAndMissingExtensionsAreRejected() {
        assertEquals("", LocalSubtitles.normalizedExtension("movie.txt"))
        assertEquals("", LocalSubtitles.normalizedExtension("movie"))
        assertEquals("", LocalSubtitles.normalizedExtension(""))
    }

    @Test fun copiedNameUsesContentHashAndNormalizedExtension() {
        assertEquals("abc123.ass", LocalSubtitles.copiedFileName("abc123", "ass"))
    }

    @Test fun labelMarksLocalSourceAndFallsBackWhenNameBlank() {
        assertEquals("movie.srt（本地）", LocalSubtitles.label("movie.srt"))
        assertEquals("本地字幕（本地）", LocalSubtitles.label(""))
    }
}
