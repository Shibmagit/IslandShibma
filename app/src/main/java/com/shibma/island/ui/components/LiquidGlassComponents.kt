package com.shibma.island.ui.components

import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.ThemeStyle
import com.shibma.island.overlay.LiquidGlassEngine
import com.shibma.island.overlay.LiquidGlassSurfaceLayer
import com.shibma.island.ui.theme.glassPaletteFor
import kotlin.math.roundToInt

/**
 * Interactive real-time optical refraction preview stage!
 * On Android 13+ (API 33+), runs `RenderEffect.createRuntimeShaderEffect` using our
 * AGSL Snell-law lens distortion + RGB chromatic dispersion shader directly on the
 * colorful background behind the pill as the user drags it around!
 */
@Composable
fun LiquidGlassShowcaseCard(
    settings: IslandSettings,
    modifier: Modifier = Modifier
) {
    val systemDark = isSystemInDarkTheme()
    val palette = glassPaletteFor(
        themeStyle = settings.themeStyle,
        systemDark = systemDark,
        customAccentArgb = settings.customAccentArgb,
        opacityOverride = settings.glassOpacity,
        refractionOverride = settings.glassRefraction,
        blurOverride = settings.glassBlurRadius
    )
    val density = LocalDensity.current
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val inf = rememberInfiniteTransition(label = "preview_time")
    val timeSec by inf.animateFloat(
        initialValue = 0f,
        targetValue = 62.83f,
        animationSpec = infiniteRepeatable(tween(40_000, easing = LinearEasing), RepeatMode.Restart),
        label = "pt"
    )

    val pillWidthDp = 216.dp
    val pillHeightDp = 42.dp
    val pillW = with(density) { pillWidthDp.toPx() }
    val pillH = with(density) { pillHeightDp.toPx() }
    val cornerDp = settings.cutoutConfig.cornerRadiusDp.coerceIn(12f, 24f).dp
    val cornerPx = with(density) { cornerDp.toPx() }

    val refractShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LiquidGlassEngine.createBackdropRefractShader()
        } else null
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(22.dp))
            .border(0.75.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectDragGestures { change, amount ->
                    change.consume()
                    val maxX = ((boxSize.width - pillW) / 2f).coerceAtLeast(0f)
                    val maxY = ((boxSize.height - pillH) / 2f).coerceAtLeast(0f)
                    dragX = (dragX + amount.x).coerceIn(-maxX, maxX)
                    dragY = (dragY + amount.y).coerceIn(-maxY, maxY)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // High-performance BitChord / Kyant0 7-band spectral backdrop refraction shader
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        refractShader != null &&
                        palette.useOpticalLiquidGlass &&
                        settings.glassOptions.enabled &&
                        boxSize.width > 0 && boxSize.height > 0
                    ) {
                        refractShader.setFloatUniform("uSize", boxSize.width.toFloat(), boxSize.height.toFloat())
                        refractShader.setFloatUniform("uLensCenter", boxSize.width * 0.5f + dragX, boxSize.height * 0.5f + dragY)
                        refractShader.setFloatUniform("uLensHalfSize", pillW * 0.5f, pillH * 0.5f)
                        refractShader.setFloatUniform("uLensRadius", cornerPx)
                        refractShader.setFloatUniform("uRefraction", palette.refractionStrength)
                        refractShader.setFloatUniform("uChroma", if (settings.glassOptions.prismDispersion) palette.chromaStrength else 0f)
                        refractShader.setFloatUniform("uEnableDirectional", if (settings.glassOptions.directionalReflection) 1f else 0f)
                        refractShader.setFloatUniform("uEnableAmbient", if (settings.glassOptions.ambientReflection) 1f else 0f)
                        refractShader.setFloatUniform("uReflectionAngle", settings.glassOptions.reflectionAngleRad)
                        refractShader.setFloatUniform("uReflectionFalloff", settings.glassOptions.reflectionFalloff)
                        renderEffect = RenderEffect.createRuntimeShaderEffect(refractShader, "uContent")
                            .asComposeRenderEffect()
                    } else {
                        renderEffect = null
                    }
                }
        ) {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF0A2A3B), Color(0xFF1D1B4B), Color(0xFF0B3A3D))
                )
            )
            // Bright color orbs behind the glass
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF2DD4BF).copy(alpha = 0.85f), Color.Transparent),
                    center = Offset(size.width * 0.25f, size.height * 0.35f),
                    radius = size.height * 0.7f
                ),
                center = Offset(size.width * 0.25f, size.height * 0.35f),
                radius = size.height * 0.7f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF472B6).copy(alpha = 0.72f), Color.Transparent),
                    center = Offset(size.width * 0.76f, size.height * 0.65f),
                    radius = size.height * 0.65f
                ),
                center = Offset(size.width * 0.76f, size.height * 0.65f),
                radius = size.height * 0.65f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.75f), Color.Transparent),
                    center = Offset(size.width * 0.55f, size.height * 0.22f),
                    radius = size.height * 0.5f
                ),
                center = Offset(size.width * 0.55f, size.height * 0.22f),
                radius = size.height * 0.5f
            )
            // High-contrast crisp grid lines so bending around corners is clearly visible!
            val step = 18.dp.toPx()
            val gridColor = Color.White.copy(alpha = 0.22f)
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                y += step
            }
        }

        // Caption pill bottom
        Text(
            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && palette.useOpticalLiquidGlass) {
                "Drag pill to test live AGSL refraction · ${settings.themeStyle.displayName}"
            } else {
                "Drag pill to preview · ${settings.themeStyle.displayName}"
            },
            color = Color.White.copy(alpha = 0.8f),
            fontSize = 10.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x80000000))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        )

        // Draggable live sample island capsule
        Box(
            modifier = Modifier
                .offset { IntOffset(dragX.roundToInt(), dragY.roundToInt()) }
                .size(pillWidthDp, pillHeightDp)
                .clip(RoundedCornerShape(cornerDp))
        ) {
            if (palette.useOpticalLiquidGlass && settings.glassOptions.enabled) {
                LiquidGlassSurfaceLayer(
                    modifier = Modifier.fillMaxSize(),
                    cornerRadiusDp = cornerDp,
                    tintColor = palette.pillBackground,
                    accentColor = palette.accent,
                    isDark = palette.isDark,
                    glassOpacity = (palette.baseOpacity * 0.78f).coerceAtLeast(0.18f),
                    refractionStrength = palette.refractionStrength,
                    options = settings.glassOptions,
                    timeSeconds = timeSec
                )
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(palette.pillBackground.copy(alpha = palette.baseOpacity))
                        .border(palette.borderWidthDp.dp, palette.pillBorder, RoundedCornerShape(cornerDp))
                )
            }

            if (palette.bottomGlowAccent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.5f)
                        .height(2.dp)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, palette.accent, Color.Transparent)
                            )
                        )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(palette.accent.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.GraphicEq, null, tint = palette.accent, modifier = Modifier.size(14.dp))
                }
                Text(
                    text = "Synced lyrics wave",
                    color = palette.pillText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = if (palette.isGlyphDotted) FontFamily.Monospace else FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                Box(Modifier.size(7.dp).clip(CircleShape).background(palette.accent))
            }
        }
    }
}

/**
 * Sleek custom slim slider replacing chunky Material 3 tall-bar thumbs.
 * Includes `-` and `+` fine-tune buttons for pixel-accurate camera calibration.
 */
@Composable
fun SlimGlassSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    step: Float = 1f,
    onChange: (Float) -> Unit
) {
    val fraction = ((value - range.start) / (range.endInclusive - range.start).coerceAtLeast(0.001f))
        .coerceIn(0f, 1f)
    val accent = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                valueText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                fontFamily = FontFamily.Monospace
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onChange((value - step).coerceIn(range.start, range.endInclusive)) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, "Decrease", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            }

            var barWidth by remember { mutableFloatStateOf(1f) }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
                    .onSizeChanged { barWidth = it.width.toFloat().coerceAtLeast(1f) }
                    .pointerInput(range) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val pct = (change.position.x / barWidth).coerceIn(0f, 1f)
                            onChange(range.start + pct * (range.endInclusive - range.start))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
                    val cy = size.height / 2f
                    val trackH = 3.5.dp.toPx()
                    val thumbR = 7.dp.toPx()
                    val activeX = thumbR + fraction * (size.width - thumbR * 2f)

                    drawLine(
                        color = trackBg,
                        start = Offset(thumbR, cy),
                        end = Offset(size.width - thumbR, cy),
                        strokeWidth = trackH,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    drawLine(
                        color = accent,
                        start = Offset(thumbR, cy),
                        end = Offset(activeX, cy),
                        strokeWidth = trackH,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round
                    )
                    drawCircle(
                        color = accent.copy(alpha = 0.25f),
                        radius = thumbR + 3.dp.toPx(),
                        center = Offset(activeX, cy)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = thumbR,
                        center = Offset(activeX, cy)
                    )
                    drawCircle(
                        color = accent,
                        radius = thumbR - 2.dp.toPx(),
                        center = Offset(activeX, cy)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onChange((value + step).coerceIn(range.start, range.endInclusive)) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, "Increase", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun ThemeSwatchCard(
    theme: ThemeStyle,
    selected: Boolean,
    customAccentArgb: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = glassPaletteFor(theme, isSystemInDarkTheme(), customAccentArgb)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
            .border(
                width = if (selected) 1.5.dp else 0.6.dp,
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Mini pill preview swatch
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(palette.pillBackground.copy(alpha = palette.baseOpacity.coerceAtLeast(0.55f)))
                .border(0.8.dp, palette.pillBorder, RoundedCornerShape(11.dp))
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(palette.accent))
                Box(Modifier.width(28.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(palette.pillText.copy(alpha = 0.75f)))
            }
            if (palette.bottomGlowAccent) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(0.55f)
                        .height(1.5.dp)
                        .background(palette.accent)
                )
            }
        }
        Column {
            Text(
                text = theme.displayName,
                fontSize = 11.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = theme.tag,
                fontSize = 9.5.sp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
