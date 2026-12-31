package com.shibma.island.calls

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.shibma.island.core.DiagnosticsLog

/**
 * Telecom-safe call helper that works via Notification CallStyle actions
 * (no invasive CALL_PHONE / READ_CALL_LOG permissions required — F-Droid & Play friendly).
 */
object CallMonitor {

    fun isSpeakerOn(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        } else {
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn
        }
    }

    fun toggleSpeaker(context: Context): Boolean {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val speaker = am.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                if (am.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                    am.clearCommunicationDevice()
                    DiagnosticsLog.log("Call", "Speaker OFF")
                    false
                } else if (speaker != null) {
                    am.setCommunicationDevice(speaker)
                    DiagnosticsLog.log("Call", "Speaker ON")
                    true
                } else false
            } else {
                @Suppress("DEPRECATION")
                val next = !am.isSpeakerphoneOn
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = next
                DiagnosticsLog.log("Call", "Speaker $next")
                next
            }
        } catch (e: Exception) {
            DiagnosticsLog.log("Call", "Speaker toggle unavailable: ${e.message}")
            false
        }
    }
}
