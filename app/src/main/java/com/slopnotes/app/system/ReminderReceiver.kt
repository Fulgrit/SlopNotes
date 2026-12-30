package com.slopnotes.app.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.slopnotes.app.SlopNotesApp
import com.slopnotes.app.domain.reminder.ReminderScheduler
import com.slopnotes.app.ui.common.labelRes
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val noteId = intent.getLongExtra(EXTRA_NOTE_ID, -1L)
        if (noteId <= 0L) return

        val appContext = context.applicationContext
        val container = (appContext as SlopNotesApp).container
        val pendingResult = goAsync()

        container.appScope.launch {
            try {
                when (action) {
                    ACTION_TRIGGER -> {
                        val note = container.database.noteDao().getById(noteId) ?: return@launch
                        if (note.reminderDismissed || note.reminderAt == null) return@launch
                        val prefs = container.preferences.readState()
                        val appTitle = prefs.customAppTitle.trim()
                            .ifEmpty { appContext.getString(prefs.appIconPreset.labelRes()) }
                        container.reminderScheduler.showNotification(
                            note = note,
                            appTitle = appTitle,
                            appLockEnabled = prefs.appLockEnabled,
                        )
                    }
                    ACTION_DONE -> {
                        container.repository.dismissReminder(noteId)
                    }
                    ACTION_SNOOZE -> {
                        val nextAt = System.currentTimeMillis() + ReminderScheduler.SNOOZE_DURATION_MS
                        container.repository.snoozeReminder(noteId, nextAt)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_TRIGGER = "com.slopnotes.app.REMINDER_TRIGGER"
        const val ACTION_DONE = "com.slopnotes.app.REMINDER_DONE"
        const val ACTION_SNOOZE = "com.slopnotes.app.REMINDER_SNOOZE"
        const val EXTRA_NOTE_ID = "com.slopnotes.app.EXTRA_NOTE_ID"
    }
}
