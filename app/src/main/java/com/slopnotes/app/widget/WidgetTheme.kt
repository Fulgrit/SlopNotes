package com.slopnotes.app.widget

import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import com.slopnotes.app.data.prefs.ThemeMode
import com.slopnotes.app.ui.theme.AccentDark
import com.slopnotes.app.ui.theme.AccentLight
import com.slopnotes.app.ui.theme.AmoledBackground
import com.slopnotes.app.ui.theme.AmoledSurfaceHigh
import com.slopnotes.app.ui.theme.DarkBackground
import com.slopnotes.app.ui.theme.DarkBubble
import com.slopnotes.app.ui.theme.LightBackground
import com.slopnotes.app.ui.theme.LightBubble
import com.slopnotes.app.ui.theme.SepiaBackground
import com.slopnotes.app.ui.theme.SepiaBubble
import com.slopnotes.app.ui.theme.SepiaOnPrimary
import com.slopnotes.app.ui.theme.SepiaOnSurface
import com.slopnotes.app.ui.theme.SepiaOnSurfaceVariant
import com.slopnotes.app.ui.theme.SepiaPrimary
import androidx.glance.color.ColorProvider as DayNightColorProvider

internal data class WidgetPalette(
    val background: ColorProvider,
    val surface: ColorProvider,
    val textPrimary: ColorProvider,
    val textSecondary: ColorProvider,
    val primary: ColorProvider,
    val onPrimary: ColorProvider,
    val secondaryBg: ColorProvider,
    val onSecondary: ColorProvider,
)

internal fun widgetPaletteFor(mode: ThemeMode): WidgetPalette = when (mode) {
    ThemeMode.SYSTEM -> WidgetPalette(
        background = DayNightColorProvider(day = LightBackground, night = DarkBackground),
        surface = DayNightColorProvider(day = LightBubble, night = DarkBubble),
        textPrimary = DayNightColorProvider(day = Color(0xFF1A1C1B), night = Color(0xFFE6E9E7)),
        textSecondary = DayNightColorProvider(day = Color(0xFF5A615E), night = Color(0xFFA0ABA6)),
        primary = DayNightColorProvider(day = AccentLight, night = AccentDark),
        onPrimary = DayNightColorProvider(day = Color.White, night = Color(0xFF003731)),
        secondaryBg = DayNightColorProvider(day = Color(0xFFE2EAE7), night = Color(0xFF28312E)),
        onSecondary = DayNightColorProvider(day = Color(0xFF1A1C1B), night = Color(0xFFE6E9E7)),
    )
    ThemeMode.LIGHT -> WidgetPalette(
        background = ColorProvider(LightBackground),
        surface = ColorProvider(LightBubble),
        textPrimary = ColorProvider(Color(0xFF1A1C1B)),
        textSecondary = ColorProvider(Color(0xFF5A615E)),
        primary = ColorProvider(AccentLight),
        onPrimary = ColorProvider(Color.White),
        secondaryBg = ColorProvider(Color(0xFFE2EAE7)),
        onSecondary = ColorProvider(Color(0xFF1A1C1B)),
    )
    ThemeMode.DARK -> WidgetPalette(
        background = ColorProvider(DarkBackground),
        surface = ColorProvider(DarkBubble),
        textPrimary = ColorProvider(Color(0xFFE6E9E7)),
        textSecondary = ColorProvider(Color(0xFFA0ABA6)),
        primary = ColorProvider(AccentDark),
        onPrimary = ColorProvider(Color(0xFF003731)),
        secondaryBg = ColorProvider(Color(0xFF28312E)),
        onSecondary = ColorProvider(Color(0xFFE6E9E7)),
    )
    ThemeMode.AMOLED -> WidgetPalette(
        background = ColorProvider(AmoledBackground),
        surface = ColorProvider(AmoledSurfaceHigh),
        textPrimary = ColorProvider(Color(0xFFF0F0F0)),
        textSecondary = ColorProvider(Color(0xFFA0A0A0)),
        primary = ColorProvider(AccentDark),
        onPrimary = ColorProvider(Color(0xFF003731)),
        secondaryBg = ColorProvider(Color(0xFF1E1E1E)),
        onSecondary = ColorProvider(Color(0xFFF0F0F0)),
    )
    ThemeMode.SEPIA -> WidgetPalette(
        background = ColorProvider(SepiaBackground),
        surface = ColorProvider(SepiaBubble),
        textPrimary = ColorProvider(SepiaOnSurface),
        textSecondary = ColorProvider(SepiaOnSurfaceVariant),
        primary = ColorProvider(SepiaPrimary),
        onPrimary = ColorProvider(SepiaOnPrimary),
        secondaryBg = ColorProvider(Color(0xFFE2D4B7)),
        onSecondary = ColorProvider(SepiaOnSurface),
    )
}
