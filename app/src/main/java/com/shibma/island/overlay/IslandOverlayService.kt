package com.shibma.island.overlay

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
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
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
import com.shibma.island.system.CutoutMath
import com.shibma.island.system.CutoutRect
import com.shibma.island.system.SystemEventMonitor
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
 * Core foreground overlay service for Shibma Island (v0.3.0).
 *
 * Critical fixes verified on iQOO Z10x 5G (OriginOS 6 / Android 16):
 * 1) REMOVED FLAG_BLUR_BEHIND completely — fixes whole-screen blur soup!
 * 2) ZERO teleporting / vibrating: removed local-coordinate Compose drag feedback loop and
 *    recursive WindowInsets->post->applyOverlayState loop; all positioning is deterministic
 *    using screen-space math + a strict drag guard.
 * 3) Silky expand/collapse: WindowManager expands cleanly first, animates inside Compose at
 *    TopCenter, and only shrinks back AFTER collapse animation completes (no sliver/jank!).
 * 4) Preview timer resets `_playbackProgressMs` cleanly and loops smoothly with zero stale times.
 */
class IslandOverlayService : Service(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var windowManager: WindowManager
    private lateinit var mediaTracker: MediaTracker
    private lateinit var systemMonitor: SystemEventMonitor
    private lateinit var foregroundMonitor: ForegroundAppMonitor
    private lateinit var lyricsFetcher: LyricsFetcher

    private val priorityQueue = IslandPriorityQueue()
    private val _settingsFlow = MutableStateFlow(IslandSettings())
    private var currentSettings = IslandSettings()
    private var inputFocusRequested = false
    private var isCollapsingAnimation = false
    private var collapseShrinkJob: Job? = null
    private var previewTickJob: Job? = null

    private var overlayView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var detectedCutout: CutoutRect? = null
    private var lastInsetSignature: String = ""

    private var lyricsFetchJob: Job? = null
    private var lyricsTickJob: Job? = null
    private var expirationJob: Job? = null
    private var otpClearJob: Job? = null

    private var activeLyrics: LyricsData? = null
    private var activeLyricsTrackKey: String? = null
    private var currentLyricsStatus: String = ""

    // Raw-screen-space drag state (zero feedback loop!)
    private var dragStartRawX = 0f
    private var dragStartRawY = 0f
    private var dragStartOffsetXDp = 0f
    private var dragStartOffsetYDp = 0f
    private var isUserDragging = false

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val app = IslandApplication.instance
        mediaTracker = MediaTracker(this)
        systemMonitor = SystemEventMonitor(this)
        foregroundMonitor = ForegroundAppMonitor(this)
        lyricsFetcher = LyricsFetcher(app.lyricsCache)

        detectedCutout = externalCutoutHint
        createNotificationChannel()
        startForegroundCompat()

        _isRunning.value = true
        DiagnosticsLog.log("Service", "IslandOverlayService v0.3.0 started")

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
            ACTION_PREVIEW -> {
                val type = intent.getStringExtra(EXTRA_PREVIEW_TYPE) ?: "lyrics"
                triggerPreview(type)
            }
            ACTION_CUTOUT_UPDATED -> {
                val nextCutout = externalCutoutHint
                if (nextCutout != detectedCutout) {
                    detectedCutout = nextCutout
                    DiagnosticsLog.log("Cutout", "Synced cutout from Activity: $detectedCutout")
                    applyOverlayState(priorityQueue.snapshot())
                }
            }
            ACTION_REFRESH_MEDIA -> mediaTracker.refreshActiveSessions()
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        detachOverlay()
        collapseShrinkJob?.cancel()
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
                if (isUserDragging) return@collect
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
                applyOverlayState(priorityQueue.snapshot())
            }
        }
    }

    private fun observeSystemEvents() {
        serviceScope.launch {
            systemMonitor.isScreenInteractive.collect { interactive ->
                if (!interactive) {
                    detachOverlay()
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
                            DiagnosticsLog.log("OTP", "Detected OTP from ${ev.otp.sourceApp}")
                        }
                    }
                    is ListenerEvent.ActivityPosted -> {
                        val a = ev.activity
                        val allowed = when (a) {
                            is IslandActivity.IncomingCall,
                            is IslandActivity.OngoingCall -> currentSettings.enabledActivities.calls
                            is IslandActivity.TimerProgress -> currentSettings.enabledActivities.timersAndProgress
                            is IslandActivity.NotificationAlert -> {
                                currentSettings.enabledActivities.notifications &&
                                    a.packageName !in currentSettings.blockedNotificationPackages
                            }
                            else -> true
                        }
                        if (allowed) pushActivity(a)
                    }
                    is ListenerEvent.ActivityRemoved -> {
                        applyOverlayState(priorityQueue.dismiss(ev.id))
                    }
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
                foregroundMonitor.startIfNeeded(
                    scope = serviceScope,
                    enabled = currentSettings.autoHideInPlayer && track.isPlaying && systemMonitor.isScreenInteractive.value
                )

                val offset = IslandApplication.instance.offsetStore.getOffsetMs(track.trackKey)
                val pos = track.currentPositionMs(SystemClock.elapsedRealtime())
                _playbackProgressMs.value = if (track.durationMs > 0L) pos.coerceIn(0L, track.durationMs) else pos
                val sameLyrics = activeLyricsTrackKey == track.trackKey && activeLyrics != null
                val lyrics = if (sameLyrics) activeLyrics else null
                val lineIdx = lyrics?.activeLineIndex(pos, offset) ?: -1

                pushActivity(
                    IslandActivity.MediaAndLyrics(
                        track = track,
                        lyrics = lyrics,
                        activeLineIndex = lineIdx,
                        lyricOffsetMs = offset,
                        lyricsStatus = if (sameLyrics) "" else currentLyricsStatus
                    )
                )

                if (!sameLyrics) triggerLyricsFetch(track)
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

    private fun triggerLyricsFetch(track: TrackInfo) {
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

                val idx = lyrics.activeLineIndex(clampedPos, offset)
                val currentMedia = _islandState.value.active as? IslandActivity.MediaAndLyrics
                if (currentMedia != null && currentMedia.id == "active_media" && currentMedia.activeLineIndex != idx) {
                    applyOverlayState(
                        priorityQueue.upsert(
                            currentMedia.copy(track = curTrack, lyrics = lyrics, activeLineIndex = idx, lyricOffsetMs = offset)
                        )
                    )
                }

                val nextDelay = lyrics.nextLineDelayMs(clampedPos, curTrack.playbackSpeed, offset)
                delay(
                    BatteryGuard.lyricsSleepDelayMs(
                        isExpanded = _islandState.value.isExpanded,
                        isPlaying = curTrack.isPlaying,
                        powerSaveMode = BatteryGuard.isPowerSaveMode(this@IslandOverlayService),
                        nextLineDelayMs = nextDelay
                    )
                )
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
        ) {
            return true to "Landscape fullscreen"
        }
        val activeMedia = state.active as? IslandActivity.MediaAndLyrics
        if (activeMedia != null && activeMedia.id == "active_media" && currentSettings.autoHideInPlayer) {
            val topPkg = foregroundMonitor.foregroundPackage.value
            if (topPkg != null && topPkg == activeMedia.track.packageName) {
                return true to "Inside music player"
            }
        }
        return false to ""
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

        if (suppressed || !Settings.canDrawOverlays(this)) {
            detachOverlay()
            return
        }
        attachOrUpdateOverlay(finalState)
    }

    private fun currentScreenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val m = resources.displayMetrics
            m.widthPixels to m.heightPixels
        }
    }

    private fun attachOrUpdateOverlay(state: IslandState) {
        val (screenW, screenH) = currentScreenSize()
        val density = resources.displayMetrics.density
        val activeCutout = detectedCutout ?: externalCutoutHint

        val keepWideWindow = state.isExpanded || isCollapsingAnimation

        val placement = CutoutMath.computePlacement(
            mode = currentSettings.islandMode,
            config = currentSettings.cutoutConfig,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            detectedCutout = activeCutout,
            isLandscape = systemMonitor.isLandscape.value,
            isExpanded = keepWideWindow
        )

        if (placement.isHiddenByOrientation) {
            detachOverlay()
            return
        }

        val flags = buildWindowFlags(keepWideWindow)
        val horizGravity = when {
            placement.useCenterGravity -> Gravity.CENTER_HORIZONTAL
            placement.useRightGravity -> Gravity.END
            else -> Gravity.START
        }
        val targetGravity = Gravity.TOP or horizGravity
        // Expanded window stays fixed at crisp width so the card smoothly springs at TopCenter with zero snap!
        val targetWidth = if (keepWideWindow) placement.widthPx else WindowManager.LayoutParams.WRAP_CONTENT

        if (overlayView == null) {
            val params = WindowManager.LayoutParams(
                targetWidth,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = targetGravity
                x = placement.xPx
                y = placement.yPx
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }

            val composeView = ComposeView(this).apply {
                setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
                setViewTreeLifecycleOwner(this@IslandOverlayService)
                setViewTreeSavedStateRegistryOwner(this@IslandOverlayService)
                setViewTreeViewModelStoreOwner(this@IslandOverlayService)
                setOnApplyWindowInsetsListener { _, insets ->
                    // Read cutout ONCE per unique signature — ZERO recursive oscillation loops!
                    val found = extractTopCutout(insets, screenW)
                    val sig = "${screenW}x${screenH}:$found"
                    if (found != null && sig != lastInsetSignature) {
                        lastInsetSignature = sig
                        detectedCutout = found
                        externalCutoutHint = found
                        DiagnosticsLog.log("Cutout", "Locked top cutout once: $found")
                    }
                    insets
                }
                setContent {
                    val uiState by islandState.collectAsState()
                    val uiSettings by _settingsFlow.collectAsState()
                    IslandPillOverlay(
                        state = uiState,
                        settings = uiSettings,
                        powerSaveMode = BatteryGuard.isPowerSaveMode(this@IslandOverlayService),
                        progressMsFlow = playbackProgressMs,
                        callbacks = callbacks
                    )
                }
            }

            runCatching {
                windowManager.addView(composeView, params)
                overlayView = composeView
                layoutParams = params
                DiagnosticsLog.log(
                    "Overlay",
                    "Attached (${currentSettings.islandMode.name}, center=${placement.useCenterGravity}, y=${placement.yPx}px)"
                )
            }.onFailure {
                DiagnosticsLog.log("Overlay", "Failed to add view: ${it.message}")
            }
        } else {
            val params = layoutParams ?: return
            val needsUpdate = params.width != targetWidth ||
                params.gravity != targetGravity ||
                params.x != placement.xPx ||
                params.y != placement.yPx ||
                params.flags != flags

            if (needsUpdate) {
                params.width = targetWidth
                params.gravity = targetGravity
                params.x = placement.xPx
                params.y = placement.yPx
                params.flags = flags
                runCatching { windowManager.updateViewLayout(overlayView, params) }
            }
        }
    }

    private fun detachOverlay() {
        val view = overlayView ?: return
        runCatching { windowManager.removeViewImmediate(view) }
        overlayView = null
        layoutParams = null
        inputFocusRequested = false
        isCollapsingAnimation = false
        collapseShrinkJob?.cancel()
        DiagnosticsLog.log("Overlay", "Detached overlay (zero idle overhead)")
    }

    /**
     * Clean overlay flags:
     * - NO FLAG_BLUR_BEHIND (that blurred the ENTIRE phone screen on Android 12–16!).
     * - NO FLAG_LAYOUT_NO_LIMITS (prevents weird OEM coordinate drift/overshoot).
     */
    private fun buildWindowFlags(isWide: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (!inputFocusRequested) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        if (currentSettings.ghostTouchClickThrough && !isWide) {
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
            if (expanding) {
                collapseShrinkJob?.cancel()
                isCollapsingAnimation = false
                val next = cur.copy(isExpanded = true)
                // Expand window container first so the card springs smoothly at TopCenter!
                attachOrUpdateOverlay(next)
                _islandState.value = next
                restartLyricsTicker()
            } else {
                inputFocusRequested = false
                isCollapsingAnimation = true
                _islandState.value = cur.copy(isExpanded = false)
                // Keep wide window briefly while the shrink animation finishes, THEN shrink window cleanly!
                collapseShrinkJob?.cancel()
                collapseShrinkJob = serviceScope.launch {
                    delay(210L)
                    isCollapsingAnimation = false
                    attachOrUpdateOverlay(_islandState.value)
                }
            }
        },
        onFocusNeeded = { needed ->
            if (inputFocusRequested != needed) {
                inputFocusRequested = needed
                attachOrUpdateOverlay(_islandState.value)
            }
        },
        onDismiss = { id ->
            performHaptic()
            inputFocusRequested = false
            isCollapsingAnimation = false
            collapseShrinkJob?.cancel()
            applyOverlayState(priorityQueue.dismiss(id))
        },
        // Raw-screen-space drag: NEVER feeds back window movement into Compose local coordinates!
        onRawDragStart = { rawX, rawY ->
            isUserDragging = true
            dragStartRawX = rawX
            dragStartRawY = rawY
            val cfg = currentSettings.cutoutConfig
            if (currentSettings.islandMode == IslandMode.COMPANION) {
                dragStartOffsetXDp = cfg.companionXDp
                dragStartOffsetYDp = cfg.companionYDp
            } else {
                dragStartOffsetXDp = cfg.offsetXDp
                dragStartOffsetYDp = cfg.offsetYDp
            }
        },
        onRawDragMove = { rawX, rawY ->
            if (!isUserDragging) return@IslandCallbacks
            val density = resources.displayMetrics.density.coerceAtLeast(0.5f)
            val totalDxDp = (rawX - dragStartRawX) / density
            val totalDyDp = (rawY - dragStartRawY) / density
            val cfg = currentSettings.cutoutConfig
            val updated = if (currentSettings.islandMode == IslandMode.COMPANION) {
                cfg.copy(
                    companionXDp = (dragStartOffsetXDp + totalDxDp).coerceIn(-160f, 160f),
                    companionYDp = (dragStartOffsetYDp + totalDyDp).coerceIn(0f, 650f)
                )
            } else {
                cfg.copy(
                    offsetXDp = (dragStartOffsetXDp + totalDxDp).coerceIn(-160f, 160f),
                    offsetYDp = (dragStartOffsetYDp + totalDyDp).coerceIn(0f, 160f)
                )
            }
            currentSettings = currentSettings.copy(cutoutConfig = updated)
            _settingsFlow.value = currentSettings
            attachOrUpdateOverlay(_islandState.value)
        },
        onRawDragEnd = {
            if (isUserDragging) {
                isUserDragging = false
                val snapshotCfg = currentSettings.cutoutConfig
                serviceScope.launch { IslandApplication.instance.preferences.updateCutoutConfig(snapshotCfg) }
            }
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
        onAdjustLyricOffset = { trackKey, deltaMs ->
            performHaptic()
            serviceScope.launch {
                val store = IslandApplication.instance.offsetStore
                val nextOffset = store.getOffsetMs(trackKey) + deltaMs
                store.setOffsetMs(trackKey, nextOffset)
                val cur = _islandState.value.active as? IslandActivity.MediaAndLyrics ?: return@launch
                val pos = _playbackProgressMs.value
                val idx = cur.lyrics?.activeLineIndex(pos, nextOffset) ?: -1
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
        onOpenNotification = { notif -> performHaptic(); runCatching { notif.contentIntent?.send() }; applyOverlayState(priorityQueue.dismiss(notif.id)) }
    )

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
            "otp" -> pushActivity(
                IslandActivity.OtpAlert(
                    id = "preview_otp",
                    code = "482913",
                    sourceApp = "Shibma Demo",
                    messagePreview = "Your verification code is 482913. Valid for 5 minutes.",
                    autoClearSeconds = currentSettings.otpAutoClearSeconds
                )
            )
            "notification" -> pushActivity(
                IslandActivity.NotificationAlert(
                    id = "preview_notif",
                    packageName = packageName,
                    appName = "Messages",
                    title = "Alex",
                    text = "Zero screen blur & silky smooth expand ✨",
                    isUrgent = true,
                    expiresAtMs = System.currentTimeMillis() + 10_000L
                )
            )
            "call" -> pushActivity(
                IslandActivity.IncomingCall(
                    id = "preview_call",
                    callerName = "Maya Sharma",
                    callerDetail = "Preview Incoming Call",
                    expiresAtMs = System.currentTimeMillis() + 10_000L
                )
            )
            "charging" -> pushActivity(
                IslandActivity.ChargingBanner(
                    id = "preview_charge",
                    batteryPercent = 72,
                    isCharging = true,
                    wattageText = "44.0W",
                    speedLabel = "Flash / Super fast charging",
                    expiresAtMs = System.currentTimeMillis() + 6_500L
                )
            )
            "bluetooth" -> pushActivity(
                IslandActivity.BluetoothBanner(
                    id = "preview_bt",
                    deviceName = "Buds Pro",
                    batteryPercent = 85,
                    expiresAtMs = System.currentTimeMillis() + 6_500L
                )
            )
            "timer" -> pushActivity(
                IslandActivity.TimerProgress(
                    id = "preview_timer",
                    title = "Focus Timer",
                    subtitle = "Clock",
                    progress = 0.62f,
                    remainingText = "04:18",
                    expiresAtMs = System.currentTimeMillis() + 8_000L
                )
            )
            else -> {
                val sampleLrc = LrcParser.parse(
                    "[00:00.00]Crystal clear glass — zero screen blur\n[00:03.50]Smooth spring morphing from TopCenter\n[00:07.00]Locked cleanly with zero drift or jitter\n[00:11.00]Shibma Island v0.3.0 preview ✨",
                    trackKey = "preview|demo",
                    title = "Aurora Glass Demo",
                    artist = "Shibma Island",
                    source = "Preview"
                )
                val duration = 15_000L
                val startPos = 3_500L
                // Reset progress cleanly so stale real-song timestamps NEVER leak into preview!
                _playbackProgressMs.value = startPos
                val startElapsed = SystemClock.elapsedRealtime()
                val baseTrack = TrackInfo(
                    trackKey = "preview|demo",
                    title = "Aurora Glass Demo",
                    artist = "Shibma Island",
                    album = "Preview",
                    packageName = packageName,
                    durationMs = duration,
                    positionMs = startPos,
                    positionUpdateTimeMs = startElapsed,
                    playbackSpeed = 1f,
                    isPlaying = true,
                    dominantColorArgb = 0xFF2DD4BF.toInt()
                )
                pushActivity(
                    IslandActivity.MediaAndLyrics(
                        id = "preview_media",
                        track = baseTrack,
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
                        if (idx != cur.activeLineIndex) {
                            applyOverlayState(priorityQueue.upsert(cur.copy(activeLineIndex = idx)))
                        }
                    }
                }
            }
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.service_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.service_channel_description)
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, IslandOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val standbyIntent = PendingIntent.getActivity(
            this, 2, Intent(this, StandbyLyricsActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = when (currentSettings.islandMode) {
            IslandMode.COMPANION -> getString(R.string.service_notification_text_companion)
            IslandMode.FULL_ISLAND -> getString(R.string.service_notification_text_full)
        }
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
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification())
    }

    private fun startForegroundCompat() {
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    companion object {
        private const val CHANNEL_ID = "shibma_island_overlay"
        private const val NOTIF_ID = 4001
        const val ACTION_STOP = "com.shibma.island.ACTION_STOP"
        const val ACTION_PREVIEW = "com.shibma.island.ACTION_PREVIEW"
        const val ACTION_CUTOUT_UPDATED = "com.shibma.island.ACTION_CUTOUT_UPDATED"
        const val ACTION_REFRESH_MEDIA = "com.shibma.island.ACTION_REFRESH_MEDIA"
        const val EXTRA_PREVIEW_TYPE = "preview_type"

        @Volatile
        var externalCutoutHint: CutoutRect? = null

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
            ContextCompat.startForegroundService(
                context,
                Intent(context, IslandOverlayService::class.java)
                    .setAction(ACTION_PREVIEW)
                    .putExtra(EXTRA_PREVIEW_TYPE, type)
            )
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
