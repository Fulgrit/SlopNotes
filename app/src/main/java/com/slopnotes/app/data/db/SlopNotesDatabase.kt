package com.slopnotes.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun statusToString(status: NoteStatus): String = status.name

    @TypeConverter
    fun stringToStatus(value: String): NoteStatus =
        runCatching { NoteStatus.valueOf(value) }.getOrDefault(NoteStatus.NEW)

    @TypeConverter
    fun attachmentTypeToString(type: AttachmentType): String = type.name

    @TypeConverter
    fun stringToAttachmentType(value: String): AttachmentType =
        runCatching { AttachmentType.valueOf(value) }.getOrDefault(AttachmentType.IMAGE)
}

@Database(
    entities = [
        NoteEntity::class,
        ExportEntity::class,
        AttachmentEntity::class,
        DraftSnapshotEntity::class,
        LinkPreviewEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class SlopNotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
    abstract fun exportDao(): ExportDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun draftSnapshotDao(): DraftSnapshotDao
    abstract fun linkPreviewDao(): LinkPreviewDao

    companion object {
        /** v1 -> v2: notes get an assigned-categories column. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN categories TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v2 -> v3: add attachments, draft_snapshots and link_previews tables. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `attachments` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`noteId` INTEGER NOT NULL, " +
                        "`localPath` TEXT NOT NULL, " +
                        "`mimeType` TEXT NOT NULL, " +
                        "`width` INTEGER NOT NULL, " +
                        "`height` INTEGER NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_noteId` ON `attachments` (`noteId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `draft_snapshots` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`savedAt` INTEGER NOT NULL, " +
                        "`reason` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `link_previews` (" +
                        "`url` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`url`))",
                )
            }
        }

        /** v3 -> v4: notes track exported content hash to auto-revert MODIFIED -> EXPORTED. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notes ADD COLUMN exportedHash TEXT")
            }
        }

        internal val MIGRATION_4_5_STATEMENTS = listOf(
            "ALTER TABLE attachments ADD COLUMN type TEXT NOT NULL DEFAULT 'IMAGE'",
            "ALTER TABLE attachments ADD COLUMN displayName TEXT NOT NULL DEFAULT ''",
            "ALTER TABLE attachments ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE attachments ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0",
            "ALTER TABLE attachments ADD COLUMN thumbnailPath TEXT",
            "ALTER TABLE notes ADD COLUMN reminderAt INTEGER",
            "ALTER TABLE notes ADD COLUMN reminderDismissed INTEGER NOT NULL DEFAULT 0",
        )

        /** v4 -> v5: universal attachment metadata (audio/video/file) and note reminders. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MIGRATION_4_5_STATEMENTS.forEach { sql -> db.execSQL(sql) }
            }
        }

        fun create(context: Context): SlopNotesDatabase =
            Room.databaseBuilder(context, SlopNotesDatabase::class.java, "slopnotes.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
    }
}
