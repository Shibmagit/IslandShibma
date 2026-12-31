package com.shibma.island.lyrics

import com.shibma.island.core.LyricLine

data class ActiveWordSlice(
    val words: List<String>,
    val activeWordIndex: Int
)

/**
 * Pure Kotlin word-by-word lyrics sync engine.
 * - Uses enhanced LRC `<mm:ss.xx>` word timestamps when available.
 * - Smoothly interpolates across words between `[lineStart, nextLineStart]` for standard LRC files.
 * - Supports global lead-time offset (negative = show slightly early so eyes stay ahead of the beat!).
 */
object WordSyncHelper {

    fun resolveActiveWord(
        line: LyricLine,
        nextLineTimestampMs: Long?,
        positionMs: Long,
        combinedOffsetMs: Long
    ): ActiveWordSlice {
        val adjustedPos = positionMs + combinedOffsetMs

        // Enhanced word-level LRC timestamps present!
        if (line.words.isNotEmpty()) {
            val cleaned = line.words.map { it.text.trim() }.filter { it.isNotEmpty() }
            if (cleaned.isEmpty()) return ActiveWordSlice(emptyList(), -1)
            var activeIdx = 0
            for (i in line.words.indices) {
                if (line.words[i].startMs <= adjustedPos) {
                    activeIdx = i
                } else break
            }
            return ActiveWordSlice(
                words = cleaned,
                activeWordIndex = activeIdx.coerceIn(0, cleaned.lastIndex)
            )
        }

        // Standard line-level LRC: smooth proportional word timing
        val tokens = line.text.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return ActiveWordSlice(emptyList(), -1)

        val lineDurationMs = ((nextLineTimestampMs ?: (line.timestampMs + 3_500L)) - line.timestampMs)
            .coerceIn(600L, 12_000L)
        val elapsedMs = (adjustedPos - line.timestampMs).coerceIn(0L, lineDurationMs)
        val progress = elapsedMs.toFloat() / lineDurationMs.toFloat()

        // Weight slightly by word length so longer words linger naturally
        val totalWeight = tokens.sumOf { it.length.coerceAtLeast(1) }.toFloat()
        var acc = 0f
        var activeIdx = tokens.lastIndex
        for (i in tokens.indices) {
            acc += tokens[i].length.coerceAtLeast(1) / totalWeight
            if (progress <= acc) {
                activeIdx = i
                break
            }
        }
        return ActiveWordSlice(tokens, activeIdx.coerceIn(0, tokens.lastIndex))
    }

    /**
     * Compact 1–3 word window around [activeWordIndex] for ultra non-blocking SINGLE_WORD_PULSE mode.
     */
    fun shortWindow(slice: ActiveWordSlice, maxWords: Int = 3): String {
        if (slice.words.isEmpty() || slice.activeWordIndex < 0) return ""
        val half = maxWords / 2
        val start = (slice.activeWordIndex - half).coerceAtLeast(0)
        val end = (start + maxWords).coerceAtMost(slice.words.size)
        val adjStart = (end - maxWords).coerceAtLeast(0)
        return slice.words.subList(adjStart, end).joinToString(" ")
    }
}
