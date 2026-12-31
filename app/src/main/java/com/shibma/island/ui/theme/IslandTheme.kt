package com.shibma.island.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.isSystemInDarkTheme
import com.shibma.island.core.ThemeStyle

private val LiquidGlassDarkColors = darkColorScheme(
    primary = Color(0xFF5EEAD4),
    onPrimary = Color(0xFF04201C),
    primaryContainer = Color(0xFF0D3B44),
    onPrimaryContainer = Color(0xFFB4FAF0),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF062133),
    secondaryContainer = Color(0xFF102A3E),
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = Color(0xFFA78BFA),
    background = Color(0xFF071117),
    onBackground = Color(0xFFECFEFF),
    surface = Color(0xFF0B1922),
    onSurface = Color(0xFFE6F6FA),
    surfaceVariant = Color(0xFF122734),
    onSurfaceVariant = Color(0xFF9AC0CE),
    outline = Color(0xFF284858),
    error = Color(0xFFFB7185),
    onError = Color(0xFF2B060D)
)

private val LiquidGlassLightColors = lightColorScheme(
    primary = Color(0xFF0D9488),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCCFBF1),
    onPrimaryContainer = Color(0xFF063733),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF082F49),
    tertiary = Color(0xFF6366F1),
    background = Color(0xFFF2F9FB),
    onBackground = Color(0xFF081B24),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0C222D),
    surfaceVariant = Color(0xFFE1EFF4),
    onSurfaceVariant = Color(0xFF3E6170),
    outline = Color(0xFFAFCAD4),
    error = Color(0xFFE11D48),
    onError = Color(0xFFFFFFFF)
)

data class IslandGlassPalette(
    val pillBackground: Color,
    val pillBorder: Color,
    val pillText: Color,
    val pillSubtext: Color,
    val accent: Color,
    val isDark: Boolean
)

fun glassPaletteFor(themeStyle: ThemeStyle, systemDark: Boolean): IslandGlassPalette {
    return when (themeStyle) {
        ThemeStyle.LIQUID_GLASS_DARK -> IslandGlassPalette(
            pillBackground = Color(0xE806121A),
            pillBorder = Color(0x4D5EEAD4),
            pillText = Color(0xFFF2FEFF),
            pillSubtext = Color(0xFFA5CED8),
            accent = Color(0xFF5EEAD4),
            isDark = true
        )
        ThemeStyle.LIQUID_GLASS_LIGHT -> IslandGlassPalette(
            pillBackground = Color(0xEBF2FBFC),
            pillBorder = Color(0x550D9488),
            pillText = Color(0xFF08212C),
            pillSubtext = Color(0xFF385E6C),
            accent = Color(0xFF0D9488),
            isDark = false
        )
        ThemeStyle.MATERIAL_YOU -> {
            if (systemDark) {
                IslandGlassPalette(
                    pillBackground = Color(0xEB0E1418),
                    pillBorder = Color(0x4480D8FF),
                    pillText = Color(0xFFF3F6F9),
                    pillSubtext = Color(0xFFB4C5CE),
                    accent = Color(0xFF5EEAD4),
                    isDark = true
                )
            } else {
                IslandGlassPalette(
                    pillBackground = Color(0xEEF4F8FA),
                    pillBorder = Color(0x44006A6A),
                    pillText = Color(0xFF102027),
                    pillSubtext = Color(0xFF455A64),
                    accent = Color(0xFF00796B),
                    isDark = false
                )
            }
        }
    }
}

@Composable
fun ShibmaIslandTheme(
    themeStyle: ThemeStyle = ThemeStyle.LIQUID_GLASS_DARK,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val colorScheme = when (themeStyle) {
        ThemeStyle.LIQUID_GLASS_DARK -> LiquidGlassDarkColors
        ThemeStyle.LIQUID_GLASS_LIGHT -> LiquidGlassLightColors
        ThemeStyle.MATERIAL_YOU -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            } else {
                if (systemDark) LiquidGlassDarkColors else LiquidGlassLightColors
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
