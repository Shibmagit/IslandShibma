package com.shibma.island

import com.shibma.island.lyrics.TrackMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackMatcherTest {

    @Test
    fun stripsVideoAndRemasterNoiseFromTitles() {
        assertEquals("Blinding Lights", TrackMatcher.cleanTitle("Blinding Lights (Official Video)"))
        assertEquals("Starboy", TrackMatcher.cleanTitle("Starboy [Remastered 2024] feat. Daft Punk"))
        assertEquals("The Weeknd", TrackMatcher.cleanArtist("The Weeknd - Topic"))
    }

    @Test
    fun buildsConsistentTrackKeyAcrossPlayers() {
        val key1 = TrackMatcher.buildTrackKey("Levitating (Official Audio)", "Dua Lipa - Topic")
        val key2 = TrackMatcher.buildTrackKey("Levitating feat. DaBaby", "Dua Lipa")
        assertEquals(key1, key2)
    }

    @Test
    fun scoresExactMatchHighAndRejectsMismatch() {
        val high = TrackMatcher.scoreMatch(
            queryTitle = "Midnight City",
            queryArtist = "M83",
            queryDurationMs = 243_000L,
            candidateTitle = "Midnight City (Remastered)",
            candidateArtist = "M83",
            candidateDurationSec = 244.0
        )
        val low = TrackMatcher.scoreMatch(
            queryTitle = "Midnight City",
            queryArtist = "M83",
            queryDurationMs = 243_000L,
            candidateTitle = "Completely Different Song",
            candidateArtist = "M83",
            candidateDurationSec = 243.0
        )
        assertTrue("Expected high score, got $high", high > 0.9)
        assertTrue("Expected low score, got $low", low < 0.3)
    }
}
