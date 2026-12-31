package com.shibma.island

import com.shibma.island.core.CutoutConfig
import com.shibma.island.core.CutoutPreset
import com.shibma.island.core.IslandMode
import com.shibma.island.core.RotationDockMode
import com.shibma.island.system.CutoutMath
import com.shibma.island.system.CutoutRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CutoutMathTest {

    @Test
    fun companionModeUsesCenterGravityAndRespectsVerticalDock() {
        val cfg = CutoutConfig(companionXDp = 12f, companionYDp = 64f, widthDp = 160f)
        val p = CutoutMath.computePlacement(
            mode = IslandMode.COMPANION,
            config = cfg,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            density = 3f,
            detectedCutout = CutoutRect(500, 10, 580, 90),
            isLandscape = false,
            isExpanded = false
        )
        assertFalse(p.isHiddenByOrientation)
        assertTrue(p.useCenterGravity)
        assertEquals(36, p.xPx)
        assertEquals(192, p.yPx)
    }

    @Test
    fun fullIslandLocksCenterGravityBehindCenterCamera() {
        val cutout = CutoutRect(left = 500, top = 16, right = 580, bottom = 96)
        val cfg = CutoutConfig(preset = CutoutPreset.AUTO_DETECT, widthDp = 156f, heightDp = 36f, offsetXDp = 0f, offsetYDp = 0f)
        val p = CutoutMath.computePlacement(
            mode = IslandMode.FULL_ISLAND,
            config = cfg,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            density = 3f,
            detectedCutout = cutout,
            isLandscape = false,
            isExpanded = false
        )
        assertTrue(p.useCenterGravity)
        assertEquals(0, p.xPx)
        // Pill height = 36*3 = 108px, camera centerY = 56px -> clamped safely above top edge
        assertTrue(p.yPx in 0..30)
    }

    @Test
    fun rejectsBrokenOrSideWaterfallCutoutRect() {
        // Fake giant waterfall rect reported by some OEMs on left edge
        val giant = CutoutRect(left = 0, top = 0, right = 1080, bottom = 600)
        assertFalse(CutoutMath.isValidTopCutout(giant, 1080))
        // Empty rect
        assertFalse(CutoutMath.isValidTopCutout(CutoutRect(0, 0, 0, 0), 1080))
        // Valid iQOO Z10x style center punch-hole
        assertTrue(CutoutMath.isValidTopCutout(CutoutRect(504, 18, 576, 90), 1080))
    }

    @Test
    fun rightPunchHoleUsesRightGravity() {
        val cfg = CutoutConfig(preset = CutoutPreset.RIGHT_PUNCH_HOLE)
        val p = CutoutMath.computePlacement(
            mode = IslandMode.FULL_ISLAND,
            config = cfg,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            density = 3f,
            detectedCutout = null,
            isLandscape = false,
            isExpanded = false
        )
        assertFalse(p.useCenterGravity)
        assertTrue(p.useRightGravity)
    }

    @Test
    fun autoHidesInLandscapeWhenConfigured() {
        val cfg = CutoutConfig(rotationDockMode = RotationDockMode.AUTO_HIDE_LANDSCAPE)
        val p = CutoutMath.computePlacement(
            mode = IslandMode.COMPANION,
            config = cfg,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            density = 3f,
            detectedCutout = null,
            isLandscape = true,
            isExpanded = false
        )
        assertTrue(p.isHiddenByOrientation)
    }

    @Test
    fun docksOnSideEdgeInLandscapeWhenEnabled() {
        val cfg = CutoutConfig(rotationDockMode = RotationDockMode.DOCK_SIDE)
        val p = CutoutMath.computePlacement(
            mode = IslandMode.FULL_ISLAND,
            config = cfg,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            density = 3f,
            detectedCutout = null,
            isLandscape = true,
            isExpanded = false
        )
        assertFalse(p.isHiddenByOrientation)
        assertFalse(p.useCenterGravity)
        assertTrue(p.xPx < 100)
    }

    @Test
    fun computesCameraGapWithSafetyMargin() {
        val iQooCutout = CutoutRect(left = 504, top = 18, right = 576, bottom = 90) // 72px = 24dp @ 3x
        val gap = CutoutMath.computeCameraGapDp(iQooCutout, CutoutPreset.AUTO_DETECT, 3f, 40f, 1080)
        assertEquals(36f, gap, 0.1f)
        val dualGap = CutoutMath.computeCameraGapDp(null, CutoutPreset.DUAL_PILL, 3f, 40f, 1080)
        assertEquals(84f, dualGap, 0.1f)
    }
}
