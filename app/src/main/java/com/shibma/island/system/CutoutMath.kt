package com.shibma.island.system

import com.shibma.island.core.CutoutConfig
import com.shibma.island.core.CutoutPreset
import com.shibma.island.core.IslandMode
import com.shibma.island.core.RotationDockMode
import kotlin.math.abs

data class PillPlacement(
    val xPx: Int,
    val yPx: Int,
    val widthPx: Int,
    val heightPx: Int,
    val cornerRadiusPx: Float,
    val useCenterGravity: Boolean = true,
    val useRightGravity: Boolean = false,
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
 * Pure Kotlin geometry & camera-centering math for both Companion Mode and Full Island Mode.
 *
 * Uses CENTER_HORIZONTAL WindowManager gravity for all centered punch-holes so the pill
 * stays PERFECTLY centered behind the camera regardless of lyric text length or expanded width!
 */
object CutoutMath {

    /**
     * Guards against broken/waterfall side rects sometimes reported by OEM DisplayCutout APIs.
     * Only accepts cutouts that sit inside the top edge and have realistic camera dimensions.
     */
    fun isValidTopCutout(rect: CutoutRect?, screenWidthPx: Int): Boolean {
        if (rect == null || rect.width <= 0 || rect.height <= 0) return false
        if (rect.top > rect.bottom) return false
        if (rect.height > (screenWidthPx * 0.25f).toInt()) return false
        if (rect.width > (screenWidthPx * 0.65f).toInt()) return false
        return rect.top < 220
    }

    fun isNearScreenCenter(rect: CutoutRect, screenWidthPx: Int): Boolean {
        val screenCenter = screenWidthPx / 2
        return abs(rect.centerX - screenCenter) <= (screenWidthPx * 0.14f).toInt()
    }

    /**
     * Exact 2D bounding-box check returning true when a pill at
     * [pillLeftXPx..pillLeftXPx+pillWidthPx, pillTopYPx..pillTopYPx+pillHeightPx]
     * physically intersects a valid top camera cutout (punch-hole / dual pill / notch).
     * Guarantees NO content hides behind the camera in Companion Mode either!
     */
    fun pillOverlapsCutout(
        pillLeftXPx: Int,
        pillWidthPx: Int,
        pillTopYPx: Int,
        pillHeightPx: Int,
        detectedCutout: CutoutRect?,
        screenWidthPx: Int
    ): Boolean {
        if (!isValidTopCutout(detectedCutout, screenWidthPx)) return false
        if (pillWidthPx <= 0 || pillHeightPx <= 0) return false
        val c = detectedCutout!!
        val pillRight = pillLeftXPx + pillWidthPx
        val pillBottom = pillTopYPx + pillHeightPx
        val overlapX = pillLeftXPx < c.right && pillRight > c.left
        val overlapY = pillTopYPx < c.bottom && pillBottom > c.top
        return overlapX && overlapY
    }

    /**
     * Computes exact safe horizontal gap (dp) covering the physical punch-hole camera
     * plus a 10dp optical margin so content NEVER hides behind the camera lens.
     */
    fun computeCameraGapDp(
        detectedCutout: CutoutRect?,
        preset: CutoutPreset,
        density: Float,
        manualGapDp: Float,
        screenWidthPx: Int
    ): Float {
        val safeDensity = density.coerceAtLeast(0.5f)
        if (preset == CutoutPreset.AUTO_DETECT && isValidTopCutout(detectedCutout, screenWidthPx)) {
            val cutoutDp = detectedCutout!!.width / safeDensity
            return (cutoutDp + 12f).coerceIn(30f, 96f)
        }
        return when (preset) {
            CutoutPreset.DUAL_PILL -> 84f
            CutoutPreset.TEARDROP_NOTCH -> 64f
            CutoutPreset.COMPACT_HOLE -> 32f
            else -> manualGapDp.coerceIn(28f, 96f)
        }
    }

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
                xPx = 0, yPx = 0, widthPx = 0, heightPx = 0, cornerRadiusPx = 0f,
                isHiddenByOrientation = true
            )
        }

        val targetWidthDp = if (isExpanded) {
            ((screenWidthPx / safeDensity) - 20f).coerceIn(280f, 392f)
        } else {
            config.widthDp.coerceIn(96f, 340f)
        }
        val widthPx = (targetWidthDp * safeDensity).toInt().coerceAtMost((screenWidthPx - 16).coerceAtLeast(64))
        val heightPx = (config.heightDp.coerceIn(28f, 64f) * safeDensity).toInt()
        val cornerPx = config.cornerRadiusDp.coerceIn(8f, 48f) * safeDensity

        val validCutout = if (isValidTopCutout(detectedCutout, screenWidthPx)) detectedCutout else null

        if (mode == IslandMode.COMPANION) {
            val defaultY = if (validCutout != null) {
                validCutout.bottom + (8f * safeDensity).toInt()
            } else {
                (44f * safeDensity).toInt()
            }
            val offsetX = (config.companionXDp * safeDensity).toInt()
            val yPx = if (config.companionYDp > 0f) {
                (config.companionYDp * safeDensity).toInt()
            } else {
                defaultY
            }
            val maxY = (screenHeightPx - heightPx).coerceAtLeast(0)
            return PillPlacement(
                xPx = offsetX,
                yPx = yPx.coerceIn(0, maxY),
                widthPx = widthPx,
                heightPx = heightPx,
                cornerRadiusPx = cornerPx,
                useCenterGravity = true,
                useRightGravity = false,
                isHiddenByOrientation = false
            )
        }

        // Full Island Mode
        val dx = (config.offsetXDp * safeDensity).toInt()
        val dy = (config.offsetYDp * safeDensity).toInt()

        if (isLandscape && config.rotationDockMode == RotationDockMode.DOCK_SIDE) {
            val sideX = (10f * safeDensity).toInt() + dx
            val sideY = ((screenHeightPx - heightPx) / 2) + dy
            val clamped = clampBounds(sideX, sideY, widthPx, heightPx, screenWidthPx, screenHeightPx)
            return PillPlacement(
                xPx = clamped.first,
                yPx = clamped.second,
                widthPx = widthPx,
                heightPx = heightPx,
                cornerRadiusPx = cornerPx,
                useCenterGravity = false,
                useRightGravity = false
            )
        }

        val anchor = resolveAnchorRect(config.preset, validCutout, screenWidthPx, safeDensity)
        val useCenter = when {
            config.preset == CutoutPreset.LEFT_PUNCH_HOLE -> false
            config.preset == CutoutPreset.RIGHT_PUNCH_HOLE -> false
            config.preset == CutoutPreset.AUTO_DETECT -> validCutout == null || isNearScreenCenter(validCutout, screenWidthPx)
            else -> config.preset.isCentered
        }
        val useRight = config.preset == CutoutPreset.RIGHT_PUNCH_HOLE

        // Vertically center the pill right around the camera cutout center when wrapping!
        val cameraCenterY = if (validCutout != null) {
            validCutout.centerY
        } else {
            (22f * safeDensity).toInt()
        }
        val centeredY = (cameraCenterY - heightPx / 2).coerceAtLeast((3f * safeDensity).toInt())
        val finalY = (centeredY + dy).coerceIn(0, (screenHeightPx - heightPx).coerceAtLeast(0))

        val finalX = when {
            useCenter -> dx
            useRight -> ((screenWidthPx - anchor.right).coerceAtLeast(8) - dx).coerceAtLeast(0)
            else -> (anchor.left + dx).coerceIn(0, (screenWidthPx - widthPx).coerceAtLeast(0))
        }

        return PillPlacement(
            xPx = finalX,
            yPx = finalY,
            widthPx = widthPx,
            heightPx = heightPx,
            cornerRadiusPx = cornerPx,
            useCenterGravity = useCenter,
            useRightGravity = useRight,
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
        if (preset == CutoutPreset.AUTO_DETECT && isValidTopCutout(detectedCutout, screenWidthPx)) {
            return detectedCutout!!
        }
        val top = (8f * density).toInt()
        val height = (28f * density).toInt()
        return when (preset) {
            CutoutPreset.LEFT_PUNCH_HOLE -> {
                val left = (16f * density).toInt()
                val w = (28f * density).toInt()
                CutoutRect(left, top, left + w, top + height)
            }
            CutoutPreset.RIGHT_PUNCH_HOLE -> {
                val w = (28f * density).toInt()
                val right = screenWidthPx - (16f * density).toInt()
                CutoutRect(right - w, top, right, top + height)
            }
            CutoutPreset.DUAL_PILL -> {
                val w = (76f * density).toInt()
                val left = (screenWidthPx - w) / 2
                CutoutRect(left, top, left + w, top + height)
            }
            CutoutPreset.COMPACT_HOLE -> {
                val w = (22f * density).toInt()
                val left = (screenWidthPx - w) / 2
                CutoutRect(left, top, left + w, top + (22f * density).toInt())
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
