package com.shibma.island

import com.shibma.island.lyrics.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesStandardSyncedLrcAndOffset() {
        val raw = """
            [ti:Sample Song]
            [ar:Test Artist]
            [offset:500]
            [00:01.20]First line
            [00:05.500]Second line
            [00:10.00]Third line
        """.trimIndent()

        val data = LrcParser.parse(raw, "test artist|sample song", "Sample Song", "Test Artist", "LRCLIB")
        assertTrue(data.isSynced)
        assertEquals(500L, data.offsetMs)
        assertEquals(3, data.lines.size)
        assertEquals(1200L, data.lines[0].timestampMs)
        assertEquals(5500L, data.lines[1].timestampMs)
        assertEquals("Second line", data.lines[1].text)
        assertEquals(1, data.activeLineIndex(positionMs = 5200L))
    }

    @Test
    fun expandsMultiTimestampLinesInOrder() {
        val raw = "[00:10.00][01:00.00]Chorus hook\n[00:30.00]Verse"
        val data = LrcParser.parse(raw, "k|t")
        assertTrue(data.isSynced)
        assertEquals(3, data.lines.size)
        assertEquals(10_000L, data.lines[0].timestampMs)
        assertEquals(30_000L, data.lines[1].timestampMs)
        assertEquals(60_000L, data.lines[2].timestampMs)
        assertEquals("Chorus hook", data.lines[2].text)
    }

    @Test
    fun parsesEnhancedWordTimings() {
        val raw = "[00:12.00]<00:12.00>Hello <00:12.50>liquid <00:13.00>glass"
        val data = LrcParser.parse(raw, "k|t")
        assertTrue(data.isSynced)
        assertEquals("Hello liquid glass", data.lines[0].text)
        assertEquals(3, data.lines[0].words.size)
        assertEquals(12_500L, data.lines[0].words[1].startMs)
    }

    @Test
    fun fallsBackToPlainTextWhenNoTimestamps() {
        val raw = "Line one\nLine two\nLine three"
        val data = LrcParser.parse(raw, "k|t")
        assertFalse(data.isSynced)
        assertEquals(3, data.lines.size)
        assertEquals(-1, data.activeLineIndex(5_000L))
    }

    @Test
    fun computesExactNextLineDelay() {
        val raw = "[00:05.00]A\n[00:10.00]B"
        val data = LrcParser.parse(raw, "k|t")
        val delay = data.nextLineDelayMs(positionMs = 6_000L, playbackSpeed = 1.0f)
        assertEquals(4_000L, delay)
        val fastDelay = data.nextLineDelayMs(positionMs = 6_000L, playbackSpeed = 2.0f)
        assertEquals(2_000L, fastDelay)
    }
}
