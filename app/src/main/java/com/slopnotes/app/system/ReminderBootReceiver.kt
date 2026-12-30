package com.slopnotes.app.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.slopnotes.app.SlopNotesApp
import kotlinx.coroutines.launch

class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val appContext = context.applicationContext
        val container = (appContext as SlopNotesApp).container
        val pendingResult = goAsync()

        container.appScope.launch {
            try {
                val now = System.currentTimeMillis()
                val upcoming = container.database.noteDao().getUpcomingReminders(now)
                container.reminderScheduler.rescheduleAll(upcoming, now)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
