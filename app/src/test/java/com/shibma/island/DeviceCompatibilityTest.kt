package com.shibma.island

import com.shibma.island.core.CutoutConfig
import com.shibma.island.core.CutoutPreset
import com.shibma.island.core.IslandMode
import com.shibma.island.core.LyricPlacement
import com.shibma.island.system.CutoutMath
import com.shibma.island.system.CutoutRect
import com.shibma.island.system.HorizontalAnchor
import com.shibma.island.system.LyricPlacementMath
import com.shibma.island.system.VerticalAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Automated cross-device geometry matrix simulating 10 diverse Android form factors
 * (Android 8 / API 26 through Android 16 / API 36) so placement, bounds, status-bar clearance,
 * and non-overlap invariants are verified without needing physical access to every phone.
 */
class DeviceCompatibilityTest {

    private data class DeviceProfile(
        val name: String,
        val widthPx: Int,
        val heightPx: Int,
        val density: Float,
        val statusBarPx: Int,
        val cutout: CutoutRect?,
        val expectValidCutout: Boolean,
        val expectedPresetCenter: Boolean
    )

    private val profiles = listOf(
        DeviceProfile("iQOO Z10x 5G (OriginOS 6)", 1080, 2408, 2.75f, 102, CutoutRect(504, 18, 576, 90), true, true),
        DeviceProfile("Samsung Galaxy S24 Ultra", 1440, 3120, 3.75f, 112, CutoutRect(674, 24, 766, 98), true, true),
        DeviceProfile("Google Pixel 9 Pro", 1280, 2856, 3.25f, 128, CutoutRect(596, 30, 684, 114), true, true),
        DeviceProfile("Dual-Pill Camera Phone", 1260, 2800, 3.0f, 110, CutoutRect(510, 20, 750, 96), true, true),
        DeviceProfile("Left Punch-Hole Phone", 1080, 2400, 3.0f, 104, CutoutRect(48, 22, 120, 94), true, false),
        DeviceProfile("Right Punch-Hole Phone", 1080, 2400, 3.0f, 104, CutoutRect(960, 22, 1032, 94), true, false),
        DeviceProfile("720p Teardrop Budget Phone", 720, 1600, 2.0f, 64, CutoutRect(310, 0, 410, 56), true, true),
        DeviceProfile("Compact No-Cutout API 26", 720, 1280, 2.0f, 48, null, false, true),
        DeviceProfile("Foldable Inner Screen / Tablet", 1812, 2176, 2.625f, 76, null, false, true),
        DeviceProfile("Broken OEM Waterfall Rect", 1080, 2400, 2.75f, 98, CutoutRect(0, 0, 1080, 640), false, true)
    )

    @Test
    fun cutoutValidationMatchesAllTenDeviceProfiles() {
        profiles.forEach { d ->
            val valid = CutoutMath.isValidTopCutout(d.cutout, d.widthPx)
            assertEquals("Cutout validity mismatch for ${d.name}", d.expectValidCutout, valid)
        }
    }

    @Test
    fun fullAndCompanionPlacementsStayInBoundsAcrossAllDevices() {
        profiles.forEach { d ->
            listOf(IslandMode.COMPANION, IslandMode.FULL_ISLAND).forEach { mode ->
                val cfg = CutoutConfig(
                    preset = CutoutPreset.AUTO_DETECT,
                    widthDp = 156f,
                    heightDp = 36f,
                    companionYDp = 52f
                )
                val p = CutoutMath.computePlacement(
                    mode = mode,
                    config = cfg,
                    screenWidthPx = d.widthPx,
                    screenHeightPx = d.heightPx,
                    density = d.density,
                    detectedCutout = d.cutout,
                    isLandscape = false,
                    isExpanded = false
                )
                assertFalse("${d.name} ($mode) should not hide in portrait", p.isHiddenByOrientation)
                assertTrue("${d.name} ($mode) width exceeds screen", p.widthPx in 64..d.widthPx)
                assertTrue("${d.name} ($mode) height invalid", p.heightPx in 1..d.heightPx)
                assertTrue("${d.name} ($mode) yPx out of bounds: ${p.yPx}", p.yPx in 0..(d.heightPx - p.heightPx))
                if (mode == IslandMode.FULL_ISLAND) {
                    assertEquals("${d.name} center gravity mismatch", d.expectedPresetCenter, p.useCenterGravity)
                } else {
                    assertTrue("${d.name} companion should center horizontally", p.useCenterGravity)
                }
            }
        }
    }

    @Test
    fun everyLyricPlacementStaysInBoundsAndClearsStatusBarAcrossAllDevices() {
        profiles.forEach { d ->
            val cutoutBottom = if (d.expectValidCutout) (d.cutout?.bottom ?: 0) else 0
            val expectedSafeTop = maxOf(d.statusBarPx, cutoutBottom, (28f * d.density).toInt()) + (8f * d.density).toInt()

            LyricPlacement.entries.forEach { place ->
                val layout = LyricPlacementMath.compute(
                    placement = place,
                    screenWidthPx = d.widthPx,
                    screenHeightPx = d.heightPx,
                    statusBarHeightPx = d.statusBarPx,
                    cutoutBottomPx = cutoutBottom,
                    density = d.density,
                    customXDp = 40f,
                    customYDp = 0f, // Intentionally extreme to verify clamping!
                    keepClearOfStatusBar = true
                )
                assertTrue("${d.name} / $place maxWidthPx invalid: ${layout.maxWidthPx}", layout.maxWidthPx in 100..d.widthPx)
                assertTrue("${d.name} / $place yPx negative: ${layout.yPx}", layout.yPx >= 0)
                assertTrue("${d.name} / $place yPx overflows screen: ${layout.yPx}", layout.yPx < d.heightPx)

                if (layout.verticalAnchor == VerticalAnchor.TOP) {
                    assertTrue(
                        "${d.name} / $place (${layout.yPx}) encroaches safe top ($expectedSafeTop)",
                        layout.yPx >= expectedSafeTop
                    )
                } else {
                    assertTrue(
                        "${d.name} / $place bottom anchor unexpected",
                        place == LyricPlacement.BOTTOM_FLOAT || place == LyricPlacement.BOTTOM_EDGE_LOW
                    )
                }

                when (place) {
                    LyricPlacement.LEFT_EDGE -> assertEquals("${d.name} LEFT_EDGE anchor", HorizontalAnchor.START, layout.horizontalAnchor)
                    LyricPlacement.RIGHT_EDGE -> assertEquals("${d.name} RIGHT_EDGE anchor", HorizontalAnchor.END, layout.horizontalAnchor)
                    LyricPlacement.BOTTOM_FLOAT, LyricPlacement.BOTTOM_EDGE_LOW -> assertEquals("${d.name} bottom anchor", VerticalAnchor.BOTTOM, layout.verticalAnchor)
                    else -> assertEquals("${d.name} centered anchor for $place", HorizontalAnchor.CENTER, layout.horizontalAnchor)
                }
            }
        }
    }

    @Test
    fun detachedLyricsAvoidPrimaryCompanionPillWhenBothAreVisible() {
        profiles.forEach { d ->
            val mainPillTopPx = (52f * d.density).toInt()
            val mainPillBottomPx = mainPillTopPx + (36f * d.density).toInt()

            val below = LyricPlacementMath.compute(
                placement = LyricPlacement.BELOW_CAMERA,
                screenWidthPx = d.widthPx,
                screenHeightPx = d.heightPx,
                statusBarHeightPx = d.statusBarPx,
                cutoutBottomPx = if (d.expectValidCutout) (d.cutout?.bottom ?: 0) else 0,
                density = d.density,
                customXDp = 0f,
                customYDp = 104f,
                keepClearOfStatusBar = true,
                avoidMainPillBottomPx = mainPillBottomPx
            )
            assertTrue(
                "${d.name}: BELOW_CAMERA lyrics (${below.yPx}) must sit below visible main pill ($mainPillBottomPx)",
                below.yPx > mainPillBottomPx
            )

            val midTop = LyricPlacementMath.compute(
                placement = LyricPlacement.MID_TOP,
                screenWidthPx = d.widthPx,
                screenHeightPx = d.heightPx,
                statusBarHeightPx = d.statusBarPx,
                cutoutBottomPx = if (d.expectValidCutout) (d.cutout?.bottom ?: 0) else 0,
                density = d.density,
                customXDp = 0f,
                customYDp = 104f,
                keepClearOfStatusBar = true,
                avoidMainPillBottomPx = mainPillBottomPx
            )
            assertTrue(
                "${d.name}: MID_TOP lyrics (${midTop.yPx}) must sit below BELOW_CAMERA (${below.yPx})",
                midTop.yPx > below.yPx
            )
        }
    }

    @Test
    fun customXyClampsExtremeNegativeAndOversizedCoordinates() {
        val layoutLow = LyricPlacementMath.compute(
            placement = LyricPlacement.CUSTOM_XY,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            statusBarHeightPx = 102,
            cutoutBottomPx = 90,
            density = 2.75f,
            customXDp = -999f,
            customYDp = -500f,
            keepClearOfStatusBar = true
        )
        assertTrue(layoutLow.xPx >= -360)
        assertTrue(layoutLow.yPx >= 102)

        val layoutHigh = LyricPlacementMath.compute(
            placement = LyricPlacement.CUSTOM_XY,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            statusBarHeightPx = 102,
            cutoutBottomPx = 90,
            density = 2.75f,
            customXDp = 999f,
            customYDp = 9999f,
            keepClearOfStatusBar = true
        )
        assertTrue(layoutHigh.xPx <= 360)
        assertTrue(layoutHigh.yPx < 2400)
    }

    @Test
    fun shortLandscapeOrSplitScreenHeightNeverProducesNegativeCoordinates() {
        LyricPlacement.entries.forEach { place ->
            val layout = LyricPlacementMath.compute(
                placement = place,
                screenWidthPx = 640,
                screenHeightPx = 320,
                statusBarHeightPx = 48,
                cutoutBottomPx = 40,
                density = 2.0f,
                customXDp = 0f,
                customYDp = 500f,
                keepClearOfStatusBar = true
            )
            assertTrue("$place xPx out of range on short screen", layout.xPx in -220..220)
            assertTrue("$place yPx out of range on short screen: ${layout.yPx}", layout.yPx in 0..319)
            assertTrue("$place maxWidthPx invalid on short screen", layout.maxWidthPx in 100..640)
        }
    }

    @Test
    fun companionCameraOverlapDetectionProtectsPhysicalCameraAcrossDevices() {
        val iqoo = CutoutRect(504, 18, 576, 90)
        // Centered pill overlapping iQOO punch-hole vertically & horizontally -> MUST split!
        assertTrue(CutoutMath.pillOverlapsCutout(pillLeftXPx = 300, pillWidthPx = 480, pillTopYPx = 12, pillHeightPx = 98, detectedCutout = iqoo, screenWidthPx = 1080))
        // Docked cleanly below status bar -> no split needed!
        assertFalse(CutoutMath.pillOverlapsCutout(pillLeftXPx = 300, pillWidthPx = 480, pillTopYPx = 132, pillHeightPx = 98, detectedCutout = iqoo, screenWidthPx = 1080))
        // Left punch-hole phone with centered pill -> no X overlap, no split needed!
        val leftHole = CutoutRect(48, 22, 120, 94)
        assertFalse(CutoutMath.pillOverlapsCutout(pillLeftXPx = 300, pillWidthPx = 480, pillTopYPx = 12, pillHeightPx = 98, detectedCutout = leftHole, screenWidthPx = 1080))
        // Dual pill centered -> MUST split!
        val dualPill = CutoutRect(460, 20, 620, 96)
        assertTrue(CutoutMath.pillOverlapsCutout(pillLeftXPx = 280, pillWidthPx = 520, pillTopYPx = 14, pillHeightPx = 98, detectedCutout = dualPill, screenWidthPx = 1080))
        // No cutout & broken OEM waterfall rect -> never split!
        assertFalse(CutoutMath.pillOverlapsCutout(300, 480, 12, 98, null, 1080))
        assertFalse(CutoutMath.pillOverlapsCutout(300, 480, 12, 98, CutoutRect(0, 0, 1080, 640), 1080))
    }

    @Test
    fun belowExpandedCardPresetClearsOriginIslandExpandedHeight() {
        profiles.forEach { d ->
            val layout = LyricPlacementMath.compute(
                placement = LyricPlacement.BELOW_EXPANDED_CARD,
                screenWidthPx = d.widthPx,
                screenHeightPx = d.heightPx,
                statusBarHeightPx = d.statusBarPx,
                cutoutBottomPx = if (d.expectValidCutout) (d.cutout?.bottom ?: 0) else 0,
                density = d.density,
                customXDp = 0f,
                customYDp = 212f,
                keepClearOfStatusBar = true
            )
            val minExpected = (212f * d.density).toInt()
            assertTrue("${d.name}: BELOW_EXPANDED_CARD (${layout.yPx}) should clear 212dp ($minExpected)", layout.yPx >= minExpected)
        }
    }
}
