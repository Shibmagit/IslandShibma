package com.shibma.island.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.shibma.island.core.CutoutConfig
import com.shibma.island.core.CutoutPreset
import com.shibma.island.core.EnabledActivities
import com.shibma.island.core.IslandMode
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.RotationDockMode
import com.shibma.island.core.StartPreset
import com.shibma.island.core.ThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.islandDataStore: DataStore<Preferences> by preferencesDataStore(name = "island_settings")

class IslandPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        val ISLAND_MODE = stringPreferencesKey("island_mode")
        val START_PRESET = stringPreferencesKey("start_preset")
        val APP_THEME_STYLE = stringPreferencesKey("app_theme_style")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val OFFLINE_ONLY = booleanPreferencesKey("offline_only")
        val LYRICS_FALLBACK = booleanPreferencesKey("lyrics_fallback")
        val EXPANDED_ALBUM_TINT = booleanPreferencesKey("expanded_album_tint")
        val GHOST_TOUCH = booleanPreferencesKey("ghost_touch")
        val POSITION_LOCKED = booleanPreferencesKey("position_locked")
        val AUTO_HIDE_PLAYER = booleanPreferencesKey("auto_hide_player")
        val AUTO_HIDE_LANDSCAPE = booleanPreferencesKey("auto_hide_landscape")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val OTP_AUTO_CLEAR_SEC = intPreferencesKey("otp_auto_clear_sec")
        val STANDBY_ENABLED = booleanPreferencesKey("standby_enabled")
        val DEBUG_LOGGING = booleanPreferencesKey("debug_logging")

        val CUTOUT_PRESET = stringPreferencesKey("cutout_preset")
        val CUTOUT_X = floatPreferencesKey("cutout_x")
        val CUTOUT_Y = floatPreferencesKey("cutout_y")
        val CUTOUT_W = floatPreferencesKey("cutout_w")
        val CUTOUT_H = floatPreferencesKey("cutout_h")
        val CUTOUT_CORNER = floatPreferencesKey("cutout_corner")
        val CAMERA_GAP_DP = floatPreferencesKey("camera_gap_dp")
        val COMPANION_X = floatPreferencesKey("companion_x")
        val COMPANION_Y = floatPreferencesKey("companion_y")
        val ROTATION_DOCK = stringPreferencesKey("rotation_dock")

        val SPLIT_CAMERA = booleanPreferencesKey("split_camera")
        val COMPANION_CENTERED_CAM = booleanPreferencesKey("companion_centered_cam")
        val LYRICS_UNDER_CAMERA = booleanPreferencesKey("lyrics_under_camera")
        val LYRICS_IN_COMPANION = booleanPreferencesKey("lyrics_in_companion")
        val LYRICS_IN_FULL = booleanPreferencesKey("lyrics_in_full")
        val LYRIC_PLACEMENT = stringPreferencesKey("lyric_placement")
        val LYRIC_DISPLAY_MODE = stringPreferencesKey("lyric_display_mode")
        val LYRIC_LEAD_MS = intPreferencesKey("lyric_lead_ms")
        val LYRIC_CUSTOM_X = floatPreferencesKey("lyric_custom_x")
        val LYRIC_CUSTOM_Y = floatPreferencesKey("lyric_custom_y")
        val HIDE_DUP_SONG_INFO = booleanPreferencesKey("hide_dup_song_info")
        val SHOW_LYRIC_ART = booleanPreferencesKey("show_lyric_art")
        val SHOW_LYRIC_WAVE = booleanPreferencesKey("show_lyric_wave")
        val KEEP_CLEAR_STATUS_BAR = booleanPreferencesKey("keep_clear_status_bar")
        val SWIPE_DISMISS = booleanPreferencesKey("swipe_dismiss")
        val HORIZ_SWIPE = stringPreferencesKey("horiz_swipe")
        val AUTO_COLLAPSE_SEC = intPreferencesKey("auto_collapse_sec")
        val PAUSE_AUTO_HIDE_SEC = intPreferencesKey("pause_auto_hide_sec")
        val HIGH_REFRESH_120 = booleanPreferencesKey("high_refresh_120")
        val GYRO_TILT = booleanPreferencesKey("gyro_tilt")

        val GLASS_OPT_ENABLED = booleanPreferencesKey("glass_opt_enabled")
        val GLASS_DIR_REFL = booleanPreferencesKey("glass_dir_refl")
        val GLASS_AMB_REFL = booleanPreferencesKey("glass_amb_refl")
        val GLASS_PRISM = booleanPreferencesKey("glass_prism")
        val GLASS_CAUSTIC = booleanPreferencesKey("glass_caustic")
        val GLASS_RIPPLE = booleanPreferencesKey("glass_ripple")
        val GLASS_PERF = booleanPreferencesKey("glass_perf")
        val GLASS_REFL_ANGLE = floatPreferencesKey("glass_refl_angle")
        val GLASS_REFL_FALLOFF = floatPreferencesKey("glass_refl_falloff")

        val GLASS_OPACITY = floatPreferencesKey("glass_opacity")
        val GLASS_REFRACTION = floatPreferencesKey("glass_refraction")
        val GLASS_BLUR = intPreferencesKey("glass_blur")
        val CUSTOM_ACCENT = intPreferencesKey("custom_accent")

        val ACT_CALLS = booleanPreferencesKey("act_calls")
        val ACT_OTP = booleanPreferencesKey("act_otp")
        val ACT_NOTIFICATIONS = booleanPreferencesKey("act_notifications")
        val ACT_MEDIA = booleanPreferencesKey("act_media")
        val ACT_TIMERS = booleanPreferencesKey("act_timers")
        val ACT_CHARGING = booleanPreferencesKey("act_charging")
        val ACT_BLUETOOTH = booleanPreferencesKey("act_bluetooth")

        val BLOCKED_NOTIF_PKGS = stringSetPreferencesKey("blocked_notif_pkgs")
    }

    val settingsFlow: Flow<IslandSettings> = context.islandDataStore.data.map { prefs ->
        val mode = prefs[Keys.ISLAND_MODE]?.let { runCatching { IslandMode.valueOf(it) }.getOrNull() }
            ?: IslandMode.COMPANION
        val preset = prefs[Keys.START_PRESET]?.let { runCatching { StartPreset.valueOf(it) }.getOrNull() }
            ?: StartPreset.MEDIA_AND_CALLS
        val appTheme = prefs[Keys.APP_THEME_STYLE]
            ?.let { runCatching { com.shibma.island.core.AppThemeStyle.valueOf(it) }.getOrNull() }
            ?: com.shibma.island.core.AppThemeStyle.DARK
        val theme = prefs[Keys.THEME_STYLE]?.let { runCatching { ThemeStyle.valueOf(it) }.getOrNull() }
            ?: ThemeStyle.LIQUID_GLASS_DARK
        val cutoutPreset = prefs[Keys.CUTOUT_PRESET]?.let { runCatching { CutoutPreset.valueOf(it) }.getOrNull() }
            ?: CutoutPreset.AUTO_DETECT
        val rotationDock = prefs[Keys.ROTATION_DOCK]?.let { runCatching { RotationDockMode.valueOf(it) }.getOrNull() }
            ?: RotationDockMode.AUTO_HIDE_LANDSCAPE

        IslandSettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            serviceEnabled = prefs[Keys.SERVICE_ENABLED] ?: false,
            islandMode = mode,
            startPreset = preset,
            appThemeStyle = appTheme,
            themeStyle = theme,
            offlineOnly = prefs[Keys.OFFLINE_ONLY] ?: false,
            lyricsFallbackSources = prefs[Keys.LYRICS_FALLBACK] ?: true,
            showExpandedAlbumTint = prefs[Keys.EXPANDED_ALBUM_TINT] ?: false,
            ghostTouchClickThrough = prefs[Keys.GHOST_TOUCH] ?: false,
            positionLocked = prefs[Keys.POSITION_LOCKED] ?: false,
            splitAroundCamera = prefs[Keys.SPLIT_CAMERA] ?: true,
            companionCenteredOverCamera = prefs[Keys.COMPANION_CENTERED_CAM] ?: false,
            showLyricsUnderCamera = prefs[Keys.LYRICS_UNDER_CAMERA] ?: true,
            showLyricsInCompanion = prefs[Keys.LYRICS_IN_COMPANION] ?: true,
            showLyricsInFullMode = prefs[Keys.LYRICS_IN_FULL] ?: true,
            lyricPlacement = prefs[Keys.LYRIC_PLACEMENT]
                ?.let { runCatching { com.shibma.island.core.LyricPlacement.valueOf(it) }.getOrNull() }
                ?: com.shibma.island.core.LyricPlacement.BELOW_CAMERA,
            lyricDisplayMode = prefs[Keys.LYRIC_DISPLAY_MODE]
                ?.let { runCatching { com.shibma.island.core.LyricDisplayMode.valueOf(it) }.getOrNull() }
                ?: com.shibma.island.core.LyricDisplayMode.WORD_BY_WORD,
            lyricLeadOffsetMs = (prefs[Keys.LYRIC_LEAD_MS] ?: 200).toLong(),
            lyricCustomXDp = prefs[Keys.LYRIC_CUSTOM_X] ?: 0f,
            lyricCustomYDp = prefs[Keys.LYRIC_CUSTOM_Y] ?: 104f,
            hideDuplicateSongInfo = prefs[Keys.HIDE_DUP_SONG_INFO] ?: false,
            showLyricAlbumArt = prefs[Keys.SHOW_LYRIC_ART] ?: true,
            showLyricSoundwave = prefs[Keys.SHOW_LYRIC_WAVE] ?: true,
            keepClearOfStatusBar = prefs[Keys.KEEP_CLEAR_STATUS_BAR] ?: true,
            swipeToDismissEnabled = prefs[Keys.SWIPE_DISMISS] ?: true,
            horizontalSwipeAction = prefs[Keys.HORIZ_SWIPE]
                ?.let { runCatching { com.shibma.island.core.SwipeGestureAction.valueOf(it) }.getOrNull() }
                ?: com.shibma.island.core.SwipeGestureAction.HIDE_TO_CAMERA,
            autoCollapseSeconds = prefs[Keys.AUTO_COLLAPSE_SEC] ?: 8,
            pauseAutoHideSeconds = prefs[Keys.PAUSE_AUTO_HIDE_SEC] ?: 10,
            highRefresh120Hz = prefs[Keys.HIGH_REFRESH_120] ?: true,
            gyroTiltReflection = prefs[Keys.GYRO_TILT] ?: true,
            glassOptions = com.shibma.island.core.LiquidGlassOptions(
                enabled = prefs[Keys.GLASS_OPT_ENABLED] ?: true,
                directionalReflection = prefs[Keys.GLASS_DIR_REFL] ?: true,
                ambientReflection = prefs[Keys.GLASS_AMB_REFL] ?: true,
                prismDispersion = prefs[Keys.GLASS_PRISM] ?: true,
                causticSweep = prefs[Keys.GLASS_CAUSTIC] ?: true,
                tapRipple = prefs[Keys.GLASS_RIPPLE] ?: true,
                performanceMode = prefs[Keys.GLASS_PERF] ?: false,
                reflectionAngleRad = prefs[Keys.GLASS_REFL_ANGLE] ?: 0.785f,
                reflectionFalloff = prefs[Keys.GLASS_REFL_FALLOFF] ?: 1.8f
            ),
            autoHideInPlayer = prefs[Keys.AUTO_HIDE_PLAYER] ?: true,
            autoHideFullscreenLandscape = prefs[Keys.AUTO_HIDE_LANDSCAPE] ?: true,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            otpAutoClearSeconds = prefs[Keys.OTP_AUTO_CLEAR_SEC] ?: 45,
            standbyModeEnabled = prefs[Keys.STANDBY_ENABLED] ?: true,
            cutoutConfig = CutoutConfig(
                preset = cutoutPreset,
                offsetXDp = prefs[Keys.CUTOUT_X] ?: 0f,
                offsetYDp = prefs[Keys.CUTOUT_Y] ?: 0f,
                widthDp = prefs[Keys.CUTOUT_W] ?: 156f,
                heightDp = prefs[Keys.CUTOUT_H] ?: 36f,
                cornerRadiusDp = prefs[Keys.CUTOUT_CORNER] ?: 24f,
                cameraGapDp = prefs[Keys.CAMERA_GAP_DP] ?: 40f,
                companionXDp = prefs[Keys.COMPANION_X] ?: 0f,
                companionYDp = prefs[Keys.COMPANION_Y] ?: 52f,
                rotationDockMode = rotationDock
            ),
            glassOpacity = prefs[Keys.GLASS_OPACITY] ?: 0.72f,
            glassRefraction = prefs[Keys.GLASS_REFRACTION] ?: 0.95f,
            glassBlurRadius = prefs[Keys.GLASS_BLUR] ?: 34,
            customAccentArgb = prefs[Keys.CUSTOM_ACCENT] ?: 0xFF5EEAD4.toInt(),
            enabledActivities = EnabledActivities(
                calls = prefs[Keys.ACT_CALLS] ?: true,
                otp = prefs[Keys.ACT_OTP] ?: true,
                notifications = prefs[Keys.ACT_NOTIFICATIONS] ?: true,
                mediaLyrics = prefs[Keys.ACT_MEDIA] ?: true,
                timersAndProgress = prefs[Keys.ACT_TIMERS] ?: true,
                chargingAndBattery = prefs[Keys.ACT_CHARGING] ?: true,
                bluetoothAudio = prefs[Keys.ACT_BLUETOOTH] ?: true
            ),
            blockedNotificationPackages = prefs[Keys.BLOCKED_NOTIF_PKGS] ?: emptySet(),
            showDebugLogging = prefs[Keys.DEBUG_LOGGING] ?: false
        )
    }

    suspend fun completeOnboarding(
        mode: IslandMode,
        preset: StartPreset,
        theme: ThemeStyle
    ) {
        val activities = when (preset) {
            StartPreset.LYRICS_ONLY -> EnabledActivities(
                calls = false, otp = false, notifications = false,
                mediaLyrics = true, timersAndProgress = false,
                chargingAndBattery = false, bluetoothAudio = false
            )
            StartPreset.MEDIA_AND_CALLS -> EnabledActivities(
                calls = true, otp = true, notifications = false,
                mediaLyrics = true, timersAndProgress = true,
                chargingAndBattery = false, bluetoothAudio = false
            )
            StartPreset.FULL_EXPERIENCE -> EnabledActivities()
        }
        context.islandDataStore.edit { p ->
            p[Keys.ONBOARDING_COMPLETED] = true
            p[Keys.ISLAND_MODE] = mode.name
            p[Keys.START_PRESET] = preset.name
            p[Keys.THEME_STYLE] = theme.name
            p[Keys.ACT_CALLS] = activities.calls
            p[Keys.ACT_OTP] = activities.otp
            p[Keys.ACT_NOTIFICATIONS] = activities.notifications
            p[Keys.ACT_MEDIA] = activities.mediaLyrics
            p[Keys.ACT_TIMERS] = activities.timersAndProgress
            p[Keys.ACT_CHARGING] = activities.chargingAndBattery
            p[Keys.ACT_BLUETOOTH] = activities.bluetoothAudio
        }
    }

    suspend fun updateServiceEnabled(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.SERVICE_ENABLED] = enabled }
    }

    suspend fun updateMode(mode: IslandMode) {
        context.islandDataStore.edit { it[Keys.ISLAND_MODE] = mode.name }
    }

    suspend fun updateTheme(theme: ThemeStyle) {
        context.islandDataStore.edit { it[Keys.THEME_STYLE] = theme.name }
    }

    suspend fun updateAppTheme(appTheme: com.shibma.island.core.AppThemeStyle) {
        context.islandDataStore.edit { it[Keys.APP_THEME_STYLE] = appTheme.name }
    }

    suspend fun updateLyricPresentation(
        placement: com.shibma.island.core.LyricPlacement,
        displayMode: com.shibma.island.core.LyricDisplayMode,
        leadOffsetMs: Long
    ) {
        context.islandDataStore.edit { p ->
            p[Keys.LYRIC_PLACEMENT] = placement.name
            p[Keys.LYRIC_DISPLAY_MODE] = displayMode.name
            p[Keys.LYRIC_LEAD_MS] = leadOffsetMs.toInt().coerceIn(-1500, 1500)
        }
    }

    suspend fun updateBehaviorTimers(autoCollapseSec: Int, pauseAutoHideSec: Int, highRefresh: Boolean) {
        context.islandDataStore.edit { p ->
            p[Keys.AUTO_COLLAPSE_SEC] = autoCollapseSec.coerceIn(0, 60)
            p[Keys.PAUSE_AUTO_HIDE_SEC] = pauseAutoHideSec.coerceIn(0, 120)
            p[Keys.HIGH_REFRESH_120] = highRefresh
        }
    }

    suspend fun updateGlassOptions(opts: com.shibma.island.core.LiquidGlassOptions) {
        context.islandDataStore.edit { p ->
            p[Keys.GLASS_OPT_ENABLED] = opts.enabled
            p[Keys.GLASS_DIR_REFL] = opts.directionalReflection
            p[Keys.GLASS_AMB_REFL] = opts.ambientReflection
            p[Keys.GLASS_PRISM] = opts.prismDispersion
            p[Keys.GLASS_CAUSTIC] = opts.causticSweep
            p[Keys.GLASS_RIPPLE] = opts.tapRipple
            p[Keys.GLASS_PERF] = opts.performanceMode
            p[Keys.GLASS_REFL_ANGLE] = opts.reflectionAngleRad
            p[Keys.GLASS_REFL_FALLOFF] = opts.reflectionFalloff
        }
    }

    suspend fun updateGlassOptics(opacity: Float, refraction: Float, blurRadius: Int) {
        context.islandDataStore.edit { p ->
            p[Keys.GLASS_OPACITY] = opacity.coerceIn(0.18f, 1f)
            p[Keys.GLASS_REFRACTION] = refraction.coerceIn(0f, 1.8f)
            p[Keys.GLASS_BLUR] = blurRadius.coerceIn(0, 80)
        }
    }

    suspend fun updateCustomAccent(argb: Int) {
        context.islandDataStore.edit { it[Keys.CUSTOM_ACCENT] = argb }
    }

    suspend fun updateOfflineOnly(offlineOnly: Boolean) {
        context.islandDataStore.edit { it[Keys.OFFLINE_ONLY] = offlineOnly }
    }

    suspend fun updateLyricsFallback(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.LYRICS_FALLBACK] = enabled }
    }

    suspend fun updateExpandedAlbumTint(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.EXPANDED_ALBUM_TINT] = enabled }
    }

    suspend fun updateGhostTouch(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.GHOST_TOUCH] = enabled }
    }

    suspend fun updatePositionLocked(locked: Boolean) {
        context.islandDataStore.edit { it[Keys.POSITION_LOCKED] = locked }
    }

    suspend fun updateSplitCamera(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.SPLIT_CAMERA] = enabled }
    }

    suspend fun updateCompanionCentered(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.COMPANION_CENTERED_CAM] = enabled }
    }

    suspend fun updateGyroTilt(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.GYRO_TILT] = enabled }
    }

    suspend fun updateLyricPositionXY(xDp: Float, yDp: Float) {
        context.islandDataStore.edit { p ->
            p[Keys.LYRIC_CUSTOM_X] = xDp.coerceIn(-180f, 180f)
            p[Keys.LYRIC_CUSTOM_Y] = yDp.coerceIn(0f, 760f)
        }
    }

    suspend fun updateMediaDisplayOptions(hideDuplicate: Boolean, showArt: Boolean, showWave: Boolean) {
        context.islandDataStore.edit { p ->
            p[Keys.HIDE_DUP_SONG_INFO] = hideDuplicate
            p[Keys.SHOW_LYRIC_ART] = showArt
            p[Keys.SHOW_LYRIC_WAVE] = showWave
        }
    }

    suspend fun updateLyricsUnderCamera(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.LYRICS_UNDER_CAMERA] = enabled }
    }

    suspend fun updateLyricsForMode(mode: IslandMode, enabled: Boolean) {
        context.islandDataStore.edit { p ->
            when (mode) {
                IslandMode.COMPANION -> p[Keys.LYRICS_IN_COMPANION] = enabled
                IslandMode.FULL_ISLAND -> p[Keys.LYRICS_IN_FULL] = enabled
            }
        }
    }

    suspend fun updateKeepClearOfStatusBar(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.KEEP_CLEAR_STATUS_BAR] = enabled }
    }

    suspend fun updateSwipeGestures(enabled: Boolean, horizontalAction: com.shibma.island.core.SwipeGestureAction) {
        context.islandDataStore.edit { p ->
            p[Keys.SWIPE_DISMISS] = enabled
            p[Keys.HORIZ_SWIPE] = horizontalAction.name
        }
    }

    suspend fun updateAutoHideInPlayer(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.AUTO_HIDE_PLAYER] = enabled }
    }

    suspend fun updateAutoHideLandscape(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.AUTO_HIDE_LANDSCAPE] = enabled }
    }

    suspend fun updateHapticFeedback(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun updateOtpAutoClearSeconds(seconds: Int) {
        context.islandDataStore.edit { it[Keys.OTP_AUTO_CLEAR_SEC] = seconds.coerceIn(0, 180) }
    }

    suspend fun updateStandbyEnabled(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.STANDBY_ENABLED] = enabled }
    }

    suspend fun updateDebugLogging(enabled: Boolean) {
        context.islandDataStore.edit { it[Keys.DEBUG_LOGGING] = enabled }
    }

    suspend fun updateCutoutConfig(config: CutoutConfig) {
        context.islandDataStore.edit { p ->
            p[Keys.CUTOUT_PRESET] = config.preset.name
            p[Keys.CUTOUT_X] = config.offsetXDp
            p[Keys.CUTOUT_Y] = config.offsetYDp
            p[Keys.CUTOUT_W] = config.widthDp
            p[Keys.CUTOUT_H] = config.heightDp
            p[Keys.CUTOUT_CORNER] = config.cornerRadiusDp
            p[Keys.CAMERA_GAP_DP] = config.cameraGapDp
            p[Keys.COMPANION_X] = config.companionXDp
            p[Keys.COMPANION_Y] = config.companionYDp
            p[Keys.ROTATION_DOCK] = config.rotationDockMode.name
        }
    }

    suspend fun updateActivities(activities: EnabledActivities) {
        context.islandDataStore.edit { p ->
            p[Keys.ACT_CALLS] = activities.calls
            p[Keys.ACT_OTP] = activities.otp
            p[Keys.ACT_NOTIFICATIONS] = activities.notifications
            p[Keys.ACT_MEDIA] = activities.mediaLyrics
            p[Keys.ACT_TIMERS] = activities.timersAndProgress
            p[Keys.ACT_CHARGING] = activities.chargingAndBattery
            p[Keys.ACT_BLUETOOTH] = activities.bluetoothAudio
        }
    }

    suspend fun toggleBlockedPackage(pkg: String) {
        context.islandDataStore.edit { p ->
            val current = p[Keys.BLOCKED_NOTIF_PKGS] ?: emptySet()
            p[Keys.BLOCKED_NOTIF_PKGS] = if (pkg in current) current - pkg else current + pkg
        }
    }

    suspend fun resetOnboarding() {
        context.islandDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = false }
    }
}
