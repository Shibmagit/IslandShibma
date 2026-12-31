package com.shibma.island.system

import com.shibma.island.core.CutoutConfig
import com.shibma.island.core.CutoutPreset
import com.shibma.island.core.IslandMode
import com.shibma.island.core.RotationDockMode

data class PillPlacement(
    val xPx: Int,
    val yPx: Int,
    val widthPx: Int,
    val heightPx: Int,
    val cornerRadiusPx: Float,
    val isHiddenByOrientation: Boolean = false
)

data class CutoutRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = left + width / 2
    val centerY: Int get() = top + height / 2
}

/**
 * Pure Kotlin geometry math for both Companion Mode and Full Island Mode.
 * Unit-testable without Android dependencies.
 */
object CutoutMath {

    fun computePlacement(
        mode: IslandMode,
        config: CutoutConfig,
        screenWidthPx: Int,
        screenHeightPx: Int,
        density: Float,
        detectedCutout: CutoutRect?,
        isLandscape: Boolean,
        isExpanded: Boolean
    ): PillPlacement {
        val safeDensity = density.coerceAtLeast(0.5f)
        if (isLandscape && config.rotationDockMode == RotationDockMode.AUTO_HIDE_LANDSCAPE) {
            return PillPlacement(
                xPx = 0,
                yPx = 0,
                widthPx = 0,
                heightPx = 0,
                cornerRadiusPx = 0f,
                isHiddenByOrientation = true
            )
        }

        val targetWidthDp = if (isExpanded) {
            ((screenWidthPx / safeDensity) - 24f).coerceIn(260f, 380f)
        } else {
            config.widthDp.coerceIn(92f, 340f)
        }
        val widthPx = (targetWidthDp * safeDensity).toInt().coerceAtMost(screenWidthPx - 16)
        val heightPx = (config.heightDp.coerceIn(28f, 64f) * safeDensity).toInt()
        val cornerPx = config.cornerRadiusDp.coerceIn(8f, 48f) * safeDensity

        val baseX: Int
        val baseY: Int

        if (mode == IslandMode.COMPANION) {
            val defaultY = if (detectedCutout != null && detectedCutout.bottom > 0) {
                detectedCutout.bottom + (8f * safeDensity).toInt()
            } else {
                (config.companionYDp * safeDensity).toInt()
            }
            val offsetX = (config.companionXDp * safeDensity).toInt()
            val offsetY = (config.companionYDp * safeDensity).toInt()
            baseX = ((screenWidthPx - widthPx) / 2) + offsetX
            baseY = if (config.companionYDp > 0f) offsetY else defaultY
        } else {
            val anchor = resolveAnchorRect(config.preset, detectedCutout, screenWidthPx, safeDensity)
            val dx = (config.offsetXDp * safeDensity).toInt()
            val dy = (config.offsetYDp * safeDensity).toInt()
            baseX = if (isLandscape && config.rotationDockMode == RotationDockMode.DOCK_SIDE) {
                (12f * safeDensity).toInt() + dx
            } else {
                (anchor.centerX - widthPx / 2) + dx
            }
            baseY = if (isLandscape && config.rotationDockMode == RotationDockMode.DOCK_SIDE) {
                ((screenHeightPx - heightPx) / 2) + dy
            } else {
                anchor.top + dy
            }
        }

        val clamped = clampBounds(baseX, baseY, widthPx, heightPx, screenWidthPx, screenHeightPx)
        return PillPlacement(
            xPx = clamped.first,
            yPx = clamped.second,
            widthPx = widthPx,
            heightPx = heightPx,
            cornerRadiusPx = cornerPx,
            isHiddenByOrientation = false
        )
    }

    fun clampBounds(
        xPx: Int,
        yPx: Int,
        widthPx: Int,
        heightPx: Int,
        screenWidthPx: Int,
        screenHeightPx: Int
    ): Pair<Int, Int> {
        val maxX = (screenWidthPx - widthPx).coerceAtLeast(0)
        val maxY = (screenHeightPx - heightPx).coerceAtLeast(0)
        return xPx.coerceIn(0, maxX) to yPx.coerceIn(0, maxY)
    }

    fun resolveAnchorRect(
        preset: CutoutPreset,
        detectedCutout: CutoutRect?,
        screenWidthPx: Int,
        density: Float
    ): CutoutRect {
        if (preset == CutoutPreset.AUTO_DETECT && detectedCutout != null && detectedCutout.width > 0) {
            return detectedCutout
        }
        val top = (6f * density).toInt()
        val height = (28f * density).toInt()
        return when (preset) {
            CutoutPreset.LEFT_PUNCH_HOLE -> {
                val left = (20f * density).toInt()
                val w = (28f * density).toInt()
                CutoutRect(left, top, left + w, top + height)
            }
            CutoutPreset.DUAL_PILL -> {
                val w = (72f * density).toInt()
                val left = (screenWidthPx - w) / 2
                CutoutRect(left, top, left + w, top + height)
            }
            CutoutPreset.TEARDROP_NOTCH -> {
                val w = (54f * density).toInt()
                val left = (screenWidthPx - w) / 2
                CutoutRect(left, 0, left + w, top + height)
            }
            CutoutPreset.CENTER_PUNCH_HOLE, CutoutPreset.AUTO_DETECT -> {
                val w = (28f * density).toInt()
                val left = (screenWidthPx - w) / 2
                CutoutRect(left, top, left + w, top + height)
            }
        }
    }
}
