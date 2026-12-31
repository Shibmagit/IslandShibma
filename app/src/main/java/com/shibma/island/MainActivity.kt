package com.shibma.island

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowInsets
import android.widget.Toast
import androidx.core.view.ViewCompat
import com.shibma.island.system.CutoutMath
import com.shibma.island.system.CutoutRect
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.shibma.island.core.DiagnosticsLog
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.ThemeStyle
import com.shibma.island.lyrics.LrcParser
import com.shibma.island.lyrics.TrackMatcher
import com.shibma.island.overlay.IslandOverlayService
import com.shibma.island.ui.HomeSettingsScreen
import com.shibma.island.ui.OnboardingScreen
import com.shibma.island.ui.theme.ShibmaIslandTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val requestPostNotifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* reflected on resume */ }

    private val requestBtLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* reflected on resume */ }

    private val importLrcLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            importLyricsFromUri(uri)
        }
    }

    private val screenCaptureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == RESULT_OK && res.data != null) {
            com.shibma.island.overlay.LiveBackdropEngine.storeConsentResult(res.resultCode, res.data)
            com.shibma.island.overlay.IslandOverlayService.startBackdrop(this)
            Toast.makeText(this, "Live Apple glass refraction enabled", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Live screen refraction canceled", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        window.decorView.post { syncCutoutFromActivity() }

        val prefs = IslandApplication.instance.preferences

        setContent {
            val settings by prefs.settingsFlow.collectAsState(initial = IslandSettings())
            val scope = rememberCoroutineScope()

            // Opt into 120Hz / highest supported display refresh rate when enabled
            androidx.compose.runtime.LaunchedEffect(settings.highRefresh120Hz) {
                applyPreferredRefreshRate(settings.highRefresh120Hz)
            }

            // App theme is strictly separated from Island theme!
            ShibmaIslandTheme(appThemeStyle = settings.appThemeStyle) {
                if (!settings.onboardingCompleted) {
                    OnboardingScreen(
                        onThemePreview = { /* Island preview does not alter app UI theme */ },
                        onFinish = { mode, preset, theme ->
                            scope.launch {
                                prefs.completeOnboarding(mode, preset, theme)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    requestPostNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        }
                    )
                } else {
                    HomeSettingsScreen(
                        settings = settings,
                        preferences = prefs,
                        onStartStopService = { shouldStart ->
                            if (shouldStart) {
                                val canDraw = Settings.canDrawOverlays(this) ||
                                    com.shibma.island.overlay.IslandAccessibilityService.isEnabledInSettings(this)
                                if (!canDraw) {
                                    openOverlayPermission()
                                    Toast.makeText(
                                        this,
                                        "Grant Display Over Other Apps (or Above Status Bar) first",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    scope.launch { prefs.updateServiceEnabled(true) }
                                    IslandOverlayService.start(this)
                                }
                            } else {
                                scope.launch { prefs.updateServiceEnabled(false) }
                                IslandOverlayService.stop(this)
                            }
                        },
                        onRequestPostNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                requestPostNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onRequestBluetooth = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                requestBtLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                        },
                        onImportLrc = {
                            importLrcLauncher.launch(arrayOf("text/*", "application/octet-stream"))
                        },
                        onCheckUpdates = {
                            val url = "https://github.com/Shibmagit/IslandShibma/releases/latest"
                            runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                        onSnapBehindCamera = { syncCutoutFromActivity(forceToast = true) },
                        onRequestLiveBackdrop = {
                            if (!com.shibma.island.overlay.LiveBackdropEngine.isSupported()) {
                                Toast.makeText(this, "Requires Android 13+", Toast.LENGTH_SHORT).show()
                            } else {
                                val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                                screenCaptureLauncher.launch(mpm.createScreenCaptureIntent())
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        window.decorView.post { syncCutoutFromActivity() }
    }

    private fun applyPreferredRefreshRate(highRefresh: Boolean) {
        if (!highRefresh) return
        runCatching {
            val disp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
            val bestMode = disp?.supportedModes?.maxByOrNull { it.refreshRate } ?: return
            if (bestMode.refreshRate >= 90f) {
                val attrs = window.attributes
                if (attrs.preferredDisplayModeId != bestMode.modeId) {
                    attrs.preferredDisplayModeId = bestMode.modeId
                    window.attributes = attrs
                }
            }
        }
    }

    private fun syncCutoutFromActivity(forceToast: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
        val insets = window.decorView.rootWindowInsets ?: return
        val cutout = insets.displayCutout ?: run {
            if (forceToast) Toast.makeText(this, "No hardware cutout reported — using centered fallback", Toast.LENGTH_SHORT).show()
            IslandOverlayService.syncCutout(this, null)
            return
        }
        val rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cutout.boundingRectTop
        } else {
            cutout.boundingRects.firstOrNull { !it.isEmpty }
        }
        if (rect != null && !rect.isEmpty) {
            val screenW = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                windowManager.currentWindowMetrics.bounds.width()
            } else resources.displayMetrics.widthPixels
            val parsed = CutoutRect(rect.left, rect.top, rect.right, rect.bottom)
            if (CutoutMath.isValidTopCutout(parsed, screenW)) {
                IslandOverlayService.syncCutout(this, parsed)
                if (forceToast) {
                    Toast.makeText(this, "Snapped to camera cutout (y=${parsed.top}..${parsed.bottom}px)", Toast.LENGTH_SHORT).show()
                }
                return
            }
        }
        if (forceToast) {
            Toast.makeText(this, "Centered around top camera position", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openOverlayPermission() {
        runCatching {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        }
    }

    private fun importLyricsFromUri(uri: Uri) {
        lifecycleScope.launch {
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: return@runCatching null
                    val rawName = uri.lastPathSegment
                        ?.substringAfterLast('/')
                        ?.substringBeforeLast('.')
                        ?.trim()
                        .orEmpty()
                    val parts = rawName.split(" - ", limit = 2)
                    val artist = if (parts.size == 2) parts[0].trim() else ""
                    val title = if (parts.size == 2) parts[1].trim() else rawName.ifBlank { "Imported Track" }
                    val trackKey = TrackMatcher.buildTrackKey(title, artist)
                    val parsed = LrcParser.parse(content, trackKey, title, artist, "Imported File")
                    if (parsed.lines.isEmpty()) return@runCatching null
                    IslandApplication.instance.lyricsCache.put(parsed)
                    parsed
                }.getOrNull()
            }
            if (imported != null) {
                DiagnosticsLog.log("Lyrics", "Imported '${imported.title}' (${imported.lines.size} lines)")
                Toast.makeText(
                    this@MainActivity,
                    "Imported ${imported.lines.size} lines for '${imported.title}'",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(this@MainActivity, "Could not parse lyrics file", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
