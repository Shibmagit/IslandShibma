package com.shibma.island.overlay

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.shibma.island.core.DiagnosticsLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import kotlin.math.min

data class BackdropSample(
    val bitmap: Bitmap,
    val luminance: Float, // Rec. 709 relative luminance 0f..1f
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Optional, 100% opt-in real-time screen backdrop sampler powered by Android `MediaProjection`.
 *
 * How it stays private, crisp & battery-friendly:
 * - Zero capture until user explicitly taps "Enable Live Backdrop Refraction" & approves OS dialog.
 * - Captures at 0.35x resolution strictly in volatile RAM — never saved, uploaded, or recorded.
 * - Crops ONLY the tiny rectangle directly behind the island pill (+ 12px lens margin).
 * - Computes Rec. 709 average luminance so text automatically flips dark/light for crisp readability!
 * - Calls back cleanly on revoke/stop (`MediaProjection.Callback.onStop`).
 */
object LiveBackdropEngine {

    private const val CAPTURE_SCALE = 0.35f

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureW = 0
    private var captureH = 0
    private var fullScreenW = 1080
    private var fullScreenH = 2400
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _latestSample = MutableStateFlow<BackdropSample?>(null)
    val latestSample: StateFlow<BackdropSample?> = _latestSample.asStateFlow()

    @Volatile
    private var pendingConsentData: Pair<Int, Intent>? = null

    fun storeConsentResult(resultCode: Int, data: Intent?) {
        if (resultCode == Activity.RESULT_OK && data != null) {
            pendingConsentData = resultCode to data
        }
    }

    fun hasPendingConsent(): Boolean = pendingConsentData != null

    fun startFromConsent(context: Context, screenW: Int, screenH: Int, densityDpi: Int): Boolean {
        val consent = pendingConsentData ?: return false
        return try {
            stop()
            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val mp = mpm.getMediaProjection(consent.first, consent.second) ?: return false
            mp.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    DiagnosticsLog.log("Backdrop", "MediaProjection stopped by system/user")
                    stop()
                }
            }, mainHandler)

            fullScreenW = screenW.coerceAtLeast(320)
            fullScreenH = screenH.coerceAtLeast(320)
            captureW = (fullScreenW * CAPTURE_SCALE).toInt().coerceIn(160, 540)
            captureH = (fullScreenH * CAPTURE_SCALE).toInt().coerceIn(320, 1200)

            val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
            val vd = mp.createVirtualDisplay(
                "ShibmaGlassBackdrop",
                captureW,
                captureH,
                (densityDpi * CAPTURE_SCALE).toInt().coerceAtLeast(72),
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler
            )

            projection = mp
            imageReader = reader
            virtualDisplay = vd
            _isActive.value = true
            DiagnosticsLog.log("Backdrop", "Live backdrop refraction active (${captureW}x${captureH})")
            true
        } catch (e: Exception) {
            DiagnosticsLog.log("Backdrop", "Failed to start MediaProjection: ${e.message}")
            stop()
            false
        }
    }

    /**
     * Captures the latest underlying screen strip cropped to the exact overlay bounds (screen coords).
     * Callers should briefly hide the overlay for 1 frame before calling so there is zero self-capture.
     */
    fun captureCrop(leftPx: Int, topPx: Int, widthPx: Int, heightPx: Int): Boolean {
        val reader = imageReader ?: return false
        val image = runCatching { reader.acquireLatestImage() }.getOrNull() ?: return false
        return try {
            val plane = image.planes[0]
            val buffer: ByteBuffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * captureW

            val fullBmp = Bitmap.createBitmap(
                captureW + rowPadding / pixelStride,
                captureH,
                Bitmap.Config.ARGB_8888
            )
            fullBmp.copyPixelsFromBuffer(buffer)

            val sx = ((leftPx.toFloat() / fullScreenW) * captureW).toInt().coerceIn(0, captureW - 1)
            val sy = ((topPx.toFloat() / fullScreenH) * captureH).toInt().coerceIn(0, captureH - 1)
            val sw = ((widthPx.toFloat() / fullScreenW) * captureW).toInt().coerceIn(8, captureW - sx)
            val sh = ((heightPx.toFloat() / fullScreenH) * captureH).toInt().coerceIn(8, captureH - sy)

            val cropped = Bitmap.createBitmap(fullBmp, sx, sy, sw, sh)
            if (cropped !== fullBmp) fullBmp.recycle()

            val luma = computeAverageLuminance(cropped)
            _latestSample.value = BackdropSample(cropped, luma)
            true
        } catch (_: Exception) {
            false
        } finally {
            image.close()
        }
    }

    fun stop() {
        runCatching { virtualDisplay?.release() }
        runCatching { imageReader?.close() }
        runCatching { projection?.stop() }
        virtualDisplay = null
        imageReader = null
        projection = null
        _isActive.value = false
        _latestSample.value = null
    }

    private fun computeAverageLuminance(bmp: Bitmap): Float {
        val stepX = (bmp.width / 8).coerceAtLeast(1)
        val stepY = (bmp.height / 4).coerceAtLeast(1)
        var sum = 0f
        var count = 0
        var x = 0
        while (x < bmp.width) {
            var y = 0
            while (y < bmp.height) {
                val p = bmp.getPixel(x, y)
                val r = Color.red(p) / 255f
                val g = Color.green(p) / 255f
                val b = Color.blue(p) / 255f
                sum += 0.2126f * r + 0.7152f * g + 0.0722f * b
                count++
                y += stepY
            }
            x += stepX
        }
        return if (count == 0) 0.15f else (sum / count).coerceIn(0f, 1f)
    }

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}
