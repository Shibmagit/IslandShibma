package com.shibma.island.core

import java.util.concurrent.atomic.AtomicLong

/**
 * Pure, deterministic, thread-safe priority state machine for Shibma Island.
 *
 * Priority order (highest to lowest):
 * Incoming Call > Ongoing Call > OTP > Urgent Notification > Media & Synced Lyrics > Timer/Progress > System Banner > Idle
 *
 * Uses monotonically increasing generation tokens so late async updates (e.g., stale lyrics fetches)
 * cannot overwrite a newer track or higher-priority state.
 */
class IslandPriorityQueue(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private val entries = LinkedHashMap<String, IslandActivity>()
    private val generationCounter = AtomicLong(0L)
    private var mediaTrackGeneration = 0L

    fun nextMediaGeneration(): Long = synchronized(lock) {
        mediaTrackGeneration += 1L
        mediaTrackGeneration
    }

    fun currentMediaGeneration(): Long = synchronized(lock) {
        mediaTrackGeneration
    }

    /**
     * Inserts or replaces an activity by its [IslandActivity.id].
     * Returns the newly resolved winning [IslandActivity] and generation.
     */
    fun upsert(activity: IslandActivity): IslandState = synchronized(lock) {
        pruneExpiredLocked(clockMs())
        if (activity is IslandActivity.Idle) {
            entries.clear()
        } else {
            entries[activity.id] = activity
        }
        buildStateLocked()
    }

    /**
     * Conditionally updates media lyrics ONLY if [token] matches the latest media track generation.
     * Prevents race conditions when user skips songs rapidly.
     */
    fun updateMediaIfCurrent(token: Long, activity: IslandActivity.MediaAndLyrics): IslandState? =
        synchronized(lock) {
            if (token != mediaTrackGeneration) return null
            pruneExpiredLocked(clockMs())
            entries[activity.id] = activity
            buildStateLocked()
        }

    fun dismiss(activityId: String): IslandState = synchronized(lock) {
        entries.remove(activityId)
        pruneExpiredLocked(clockMs())
        buildStateLocked()
    }

    fun clearByPriority(priority: IslandPriority): IslandState = synchronized(lock) {
        entries.entries.removeAll { it.value.priority == priority }
        pruneExpiredLocked(clockMs())
        buildStateLocked()
    }

    fun clearAll(): IslandState = synchronized(lock) {
        entries.clear()
        buildStateLocked()
    }

    fun tickExpiration(nowMs: Long = clockMs()): IslandState = synchronized(lock) {
        pruneExpiredLocked(nowMs)
        buildStateLocked()
    }

    fun nextExpirationDelayMs(nowMs: Long = clockMs()): Long? = synchronized(lock) {
        val earliest = entries.values
            .mapNotNull { it.expiresAtMs }
            .minOrNull() ?: return null
        return (earliest - nowMs).coerceAtLeast(0L)
    }

    fun currentActivities(): List<IslandActivity> = synchronized(lock) {
        pruneExpiredLocked(clockMs())
        entries.values.sortedWith(
            compareByDescending<IslandActivity> { it.priority.rank }
                .thenByDescending { it.createdAtMs }
        )
    }

    fun snapshot(nowMs: Long = clockMs()): IslandState = synchronized(lock) {
        pruneExpiredLocked(nowMs)
        buildStateLocked()
    }

    private fun pruneExpiredLocked(nowMs: Long) {
        entries.entries.removeAll { (_, item) ->
            val exp = item.expiresAtMs
            exp != null && exp <= nowMs
        }
    }

    private fun buildStateLocked(): IslandState {
        val sorted = entries.values.sortedWith(
            compareByDescending<IslandActivity> { it.priority.rank }
                .thenByDescending { it.createdAtMs }
        )
        val winner = sorted.firstOrNull() ?: IslandActivity.Idle
        return IslandState(
            active = winner,
            queuedCount = (sorted.size - 1).coerceAtLeast(0),
            generation = generationCounter.incrementAndGet()
        )
    }
}
