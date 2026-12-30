package com.slopnotes.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import com.slopnotes.app.SlopNotesApp
import com.slopnotes.app.domain.checklist.ChecklistHelper

/** Toggles a checklist line in Room directly from [ChecklistWidget] and refreshes all widgets immediately. */
class ToggleChecklistItemAction : ActionCallback {

    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val noteId = parameters[KEY_NOTE_ID] ?: return
        val lineIndex = parameters[KEY_LINE_INDEX] ?: return
        if (noteId <= 0L || lineIndex < 0) return

        val appContext = context.applicationContext
        val container = (appContext as SlopNotesApp).container
        val note = container.database.noteDao().getById(noteId) ?: return
        val updated = ChecklistHelper.toggleLineCheckbox(note.text, lineIndex)
        if (updated != note.text) {
            container.repository.toggleChecklistLine(noteId, updated)
        }
        WidgetUpdater.updateNow(appContext)
    }

    companion object {
        val KEY_NOTE_ID = ActionParameters.Key<Long>("note_id")
        val KEY_LINE_INDEX = ActionParameters.Key<Int>("line_index")
    }
}
