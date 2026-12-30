package com.slopnotes.app.widget

import android.content.Context
import android.content.Intent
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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.slopnotes.app.R
import com.slopnotes.app.data.prefs.ThemeMode
import com.slopnotes.app.ui.quicknote.QuickNoteActivity

/** Compact 2x1 / 4x1 quick-capture bar with two big actions: New note and Record voice. */
class QuickCaptureWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(120.dp, 56.dp),
            DpSize(220.dp, 56.dp),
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

        val newNoteIntent = Intent(context, QuickNoteActivity::class.java).apply {
            action = QuickNoteActivity.ACTION_QUICK_TEXT
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val voiceIntent = Intent(context, QuickNoteActivity::class.java).apply {
            action = QuickNoteActivity.ACTION_QUICK_VOICE
            putExtra(QuickNoteActivity.EXTRA_START_VOICE, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            @Suppress("UNUSED_VARIABLE")
            val updatedAt = prefs[WidgetStateKeys.UPDATED_AT]
            val themeModeName = prefs[WidgetStateKeys.THEME_MODE] ?: initialSnapshot.themeModeName
            val themeMode = ThemeMode.entries.firstOrNull { it.name == themeModeName } ?: ThemeMode.SYSTEM
            val palette = widgetPaletteFor(themeMode)
            val showLabels = LocalSize.current.width >= 200.dp

            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
                    .background(palette.background)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight()
                        .cornerRadius(14.dp)
                        .background(palette.primary)
                        .clickable(actionStartActivity(newNoteIntent))
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_add),
                            contentDescription = context.getString(R.string.widget_new_note),
                            colorFilter = ColorFilter.tint(palette.onPrimary),
                            modifier = GlanceModifier.size(22.dp),
                        )
                        if (showLabels) {
                            Spacer(modifier = GlanceModifier.width(6.dp))
                            Text(
                                text = context.getString(R.string.widget_new_note),
                                maxLines = 1,
                                style = TextStyle(
                                    color = palette.onPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }

                Spacer(modifier = GlanceModifier.width(8.dp))

                Box(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .fillMaxHeight()
                        .cornerRadius(14.dp)
                        .background(palette.secondaryBg)
                        .clickable(actionStartActivity(voiceIntent))
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_mic),
                            contentDescription = context.getString(R.string.widget_record_voice),
                            colorFilter = ColorFilter.tint(palette.onSecondary),
                            modifier = GlanceModifier.size(22.dp),
                        )
                        if (showLabels) {
                            Spacer(modifier = GlanceModifier.width(6.dp))
                            Text(
                                text = context.getString(R.string.widget_record_voice),
                                maxLines = 1,
                                style = TextStyle(
                                    color = palette.onSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
