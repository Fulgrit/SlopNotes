package com.slopnotes.app.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class Migration4To5Test {

    @Test
    fun `migration 4 to 5 executes all non-destructive ALTER TABLE statements`() {
        val executedSql = mutableListOf<String>()
        val fakeDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql += args[0] as String
            }
            null
        } as SupportSQLiteDatabase

        assertEquals(4, SlopNotesDatabase.MIGRATION_4_5.startVersion)
        assertEquals(5, SlopNotesDatabase.MIGRATION_4_5.endVersion)
        SlopNotesDatabase.MIGRATION_4_5.migrate(fakeDb)

        assertEquals(7, executedSql.size)
        assertTrue(executedSql.contains("ALTER TABLE attachments ADD COLUMN type TEXT NOT NULL DEFAULT 'IMAGE'"))
        assertTrue(executedSql.contains("ALTER TABLE attachments ADD COLUMN displayName TEXT NOT NULL DEFAULT ''"))
        assertTrue(executedSql.contains("ALTER TABLE attachments ADD COLUMN fileSizeBytes INTEGER NOT NULL DEFAULT 0"))
        assertTrue(executedSql.contains("ALTER TABLE attachments ADD COLUMN durationMs INTEGER NOT NULL DEFAULT 0"))
        assertTrue(executedSql.contains("ALTER TABLE attachments ADD COLUMN thumbnailPath TEXT"))
        assertTrue(executedSql.contains("ALTER TABLE notes ADD COLUMN reminderAt INTEGER"))
        assertTrue(executedSql.contains("ALTER TABLE notes ADD COLUMN reminderDismissed INTEGER NOT NULL DEFAULT 0"))
    }

    @Test
    fun `attachment type converter round-trips and falls back to IMAGE`() {
        val converters = Converters()
        for (type in AttachmentType.entries) {
            val raw = converters.attachmentTypeToString(type)
            assertEquals(type, converters.stringToAttachmentType(raw))
        }
        assertEquals(AttachmentType.IMAGE, converters.stringToAttachmentType("UNKNOWN_FUTURE_TYPE"))
    }
}
