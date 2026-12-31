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
import com.shibma.island.core.AppThemeStyle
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
    background = Color(0xFF05080D),
    onBackground = Color(0xFFF1F7FB),
    surface = Color(0xFF0C121A),
    onSurface = Color(0xFFEAF3F8),
    surfaceVariant = Color(0xFF131D29),
    onSurfaceVariant = Color(0xFF8FA4B5),
    outline = Color(0xFF213244),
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
    background = Color(0xFFF0F5F9),
    onBackground = Color(0xFF081922),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0C202B),
    surfaceVariant = Color(0xFFE2ECF2),
    onSurfaceVariant = Color(0xFF476273),
    outline = Color(0xFFB6CAD6),
    error = Color(0xFFE11D48),
    onError = Color(0xFFFFFFFF)
)

private val SolidBlackColors = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF1C1C1E),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF0A84FF),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF1A1D24),
    onSecondaryContainer = Color(0xFFD6E6FF),
    tertiary = Color(0xFF30D158),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0D0D0F),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF19191C),
    onSurfaceVariant = Color(0xFF98989F),
    outline = Color(0xFF2C2C2E),
    error = Color(0xFFFF453A),
    onError = Color(0xFFFFFFFF)
)

/**
 * Full optical & visual style profile for every island theme (including phone-inspired islands).
 */
data class IslandGlassPalette(
    val pillBackground: Color,
    val pillBorder: Color,
    val pillText: Color,
    val pillSubtext: Color,
    val accent: Color,
    val isDark: Boolean,
    val useOpticalLiquidGlass: Boolean = false,
    val blurRadiusPx: Int = 0,
    val refractionStrength: Float = 0f,
    val chromaStrength: Float = 0f,
    val baseOpacity: Float = 1f,
    val borderWidthDp: Float = 0.7f,
    val isGlyphDotted: Boolean = false,
    val bottomGlowAccent: Boolean = false,
    val compactHorizontalPaddingDp: Float = 12f
) {
    /** Unified inner lyrics panel background derived STRICTLY from the active theme! */
    val lyricsPanelBg: Color
        get() = if (isDark) {
            Color(
                red = (pillBackground.red * 0.55f + accent.red * 0.06f).coerceIn(0f, 1f),
                green = (pillBackground.green * 0.55f + accent.green * 0.06f).coerceIn(0f, 1f),
                blue = (pillBackground.blue * 0.55f + accent.blue * 0.06f).coerceIn(0f, 1f),
                alpha = if (useOpticalLiquidGlass) 0.50f else 0.72f
            )
        } else {
            Color(
                red = (pillBackground.red * 0.90f + accent.red * 0.08f).coerceIn(0f, 1f),
                green = (pillBackground.green * 0.90f + accent.green * 0.08f).coerceIn(0f, 1f),
                blue = (pillBackground.blue * 0.90f + accent.blue * 0.08f).coerceIn(0f, 1f),
                alpha = 0.56f
            )
        }

    val activeLyricHighlightBg: Color
        get() = accent.copy(alpha = if (isDark) 0.16f else 0.13f)
}

fun glassPaletteFor(
    themeStyle: ThemeStyle,
    systemDark: Boolean,
    customAccentArgb: Int = 0xFF5EEAD4.toInt(),
    opacityOverride: Float = 0.90f,
    refractionOverride: Float = 0.9f,
    blurOverride: Int = 34
): IslandGlassPalette {
    val customAccent = Color(customAccentArgb)
    return when (themeStyle) {
        ThemeStyle.LIQUID_GLASS_DARK -> IslandGlassPalette(
            pillBackground = Color(0xFF08121B),
            pillBorder = Color(0x669CECFB),
            pillText = Color(0xFFF5FEFF),
            pillSubtext = Color(0xFFB3CFD9),
            accent = Color(0xFF5EEAD4),
            isDark = true,
            useOpticalLiquidGlass = true,
            blurRadiusPx = blurOverride,
            refractionStrength = refractionOverride,
            chromaStrength = 1.0f,
            baseOpacity = opacityOverride,
            borderWidthDp = 0.8f
        )
        ThemeStyle.LIQUID_GLASS_LIGHT -> IslandGlassPalette(
            pillBackground = Color(0xFFF2FAFD),
            pillBorder = Color(0x88FFFFFF),
            pillText = Color(0xFF081C26),
            pillSubtext = Color(0xFF345666),
            accent = Color(0xFF0284C7),
            isDark = false,
            useOpticalLiquidGlass = true,
            blurRadiusPx = blurOverride,
            refractionStrength = refractionOverride,
            chromaStrength = 1.05f,
            baseOpacity = (opacityOverride * 0.88f).coerceIn(0.72f, 0.94f),
            borderWidthDp = 0.9f
        )
        ThemeStyle.IOS_CLEAR_GLASS -> IslandGlassPalette(
            pillBackground = Color(0xFFEAF3FA),
            pillBorder = Color(0xB8FFFFFF),
            pillText = Color(0xFF07131D),
            pillSubtext = Color(0xFF355066),
            accent = Color(0xFF0A84FF),
            isDark = false,
            useOpticalLiquidGlass = true,
            blurRadiusPx = (blurOverride * 1.15f).toInt().coerceAtMost(80),
            refractionStrength = (refractionOverride * 1.25f).coerceAtMost(1.8f),
            chromaStrength = 1.25f,
            baseOpacity = 0.72f,
            borderWidthDp = 1.0f
        )
        ThemeStyle.IOS_DYNAMIC_BLACK -> IslandGlassPalette(
            pillBackground = Color(0xFF000000),
            pillBorder = Color(0x28FFFFFF),
            pillText = Color(0xFFFFFFFF),
            pillSubtext = Color(0xFF98989F),
            accent = Color(0xFF30D158),
            isDark = true,
            useOpticalLiquidGlass = false,
            blurRadiusPx = 0,
            baseOpacity = 1.0f,
            borderWidthDp = 0.5f,
            compactHorizontalPaddingDp = 14f
        )
        ThemeStyle.VIVO_ORIGIN_ISLAND -> IslandGlassPalette(
            pillBackground = Color(0xF50B0D12),
            pillBorder = Color(0x30A5F3FC),
            pillText = Color(0xFFF8FAFC),
            pillSubtext = Color(0xFF94A3B8),
            accent = Color(0xFF38BDF8),
            isDark = true,
            useOpticalLiquidGlass = false,
            blurRadiusPx = 16,
            baseOpacity = 0.94f,
            borderWidthDp = 0.6f,
            bottomGlowAccent = true
        )
        ThemeStyle.REALME_MINI_CAPSULE -> IslandGlassPalette(
            pillBackground = Color(0xFA08090B),
            pillBorder = Color(0x40FFC83D),
            pillText = Color(0xFFFFFFFF),
            pillSubtext = Color(0xFFB5B9C4),
            accent = Color(0xFFFFC83D),
            isDark = true,
            useOpticalLiquidGlass = false,
            blurRadiusPx = 0,
            baseOpacity = 0.98f,
            borderWidthDp = 0.7f,
            compactHorizontalPaddingDp = 12f
        )
        ThemeStyle.REDMI_HYPER_ISLAND -> IslandGlassPalette(
            pillBackground = Color(0xF7111216),
            pillBorder = Color(0x33FFFFFF),
            pillText = Color(0xFFFDFDFE),
            pillSubtext = Color(0xFFA1A6B2),
            accent = Color(0xFFFF6900),
            isDark = true,
            useOpticalLiquidGlass = false,
            blurRadiusPx = 12,
            baseOpacity = 0.96f,
            borderWidthDp = 0.6f
        )
        ThemeStyle.SAMSUNG_NOW_BAR -> IslandGlassPalette(
            pillBackground = Color(0xE8171C28),
            pillBorder = Color(0x4589B4FA),
            pillText = Color(0xFFF4F7FF),
            pillSubtext = Color(0xFFA6B4D0),
            accent = Color(0xFF60A5FA),
            isDark = true,
            useOpticalLiquidGlass = true,
            blurRadiusPx = (blurOverride * 0.8f).toInt().coerceAtLeast(14),
            refractionStrength = 0.45f,
            chromaStrength = 0.35f,
            baseOpacity = 0.92f,
            borderWidthDp = 0.7f,
            bottomGlowAccent = true
        )
        ThemeStyle.NOTHING_GLYPH -> IslandGlassPalette(
            pillBackground = Color(0xFF0A0A0A),
            pillBorder = Color(0x42FFFFFF),
            pillText = Color(0xFFFFFFFF),
            pillSubtext = Color(0xFFB0B0B0),
            accent = Color(0xFFD71921),
            isDark = true,
            useOpticalLiquidGlass = false,
            blurRadiusPx = 0,
            baseOpacity = 1.0f,
            borderWidthDp = 0.8f,
            isGlyphDotted = true
        )
        ThemeStyle.AURORA_EMERALD -> IslandGlassPalette(
            pillBackground = Color(0xFF061B23),
            pillBorder = Color(0x665EEAD4),
            pillText = Color(0xFFECFEFF),
            pillSubtext = Color(0xFF99E0DE),
            accent = Color(0xFF2DD4BF),
            isDark = true,
            useOpticalLiquidGlass = true,
            blurRadiusPx = blurOverride,
            refractionStrength = refractionOverride,
            chromaStrength = 0.95f,
            baseOpacity = opacityOverride,
            borderWidthDp = 0.8f
        )
        ThemeStyle.CUSTOM_SOLID_COLOR -> IslandGlassPalette(
            pillBackground = Color(0xFF0B0B0E),
            pillBorder = customAccent.copy(alpha = 0.55f),
            pillText = Color(0xFFFFFFFF),
            pillSubtext = Color(0xFFC4C8D0),
            accent = customAccent,
            isDark = true,
            useOpticalLiquidGlass = opacityOverride < 0.88f,
            blurRadiusPx = if (opacityOverride < 0.88f) blurOverride else 0,
            refractionStrength = if (opacityOverride < 0.88f) refractionOverride * 0.8f else 0f,
            chromaStrength = if (opacityOverride < 0.88f) 0.7f else 0f,
            baseOpacity = opacityOverride,
            borderWidthDp = 0.9f
        )
        ThemeStyle.MATERIAL_YOU -> {
            if (systemDark) {
                IslandGlassPalette(
                    pillBackground = Color(0xFF0E1418),
                    pillBorder = Color(0x4D80D8FF),
                    pillText = Color(0xFFF3F6F9),
                    pillSubtext = Color(0xFFB4C5CE),
                    accent = Color(0xFF5EEAD4),
                    isDark = true,
                    useOpticalLiquidGlass = true,
                    blurRadiusPx = (blurOverride * 0.7f).toInt().coerceAtLeast(12),
                    refractionStrength = 0.5f,
                    chromaStrength = 0.45f,
                    baseOpacity = 0.84f
                )
            } else {
                IslandGlassPalette(
                    pillBackground = Color(0xFFF4F8FA),
                    pillBorder = Color(0x55006A6A),
                    pillText = Color(0xFF102027),
                    pillSubtext = Color(0xFF455A64),
                    accent = Color(0xFF00796B),
                    isDark = false,
                    useOpticalLiquidGlass = true,
                    blurRadiusPx = (blurOverride * 0.7f).toInt().coerceAtLeast(12),
                    refractionStrength = 0.5f,
                    chromaStrength = 0.45f,
                    baseOpacity = 0.68f
                )
            }
        }
    }
}

/**
 * App-only Material 3 theme — completely separated from the Island overlay theme!
 */
@Composable
fun ShibmaIslandTheme(
    appThemeStyle: AppThemeStyle = AppThemeStyle.DARK,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val colorScheme = when (appThemeStyle) {
        AppThemeStyle.SYSTEM -> if (systemDark) LiquidGlassDarkColors else LiquidGlassLightColors
        AppThemeStyle.DARK -> LiquidGlassDarkColors
        AppThemeStyle.LIGHT -> LiquidGlassLightColors
        AppThemeStyle.AMOLED -> SolidBlackColors
        AppThemeStyle.MATERIAL_YOU -> {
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
