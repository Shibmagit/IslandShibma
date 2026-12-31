package com.shibma.island.system

import com.shibma.island.core.LyricPlacement

enum class HorizontalAnchor { START, CENTER, END }
enum class VerticalAnchor { TOP, BOTTOM }

data class FloatingLyricLayout(
    val horizontalAnchor: HorizontalAnchor,
    val verticalAnchor: VerticalAnchor,
    val xPx: Int,
    val yPx: Int,
    val maxWidthPx: Int
)

/**
 * Pure Kotlin screen-coordinate math for the detached floating synced-lyrics window.
 * Keeps lyrics strictly inside screen bounds and cleanly clear of the native OS island /
 * camera punch-hole / status bar (and the primary pill when both are visible) on EVERY
 * Android phone resolution & density.
 */
object LyricPlacementMath {

    fun compute(
        placement: LyricPlacement,
        screenWidthPx: Int,
        screenHeightPx: Int,
        statusBarHeightPx: Int,
        cutoutBottomPx: Int,
        density: Float,
        customXDp: Float,
        customYDp: Float,
        keepClearOfStatusBar: Boolean,
        avoidMainPillBottomPx: Int = 0
    ): FloatingLyricLayout {
        val d = density.coerceAtLeast(0.5f)
        val marginPx = (10f * d).toInt()
        val estChipHeightPx = (34f * d).toInt()
        val safeScreenW = screenWidthPx.coerceAtLeast(160)
        val safeScreenH = screenHeightPx.coerceAtLeast(160)
        val availableWidthPx = (safeScreenW - marginPx * 2).coerceAtLeast(100)

        val rawSafeTopPx = (maxOf(statusBarHeightPx, cutoutBottomPx).coerceAtLeast((28f * d).toInt())) + (8f * d).toInt()
        val belowMainTopPx = if (avoidMainPillBottomPx > 0) {
            maxOf(rawSafeTopPx, avoidMainPillBottomPx + (6f * d).toInt())
        } else {
            rawSafeTopPx
        }
        val maxTopY = (safeScreenH - estChipHeightPx - marginPx).coerceAtLeast(0)

        return when (placement) {
            LyricPlacement.LEFT_EDGE -> FloatingLyricLayout(
                horizontalAnchor = HorizontalAnchor.START,
                verticalAnchor = VerticalAnchor.TOP,
                xPx = marginPx,
                yPx = belowMainTopPx.coerceAtMost(maxTopY),
                maxWidthPx = ((safeScreenW * 0.56f).toInt())
                    .coerceIn((120f * d).toInt().coerceAtMost(availableWidthPx), (240f * d).toInt().coerceAtMost(availableWidthPx))
            )
            LyricPlacement.RIGHT_EDGE -> FloatingLyricLayout(
                horizontalAnchor = HorizontalAnchor.END,
                verticalAnchor = VerticalAnchor.TOP,
                xPx = marginPx,
                yPx = belowMainTopPx.coerceAtMost(maxTopY),
                maxWidthPx = ((safeScreenW * 0.56f).toInt())
                    .coerceIn((120f * d).toInt().coerceAtMost(availableWidthPx), (240f * d).toInt().coerceAtMost(availableWidthPx))
            )
            LyricPlacement.MID_TOP -> FloatingLyricLayout(
                horizontalAnchor = HorizontalAnchor.CENTER,
                verticalAnchor = VerticalAnchor.TOP,
                xPx = 0,
                yPx = (belowMainTopPx + (46f * d).toInt()).coerceAtMost(maxTopY),
                maxWidthPx = availableWidthPx.coerceAtMost((340f * d).toInt())
            )
            LyricPlacement.BELOW_EXPANDED_CARD -> FloatingLyricLayout(
                horizontalAnchor = HorizontalAnchor.CENTER,
                verticalAnchor = VerticalAnchor.TOP,
                xPx = 0,
                yPx = maxOf(belowMainTopPx, (212f * d).toInt()).coerceAtMost(maxTopY),
                maxWidthPx = availableWidthPx.coerceAtMost((332f * d).toInt())
            )
            LyricPlacement.BOTTOM_FLOAT -> FloatingLyricLayout(
                horizontalAnchor = HorizontalAnchor.CENTER,
                verticalAnchor = VerticalAnchor.BOTTOM,
                xPx = 0,
                yPx = (86f * d).toInt().coerceAtMost(maxTopY),
                maxWidthPx = availableWidthPx.coerceAtMost((330f * d).toInt())
            )
            LyricPlacement.BOTTOM_EDGE_LOW -> FloatingLyricLayout(
                horizontalAnchor = HorizontalAnchor.CENTER,
                verticalAnchor = VerticalAnchor.BOTTOM,
                xPx = 0,
                yPx = (28f * d).toInt().coerceAtMost(maxTopY),
                maxWidthPx = availableWidthPx.coerceAtMost((330f * d).toInt())
            )
            LyricPlacement.CUSTOM_XY -> {
                val rawX = (customXDp * d).toInt()
                val rawY = (customYDp * d).toInt()
                val minY = (if (keepClearOfStatusBar) rawSafeTopPx else 0).coerceAtMost(maxTopY)
                val maxY = (safeScreenH - estChipHeightPx - (24f * d).toInt()).coerceAtLeast(minY)
                val maxX = (safeScreenW / 3).coerceAtLeast(0)
                FloatingLyricLayout(
                    horizontalAnchor = HorizontalAnchor.CENTER,
                    verticalAnchor = VerticalAnchor.TOP,
                    xPx = rawX.coerceIn(-maxX, maxX),
                    yPx = rawY.coerceIn(minY, maxY),
                    maxWidthPx = availableWidthPx.coerceAtMost((320f * d).toInt())
                )
            }
            LyricPlacement.BELOW_CAMERA, LyricPlacement.INSIDE_PILL -> FloatingLyricLayout(
                horizontalAnchor = HorizontalAnchor.CENTER,
                verticalAnchor = VerticalAnchor.TOP,
                xPx = 0,
                yPx = belowMainTopPx.coerceAtMost(maxTopY),
                maxWidthPx = availableWidthPx.coerceAtMost((316f * d).toInt())
            )
        }
    }
}
