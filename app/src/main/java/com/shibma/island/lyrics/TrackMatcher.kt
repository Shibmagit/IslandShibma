package com.shibma.island.lyrics

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure Kotlin track sanitizer & fuzzy matcher so lyrics hits match cleanly
 * across YouTube Music, Spotify, Apple Music, local players, etc.
 */
object TrackMatcher {

    private val PAREN_NOISE = Regex(
        """[\(\[][^\)\]]*(official|video|audio|lyric|lyrics|visualizer|remaster|remastered|mv|hd|4k|hq|explicit|clean|version|edit|live|mono|stereo|topic)[^\)\]]*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val FEAT_NOISE = Regex("""\b(feat\.?|ft\.?|featuring)\b.*$""", RegexOption.IGNORE_CASE)
    private val TOPIC_SUFFIX = Regex("""\s*-\s*topic$""", RegexOption.IGNORE_CASE)
    private val MULTI_SPACE = Regex("""\s+""")
    private val NON_ALNUM = Regex("""[^a-z0-9\s]""")

    fun cleanTitle(raw: String): String {
        return raw
            .replace(PAREN_NOISE, " ")
            .replace(FEAT_NOISE, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
            .ifBlank { raw.trim() }
    }

    fun cleanArtist(raw: String): String {
        val primary = raw
            .replace(TOPIC_SUFFIX, "")
            .replace(FEAT_NOISE, "")
            .split(",", ";", "&", "/")
            .firstOrNull()
            .orEmpty()
        return primary.replace(MULTI_SPACE, " ").trim().ifBlank { raw.trim() }
    }

    fun normalizeForKey(text: String): String {
        return text
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM, " ")
            .replace(MULTI_SPACE, " ")
            .trim()
    }

    fun buildTrackKey(title: String, artist: String): String {
        val cleanT = normalizeForKey(cleanTitle(title))
        val cleanA = normalizeForKey(cleanArtist(artist))
        return "$cleanA|$cleanT"
    }

    /**
     * Scores candidate match quality in range [0.0, 1.0].
     * Prefers exact normalized titles/artists and matching durations within tolerance.
     */
    fun scoreMatch(
        queryTitle: String,
        queryArtist: String,
        queryDurationMs: Long,
        candidateTitle: String,
        candidateArtist: String,
        candidateDurationSec: Double?
    ): Double {
        val qT = normalizeForKey(cleanTitle(queryTitle))
        val qA = normalizeForKey(cleanArtist(queryArtist))
        val cT = normalizeForKey(cleanTitle(candidateTitle))
        val cA = normalizeForKey(cleanArtist(candidateArtist))

        if (qT.isEmpty() || cT.isEmpty()) return 0.0

        val titleSim = similarity(qT, cT)
        val artistSim = if (qA.isEmpty() || cA.isEmpty()) 0.6 else similarity(qA, cA)

        val durationScore = if (queryDurationMs > 0L && candidateDurationSec != null && candidateDurationSec > 0.0) {
            val diffSec = abs((queryDurationMs / 1000.0) - candidateDurationSec)
            when {
                diffSec <= 2.5 -> 1.0
                diffSec <= 6.0 -> 0.85
                diffSec <= 12.0 -> 0.6
                diffSec <= 25.0 -> 0.25
                else -> 0.0
            }
        } else {
            0.75
        }

        // Strongly penalize poor title matches even if artist/duration match
        if (titleSim < 0.45) return titleSim * 0.3

        return (titleSim * 0.50) + (artistSim * 0.30) + (durationScore * 0.20)
    }

    fun similarity(a: String, b: String): Double {
        if (a == b) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val tokensA = a.split(" ").filter { it.isNotEmpty() }.toSet()
        val tokensB = b.split(" ").filter { it.isNotEmpty() }.toSet()
        val overlap = if (tokensA.isEmpty() || tokensB.isEmpty()) 0.0 else {
            tokensA.intersect(tokensB).size.toDouble() / max(tokensA.size, tokensB.size).toDouble()
        }
        val dist = levenshtein(a, b)
        val editSim = 1.0 - (dist.toDouble() / max(a.length, b.length).toDouble())
        return max(editSim, overlap * 0.92).coerceIn(0.0, 1.0)
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        val m = a.length
        val n = b.length
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(curr[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}
