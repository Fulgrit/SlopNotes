package com.slopnotes.app.data.db

enum class NoteStatus {
    /** New note, waiting for export. */
    NEW,

    /** Already exported. */
    EXPORTED,

    /** Exported earlier, edited afterwards; goes to the next export with the UPDATED mark. */
    MODIFIED,

    /** Manually excluded, never exported. */
    SKIPPED,
}
