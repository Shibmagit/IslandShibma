package com.shibma.island

import com.shibma.island.core.LyricLine
import com.shibma.island.core.WordTiming
import com.shibma.island.lyrics.WordSyncHelper
import org.junit.Assert.assertEquals
import org.junit.Test

class WordSyncHelperTest {

    @Test
    fun resolvesEnhancedWordTimingsAccurately() {
        val line = LyricLine(
            timestampMs = 1_000L,
            text = "Hello liquid glass",
            words = listOf(
                WordTiming(1_000L, "Hello"),
                WordTiming(1_500L, "liquid"),
                WordTiming(2_200L, "glass")
            )
        )
        val slice1 = WordSyncHelper.resolveActiveWord(line, 3_000L, positionMs = 1_600L, combinedOffsetMs = 0L)
        assertEquals(1, slice1.activeWordIndex)
        assertEquals("liquid", slice1.words[slice1.activeWordIndex])

        // Lead time (-300ms shifts earlier? Note positive combinedOffset advances lookup)
        val slice2 = WordSyncHelper.resolveActiveWord(line, 3_000L, positionMs = 2_000L, combinedOffsetMs = 300L)
        assertEquals(2, slice2.activeWordIndex)
    }

    @Test
    fun interpolatesStandardLrcAndBuildsCompactWindow() {
        val line = LyricLine(timestampMs = 0L, text = "One two three four five six")
        val slice = WordSyncHelper.resolveActiveWord(line, nextLineTimestampMs = 6_000L, positionMs = 3_000L, combinedOffsetMs = 0L)
        val short = WordSyncHelper.shortWindow(slice, maxWords = 3)
        assertEquals(3, short.split(" ").size)
    }
}
