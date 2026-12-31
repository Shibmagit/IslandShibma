package com.shibma.island.core

import android.content.Context
import android.os.PowerManager

/**
 * Centralized battery & power-save helpers so overlays, animations, and polling
 * stay ultra-lightweight across all Android devices.
 */
object BatteryGuard {

    fun isScreenInteractive(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isInteractive
    }

    fun isPowerSaveMode(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isPowerSaveMode
    }

    /**
     * Foreground app check interval: adapts down in power-save mode.
     * Never runs when screen is off, idle, or auto-hide is disabled.
     */
    fun foregroundPollIntervalMs(powerSaveMode: Boolean): Long {
        return if (powerSaveMode) 3_500L else 1_500L
    }

    /**
     * Computes sleep delay for the lyrics coroutine so the CPU sleeps precisely
     * until the next lyric line changes when the pill is collapsed.
     */
    fun lyricsSleepDelayMs(
        isExpanded: Boolean,
        isPlaying: Boolean,
        powerSaveMode: Boolean,
        nextLineDelayMs: Long?
    ): Long {
        if (!isPlaying) return 60_000L
        if (isExpanded) {
            return if (powerSaveMode) 600L else 280L
        }
        return (nextLineDelayMs ?: 4_000L).coerceIn(80L, 12_000L)
    }
}
