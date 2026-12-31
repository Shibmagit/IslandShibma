package com.shibma.island.lyrics

import com.shibma.island.core.LyricLine
import com.shibma.island.core.LyricsData
import com.shibma.island.core.WordTiming

/**
 * Pure Kotlin LRC / Enhanced LRC / Plain-text lyrics parser.
 * Supports:
 * - Standard timestamps: [mm:ss.xx], [mm:ss.xxx], [mm:ss]
 * - Multi-timestamp lines: [00:12.00][01:20.00]Chorus line
 * - Offset tag: [offset:+/-ms]
 * - Word-level enhanced tags: <mm:ss.xx>word
 * - Plain text fallback when no timestamps exist
 */
object LrcParser {

    private val TIME_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_TAG_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val WORD_TAG_REGEX = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>([^<]*)""")
    private val META_TAG_REGEX = Regex("""\[(ti|ar|al|by|re|ve|length|au):[^\]]*]""", RegexOption.IGNORE_CASE)

    fun parse(
        rawText: String,
        trackKey: String,
        title: String = "",
        artist: String = "",
        source: String = "Local"
    ): LyricsData {
        if (rawText.isBlank()) {
            return LyricsData(
                trackKey = trackKey,
                title = title,
                artist = artist,
                source = source,
                isSynced = false,
                rawLrc = rawText
            )
        }

        var globalOffsetMs = 0L
        val syncedLines = mutableListOf<LyricLine>()
        val plainLines = mutableListOf<LyricLine>()

        rawText.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            OFFSET_TAG_REGEX.find(trimmed)?.let { match ->
                globalOffsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }

            if (META_TAG_REGEX.matches(trimmed)) {
                return@forEach
            }

            val timeMatches = TIME_TAG_REGEX.findAll(trimmed).toList()
            if (timeMatches.isNotEmpty()) {
                val contentRaw = trimmed.substring(timeMatches.last().range.last + 1).trim()
                val words = parseWordTimings(contentRaw)
                val cleanText = if (words.isNotEmpty()) {
                    words.joinToString("") { it.text }.trim()
                } else {
                    contentRaw
                }

                timeMatches.forEach { m ->
                    val ts = toMillis(
                        minutes = m.groupValues[1].toLong(),
                        seconds = m.groupValues[2].toLong(),
                        fraction = m.groupValues[3]
                    )
                    if (cleanText.isNotEmpty()) {
                        syncedLines.add(
                            LyricLine(
                                timestampMs = ts,
                                text = cleanText,
                                words = words
                            )
                        )
                    }
                }
            } else if (!trimmed.startsWith("[")) {
                plainLines.add(LyricLine(timestampMs = 0L, text = trimmed))
            }
        }

        return if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.timestampMs }
            LyricsData(
                trackKey = trackKey,
                title = title,
                artist = artist,
                source = source,
                isSynced = true,
                offsetMs = globalOffsetMs,
                lines = sorted,
                rawLrc = rawText
            )
        } else {
            LyricsData(
                trackKey = trackKey,
                title = title,
                artist = artist,
                source = source,
                isSynced = false,
                offsetMs = 0L,
                lines = plainLines,
                rawLrc = rawText
            )
        }
    }

    private fun parseWordTimings(content: String): List<WordTiming> {
        val matches = WORD_TAG_REGEX.findAll(content).toList()
        if (matches.isEmpty()) return emptyList()
        return matches.mapNotNull { m ->
            val wordText = m.groupValues[4]
            if (wordText.isEmpty()) return@mapNotNull null
            WordTiming(
                startMs = toMillis(
                    minutes = m.groupValues[1].toLong(),
                    seconds = m.groupValues[2].toLong(),
                    fraction = m.groupValues[3]
                ),
                text = wordText
            )
        }
    }

    private fun toMillis(minutes: Long, seconds: Long, fraction: String): Long {
        val fracMs = when (fraction.length) {
            0 -> 0L
            1 -> (fraction.toLongOrNull() ?: 0L) * 100L
            2 -> (fraction.toLongOrNull() ?: 0L) * 10L
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return (minutes * 60_000L) + (seconds * 1_000L) + fracMs
    }
}
