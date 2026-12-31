package com.shibma.island.overlay

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shibma.island.core.IslandActivity
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.IslandState
import com.shibma.island.core.NotificationActionItem
import com.shibma.island.ui.theme.IslandGlassPalette
import com.shibma.island.ui.theme.glassPaletteFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.hypot

data class IslandCallbacks(
    val onToggleExpand: () -> Unit,
    val onDismiss: (String) -> Unit,
    val onRawDragStart: (Float, Float) -> Unit,
    val onRawDragMove: (Float, Float) -> Unit,
    val onRawDragEnd: () -> Unit,
    val onCopyOtp: (String, Int) -> Unit,
    val onPlayPause: () -> Unit,
    val onSkipNext: () -> Unit,
    val onSkipPrev: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onAdjustLyricOffset: (String, Long) -> Unit,
    val onCallAnswer: (IslandActivity.IncomingCall) -> Unit,
    val onCallDecline: (IslandActivity.IncomingCall) -> Unit,
    val onCallHangup: (IslandActivity.OngoingCall) -> Unit,
    val onCallMute: (IslandActivity.OngoingCall) -> Unit,
    val onCallSpeaker: () -> Unit,
    val onInlineReply: (NotificationActionItem, String) -> Unit,
    val onTriggerAction: (NotificationActionItem) -> Unit,
    val onOpenNotification: (IslandActivity.NotificationAlert) -> Unit,
    val onFocusNeeded: (Boolean) -> Unit = {}
)

private val FallbackProgressFlow = MutableStateFlow(0L)

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IslandPillOverlay(
    state: IslandState,
    settings: IslandSettings,
    powerSaveMode: Boolean,
    progressMsFlow: StateFlow<Long> = FallbackProgressFlow,
    callbacks: IslandCallbacks
) {
    val active = state.active
    if (active is IslandActivity.Idle) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()
    val touchSlop = remember(context) { ViewConfiguration.get(context).scaledTouchSlop.toFloat() }

    val palette = remember(
        settings.themeStyle,
        systemDark,
        settings.customAccentArgb,
        settings.glassOpacity,
        settings.glassRefraction,
        settings.glassBlurRadius
    ) {
        glassPaletteFor(
            themeStyle = settings.themeStyle,
            systemDark = systemDark,
            customAccentArgb = settings.customAccentArgb,
            opacityOverride = settings.glassOpacity,
            refractionOverride = settings.glassRefraction,
            blurOverride = settings.glassBlurRadius
        )
    }

    val accentColor = remember(
        active.id,
        (active as? IslandActivity.MediaAndLyrics)?.track?.dominantColorArgb,
        settings.showExpandedAlbumTint,
        palette.accent
    ) {
        if (active is IslandActivity.MediaAndLyrics && settings.showExpandedAlbumTint && !palette.isGlyphDotted) {
            Color(active.track.dominantColorArgb)
        } else {
            palette.accent
        }
    }

    // Reactive liquid shader clock + touch ripple (smooth, low-power, pauses in battery saver)
    var touchPos by remember { mutableStateOf(Offset.Zero) }
    val rippleStrength = remember { Animatable(0f) }

    val shaderTime = if (palette.useOpticalLiquidGlass && !powerSaveMode) {
        val inf = rememberInfiniteTransition(label = "glass_time")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 62.8318f,
            animationSpec = infiniteRepeatable(tween(42_000, easing = LinearEasing), RepeatMode.Restart),
            label = "t"
        ).value
    } else 0f

    // Raw-screen-space touch tracking (ZERO local-coordinate WindowManager oscillation!)
    var downRawX by remember { mutableFloatStateOf(0f) }
    var downRawY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val gestureModifier = if (!settings.ghostTouchClickThrough && !state.isExpanded) {
        Modifier.pointerInteropFilter { ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    isDragging = false
                    touchPos = Offset(ev.x, ev.y)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!settings.positionLocked) {
                        val dist = hypot(ev.rawX - downRawX, ev.rawY - downRawY)
                        if (!isDragging && dist >= touchSlop) {
                            isDragging = true
                            callbacks.onRawDragStart(downRawX, downRawY)
                        }
                        if (isDragging) {
                            callbacks.onRawDragMove(ev.rawX, ev.rawY)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (isDragging) {
                        isDragging = false
                        callbacks.onRawDragEnd()
                    } else if (active is IslandActivity.OtpAlert) {
                        // True 1-tap copy anywhere on the OTP pill — zero missed taps!
                        callbacks.onCopyOtp(active.code, active.autoClearSeconds)
                    } else {
                        if (palette.useOpticalLiquidGlass && !powerSaveMode) {
                            scope.launch {
                                rippleStrength.snapTo(1f)
                                rippleStrength.animateTo(0f, tween(480, easing = FastOutSlowInEasing))
                            }
                        }
                        callbacks.onToggleExpand()
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (isDragging) {
                        isDragging = false
                        callbacks.onRawDragEnd()
                    }
                    true
                }
                else -> false
            }
        }
    } else Modifier

    // TopCenter outer anchor guarantees zero top-left sliver during expand/collapse!
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedContent(
            targetState = state.isExpanded to active.id,
            contentAlignment = Alignment.TopCenter,
            transitionSpec = {
                val expand = targetState.first
                if (expand) {
                    (fadeIn(tween(150)) + scaleIn(
                        initialScale = 0.86f,
                        transformOrigin = TransformOrigin(0.5f, 0f),
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
                    )) togetherWith fadeOut(tween(80))
                } else {
                    fadeIn(tween(110)) togetherWith (
                        fadeOut(tween(130)) + scaleOut(
                            targetScale = 0.86f,
                            transformOrigin = TransformOrigin(0.5f, 0f),
                            animationSpec = tween(150, easing = FastOutSlowInEasing)
                        )
                    )
                }
            },
            label = "island_morph"
        ) { (expanded, _) ->
            val cornerDp = if (expanded) 26.dp else settings.cutoutConfig.cornerRadiusDp.dp
            val shape = RoundedCornerShape(cornerDp)

            Box(
                modifier = Modifier
                    .then(if (!expanded) gestureModifier else Modifier)
                    .shadow(
                        elevation = if (expanded) 14.dp else 6.dp,
                        shape = shape,
                        ambientColor = accentColor.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.55f)
                    )
                    .clip(shape)
                    .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
            ) {
                // Layer 1: Optical AGSL Liquid Glass OR crisp solid/tinted phone-inspired shell (zero screen blur!)
                if (palette.useOpticalLiquidGlass) {
                    LiquidGlassSurfaceLayer(
                        modifier = Modifier.matchParentSize(),
                        cornerRadiusDp = cornerDp,
                        tintColor = if (settings.showExpandedAlbumTint && active is IslandActivity.MediaAndLyrics) {
                            blendColor(palette.pillBackground, accentColor, if (palette.isDark) 0.20f else 0.12f)
                        } else {
                            palette.pillBackground
                        },
                        accentColor = accentColor,
                        isDark = palette.isDark,
                        glassOpacity = (palette.baseOpacity).coerceAtLeast(if (expanded) 0.78f else 0.62f),
                        refractionStrength = palette.refractionStrength,
                        chromaStrength = palette.chromaStrength,
                        timeSeconds = shaderTime,
                        touchPos = touchPos,
                        touchStrength = rippleStrength.value
                    )
                } else {
                    val solidColor = if (settings.showExpandedAlbumTint && active is IslandActivity.MediaAndLyrics && !palette.isGlyphDotted) {
                        blendColor(palette.pillBackground, accentColor, 0.08f)
                    } else {
                        palette.pillBackground
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(solidColor.copy(alpha = palette.baseOpacity))
                            .border(
                                width = palette.borderWidthDp.dp,
                                color = if (active is IslandActivity.OtpAlert || active is IslandActivity.IncomingCall) {
                                    accentColor.copy(alpha = 0.78f)
                                } else {
                                    palette.pillBorder
                                },
                                shape = shape
                            )
                    )
                }

                // Layer 2: Signature luminous bottom accent bar (OriginOS / Samsung Now Bar)
                if (palette.bottomGlowAccent) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(if (expanded) 0.62f else 0.44f)
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color.Transparent, accentColor.copy(alpha = 0.90f), Color.Transparent)
                                )
                            )
                    )
                }

                // Layer 3: Foreground content
                Box(
                    modifier = Modifier.padding(
                        horizontal = if (expanded) 16.dp else palette.compactHorizontalPaddingDp.dp,
                        vertical = if (expanded) 14.dp else 7.dp
                    )
                ) {
                    if (!expanded) {
                        CollapsedContent(active, palette, accentColor, powerSaveMode, callbacks)
                    } else {
                        ExpandedContent(active, palette, accentColor, progressMsFlow, callbacks)
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsedContent(
    activity: IslandActivity,
    palette: IslandGlassPalette,
    accent: Color,
    powerSaveMode: Boolean,
    callbacks: IslandCallbacks
) {
    val fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif

    Row(
        modifier = Modifier
            .widthIn(min = 138.dp, max = 296.dp)
            .heightIn(min = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        when (activity) {
            is IslandActivity.MediaAndLyrics -> {
                MiniAlbumArt(activity.track.albumArt, accent, sizeDp = 22)
                val lyricLine = activity.lyrics?.lines?.getOrNull(activity.activeLineIndex)?.text
                Text(
                    text = lyricLine ?: activity.track.title,
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (palette.isGlyphDotted) {
                    GlyphDotIndicator(isPlaying = activity.track.isPlaying && !powerSaveMode, color = accent)
                } else {
                    SoundWaveIndicator(isPlaying = activity.track.isPlaying && !powerSaveMode, color = accent)
                }
            }

            is IslandActivity.IncomingCall -> {
                Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                Text(
                    text = activity.callerName,
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text("Answer", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            is IslandActivity.OngoingCall -> {
                Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                Text(
                    text = activity.callerName,
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFF34D399)))
            }

            is IslandActivity.OtpAlert -> {
                Icon(Icons.Rounded.ContentCopy, null, tint = accent, modifier = Modifier.size(15.dp))
                Text(
                    text = activity.code,
                    color = palette.pillText,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.5.sp
                )
                Text(
                    text = "Tap to copy",
                    color = if (palette.isDark) Color(0xFF041410) else Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            is IslandActivity.NotificationAlert -> {
                Icon(Icons.Rounded.Notifications, null, tint = accent, modifier = Modifier.size(15.dp))
                Text(
                    text = "${activity.title} · ${activity.text}",
                    color = palette.pillText,
                    fontSize = 12.sp,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }

            is IslandActivity.TimerProgress -> {
                Icon(Icons.Rounded.Timer, null, tint = accent, modifier = Modifier.size(15.dp))
                Text(
                    text = activity.remainingText.ifBlank { activity.title },
                    color = palette.pillText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (activity.progress >= 0f) {
                    Text("${(activity.progress * 100).toInt()}%", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            is IslandActivity.ChargingBanner -> {
                val icon = if (activity.isLowBatteryWarning) Icons.Rounded.BatteryAlert else Icons.Rounded.BatteryChargingFull
                val tint = if (activity.isLowBatteryWarning) Color(0xFFFB7185) else Color(0xFF34D399)
                Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                Text(
                    text = if (activity.isLowBatteryWarning) "${activity.batteryPercent}% Low" else "${activity.batteryPercent}% · ${activity.wattageText}",
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = fontFamily,
                    maxLines = 1
                )
            }

            is IslandActivity.BluetoothBanner -> {
                Icon(Icons.Rounded.BluetoothAudio, null, tint = accent, modifier = Modifier.size(16.dp))
                Text(
                    text = buildString {
                        append(activity.deviceName)
                        activity.batteryPercent?.let { append(" · $it%") }
                    },
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }

            IslandActivity.Idle -> Unit
        }
    }
}

@Composable
private fun ExpandedContent(
    activity: IslandActivity,
    palette: IslandGlassPalette,
    accent: Color,
    progressMsFlow: StateFlow<Long>,
    callbacks: IslandCallbacks
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (activity) {
            is IslandActivity.MediaAndLyrics -> ExpandedMediaLyricsCard(activity, palette, accent, progressMsFlow, callbacks)
            is IslandActivity.IncomingCall -> ExpandedIncomingCallCard(activity, palette, callbacks)
            is IslandActivity.OngoingCall -> ExpandedOngoingCallCard(activity, palette, callbacks)
            is IslandActivity.OtpAlert -> ExpandedOtpCard(activity, palette, accent, callbacks)
            is IslandActivity.NotificationAlert -> ExpandedNotificationCard(activity, palette, accent, callbacks)
            is IslandActivity.TimerProgress -> ExpandedTimerCard(activity, palette, accent, callbacks)
            is IslandActivity.ChargingBanner -> ExpandedChargingCard(activity, palette, callbacks)
            is IslandActivity.BluetoothBanner -> ExpandedBluetoothCard(activity, palette, callbacks)
            IslandActivity.Idle -> Unit
        }
    }
}

@Composable
private fun ExpandedMediaLyricsCard(
    media: IslandActivity.MediaAndLyrics,
    palette: IslandGlassPalette,
    accent: Color,
    progressMsFlow: StateFlow<Long>,
    callbacks: IslandCallbacks
) {
    val track = media.track
    val lyrics = media.lyrics
    val fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MiniAlbumArt(track.albumArt, accent, sizeDp = 46, cornerDp = 12)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = palette.pillText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = fontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist.ifBlank { track.album },
                color = palette.pillSubtext,
                fontSize = 12.sp,
                fontFamily = fontFamily,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        SoundWaveIndicator(isPlaying = track.isPlaying, color = accent)
        IconButton(onClick = callbacks.onToggleExpand, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Rounded.Close, "Collapse", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }

    if (lyrics != null && lyrics.lines.isNotEmpty()) {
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
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 82.dp, max = 140.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (palette.isDark) Color(0x45000000) else Color(0x18000000)),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            itemsIndexed(lyrics.lines, key = { i, line -> "${i}_${line.timestampMs}" }) { idx, line ->
                val isActive = idx == media.activeLineIndex
                Text(
                    text = line.text,
                    color = if (isActive) palette.pillText else palette.pillSubtext.copy(alpha = 0.55f),
                    fontSize = if (isActive) 13.5.sp else 12.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    fontFamily = fontFamily,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            enabled = lyrics.isSynced,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            callbacks.onSeekTo((line.timestampMs - lyrics.offsetMs - media.lyricOffsetMs).coerceAtLeast(0L))
                        }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${lyrics.source} · Offset ${"%.1f".format(media.lyricOffsetMs / 1000.0)}s",
                color = palette.pillSubtext,
                fontSize = 10.5.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(
                    onClick = { callbacks.onAdjustLyricOffset(track.trackKey, -500L) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) { Text("-0.5s", color = accent, fontSize = 11.sp) }
                TextButton(
                    onClick = { callbacks.onAdjustLyricOffset(track.trackKey, 500L) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) { Text("+0.5s", color = accent, fontSize = 11.sp) }
            }
        }
    } else if (media.lyricsStatus.isNotBlank()) {
        Text(media.lyricsStatus, color = palette.pillSubtext, fontSize = 12.sp)
    }

    // Isolated clamped progress bar (NEVER shows stale 4:56 / 0:15!)
    if (track.durationMs > 0L) {
        val currentPosMs by progressMsFlow.collectAsState()
        val fallbackPos = track.currentPositionMs(SystemClock.elapsedRealtime())
        val effectivePos = (if (currentPosMs in 0L..track.durationMs) currentPosMs else fallbackPos)
            .coerceIn(0L, track.durationMs)
        val progress = (effectivePos.toFloat() / track.durationMs).coerceIn(0f, 1f)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = accent,
                trackColor = palette.pillSubtext.copy(alpha = 0.24f)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMs(effectivePos), color = palette.pillSubtext, fontSize = 10.sp)
                Text(formatMs(track.durationMs), color = palette.pillSubtext, fontSize = 10.sp)
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = callbacks.onSkipPrev, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = palette.pillText, modifier = Modifier.size(26.dp))
        }
        IconButton(
            onClick = callbacks.onPlayPause,
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = if (palette.isDark) 0.26f else 0.18f))
        ) {
            Icon(
                if (track.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                "Play/Pause",
                tint = palette.pillText,
                modifier = Modifier.size(28.dp)
            )
        }
        IconButton(onClick = callbacks.onSkipNext, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.SkipNext, "Next", tint = palette.pillText, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun ExpandedIncomingCallCard(
    call: IslandActivity.IncomingCall,
    palette: IslandGlassPalette,
    callbacks: IslandCallbacks
) {
    Text(call.callerName, color = palette.pillText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Text(call.callerDetail, color = palette.pillSubtext, fontSize = 12.sp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { callbacks.onCallDecline(call) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.CallEnd, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Decline")
        }
        Button(
            onClick = { callbacks.onCallAnswer(call) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.Call, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Answer")
        }
    }
}

@Composable
private fun ExpandedOngoingCallCard(
    call: IslandActivity.OngoingCall,
    palette: IslandGlassPalette,
    callbacks: IslandCallbacks
) {
    Text(call.callerName, color = palette.pillText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton(onClick = { callbacks.onCallMute(call) }) {
            Icon(Icons.Rounded.MicOff, "Mute", tint = palette.pillText)
        }
        IconButton(onClick = callbacks.onCallSpeaker) {
            Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Speaker", tint = palette.pillText)
        }
        Button(
            onClick = { callbacks.onCallHangup(call) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Rounded.CallEnd, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("End")
        }
    }
}

@Composable
private fun ExpandedOtpCard(
    otp: IslandActivity.OtpAlert,
    palette: IslandGlassPalette,
    accent: Color,
    callbacks: IslandCallbacks
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text("${otp.sourceApp} verification code", color = palette.pillSubtext, fontSize = 11.5.sp)
            Text(otp.code, color = palette.pillText, fontSize = 25.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 3.sp)
        }
        Button(
            onClick = { callbacks.onCopyOtp(otp.code, otp.autoClearSeconds) },
            colors = ButtonDefaults.buttonColors(containerColor = accent),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.ContentCopy, null, tint = if (palette.isDark) Color(0xFF041410) else Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Copy", color = if (palette.isDark) Color(0xFF041410) else Color.White, fontWeight = FontWeight.Bold)
        }
    }
    Text(otp.messagePreview, color = palette.pillSubtext, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (otp.autoClearSeconds > 0) {
        Text("Auto-clears clipboard after ${otp.autoClearSeconds}s", color = accent, fontSize = 10.5.sp)
    }
}

@Composable
private fun ExpandedNotificationCard(
    notif: IslandActivity.NotificationAlert,
    palette: IslandGlassPalette,
    accent: Color,
    callbacks: IslandCallbacks
) {
    var replyText by remember(notif.id) { mutableStateOf("") }
    val replyAction = notif.actions.firstOrNull { it.hasRemoteInput }

    DisposableEffectFocus(hasInput = replyAction != null, onFocusNeeded = callbacks.onFocusNeeded)

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f).clickable { callbacks.onOpenNotification(notif) }) {
            Text(notif.appName, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(notif.title, color = palette.pillText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(notif.text, color = palette.pillSubtext, fontSize = 12.5.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { callbacks.onDismiss(notif.id) }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }

    if (replyAction != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = replyText,
                onValueChange = { replyText = it },
                placeholder = { Text("Quick reply…", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = palette.pillText,
                    unfocusedTextColor = palette.pillText,
                    focusedBorderColor = accent,
                    unfocusedBorderColor = palette.pillBorder
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    if (replyText.isNotBlank()) {
                        callbacks.onInlineReply(replyAction, replyText.trim())
                        replyText = ""
                    }
                }
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = accent)
            }
        }
    }

    val extraActions = notif.actions.filterNot { it.hasRemoteInput }
    if (extraActions.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            extraActions.forEach { act ->
                TextButton(onClick = { callbacks.onTriggerAction(act) }) {
                    Text(act.title, color = accent, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DisposableEffectFocus(hasInput: Boolean, onFocusNeeded: (Boolean) -> Unit) {
    DisposableEffect(hasInput) {
        if (hasInput) onFocusNeeded(true)
        onDispose { if (hasInput) onFocusNeeded(false) }
    }
}

@Composable
private fun ExpandedTimerCard(
    timer: IslandActivity.TimerProgress,
    palette: IslandGlassPalette,
    accent: Color,
    callbacks: IslandCallbacks
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Timer, null, tint = accent)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(timer.title, color = palette.pillText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(timer.remainingText.ifBlank { timer.subtitle }, color = palette.pillSubtext, fontSize = 12.sp)
        }
        IconButton(onClick = { callbacks.onDismiss(timer.id) }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }
    if (timer.progress >= 0f) {
        LinearProgressIndicator(
            progress = { timer.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = palette.pillSubtext.copy(alpha = 0.24f)
        )
    } else {
        LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = palette.pillSubtext.copy(alpha = 0.24f)
        )
    }
}

@Composable
private fun ExpandedChargingCard(
    banner: IslandActivity.ChargingBanner,
    palette: IslandGlassPalette,
    callbacks: IslandCallbacks
) {
    val tint = if (banner.isLowBatteryWarning) Color(0xFFFB7185) else Color(0xFF34D399)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (banner.isLowBatteryWarning) Icons.Rounded.BatteryAlert else Icons.Rounded.BatteryChargingFull,
            null,
            tint = tint,
            modifier = Modifier.size(28.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text("${banner.batteryPercent}% · ${banner.wattageText}", color = palette.pillText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(banner.speedLabel, color = palette.pillSubtext, fontSize = 12.sp)
        }
        IconButton(onClick = { callbacks.onDismiss(banner.id) }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ExpandedBluetoothCard(
    banner: IslandActivity.BluetoothBanner,
    palette: IslandGlassPalette,
    callbacks: IslandCallbacks
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.BluetoothAudio, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(banner.deviceName, color = palette.pillText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(banner.batteryPercent?.let { "Connected · Battery $it%" } ?: "Connected", color = palette.pillSubtext, fontSize = 12.sp)
        }
        IconButton(onClick = { callbacks.onDismiss(banner.id) }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MiniAlbumArt(bitmap: Bitmap?, accent: Color, sizeDp: Int = 22, cornerDp: Int = 100) {
    val shape = RoundedCornerShape(cornerDp.dp)
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(sizeDp.dp).clip(shape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(shape)
                .background(accent.copy(alpha = 0.24f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.GraphicEq, null, tint = accent, modifier = Modifier.size((sizeDp * 0.6f).dp))
        }
    }
}

@Composable
private fun GlyphDotIndicator(isPlaying: Boolean, color: Color) {
    Canvas(modifier = Modifier.size(width = 18.dp, height = 10.dp)) {
        val dotR = 2.dp.toPx()
        for (i in 0 until 3) {
            drawCircle(
                color = if (isPlaying && i == 1) color else Color.White.copy(alpha = if (isPlaying) 0.9f else 0.45f),
                radius = dotR,
                center = Offset(x = (i * 6.5f + 2f).dp.toPx(), y = size.height / 2f)
            )
        }
    }
}

@Composable
private fun SoundWaveIndicator(isPlaying: Boolean, color: Color) {
    if (!isPlaying) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) {
                Box(Modifier.width(2.5.dp).height(5.dp).clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = 0.5f)))
            }
        }
        return
    }
    val infinite = rememberInfiniteTransition(label = "wave")
    val bar1 by infinite.animateFloat(4f, 13f, infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b1")
    val bar2 by infinite.animateFloat(12f, 5f, infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b2")
    val bar3 by infinite.animateFloat(6f, 14f, infiniteRepeatable(tween(370, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b3")
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(bar1, bar2, bar3).forEach { h ->
            Box(Modifier.width(2.5.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
    }
}

private fun blendColor(base: Color, accent: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(
        red = base.red * (1f - t) + accent.red * t,
        green = base.green * (1f - t) + accent.green * t,
        blue = base.blue * (1f - t) + accent.blue * t,
        alpha = base.alpha
    )
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
