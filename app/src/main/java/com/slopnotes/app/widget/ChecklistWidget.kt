package com.slopnotes.app.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import com.slopnotes.app.MainActivity
import com.slopnotes.app.R
import com.slopnotes.app.data.prefs.ThemeMode
import com.slopnotes.app.ui.quicknote.QuickNoteActivity

/** Resizable 4x2 widget showing the most recent active checklist note with inline toggle support. */
class ChecklistWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(180.dp, 110.dp),
            DpSize(250.dp, 110.dp),
            DpSize(250.dp, 180.dp),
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

        val createChecklistIntent = Intent(context, QuickNoteActivity::class.java).apply {
            action = QuickNoteActivity.ACTION_QUICK_CHECKLIST
            putExtra(QuickNoteActivity.EXTRA_START_CHECKLIST, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openMainIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        provideContent {
            val prefs = currentState<Preferences>()
            @Suppress("UNUSED_VARIABLE")
            val updatedAt = prefs[WidgetStateKeys.UPDATED_AT]
            val initialized = prefs[WidgetStateKeys.INITIALIZED] == true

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
            val noteId = if (initialized) {
                prefs[WidgetStateKeys.CHECKLIST_NOTE_ID] ?: initialSnapshot.checklistNoteId
            } else {
                initialSnapshot.checklistNoteId
            }
            val title = if (initialized) {
                prefs[WidgetStateKeys.CHECKLIST_TITLE] ?: initialSnapshot.checklistTitle
            } else {
                initialSnapshot.checklistTitle
            }
            val done = if (initialized) {
                prefs[WidgetStateKeys.CHECKLIST_DONE] ?: initialSnapshot.checklistDone
            } else {
                initialSnapshot.checklistDone
            }
            val total = if (initialized) {
                prefs[WidgetStateKeys.CHECKLIST_TOTAL] ?: initialSnapshot.checklistTotal
            } else {
                initialSnapshot.checklistTotal
            }
            val itemsJson = if (initialized) {
                prefs[WidgetStateKeys.CHECKLIST_ITEMS_JSON] ?: initialSnapshot.checklistItemsJson
            } else {
                initialSnapshot.checklistItemsJson
            }

            val themeMode = ThemeMode.entries.firstOrNull { it.name == themeModeName } ?: ThemeMode.SYSTEM
            val palette = widgetPaletteFor(themeMode)
            val items = if (isLocked || noteId <= 0L) emptyList() else WidgetUpdater.parseChecklistItems(itemsJson)

            val openNoteIntent = if (noteId > 0L) {
                Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_OPEN_NOTE
                    data = Uri.parse("slopnotes://note/$noteId")
                    putExtra(MainActivity.EXTRA_SCROLL_NOTE_ID, noteId)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            } else {
                openMainIntent
            }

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
                    Row(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .clickable(actionStartActivity(openNoteIntent)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_checklist),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(palette.primary),
                            modifier = GlanceModifier.size(18.dp),
                        )
                        Spacer(modifier = GlanceModifier.width(6.dp))
                        Text(
                            text = if (!isLocked && noteId > 0L) {
                                title.ifBlank { context.getString(R.string.widget_checklist_label) }
                            } else {
                                context.getString(R.string.widget_checklist_label)
                            },
                            maxLines = 1,
                            style = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = GlanceModifier.defaultWeight(),
                        )
                        if (!isLocked && total > 0) {
                            Spacer(modifier = GlanceModifier.width(6.dp))
                            Text(
                                text = "$done/$total",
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

                    Box(
                        modifier = GlanceModifier
                            .cornerRadius(12.dp)
                            .background(palette.primary)
                            .clickable(actionStartActivity(createChecklistIntent))
                            .padding(6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            provider = ImageProvider(R.drawable.ic_widget_add),
                            contentDescription = context.getString(R.string.widget_checklist_create),
                            colorFilter = ColorFilter.tint(palette.onPrimary),
                            modifier = GlanceModifier.size(16.dp),
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.height(8.dp))

                when {
                    isLocked -> {
                        Box(
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .cornerRadius(12.dp)
                                .background(palette.surface)
                                .clickable(actionStartActivity(openMainIntent))
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    provider = ImageProvider(R.drawable.ic_widget_lock),
                                    contentDescription = null,
                                    colorFilter = ColorFilter.tint(palette.textSecondary),
                                    modifier = GlanceModifier.size(16.dp),
                                )
                                Spacer(modifier = GlanceModifier.width(6.dp))
                                Text(
                                    text = context.getString(R.string.widget_locked_preview),
                                    maxLines = 2,
                                    style = TextStyle(
                                        color = palette.textSecondary,
                                        fontSize = 13.sp,
                                    ),
                                )
                            }
                        }
                    }
                    noteId <= 0L || items.isEmpty() -> {
                        Column(
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .cornerRadius(12.dp)
                                .background(palette.surface)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = context.getString(R.string.widget_checklist_empty),
                                maxLines = 2,
                                style = TextStyle(
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                ),
                            )
                            Spacer(modifier = GlanceModifier.height(8.dp))
                            Box(
                                modifier = GlanceModifier
                                    .cornerRadius(12.dp)
                                    .background(palette.primary)
                                    .clickable(actionStartActivity(createChecklistIntent))
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = context.getString(R.string.widget_checklist_create),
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
                    else -> {
                        LazyColumn(
                            modifier = GlanceModifier
                                .fillMaxSize()
                                .cornerRadius(12.dp)
                                .background(palette.surface)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            items(items, itemId = { it.lineIndex.toLong() }) { item ->
                                Row(
                                    modifier = GlanceModifier
                                        .fillMaxWidth()
                                        .clickable(
                                            actionRunCallback<ToggleChecklistItemAction>(
                                                actionParametersOf(
                                                    ToggleChecklistItemAction.KEY_NOTE_ID to noteId,
                                                    ToggleChecklistItemAction.KEY_LINE_INDEX to item.lineIndex,
                                                ),
                                            ),
                                        )
                                        .padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Image(
                                        provider = ImageProvider(
                                            if (item.checked) {
                                                R.drawable.ic_widget_checkbox_on
                                            } else {
                                                R.drawable.ic_widget_checkbox_off
                                            },
                                        ),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(
                                            if (item.checked) palette.primary else palette.textSecondary,
                                        ),
                                        modifier = GlanceModifier.size(18.dp),
                                    )
                                    Spacer(modifier = GlanceModifier.width(8.dp))
                                    Text(
                                        text = item.text,
                                        maxLines = 1,
                                        style = TextStyle(
                                            color = if (item.checked) palette.textSecondary else palette.textPrimary,
                                            fontSize = 13.sp,
                                            textDecoration = if (item.checked) {
                                                TextDecoration.LineThrough
                                            } else {
                                                TextDecoration.None
                                            },
                                        ),
                                        modifier = GlanceModifier.defaultWeight(),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
