package com.shibma.island

import com.shibma.island.core.IslandActivity
import com.shibma.island.core.IslandPriorityQueue
import com.shibma.island.core.TrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandPriorityQueueTest {

    private fun sampleTrack(key: String, title: String) = TrackInfo(
        trackKey = key,
        title = title,
        artist = "Artist",
        album = "Album",
        packageName = "com.example.music",
        durationMs = 180_000L,
        positionMs = 10_000L,
        positionUpdateTimeMs = 100L,
        playbackSpeed = 1f,
        isPlaying = true
    )

    @Test
    fun ordersPrioritiesDeterministically() {
        var now = 1_000L
        val q = IslandPriorityQueue(clockMs = { now })

        q.upsert(IslandActivity.TimerProgress("t1", "Timer", "Clock", 0.5f, "02:00", createdAtMs = now))
        q.upsert(IslandActivity.MediaAndLyrics(track = sampleTrack("a|1", "Song 1"), createdAtMs = now))
        val afterOtp = q.upsert(IslandActivity.OtpAlert("otp1", "123456", "Bank", "Code 123456", createdAtMs = now, expiresAtMs = now + 5_000L))
        assertTrue(afterOtp.active is IslandActivity.OtpAlert)

        val afterCall = q.upsert(IslandActivity.IncomingCall("c1", "Caller", createdAtMs = now))
        assertTrue(afterCall.active is IslandActivity.IncomingCall)
        assertEquals(3, afterCall.queuedCount)

        // Dismiss call -> OTP returns
        assertTrue(q.dismiss("c1").active is IslandActivity.OtpAlert)

        // Advance clock past OTP expiration -> Media returns
        now += 6_000L
        val afterExpire = q.tickExpiration(now)
        assertTrue(afterExpire.active is IslandActivity.MediaAndLyrics)
    }

    @Test
    fun rejectsStaleMediaGenerationToken() {
        val q = IslandPriorityQueue(clockMs = { 1_000L })
        val gen1 = q.nextMediaGeneration()
        val gen2 = q.nextMediaGeneration()

        val staleResult = q.updateMediaIfCurrent(
            token = gen1,
            activity = IslandActivity.MediaAndLyrics(track = sampleTrack("old|1", "Old"))
        )
        assertNull(staleResult)

        val freshResult = q.updateMediaIfCurrent(
            token = gen2,
            activity = IslandActivity.MediaAndLyrics(track = sampleTrack("new|2", "New"))
        )
        assertEquals("New", (freshResult?.active as IslandActivity.MediaAndLyrics).track.title)
    }
}
