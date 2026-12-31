package com.shibma.island.overlay

import android.app.PendingIntent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shibma.island.core.IslandActivity
import com.shibma.island.core.IslandMode
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.IslandState
import com.shibma.island.core.LyricDisplayMode
import com.shibma.island.core.LyricLine
import com.shibma.island.core.LyricPlacement
import com.shibma.island.core.NotificationActionItem
import com.shibma.island.core.SwipeGestureAction
import com.shibma.island.lyrics.WordSyncHelper
import com.shibma.island.ui.theme.IslandGlassPalette
import com.shibma.island.ui.theme.glassPaletteFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

data class IslandCallbacks(
    val onToggleExpand: () -> Unit,
    val onDismiss: (String) -> Unit,
    val onCollapse: () -> Unit,
    val onCycleNext: () -> Unit,
    val onUserInteraction: () -> Unit = {},
    val onCopyOtp: (String, Int) -> Unit,
    val onPlayPause: () -> Unit,
    val onSkipNext: () -> Unit,
    val onSkipPrev: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onAdjustLyricOffset: (String, Long) -> Unit,
    val onToggleLyricsForCurrentMode: () -> Unit = {},
    val onCallAnswer: (IslandActivity.IncomingCall) -> Unit,
    val onCallDecline: (IslandActivity.IncomingCall) -> Unit,
    val onCallHangup: (IslandActivity.OngoingCall) -> Unit,
    val onCallMute: (IslandActivity.OngoingCall) -> Unit,
    val onCallSpeaker: () -> Unit,
    val onInlineReply: (NotificationActionItem, String) -> Unit,
    val onTriggerAction: (NotificationActionItem) -> Unit,
    val onOpenNotification: (IslandActivity.NotificationAlert) -> Unit,
    val onOpenSourceApp: (String, PendingIntent?, String?) -> Unit = { _, _, _ -> },
    val onFocusNeeded: (Boolean) -> Unit = {}
)

private val FallbackProgressFlow = MutableStateFlow(0L)

/**
 * Primary Dynamic Island capsule & expanded control card.
 * NOTE: Detached lyrics render in their own dedicated WindowManager overlay via [FloatingLyricsOverlayPill]
 * so moving lyrics to Upper Left / Upper Right / Mid-Top / Bottom / Custom X-Y NEVER overlaps
 * the camera or native OS island (even when Companion Alerts are centered over the camera!).
 */
@Composable
fun IslandPillOverlay(
    state: IslandState,
    settings: IslandSettings,
    powerSaveMode: Boolean,
    cameraGapDp: Float,
    cameraSafeTopDp: Float,
    fixedSurfaceActive: Boolean = false,
    isAboveStatusBar: Boolean = false,
    pillOverlapsCamera: Boolean = false,
    isVisible: Boolean = true,
    detachedLyricsActive: Boolean = false,
    tiltAngleRad: Float? = null,
    progressMsFlow: StateFlow<Long> = FallbackProgressFlow,
    callbacks: IslandCallbacks
) {
    val active = state.active
    if (active is IslandActivity.Idle) return

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val systemDark = isSystemInDarkTheme()
    val screenWidthDp = (context.resources.displayMetrics.widthPixels / LocalDensity.current.density).dp

    val latestActive by rememberUpdatedState(active)
    val latestExpanded by rememberUpdatedState(state.isExpanded)
    val latestSettings by rememberUpdatedState(settings)
    val latestCallbacks by rememberUpdatedState(callbacks)

    val enterCurve = remember { CubicBezierEasing(0.16f, 1.0f, 0.3f, 1.0f) }
    val exitCurve = remember { CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f) }
    val visibilityAlpha by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0f,
        animationSpec = tween(if (isVisible) 210 else 185, easing = if (isVisible) enterCurve else exitCurve),
        label = "vis_alpha"
    )
    val visibilityScale by animateFloatAsState(
        targetValue = if (isVisible) 1f else 0.62f,
        animationSpec = tween(if (isVisible) 230 else 190, easing = if (isVisible) enterCurve else exitCurve),
        label = "vis_scale"
    )
    val visibilityOffsetY by animateFloatAsState(
        targetValue = if (isVisible) 0f else -26f,
        animationSpec = tween(if (isVisible) 230 else 190, easing = if (isVisible) enterCurve else exitCurve),
        label = "vis_ty"
    )

    val palette = remember(
        settings.themeStyle, systemDark, settings.customAccentArgb,
        settings.glassOpacity, settings.glassRefraction, settings.glassBlurRadius
    ) {
        glassPaletteFor(
            settings.themeStyle, systemDark, settings.customAccentArgb,
            settings.glassOpacity, settings.glassRefraction, settings.glassBlurRadius
        )
    }

    val accentColor = remember(
        active.id, (active as? IslandActivity.MediaAndLyrics)?.track?.dominantColorArgb,
        settings.showExpandedAlbumTint, palette.accent
    ) {
        if (active is IslandActivity.MediaAndLyrics && settings.showExpandedAlbumTint && !palette.isGlyphDotted) {
            Color(active.track.dominantColorArgb)
        } else palette.accent
    }

    val splitForCamera = settings.splitAroundCamera &&
        (settings.islandMode == IslandMode.FULL_ISLAND || pillOverlapsCamera)
    val showLyrics = settings.lyricsEnabledForCurrentMode
    val expanded = state.isExpanded

    val maxExpandedW = (screenWidthDp - 16.dp).coerceIn(288.dp, 400.dp)
    val padBelowCamera = settings.islandMode == IslandMode.FULL_ISLAND || pillOverlapsCamera
    val topPaddingForCamera = if (padBelowCamera) cameraSafeTopDp.coerceIn(28f, 52f).dp else 12.dp

    val targetW: Dp = if (expanded) {
        maxExpandedW
    } else if (splitForCamera) {
        val wings = when (active) {
            is IslandActivity.OtpAlert -> 136.dp
            is IslandActivity.TimerProgress -> 112.dp
            is IslandActivity.ChargingBanner -> 108.dp
            is IslandActivity.IncomingCall -> 106.dp
            is IslandActivity.OngoingCall -> 100.dp
            else -> 92.dp
        }
        (wings + cameraGapDp.dp).coerceIn(124.dp, maxExpandedW)
    } else {
        when (active) {
            is IslandActivity.MediaAndLyrics -> {
                if (settings.hideDuplicateSongInfo && showLyrics) 268.dp
                else if (showLyrics && !detachedLyricsActive && settings.lyricPlacement == LyricPlacement.INSIDE_PILL) 278.dp
                else 206.dp
            }
            is IslandActivity.OtpAlert -> 230.dp
            is IslandActivity.ChargingBanner -> 212.dp
            is IslandActivity.BluetoothBanner -> 212.dp
            is IslandActivity.TimerProgress -> 176.dp
            else -> 244.dp
        }.coerceAtMost(maxExpandedW)
    }

    val targetH: Dp = if (expanded) {
        val baseCard = when (active) {
            is IslandActivity.MediaAndLyrics -> if (showLyrics && !active.lyrics?.lines.isNullOrEmpty()) 288.dp else 156.dp
            is IslandActivity.NotificationAlert -> if (active.actions.any { it.hasRemoteInput }) 196.dp else 132.dp
            is IslandActivity.IncomingCall -> 142.dp
            is IslandActivity.OngoingCall -> 126.dp
            is IslandActivity.OtpAlert -> 138.dp
            is IslandActivity.TimerProgress -> 138.dp
            else -> 116.dp
        }
        baseCard + if (padBelowCamera) (topPaddingForCamera - 10.dp).coerceAtLeast(0.dp) else 0.dp
    } else {
        settings.cutoutConfig.heightDp.coerceIn(30f, 52f).dp
    }

    val targetCorner: Dp = if (expanded) 28.dp else (targetH / 2f).coerceAtMost(settings.cutoutConfig.cornerRadiusDp.dp)

    val expandCurve = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }
    val collapseCurve = remember { CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f) }
    val morphSpec = tween<Dp>(if (expanded) 220 else 175, easing = if (expanded) expandCurve else collapseCurve)
    val animW by animateDpAsState(targetW, morphSpec, label = "island_w")
    val animH by animateDpAsState(targetH, morphSpec, label = "island_h")
    val animCorner by animateDpAsState(targetCorner, morphSpec, label = "island_r")

    val swipeOffsetX = remember(active.id) { Animatable(0f) }
    val swipeOffsetY = remember(active.id) { Animatable(0f) }
    val swipeScale = remember(active.id) { Animatable(1f) }
    val swipeAlpha = remember(active.id) { Animatable(1f) }

    var touchPos by remember { mutableStateOf(Offset.Zero) }
    val rippleStrength = remember { Animatable(0f) }
    val animateShader = palette.useOpticalLiquidGlass &&
        settings.glassOptions.enabled &&
        settings.glassOptions.causticSweep &&
        !settings.glassOptions.performanceMode &&
        !powerSaveMode

    val shaderTime = if (animateShader) {
        val inf = rememberInfiniteTransition(label = "glass_time")
        inf.animateFloat(0f, 62.8318f, infiniteRepeatable(tween(42_000, easing = LinearEasing), RepeatMode.Restart), label = "t").value
    } else 0f

    var warmed by remember { mutableStateOf(false) }
    if (!warmed) {
        LaunchedEffect(Unit) {
            androidx.compose.runtime.withFrameNanos { }
            warmed = true
        }
        Box(Modifier.size(1.dp).alpha(0f)) {
            Icon(Icons.Rounded.PlayArrow, null); Icon(Icons.Rounded.Pause, null); Icon(Icons.Rounded.Close, null)
        }
    }

    val shape = RoundedCornerShape(animCorner)

    val unifiedGesture = if (!settings.ghostTouchClickThrough) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                touchPos = down.position
                latestCallbacks.onUserInteraction()
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                val slop = viewConfiguration.touchSlop
                var accum = Offset.Zero
                var isSwipe = false
                var isTap = false

                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (ch.isConsumed) return@awaitEachGesture
                    if (ch.changedToUpIgnoreConsumed()) { isTap = !isSwipe; break }
                    accum += ch.positionChange()
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    if (!isSwipe && accum.getDistance() > slop * 1.1f) { isSwipe = true; break }
                }

                if (isSwipe) {
                    var dx = accum.x; var dy = accum.y
                    drag(down.id) { ch ->
                        val d = ch.positionChange()
                        dx += d.x; dy += d.y
                        tracker.addPosition(ch.uptimeMillis, ch.position)
                        if (latestSettings.swipeToDismissEnabled) {
                            scope.launch {
                                swipeOffsetX.snapTo((dx * 0.45f).coerceIn(-120f, 120f))
                                swipeOffsetY.snapTo((dy * 0.35f).coerceIn(-56f, 24f))
                                swipeScale.snapTo(1f - (maxOf(abs(dx), abs(dy)) / 220f).coerceIn(0f, 0.35f) * 0.55f)
                            }
                        }
                        ch.consume()
                    }
                    val vel = tracker.calculateVelocity()
                    val vertical = abs(dy) >= abs(dx)
                    val isUpFlick = vertical && (dy < -slop * 2.2f || vel.y < -480f)
                    val isDownFlick = vertical && (dy > slop * 2.4f || vel.y > 520f)
                    val isSideFlick = !vertical && (abs(dx) > slop * 2.6f || abs(vel.x) > 520f)

                    when {
                        isUpFlick && latestSettings.swipeToDismissEnabled -> {
                            if (latestExpanded) {
                                scope.launch { swipeOffsetX.snapTo(0f); swipeOffsetY.snapTo(0f); swipeScale.snapTo(1f) }
                                latestCallbacks.onCollapse()
                            } else {
                                scope.launch {
                                    swipeOffsetY.animateTo(-56f, tween(130, easing = FastOutSlowInEasing))
                                    swipeScale.animateTo(0.38f, tween(130))
                                    swipeAlpha.animateTo(0f, tween(110))
                                    latestCallbacks.onDismiss(latestActive.id)
                                }
                            }
                        }
                        isDownFlick && !latestExpanded -> {
                            scope.launch { swipeOffsetX.snapTo(0f); swipeOffsetY.snapTo(0f); swipeScale.snapTo(1f) }
                            latestCallbacks.onToggleExpand()
                        }
                        isSideFlick && latestSettings.swipeToDismissEnabled -> {
                            when (latestSettings.horizontalSwipeAction) {
                                SwipeGestureAction.HIDE_TO_CAMERA -> {
                                    val dirSign = if (dx > 0) 1f else -1f
                                    scope.launch {
                                        swipeOffsetX.animateTo(dirSign * 84f, tween(130, easing = FastOutSlowInEasing))
                                        swipeScale.animateTo(0.28f, tween(130))
                                        swipeAlpha.animateTo(0f, tween(110))
                                        latestCallbacks.onDismiss(latestActive.id)
                                    }
                                }
                                SwipeGestureAction.CYCLE_OR_HIDE -> {
                                    scope.launch {
                                        swipeOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                        swipeOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                        swipeScale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium))
                                    }
                                    latestCallbacks.onCycleNext()
                                }
                                SwipeGestureAction.DISABLED -> scope.launch {
                                    swipeOffsetX.animateTo(0f, spring()); swipeOffsetY.animateTo(0f, spring()); swipeScale.animateTo(1f, spring())
                                }
                            }
                        }
                        else -> scope.launch {
                            swipeOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            swipeOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                            swipeScale.animateTo(1f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    }
                } else if (isTap) {
                    if (latestActive is IslandActivity.OtpAlert && !latestExpanded) {
                        latestCallbacks.onCopyOtp((latestActive as IslandActivity.OtpAlert).code, (latestActive as IslandActivity.OtpAlert).autoClearSeconds)
                    } else {
                        if (palette.useOpticalLiquidGlass && settings.glassOptions.enabled && settings.glassOptions.tapRipple && !powerSaveMode) {
                            scope.launch { rippleStrength.snapTo(1f); rippleStrength.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
                        }
                        latestCallbacks.onToggleExpand()
                    }
                }
            }
        }
    } else Modifier

    val effectiveOpacity = if (isAboveStatusBar && settings.islandMode == IslandMode.FULL_ISLAND && !expanded) {
        palette.baseOpacity.coerceAtLeast(0.96f)
    } else {
        palette.baseOpacity.coerceAtLeast(if (palette.isDark) 0.96f else 0.92f)
    }

    Box(
        modifier = if (fixedSurfaceActive) Modifier.fillMaxSize() else Modifier,
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationX = swipeOffsetX.value
                    translationY = swipeOffsetY.value + visibilityOffsetY
                    scaleX = swipeScale.value * visibilityScale
                    scaleY = swipeScale.value * visibilityScale
                    alpha = (swipeAlpha.value * visibilityAlpha).coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(0.5f, 0f)
                }
                .width(animW)
                .height(animH)
                .clip(shape)
                .then(unifiedGesture)
        ) {
            if (palette.useOpticalLiquidGlass && settings.glassOptions.enabled) {
                LiquidGlassSurfaceLayer(
                    modifier = Modifier.fillMaxSize(),
                    cornerRadiusDp = animCorner,
                    tintColor = if (settings.showExpandedAlbumTint && active is IslandActivity.MediaAndLyrics) {
                        blendColor(palette.pillBackground, accentColor, if (palette.isDark) 0.18f else 0.12f)
                    } else palette.pillBackground,
                    accentColor = accentColor,
                    isDark = palette.isDark,
                    glassOpacity = effectiveOpacity,
                    refractionStrength = palette.refractionStrength,
                    options = settings.glassOptions,
                    timeSeconds = shaderTime,
                    tiltAngleRad = tiltAngleRad,
                    touchPos = touchPos,
                    touchStrength = rippleStrength.value
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(palette.pillBackground.copy(alpha = palette.baseOpacity.coerceAtLeast(if (isAboveStatusBar) 0.95f else 0.90f)))
                        .border(
                            width = palette.borderWidthDp.dp,
                            color = if (active is IslandActivity.OtpAlert || active is IslandActivity.IncomingCall) accentColor.copy(alpha = 0.82f) else palette.pillBorder,
                            shape = shape
                        )
                )
            }

            if (palette.bottomGlowAccent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(if (expanded) 0.58f else 0.44f)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(Brush.horizontalGradient(listOf(Color.Transparent, accentColor, Color.Transparent)))
                )
            }

            AnimatedContent(
                targetState = expanded to active::class,
                contentAlignment = Alignment.TopCenter,
                transitionSpec = {
                    (fadeIn(tween(130)) + scaleIn(initialScale = 0.94f, transformOrigin = TransformOrigin(0.5f, 0f), animationSpec = tween(150))) togetherWith fadeOut(tween(65))
                },
                modifier = Modifier.fillMaxSize(),
                label = "island_body"
            ) { (isExp, _) ->
                if (!isExp) {
                    if (splitForCamera) {
                        SplitCompactContent(active, palette, accentColor, cameraGapDp, settings, powerSaveMode)
                    } else {
                        CompanionCompactContent(active, palette, accentColor, settings, detachedLyricsActive, progressMsFlow, powerSaveMode)
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = 16.dp, end = 16.dp,
                                top = if (padBelowCamera) topPaddingForCamera else 14.dp,
                                bottom = 12.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExpandedContent(active, palette, accentColor, showLyrics, settings.lyricDisplayMode, settings.lyricLeadOffsetMs, progressMsFlow, callbacks)
                    }
                }
            }
        }
    }
}

/**
 * Dedicated detached floating lyrics overlay rendered in its own independent `WindowManager` window!
 * Supports Upper Left, Upper Right, Below Island, Mid-Top, Bottom Pill, and Custom X/Y — NEVER
 * forced onto the camera punch-hole or overlapping the native OS island!
 */
@Composable
fun FloatingLyricsOverlayPill(
    media: IslandActivity.MediaAndLyrics,
    settings: IslandSettings,
    maxWidthDp: Dp,
    tiltAngleRad: Float?,
    progressMsFlow: StateFlow<Long>,
    onTapExpand: () -> Unit,
    onSwipeHide: () -> Unit = {}
) {
    val lyrics = media.lyrics ?: return
    val line = lyrics.lines.getOrNull(media.activeLineIndex) ?: return
    val nextLine = lyrics.lines.getOrNull(media.activeLineIndex + 1)
    val nextTs = nextLine?.timestampMs
    val posMs by progressMsFlow.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val palette = glassPaletteFor(settings.themeStyle, systemDark, settings.customAccentArgb, settings.glassOpacity, settings.glassRefraction, settings.glassBlurRadius)
    val accent = if (settings.showExpandedAlbumTint && !palette.isGlyphDotted) Color(media.track.dominantColorArgb) else palette.accent
    val shape = RoundedCornerShape(18.dp)
    val fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif
    val showArt = settings.showLyricAlbumArt
    val showWave = settings.showLyricSoundwave

    val scope = rememberCoroutineScope()
    val swipeX = remember(media.track.trackKey) { Animatable(0f) }
    val swipeY = remember(media.track.trackKey) { Animatable(0f) }
    val swipeAlpha = remember(media.track.trackKey) { Animatable(1f) }
    val latestTap by rememberUpdatedState(onTapExpand)
    val latestHide by rememberUpdatedState(onSwipeHide)

    val pillGesture = Modifier.pointerInput(media.track.trackKey) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            val slop = viewConfiguration.touchSlop
            var accum = Offset.Zero
            var isSwipe = false
            var isTap = false

            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (ch.isConsumed) return@awaitEachGesture
                if (ch.changedToUpIgnoreConsumed()) { isTap = !isSwipe; break }
                accum += ch.positionChange()
                tracker.addPosition(ch.uptimeMillis, ch.position)
                if (!isSwipe && accum.getDistance() > slop * 1.1f) { isSwipe = true; break }
            }

            if (isSwipe) {
                var dx = accum.x; var dy = accum.y
                drag(down.id) { ch ->
                    val d = ch.positionChange()
                    dx += d.x; dy += d.y
                    tracker.addPosition(ch.uptimeMillis, ch.position)
                    scope.launch {
                        swipeX.snapTo((dx * 0.55f).coerceIn(-140f, 140f))
                        swipeY.snapTo((dy * 0.45f).coerceIn(-70f, 28f))
                    }
                    ch.consume()
                }
                val vel = tracker.calculateVelocity()
                val dismissUp = dy < -slop * 2f || vel.y < -420f
                val dismissSide = abs(dx) > slop * 2.4f || abs(vel.x) > 480f
                if (dismissUp || dismissSide) {
                    scope.launch {
                        if (dismissSide) swipeX.animateTo(if (dx >= 0) 110f else -110f, tween(120))
                        else swipeY.animateTo(-56f, tween(120))
                        swipeAlpha.animateTo(0f, tween(100))
                        latestHide()
                    }
                } else {
                    scope.launch {
                        swipeX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        swipeY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                    }
                }
            } else if (isTap) {
                latestTap()
            }
        }
    }

    Box(
        modifier = Modifier
            .graphicsLayer {
                translationX = swipeX.value
                translationY = swipeY.value
                alpha = swipeAlpha.value.coerceIn(0f, 1f)
            }
            .widthIn(max = maxWidthDp)
            .clip(shape)
            .then(pillGesture)
    ) {
        if (palette.useOpticalLiquidGlass && settings.glassOptions.enabled) {
            LiquidGlassSurfaceLayer(
                modifier = Modifier.matchParentSize(),
                cornerRadiusDp = 18.dp,
                tintColor = palette.pillBackground,
                accentColor = accent,
                isDark = palette.isDark,
                glassOpacity = palette.baseOpacity.coerceAtLeast(if (palette.isDark) 0.94f else 0.90f),
                refractionStrength = palette.refractionStrength,
                options = settings.glassOptions,
                timeSeconds = 0f,
                tiltAngleRad = tiltAngleRad
            )
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .background(palette.pillBackground.copy(alpha = palette.baseOpacity.coerceAtLeast(0.95f)))
                    .border(palette.borderWidthDp.dp, palette.pillBorder, shape)
            )
        }

        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showArt) MiniAlbumArt(media.track.albumArt, accent, sizeDp = 18)
            WordSyncedText(
                line = line,
                nextLineTs = nextTs,
                nextLineText = nextLine?.text,
                posMs = posMs,
                combinedOffsetMs = lyrics.offsetMs + media.lyricOffsetMs + settings.lyricLeadOffsetMs,
                displayMode = settings.lyricDisplayMode,
                activeColor = palette.pillText,
                dimColor = palette.pillSubtext.copy(alpha = 0.72f),
                accentColor = accent,
                fontFamily = fontFamily,
                fontSizeSp = 12f,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (showWave) SoundWaveIndicator(isPlaying = media.track.isPlaying, color = accent)
        }
    }
}

@Composable
private fun WordSyncedText(
    line: LyricLine,
    nextLineTs: Long?,
    posMs: Long,
    combinedOffsetMs: Long,
    displayMode: LyricDisplayMode,
    activeColor: Color,
    dimColor: Color,
    accentColor: Color,
    fontFamily: FontFamily,
    fontSizeSp: Float,
    modifier: Modifier = Modifier,
    nextLineText: String? = null
) {
    val lineProgress = remember(line.timestampMs, nextLineTs, posMs, combinedOffsetMs) {
        val adj = posMs + combinedOffsetMs
        val end = nextLineTs ?: (line.timestampMs + 4_000L)
        val span = (end - line.timestampMs).coerceAtLeast(300L)
        ((adj - line.timestampMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    when (displayMode) {
        LyricDisplayMode.LINE_BY_LINE -> {
            Text(line.text, color = activeColor, fontSize = fontSizeSp.sp, fontWeight = FontWeight.Medium, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        }
        LyricDisplayMode.SINGLE_WORD_PULSE -> {
            val slice = WordSyncHelper.resolveActiveWord(line, nextLineTs, posMs, combinedOffsetMs)
            Text(WordSyncHelper.shortWindow(slice, 3).ifBlank { line.text }, color = accentColor, fontSize = fontSizeSp.sp, fontWeight = FontWeight.SemiBold, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        }
        LyricDisplayMode.WORD_BY_WORD -> {
            val slice = WordSyncHelper.resolveActiveWord(line, nextLineTs, posMs, combinedOffsetMs)
            val annotated = buildAnnotatedString {
                slice.words.forEachIndexed { idx, word ->
                    val style = when {
                        idx < slice.activeWordIndex -> SpanStyle(color = activeColor, fontWeight = FontWeight.Medium)
                        idx == slice.activeWordIndex -> SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)
                        else -> SpanStyle(color = dimColor, fontWeight = FontWeight.Normal)
                    }
                    withStyle(style) { append(word) }
                    if (idx < slice.words.lastIndex) append(" ")
                }
            }
            Text(annotated, fontSize = fontSizeSp.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
        }
        LyricDisplayMode.KARAOKE_FILL -> {
            val sweepStop = lineProgress.coerceIn(0.02f, 0.99f)
            val brush = Brush.horizontalGradient(
                0f to accentColor,
                sweepStop to accentColor,
                (sweepStop + 0.08f).coerceAtMost(1f) to dimColor
            )
            Text(
                text = line.text,
                style = androidx.compose.ui.text.TextStyle(
                    brush = brush,
                    fontSize = fontSizeSp.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = fontFamily
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier
            )
        }
        LyricDisplayMode.DUAL_LINE_TELEPROMPTER -> {
            val secondLine = line.translation?.takeIf { it.isNotBlank() } ?: nextLineText.orEmpty()
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    line.text,
                    color = activeColor,
                    fontSize = (fontSizeSp - 0.5f).sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (secondLine.isNotBlank()) {
                    Text(
                        secondLine,
                        color = dimColor,
                        fontSize = (fontSizeSp - 2.2f).coerceAtLeast(9f).sp,
                        fontWeight = FontWeight.Normal,
                        fontFamily = fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        LyricDisplayMode.PROGRESS_BAR_LINE -> {
            Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    line.text,
                    color = activeColor,
                    fontSize = fontSizeSp.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = fontFamily,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = { lineProgress },
                    modifier = Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)),
                    color = accentColor,
                    trackColor = dimColor.copy(alpha = 0.28f)
                )
            }
        }
    }
}

@Composable
private fun SplitCompactContent(
    activity: IslandActivity,
    palette: IslandGlassPalette,
    accent: Color,
    cameraGapDp: Float,
    settings: IslandSettings,
    powerSaveMode: Boolean
) {
    val fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            when (activity) {
                is IslandActivity.MediaAndLyrics -> if (settings.showLyricAlbumArt) MiniAlbumArt(activity.track.albumArt, accent, sizeDp = 22)
                is IslandActivity.IncomingCall, is IslandActivity.OngoingCall -> Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                is IslandActivity.OtpAlert -> Icon(Icons.Rounded.ContentCopy, null, tint = accent, modifier = Modifier.size(15.dp))
                is IslandActivity.NotificationAlert -> Icon(Icons.Rounded.Notifications, null, tint = accent, modifier = Modifier.size(15.dp))
                is IslandActivity.TimerProgress -> Icon(progressIconFor(activity), null, tint = accent, modifier = Modifier.size(15.dp))
                is IslandActivity.ChargingBanner -> Icon(if (activity.isLowBatteryWarning) Icons.Rounded.BatteryAlert else Icons.Rounded.BatteryChargingFull, null, tint = if (activity.isLowBatteryWarning) Color(0xFFFB7185) else Color(0xFF34D399), modifier = Modifier.size(16.dp))
                is IslandActivity.BluetoothBanner -> Icon(Icons.Rounded.BluetoothAudio, null, tint = accent, modifier = Modifier.size(16.dp))
                IslandActivity.Idle -> Unit
            }
        }
        Spacer(Modifier.width(cameraGapDp.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            when (activity) {
                is IslandActivity.MediaAndLyrics -> if (settings.showLyricSoundwave) {
                    if (palette.isGlyphDotted) GlyphDotIndicator(activity.track.isPlaying && !powerSaveMode, accent)
                    else SoundWaveIndicator(activity.track.isPlaying && !powerSaveMode, accent)
                }
                is IslandActivity.IncomingCall -> Text("Call", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                is IslandActivity.OngoingCall -> Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF34D399)))
                is IslandActivity.OtpAlert -> Text(activity.code.takeLast(4), color = palette.pillText, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                is IslandActivity.NotificationAlert -> Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
                is IslandActivity.TimerProgress -> Text(activity.compactBadgeText, color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, fontFamily = fontFamily, maxLines = 1)
                is IslandActivity.ChargingBanner -> Text("${activity.batteryPercent}%", color = if (activity.isLowBatteryWarning) Color(0xFFFB7185) else Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                is IslandActivity.BluetoothBanner -> Text(activity.batteryPercent?.let { "$it%" } ?: "BT", color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                IslandActivity.Idle -> Unit
            }
        }
    }
}

@Composable
private fun CompanionCompactContent(
    activity: IslandActivity,
    palette: IslandGlassPalette,
    accent: Color,
    settings: IslandSettings,
    detachedLyricsActive: Boolean,
    progressMsFlow: StateFlow<Long>,
    powerSaveMode: Boolean
) {
    val fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif
    val showArt = settings.showLyricAlbumArt
    val showWave = settings.showLyricSoundwave
    val showLyricsInline = settings.lyricsEnabledForCurrentMode &&
        !detachedLyricsActive &&
        (settings.lyricPlacement == LyricPlacement.INSIDE_PILL || settings.hideDuplicateSongInfo)

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = palette.compactHorizontalPaddingDp.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        when (activity) {
            is IslandActivity.MediaAndLyrics -> {
                if (showArt) MiniAlbumArt(activity.track.albumArt, accent, sizeDp = 22)
                val line = if (showLyricsInline) activity.lyrics?.lines?.getOrNull(activity.activeLineIndex) else null
                if (line != null && activity.lyrics != null) {
                    val posMs by progressMsFlow.collectAsState()
                    val nextTs = activity.lyrics.lines.getOrNull(activity.activeLineIndex + 1)?.timestampMs
                    WordSyncedText(
                        line = line,
                        nextLineTs = nextTs,
                        posMs = posMs,
                        combinedOffsetMs = activity.lyrics.offsetMs + activity.lyricOffsetMs + settings.lyricLeadOffsetMs,
                        displayMode = settings.lyricDisplayMode,
                        activeColor = palette.pillText,
                        dimColor = palette.pillSubtext.copy(alpha = 0.72f),
                        accentColor = accent,
                        fontFamily = fontFamily,
                        fontSizeSp = if (settings.lyricDisplayMode == LyricDisplayMode.DUAL_LINE_TELEPROMPTER) 11f else 12.2f,
                        modifier = Modifier.weight(1f),
                        nextLineText = activity.lyrics.lines.getOrNull(activity.activeLineIndex + 1)?.text
                    )
                } else {
                    Text(activity.track.title, color = palette.pillText, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
                if (showWave) {
                    if (palette.isGlyphDotted) GlyphDotIndicator(activity.track.isPlaying && !powerSaveMode, accent)
                    else SoundWaveIndicator(activity.track.isPlaying && !powerSaveMode, accent)
                }
            }
            is IslandActivity.IncomingCall -> {
                Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                Text(activity.callerName, color = palette.pillText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text("Answer", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            is IslandActivity.OngoingCall -> {
                Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                Text(activity.callerName, color = palette.pillText, fontSize = 12.5.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF34D399)))
            }
            is IslandActivity.OtpAlert -> {
                Icon(Icons.Rounded.ContentCopy, null, tint = accent, modifier = Modifier.size(15.dp))
                Text(activity.code, color = palette.pillText, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                Text("Tap to copy", color = if (palette.isDark) Color(0xFF041410) else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(accent).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            is IslandActivity.NotificationAlert -> {
                Icon(Icons.Rounded.Notifications, null, tint = accent, modifier = Modifier.size(15.dp))
                Text("${activity.title} · ${activity.text}", color = palette.pillText, fontSize = 12.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            is IslandActivity.TimerProgress -> {
                Icon(progressIconFor(activity), null, tint = accent, modifier = Modifier.size(15.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(activity.compactLabelText, color = palette.pillText, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (activity.progress >= 0f) {
                        LinearProgressIndicator(
                            progress = { activity.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)),
                            color = accent,
                            trackColor = palette.pillSubtext.copy(alpha = 0.25f)
                        )
                    }
                }
                Text(activity.compactBadgeText, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            is IslandActivity.ChargingBanner -> {
                val tint = if (activity.isLowBatteryWarning) Color(0xFFFB7185) else Color(0xFF34D399)
                Icon(if (activity.isLowBatteryWarning) Icons.Rounded.BatteryAlert else Icons.Rounded.BatteryChargingFull, null, tint = tint, modifier = Modifier.size(16.dp))
                Text(if (activity.isLowBatteryWarning) "${activity.batteryPercent}% Low" else "${activity.batteryPercent}% · ${activity.wattageText}", color = palette.pillText, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = fontFamily, maxLines = 1, modifier = Modifier.weight(1f))
            }
            is IslandActivity.BluetoothBanner -> {
                Icon(Icons.Rounded.BluetoothAudio, null, tint = accent, modifier = Modifier.size(16.dp))
                Text(buildString { append(activity.deviceName); activity.batteryPercent?.let { append(" · $it%") } }, color = palette.pillText, fontSize = 12.5.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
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
    showLyrics: Boolean,
    lyricDisplayMode: LyricDisplayMode,
    lyricLeadOffsetMs: Long,
    progressMsFlow: StateFlow<Long>,
    callbacks: IslandCallbacks
) {
    when (activity) {
        is IslandActivity.MediaAndLyrics -> ExpandedMediaLyricsCard(activity, palette, accent, showLyrics, lyricDisplayMode, lyricLeadOffsetMs, progressMsFlow, callbacks)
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

@Composable
private fun ExpandedMediaLyricsCard(
    media: IslandActivity.MediaAndLyrics,
    palette: IslandGlassPalette,
    accent: Color,
    showLyrics: Boolean,
    lyricDisplayMode: LyricDisplayMode,
    lyricLeadOffsetMs: Long,
    progressMsFlow: StateFlow<Long>,
    callbacks: IslandCallbacks
) {
    val track = media.track
    val lyrics = if (showLyrics) media.lyrics else null
    val fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = track.packageName.isNotBlank()) {
                    callbacks.onUserInteraction()
                    callbacks.onOpenSourceApp(track.packageName, null, null)
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniAlbumArt(track.albumArt, accent, sizeDp = 44, cornerDp = 12)
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = palette.pillText, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist.ifBlank { track.album }, color = palette.pillSubtext, fontSize = 11.5.sp, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (showLyrics) accent.copy(alpha = 0.22f) else palette.pillSubtext.copy(alpha = 0.14f))
                .border(0.6.dp, if (showLyrics) accent.copy(alpha = 0.65f) else palette.pillBorder.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .clickable { callbacks.onUserInteraction(); callbacks.onToggleLyricsForCurrentMode() }
                .padding(horizontal = 7.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.Lyrics, if (showLyrics) "Disable lyrics" else "Enable lyrics", tint = if (showLyrics) accent else palette.pillSubtext.copy(alpha = 0.55f), modifier = Modifier.size(15.dp))
        }
        SoundWaveIndicator(isPlaying = track.isPlaying, color = accent)
        IconButton(onClick = callbacks.onCollapse, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Collapse", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }

    if (lyrics != null && lyrics.lines.isNotEmpty()) {
        val activeIdx = media.activeLineIndex.coerceAtLeast(0).coerceAtMost(lyrics.lines.lastIndex)
        val startIdx = (activeIdx - 1).coerceAtLeast(0)
        val endIdx = (startIdx + 3).coerceAtMost(lyrics.lines.lastIndex)
        val windowStart = (endIdx - 3).coerceAtLeast(0)
        val currentPosMs by progressMsFlow.collectAsState()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp, max = 114.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.lyricsPanelBg)
                .border(0.6.dp, palette.pillBorder.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            for (idx in windowStart..endIdx) {
                val line = lyrics.lines[idx]
                val isActive = idx == media.activeLineIndex
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isActive) palette.activeLyricHighlightBg else Color.Transparent)
                        .clickable(enabled = lyrics.isSynced, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            callbacks.onUserInteraction()
                            callbacks.onSeekTo((line.timestampMs - lyrics.offsetMs - media.lyricOffsetMs).coerceAtLeast(0L))
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    if (isActive && lyricDisplayMode != LyricDisplayMode.LINE_BY_LINE) {
                        WordSyncedText(line, lyrics.lines.getOrNull(idx + 1)?.timestampMs, currentPosMs, lyrics.offsetMs + media.lyricOffsetMs + lyricLeadOffsetMs, LyricDisplayMode.WORD_BY_WORD, palette.pillText, palette.pillSubtext.copy(alpha = 0.70f), accent, fontFamily, 13f)
                    } else {
                        Text(line.text, color = if (isActive) palette.pillText else palette.pillSubtext.copy(alpha = 0.56f), fontSize = if (isActive) 13.sp else 11.5.sp, fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal, fontFamily = fontFamily, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${lyrics.source} · Offset ${"%.1f".format((media.lyricOffsetMs + lyricLeadOffsetMs) / 1000.0)}s", color = palette.pillSubtext, fontSize = 10.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TextButton(onClick = { callbacks.onUserInteraction(); callbacks.onAdjustLyricOffset(track.trackKey, -500L) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(22.dp)) { Text("-0.5s", color = accent, fontSize = 10.5.sp) }
                TextButton(onClick = { callbacks.onUserInteraction(); callbacks.onAdjustLyricOffset(track.trackKey, 500L) }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(22.dp)) { Text("+0.5s", color = accent, fontSize = 10.5.sp) }
            }
        }
    } else if (showLyrics && media.lyricsStatus.isNotBlank()) {
        Text(media.lyricsStatus, color = palette.pillSubtext, fontSize = 11.5.sp)
    }

    if (track.durationMs > 0L) {
        val currentPosMs by progressMsFlow.collectAsState()
        val fallbackPos = track.currentPositionMs(SystemClock.elapsedRealtime())
        val effectivePos = (if (currentPosMs in 0L..track.durationMs) currentPosMs else fallbackPos).coerceIn(0L, track.durationMs)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            LinearProgressIndicator(progress = { (effectivePos.toFloat() / track.durationMs).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)), color = accent, trackColor = palette.pillSubtext.copy(alpha = 0.24f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMs(effectivePos), color = palette.pillSubtext, fontSize = 9.5.sp)
                Text(formatMs(track.durationMs), color = palette.pillSubtext, fontSize = 9.5.sp)
            }
        }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { callbacks.onUserInteraction(); callbacks.onSkipPrev() }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.SkipPrevious, "Previous", tint = palette.pillText, modifier = Modifier.size(24.dp)) }
        IconButton(onClick = { callbacks.onUserInteraction(); callbacks.onPlayPause() }, modifier = Modifier.size(42.dp).clip(CircleShape).background(accent.copy(alpha = if (palette.isDark) 0.26f else 0.18f))) {
            Icon(if (track.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", tint = palette.pillText, modifier = Modifier.size(26.dp))
        }
        IconButton(onClick = { callbacks.onUserInteraction(); callbacks.onSkipNext() }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.SkipNext, "Next", tint = palette.pillText, modifier = Modifier.size(24.dp)) }
    }
}

@Composable
private fun ExpandedIncomingCallCard(call: IslandActivity.IncomingCall, palette: IslandGlassPalette, callbacks: IslandCallbacks) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = call.contentIntent != null || call.packageName.isNotBlank()) {
                    callbacks.onOpenSourceApp(call.packageName, call.contentIntent, null)
                }
        ) {
            Text(call.callerName, color = palette.pillText, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(call.callerDetail, color = palette.pillSubtext, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (call.contentIntent != null || call.packageName.isNotBlank()) {
            OpenAppChip(Color(0xFF34D399), palette) { callbacks.onOpenSourceApp(call.packageName, call.contentIntent, null) }
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = { callbacks.onCallDecline(call) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)), shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.CallEnd, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Decline") }
        Button(onClick = { callbacks.onCallAnswer(call) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)), shape = RoundedCornerShape(16.dp), modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.Call, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Answer") }
    }
}

@Composable
private fun ExpandedOngoingCallCard(call: IslandActivity.OngoingCall, palette: IslandGlassPalette, callbacks: IslandCallbacks) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            call.callerName,
            color = palette.pillText,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickable(enabled = call.contentIntent != null || call.packageName.isNotBlank()) {
                callbacks.onOpenSourceApp(call.packageName, call.contentIntent, null)
            }
        )
        if (call.contentIntent != null || call.packageName.isNotBlank()) {
            OpenAppChip(Color(0xFF34D399), palette) { callbacks.onOpenSourceApp(call.packageName, call.contentIntent, null) }
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        IconButton(onClick = { callbacks.onCallMute(call) }) { Icon(Icons.Rounded.MicOff, "Mute", tint = palette.pillText) }
        IconButton(onClick = callbacks.onCallSpeaker) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Speaker", tint = palette.pillText) }
        Button(onClick = { callbacks.onCallHangup(call) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)), shape = RoundedCornerShape(16.dp)) { Icon(Icons.Rounded.CallEnd, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("End") }
    }
}

@Composable
private fun ExpandedOtpCard(otp: IslandActivity.OtpAlert, palette: IslandGlassPalette, accent: Color, callbacks: IslandCallbacks) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text("${otp.sourceApp} verification code", color = palette.pillSubtext, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(otp.code, color = palette.pillText, fontSize = 23.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, letterSpacing = 2.5.sp)
        }
        Button(onClick = { callbacks.onCopyOtp(otp.code, otp.autoClearSeconds) }, colors = ButtonDefaults.buttonColors(containerColor = accent), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), shape = RoundedCornerShape(14.dp)) {
            Icon(Icons.Rounded.ContentCopy, null, tint = if (palette.isDark) Color(0xFF041410) else Color.White, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(5.dp))
            Text("Copy", color = if (palette.isDark) Color(0xFF041410) else Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(otp.messagePreview, color = palette.pillSubtext, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (otp.contentIntent != null || otp.packageName.isNotBlank()) {
            OpenAppChip(accent, palette) { callbacks.onOpenSourceApp(otp.packageName, otp.contentIntent, otp.id) }
        }
    }
}

@Composable
private fun ExpandedNotificationCard(notif: IslandActivity.NotificationAlert, palette: IslandGlassPalette, accent: Color, callbacks: IslandCallbacks) {
    var replyText by remember(notif.id) { mutableStateOf("") }
    val replyAction = notif.actions.firstOrNull { it.hasRemoteInput }
    DisposableEffect(replyAction != null) {
        if (replyAction != null) callbacks.onFocusNeeded(true)
        onDispose { if (replyAction != null) callbacks.onFocusNeeded(false) }
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(modifier = Modifier.weight(1f).clickable { callbacks.onOpenNotification(notif) }) {
            Text(notif.appName, color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(notif.title, color = palette.pillText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(notif.text, color = palette.pillSubtext, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        OpenAppChip(accent, palette) { callbacks.onOpenNotification(notif) }
        IconButton(onClick = { callbacks.onDismiss(notif.id) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp)) }
    }
    if (replyAction != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(value = replyText, onValueChange = { replyText = it; callbacks.onUserInteraction() }, placeholder = { Text("Quick reply…", fontSize = 12.sp) }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(focusedTextColor = palette.pillText, unfocusedTextColor = palette.pillText, focusedBorderColor = accent, unfocusedBorderColor = palette.pillBorder), modifier = Modifier.weight(1f))
            IconButton(onClick = { if (replyText.isNotBlank()) { callbacks.onInlineReply(replyAction, replyText.trim()); replyText = "" } }) { Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = accent) }
        }
    }
}

@Composable
private fun ExpandedTimerCard(timer: IslandActivity.TimerProgress, palette: IslandGlassPalette, accent: Color, callbacks: IslandCallbacks) {
    val canOpen = timer.contentIntent != null || timer.packageName.isNotBlank()
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = canOpen) { callbacks.onOpenSourceApp(timer.packageName, timer.contentIntent, null) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(progressIconFor(timer), null, tint = accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(timer.title, color = palette.pillText, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        if (timer.appName.isNotBlank()) append(timer.appName)
                        val detail = timer.remainingText.ifBlank { timer.subtitle }
                        if (detail.isNotBlank() && !detail.equals(timer.appName, ignoreCase = true)) {
                            if (isNotEmpty()) append(" · ")
                            append(detail)
                        }
                    },
                    color = palette.pillSubtext,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (canOpen) {
            OpenAppChip(accent, palette) { callbacks.onOpenSourceApp(timer.packageName, timer.contentIntent, null) }
        }
        IconButton(onClick = { callbacks.onDismiss(timer.id) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp)) }
    }
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (timer.progress >= 0f) {
            LinearProgressIndicator(progress = { timer.progress.coerceIn(0f, 1f) }, modifier = Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)), color = accent, trackColor = palette.pillSubtext.copy(alpha = 0.24f))
            Text("${(timer.progress.coerceIn(0f, 1f) * 100).toInt()}%", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)), color = accent, trackColor = palette.pillSubtext.copy(alpha = 0.24f))
        }
    }
}

@Composable
private fun OpenAppChip(accent: Color, palette: IslandGlassPalette, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = if (palette.isDark) 0.20f else 0.14f))
            .border(0.6.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Open app", tint = accent, modifier = Modifier.size(12.dp))
        Text("Open", color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun progressIconFor(activity: IslandActivity.TimerProgress) = when {
    activity.isTimer -> Icons.Rounded.Timer
    activity.progress < 0f -> Icons.Rounded.Sync
    else -> Icons.Rounded.Download
}

@Composable
private fun ExpandedChargingCard(banner: IslandActivity.ChargingBanner, palette: IslandGlassPalette, callbacks: IslandCallbacks) {
    val tint = if (banner.isLowBatteryWarning) Color(0xFFFB7185) else Color(0xFF34D399)
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (banner.isLowBatteryWarning) Icons.Rounded.BatteryAlert else Icons.Rounded.BatteryChargingFull, null, tint = tint, modifier = Modifier.size(28.dp)); Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) { Text("${banner.batteryPercent}% · ${banner.wattageText}", color = palette.pillText, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text(banner.speedLabel, color = palette.pillSubtext, fontSize = 12.sp) }
        IconButton(onClick = { callbacks.onDismiss(banner.id) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun ExpandedBluetoothCard(banner: IslandActivity.BluetoothBanner, palette: IslandGlassPalette, callbacks: IslandCallbacks) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.BluetoothAudio, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(28.dp)); Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) { Text(banner.deviceName, color = palette.pillText, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text(banner.batteryPercent?.let { "Connected · Battery $it%" } ?: "Connected", color = palette.pillSubtext, fontSize = 12.sp) }
        IconButton(onClick = { callbacks.onDismiss(banner.id) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp)) }
    }
}

@Composable
private fun MiniAlbumArt(bitmap: Bitmap?, accent: Color, sizeDp: Int = 22, cornerDp: Int = 100) {
    val shape = RoundedCornerShape(cornerDp.dp)
    if (bitmap != null) Image(bitmap = bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(sizeDp.dp).clip(shape))
    else Box(modifier = Modifier.size(sizeDp.dp).clip(shape).background(accent.copy(alpha = 0.24f)), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.GraphicEq, null, tint = accent, modifier = Modifier.size((sizeDp * 0.6f).dp))
    }
}

@Composable
private fun GlyphDotIndicator(isPlaying: Boolean, color: Color) {
    Canvas(modifier = Modifier.size(width = 18.dp, height = 10.dp)) {
        val dotR = 2.dp.toPx()
        for (i in 0 until 3) drawCircle(color = if (isPlaying && i == 1) color else Color.White.copy(alpha = if (isPlaying) 0.9f else 0.45f), radius = dotR, center = Offset((i * 6.5f + 2f).dp.toPx(), size.height / 2f))
    }
}

@Composable
private fun SoundWaveIndicator(isPlaying: Boolean, color: Color) {
    if (!isPlaying) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { Box(Modifier.width(2.5.dp).height(5.dp).clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = 0.5f))) }
        }
        return
    }
    val infinite = rememberInfiniteTransition(label = "wave")
    val bar1 by infinite.animateFloat(4f, 13f, infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b1")
    val bar2 by infinite.animateFloat(12f, 5f, infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b2")
    val bar3 by infinite.animateFloat(6f, 14f, infiniteRepeatable(tween(370, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b3")
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(bar1, bar2, bar3).forEach { h -> Box(Modifier.width(2.5.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(color)) }
    }
}

private fun blendColor(base: Color, accent: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    return Color(base.red * (1f - t) + accent.red * t, base.green * (1f - t) + accent.green * t, base.blue * (1f - t) + accent.blue * t, base.alpha)
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(totalSec / 60L, totalSec % 60L)
}
