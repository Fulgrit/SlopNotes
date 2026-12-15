package com.slopnotes.app.data.db

/** Serialization of a note's category list into one string column, using a separator that names can't contain. */
object CategoryCodec {
    const val SEPARATOR = '\u001F'

    fun encode(categories: List<String>): String =
        categories.map(::sanitize).filter { it.isNotEmpty() }.distinct().joinToString(SEPARATOR.toString())

    fun decode(raw: String): List<String> =
        if (raw.isEmpty()) emptyList() else raw.split(SEPARATOR).filter { it.isNotEmpty() }

    /** Removes the separator and line breaks from a user-typed category name. */
    fun sanitize(name: String): String =
        name.replace(SEPARATOR, ' ').replace(Regex("\\s+"), " ").trim()
}

/** Decoded categories assigned to this note. */
val NoteEntity.categoryList: List<String> get() = CategoryCodec.decode(categories)
