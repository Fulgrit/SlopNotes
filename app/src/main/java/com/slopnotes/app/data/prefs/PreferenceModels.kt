package com.slopnotes.app.data.prefs

enum class AiPreset {
    GEMINI,
    CHATGPT,
    CLAUDE,
    OBSIDIAN,
    UNIVERSAL,
}

enum class ExportPromptLanguage(val languageTag: String?) {
    FOLLOW_APP(null),
    EN("en"),
    RU("ru"),
    UK("uk"),
    PL("pl"),
    ES("es"),
    DE("de"),
    FR("fr"),
    IT("it"),
    PT("pt"),
}

enum class BubbleDensity {
    COMPACT,
    NORMAL,
    SPACIOUS,
}

enum class AppLockTimeout(val millis: Long) {
    IMMEDIATE(0L),
    ONE_MIN(60_000L),
    FIVE_MIN(5 * 60_000L),
    FIFTEEN_MIN(15 * 60_000L),
}

enum class AppIconPreset(val aliasClassName: String) {
    SLOPNOTES("com.slopnotes.app.SlopNotesAlias"),
    NOTES("com.slopnotes.app.NotesAlias"),
    INBOX("com.slopnotes.app.InboxAlias"),
    MEMO("com.slopnotes.app.MemoAlias"),
    LOG("com.slopnotes.app.LogAlias"),
    DRAFTS("com.slopnotes.app.DraftsAlias"),
}

/** Combined preferences snapshot observed by top-level UI and screens. */
data class AppPreferencesState(
    val onboardingCompleted: Boolean = false,
    val aiPreset: AiPreset = AiPreset.GEMINI,
    val customPromptTemplate: String = "",
    val exportPromptLanguage: ExportPromptLanguage = ExportPromptLanguage.FOLLOW_APP,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val bubbleAlignment: BubbleAlignment = BubbleAlignment.RIGHT,
    val categories: List<String> = emptyList(),
    val dyslexiaMode: Boolean = false,
    val fontScale: Float = 1.0f,
    val bubbleDensity: BubbleDensity = BubbleDensity.NORMAL,
    val reduceMotion: Boolean = false,
    val appLockEnabled: Boolean = false,
    val appLockTimeout: AppLockTimeout = AppLockTimeout.IMMEDIATE,
    val appIconPreset: AppIconPreset = AppIconPreset.SLOPNOTES,
    val customAppTitle: String = "",
)

/**
 * Subset of preferences persisted in local `.zip` backups.
 * Intentionally excludes `appLockEnabled` and `appIconPreset` (launcher state) so restoring on a
 * new device cannot lock the user out.
 */
data class BackupPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val bubbleAlignment: BubbleAlignment = BubbleAlignment.RIGHT,
    val categories: List<String> = emptyList(),
    val aiPreset: AiPreset = AiPreset.GEMINI,
    val customPromptTemplate: String = "",
    val exportPromptLanguage: ExportPromptLanguage = ExportPromptLanguage.FOLLOW_APP,
    val dyslexiaMode: Boolean = false,
    val fontScale: Float = 1.0f,
    val bubbleDensity: BubbleDensity = BubbleDensity.NORMAL,
    val reduceMotion: Boolean = false,
    val customAppTitle: String = "",
)
