package com.shibma.island.media

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.shibma.island.core.BatteryGuard
import com.shibma.island.core.DiagnosticsLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Optional Usage Access monitor that auto-hides the island inside the active music player.
 *
 * Battery optimizations:
 * - Completely stopped when screen is off, no media is playing, or feature is disabled.
 * - Sticky last-known foreground package avoids losing state across sparse UsageEvents windows.
 * - Adaptive interval (1.5s normal / 3.5s battery saver) with explicit debounce.
 */
class ForegroundAppMonitor(private val context: Context) {

    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager

    private val _foregroundPackage = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = _foregroundPackage.asStateFlow()

    private var pollJob: Job? = null
    private var stickyPackage: String? = null
    private var lastCandidate: String? = null
    private var lastCandidateTimeMs: Long = 0L

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun startIfNeeded(scope: CoroutineScope, enabled: Boolean) {
        if (!enabled || !hasUsageAccess()) {
            stop()
            return
        }
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            DiagnosticsLog.log("Usage", "ForegroundAppMonitor active")
            while (isActive) {
                if (BatteryGuard.isScreenInteractive(context)) {
                    val detected = queryTopPackage()
                    if (detected != null) {
                        val now = System.currentTimeMillis()
                        if (detected == lastCandidate) {
                            if (now - lastCandidateTimeMs >= 300L && detected != stickyPackage) {
                                stickyPackage = detected
                                _foregroundPackage.value = detected
                            }
                        } else {
                            lastCandidate = detected
                            lastCandidateTimeMs = now
                            if (stickyPackage == null) {
                                stickyPackage = detected
                                _foregroundPackage.value = detected
                            }
                        }
                    }
                }
                delay(BatteryGuard.foregroundPollIntervalMs(BatteryGuard.isPowerSaveMode(context)))
            }
        }
    }

    fun stop() {
        if (pollJob != null) {
            pollJob?.cancel()
            pollJob = null
        }
    }

    private fun queryTopPackage(): String? = runCatching {
        val end = System.currentTimeMillis()
        val begin = end - 12_000L
        val events = usageStatsManager?.queryEvents(begin, end) ?: return@runCatching stickyPackage
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            @Suppress("DEPRECATION")
            val isForegroundEvent =
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            if (isForegroundEvent && event.timeStamp >= latestTime) {
                latestTime = event.timeStamp
                latestPkg = event.packageName
            }
        }
        latestPkg ?: stickyPackage
    }.getOrNull()
}
