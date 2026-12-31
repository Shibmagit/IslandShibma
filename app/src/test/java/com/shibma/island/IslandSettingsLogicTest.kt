package com.shibma.island

import com.shibma.island.core.AppThemeStyle
import com.shibma.island.core.IslandActivity
import com.shibma.island.core.IslandMode
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.LyricPlacement
import com.shibma.island.core.ThemeStyle
import com.shibma.island.core.TrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandSettingsLogicTest {

    @Test
    fun lyricsEnabledForCurrentModeTracksEachModeIndependently() {
        val base = IslandSettings(
            islandMode = IslandMode.COMPANION,
            showLyricsInCompanion = false,
            showLyricsInFullMode = true
        )
        assertFalse(base.lyricsEnabledForCurrentMode)
        assertTrue(base.copy(islandMode = IslandMode.FULL_ISLAND).lyricsEnabledForCurrentMode)

        val flipped = base.copy(
            islandMode = IslandMode.COMPANION,
            showLyricsInCompanion = true,
            showLyricsInFullMode = false
        )
        assertTrue(flipped.lyricsEnabledForCurrentMode)
        assertFalse(flipped.copy(islandMode = IslandMode.FULL_ISLAND).lyricsEnabledForCurrentMode)
    }

    @Test
    fun appThemeAndIslandThemeRemainCompletelyIndependent() {
        val s = IslandSettings(
            appThemeStyle = AppThemeStyle.AMOLED,
            themeStyle = ThemeStyle.IOS_CLEAR_GLASS
        )
        val updatedIsland = s.copy(themeStyle = ThemeStyle.REALME_MINI_CAPSULE)
        assertEquals(AppThemeStyle.AMOLED, updatedIsland.appThemeStyle)
        assertEquals(ThemeStyle.REALME_MINI_CAPSULE, updatedIsland.themeStyle)

        val updatedApp = updatedIsland.copy(appThemeStyle = AppThemeStyle.LIGHT)
        assertEquals(AppThemeStyle.LIGHT, updatedApp.appThemeStyle)
        assertEquals(ThemeStyle.REALME_MINI_CAPSULE, updatedApp.themeStyle)
    }

    @Test
    fun duplicateSongInfoAndLyricVisualTogglesDefaultSafely() {
        val defaults = IslandSettings()
        assertFalse(defaults.hideDuplicateSongInfo)
        assertTrue(defaults.showLyricAlbumArt)
        assertTrue(defaults.showLyricSoundwave)
        assertFalse(defaults.companionCenteredOverCamera)
        assertEquals(LyricPlacement.BELOW_CAMERA, defaults.lyricPlacement)
        assertEquals(7, LyricPlacement.entries.size)
    }

    @Test
    fun hidingDuplicateSongInfoDoesNotDisableArtOrWavePreferences() {
        val s = IslandSettings(
            hideDuplicateSongInfo = true,
            showLyricAlbumArt = false,
            showLyricSoundwave = true
        )
        assertTrue(s.hideDuplicateSongInfo)
        assertFalse(s.showLyricAlbumArt)
        assertTrue(s.showLyricSoundwave)
    }

    @Test
    fun hideDuplicateSongInfoAlwaysHidesCompanionMediaPillEvenBeforeLyricsLoad() {
        val mediaNoLyrics = IslandActivity.MediaAndLyrics(
            track = TrackInfo("k1", "Song", "Artist", "", "com.spotify.music", 180_000L, 10_000L, 0L, 1f, true),
            lyrics = null,
            activeLineIndex = -1
        )
        val otp = IslandActivity.OtpAlert("o1", "482913", "Messages", "OTP 482913")
        val settings = IslandSettings(islandMode = IslandMode.COMPANION, hideDuplicateSongInfo = true)

        assertTrue(settings.shouldHideMainCompanionPill(mediaNoLyrics, isExpanded = false))
        assertFalse(settings.shouldHideMainCompanionPill(mediaNoLyrics, isExpanded = true))
        assertFalse(settings.shouldHideMainCompanionPill(otp, isExpanded = false))
        assertFalse(settings.copy(islandMode = IslandMode.FULL_ISLAND).shouldHideMainCompanionPill(mediaNoLyrics, isExpanded = false))
        assertFalse(settings.copy(hideDuplicateSongInfo = false).shouldHideMainCompanionPill(mediaNoLyrics, isExpanded = false))
        assertEquals(212f, settings.lyricCustomYDp, 0.01f)
    }
}
