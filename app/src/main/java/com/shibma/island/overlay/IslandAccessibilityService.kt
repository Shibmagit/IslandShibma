package com.shibma.island.overlay

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import com.shibma.island.core.DiagnosticsLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional AccessibilityService used ONLY to elevate the overlay window type to
 * `TYPE_ACCESSIBILITY_OVERLAY` (above the system status bar on OriginOS 6 / Android 16 / One UI),
 * so status bar icons never bleed over the island and taps inside the cutout zone work natively.
 *
 * Privacy guarantee (matching bughunter11/Islandify):
 * - `canRetrieveWindowContent="false"` in XML config
 * - `accessibilityEventTypes=""`
 * - `onAccessibilityEvent` is completely empty
 * Reads ZERO screen content, ZERO text, ZERO keystrokes.
 */
class IslandAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        DiagnosticsLog.log("A11y", "Accessibility overlay host connected (above status bar)")
        // Tell the controller service to re-attach using TYPE_ACCESSIBILITY_OVERLAY
        if (IslandOverlayService.isRunning.value) {
            runCatching {
                startService(
                    Intent(this, IslandOverlayService::class.java)
                        .setAction(IslandOverlayService.ACTION_WINDOW_HOST_CHANGED)
                )
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        if (instance === this) instance = null
        _isConnected.value = false
        DiagnosticsLog.log("A11y", "Accessibility overlay host disconnected")
        if (IslandOverlayService.isRunning.value) {
            runCatching {
                startService(
                    Intent(this, IslandOverlayService::class.java)
                        .setAction(IslandOverlayService.ACTION_WINDOW_HOST_CHANGED)
                )
            }
        }
    }

    companion object {
        @Volatile
        var instance: IslandAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun isEnabledInSettings(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            return enabled.contains("${context.packageName}/${IslandAccessibilityService::class.java.name}")
        }
    }
}
