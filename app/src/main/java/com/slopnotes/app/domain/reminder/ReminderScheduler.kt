package com.slopnotes.app.domain.reminder

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.slopnotes.app.MainActivity
import com.slopnotes.app.R
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.system.ReminderReceiver

/**
 * Safely schedules note reminder alarms (checking `canScheduleExactAlarms()` on API 31+ with
 * graceful fallback to `setAndAllowWhileIdle` and catching `SecurityException`), and posts
 * privacy-aware notifications with Done / Snooze 15 min actions.
 */
class ReminderScheduler(private val context: Context) {

    fun ensureChannel() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.reminder_channel_description)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun schedule(noteId: Long, triggerAtMillis: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = triggerPendingIntent(noteId)
        val safeTrigger = triggerAtMillis.coerceAtLeast(System.currentTimeMillis() + 1_000L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (alarmManager.canScheduleExactAlarms()) {
                try {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
                } catch (_: SecurityException) {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
                }
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
            }
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pi)
        }
    }

    fun cancel(noteId: Long) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(triggerPendingIntent(noteId))
        NotificationManagerCompat.from(context).cancel(notificationIdFor(noteId))
    }

    fun rescheduleAll(notes: List<NoteEntity>, nowMillis: Long) {
        for (note in notes) {
            val at = note.reminderAt ?: continue
            if (note.deletedAt == null && !note.reminderDismissed && at > nowMillis) {
                schedule(note.id, at)
            }
        }
    }

    fun showNotification(note: NoteEntity, appTitle: String, appLockEnabled: Boolean) {
        ensureChannel()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val contentText = if (appLockEnabled) {
            context.getString(R.string.reminder_locked_body)
        } else {
            note.text.replace('\n', ' ').trim()
                .ifEmpty { context.getString(R.string.note_attachment_only_preview) }
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_NOTE
            data = Uri.parse("slopnotes://note/${note.id}")
            putExtra(MainActivity.EXTRA_SCROLL_NOTE_ID, note.id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationIdFor(note.id),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val doneIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_DONE
            data = Uri.parse("slopnotes://reminder/done/${note.id}")
            putExtra(ReminderReceiver.EXTRA_NOTE_ID, note.id)
        }
        val donePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationIdFor(note.id),
            doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_SNOOZE
            data = Uri.parse("slopnotes://reminder/snooze/${note.id}")
            putExtra(ReminderReceiver.EXTRA_NOTE_ID, note.id)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notificationIdFor(note.id),
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_reminder)
            .setContentTitle(if (appLockEnabled) context.getString(R.string.reminder_notification_title, appTitle) else appTitle)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(
                if (appLockEnabled) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC,
            )
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(0, context.getString(R.string.reminder_action_done), donePendingIntent)
            .addAction(0, context.getString(R.string.reminder_action_snooze), snoozePendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationIdFor(note.id), notification)
        }
    }

    private fun triggerPendingIntent(noteId: Long): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_TRIGGER
            data = Uri.parse("slopnotes://reminder/trigger/$noteId")
            putExtra(ReminderReceiver.EXTRA_NOTE_ID, noteId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationIdFor(noteId),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun notificationIdFor(noteId: Long): Int = (NOTIFICATION_BASE_ID + (noteId and 0x0FFFFFFFL).toInt())

    companion object {
        const val CHANNEL_ID = "slopnotes_reminders"
        const val SNOOZE_DURATION_MS = 15L * 60L * 1000L
        private const val NOTIFICATION_BASE_ID = 40_000
    }
}
