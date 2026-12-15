package com.slopnotes.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.data.prefs.ThemeMode
import com.slopnotes.app.data.prefs.UserPreferences

val LocalDyslexiaMode = staticCompositionLocalOf { false }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalBubbleDensity = staticCompositionLocalOf { BubbleDensity.NORMAL }

private val LightColorScheme = lightColorScheme(
    primary = AccentLight,
    background = LightBackground,
    surface = LightSurface,
    surfaceContainerLow = LightBubble,
    surfaceContainer = LightBubble,
    surfaceContainerHigh = LightBubble,
)

private val LightDyslexiaColorScheme = lightColorScheme(
    primary = AccentLight,
    background = LightDyslexiaBackground,
    surface = LightDyslexiaBackground,
    onBackground = LightDyslexiaOnSurface,
    onSurface = LightDyslexiaOnSurface,
    surfaceContainerLow = Color(0xFFF3EFE6),
    surfaceContainer = Color(0xFFF3EFE6),
    surfaceContainerHigh = Color(0xFFFFFFFF),
)

private val DarkColorScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = Color(0xFF003731),
    background = DarkBackground,
    surface = DarkSurface,
    surfaceContainerLow = DarkBubble,
    surfaceContainer = DarkBubble,
    surfaceContainerHigh = DarkBubble,
)

private val AmoledColorScheme = darkColorScheme(
    primary = AccentDark,
    onPrimary = Color(0xFF003731),
    background = AmoledBackground,
    surface = AmoledBackground,
    surfaceVariant = AmoledSurfaceHigh,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = AmoledSurfaceLow,
    surfaceContainer = AmoledSurfaceLow,
    surfaceContainerHigh = AmoledSurfaceHigh,
    surfaceContainerHighest = AmoledSurfaceHigh,
)

private val SepiaColorScheme = lightColorScheme(
    primary = SepiaPrimary,
    onPrimary = SepiaOnPrimary,
    primaryContainer = SepiaPrimaryContainer,
    onPrimaryContainer = SepiaOnPrimaryContainer,
    secondary = SepiaSecondary,
    secondaryContainer = SepiaSecondaryContainer,
    onSecondaryContainer = SepiaOnSecondaryContainer,
    tertiary = SepiaTertiary,
    background = SepiaBackground,
    onBackground = SepiaOnSurface,
    surface = SepiaSurface,
    onSurface = SepiaOnSurface,
    onSurfaceVariant = SepiaOnSurfaceVariant,
    surfaceContainerLowest = SepiaSurfaceLowest,
    surfaceContainerLow = SepiaSurface,
    surfaceContainer = SepiaSurfaceContainer,
    surfaceContainerHigh = SepiaBubble,
    surfaceContainerHighest = SepiaSurfaceHighest,
    outline = SepiaOutline,
    outlineVariant = SepiaOutlineVariant,
)

/** Whether [mode] resolves to a dark appearance, given the current system setting. */
@Composable
fun ThemeMode.isDark(): Boolean = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT, ThemeMode.SEPIA -> false
    ThemeMode.DARK, ThemeMode.AMOLED -> true
}

private fun colorSchemeFor(mode: ThemeMode, systemDark: Boolean, dyslexiaMode: Boolean): ColorScheme {
    val lightScheme = if (dyslexiaMode) LightDyslexiaColorScheme else LightColorScheme
    return when (mode) {
        ThemeMode.SYSTEM -> if (systemDark) DarkColorScheme else lightScheme
        ThemeMode.LIGHT -> lightScheme
        ThemeMode.DARK -> DarkColorScheme
        ThemeMode.AMOLED -> AmoledColorScheme
        ThemeMode.SEPIA -> SepiaColorScheme
    }
}

@Composable
fun SlopNotesTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dyslexiaMode: Boolean = false,
    fontScale: Float = UserPreferences.DEFAULT_FONT_SCALE,
    bubbleDensity: BubbleDensity = BubbleDensity.NORMAL,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val colorScheme = colorSchemeFor(themeMode, systemDark, dyslexiaMode)
    val typography = remember(dyslexiaMode) { buildTypography(dyslexiaMode) }
    val baseDensity = LocalDensity.current
    val clampedScale = fontScale.coerceIn(UserPreferences.MIN_FONT_SCALE, UserPreferences.MAX_FONT_SCALE)
    val scaledDensity = remember(baseDensity, clampedScale) {
        Density(density = baseDensity.density, fontScale = baseDensity.fontScale * clampedScale)
    }

    CompositionLocalProvider(
        LocalDensity provides scaledDensity,
        LocalDyslexiaMode provides dyslexiaMode,
        LocalReduceMotion provides reduceMotion,
        LocalBubbleDensity provides bubbleDensity,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
