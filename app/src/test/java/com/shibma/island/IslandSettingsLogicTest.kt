package com.shibma.island

import com.shibma.island.core.AppThemeStyle
import com.shibma.island.core.IslandMode
import com.shibma.island.core.IslandSettings
import com.shibma.island.core.LyricPlacement
import com.shibma.island.core.ThemeStyle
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
}
