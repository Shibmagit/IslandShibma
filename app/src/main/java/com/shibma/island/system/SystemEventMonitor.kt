package com.shibma.island.system

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.IslandActivity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

/**
 * 100% event-driven BroadcastReceiver monitor (zero polling!).
 * Tracks:
 * - Screen on/off (triggers immediate overlay sleep & detachment)
 * - Orientation changes (landscape auto-hide & 90°/270° rotation docking)
 * - Charging plug-in with approximate wattage & speed tier + 20%/10% low battery warnings
 * - Bluetooth audio device connect with name & battery % (when reported)
 */
class SystemEventMonitor(private val context: Context) {

    private var registered = false
    private var warnedLow20 = false
    private var warnedLow10 = false
    private var lastChargingState: Boolean? = null

    private val _isScreenInteractive = MutableStateFlow(true)
    val isScreenInteractive: StateFlow<Boolean> = _isScreenInteractive.asStateFlow()

    private val _isLandscape = MutableStateFlow(
        context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    )
    val isLandscape: StateFlow<Boolean> = _isLandscape.asStateFlow()

    private val _systemEvents = MutableSharedFlow<IslandActivity>(extraBufferCapacity = 16)
    val systemEvents: SharedFlow<IslandActivity> = _systemEvents.asSharedFlow()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    _isScreenInteractive.value = false
                    DiagnosticsLog.log("System", "Screen OFF — entering deep sleep")
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    _isScreenInteractive.value = true
                    DiagnosticsLog.log("System", "Screen ON — waking listener")
                }
                Intent.ACTION_CONFIGURATION_CHANGED -> {
                    val land = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                    if (land != _isLandscape.value) {
                        _isLandscape.value = land
                        DiagnosticsLog.log("System", "Orientation changed: landscape=$land")
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> emitChargingBanner(ctx, forceCharging = true)
                Intent.ACTION_POWER_DISCONNECTED -> {
                    lastChargingState = false
                    DiagnosticsLog.log("Battery", "Charger disconnected")
                }
                Intent.ACTION_BATTERY_CHANGED -> handleBatteryChanged(ctx, intent)
                BluetoothDevice.ACTION_ACL_CONNECTED -> handleBluetoothConnected(ctx, intent)
                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> handleBluetoothBattery(ctx, intent)
            }
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        registered = true
        DiagnosticsLog.log("System", "SystemEventMonitor registered")
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    private fun handleBatteryChanged(ctx: Context, intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) (level * 100) / scale else return
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        if (isCharging) {
            warnedLow20 = false
            warnedLow10 = false
        } else {
            if (pct <= 10 && !warnedLow10) {
                warnedLow10 = true
                _systemEvents.tryEmit(
                    IslandActivity.ChargingBanner(
                        id = "low_battery_10",
                        batteryPercent = pct,
                        isCharging = false,
                        wattageText = "$pct%",
                        speedLabel = "Critical battery — plug in soon",
                        isLowBatteryWarning = true
                    )
                )
            } else if (pct <= 20 && pct > 10 && !warnedLow20) {
                warnedLow20 = true
                _systemEvents.tryEmit(
                    IslandActivity.ChargingBanner(
                        id = "low_battery_20",
                        batteryPercent = pct,
                        isCharging = false,
                        wattageText = "$pct%",
                        speedLabel = "Low battery",
                        isLowBatteryWarning = true
                    )
                )
            }
        }

        if (lastChargingState != null && lastChargingState != isCharging && isCharging) {
            emitChargingBanner(ctx, forceCharging = true)
        }
        lastChargingState = isCharging
    }

    private fun emitChargingBanner(ctx: Context, forceCharging: Boolean) {
        val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
        val currentUa = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        val sticky = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val voltageMv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        val watts = if (voltageMv > 0 && currentUa != 0) {
            val amps = abs(currentUa) / if (abs(currentUa) > 10_000) 1_000_000f else 1_000f
            (voltageMv / 1000f) * amps
        } else 0f

        val wattageText = if (watts in 1f..200f) "${"%.1f".format(watts)}W" else "Charging"
        val speedLabel = when {
            watts >= 35f -> "Flash / Super fast charging"
            watts >= 18f -> "Fast charging"
            watts >= 5f -> "Standard charging"
            else -> "Connected to power"
        }

        _systemEvents.tryEmit(
            IslandActivity.ChargingBanner(
                batteryPercent = pct,
                isCharging = forceCharging,
                wattageText = wattageText,
                speedLabel = speedLabel,
                isLowBatteryWarning = false
            )
        )
        DiagnosticsLog.log("Battery", "Charging banner: $pct% ($wattageText)")
    }

    @SuppressLint("MissingPermission")
    private fun handleBluetoothConnected(ctx: Context, intent: Intent) {
        if (!hasBluetoothConnectPermission(ctx)) return
        val device = extractBtDevice(intent) ?: return
        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
        val battery = extractBatteryLevel(intent)
        _systemEvents.tryEmit(
            IslandActivity.BluetoothBanner(
                id = "bt_${device.address}",
                deviceName = name,
                batteryPercent = battery,
                isConnected = true
            )
        )
        DiagnosticsLog.log("Bluetooth", "Connected: $name (battery=${battery ?: "n/a"})")
    }

    @SuppressLint("MissingPermission")
    private fun handleBluetoothBattery(ctx: Context, intent: Intent) {
        if (!hasBluetoothConnectPermission(ctx)) return
        val device = extractBtDevice(intent) ?: return
        val name = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return
        val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
        if (level in 0..100) {
            _systemEvents.tryEmit(
                IslandActivity.BluetoothBanner(
                    id = "bt_${device.address}",
                    deviceName = name,
                    batteryPercent = level,
                    isConnected = true
                )
            )
        }
    }

    private fun extractBtDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun extractBatteryLevel(intent: Intent): Int? {
        val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
        return level.takeIf { it in 0..100 }
    }

    private fun hasBluetoothConnectPermission(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }
}
