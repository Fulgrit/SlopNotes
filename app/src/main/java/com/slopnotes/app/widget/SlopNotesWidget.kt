package com.slopnotes.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.slopnotes.app.MainActivity
import com.slopnotes.app.R
import com.slopnotes.app.data.prefs.ThemeMode
import com.slopnotes.app.ui.quicknote.QuickNoteActivity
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

private data class WidgetPalette(
    val background: ColorProvider,
    val surface: ColorProvider,
    val textPrimary: ColorProvider,
    val textSecondary: ColorProvider,
    val primary: ColorProvider,
    val onPrimary: ColorProvider,
    val secondaryBg: ColorProvider,
    val onSecondary: ColorProvider,
)

class SlopNotesWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(180.dp, 56.dp),
            DpSize(250.dp, 56.dp),
            DpSize(250.dp, 110.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val existing = runCatching {
            getAppWidgetState(context, PreferencesGlanceStateDefinition, id)
        }.getOrNull()
        val initialSnapshot = WidgetUpdater.readSnapshot(context)
        if (existing?.get(WidgetStateKeys.INITIALIZED) != true) {
            WidgetUpdater.writeSnapshot(context, id, initialSnapshot)
        }

        val openMainIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val quickNoteIntent = Intent(context, QuickNoteActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openExportIntent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_EXPORT, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            // Reading UPDATED_AT ensures Glance invalidates and recomposes on every updateAppWidgetState().
            @Suppress("UNUSED_VARIABLE")
            val updatedAt = prefs[WidgetStateKeys.UPDATED_AT]
            val initialized = prefs[WidgetStateKeys.INITIALIZED] == true

            val unexportedCount = if (initialized) {
                prefs[WidgetStateKeys.UNEXPORTED_COUNT] ?: initialSnapshot.unexportedCount
            } else {
                initialSnapshot.unexportedCount
            }
            val hasLatestNote = if (initialized) {
                prefs[WidgetStateKeys.HAS_LATEST_NOTE] ?: initialSnapshot.hasLatestNote
            } else {
                initialSnapshot.hasLatestNote
            }
            val latestPreviewRaw = if (initialized) {
                prefs[WidgetStateKeys.LATEST_PREVIEW] ?: initialSnapshot.latestPreview
            } else {
                initialSnapshot.latestPreview
            }
            val appTitle = if (initialized) {
                prefs[WidgetStateKeys.APP_TITLE] ?: initialSnapshot.appTitle
            } else {
                initialSnapshot.appTitle
            }
            val isLocked = if (initialized) {
                prefs[WidgetStateKeys.APP_LOCK_ENABLED] ?: initialSnapshot.appLockEnabled
            } else {
                initialSnapshot.appLockEnabled
            }
            val themeModeName = if (initialized) {
                prefs[WidgetStateKeys.THEME_MODE] ?: initialSnapshot.themeModeName
            } else {
                initialSnapshot.themeModeName
            }

            val themeMode = ThemeMode.entries.firstOrNull { it.name == themeModeName } ?: ThemeMode.SYSTEM
            val palette = paletteFor(themeMode)
            val displayPreview: String? = if (isLocked || !hasLatestNote) {
                null
            } else {
                latestPreviewRaw.ifEmpty { null }
            }

            WidgetContent(
                context = context,
                palette = palette,
                appTitle = appTitle,
                isLocked = isLocked,
                unexportedCount = unexportedCount,
                latestPreview = displayPreview,
                openMainIntent = openMainIntent,
                quickNoteIntent = quickNoteIntent,
                openExportIntent = openExportIntent,
            )
        }
    }

    @Composable
    private fun WidgetContent(
        context: Context,
        palette: WidgetPalette,
        appTitle: String,
        isLocked: Boolean,
        unexportedCount: Int,
        latestPreview: String?,
        openMainIntent: Intent,
        quickNoteIntent: Intent,
        openExportIntent: Intent,
    ) {
        val size = LocalSize.current
        val isExpanded = size.height >= 100.dp
        val isCompactWidth = size.width < 230.dp

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(palette.background)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .clickable(actionStartActivity(openMainIntent)),
                ) {
                    Text(
                        text = appTitle,
                        maxLines = 1,
                        style = TextStyle(
                            color = palette.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    if (isLocked) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_lock),
                                contentDescription = null,
                                colorFilter = ColorFilter.tint(palette.textSecondary),
                                modifier = GlanceModifier.size(13.dp),
                            )
                            Spacer(modifier = GlanceModifier.width(4.dp))
                            Text(
                                text = context.getString(R.string.widget_locked_short),
                                maxLines = 1,
                                style = TextStyle(
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                ),
                            )
                        }
                    } else {
                        Text(
                            text = context.getString(R.string.feed_new_count, unexportedCount),
                            maxLines = 1,
                            style = TextStyle(
                                color = palette.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(14.dp)
                            .background(palette.primary)
                            .clickable(actionStartActivity(quickNoteIntent))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_add),
                                contentDescription = context.getString(R.string.widget_add_note),
                                colorFilter = ColorFilter.tint(palette.onPrimary),
                                modifier = GlanceModifier.size(18.dp),
                            )
                            if (!isCompactWidth) {
                                Spacer(modifier = GlanceModifier.width(4.dp))
                                Text(
                                    text = context.getString(R.string.widget_add_note),
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = palette.onPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }

                    Spacer(modifier = GlanceModifier.width(6.dp))

                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(14.dp)
                            .background(palette.secondaryBg)
                            .clickable(actionStartActivity(openExportIntent))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                provider = ImageProvider(R.drawable.ic_widget_export),
                                contentDescription = context.getString(R.string.action_export),
                                colorFilter = ColorFilter.tint(palette.onSecondary),
                                modifier = GlanceModifier.size(18.dp),
                            )
                            if (!isCompactWidth) {
                                Spacer(modifier = GlanceModifier.width(4.dp))
                                Text(
                                    text = context.getString(R.string.action_export),
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = palette.onSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            if (isExpanded) {
                Spacer(modifier = GlanceModifier.height(8.dp))
                Box(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight()
                        .cornerRadius(12.dp)
                        .background(palette.surface)
                        .clickable(actionStartActivity(openMainIntent))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    val previewText = when {
                        isLocked -> context.getString(R.string.widget_locked_preview)
                        latestPreview != null -> latestPreview
                        else -> context.getString(R.string.widget_empty_preview)
                    }
                    Text(
                        text = previewText,
                        maxLines = 2,
                        style = TextStyle(
                            color = if (isLocked || latestPreview == null) palette.textSecondary else palette.textPrimary,
                            fontSize = 13.sp,
                        ),
                    )
                }
            }
        }
    }

    private fun paletteFor(mode: ThemeMode): WidgetPalette = when (mode) {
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
}
