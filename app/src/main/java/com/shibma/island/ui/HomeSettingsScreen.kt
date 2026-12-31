package com.shibma.island.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.shibma.island.BuildConfig
import com.shibma.island.IslandApplication
import com.shibma.island.R
import com.shibma.island.core.AppThemeStyle
import com.shibma.island.core.BatteryGuard
import com.shibma.island.core.CutoutPreset
import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.IslandMode
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.LyricDisplayMode
import com.shibma.island.core.LyricPlacement
import com.shibma.island.core.RotationDockMode
import com.shibma.island.core.SwipeGestureAction
import com.shibma.island.core.ThemeStyle
import com.shibma.island.data.IslandPreferences
import com.shibma.island.media.ForegroundAppMonitor
import com.shibma.island.notifications.IslandNotificationListener
import com.shibma.island.overlay.IslandAccessibilityService
import com.shibma.island.overlay.IslandOverlayService
import com.shibma.island.ui.components.LiquidGlassShowcaseCard
import com.shibma.island.ui.components.SlimGlassSlider
import com.shibma.island.ui.components.ThemeSwatchCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DashboardTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    ISLAND("Island", Icons.Rounded.Layers),
    LYRICS("Lyrics", Icons.Rounded.Lyrics),
    ACTIVITIES("Alerts", Icons.Rounded.Notifications),
    PRIVACY("Privacy", Icons.Rounded.PrivacyTip)
}

private val AccentSwatches = listOf(
    0xFF5EEAD4.toInt(), // Aurora Teal
    0xFF38BDF8.toInt(), // Sky Blue
    0xFF30D158.toInt(), // iOS Green
    0xFFFFC83D.toInt(), // Realme Gold
    0xFFFF6900.toInt(), // HyperOS Orange
    0xFFA78BFA.toInt(), // Lavender
    0xFFFB7185.toInt(), // Coral Rose
    0xFFD71921.toInt(), // Nothing Red
    0xFFFFFFFF.toInt()  // Pure White
)

@Composable
fun HomeSettingsScreen(
    settings: IslandSettings,
    preferences: IslandPreferences,
    onStartStopService: (Boolean) -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onImportLrc: () -> Unit,
    onCheckUpdates: () -> Unit,
    onSnapBehindCamera: () -> Unit
) {
    var tab by remember { mutableStateOf(DashboardTab.HOME) }
    val isRunning by IslandOverlayService.isRunning.collectAsState()
    val islandState by IslandOverlayService.islandState.collectAsState()
    val listenerConnected by IslandNotificationListener.isConnected.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var permTick by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 0.dp
            ) {
                DashboardTab.entries.forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { tab = item },
                        icon = { Icon(item.icon, contentDescription = item.label) },
                        label = { Text(item.label, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                DashboardTab.HOME -> HomeTab(
                    settings = settings,
                    isRunning = isRunning,
                    listenerConnected = listenerConnected,
                    suppressionReason = islandState.suppressionReason,
                    permTick = permTick,
                    onStartStopService = onStartStopService,
                    onRequestPostNotifications = onRequestPostNotifications,
                    onRequestBluetooth = onRequestBluetooth,
                    onOpenStandby = { context.startActivity(Intent(context, StandbyLyricsActivity::class.java)) },
                    onThemeClick = { tab = DashboardTab.ISLAND },
                    onAppThemeChange = { scope.launch { preferences.updateAppTheme(it) } },
                    onResetOnboarding = { scope.launch { preferences.resetOnboarding() } }
                )
                DashboardTab.ISLAND -> IslandConfigTab(settings, preferences, onSnapBehindCamera)
                DashboardTab.LYRICS -> LyricsTab(settings, preferences, onImportLrc)
                DashboardTab.ACTIVITIES -> ActivitiesTab(settings, preferences)
                DashboardTab.PRIVACY -> PrivacyAndDiagnosticsTab(
                    settings = settings,
                    activeStateLabel = islandState.active::class.simpleName ?: "Idle",
                    isRunning = isRunning,
                    onCheckUpdates = onCheckUpdates
                )
            }
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun HomeTab(
    settings: IslandSettings,
    isRunning: Boolean,
    listenerConnected: Boolean,
    suppressionReason: String,
    permTick: Int,
    onStartStopService: (Boolean) -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onOpenStandby: () -> Unit,
    onThemeClick: () -> Unit,
    onAppThemeChange: (AppThemeStyle) -> Unit,
    onResetOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val hasOverlay = remember(permTick) { Settings.canDrawOverlays(context) }
    val hasA11y = remember(permTick) { IslandAccessibilityService.isEnabledInSettings(context) }
    val hasNotifAccess = remember(permTick) { IslandNotificationListener.isPermissionGranted(context) }
    val hasPostNotif = remember(permTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }
    val hasBt = remember(permTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }
    val hasUsage = remember(permTick) { ForegroundAppMonitor(context).hasUsageAccess() }
    val ignoringBattery = remember(permTick) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
            ?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_art),
                contentDescription = "Shibma Island",
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Shibma Island", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${settings.themeStyle.displayName} · v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onResetOnboarding) { Text("Setup") }
        }

        // Interactive live optical Liquid Glass preview
        LiquidGlassShowcaseCard(settings = settings)

        // Status Card
        GlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (isRunning) "Overlay Active" else "Overlay Stopped",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    Text(
                        when {
                            !isRunning -> "Tap Start when ready"
                            suppressionReason.isNotBlank() -> "Sleeping: $suppressionReason"
                            listenerConnected -> "${settings.islandMode.displayName} · Ready"
                            else -> "Waiting for Notification Access"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { onStartStopService(!isRunning) },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isRunning) "Stop" else "Start")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenStandby, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("Standby Mode", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onThemeClick, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("12 Themes", fontSize = 12.sp)
                }
            }
        }

        // Separate App UI Theme selector (never affects the Island theme!)
        GlassCard {
            Text("App Theme (Separate from Island)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AppThemeStyle.entries.forEach { t ->
                    FilterChip(
                        selected = settings.appThemeStyle == t,
                        onClick = { onAppThemeChange(t) },
                        label = { Text(t.displayName, fontSize = 11.5.sp) }
                    )
                }
            }
            Text(
                "Changing Island themes in the Island tab only styles the floating pill, lyrics & standby screen — never this app.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Test Triggers (2 neat rows — zero clipping!)
        GlassCard {
            Text("Live Test Triggers", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewChip("Lyrics", Modifier.weight(1f)) { IslandOverlayService.preview(context, "lyrics") }
                PreviewChip("OTP", Modifier.weight(1f)) { IslandOverlayService.preview(context, "otp") }
                PreviewChip("Alert", Modifier.weight(1f)) { IslandOverlayService.preview(context, "notification") }
                PreviewChip("Call", Modifier.weight(1f)) { IslandOverlayService.preview(context, "call") }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PreviewChip("Charging", Modifier.weight(1f)) { IslandOverlayService.preview(context, "charging") }
                PreviewChip("Bluetooth", Modifier.weight(1f)) { IslandOverlayService.preview(context, "bluetooth") }
                PreviewChip("Timer", Modifier.weight(1f)) { IslandOverlayService.preview(context, "timer") }
            }
        }

        // Permissions Checklist
        GlassCard {
            Text("Permissions Readiness", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            PermissionRow("Display over other apps", "Required for standard Companion & Full Island", hasOverlay) {
                runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
            }
            PermissionRow("Above status bar (optional)", "Accessibility overlay — zero screen reading; stops OriginOS icons bleeding over Full Island", hasA11y) {
                runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
            PermissionRow("Notification access", "Media sessions, OTP copy, quick-reply & calls", hasNotifAccess) {
                runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
            PermissionRow("Post notifications", "Low-priority foreground service status", hasPostNotif) {
                onRequestPostNotifications()
            }
            PermissionRow("Bluetooth connect (optional)", "Earbud name & battery banners", hasBt) {
                onRequestBluetooth()
            }
            PermissionRow("Usage access (optional)", "Auto-hide inside active music player", hasUsage) {
                runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            }
            PermissionRow("Ignore battery optimization (optional)", "Stops aggressive OEM background kills", ignoringBattery) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
                    )
                }
            }
        }
    }
}

@Composable
private fun IslandConfigTab(
    settings: IslandSettings,
    preferences: IslandPreferences,
    onSnapBehindCamera: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val cfg = settings.cutoutConfig

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Island, Glass & Themes", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        // Live Optical Refraction Stage
        LiquidGlassShowcaseCard(settings = settings)

        // Theme Gallery (12 themes incl. iOS, Vivo/iQOO, Realme, Redmi, Samsung, Nothing, Solid Black, Glass)
        GlassCard {
            Text("Theme Gallery", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            Text(
                "Inspired by iOS Dynamic Island, iOS 26 Liquid Glass, OriginOS, Realme, HyperOS, One UI & Nothing.",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ThemeStyle.entries.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { theme ->
                        ThemeSwatchCard(
                            theme = theme,
                            selected = settings.themeStyle == theme,
                            customAccentArgb = settings.customAccentArgb,
                            onClick = { scope.launch { preferences.updateTheme(theme) } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        // Optical Liquid Glass & Color Controls (Apple iOS 26 aesthetic + BitChord toggles — zero screen recording!)
        GlassCard {
            val gOpts = settings.glassOptions
            Text("Apple Liquid Glass & Reflections", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            Text(
                "Zero screen capture, zero whole-screen blur — crisp frosted optical capsule with live tilt-driven specular highlights.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SwitchRow("Gyro / tilt specular reflection", "Highlights glide across curved glass as you tilt your phone", settings.gyroTiltReflection) {
                scope.launch { preferences.updateGyroTilt(it) }
            }
            SwitchRow("Enable Liquid Glass shader", "Master toggle for optical capsule surface", gOpts.enabled) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(enabled = it)) }
            }
            SwitchRow("Directional rim reflection", "BitChord dual opposite-bevel catch-light", gOpts.directionalReflection) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(directionalReflection = it)) }
            }
            SwitchRow("Ambient edge reflection", "Top-left skylight catch-light rim", gOpts.ambientReflection) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(ambientReflection = it)) }
            }
            SwitchRow("7-band prism dispersion", "BitChord / Kyant0 spectral corner rainbow", gOpts.prismDispersion) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(prismDispersion = it)) }
            }
            SwitchRow("Specular caustic sweep", "Gentle animated sheen across top bezel", gOpts.causticSweep) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(causticSweep = it)) }
            }
            SwitchRow("Tap liquid ripple", "Fluid wave when tapping the glass capsule", gOpts.tapRipple) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(tapRipple = it)) }
            }
            SwitchRow("Glass performance mode", "Static shader for max battery & 120Hz", gOpts.performanceMode) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(performanceMode = it)) }
            }
            SlimGlassSlider(
                label = "Reflection Angle",
                value = Math.toDegrees(gOpts.reflectionAngleRad.toDouble()).toFloat(),
                range = 0f..180f,
                valueText = "${Math.toDegrees(gOpts.reflectionAngleRad.toDouble()).toInt()}°",
                step = 5f
            ) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(reflectionAngleRad = Math.toRadians(it.toDouble()).toFloat())) }
            }
            SlimGlassSlider(
                label = "Reflection Falloff (Sharpness)",
                value = gOpts.reflectionFalloff,
                range = 0.8f..4.2f,
                valueText = "${"%.1f".format(gOpts.reflectionFalloff)}",
                step = 0.1f
            ) {
                scope.launch { preferences.updateGlassOptions(gOpts.copy(reflectionFalloff = it)) }
            }
            SlimGlassSlider(
                label = "Preview Refraction / Rim Bend",
                value = settings.glassRefraction,
                range = 0f..1.8f,
                valueText = "${"%.2f".format(settings.glassRefraction)}x",
                step = 0.05f
            ) {
                scope.launch { preferences.updateGlassOptics(settings.glassOpacity, it, settings.glassBlurRadius) }
            }
            SlimGlassSlider(
                label = "Glass Opacity (Clear → Solid)",
                value = settings.glassOpacity,
                range = 0.25f..1f,
                valueText = "${(settings.glassOpacity * 100).toInt()}%",
                step = 0.02f
            ) {
                scope.launch { preferences.updateGlassOptics(it, settings.glassRefraction, settings.glassBlurRadius) }
            }
            Text(
                "Live overlay uses crisp optical glass without FLAG_BLUR_BEHIND so your underlying screen is never blurred.",
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (settings.themeStyle == ThemeStyle.CUSTOM_SOLID_COLOR) {
                Text("Custom Accent Color", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AccentSwatches.forEach { argb ->
                        val active = settings.customAccentArgb == argb
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (active) 2.5.dp else 0.75.dp,
                                    color = if (active) MaterialTheme.colorScheme.onBackground else Color(0x44FFFFFF),
                                    shape = CircleShape
                                )
                                .clickable { scope.launch { preferences.updateCustomAccent(argb) } }
                        )
                    }
                }
            }
        }

        // Mode & Camera Auto-Calibration
        GlassCard {
            Text("Mode & Camera Auto-Calibration", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IslandMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.islandMode == mode,
                        onClick = { scope.launch { preferences.updateMode(mode) } },
                        label = { Text(mode.displayName, fontSize = 12.sp) }
                    )
                }
            }
            Button(
                onClick = {
                    scope.launch {
                        val resetCfg = if (settings.islandMode == IslandMode.COMPANION) {
                            cfg.copy(companionXDp = 0f, companionYDp = 46f)
                        } else {
                            cfg.copy(preset = CutoutPreset.AUTO_DETECT, offsetXDp = 0f, offsetYDp = 0f)
                        }
                        preferences.updateCutoutConfig(resetCfg)
                        onSnapBehindCamera()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.CenterFocusStrong, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (settings.islandMode == IslandMode.COMPANION) "Center Below Native Island" else "Auto-Center Behind Camera")
            }
            Text(
                "Tip for OriginOS / Android 16: the OS draws status bar icons above overlay windows. Companion Mode docks cleanly right below your native Origin Island with zero overlap!",
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (settings.islandMode == IslandMode.COMPANION) {
                SwitchRow(
                    "Center Companion alerts over camera",
                    "Centers OTP, Quick-Reply, Calls, Charging, Bluetooth & Timers over the camera while keeping Lyrics clear below the native OS island",
                    settings.companionCenteredOverCamera
                ) {
                    scope.launch { preferences.updateCompanionCentered(it) }
                }
                SwitchRow(
                    "Hide duplicate song info (Lyrics Only)",
                    "Removes the extra song-title pill between your native OS island and floating lyrics",
                    settings.hideDuplicateSongInfo
                ) {
                    scope.launch { preferences.updateMediaDisplayOptions(it, settings.showLyricAlbumArt, settings.showLyricSoundwave) }
                }
                SwitchRow(
                    "Split content around camera",
                    "Automatically moves icons & text to left/right of the physical camera whenever centered alerts sit over the punch-hole",
                    settings.splitAroundCamera
                ) {
                    scope.launch { preferences.updateSplitCamera(it) }
                }
                if (!settings.companionCenteredOverCamera) {
                    SlimGlassSlider("Horizontal Offset X", cfg.companionXDp, -150f..150f, "${cfg.companionXDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(companionXDp = it)) }
                    }
                    SlimGlassSlider("Vertical Dock Y", cfg.companionYDp, 0f..400f, "${cfg.companionYDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(companionYDp = it)) }
                    }
                } else {
                    SlimGlassSlider("Fine Offset Y", cfg.offsetYDp, -20f..100f, "${cfg.offsetYDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(offsetYDp = it)) }
                    }
                    SlimGlassSlider("Camera Punch-Hole Gap", cfg.cameraGapDp, 28f..96f, "${cfg.cameraGapDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(cameraGapDp = it)) }
                    }
                }
            } else {
                Text("Hardware Cutout Preset", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CutoutPreset.entries.forEach { p ->
                        FilterChip(
                            selected = cfg.preset == p,
                            onClick = { scope.launch { preferences.updateCutoutConfig(cfg.copy(preset = p)) } },
                            label = { Text(p.displayName, fontSize = 11.sp) }
                        )
                    }
                }
                SlimGlassSlider("Fine Offset X", cfg.offsetXDp, -120f..120f, "${cfg.offsetXDp.toInt()} dp") {
                    scope.launch { preferences.updateCutoutConfig(cfg.copy(offsetXDp = it)) }
                }
                SlimGlassSlider("Fine Offset Y", cfg.offsetYDp, -20f..100f, "${cfg.offsetYDp.toInt()} dp") {
                    scope.launch { preferences.updateCutoutConfig(cfg.copy(offsetYDp = it)) }
                }
                SlimGlassSlider("Camera Punch-Hole Gap", cfg.cameraGapDp, 28f..96f, "${cfg.cameraGapDp.toInt()} dp") {
                    scope.launch { preferences.updateCutoutConfig(cfg.copy(cameraGapDp = it)) }
                }
                SwitchRow("Split content around camera", "Keeps icons on left & right of punch-hole so nothing hides behind it", settings.splitAroundCamera) {
                    scope.launch { preferences.updateSplitCamera(it) }
                }
                SwitchRow("Lyrics strip below camera", "Shows full readable lyric line cleanly beneath the punch-hole", settings.showLyricsUnderCamera) {
                    scope.launch { preferences.updateLyricsUnderCamera(it) }
                }
            }
            SwitchRow("Show lyrics in Companion Mode", "Disable to show clean track title only (saves battery)", settings.showLyricsInCompanion) {
                scope.launch { preferences.updateLyricsForMode(IslandMode.COMPANION, it) }
            }
            SwitchRow("Show lyrics in Full Island Mode", "Disable to hide lyrics strip & box (also toggleable directly on the island)", settings.showLyricsInFullMode) {
                scope.launch { preferences.updateLyricsForMode(IslandMode.FULL_ISLAND, it) }
            }
            SwitchRow("Keep clear of status bar", "Stops status bar icons from appearing on the island when Accessibility overlay is off", settings.keepClearOfStatusBar) {
                scope.launch { preferences.updateKeepClearOfStatusBar(it) }
            }
            SlimGlassSlider("Corner Radius", cfg.cornerRadiusDp, 10f..36f, "${cfg.cornerRadiusDp.toInt()} dp") {
                scope.launch { preferences.updateCutoutConfig(cfg.copy(cornerRadiusDp = it)) }
            }
            SlimGlassSlider("Height", cfg.heightDp, 28f..56f, "${cfg.heightDp.toInt()} dp") {
                scope.launch { preferences.updateCutoutConfig(cfg.copy(heightDp = it)) }
            }
        }

        // Gestures card
        GlassCard {
            Text("Swipe & Hide Gestures", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            SwitchRow("Swipe up to collapse or hide", "Quick upward flick collapses expanded card or tucks pill into camera", settings.swipeToDismissEnabled) {
                scope.launch { preferences.updateSwipeGestures(it, settings.horizontalSwipeAction) }
            }
            Text("Horizontal swipe (left / right)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SwipeGestureAction.entries.forEach { act ->
                    FilterChip(
                        selected = settings.horizontalSwipeAction == act,
                        onClick = { scope.launch { preferences.updateSwipeGestures(settings.swipeToDismissEnabled, act) } },
                        label = { Text(act.displayName, fontSize = 11.5.sp) }
                    )
                }
            }
            Text(settings.horizontalSwipeAction.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // Behavior & Battery
        GlassCard {
            Text("Inactivity, 120Hz & Battery", fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            SwitchRow("Prefer 120Hz refresh rate", "Requests highest display mode for butter-smooth morphs", settings.highRefresh120Hz) {
                scope.launch { preferences.updateBehaviorTimers(settings.autoCollapseSeconds, settings.pauseAutoHideSeconds, it) }
            }
            SlimGlassSlider(
                label = "Auto-collapse expanded card",
                value = settings.autoCollapseSeconds.toFloat(),
                range = 0f..30f,
                valueText = if (settings.autoCollapseSeconds == 0) "Off" else "${settings.autoCollapseSeconds}s",
                step = 1f
            ) {
                scope.launch { preferences.updateBehaviorTimers(it.toInt(), settings.pauseAutoHideSeconds, settings.highRefresh120Hz) }
            }
            SlimGlassSlider(
                label = "Auto-hide paused music",
                value = settings.pauseAutoHideSeconds.toFloat(),
                range = 0f..60f,
                valueText = if (settings.pauseAutoHideSeconds == 0) "Never" else "${settings.pauseAutoHideSeconds}s",
                step = 5f
            ) {
                scope.launch { preferences.updateBehaviorTimers(settings.autoCollapseSeconds, it.toInt(), settings.highRefresh120Hz) }
            }
            SwitchRow("Lock position", "Prevent accidental dragging", settings.positionLocked) {
                scope.launch { preferences.updatePositionLocked(it) }
            }
            SwitchRow("Ghost touch (click-through)", "Touches pass straight through collapsed pill", settings.ghostTouchClickThrough) {
                scope.launch { preferences.updateGhostTouch(it) }
            }
            SwitchRow("Auto-hide in fullscreen landscape", "Zero distraction in games & videos", settings.autoHideFullscreenLandscape) {
                scope.launch { preferences.updateAutoHideLandscape(it) }
            }
            SwitchRow("Auto-hide inside active music player", "Requires optional Usage Access", settings.autoHideInPlayer) {
                scope.launch { preferences.updateAutoHideInPlayer(it) }
            }
            SwitchRow("Haptic feedback", "Subtle pulse on expand, tap & OTP copy", settings.hapticFeedback) {
                scope.launch { preferences.updateHapticFeedback(it) }
            }
            Text("Rotation Docking", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RotationDockMode.entries.forEach { dock ->
                FilterChip(
                    selected = cfg.rotationDockMode == dock,
                    onClick = { scope.launch { preferences.updateCutoutConfig(cfg.copy(rotationDockMode = dock)) } },
                    label = { Text(dock.displayName, fontSize = 12.sp) }
                )
            }
        }
    }
}

@Composable
private fun LyricsTab(
    settings: IslandSettings,
    preferences: IslandPreferences,
    onImportLrc: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var cacheCount by remember { mutableIntStateOf(0) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    val offsetsCount = remember(cacheCount) { IslandApplication.instance.offsetStore.allOffsets().size }

    LaunchedEffect(Unit) {
        cacheCount = IslandApplication.instance.lyricsCache.count()
        cacheBytes = IslandApplication.instance.lyricsCache.sizeBytes()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Synced Lyrics Engine", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        GlassCard {
            Text("Lyric Placement & Word-Sync", fontWeight = FontWeight.SemiBold)
            Text("Placement (non-blocking options)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricPlacement.entries.forEach { place ->
                    FilterChip(
                        selected = settings.lyricPlacement == place,
                        onClick = { scope.launch { preferences.updateLyricPresentation(place, settings.lyricDisplayMode, settings.lyricLeadOffsetMs) } },
                        label = { Text(place.displayName, fontSize = 11.5.sp) }
                    )
                }
            }
            Text(
                "${settings.lyricPlacement.subtitle}\nTip: On OriginOS or other expanding native islands, swipe the floating lyrics pill up/sideways to hide it temporarily, or choose Below OS Card / Bottom Pill / Above Home Bar.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (settings.lyricPlacement == LyricPlacement.CUSTOM_XY) {
                SlimGlassSlider(
                    label = "Lyrics X Offset",
                    value = settings.lyricCustomXDp,
                    range = -160f..160f,
                    valueText = "${settings.lyricCustomXDp.toInt()} dp",
                    step = 4f
                ) {
                    scope.launch { preferences.updateLyricPositionXY(it, settings.lyricCustomYDp) }
                }
                SlimGlassSlider(
                    label = "Lyrics Y Position",
                    value = settings.lyricCustomYDp,
                    range = 0f..720f,
                    valueText = "${settings.lyricCustomYDp.toInt()} dp",
                    step = 4f
                ) {
                    scope.launch { preferences.updateLyricPositionXY(settings.lyricCustomXDp, it) }
                }
            }
            Text("Display Style", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricDisplayMode.entries.forEach { dm ->
                    FilterChip(
                        selected = settings.lyricDisplayMode == dm,
                        onClick = { scope.launch { preferences.updateLyricPresentation(settings.lyricPlacement, dm, settings.lyricLeadOffsetMs) } },
                        label = { Text(dm.displayName, fontSize = 11.5.sp) }
                    )
                }
            }
            Text(settings.lyricDisplayMode.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SlimGlassSlider(
                label = "Lyric Lead Time (+ = earlier)",
                value = settings.lyricLeadOffsetMs.toFloat(),
                range = -1500f..1500f,
                valueText = "${if (settings.lyricLeadOffsetMs > 0) "+" else ""}${settings.lyricLeadOffsetMs} ms",
                step = 50f
            ) {
                scope.launch { preferences.updateLyricPresentation(settings.lyricPlacement, settings.lyricDisplayMode, it.toLong()) }
            }
        }

        GlassCard {
            Text("Companion & Duplicate Info", fontWeight = FontWeight.SemiBold)
            SwitchRow(
                "Hide duplicate song info (Lyrics Only)",
                "Hides the extra Companion music pill when your native OS island already shows the song — keeps only floating synced lyrics",
                settings.hideDuplicateSongInfo
            ) {
                scope.launch { preferences.updateMediaDisplayOptions(it, settings.showLyricAlbumArt, settings.showLyricSoundwave) }
            }
            SwitchRow(
                "Show album art on lyrics pill",
                "Turn off for minimal text-only floating lyrics",
                settings.showLyricAlbumArt
            ) {
                scope.launch { preferences.updateMediaDisplayOptions(settings.hideDuplicateSongInfo, it, settings.showLyricSoundwave) }
            }
            SwitchRow(
                "Show soundwave on lyrics pill",
                "Animated equalizer bars next to the synced lyric line",
                settings.showLyricSoundwave
            ) {
                scope.launch { preferences.updateMediaDisplayOptions(settings.hideDuplicateSongInfo, settings.showLyricAlbumArt, it) }
            }
        }

        GlassCard {
            Text("Per-Mode Lyrics Control", fontWeight = FontWeight.SemiBold)
            SwitchRow("Lyrics in Companion Mode", "Turn off for compact title-only pill & zero lyrics fetches", settings.showLyricsInCompanion) {
                scope.launch { preferences.updateLyricsForMode(IslandMode.COMPANION, it) }
            }
            SwitchRow("Lyrics in Full Island Mode", "Turn off for minimal camera pill & media controls only", settings.showLyricsInFullMode) {
                scope.launch { preferences.updateLyricsForMode(IslandMode.FULL_ISLAND, it) }
            }
            Text(
                "Tip: You can also tap the music-lines icon directly inside the expanded island card to turn lyrics ON or OFF instantly.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        GlassCard {
            SwitchRow("Offline-Only mode", "Blocks all network calls; uses local cache & imported .lrc files only", settings.offlineOnly) {
                scope.launch { preferences.updateOfflineOnly(it) }
            }
            SwitchRow("Parallel fallback sources", "Tries NetEase & KuGou if LRCLIB misses", settings.lyricsFallbackSources) {
                scope.launch { preferences.updateLyricsFallback(it) }
            }
            SwitchRow("Dynamic album-art tint", "Tints capsule & expanded card from album art", settings.showExpandedAlbumTint) {
                scope.launch { preferences.updateExpandedAlbumTint(it) }
            }
            SwitchRow("Desk / Standby mode", "Full-screen OLED clock & ambient lyrics", settings.standbyModeEnabled) {
                scope.launch { preferences.updateStandbyEnabled(it) }
            }
        }

        GlassCard {
            Text("Offline Cache & Import", fontWeight = FontWeight.SemiBold)
            Text(
                "$cacheCount cached tracks (${cacheBytes / 1024} KB) · $offsetsCount saved song offsets",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onImportLrc, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("Import .lrc/.txt", fontSize = 12.5.sp)
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            IslandApplication.instance.lyricsCache.clear()
                            cacheCount = 0
                            cacheBytes = 0L
                            Toast.makeText(context, "Offline cache cleared", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Clear Cache", fontSize = 12.5.sp)
                }
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        IslandApplication.instance.offsetStore.clearAll()
                        Toast.makeText(context, "Per-song sync offsets reset", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Reset Per-Song Timing Offsets", fontSize = 12.sp)
            }
        }
    }
}

private data class AppEntry(val packageName: String, val label: String, val icon: Bitmap?)

@Composable
private fun ActivitiesTab(settings: IslandSettings, preferences: IslandPreferences) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val act = settings.enabledActivities
    var showAppPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Activities & Alerts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        GlassCard {
            SwitchRow("Media & synced lyrics", "Any Android MediaSession player", act.mediaLyrics) {
                scope.launch { preferences.updateActivities(act.copy(mediaLyrics = it)) }
            }
            SwitchRow("Calls", "Incoming/ongoing Answer, Decline, Mute & Speaker", act.calls) {
                scope.launch { preferences.updateActivities(act.copy(calls = it)) }
            }
            SwitchRow("1-tap OTP / 2FA copy", "Detects verification codes cleanly", act.otp) {
                scope.launch { preferences.updateActivities(act.copy(otp = it)) }
            }
            SlimGlassSlider(
                label = "OTP clipboard auto-clear",
                value = settings.otpAutoClearSeconds.toFloat(),
                range = 0f..120f,
                valueText = if (settings.otpAutoClearSeconds == 0) "Off" else "${settings.otpAutoClearSeconds}s",
                step = 5f
            ) {
                scope.launch { preferences.updateOtpAutoClearSeconds(it.toInt()) }
            }
            SwitchRow("Notifications & quick-reply", "Inline reply + action buttons", act.notifications) {
                scope.launch { preferences.updateActivities(act.copy(notifications = it)) }
            }
            SwitchRow("Timers & progress bars", "Clock timers, downloads & deliveries", act.timersAndProgress) {
                scope.launch { preferences.updateActivities(act.copy(timersAndProgress = it)) }
            }
            SwitchRow("Charging & low battery", "Wattage banner + 20% / 10% alerts", act.chargingAndBattery) {
                scope.launch { preferences.updateActivities(act.copy(chargingAndBattery = it)) }
            }
            SwitchRow("Bluetooth audio banners", "Device name & battery % when reported", act.bluetoothAudio) {
                scope.launch { preferences.updateActivities(act.copy(bluetoothAudio = it)) }
            }
        }

        GlassCard {
            Text("Per-App Notification Filter", fontWeight = FontWeight.SemiBold)
            Text(
                "${settings.blockedNotificationPackages.size} apps muted from Shibma Island",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = { showAppPicker = true }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text("Choose Allowed / Muted Apps")
            }
        }
    }

    if (showAppPicker) {
        var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
        LaunchedEffect(Unit) {
            apps = withContext(Dispatchers.IO) {
                val pm = context.packageManager
                val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                pm.queryIntentActivities(intent, 0)
                    .mapNotNull { ri ->
                        val pkg = ri.activityInfo.packageName
                        if (pkg == context.packageName) return@mapNotNull null
                        val label = ri.loadLabel(pm).toString()
                        val bmp = runCatching { drawableToBitmap(ri.loadIcon(pm)) }.getOrNull()
                        AppEntry(pkg, label, bmp)
                    }
                    .distinctBy { it.packageName }
                    .sortedBy { it.label.lowercase(Locale.ROOT) }
            }
        }

        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Notification Apps") },
            text = {
                LazyColumn(modifier = Modifier.height(360.dp)) {
                    items(apps, key = { it.packageName }) { app ->
                        val allowed = app.packageName !in settings.blockedNotificationPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { scope.launch { preferences.toggleBlockedPackage(app.packageName) } }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (app.icon != null) {
                                Image(bitmap = app.icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(30.dp).clip(CircleShape))
                            } else {
                                Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(checked = allowed, onCheckedChange = { scope.launch { preferences.toggleBlockedPackage(app.packageName) } })
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppPicker = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun PrivacyAndDiagnosticsTab(
    settings: IslandSettings,
    activeStateLabel: String,
    isRunning: Boolean,
    onCheckUpdates: () -> Unit
) {
    val context = LocalContext.current
    val logs by DiagnosticsLog.entries.collectAsState()
    val powerSave = BatteryGuard.isPowerSaveMode(context)
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Privacy & Diagnostics", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary)
                Text("Privacy Guarantee", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            Text(
                "• INTERNET is used ONLY to fetch synced lyrics from public APIs (LRCLIB, optional NetEase/KuGou).\n" +
                    "• Optional AccessibilityService has canRetrieveWindowContent=\"false\" and an empty event handler — strictly places the island above the status bar with zero screen reading.\n" +
                    "• Zero screen recording or MediaProjection permissions — your screen pixels are never captured.\n" +
                    "• Enable Offline-Only mode in Lyrics to block all network calls completely.\n" +
                    "• Zero accounts, zero analytics, zero ads, zero telemetry, zero cloud sync.\n" +
                    "• OTP codes & notifications are processed strictly on-device in memory.",
                fontSize = 12.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            OutlinedButton(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Check for updates on GitHub")
            }
        }

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.BatterySaver, null, tint = MaterialTheme.colorScheme.primary)
                Text("Diagnostics & Battery Guard", fontWeight = FontWeight.SemiBold)
            }
            Text("Service: $isRunning · State: $activeStateLabel · API ${Build.VERSION.SDK_INT}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("AGSL Optical Glass: ${Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU} · Cross-Window Blur: ${Build.VERSION.SDK_INT >= Build.VERSION_CODES.S}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Power-save: $powerSave · Offline-Only: ${settings.offlineOnly}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        GlassCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("In-Memory Event Log (${logs.size})", fontWeight = FontWeight.SemiBold)
                Row {
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("ShibmaIslandLog", DiagnosticsLog.exportText()))
                        Toast.makeText(context, "Log copied", Toast.LENGTH_SHORT).show()
                    }) { Text("Copy") }
                    TextButton(onClick = { DiagnosticsLog.clear() }) { Text("Clear") }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (logs.isEmpty()) {
                    Text("No events recorded yet.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    logs.forEach { entry ->
                        Text(
                            "${timeFmt.format(Date(entry.timestampMs))} [${entry.tag}] ${entry.message}",
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(0.6.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun PreviewChip(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
        modifier = modifier.height(34.dp)
    ) {
        Text(label, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun PermissionRow(title: String, subtitle: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = null,
            tint = if (granted) Color(0xFF34D399) else Color(0xFFFBBF24),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            if (granted) "Ready" else "Grant",
            fontSize = 12.sp,
            color = if (granted) Color(0xFF34D399) else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return Bitmap.createScaledBitmap(drawable.bitmap, 72, 72, true)
    }
    val bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bmp
}
