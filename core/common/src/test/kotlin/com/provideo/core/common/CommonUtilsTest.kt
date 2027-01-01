package com.provideo.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonUtilsTest {
    @Test
    fun `formats durations accurately`() {
        assertEquals("00:00", FormatUtils.formatDuration(0L))
        assertEquals("01:05", FormatUtils.formatDuration(65_000L))
        assertEquals("1:02:03", FormatUtils.formatDuration(3_723_000L))
    }

    @Test
    fun `formats sizes, speeds, delays, frequencies, and dB`() {
        assertEquals("0 B", FormatUtils.formatFileSize(0L))
        assertEquals("2.0 MB", FormatUtils.formatFileSize(2L * 1024L * 1024L))
        assertEquals("2x", FormatUtils.formatSpeed(2.0f))
        assertEquals("1.25x", FormatUtils.formatSpeed(1.25f))
        assertEquals("+250ms", FormatUtils.formatDelayMs(250L))
        assertEquals("-1.5s", FormatUtils.formatDelayMs(-1500L))
        assertEquals("1 kHz", FormatUtils.formatFrequency(1000))
        assertEquals("+6.0 dB", FormatUtils.formatDbFromMillibel(600))
    }

    @Test
    fun `sanitizes unsafe filenames and detects extensions`() {
        val sanitized = UriHelpers.sanitizeFileName("../../evil<script>.srt")
        assertFalse(sanitized.contains(".."))
        assertFalse(sanitized.contains("/"))
        assertFalse(sanitized.contains("\\"))
        assertTrue(UriHelpers.isSubtitleFileName("movie.en.ASS"))
        assertFalse(UriHelpers.isSubtitleFileName("payload.apk"))
        assertTrue(UriHelpers.isVideoFileName("film.mkv"))
        assertEquals("text/vtt", UriHelpers.subtitleMimeType("caption.vtt"))
        assertEquals("application/x-subrip", UriHelpers.subtitleMimeType("caption.srt"))
    }
}
