package com.shibma.island.overlay

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.atan2

/**
 * Low-power gravity/tilt sensor driving Apple iOS 26 Liquid Glass specular highlight angle.
 * - Registers ONLY while the glass overlay is actively visible AND screen is ON.
 * - Uses SENSOR_DELAY_GAME (smooth) with exponential low-pass smoothing so highlights glide
 *   like real liquid glass without jitter.
 * - Immediately unregisters on detach / screen-off / idle for zero battery drain!
 */
class TiltLightTracker(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val sensor: Sensor? =
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private var registered = false
    private var smoothX = -0.5f
    private var smoothY = -0.5f

    private val _lightAngleRad = MutableStateFlow(0.785f)
    val lightAngleRad: StateFlow<Float> = _lightAngleRad.asStateFlow()

    fun start() {
        if (registered || sensor == null) return
        sensorManager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        registered = true
    }

    fun stop() {
        if (!registered) return
        runCatching { sensorManager?.unregisterListener(this) }
        registered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val values = event?.values ?: return
        if (values.size < 2) return
        val alpha = 0.14f
        smoothX = smoothX * (1f - alpha) + (values[0] / 9.81f).coerceIn(-1f, 1f) * alpha
        smoothY = smoothY * (1f - alpha) + (values[1] / 9.81f).coerceIn(-1f, 1f) * alpha
        val angle = atan2(-smoothY, -smoothX)
        if (!angle.isNaN() && !angle.isInfinite()) {
            _lightAngleRad.value = angle
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
