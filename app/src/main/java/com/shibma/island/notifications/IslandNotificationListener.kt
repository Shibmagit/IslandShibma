package com.shibma.island.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.session.MediaSession
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.IslandActivity
import com.shibma.island.core.NotificationActionItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface ListenerEvent {
    data class MediaTokenFound(val token: MediaSession.Token, val packageName: String) : ListenerEvent
    data class ActivityPosted(val activity: IslandActivity) : ListenerEvent
    data class ActivityRemoved(val id: String) : ListenerEvent
    data class OtpDetected(val otp: IslandActivity.OtpAlert) : ListenerEvent
}

/**
 * Self-healing NotificationListenerService powering:
 * - Direct EXTRA_MEDIA_SESSION pickup
 * - OTP / 2FA detection
 * - Inline quick-reply notification actions
 * - CallStyle incoming/ongoing call detection
 * - Clock timers & download/delivery progress bars
 */
class IslandNotificationListener : NotificationListenerService() {

    private val clockPackages = setOf(
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.vivo.deskclock",
        "com.bbk.timer",
        "com.sec.android.app.clockpackage",
        "com.oneplus.deskclock",
        "com.coloros.alarmclock",
        "com.android.BBKClock"
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        DiagnosticsLog.log("Listener", "Notification listener connected")
        runCatching {
            activeNotifications?.forEach { processNotification(it, isInitialScan = true) }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        DiagnosticsLog.log("Listener", "Notification listener disconnected; requesting rebind")
        requestRebindSafe(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        processNotification(sbn, isInitialScan = false)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        _events.tryEmit(ListenerEvent.ActivityRemoved(sbn.key))
        _events.tryEmit(ListenerEvent.ActivityRemoved("call_${sbn.key}"))
        _events.tryEmit(ListenerEvent.ActivityRemoved("timer_${sbn.key}"))
    }

    private fun processNotification(sbn: StatusBarNotification, isInitialScan: Boolean) {
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return

        // 1) Media session token pickup (highest priority for instant player attachment)
        val token: MediaSession.Token? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION)
        }
        if (token != null) {
            _events.tryEmit(ListenerEvent.MediaTokenFound(token, sbn.packageName))
            return
        }

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        // 2) CallStyle / CATEGORY_CALL handling
        if (notification.category == Notification.CATEGORY_CALL) {
            handleCallNotification(sbn, notification, title, text)
            return
        }

        // 3) Timer / Stopwatch / Progress notification handling
        val progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val progressCur = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        val progressIndet = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val isClockApp = sbn.packageName in clockPackages ||
            notification.category == Notification.CATEGORY_ALARM
        if (isClockApp && (sbn.isOngoing || notification.category == Notification.CATEGORY_ALARM)) {
            val label = appLabel(sbn.packageName)
            _events.tryEmit(
                ListenerEvent.ActivityPosted(
                    IslandActivity.TimerProgress(
                        id = "timer_${sbn.key}",
                        title = title.ifBlank { "Timer" },
                        subtitle = label,
                        progress = if (progressMax > 0) (progressCur.toFloat() / progressMax).coerceIn(0f, 1f) else -1f,
                        remainingText = text,
                        isTimer = true,
                        packageName = sbn.packageName,
                        appName = label,
                        contentIntent = notification.contentIntent
                    )
                )
            )
            return
        }

        if (progressMax > 0 || progressIndet) {
            val label = appLabel(sbn.packageName)
            val pct = if (progressIndet) -1f else (progressCur.toFloat() / progressMax).coerceIn(0f, 1f)
            _events.tryEmit(
                ListenerEvent.ActivityPosted(
                    IslandActivity.TimerProgress(
                        id = "timer_${sbn.key}",
                        title = title.ifBlank { label },
                        subtitle = if (progressIndet) "$label · In progress" else "$label · ${(pct * 100).toInt()}%",
                        progress = pct,
                        remainingText = text,
                        isTimer = false,
                        packageName = sbn.packageName,
                        appName = label,
                        contentIntent = notification.contentIntent
                    )
                )
            )
            return
        }

        // Skip old notifications during initial scan for OTP / pop-up alerts
        if (isInitialScan) return
        if (sbn.isOngoing) return
        if (title.isBlank() && text.isBlank()) return

        // 4) OTP / 2FA detection
        val otpCode = OtpDetector.extractOtp(title, text)
        if (otpCode != null) {
            val otp = IslandActivity.OtpAlert(
                id = "otp_${sbn.key}",
                code = otpCode,
                sourceApp = appLabel(sbn.packageName),
                messagePreview = text.ifBlank { title },
                packageName = sbn.packageName,
                contentIntent = notification.contentIntent
            )
            _events.tryEmit(ListenerEvent.OtpDetected(otp))
            return
        }

        // 5) Regular / Messaging notification with inline quick-reply actions
        val actions = notification.actions.orEmpty().take(3).mapIndexed { index, action ->
            val remote = action.remoteInputs?.firstOrNull()
            NotificationActionItem(
                id = "${sbn.key}_act_$index",
                title = action.title?.toString()?.ifBlank { "Action" } ?: "Action",
                hasRemoteInput = remote != null,
                remoteInputKey = remote?.resultKey,
                pendingIntent = action.actionIntent,
                remoteInput = remote
            )
        }

        val isUrgent = notification.category == Notification.CATEGORY_MESSAGE ||
            notification.category == Notification.CATEGORY_EVENT ||
            notification.category == Notification.CATEGORY_ALARM

        _events.tryEmit(
            ListenerEvent.ActivityPosted(
                IslandActivity.NotificationAlert(
                    id = sbn.key,
                    packageName = sbn.packageName,
                    appName = appLabel(sbn.packageName),
                    title = title.ifBlank { appLabel(sbn.packageName) },
                    text = text,
                    isUrgent = isUrgent,
                    contentIntent = notification.contentIntent,
                    actions = actions
                )
            )
        )
    }

    private fun handleCallNotification(
        sbn: StatusBarNotification,
        notification: Notification,
        title: String,
        text: String
    ) {
        val actions = notification.actions.orEmpty()
        val answerAction = actions.firstOrNull {
            val lbl = it.title?.toString()?.lowercase().orEmpty()
            lbl.contains("answer") || lbl.contains("accept") || lbl.contains("pick")
        }
        val declineAction = actions.firstOrNull {
            val lbl = it.title?.toString()?.lowercase().orEmpty()
            lbl.contains("decline") || lbl.contains("reject") || lbl.contains("ignore")
        }
        val hangupAction = actions.firstOrNull {
            val lbl = it.title?.toString()?.lowercase().orEmpty()
            lbl.contains("hang") || lbl.contains("end") || lbl.contains("disconnect")
        }
        val muteAction = actions.firstOrNull {
            it.title?.toString()?.lowercase().orEmpty().contains("mute")
        }

        val isIncoming = answerAction != null || (declineAction != null && hangupAction == null)
        val caller = title.ifBlank { appLabel(sbn.packageName) }

        val activity = if (isIncoming) {
            IslandActivity.IncomingCall(
                id = "call_${sbn.key}",
                callerName = caller,
                callerDetail = text.ifBlank { "Incoming call" },
                packageName = sbn.packageName,
                contentIntent = notification.contentIntent,
                answerIntent = answerAction?.actionIntent,
                declineIntent = (declineAction ?: hangupAction)?.actionIntent
            )
        } else {
            IslandActivity.OngoingCall(
                id = "call_${sbn.key}",
                callerName = caller,
                packageName = sbn.packageName,
                contentIntent = notification.contentIntent,
                hangupIntent = (hangupAction ?: declineAction)?.actionIntent,
                muteIntent = muteAction?.actionIntent
            )
        }
        _events.tryEmit(ListenerEvent.ActivityPosted(activity))
    }

    private fun appLabel(pkg: String): String = runCatching {
        val info = packageManager.getApplicationInfo(pkg, 0)
        packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _events = MutableSharedFlow<ListenerEvent>(extraBufferCapacity = 64)
        val events: SharedFlow<ListenerEvent> = _events.asSharedFlow()

        fun isPermissionGranted(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, IslandNotificationListener::class.java).flattenToString()
            return enabled.contains(target)
        }

        fun requestRebindSafe(context: Context) {
            if (!isPermissionGranted(context)) return
            runCatching {
                requestRebind(ComponentName(context, IslandNotificationListener::class.java))
            }
        }
    }
}
