package com.shibma.island.core

import android.app.PendingIntent
import android.graphics.Bitmap

enum class IslandMode(val displayName: String, val subtitle: String) {
    COMPANION(
        "Companion Mode",
        "Leaves built-in OS island untouched and docks cleanly below the cutout or anywhere dragged"
    ),
    FULL_ISLAND(
        "Full Island Mode",
        "Wraps directly around your camera punch-hole or notch with live cutout calibration"
    )
}

enum class StartPreset(val displayName: String, val subtitle: String) {
    LYRICS_ONLY("Lyrics Only", "Minimal synced-lyrics capsule for music playback"),
    MEDIA_AND_CALLS("Media & Calls", "Synced lyrics, album tint, calls, OTP copy & timers"),
    FULL_EXPERIENCE("Full Experience", "All activities including notifications, charging & Bluetooth")
}

enum class AppThemeStyle(val displayName: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light"),
    AMOLED("AMOLED"),
    MATERIAL_YOU("Material You")
}

enum class LyricPlacement(val displayName: String, val subtitle: String) {
    INSIDE_PILL("Inside Pill", "Inline inside Companion pill (auto-moves below native island when Companion is centered)"),
    BELOW_CAMERA("Below Island", "Centered cleanly below native island / status bar"),
    BELOW_EXPANDED_CARD("Below OS Card", "Parked at ~212 dp so even expanded Origin Island / Live Alerts never cover it"),
    LEFT_EDGE("Upper Left", "Pinned to upper-left edge below status bar"),
    RIGHT_EDGE("Upper Right", "Pinned to upper-right edge below status bar"),
    MID_TOP("Mid-Top Bar", "Subtitle-style floating bar slightly lower from top"),
    BOTTOM_FLOAT("Bottom Pill", "Floating pill near bottom — easy one-hand reading, never blocks top"),
    BOTTOM_EDGE_LOW("Above Home Bar", "Ultra low-profile pill tucked right above the gesture bar"),
    CUSTOM_XY("Custom X / Y", "Move lyrics anywhere on screen using X & Y sliders")
}

enum class LyricDisplayMode(val displayName: String, val subtitle: String) {
    LINE_BY_LINE("Line by Line", "Smooth full-line crossfade"),
    WORD_BY_WORD("Word Highlight", "Highlights each word synced to playback"),
    SINGLE_WORD_PULSE("Active Words", "Shows only the active 1–3 words (least blocking)"),
    KARAOKE_FILL("Karaoke Sweep", "Smooth left-to-right color sweep across the current phrase"),
    DUAL_LINE_TELEPROMPTER("Current + Next", "2-line mini teleprompter showing active lyric + upcoming line or translation"),
    PROGRESS_BAR_LINE("Line + Progress", "Full crisp line with a razor-thin synced phrase progress bar")
}

data class LiquidGlassOptions(
    val enabled: Boolean = true,
    val directionalReflection: Boolean = true,
    val ambientReflection: Boolean = true,
    val prismDispersion: Boolean = true,
    val causticSweep: Boolean = true,
    val tapRipple: Boolean = true,
    val performanceMode: Boolean = false,
    val reflectionAngleRad: Float = 0.785f,
    val reflectionFalloff: Float = 1.8f
)

enum class ThemeStyle(val displayName: String, val tag: String) {
    LIQUID_GLASS_DARK("Liquid Glass Dark", "AGSL Refraction"),
    LIQUID_GLASS_LIGHT("Liquid Glass Light", "Frosted Prism"),
    IOS_CLEAR_GLASS("iOS 26 Clear Glass", "Clear Optics"),
    IOS_DYNAMIC_BLACK("iOS Dynamic Black", "OLED Stealth"),
    VIVO_ORIGIN_ISLAND("Vivo / iQOO Origin", "OriginOS"),
    REALME_MINI_CAPSULE("Realme Mini Capsule", "Mini Capsule"),
    REDMI_HYPER_ISLAND("Redmi HyperOS", "HyperIsland"),
    SAMSUNG_NOW_BAR("Samsung Now Bar", "One UI"),
    NOTHING_GLYPH("Nothing Glyph", "Monochrome"),
    AURORA_EMERALD("Aurora Emerald", "Shibma Glass"),
    MATERIAL_YOU("Material You", "Dynamic"),
    CUSTOM_SOLID_COLOR("Custom Color", "Solid / Glass")
}

enum class IslandPriority(val rank: Int) {
    INCOMING_CALL(100),
    ONGOING_CALL(90),
    OTP_ALERT(80),
    URGENT_NOTIFICATION(70),
    MEDIA_LYRICS(50),
    TIMER_PROGRESS(40),
    SYSTEM_BANNER(30),
    IDLE(0)
}

enum class CutoutPreset(val displayName: String, val isCentered: Boolean) {
    AUTO_DETECT("Auto Detect", true),
    CENTER_PUNCH_HOLE("Center Hole", true),
    COMPACT_HOLE("Compact Hole", true),
    DUAL_PILL("Dual Pill", true),
    LEFT_PUNCH_HOLE("Left Hole", false),
    RIGHT_PUNCH_HOLE("Right Hole", false),
    TEARDROP_NOTCH("Teardrop", true)
}

enum class RotationDockMode(val displayName: String) {
    AUTO_HIDE_LANDSCAPE("Auto-hide in landscape"),
    DOCK_SIDE("Dock at 90°/270° camera edge"),
    ALWAYS_TOP("Keep centered top")
}

enum class SwipeGestureAction(val displayName: String, val subtitle: String) {
    HIDE_TO_CAMERA("Hide into camera", "Swiping left/right or up tucks & hides the island"),
    CYCLE_OR_HIDE("Cycle / Hide", "Swiping left/right switches queued items; swipe up hides"),
    DISABLED("Off", "Only tap to expand or collapse")
}

data class CutoutConfig(
    val preset: CutoutPreset = CutoutPreset.AUTO_DETECT,
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    val widthDp: Float = 156f,
    val heightDp: Float = 36f,
    val cornerRadiusDp: Float = 24f,
    val cameraGapDp: Float = 40f,
    val companionYDp: Float = 46f,
    val companionXDp: Float = 0f,
    val rotationDockMode: RotationDockMode = RotationDockMode.AUTO_HIDE_LANDSCAPE
)

data class WordTiming(
    val startMs: Long,
    val text: String
)

data class LyricLine(
    val timestampMs: Long,
    val text: String,
    val words: List<WordTiming> = emptyList(),
    val translation: String? = null
)

data class LyricsData(
    val trackKey: String,
    val title: String,
    val artist: String,
    val source: String,
    val isSynced: Boolean,
    val offsetMs: Long = 0L,
    val lines: List<LyricLine> = emptyList(),
    val rawLrc: String = ""
) {
    fun activeLineIndex(positionMs: Long, extraOffsetMs: Long = 0L): Int {
        if (!isSynced || lines.isEmpty()) return -1
        val adjusted = positionMs + offsetMs + extraOffsetMs
        if (adjusted < lines.first().timestampMs) return -1
        var lo = 0
        var hi = lines.lastIndex
        var ans = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timestampMs <= adjusted) {
                ans = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return ans
    }

    fun nextLineDelayMs(positionMs: Long, playbackSpeed: Float, extraOffsetMs: Long = 0L): Long? {
        if (!isSynced || lines.isEmpty() || playbackSpeed <= 0f) return null
        val adjusted = positionMs + offsetMs + extraOffsetMs
        val currentIdx = activeLineIndex(positionMs, extraOffsetMs)
        val nextIdx = if (currentIdx < 0) 0 else currentIdx + 1
        if (nextIdx > lines.lastIndex) return null
        val deltaSongMs = (lines[nextIdx].timestampMs - adjusted).coerceAtLeast(40L)
        return (deltaSongMs / playbackSpeed).toLong().coerceIn(40L, 15_000L)
    }
}

data class TrackInfo(
    val trackKey: String,
    val title: String,
    val artist: String,
    val album: String,
    val packageName: String,
    val durationMs: Long,
    val positionMs: Long,
    val positionUpdateTimeMs: Long,
    val playbackSpeed: Float,
    val isPlaying: Boolean,
    val dominantColorArgb: Int = 0xFF38BDF8.toInt(),
    val albumArt: Bitmap? = null
) {
    fun currentPositionMs(nowElapsedMs: Long): Long {
        if (!isPlaying || positionUpdateTimeMs <= 0L) return positionMs.coerceAtLeast(0L)
        val elapsed = (nowElapsedMs - positionUpdateTimeMs).coerceAtLeast(0L)
        val interpolated = positionMs + (elapsed * playbackSpeed).toLong()
        return if (durationMs > 0L) interpolated.coerceIn(0L, durationMs) else interpolated.coerceAtLeast(0L)
    }
}

data class NotificationActionItem(
    val id: String,
    val title: String,
    val hasRemoteInput: Boolean = false,
    val remoteInputKey: String? = null,
    val pendingIntent: PendingIntent? = null,
    val remoteInput: android.app.RemoteInput? = null
)

sealed interface IslandActivity {
    val id: String
    val priority: IslandPriority
    val createdAtMs: Long
    val expiresAtMs: Long?

    data class IncomingCall(
        override val id: String,
        val callerName: String,
        val callerDetail: String = "Incoming call",
        val packageName: String = "",
        val contentIntent: PendingIntent? = null,
        val answerIntent: PendingIntent? = null,
        val declineIntent: PendingIntent? = null,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = null
    ) : IslandActivity {
        override val priority = IslandPriority.INCOMING_CALL
    }

    data class OngoingCall(
        override val id: String,
        val callerName: String,
        val packageName: String = "",
        val contentIntent: PendingIntent? = null,
        val startTimeMs: Long = System.currentTimeMillis(),
        val isMuted: Boolean = false,
        val isSpeakerOn: Boolean = false,
        val hangupIntent: PendingIntent? = null,
        val muteIntent: PendingIntent? = null,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = null
    ) : IslandActivity {
        override val priority = IslandPriority.ONGOING_CALL
    }

    data class OtpAlert(
        override val id: String,
        val code: String,
        val sourceApp: String,
        val messagePreview: String,
        val packageName: String = "",
        val contentIntent: PendingIntent? = null,
        val autoClearSeconds: Int = 45,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = createdAtMs + 18_000L
    ) : IslandActivity {
        override val priority = IslandPriority.OTP_ALERT
    }

    data class NotificationAlert(
        override val id: String,
        val packageName: String,
        val appName: String,
        val title: String,
        val text: String,
        val isUrgent: Boolean = false,
        val contentIntent: PendingIntent? = null,
        val actions: List<NotificationActionItem> = emptyList(),
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = createdAtMs + 8_000L
    ) : IslandActivity {
        override val priority = IslandPriority.URGENT_NOTIFICATION
    }

    data class MediaAndLyrics(
        override val id: String = "active_media",
        val track: TrackInfo,
        val lyrics: LyricsData? = null,
        val activeLineIndex: Int = -1,
        val lyricOffsetMs: Long = 0L,
        val lyricsStatus: String = "",
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = null
    ) : IslandActivity {
        override val priority = IslandPriority.MEDIA_LYRICS
    }

    data class TimerProgress(
        override val id: String,
        val title: String,
        val subtitle: String,
        val progress: Float, // 0f..1f, or negative for indeterminate
        val remainingText: String = "",
        val isTimer: Boolean = true,
        val packageName: String = "",
        val appName: String = "",
        val contentIntent: PendingIntent? = null,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = null
    ) : IslandActivity {
        override val priority = IslandPriority.TIMER_PROGRESS

        val compactBadgeText: String
            get() = when {
                !isTimer && progress >= 0f -> "${(progress.coerceIn(0f, 1f) * 100).toInt()}%"
                isTimer && remainingText.isNotBlank() -> remainingText.take(5)
                progress >= 0f -> "${(progress.coerceIn(0f, 1f) * 100).toInt()}%"
                else -> "Live"
            }

        val compactLabelText: String
            get() = if (!isTimer) {
                title.ifBlank { remainingText.ifBlank { appName.ifBlank { "Download" } } }
            } else {
                remainingText.ifBlank { title }
            }
    }

    data class ChargingBanner(
        override val id: String = "charging_banner",
        val batteryPercent: Int,
        val isCharging: Boolean,
        val wattageText: String,
        val speedLabel: String,
        val isLowBatteryWarning: Boolean = false,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = createdAtMs + 5_500L
    ) : IslandActivity {
        override val priority = if (isLowBatteryWarning) {
            IslandPriority.URGENT_NOTIFICATION
        } else {
            IslandPriority.SYSTEM_BANNER
        }
    }

    data class BluetoothBanner(
        override val id: String = "bluetooth_banner",
        val deviceName: String,
        val batteryPercent: Int? = null,
        val isConnected: Boolean = true,
        override val createdAtMs: Long = System.currentTimeMillis(),
        override val expiresAtMs: Long? = createdAtMs + 5_000L
    ) : IslandActivity {
        override val priority = IslandPriority.SYSTEM_BANNER
    }

    data object Idle : IslandActivity {
        override val id = "idle"
        override val priority = IslandPriority.IDLE
        override val createdAtMs = 0L
        override val expiresAtMs: Long? = null
    }
}

data class IslandState(
    val active: IslandActivity = IslandActivity.Idle,
    val queuedCount: Int = 0,
    val isExpanded: Boolean = false,
    val generation: Long = 0L,
    val isOverlaySuppressed: Boolean = false,
    val suppressionReason: String = ""
)

data class LogEntry(
    val timestampMs: Long,
    val tag: String,
    val message: String
)

data class EnabledActivities(
    val calls: Boolean = true,
    val otp: Boolean = true,
    val notifications: Boolean = true,
    val mediaLyrics: Boolean = true,
    val timersAndProgress: Boolean = true,
    val chargingAndBattery: Boolean = true,
    val bluetoothAudio: Boolean = true
)

data class IslandSettings(
    val onboardingCompleted: Boolean = false,
    val serviceEnabled: Boolean = false,
    val islandMode: IslandMode = IslandMode.COMPANION,
    val startPreset: StartPreset = StartPreset.MEDIA_AND_CALLS,
    val appThemeStyle: AppThemeStyle = AppThemeStyle.DARK,
    val themeStyle: ThemeStyle = ThemeStyle.LIQUID_GLASS_DARK,
    val offlineOnly: Boolean = false,
    val lyricsFallbackSources: Boolean = true,
    val showExpandedAlbumTint: Boolean = false,
    val ghostTouchClickThrough: Boolean = false,
    val positionLocked: Boolean = false,
    val splitAroundCamera: Boolean = true,
    val companionCenteredOverCamera: Boolean = false,
    val showLyricsUnderCamera: Boolean = true,
    val showLyricsInCompanion: Boolean = true,
    val showLyricsInFullMode: Boolean = true,
    val lyricPlacement: LyricPlacement = LyricPlacement.BELOW_CAMERA,
    val lyricDisplayMode: LyricDisplayMode = LyricDisplayMode.WORD_BY_WORD,
    val lyricLeadOffsetMs: Long = 200L,
    val lyricCustomXDp: Float = 0f,
    val lyricCustomYDp: Float = 212f,
    val hideDuplicateSongInfo: Boolean = false,
    val showLyricAlbumArt: Boolean = true,
    val showLyricSoundwave: Boolean = true,
    val keepClearOfStatusBar: Boolean = true,
    val swipeToDismissEnabled: Boolean = true,
    val horizontalSwipeAction: SwipeGestureAction = SwipeGestureAction.HIDE_TO_CAMERA,
    val autoCollapseSeconds: Int = 8,
    val pauseAutoHideSeconds: Int = 10,
    val highRefresh120Hz: Boolean = true,
    val gyroTiltReflection: Boolean = true,
    val glassOptions: LiquidGlassOptions = LiquidGlassOptions(),
    val autoHideInPlayer: Boolean = true,
    val autoHideFullscreenLandscape: Boolean = true,
    val hapticFeedback: Boolean = true,
    val otpAutoClearSeconds: Int = 45,
    val standbyModeEnabled: Boolean = true,
    val cutoutConfig: CutoutConfig = CutoutConfig(),
    val glassOpacity: Float = 0.72f,
    val glassRefraction: Float = 0.95f,
    val glassBlurRadius: Int = 34,
    val customAccentArgb: Int = 0xFF5EEAD4.toInt(),
    val enabledActivities: EnabledActivities = EnabledActivities(),
    val blockedNotificationPackages: Set<String> = emptySet(),
    val showDebugLogging: Boolean = false
) {
    val lyricsEnabledForCurrentMode: Boolean
        get() = when (islandMode) {
            IslandMode.COMPANION -> showLyricsInCompanion
            IslandMode.FULL_ISLAND -> showLyricsInFullMode
        }

    fun shouldHideMainCompanionPill(active: IslandActivity, isExpanded: Boolean): Boolean {
        return islandMode == IslandMode.COMPANION &&
            hideDuplicateSongInfo &&
            !isExpanded &&
            active is IslandActivity.MediaAndLyrics
    }
}
