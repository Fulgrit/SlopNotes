# App components & feature packages
-keep class com.slopnotes.app.SlopNotesApp { *; }
-keep class com.slopnotes.app.MainActivity { *; }
-keep class com.slopnotes.app.ui.quicknote.** { *; }
-keep class com.slopnotes.app.system.** { *; }
-keep class com.slopnotes.app.widget.** { *; }
-keep class com.slopnotes.app.domain.reminder.** { *; }

# BroadcastReceivers & Quick Settings Tile
-keep public class * extends android.content.BroadcastReceiver { *; }
-keep public class * extends android.service.quicksettings.TileService { *; }

# Jetpack Glance, ActionCallback, WorkManager (SessionWorker instantiated by class name), and DataStore
-keep class androidx.glance.** { *; }
-keepclassmembers class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keepclassmembers class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.work.WorkerFactory { *; }
-keep class androidx.work.** { *; }
-keep class androidx.datastore.** { *; }

# Room database, entities, DAOs, and KSP-generated implementations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>(...);
}
-keep class com.slopnotes.app.data.db.** { *; }
-dontwarn androidx.room.**

# Keep enum values() and valueOf() used by Room TypeConverters, DataStore, and JSON backup
-keepclassmembers enum com.slopnotes.app.data.db.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers enum com.slopnotes.app.data.prefs.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# BiometricPrompt
-keep class androidx.biometric.** { *; }
-keepclassmembers class * extends androidx.biometric.BiometricPrompt$AuthenticationCallback {
    public void onAuthentication*(...);
}
