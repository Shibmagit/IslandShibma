package com.shibma.island.media

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.TrackInfo
import com.shibma.island.lyrics.TrackMatcher
import com.shibma.island.notifications.IslandNotificationListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Tracks any active Android MediaSession using:
 * 1) Direct EXTRA_MEDIA_SESSION token pickup from MediaStyle notifications (fastest & works on strict OEMs)
 * 2) Sticky MediaSessionManager.getActiveSessions fallback
 *
 * Battery optimizations:
 * - Zero polling loop: uses event-driven MediaController.Callback.
 * - Dominant tint color computed from a 16x16 downsampled bitmap and cached per trackKey.
 * - Exact playback position interpolated lazily from SystemClock.elapsedRealtime().
 */
class MediaTracker(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionManager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val colorCache = ConcurrentHashMap<String, Int>()

    private var activeController: MediaController? = null
    private var lastReportedKey: String? = null
    private var sessionListenerRegistered = false

    private val _currentTrack = MutableStateFlow<TrackInfo?>(null)
    val currentTrack: StateFlow<TrackInfo?> = _currentTrack.asStateFlow()

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishFromController(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishFromController(activeController)
        }

        override fun onSessionDestroyed() {
            DiagnosticsLog.log("Media", "Active MediaSession destroyed")
            detachController()
            refreshActiveSessions()
        }
    }

    private val sessionsChangedListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        selectBestController(controllers.orEmpty())
    }

    fun start() {
        if (sessionListenerRegistered) return
        val component = ComponentName(context, IslandNotificationListener::class.java)
        try {
            sessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, component, mainHandler)
            sessionListenerRegistered = true
            refreshActiveSessions()
            DiagnosticsLog.log("Media", "MediaTracker started")
        } catch (se: SecurityException) {
            DiagnosticsLog.log("Media", "Notification Access not yet granted for ActiveSessions")
        } catch (e: Exception) {
            DiagnosticsLog.log("Media", "MediaTracker start error: ${e.message}")
        }
    }

    fun stop() {
        if (sessionListenerRegistered) {
            runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
            sessionListenerRegistered = false
        }
        detachController()
        _currentTrack.value = null
        lastReportedKey = null
    }

    fun refreshActiveSessions() {
        val component = ComponentName(context, IslandNotificationListener::class.java)
        val controllers = runCatching {
            sessionManager?.getActiveSessions(component).orEmpty()
        }.getOrDefault(emptyList())
        if (controllers.isNotEmpty()) {
            selectBestController(controllers)
        }
    }

    /**
     * Direct token pickup from EXTRA_MEDIA_SESSION inside MediaStyle notifications.
     */
    fun onNotificationSessionToken(token: MediaSession.Token) {
        mainHandler.post {
            val controller = runCatching { MediaController(context, token) }.getOrNull() ?: return@post
            val state = controller.playbackState?.state
            val currentState = activeController?.playbackState?.state
            val shouldSwitch = activeController == null ||
                activeController?.sessionToken == token ||
                state == PlaybackState.STATE_PLAYING ||
                (currentState != PlaybackState.STATE_PLAYING && state == PlaybackState.STATE_PAUSED)
            if (shouldSwitch) {
                attachController(controller)
            }
        }
    }

    private fun selectBestController(controllers: List<MediaController>) {
        if (controllers.isEmpty()) {
            detachController()
            _currentTrack.value = null
            return
        }
        val best = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_BUFFERING }
            ?: controllers.firstOrNull { it.metadata != null && it.playbackState?.state == PlaybackState.STATE_PAUSED }
            ?: controllers.firstOrNull { it.metadata != null }

        if (best != null) {
            attachController(best)
        } else {
            detachController()
            _currentTrack.value = null
        }
    }

    private fun attachController(controller: MediaController) {
        if (activeController?.sessionToken == controller.sessionToken) {
            publishFromController(controller)
            return
        }
        detachController()
        activeController = controller
        runCatching { controller.registerCallback(controllerCallback, mainHandler) }
        DiagnosticsLog.log("Media", "Attached session: ${controller.packageName}")
        publishFromController(controller)
    }

    private fun detachController() {
        activeController?.let {
            runCatching { it.unregisterCallback(controllerCallback) }
        }
        activeController = null
    }

    private fun publishFromController(controller: MediaController?) {
        if (controller == null) {
            _currentTrack.value = null
            return
        }
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        if (title.isBlank()) {
            _currentTrack.value = null
            return
        }

        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
            ?: ""
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val trackKey = TrackMatcher.buildTrackKey(title, artist)

        val pb = controller.playbackState
        val stateCode = pb?.state ?: PlaybackState.STATE_NONE
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING || stateCode == PlaybackState.STATE_BUFFERING
        val speed = pb?.playbackSpeed?.takeIf { it > 0f } ?: 1f
        val posMs = pb?.position?.coerceAtLeast(0L) ?: 0L
        val updateTime = pb?.lastPositionUpdateTime?.takeIf { it > 0L } ?: SystemClock.elapsedRealtime()

        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)

        val scaledArt = art?.let { downscaleForPill(it) }
        val dominant = colorCache[trackKey] ?: run {
            val computed = if (art != null) extractDominantColor(art) else 0xFF2DD4BF.toInt()
            if (colorCache.size > 60) colorCache.clear()
            colorCache[trackKey] = computed
            computed
        }

        val info = TrackInfo(
            trackKey = trackKey,
            title = title,
            artist = artist,
            album = album,
            packageName = controller.packageName,
            durationMs = durationMs,
            positionMs = posMs,
            positionUpdateTimeMs = updateTime,
            playbackSpeed = speed,
            isPlaying = isPlaying,
            dominantColorArgb = dominant,
            albumArt = scaledArt
        )

        if (trackKey != lastReportedKey) {
            lastReportedKey = trackKey
            DiagnosticsLog.log("Media", "Track changed: '$title' — '$artist' (${controller.packageName})")
        }
        _currentTrack.value = info
    }

    fun playPause() {
        val c = activeController ?: return
        val state = c.playbackState?.state
        runCatching {
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
                c.transportControls.pause()
            } else {
                c.transportControls.play()
            }
        }
    }

    fun skipNext() {
        runCatching { activeController?.transportControls?.skipToNext() }
    }

    fun skipPrevious() {
        runCatching { activeController?.transportControls?.skipToPrevious() }
    }

    fun seekTo(positionMs: Long) {
        runCatching { activeController?.transportControls?.seekTo(positionMs.coerceAtLeast(0L)) }
    }

    private fun downscaleForPill(src: Bitmap): Bitmap? = runCatching {
        val target = 160
        if (src.width <= target && src.height <= target) src
        else Bitmap.createScaledBitmap(src, target, target, true)
    }.getOrNull()

    private fun extractDominantColor(bitmap: Bitmap): Int = runCatching {
        val tiny = Bitmap.createScaledBitmap(bitmap, 16, 16, false)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        val hsv = FloatArray(3)
        for (x in 0 until tiny.width) {
            for (y in 0 until tiny.height) {
                val p = tiny.getPixel(x, y)
                if (Color.alpha(p) < 128) continue
                Color.colorToHSV(p, hsv)
                if (hsv[1] < 0.12f && (hsv[2] < 0.18f || hsv[2] > 0.92f)) continue
                rSum += Color.red(p)
                gSum += Color.green(p)
                bSum += Color.blue(p)
                count++
            }
        }
        if (tiny !== bitmap) tiny.recycle()
        if (count == 0L) return@runCatching 0xFF2DD4BF.toInt()
        val avg = Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
        Color.colorToHSV(avg, hsv)
        hsv[1] = hsv[1].coerceIn(0.35f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.92f)
        Color.HSVToColor(hsv)
    }.getOrDefault(0xFF2DD4BF.toInt())
}
