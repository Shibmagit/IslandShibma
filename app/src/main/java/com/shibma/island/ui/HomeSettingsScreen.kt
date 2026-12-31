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
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.material3.Slider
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
import com.shibma.island.core.BatteryGuard
import com.shibma.island.core.CutoutPreset
import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.IslandMode
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.RotationDockMode
import com.shibma.island.core.ThemeStyle
import com.shibma.island.data.IslandPreferences
import com.shibma.island.media.ForegroundAppMonitor
import com.shibma.island.notifications.IslandNotificationListener
import com.shibma.island.overlay.IslandOverlayService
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

@Composable
fun HomeSettingsScreen(
    settings: IslandSettings,
    preferences: IslandPreferences,
    onStartStopService: (Boolean) -> Unit,
    onRequestPostNotifications: () -> Unit,
    onRequestBluetooth: () -> Unit,
    onImportLrc: () -> Unit,
    onCheckUpdates: () -> Unit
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
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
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
                    onThemeChange = { scope.launch { preferences.updateTheme(it) } },
                    onResetOnboarding = { scope.launch { preferences.resetOnboarding() } }
                )
                DashboardTab.ISLAND -> IslandConfigTab(settings, preferences)
                DashboardTab.LYRICS -> LyricsTab(settings, preferences, onImportLrc)
                DashboardTab.ACTIVITIES -> ActivitiesTab(settings, preferences)
                DashboardTab.PRIVACY -> PrivacyAndDiagnosticsTab(
                    settings = settings,
                    preferences = preferences,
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
    onThemeChange: (ThemeStyle) -> Unit,
    onResetOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val hasOverlay = remember(permTick) { Settings.canDrawOverlays(context) }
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
        // Header
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_art),
                contentDescription = "Shibma Island",
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("Shibma Island", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${settings.islandMode.displayName} • v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onResetOnboarding) { Text("Setup") }
        }

        // Main Status Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            if (isRunning) "Overlay Active" else "Overlay Stopped",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            when {
                                !isRunning -> "Tap Start when ready"
                                suppressionReason.isNotBlank() -> "Sleeping: $suppressionReason"
                                listenerConnected -> "Listening for media, calls & alerts"
                                else -> "Waiting for Notification Access"
                            },
                            fontSize = 12.5.sp,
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
                    OutlinedButton(onClick = onOpenStandby, modifier = Modifier.weight(1f)) {
                        Text("Standby Mode", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { IslandOverlayService.preview(context, "lyrics") },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Live Preview", fontSize = 12.sp)
                    }
                }
            }
        }

        // Live Preview Triggers
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Test Triggers", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewChip("Lyrics") { IslandOverlayService.preview(context, "lyrics") }
                    PreviewChip("OTP") { IslandOverlayService.preview(context, "otp") }
                    PreviewChip("Alert") { IslandOverlayService.preview(context, "notification") }
                    PreviewChip("Call") { IslandOverlayService.preview(context, "call") }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewChip("Charging") { IslandOverlayService.preview(context, "charging") }
                    PreviewChip("Bluetooth") { IslandOverlayService.preview(context, "bluetooth") }
                    PreviewChip("Timer") { IslandOverlayService.preview(context, "timer") }
                }
            }
        }

        // Theme Switcher
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Theme", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeStyle.entries.forEach { t ->
                        FilterChip(
                            selected = settings.themeStyle == t,
                            onClick = { onThemeChange(t) },
                            label = {
                                Text(
                                    when (t) {
                                        ThemeStyle.LIQUID_GLASS_DARK -> "Glass Dark"
                                        ThemeStyle.LIQUID_GLASS_LIGHT -> "Glass Light"
                                        ThemeStyle.MATERIAL_YOU -> "Material You"
                                    },
                                    fontSize = 11.5.sp
                                )
                            }
                        )
                    }
                }
            }
        }

        // Permissions Checklist
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Permissions Readiness", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                PermissionRow("Display over other apps", "Required for Companion & Full Island", hasOverlay) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }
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
}

@Composable
private fun IslandConfigTab(settings: IslandSettings, preferences: IslandPreferences) {
    val scope = rememberCoroutineScope()
    val cfg = settings.cutoutConfig

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Dual Mode & Cutout Calibration", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Island Mode", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IslandMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.islandMode == mode,
                            onClick = { scope.launch { preferences.updateMode(mode) } },
                            label = { Text(mode.displayName) }
                        )
                    }
                }
                Text(settings.islandMode.subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Position & Shape", fontWeight = FontWeight.SemiBold)
                if (settings.islandMode == IslandMode.COMPANION) {
                    LabeledSlider("Horizontal Offset X", cfg.companionXDp, -150f..150f, "${cfg.companionXDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(companionXDp = it)) }
                    }
                    LabeledSlider("Vertical Dock Y", cfg.companionYDp, 0f..400f, "${cfg.companionYDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(companionYDp = it)) }
                    }
                } else {
                    Text("Cutout Preset", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        CutoutPreset.entries.take(3).forEach { p ->
                            FilterChip(
                                selected = cfg.preset == p,
                                onClick = { scope.launch { preferences.updateCutoutConfig(cfg.copy(preset = p)) } },
                                label = { Text(p.displayName.substringBefore(" "), fontSize = 11.sp) }
                            )
                        }
                    }
                    LabeledSlider("Offset X", cfg.offsetXDp, -120f..120f, "${cfg.offsetXDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(offsetXDp = it)) }
                    }
                    LabeledSlider("Offset Y", cfg.offsetYDp, -10f..120f, "${cfg.offsetYDp.toInt()} dp") {
                        scope.launch { preferences.updateCutoutConfig(cfg.copy(offsetYDp = it)) }
                    }
                }
                LabeledSlider("Width", cfg.widthDp, 100f..320f, "${cfg.widthDp.toInt()} dp") {
                    scope.launch { preferences.updateCutoutConfig(cfg.copy(widthDp = it)) }
                }
                LabeledSlider("Height", cfg.heightDp, 28f..56f, "${cfg.heightDp.toInt()} dp") {
                    scope.launch { preferences.updateCutoutConfig(cfg.copy(heightDp = it)) }
                }
                LabeledSlider("Corner Radius", cfg.cornerRadiusDp, 10f..36f, "${cfg.cornerRadiusDp.toInt()} dp") {
                    scope.launch { preferences.updateCutoutConfig(cfg.copy(cornerRadiusDp = it)) }
                }
            }
        }

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Behavior & Battery", fontWeight = FontWeight.SemiBold)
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
                Spacer(Modifier.height(4.dp))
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

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        }

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Offline Cache & Import", fontWeight = FontWeight.SemiBold)
                Text(
                    "$cacheCount cached tracks (${cacheBytes / 1024} KB) • $offsetsCount saved song offsets",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onImportLrc, modifier = Modifier.weight(1f)) {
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
                        modifier = Modifier.weight(1f)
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset Per-Song Timing Offsets", fontSize = 12.sp)
                }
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

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SwitchRow("Media & synced lyrics", "Any Android MediaSession player", act.mediaLyrics) {
                    scope.launch { preferences.updateActivities(act.copy(mediaLyrics = it)) }
                }
                SwitchRow("Calls", "Incoming/ongoing Answer, Decline, Mute & Speaker", act.calls) {
                    scope.launch { preferences.updateActivities(act.copy(calls = it)) }
                }
                SwitchRow("1-tap OTP / 2FA copy", "Detects verification codes cleanly", act.otp) {
                    scope.launch { preferences.updateActivities(act.copy(otp = it)) }
                }
                LabeledSlider(
                    "OTP clipboard auto-clear",
                    settings.otpAutoClearSeconds.toFloat(),
                    0f..120f,
                    if (settings.otpAutoClearSeconds == 0) "Off" else "${settings.otpAutoClearSeconds}s"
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
        }

        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Per-App Notification Filter", fontWeight = FontWeight.SemiBold)
                Text(
                    "${settings.blockedNotificationPackages.size} apps muted from Shibma Island",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = { showAppPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Choose Allowed / Muted Apps")
                }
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
                                Image(
                                    bitmap = app.icon.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.size(30.dp).clip(CircleShape)
                                )
                            } else {
                                Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Checkbox(
                                checked = allowed,
                                onCheckedChange = { scope.launch { preferences.toggleBlockedPackage(app.packageName) } }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun PrivacyAndDiagnosticsTab(
    settings: IslandSettings,
    preferences: IslandPreferences,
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

        // Privacy Promise Card
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Shield, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Privacy Guarantee", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text(
                    "• INTERNET is used ONLY to fetch synced lyrics from public APIs (LRCLIB, optional NetEase/KuGou).\n" +
                        "• Enable Offline-Only mode in Lyrics to block all network calls completely.\n" +
                        "• Zero accounts, zero analytics, zero ads, zero telemetry, zero cloud sync.\n" +
                        "• OTP codes & notifications are processed strictly on-device in memory.",
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                OutlinedButton(onClick = onCheckUpdates, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Check for updates on GitHub")
                }
            }
        }

        // Battery & Runtime Snapshot
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.BatterySaver, null, tint = MaterialTheme.colorScheme.primary)
                    Text("Diagnostics & Battery Guard", fontWeight = FontWeight.SemiBold)
                }
                Text("Service running: $isRunning • Active state: $activeStateLabel", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Power-save mode: $powerSave • Idle overlay detachment: Enabled", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Offline-Only: ${settings.offlineOnly} • Mode: ${settings.islandMode.displayName}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // In-Memory Event Log
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        .clip(RoundedCornerShape(10.dp))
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
}

@Composable
private fun PreviewChip(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
        modifier = Modifier.height(34.dp)
    ) {
        Text(label, fontSize = 11.5.sp, maxLines = 1)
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

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Text(valueText, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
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
