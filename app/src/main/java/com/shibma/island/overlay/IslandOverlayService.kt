package com.shibma.island.overlay

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.shibma.island.IslandApplication
import com.shibma.island.MainActivity
import com.shibma.island.R
import com.shibma.island.calls.CallMonitor
import com.shibma.island.core.BatteryGuard
import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.IslandActivity
import com.shibma.island.core.IslandMode
import com.shibma.island.core.IslandPriority
import com.shibma.island.core.IslandPriorityQueue
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.IslandState
import com.shibma.island.core.LyricsData
import com.shibma.island.core.TrackInfo
import com.shibma.island.lyrics.LrcParser
import com.shibma.island.lyrics.LyricsFetcher
import com.shibma.island.media.ForegroundAppMonitor
import com.shibma.island.media.MediaTracker
import com.shibma.island.notifications.IslandNotificationListener
import com.shibma.island.notifications.ListenerEvent
import com.shibma.island.core.LyricPlacement
import com.shibma.island.system.CutoutMath
import com.shibma.island.system.CutoutRect
import com.shibma.island.system.HorizontalAnchor
import com.shibma.island.system.LyricPlacementMath
import com.shibma.island.system.SystemEventMonitor
import com.shibma.island.system.VerticalAnchor
import com.shibma.island.ui.StandbyLyricsActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Core overlay controller for Shibma Island (v0.4.0).
 *
 * Incorporates battle-tested patterns verified directly in `bughunter11/Islandify` & `isumitjatav/dot-island`:
 * 1) Prefers `TYPE_ACCESSIBILITY_OVERLAY` (via optional zero-read `IslandAccessibilityService`) so the island
 *    sits ABOVE the system status bar on OriginOS 6 / Android 16 with zero icon bleed and real touch handling.
 *    Seamlessly falls back to `TYPE_APPLICATION_OVERLAY` when Accessibility isn't enabled.
 * 2) Uses `Gravity.TOP or Gravity.LEFT` + `WRAP_CONTENT` + `addOnLayoutChangeListener { applyPos() }`
 *    so animated width changes ALWAYS re-center pixel-perfectly around the punch-hole with ZERO jitter!
 * 3) Zero `FLAG_BLUR_BEHIND` (never blurs the user's underlying screen!).
 * 4) Computes exact `cameraGapDp` and `cameraSafeTopDp` so NOTHING hides behind the camera lens.
 */
class IslandOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var appWindowManager: WindowManager
    private lateinit var mediaTracker: MediaTracker
    private lateinit var systemMonitor: SystemEventMonitor
    private lateinit var foregroundMonitor: ForegroundAppMonitor
    private lateinit var lyricsFetcher: LyricsFetcher
    private lateinit var tiltTracker: TiltLightTracker

    private val priorityQueue = IslandPriorityQueue()
    private val _settingsFlow = MutableStateFlow(IslandSettings())
    private var currentSettings = IslandSettings()
    private var inputFocusRequested = false
    private var previewTickJob: Job? = null

    private var activeWindowManager: WindowManager? = null
    private var activeWindowType: Int = 0
    private var overlayView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lyricOverlayView: ComposeView? = null
    private var lyricLayoutParams: WindowManager.LayoutParams? = null
    private var lyricWindowManager: WindowManager? = null
    private var lyricWindowType: Int = 0
    private val _detachedLyricsActive = MutableStateFlow(false)
    private var detectedCutout: CutoutRect? = null
    private var statusBarHeightPx: Int = 0
    private var lastInsetSignature: String = ""
    private val _isWindowFixedExpanded = MutableStateFlow(false)
    private val _isPillVisible = MutableStateFlow(false)
    private var isWindowFixedExpanded = false
    private var visibilityGeneration = 0L
    private var collapseShrinkJob: Job? = null
    private var exitDetachJob: Job? = null
    private var autoCollapseJob: Job? = null
    private var pauseAutoHideJob: Job? = null
    private var pausedHidden = false
    private var lastTrackKeyForPause: String? = null
    private var lastPlayingForPause: Boolean? = null
    private var lyricsDismissedForTrackKey: String? = null

    private var lyricsFetchJob: Job? = null
    private var lyricsTickJob: Job? = null
    private var expirationJob: Job? = null
    private var otpClearJob: Job? = null

    private var activeLyrics: LyricsData? = null
    private var activeLyricsTrackKey: String? = null
    private var currentLyricsStatus: String = ""

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        appWindowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val app = IslandApplication.instance
        mediaTracker = MediaTracker(this)
        systemMonitor = SystemEventMonitor(this)
        foregroundMonitor = ForegroundAppMonitor(this)
        lyricsFetcher = LyricsFetcher(app.lyricsCache)
        tiltTracker = TiltLightTracker(this)

        detectedCutout = externalCutoutHint
        createNotificationChannel()
        startForegroundCompat()

        _isRunning.value = true
        DiagnosticsLog.log("Service", "IslandOverlayService v0.4.0 started")

        observeSettings()
        observeSystemEvents()
        observeListenerEvents()
        observeMedia()
        observeForegroundApp()

        systemMonitor.start()
        mediaTracker.start()
        IslandNotificationListener.requestRebindSafe(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch { IslandApplication.instance.preferences.updateServiceEnabled(false) }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PREVIEW -> triggerPreview(intent.getStringExtra(EXTRA_PREVIEW_TYPE) ?: "lyrics")
            ACTION_CUTOUT_UPDATED -> {
                val next = externalCutoutHint
                if (next != detectedCutout) {
                    detectedCutout = next
                    applyPos()
                }
            }
            ACTION_WINDOW_HOST_CHANGED -> {
                detachOverlay()
                detachLyricsOverlay()
                applyOverlayState(priorityQueue.snapshot())
            }
            ACTION_REFRESH_MEDIA -> mediaTracker.refreshActiveSessions()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        collapseShrinkJob?.cancel()
        exitDetachJob?.cancel()
        autoCollapseJob?.cancel()
        pauseAutoHideJob?.cancel()
        tiltTracker.stop()
        detachLyricsOverlay()
        detachOverlay()
        previewTickJob?.cancel()
        lyricsFetchJob?.cancel()
        lyricsTickJob?.cancel()
        expirationJob?.cancel()
        otpClearJob?.cancel()
        foregroundMonitor.stop()
        mediaTracker.stop()
        systemMonitor.stop()
        serviceScope.cancel()
        store.clear()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        DiagnosticsLog.log("Service", "IslandOverlayService stopped cleanly")
    }

    private fun observeSettings() {
        serviceScope.launch {
            IslandApplication.instance.preferences.settingsFlow.collect { settings ->
                currentSettings = settings
                _settingsFlow.value = settings
                foregroundMonitor.startIfNeeded(
                    scope = serviceScope,
                    enabled = settings.autoHideInPlayer &&
                        settings.enabledActivities.mediaLyrics &&
                        mediaTracker.currentTrack.value?.isPlaying == true &&
                        systemMonitor.isScreenInteractive.value
                )
                updateNotificationText()
                if (settings.gyroTiltReflection && overlayView != null) tiltTracker.start() else tiltTracker.stop()
                applyOverlayState(priorityQueue.snapshot())
                applyPos()
            }
        }
    }

    private fun observeSystemEvents() {
        serviceScope.launch {
            systemMonitor.isScreenInteractive.collect { interactive ->
                if (!interactive) {
                    detachLyricsOverlay()
                    detachOverlay()
                    tiltTracker.stop()
                    lyricsTickJob?.cancel()
                    previewTickJob?.cancel()
                    foregroundMonitor.stop()
                } else {
                    mediaTracker.refreshActiveSessions()
                    foregroundMonitor.startIfNeeded(
                        scope = serviceScope,
                        enabled = currentSettings.autoHideInPlayer && mediaTracker.currentTrack.value?.isPlaying == true
                    )
                    applyOverlayState(priorityQueue.tickExpiration())
                    restartLyricsTicker()
                }
            }
        }

        serviceScope.launch {
            systemMonitor.isLandscape.collect {
                lastInsetSignature = ""
                applyOverlayState(priorityQueue.snapshot())
                applyPos()
            }
        }

        serviceScope.launch {
            systemMonitor.systemEvents.collect { event ->
                val allowed = when (event) {
                    is IslandActivity.ChargingBanner -> currentSettings.enabledActivities.chargingAndBattery
                    is IslandActivity.BluetoothBanner -> currentSettings.enabledActivities.bluetoothAudio
                    else -> true
                }
                if (allowed) pushActivity(event)
            }
        }
    }

    private fun observeListenerEvents() {
        serviceScope.launch {
            IslandNotificationListener.events.collect { ev ->
                when (ev) {
                    is ListenerEvent.MediaTokenFound -> mediaTracker.onNotificationSessionToken(ev.token)
                    is ListenerEvent.OtpDetected -> {
                        if (currentSettings.enabledActivities.otp) {
                            pushActivity(ev.otp.copy(autoClearSeconds = currentSettings.otpAutoClearSeconds))
                        }
                    }
                    is ListenerEvent.ActivityPosted -> {
                        val a = ev.activity
                        val allowed = when (a) {
                            is IslandActivity.IncomingCall, is IslandActivity.OngoingCall -> currentSettings.enabledActivities.calls
                            is IslandActivity.TimerProgress -> currentSettings.enabledActivities.timersAndProgress
                            is IslandActivity.NotificationAlert -> currentSettings.enabledActivities.notifications && a.packageName !in currentSettings.blockedNotificationPackages
                            else -> true
                        }
                        if (allowed) pushActivity(a)
                    }
                    is ListenerEvent.ActivityRemoved -> applyOverlayState(priorityQueue.dismiss(ev.id))
                }
            }
        }
    }

    private fun observeMedia() {
        serviceScope.launch {
            mediaTracker.currentTrack.collect { track ->
                if (track == null || !currentSettings.enabledActivities.mediaLyrics) {
                    lyricsFetchJob?.cancel()
                    lyricsTickJob?.cancel()
                    foregroundMonitor.stop()
                    activeLyrics = null
                    activeLyricsTrackKey = null
                    applyOverlayState(priorityQueue.clearByPriority(IslandPriority.MEDIA_LYRICS))
                    return@collect
                }
                previewTickJob?.cancel()
                val trackChanged = lastTrackKeyForPause != track.trackKey
                val playChanged = lastPlayingForPause != track.isPlaying
                lastTrackKeyForPause = track.trackKey
                lastPlayingForPause = track.isPlaying

                // Islandify smart pause auto-hide: keep pill briefly when paused, then smoothly exit!
                if (trackChanged) {
                    lyricsDismissedForTrackKey = null
                }
                if (track.isPlaying || trackChanged) {
                    pauseAutoHideJob?.cancel()
                    pausedHidden = false
                } else if (playChanged && !track.isPlaying && currentSettings.pauseAutoHideSeconds > 0) {
                    pauseAutoHideJob?.cancel()
                    pauseAutoHideJob = serviceScope.launch {
                        delay(currentSettings.pauseAutoHideSeconds * 1000L)
                        pausedHidden = true
                        DiagnosticsLog.log("AutoHide", "Hiding paused media after ${currentSettings.pauseAutoHideSeconds}s")
                        applyOverlayState(priorityQueue.snapshot())
                    }
                }

                foregroundMonitor.startIfNeeded(
                    scope = serviceScope,
                    enabled = currentSettings.autoHideInPlayer && track.isPlaying && systemMonitor.isScreenInteractive.value
                )
                val offset = IslandApplication.instance.offsetStore.getOffsetMs(track.trackKey)
                val pos = track.currentPositionMs(SystemClock.elapsedRealtime())
                _playbackProgressMs.value = if (track.durationMs > 0L) pos.coerceIn(0L, track.durationMs) else pos
                val sameLyrics = activeLyricsTrackKey == track.trackKey && activeLyrics != null
                val lyrics = if (sameLyrics) activeLyrics else null
                pushActivity(
                    IslandActivity.MediaAndLyrics(
                        track = track,
                        lyrics = lyrics,
                        activeLineIndex = lyrics?.activeLineIndex(pos, offset) ?: -1,
                        lyricOffsetMs = offset,
                        lyricsStatus = if (sameLyrics) "" else currentLyricsStatus
                    )
                )
                if (!sameLyrics && currentSettings.lyricsEnabledForCurrentMode) {
                    triggerLyricsFetch(track)
                }
                restartLyricsTicker()
            }
        }
    }

    private fun observeForegroundApp() {
        serviceScope.launch {
            foregroundMonitor.foregroundPackage.collect {
                applyOverlayState(priorityQueue.snapshot())
            }
        }
    }

    private fun currentScreenSizePx(): Pair<Int, Int> {
        val wm = activeWindowManager ?: appWindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.currentWindowMetrics.bounds
            b.width() to b.height()
        } else resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
    }

    private fun triggerLyricsFetch(track: TrackInfo) {
        if (!currentSettings.lyricsEnabledForCurrentMode) return
        lyricsFetchJob?.cancel()
        val generation = priorityQueue.nextMediaGeneration()
        activeLyricsTrackKey = track.trackKey
        activeLyrics = null
        currentLyricsStatus = if (currentSettings.offlineOnly) "Offline mode — no cached lyrics" else "Searching lyrics…"

        lyricsFetchJob = serviceScope.launch {
            val fetched = lyricsFetcher.fetch(
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                offlineOnly = currentSettings.offlineOnly,
                allowFallbacks = currentSettings.lyricsFallbackSources
            )
            if (generation != priorityQueue.currentMediaGeneration()) return@launch
            activeLyrics = fetched
            currentLyricsStatus = if (fetched == null) {
                if (currentSettings.offlineOnly) "No offline lyrics cached" else "No synced lyrics found"
            } else ""
            val latestTrack = mediaTracker.currentTrack.value ?: return@launch
            val offset = IslandApplication.instance.offsetStore.getOffsetMs(latestTrack.trackKey)
            val pos = latestTrack.currentPositionMs(SystemClock.elapsedRealtime())
            val updated = priorityQueue.updateMediaIfCurrent(
                token = generation,
                activity = IslandActivity.MediaAndLyrics(
                    track = latestTrack,
                    lyrics = fetched,
                    activeLineIndex = fetched?.activeLineIndex(pos, offset) ?: -1,
                    lyricOffsetMs = offset,
                    lyricsStatus = currentLyricsStatus
                )
            )
            if (updated != null) {
                applyOverlayState(updated)
                restartLyricsTicker()
            }
        }
    }

    private fun restartLyricsTicker() {
        lyricsTickJob?.cancel()
        if (!currentSettings.lyricsEnabledForCurrentMode) return
        val track = mediaTracker.currentTrack.value ?: return
        if (!track.isPlaying || !systemMonitor.isScreenInteractive.value) return
        val lyrics = activeLyrics ?: return
        if (!lyrics.isSynced || lyrics.lines.isEmpty()) return

        lyricsTickJob = serviceScope.launch {
            while (isActive) {
                val curTrack = mediaTracker.currentTrack.value ?: break
                if (!curTrack.isPlaying || !systemMonitor.isScreenInteractive.value) break
                val offset = IslandApplication.instance.offsetStore.getOffsetMs(curTrack.trackKey)
                val rawPos = curTrack.currentPositionMs(SystemClock.elapsedRealtime())
                val clampedPos = if (curTrack.durationMs > 0L) rawPos.coerceIn(0L, curTrack.durationMs) else rawPos
                _playbackProgressMs.value = clampedPos

                val idx = lyrics.activeLineIndex(clampedPos, offset + currentSettings.lyricLeadOffsetMs)
                val currentMedia = _islandState.value.active as? IslandActivity.MediaAndLyrics
                if (currentMedia != null && currentMedia.id == "active_media" && currentMedia.activeLineIndex != idx) {
                    applyOverlayState(
                        priorityQueue.upsert(
                            currentMedia.copy(track = curTrack, lyrics = lyrics, activeLineIndex = idx, lyricOffsetMs = offset)
                        )
                    )
                }
                val nextDelay = lyrics.nextLineDelayMs(clampedPos, curTrack.playbackSpeed, offset + currentSettings.lyricLeadOffsetMs)
                val sleepMs = if (currentSettings.lyricDisplayMode != com.shibma.island.core.LyricDisplayMode.LINE_BY_LINE) {
                    if (BatteryGuard.isPowerSaveMode(this@IslandOverlayService)) 320L else 150L
                } else {
                    BatteryGuard.lyricsSleepDelayMs(
                        isExpanded = _islandState.value.isExpanded,
                        isPlaying = curTrack.isPlaying,
                        powerSaveMode = BatteryGuard.isPowerSaveMode(this@IslandOverlayService),
                        nextLineDelayMs = nextDelay
                    )
                }
                delay(sleepMs)
            }
        }
    }

    private fun pushActivity(activity: IslandActivity) {
        applyOverlayState(priorityQueue.upsert(activity))
        scheduleExpiration()
    }

    private fun scheduleExpiration() {
        expirationJob?.cancel()
        val delayMs = priorityQueue.nextExpirationDelayMs() ?: return
        expirationJob = serviceScope.launch {
            delay(delayMs + 50L)
            applyOverlayState(priorityQueue.tickExpiration())
            scheduleExpiration()
        }
    }

    private fun shouldSuppress(state: IslandState): Pair<Boolean, String> {
        if (!systemMonitor.isScreenInteractive.value) return true to "Screen off"
        if (state.active is IslandActivity.Idle) return true to "Idle"
        if (currentSettings.autoHideFullscreenLandscape && systemMonitor.isLandscape.value &&
            state.active !is IslandActivity.IncomingCall && state.active !is IslandActivity.OtpAlert
        ) return true to "Landscape fullscreen"
        val activeMedia = state.active as? IslandActivity.MediaAndLyrics
        if (activeMedia != null && activeMedia.id == "active_media") {
            if (pausedHidden && !activeMedia.track.isPlaying) return true to "Paused auto-hide"
            if (currentSettings.autoHideInPlayer) {
                val topPkg = foregroundMonitor.foregroundPackage.value
                if (topPkg != null && topPkg == activeMedia.track.packageName) return true to "Inside music player"
            }
        }
        return false to ""
    }

    private fun scheduleAutoCollapse() {
        autoCollapseJob?.cancel()
        val sec = currentSettings.autoCollapseSeconds
        if (sec <= 0 || !_islandState.value.isExpanded || inputFocusRequested) return
        autoCollapseJob = serviceScope.launch {
            delay(sec * 1000L)
            if (_islandState.value.isExpanded && !inputFocusRequested) {
                collapseSmoothly()
            }
        }
    }

    private fun collapseSmoothly() {
        collapseShrinkJob?.cancel()
        autoCollapseJob?.cancel()
        inputFocusRequested = false
        _islandState.value = _islandState.value.copy(isExpanded = false)
        collapseShrinkJob = serviceScope.launch {
            delay(205L)
            if (!_islandState.value.isExpanded) {
                setWindowExpandedSurface(false)
            }
        }
    }

    private fun canDrawAnyOverlay(): Boolean {
        return IslandAccessibilityService.instance != null || Settings.canDrawOverlays(this)
    }

    private fun applyOverlayState(rawState: IslandState) {
        val prevExpanded = _islandState.value.isExpanded
        val keepExpanded = prevExpanded && rawState.active.id == _islandState.value.active.id
        val (suppressed, reason) = shouldSuppress(rawState)

        val finalState = rawState.copy(
            isExpanded = keepExpanded && !suppressed,
            isOverlaySuppressed = suppressed,
            suppressionReason = reason
        )
        _islandState.value = finalState

        if (suppressed || !canDrawAnyOverlay()) {
            detachLyricsOverlay()
            if (overlayView != null && _isPillVisible.value) {
                val exitGen = ++visibilityGeneration
                _isPillVisible.value = false
                autoCollapseJob?.cancel()
                exitDetachJob?.cancel()
                exitDetachJob = serviceScope.launch {
                    delay(205L)
                    if (exitGen == visibilityGeneration && !_isPillVisible.value) {
                        detachOverlay()
                    }
                }
            } else if (overlayView == null) {
                detachOverlay()
            }
            return
        }

        // Cancel any pending exit and smoothly bloom in!
        visibilityGeneration += 1L
        exitDetachJob?.cancel()

        val activeMedia = finalState.active as? IslandActivity.MediaAndLyrics
        val lyricsOn = currentSettings.lyricsEnabledForCurrentMode
        val dismissedBySwipe = activeMedia != null && lyricsDismissedForTrackKey == activeMedia.track.trackKey
        val useDetachedLyrics = !finalState.isExpanded &&
            !dismissedBySwipe &&
            activeMedia != null &&
            lyricsOn &&
            activeMedia.lyrics != null &&
            activeMedia.activeLineIndex >= 0 &&
            (currentSettings.lyricPlacement != LyricPlacement.INSIDE_PILL ||
                currentSettings.companionCenteredOverCamera ||
                currentSettings.hideDuplicateSongInfo ||
                (currentSettings.islandMode == IslandMode.FULL_ISLAND && currentSettings.showLyricsUnderCamera))
        val hideMainForLyricsOnly = currentSettings.shouldHideMainCompanionPill(finalState.active, finalState.isExpanded)
        _detachedLyricsActive.value = useDetachedLyrics

        if (hideMainForLyricsOnly) {
            // ALWAYS skip duplicate Companion song pill — even while lyrics are loading or unavailable!
            detachOverlay()
            if (useDetachedLyrics) ensureLyricsOverlayAttached(mainPillVisible = false) else detachLyricsOverlay()
            return
        }

        val wasDetached = overlayView == null
        ensureOverlayAttached()
        if (wasDetached) {
            _isPillVisible.value = false
            serviceScope.launch {
                delay(16L)
                _isPillVisible.value = true
            }
        } else {
            _isPillVisible.value = true
        }
        if (finalState.isExpanded) {
            detachLyricsOverlay()
            setWindowExpandedSurface(true, finalState.active)
            scheduleAutoCollapse()
        } else if (!isWindowFixedExpanded) {
            updateWindowFlags(false)
            applyPos()
            if (useDetachedLyrics) ensureLyricsOverlayAttached(mainPillVisible = true) else detachLyricsOverlay()
        }
    }

    private fun computeFixedExpandedSizePx(activity: IslandActivity): Pair<Int, Int> {
        val dens = resources.displayMetrics.density.coerceAtLeast(0.5f)
        val screenW = screenWidthPx()
        val widthPx = (screenW - (16f * dens).toInt()).coerceIn((288f * dens).toInt(), (400f * dens).toInt())
        val cutout = detectedCutout ?: externalCutoutHint
        val safeTopDp = if (cutout != null && CutoutMath.isValidTopCutout(cutout, screenW)) {
            (cutout.bottom / dens) + 8f
        } else 42f
        val extraTop = if (currentSettings.islandMode == IslandMode.FULL_ISLAND || isPillOverCamera(isExpanded = true)) {
            (safeTopDp.coerceIn(28f, 52f) - 10f).coerceAtLeast(0f)
        } else 0f
        val baseCardDp = when (activity) {
            is IslandActivity.MediaAndLyrics -> {
                if (currentSettings.lyricsEnabledForCurrentMode && !activity.lyrics?.lines.isNullOrEmpty()) 288f else 156f
            }
            is IslandActivity.NotificationAlert -> {
                if (activity.actions.any { it.hasRemoteInput }) 196f else 132f
            }
            is IslandActivity.IncomingCall -> 142f
            is IslandActivity.OngoingCall -> 126f
            is IslandActivity.OtpAlert -> 138f
            is IslandActivity.TimerProgress -> 138f
            else -> 116f
        }
        // Small headroom so shadows never clip, ZERO relayoutWindow() during animation!
        val heightPx = ((baseCardDp + extraTop + 12f) * dens).toInt()
        return widthPx to heightPx
    }

    /**
     * Switches the WindowManager surface ONCE between:
     * - Fixed pixel (expandedW x expandedH) before expand starts (0 relayoutWindow IPCs during animation!)
     * - WRAP_CONTENT after collapse animation completes (0 blocked touches while idle/collapsed!)
     */
    private fun setWindowExpandedSurface(expanded: Boolean, activity: IslandActivity = _islandState.value.active) {
        val v = overlayView ?: return
        val p = layoutParams ?: return
        val wm = activeWindowManager ?: return
        val dens = resources.displayMetrics.density
        val screenW = screenWidthPx()
        val nextFlags = buildWindowFlags(expanded)

        if (expanded) {
            val (wPx, hPx) = computeFixedExpandedSizePx(activity)
            val nx = ((screenW - wPx) / 2).coerceAtLeast(0)
            val ny = computeTargetY(dens)
            val changed = !isWindowFixedExpanded || p.width != wPx || p.height != hPx || p.x != nx || p.y != ny || p.flags != nextFlags
            isWindowFixedExpanded = true
            _isWindowFixedExpanded.value = true
            if (changed) {
                p.width = wPx
                p.height = hPx
                p.x = nx
                p.y = ny
                p.flags = nextFlags
                runCatching { wm.updateViewLayout(v, p) }
            }
        } else {
            isWindowFixedExpanded = false
            _isWindowFixedExpanded.value = false
            val wrap = WindowManager.LayoutParams.WRAP_CONTENT
            val changed = p.width != wrap || p.height != wrap || p.flags != nextFlags
            p.width = wrap
            p.height = wrap
            p.flags = nextFlags
            if (changed) {
                runCatching { wm.updateViewLayout(v, p) }
            }
            v.post { applyPos() }
        }
    }

    private fun resolveHost(): Pair<Context, Pair<WindowManager, Int>> {
        val a11y = IslandAccessibilityService.instance
        return if (a11y != null) {
            val wm = a11y.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            a11y to (wm to WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY)
        } else {
            this to (appWindowManager to WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
        }
    }

    private fun screenWidthPx(): Int {
        val wm = activeWindowManager ?: appWindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            wm.currentWindowMetrics.bounds.width()
        } else resources.displayMetrics.widthPixels
    }

    private fun ensureOverlayAttached() {
        val (hostCtx, wmPair) = resolveHost()
        val (wm, winType) = wmPair

        if (overlayView != null && activeWindowType != winType) {
            detachOverlay()
        }
        if (overlayView != null) return

        val density = resources.displayMetrics.density
        val screenW = screenWidthPx()
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            winType,
            buildWindowFlags(isExpanded = false),
            PixelFormat.TRANSLUCENT
        ).apply {
            // Exact Islandify pattern: TOP|LEFT with applyPos() guarantees rock-solid centering across app switches!
            gravity = Gravity.TOP or Gravity.LEFT
            x = 0
            y = computeTargetY(density)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                if (currentSettings.highRefresh120Hz) {
                    runCatching {
                        val best = (hostCtx.display ?: appWindowManager.defaultDisplay)?.supportedModes?.maxByOrNull { it.refreshRate }
                        if (best != null && best.refreshRate >= 90f) preferredDisplayModeId = best.modeId
                    }
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val view = ComposeView(hostCtx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@IslandOverlayService)
            setViewTreeSavedStateRegistryOwner(this@IslandOverlayService)
            setViewTreeViewModelStoreOwner(this@IslandOverlayService)
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE && _islandState.value.isExpanded) {
                    inputFocusRequested = false
                    _islandState.value = _islandState.value.copy(isExpanded = false)
                    updateWindowFlags(false)
                }
                false
            }
            setOnApplyWindowInsetsListener { _, insets ->
                val found = extractTopCutout(insets, screenW)
                val sbTop = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
                } else {
                    @Suppress("DEPRECATION")
                    insets.systemWindowInsetTop
                }
                val sig = "${screenW}:$found:$sbTop"
                if (sig != lastInsetSignature) {
                    lastInsetSignature = sig
                    if (found != null) {
                        detectedCutout = found
                        externalCutoutHint = found
                    }
                    if (sbTop > 0) statusBarHeightPx = sbTop
                    DiagnosticsLog.log("Cutout", "Cutout=$found, statusBar=${statusBarHeightPx}px")
                    post { applyPos() }
                }
                insets
            }
            // Re-center ONLY while resting collapsed — NEVER fight a fixed expanded animation surface!
            addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ ->
                if (!isWindowFixedExpanded && r - l != or - ol) post { applyPos() }
            }
            setContent {
                val uiState by islandState.collectAsState()
                val uiSettings by _settingsFlow.collectAsState()
                val fixedSurface by _isWindowFixedExpanded.collectAsState()
                val pillVisible by _isPillVisible.collectAsState()
                val detachedLyrics by _detachedLyricsActive.collectAsState()
                val tiltAngle by tiltTracker.lightAngleRad.collectAsState()
                val dens = resources.displayMetrics.density.coerceAtLeast(0.5f)
                val sw = screenWidthPx()
                val cutout = detectedCutout ?: externalCutoutHint
                val gapDp = CutoutMath.computeCameraGapDp(cutout, uiSettings.cutoutConfig.preset, dens, uiSettings.cutoutConfig.cameraGapDp, sw)
                val safeTopDp = if (cutout != null && CutoutMath.isValidTopCutout(cutout, sw)) {
                    (cutout.bottom / dens) + 8f
                } else 42f

                IslandPillOverlay(
                    state = uiState,
                    settings = uiSettings,
                    powerSaveMode = BatteryGuard.isPowerSaveMode(this@IslandOverlayService),
                    cameraGapDp = gapDp,
                    cameraSafeTopDp = safeTopDp,
                    fixedSurfaceActive = fixedSurface,
                    isAboveStatusBar = activeWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    pillOverlapsCamera = isPillOverCamera(uiState.isExpanded),
                    isVisible = pillVisible,
                    detachedLyricsActive = detachedLyrics,
                    tiltAngleRad = if (uiSettings.gyroTiltReflection) tiltAngle else null,
                    progressMsFlow = playbackProgressMs,
                    callbacks = callbacks
                )
            }
        }

        val added = runCatching { wm.addView(view, lp) }
        if (added.isSuccess) {
            overlayView = view
            layoutParams = lp
            activeWindowManager = wm
            activeWindowType = winType
            val modeLabel = if (winType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY) "A11Y (Above Status Bar)" else "OVERLAY (Standard)"
            DiagnosticsLog.log("Overlay", "Attached using $modeLabel")
            if (currentSettings.gyroTiltReflection) tiltTracker.start()
        } else {
            DiagnosticsLog.log("Overlay", "Attach failed: ${added.exceptionOrNull()?.message}")
        }
    }

    private fun isPillOverCamera(isExpanded: Boolean): Boolean {
        val dens = resources.displayMetrics.density.coerceAtLeast(0.5f)
        val sw = screenWidthPx()
        val cutout = detectedCutout ?: externalCutoutHint
        val cfg = currentSettings.cutoutConfig
        val targetY = computeTargetY(dens)
        val pillH = ((if (isExpanded) 138f else cfg.heightDp.coerceIn(30f, 52f)) * dens).toInt()
        val pillW = ((if (isExpanded) ((sw / dens) - 16f).coerceIn(288f, 400f) else cfg.widthDp.coerceIn(124f, 260f)) * dens).toInt()
        val offsetXPx = if (currentSettings.islandMode == IslandMode.COMPANION) (cfg.companionXDp * dens).toInt() else (cfg.offsetXDp * dens).toInt()
        val pillLeft = ((sw - pillW) / 2) + offsetXPx
        return CutoutMath.pillOverlapsCutout(pillLeft, pillW, targetY, pillH, cutout, sw)
    }

    private fun effectiveStatusBarPx(density: Float): Int {
        if (statusBarHeightPx > 0) return statusBarHeightPx
        val resId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val fallback = if (resId > 0) resources.getDimensionPixelSize(resId) else (32f * density).toInt()
        val cutoutBottom = (detectedCutout ?: externalCutoutHint)?.bottom ?: 0
        return maxOf(fallback, cutoutBottom)
    }

    private fun computeTargetY(density: Float): Int {
        val cfg = currentSettings.cutoutConfig
        val sbPx = effectiveStatusBarPx(density)
        val isAboveSb = activeWindowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY

        return if (currentSettings.islandMode == IslandMode.COMPANION) {
            val isMediaActive = _islandState.value.active is IslandActivity.MediaAndLyrics
            // CRITICAL: Only center non-media alerts (OTP/Calls/Reply/Charging/Bluetooth/Timers) over camera!
            // Keep Media/Lyrics cleanly below native OS island so it NEVER overlaps Origin Island!
            if (currentSettings.companionCenteredOverCamera && !isMediaActive) {
                val cutout = detectedCutout ?: externalCutoutHint
                val baseY = if (cutout != null && CutoutMath.isValidTopCutout(cutout, screenWidthPx())) {
                    (cutout.centerY - (cfg.heightDp * density) / 2f).toInt().coerceAtLeast((4f * density).toInt())
                } else (6f * density).toInt()
                if (!isAboveSb && currentSettings.keepClearOfStatusBar) {
                    sbPx + (4f * density).toInt() + (cfg.offsetYDp * density).toInt().coerceAtLeast(0)
                } else (baseY + (cfg.offsetYDp * density).toInt()).coerceAtLeast(0)
            } else {
                val rawY = (cfg.companionYDp * density).toInt().coerceAtLeast(0)
                if (currentSettings.keepClearOfStatusBar) rawY.coerceAtLeast(sbPx + (4f * density).toInt()) else rawY
            }
        } else {
            // In Full Island Mode without Accessibility overlay, stay cleanly below the status bar when guard is ON
            if (!isAboveSb && currentSettings.keepClearOfStatusBar) {
                return sbPx + (4f * density).toInt() + (cfg.offsetYDp * density).toInt().coerceAtLeast(0)
            }
            val cutout = detectedCutout ?: externalCutoutHint
            val baseY = if (cutout != null && CutoutMath.isValidTopCutout(cutout, screenWidthPx())) {
                (cutout.centerY - (cfg.heightDp * density) / 2f).toInt().coerceAtLeast((4f * density).toInt())
            } else {
                (6f * density).toInt()
            }
            (baseY + (cfg.offsetYDp * density).toInt()).coerceAtLeast(0)
        }
    }

    private fun applyPos() {
        val v = overlayView ?: return
        val p = layoutParams ?: return
        val wm = activeWindowManager ?: return
        if (isWindowFixedExpanded || v.width <= 0) return

        val density = resources.displayMetrics.density
        val cfg = currentSettings.cutoutConfig
        val screenW = screenWidthPx()
        val offsetXPx = if (currentSettings.islandMode == IslandMode.COMPANION) {
            (cfg.companionXDp * density).toInt()
        } else {
            (cfg.offsetXDp * density).toInt()
        }
        val nx = (screenW - v.width) / 2 + offsetXPx
        val ny = computeTargetY(density)
        if (p.x != nx || p.y != ny) {
            p.x = nx
            p.y = ny
            runCatching { wm.updateViewLayout(v, p) }
        }
    }

    private fun updateWindowFlags(isExpanded: Boolean) {
        val v = overlayView ?: return
        val p = layoutParams ?: return
        val wm = activeWindowManager ?: return
        val nextFlags = buildWindowFlags(isExpanded)
        if (p.flags != nextFlags) {
            p.flags = nextFlags
            runCatching { wm.updateViewLayout(v, p) }
        }
    }

    private fun detachOverlay() {
        collapseShrinkJob?.cancel()
        tiltTracker.stop()
        isWindowFixedExpanded = false
        _isWindowFixedExpanded.value = false
        val v = overlayView ?: return
        runCatching { activeWindowManager?.removeViewImmediate(v) }
        overlayView = null
        layoutParams = null
        activeWindowManager = null
        activeWindowType = 0
        inputFocusRequested = false
    }

    private fun buildWindowFlags(isExpanded: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (!inputFocusRequested) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (isExpanded) {
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        }
        if (currentSettings.ghostTouchClickThrough && !isExpanded) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun extractTopCutout(insets: WindowInsets, screenWidthPx: Int): CutoutRect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
        val cutout = insets.displayCutout ?: return null
        val rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cutout.boundingRectTop
        } else {
            cutout.boundingRects.firstOrNull { !it.isEmpty } ?: return null
        }
        if (rect.isEmpty) return null
        val candidate = CutoutRect(rect.left, rect.top, rect.right, rect.bottom)
        return candidate.takeIf { CutoutMath.isValidTopCutout(it, screenWidthPx) }
    }

    private val callbacks = IslandCallbacks(
        onToggleExpand = {
            performHaptic()
            val cur = _islandState.value
            val expanding = !cur.isExpanded
            collapseShrinkJob?.cancel()
            if (expanding) {
                setWindowExpandedSurface(true, cur.active)
                serviceScope.launch {
                    delay(16L)
                    _islandState.value = _islandState.value.copy(isExpanded = true)
                    scheduleAutoCollapse()
                    restartLyricsTicker()
                }
            } else {
                collapseSmoothly()
            }
        },
        onCollapse = {
            performHaptic()
            collapseSmoothly()
        },
        onUserInteraction = {
            if (_islandState.value.isExpanded) scheduleAutoCollapse()
        },
        onCycleNext = {
            performHaptic()
            val list = priorityQueue.currentActivities()
            if (list.size <= 1) {
                val id = _islandState.value.active.id
                applyOverlayState(priorityQueue.dismiss(id))
            } else {
                // Move current front to dismissed temporarily so user peeks next queued item
                val id = _islandState.value.active.id
                applyOverlayState(priorityQueue.dismiss(id))
            }
        },
        onFocusNeeded = { needed ->
            if (inputFocusRequested != needed) {
                inputFocusRequested = needed
                if (needed) autoCollapseJob?.cancel() else scheduleAutoCollapse()
                updateWindowFlags(_islandState.value.isExpanded)
            }
        },
        onDismiss = { id ->
            performHaptic()
            collapseShrinkJob?.cancel()
            isWindowFixedExpanded = false
            _isWindowFixedExpanded.value = false
            inputFocusRequested = false
            applyOverlayState(priorityQueue.dismiss(id))
            DiagnosticsLog.log("Gesture", "Hidden/dismissed island: $id")
        },
        onCopyOtp = { code, autoClearSec ->
            performHaptic()
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("OTP", code))
            Toast.makeText(this, "Copied OTP: $code", Toast.LENGTH_SHORT).show()
            if (autoClearSec > 0) {
                otpClearJob?.cancel()
                otpClearJob = serviceScope.launch {
                    delay(autoClearSec * 1000L)
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) cm.clearPrimaryClip()
                        else cm.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
            applyOverlayState(priorityQueue.clearByPriority(IslandPriority.OTP_ALERT))
        },
        onPlayPause = { performHaptic(); mediaTracker.playPause() },
        onSkipNext = { performHaptic(); mediaTracker.skipNext() },
        onSkipPrev = { performHaptic(); mediaTracker.skipPrevious() },
        onSeekTo = { posMs -> performHaptic(); mediaTracker.seekTo(posMs); _playbackProgressMs.value = posMs },
        onToggleLyricsForCurrentMode = {
            performHaptic()
            val mode = currentSettings.islandMode
            val nextEnabled = !currentSettings.lyricsEnabledForCurrentMode
            currentSettings = if (mode == IslandMode.COMPANION) {
                currentSettings.copy(showLyricsInCompanion = nextEnabled)
            } else {
                currentSettings.copy(showLyricsInFullMode = nextEnabled)
            }
            _settingsFlow.value = currentSettings
            serviceScope.launch {
                IslandApplication.instance.preferences.updateLyricsForMode(mode, nextEnabled)
            }
            if (!nextEnabled) {
                lyricsFetchJob?.cancel()
                lyricsTickJob?.cancel()
            } else {
                lyricsDismissedForTrackKey = null
                mediaTracker.currentTrack.value?.let { track ->
                    if (activeLyricsTrackKey != track.trackKey || activeLyrics == null) {
                        triggerLyricsFetch(track)
                    }
                    restartLyricsTicker()
                }
            }
            // Resize fixed expanded surface smoothly to match lyrics ON/OFF height!
            if (_islandState.value.isExpanded) {
                setWindowExpandedSurface(true, _islandState.value.active)
            }
            val msg = if (nextEnabled) "Lyrics ON (${mode.displayName})" else "Lyrics OFF (${mode.displayName})"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            DiagnosticsLog.log("Lyrics", msg)
        },
        onAdjustLyricOffset = { trackKey, deltaMs ->
            performHaptic()
            serviceScope.launch {
                val store = IslandApplication.instance.offsetStore
                val nextOffset = store.getOffsetMs(trackKey) + deltaMs
                store.setOffsetMs(trackKey, nextOffset)
                val cur = _islandState.value.active as? IslandActivity.MediaAndLyrics ?: return@launch
                val idx = cur.lyrics?.activeLineIndex(_playbackProgressMs.value, nextOffset) ?: -1
                applyOverlayState(priorityQueue.upsert(cur.copy(lyricOffsetMs = nextOffset, activeLineIndex = idx)))
            }
        },
        onCallAnswer = { call -> performHaptic(); runCatching { call.answerIntent?.send() }; applyOverlayState(priorityQueue.dismiss(call.id)) },
        onCallDecline = { call -> performHaptic(); runCatching { call.declineIntent?.send() }; applyOverlayState(priorityQueue.dismiss(call.id)) },
        onCallHangup = { call -> performHaptic(); runCatching { call.hangupIntent?.send() }; applyOverlayState(priorityQueue.dismiss(call.id)) },
        onCallMute = { call -> performHaptic(); runCatching { call.muteIntent?.send() } },
        onCallSpeaker = { performHaptic(); CallMonitor.toggleSpeaker(this) },
        onInlineReply = { action, replyText ->
            performHaptic()
            val remote = action.remoteInput ?: return@IslandCallbacks
            val intent = Intent()
            val bundle = Bundle().apply { putCharSequence(remote.resultKey, replyText) }
            RemoteInput.addResultsToIntent(arrayOf(remote), intent, bundle)
            runCatching {
                action.pendingIntent?.send(this, 0, intent)
                Toast.makeText(this, "Reply sent", Toast.LENGTH_SHORT).show()
            }
        },
        onTriggerAction = { action -> performHaptic(); runCatching { action.pendingIntent?.send() } },
        onOpenNotification = { notif ->
            performHaptic()
            launchSourceApp(notif.packageName, notif.contentIntent)
            collapseSmoothly()
            applyOverlayState(priorityQueue.dismiss(notif.id))
        },
        onOpenSourceApp = { pkg, contentIntent, dismissId ->
            performHaptic()
            launchSourceApp(pkg, contentIntent)
            collapseSmoothly()
            if (dismissId != null) {
                applyOverlayState(priorityQueue.dismiss(dismissId))
            }
        }
    )

    private fun launchSourceApp(pkg: String, contentIntent: PendingIntent?) {
        var launched = false
        if (contentIntent != null) {
            launched = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val opts = ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                        )
                        .toBundle()
                    contentIntent.send(this, 0, null, null, null, null, opts)
                } else {
                    contentIntent.send()
                }
            }.isSuccess
        }
        if (!launched && pkg.isNotBlank()) {
            val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            if (launchIntent != null) {
                launched = runCatching { startActivity(launchIntent) }.isSuccess
            }
        }
        if (!launched) {
            Toast.makeText(this, "Could not open app", Toast.LENGTH_SHORT).show()
        } else {
            DiagnosticsLog.log("Launch", "Opened source app: ${pkg.ifBlank { "PendingIntent" }}")
        }
    }

    private fun performHaptic() {
        if (!currentSettings.hapticFeedback) return
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vib.vibrate(VibrationEffect.createOneShot(12L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun triggerPreview(type: String) {
        previewTickJob?.cancel()
        when (type) {
            "otp" -> pushActivity(IslandActivity.OtpAlert("preview_otp", "482913", "Shibma Demo", "Your verification code is 482913.", packageName = packageName, autoClearSeconds = currentSettings.otpAutoClearSeconds))
            "notification" -> pushActivity(IslandActivity.NotificationAlert("preview_notif", packageName, "Messages", "Alex", "Swipe up or toward camera to hide ✨", true, expiresAtMs = System.currentTimeMillis() + 10_000L))
            "call" -> pushActivity(IslandActivity.IncomingCall("preview_call", "Maya Sharma", "Preview Incoming Call", expiresAtMs = System.currentTimeMillis() + 10_000L))
            "charging" -> pushActivity(IslandActivity.ChargingBanner("preview_charge", 72, true, "44.0W", "Flash / Super fast charging", expiresAtMs = System.currentTimeMillis() + 6_500L))
            "bluetooth" -> pushActivity(IslandActivity.BluetoothBanner("preview_bt", "Buds Pro", 85, expiresAtMs = System.currentTimeMillis() + 6_500L))
            "timer" -> pushActivity(IslandActivity.TimerProgress("preview_timer", "Focus Timer", "Clock", 0.62f, "04:18", isTimer = true, packageName = packageName, appName = "Shibma Demo", expiresAtMs = System.currentTimeMillis() + 8_000L))
            else -> {
                lyricsDismissedForTrackKey = null
                val sampleLrc = LrcParser.parse(
                    "[00:00.00]Split cleanly around the camera lens\n[00:03.50]Lyrics match your selected theme\n[00:07.00]Swipe left, right, or up to hide\n[00:11.00]Zero jank spring morphing ✨",
                    "preview|demo", "Aurora Glass Demo", "Shibma Island", "Preview"
                )
                val duration = 15_000L
                val startPos = 3_500L
                _playbackProgressMs.value = startPos
                pushActivity(
                    IslandActivity.MediaAndLyrics(
                        id = "preview_media",
                        track = TrackInfo("preview|demo", "Aurora Glass Demo", "Shibma Island", "Preview", packageName, duration, startPos, SystemClock.elapsedRealtime(), 1f, true, 0xFF2DD4BF.toInt()),
                        lyrics = sampleLrc,
                        activeLineIndex = sampleLrc.activeLineIndex(startPos),
                        expiresAtMs = System.currentTimeMillis() + 16_000L
                    )
                )
                previewTickJob = serviceScope.launch {
                    var pos = startPos
                    while (isActive && pos < duration) {
                        delay(300L)
                        pos = (pos + 300L).coerceAtMost(duration)
                        _playbackProgressMs.value = pos
                        val cur = _islandState.value.active as? IslandActivity.MediaAndLyrics ?: break
                        if (cur.id != "preview_media") break
                        val idx = sampleLrc.activeLineIndex(pos)
                        if (idx != cur.activeLineIndex) applyOverlayState(priorityQueue.upsert(cur.copy(activeLineIndex = idx)))
                    }
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.service_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.service_channel_description)
                setShowBadge(false)
            }
        )
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stopIntent = PendingIntent.getService(this, 1, Intent(this, IslandOverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val standbyIntent = PendingIntent.getActivity(this, 2, Intent(this, StandbyLyricsActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = if (currentSettings.islandMode == IslandMode.COMPANION) getString(R.string.service_notification_text_companion) else getString(R.string.service_notification_text_full)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_island)
            .setContentTitle(getString(R.string.service_notification_title))
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_standby), standbyIntent)
            .addAction(0, getString(R.string.action_stop), stopIntent)
            .build()
    }

    private fun updateNotificationText() {
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification())
    }

    private fun computeMainPillBottomPx(density: Float, mainPillVisible: Boolean): Int {
        if (!mainPillVisible) return 0
        val pillH = (currentSettings.cutoutConfig.heightDp.coerceIn(30f, 52f) * density).toInt()
        return computeTargetY(density) + pillH
    }

    private fun ensureLyricsOverlayAttached(mainPillVisible: Boolean) {
        val (hostCtx, wmPair) = resolveHost()
        val (wm, winType) = wmPair
        if (lyricOverlayView != null && lyricWindowType != winType) {
            detachLyricsOverlay()
        }
        val (sw, sh) = currentScreenSizePx()
        val dens = resources.displayMetrics.density.coerceAtLeast(0.5f)
        val cutoutBottom = (detectedCutout ?: externalCutoutHint)?.bottom ?: 0
        val effectivePlace = if (currentSettings.lyricPlacement == LyricPlacement.INSIDE_PILL) {
            LyricPlacement.BELOW_CAMERA
        } else currentSettings.lyricPlacement

        val avoidMainBottomPx = if (mainPillVisible && effectivePlace in setOf(LyricPlacement.BELOW_CAMERA, LyricPlacement.MID_TOP, LyricPlacement.BELOW_EXPANDED_CARD)) {
            computeMainPillBottomPx(dens, mainPillVisible = true)
        } else 0

        val placement = LyricPlacementMath.compute(
            placement = effectivePlace,
            screenWidthPx = sw,
            screenHeightPx = sh,
            statusBarHeightPx = effectiveStatusBarPx(dens),
            cutoutBottomPx = cutoutBottom,
            density = dens,
            customXDp = currentSettings.lyricCustomXDp,
            customYDp = currentSettings.lyricCustomYDp,
            keepClearOfStatusBar = currentSettings.keepClearOfStatusBar,
            avoidMainPillBottomPx = avoidMainBottomPx
        )

        val hGrav = when (placement.horizontalAnchor) {
            HorizontalAnchor.START -> Gravity.START
            HorizontalAnchor.END -> Gravity.END
            HorizontalAnchor.CENTER -> Gravity.CENTER_HORIZONTAL
        }
        val vGrav = if (placement.verticalAnchor == VerticalAnchor.BOTTOM) Gravity.BOTTOM else Gravity.TOP
        val grav = vGrav or hGrav

        if (lyricOverlayView != null) {
            val lp = lyricLayoutParams ?: return
            if (lp.gravity != grav || lp.x != placement.xPx || lp.y != placement.yPx) {
                lp.gravity = grav
                lp.x = placement.xPx
                lp.y = placement.yPx
                runCatching { wm.updateViewLayout(lyricOverlayView, lp) }
            }
            return
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            winType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = grav
            x = placement.xPx
            y = placement.yPx
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }

        val view = ComposeView(hostCtx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@IslandOverlayService)
            setViewTreeSavedStateRegistryOwner(this@IslandOverlayService)
            setViewTreeViewModelStoreOwner(this@IslandOverlayService)
            setContent {
                val uiState by islandState.collectAsState()
                val uiSettings by _settingsFlow.collectAsState()
                val tilt by tiltTracker.lightAngleRad.collectAsState()
                val media = uiState.active as? IslandActivity.MediaAndLyrics
                if (media != null && !uiState.isExpanded) {
                    val d = resources.displayMetrics.density.coerceAtLeast(0.5f)
                    val effPlace = if (uiSettings.lyricPlacement == LyricPlacement.INSIDE_PILL) LyricPlacement.BELOW_CAMERA else uiSettings.lyricPlacement
                    val avoidBottom = if (
                        !(uiSettings.hideDuplicateSongInfo && uiSettings.islandMode == IslandMode.COMPANION) &&
                        effPlace in setOf(LyricPlacement.BELOW_CAMERA, LyricPlacement.MID_TOP, LyricPlacement.BELOW_EXPANDED_CARD)
                    ) computeMainPillBottomPx(d, mainPillVisible = true) else 0
                    val curPlace = LyricPlacementMath.compute(
                        placement = effPlace,
                        screenWidthPx = screenWidthPx(),
                        screenHeightPx = currentScreenSizePx().second,
                        statusBarHeightPx = effectiveStatusBarPx(d),
                        cutoutBottomPx = (detectedCutout ?: externalCutoutHint)?.bottom ?: 0,
                        density = d,
                        customXDp = uiSettings.lyricCustomXDp,
                        customYDp = uiSettings.lyricCustomYDp,
                        keepClearOfStatusBar = uiSettings.keepClearOfStatusBar,
                        avoidMainPillBottomPx = avoidBottom
                    )
                    FloatingLyricsOverlayPill(
                        media = media,
                        settings = uiSettings,
                        maxWidthDp = (curPlace.maxWidthPx / d).dp,
                        tiltAngleRad = if (uiSettings.gyroTiltReflection) tilt else null,
                        progressMsFlow = playbackProgressMs,
                        onTapExpand = {
                            performHaptic()
                            // Ensure main card attaches before expanding if duplicate pill was hidden!
                            ensureOverlayAttached()
                            setWindowExpandedSurface(true, media)
                            serviceScope.launch {
                                delay(16L)
                                _isPillVisible.value = true
                                _islandState.value = _islandState.value.copy(isExpanded = true)
                                scheduleAutoCollapse()
                                restartLyricsTicker()
                            }
                        },
                        onSwipeHide = {
                            performHaptic()
                            lyricsDismissedForTrackKey = media.track.trackKey
                            detachLyricsOverlay()
                            Toast.makeText(this@IslandOverlayService, "Lyrics hidden until next track", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        val added = runCatching { wm.addView(view, lp) }
        if (added.isSuccess) {
            lyricOverlayView = view
            lyricLayoutParams = lp
            lyricWindowManager = wm
            lyricWindowType = winType
            DiagnosticsLog.log("Lyrics", "Attached independent lyrics window at ${effectivePlace.displayName}")
        }
    }

    private fun detachLyricsOverlay() {
        _detachedLyricsActive.value = false
        val v = lyricOverlayView ?: return
        runCatching { lyricWindowManager?.removeViewImmediate(v) }
        lyricOverlayView = null
        lyricLayoutParams = null
        lyricWindowManager = null
        lyricWindowType = 0
    }

    private fun startForegroundCompat() {
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(NOTIF_ID, notif)
    }

    companion object {
        private const val CHANNEL_ID = "shibma_island_overlay"
        private const val NOTIF_ID = 4001
        const val ACTION_STOP = "com.shibma.island.ACTION_STOP"
        const val ACTION_PREVIEW = "com.shibma.island.ACTION_PREVIEW"
        const val ACTION_CUTOUT_UPDATED = "com.shibma.island.ACTION_CUTOUT_UPDATED"
        const val ACTION_WINDOW_HOST_CHANGED = "com.shibma.island.ACTION_WINDOW_HOST_CHANGED"
        const val ACTION_REFRESH_MEDIA = "com.shibma.island.ACTION_REFRESH_MEDIA"
        const val EXTRA_PREVIEW_TYPE = "preview_type"

        @Volatile var externalCutoutHint: CutoutRect? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _islandState = MutableStateFlow(IslandState())
        val islandState: StateFlow<IslandState> = _islandState.asStateFlow()

        private val _playbackProgressMs = MutableStateFlow(0L)
        val playbackProgressMs: StateFlow<Long> = _playbackProgressMs.asStateFlow()

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, IslandOverlayService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, IslandOverlayService::class.java).setAction(ACTION_STOP))
        }

        fun preview(context: Context, type: String) {
            ContextCompat.startForegroundService(context, Intent(context, IslandOverlayService::class.java).setAction(ACTION_PREVIEW).putExtra(EXTRA_PREVIEW_TYPE, type))
        }

        fun syncCutout(context: Context, cutout: CutoutRect?) {
            if (cutout == externalCutoutHint) return
            externalCutoutHint = cutout
            if (_isRunning.value) {
                context.startService(Intent(context, IslandOverlayService::class.java).setAction(ACTION_CUTOUT_UPDATED))
            }
        }
    }
}
