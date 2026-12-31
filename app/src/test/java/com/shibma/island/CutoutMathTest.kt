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
    fun companionModeRespectsHorizontalClamping() {
        val cfg = CutoutConfig(companionXDp = 900f, companionYDp = 64f, widthDp = 160f)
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
        assertTrue(p.xPx + p.widthPx <= 1080)
        assertEquals(192, p.yPx)
    }

    @Test
    fun fullIslandCentersAroundDetectedCutout() {
        val cutout = CutoutRect(left = 500, top = 12, right = 580, bottom = 92)
        val cfg = CutoutConfig(preset = CutoutPreset.AUTO_DETECT, widthDp = 160f, offsetXDp = 0f, offsetYDp = 0f)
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
        assertEquals(cutout.centerX, p.xPx + p.widthPx / 2)
        assertEquals(cutout.top, p.yPx)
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
        assertTrue(p.xPx < 100)
    }
}
