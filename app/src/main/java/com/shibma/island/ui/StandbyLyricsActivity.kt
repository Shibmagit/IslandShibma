package com.shibma.island.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shibma.island.IslandApplication
import com.shibma.island.core.IslandActivity
import com.shibma.island.core.IslandSettings
import com.shibma.island.overlay.IslandOverlayService
import com.shibma.island.ui.theme.glassPaletteFor
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * OLED-friendly full-screen Desk / Standby Mode displaying clock + ambient synced lyrics.
 * Now strictly follows the user's selected Shibma Island theme!
 */
class StandbyLyricsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            val settings by IslandApplication.instance.preferences.settingsFlow.collectAsState(initial = IslandSettings())
            val state by IslandOverlayService.islandState.collectAsState()
            val media = state.active as? IslandActivity.MediaAndLyrics
            val palette = glassPaletteFor(
                themeStyle = settings.themeStyle,
                systemDark = isSystemInDarkTheme(),
                customAccentArgb = settings.customAccentArgb,
                opacityOverride = settings.glassOpacity,
                refractionOverride = settings.glassRefraction,
                blurOverride = settings.glassBlurRadius
            )
            val accent = if (media != null && settings.showExpandedAlbumTint && !palette.isGlyphDotted) {
                Color(media.track.dominantColorArgb)
            } else palette.accent
            val fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif
            val baseBg = if (palette.isDark) Color.Black else palette.pillBackground

            var clockText by remember { mutableStateOf("") }
            var burnShiftX by remember { mutableIntStateOf(0) }
            val fmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

            LaunchedEffect(Unit) {
                var step = 0
                while (true) {
                    clockText = fmt.format(Date())
                    burnShiftX = ((step % 5) - 2) * 3
                    step++
                    delay(30_000L)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = if (palette.isDark) 0.18f else 0.14f), baseBg)
                        )
                    )
                    .clickable { finish() }
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.offset(x = burnShiftX.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = clockText,
                        color = palette.pillText.copy(alpha = 0.92f),
                        fontSize = 54.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = fontFamily,
                        letterSpacing = 2.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    if (media != null) {
                        Text(
                            text = "${media.track.title} · ${media.track.artist}",
                            color = accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = fontFamily,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        val lines = media.lyrics?.lines.orEmpty()
                        if (lines.isNotEmpty()) {
                            val listState = rememberLazyListState()
                            LaunchedEffect(media.activeLineIndex) {
                                if (media.activeLineIndex >= 0) {
                                    runCatching {
                                        listState.animateScrollToItem((media.activeLineIndex - 1).coerceAtLeast(0))
                                    }
                                }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f, fill = false),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(lines) { idx, line ->
                                    val active = idx == media.activeLineIndex
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) palette.activeLyricHighlightBg else Color.Transparent)
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = line.text,
                                            color = if (active) palette.pillText else palette.pillSubtext.copy(alpha = 0.4f),
                                            fontSize = if (active) 22.sp else 17.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            fontFamily = fontFamily,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("Listening…", color = palette.pillSubtext, fontSize = 16.sp, fontFamily = fontFamily)
                        }
                    } else {
                        Text(
                            text = "Shibma Island Standby · ${settings.themeStyle.displayName} · Tap to exit",
                            color = palette.pillSubtext.copy(alpha = 0.6f),
                            fontSize = 12.5.sp,
                            fontFamily = fontFamily
                        )
                    }
                }
            }
        }
    }
}
