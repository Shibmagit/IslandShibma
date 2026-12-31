package com.shibma.island.overlay

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryAlert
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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

data class IslandCallbacks(
    val onToggleExpand: () -> Unit,
    val onDismiss: (String) -> Unit,
    val onDragDelta: (Float, Float) -> Unit,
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
    val onOpenNotification: (IslandActivity.NotificationAlert) -> Unit
)

@Composable
fun IslandPillOverlay(
    state: IslandState,
    settings: IslandSettings,
    powerSaveMode: Boolean,
    callbacks: IslandCallbacks
) {
    val active = state.active
    if (active is IslandActivity.Idle) return

    val basePalette = glassPaletteFor(settings.themeStyle, isSystemInDarkTheme())
    val accentColor = remember(active, settings.showExpandedAlbumTint, basePalette.accent) {
        if (active is IslandActivity.MediaAndLyrics && settings.showExpandedAlbumTint) {
            Color(active.track.dominantColorArgb)
        } else {
            basePalette.accent
        }
    }
    val cornerDp = settings.cutoutConfig.cornerRadiusDp.dp
    val shape = RoundedCornerShape(if (state.isExpanded) 28.dp else cornerDp)

    val bgBrush = if (settings.showExpandedAlbumTint && active is IslandActivity.MediaAndLyrics) {
        Brush.horizontalGradient(
            listOf(
                basePalette.pillBackground,
                accentColor.copy(alpha = if (basePalette.isDark) 0.28f else 0.18f),
                basePalette.pillBackground
            )
        )
    } else {
        Brush.verticalGradient(listOf(basePalette.pillBackground, basePalette.pillBackground))
    }

    val dragModifier = if (!settings.positionLocked && !state.isExpanded && !settings.ghostTouchClickThrough) {
        Modifier.pointerInput(settings.islandMode) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                callbacks.onDragDelta(dragAmount.x, dragAmount.y)
            }
        }
    } else Modifier

    Box(
        modifier = Modifier
            .then(dragModifier)
            .clip(shape)
            .background(bgBrush)
            .border(
                width = 1.dp,
                color = if (active is IslandActivity.OtpAlert || active is IslandActivity.IncomingCall) {
                    accentColor.copy(alpha = 0.72f)
                } else {
                    basePalette.pillBorder
                },
                shape = shape
            )
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .clickable(enabled = !settings.ghostTouchClickThrough) {
                callbacks.onToggleExpand()
            }
            .padding(
                horizontal = if (state.isExpanded) 14.dp else 12.dp,
                vertical = if (state.isExpanded) 12.dp else 7.dp
            )
    ) {
        AnimatedContent(
            targetState = state.isExpanded to active,
            transitionSpec = {
                fadeIn(tween(170)) togetherWith fadeOut(tween(120)) using
                    SizeTransform(clip = false)
            },
            label = "island_content"
        ) { (expanded, item) ->
            if (!expanded) {
                CollapsedContent(item, basePalette, accentColor, powerSaveMode, callbacks)
            } else {
                ExpandedContent(item, basePalette, accentColor, callbacks)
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
    Row(
        modifier = Modifier.widthIn(min = 128.dp, max = 310.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (activity) {
            is IslandActivity.MediaAndLyrics -> {
                MiniAlbumArt(activity.track.albumArt, accent)
                val lyricLine = activity.lyrics?.lines?.getOrNull(activity.activeLineIndex)?.text
                val displayText = lyricLine ?: activity.track.title
                Text(
                    text = displayText,
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                SoundWaveIndicator(
                    isPlaying = activity.track.isPlaying && !powerSaveMode,
                    color = accent
                )
            }

            is IslandActivity.IncomingCall -> {
                Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                Text(
                    text = activity.callerName,
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text("Tap", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            is IslandActivity.OngoingCall -> {
                Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                Text(
                    text = activity.callerName,
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text("Live", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            is IslandActivity.OtpAlert -> {
                Icon(Icons.Rounded.ContentCopy, null, tint = accent, modifier = Modifier.size(16.dp))
                Text(
                    text = "OTP ${activity.code}",
                    color = palette.pillText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "Copy",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .clickable { callbacks.onCopyOtp(activity.code, activity.autoClearSeconds) }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            is IslandActivity.NotificationAlert -> {
                Icon(Icons.Rounded.Notifications, null, tint = accent, modifier = Modifier.size(15.dp))
                Text(
                    text = "${activity.title}: ${activity.text}",
                    color = palette.pillText,
                    fontSize = 12.sp,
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
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (activity.progress >= 0f) {
                    Text("${(activity.progress * 100).toInt()}%", color = accent, fontSize = 11.sp)
                }
            }

            is IslandActivity.ChargingBanner -> {
                val icon = if (activity.isLowBatteryWarning) Icons.Rounded.BatteryAlert else Icons.Rounded.BatteryChargingFull
                val tint = if (activity.isLowBatteryWarning) Color(0xFFFB7185) else Color(0xFF34D399)
                Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                Text(
                    text = if (activity.isLowBatteryWarning) {
                        "${activity.batteryPercent}% Battery Low"
                    } else {
                        "${activity.batteryPercent}% • ${activity.wattageText}"
                    },
                    color = palette.pillText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            is IslandActivity.BluetoothBanner -> {
                Icon(Icons.Rounded.BluetoothAudio, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                Text(
                    text = buildString {
                        append(activity.deviceName)
                        activity.batteryPercent?.let { append(" • $it%") }
                    },
                    color = palette.pillText,
                    fontSize = 12.5.sp,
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
    callbacks: IslandCallbacks
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (activity) {
            is IslandActivity.MediaAndLyrics -> ExpandedMediaLyricsCard(activity, palette, accent, callbacks)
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
    callbacks: IslandCallbacks
) {
    val track = media.track
    val lyrics = media.lyrics
    val pos = track.currentPositionMs(SystemClock.elapsedRealtime())
    val progress = if (track.durationMs > 0L) (pos.toFloat() / track.durationMs).coerceIn(0f, 1f) else 0f

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MiniAlbumArt(track.albumArt, accent, sizeDp = 46)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = palette.pillText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist.ifBlank { track.album },
                color = palette.pillSubtext,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = callbacks.onToggleExpand, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Collapse", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }

    // Scrollable synced lyrics inside expanded card with tap-to-seek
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
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp, max = 148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (palette.isDark) Color(0x33000000) else Color(0x14000000))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            itemsIndexed(lyrics.lines) { idx, line ->
                val isActive = idx == media.activeLineIndex
                Text(
                    text = line.text,
                    color = if (isActive) palette.pillText else palette.pillSubtext.copy(alpha = 0.65f),
                    fontSize = if (isActive) 13.5.sp else 12.sp,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = lyrics.isSynced) {
                            callbacks.onSeekTo((line.timestampMs - lyrics.offsetMs - media.lyricOffsetMs).coerceAtLeast(0L))
                        }
                        .padding(vertical = 2.dp, horizontal = 4.dp)
                )
            }
        }
        // Per-song sync offset fine-tuner
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${lyrics.source} • Offset ${media.lyricOffsetMs / 1000.0}s",
                color = palette.pillSubtext,
                fontSize = 10.5.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { callbacks.onAdjustLyricOffset(track.trackKey, -500L) },
                    modifier = Modifier.height(28.dp)
                ) { Text("-0.5s", color = accent, fontSize = 10.5.sp) }
                TextButton(
                    onClick = { callbacks.onAdjustLyricOffset(track.trackKey, 500L) },
                    modifier = Modifier.height(28.dp)
                ) { Text("+0.5s", color = accent, fontSize = 10.5.sp) }
            }
        }
    } else if (media.lyricsStatus.isNotBlank()) {
        Text(media.lyricsStatus, color = palette.pillSubtext, fontSize = 11.5.sp)
    }

    if (track.durationMs > 0L) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = palette.pillSubtext.copy(alpha = 0.25f)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = callbacks.onSkipPrev) {
            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = palette.pillText)
        }
        IconButton(
            onClick = callbacks.onPlayPause,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.22f))
        ) {
            Icon(
                if (track.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                "Play/Pause",
                tint = palette.pillText
            )
        }
        IconButton(onClick = callbacks.onSkipNext) {
            Icon(Icons.Rounded.SkipNext, "Next", tint = palette.pillText)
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
            modifier = Modifier.weight(1f)
        ) {
            Icon(Icons.Rounded.CallEnd, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Decline")
        }
        Button(
            onClick = { callbacks.onCallAnswer(call) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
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
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48))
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
            Text(otp.code, color = palette.pillText, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        }
        Button(
            onClick = { callbacks.onCopyOtp(otp.code, otp.autoClearSeconds) },
            colors = ButtonDefaults.buttonColors(containerColor = accent)
        ) {
            Icon(Icons.Rounded.ContentCopy, null, tint = Color(0xFF04201C), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Copy", color = Color(0xFF04201C))
        }
    }
    Text(
        text = otp.messagePreview,
        color = palette.pillSubtext,
        fontSize = 11.5.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    if (otp.autoClearSeconds > 0) {
        Text(
            text = "Auto-clears clipboard after ${otp.autoClearSeconds}s",
            color = accent,
            fontSize = 10.5.sp
        )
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

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable { callbacks.onOpenNotification(notif) }
        ) {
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
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = palette.pillSubtext.copy(alpha = 0.25f)
        )
    } else {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = accent,
            trackColor = palette.pillSubtext.copy(alpha = 0.25f)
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
            Text(
                "${banner.batteryPercent}% • ${banner.wattageText}",
                color = palette.pillText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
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
            Text(
                banner.batteryPercent?.let { "Connected • Battery $it%" } ?: "Connected",
                color = palette.pillSubtext,
                fontSize = 12.sp
            )
        }
        IconButton(onClick = { callbacks.onDismiss(banner.id) }, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Rounded.Close, "Dismiss", tint = palette.pillSubtext, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MiniAlbumArt(bitmap: Bitmap?, accent: Color, sizeDp: Int = 22) {
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.GraphicEq, null, tint = accent, modifier = Modifier.size((sizeDp * 0.62f).dp))
        }
    }
}

@Composable
private fun SoundWaveIndicator(isPlaying: Boolean, color: Color) {
    if (!isPlaying) {
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) {
                Box(
                    Modifier
                        .width(2.5.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color.copy(alpha = 0.5f))
                )
            }
        }
        return
    }
    val infinite = rememberInfiniteTransition(label = "wave")
    val bar1 by infinite.animateFloat(
        initialValue = 4f, targetValue = 13f,
        animationSpec = infiniteRepeatable(tween(420, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by infinite.animateFloat(
        initialValue = 12f, targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(510, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by infinite.animateFloat(
        initialValue = 6f, targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(370, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "b3"
    )
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(bar1, bar2, bar3).forEach { h ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}
