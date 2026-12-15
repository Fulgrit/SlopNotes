package com.slopnotes.app.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * DataStore-backed settings: appearance, onboarding, AI export template, app lock, icon/title,
 * input draft, and export categories.
 *
 * @param defaultCategories provides the localized default categories used until the user changes the list.
 */
class UserPreferences(
    private val dataStore: DataStore<Preferences>,
    private val defaultCategories: () -> List<String>,
    private val onWidgetPrefsChanged: () -> Unit = {},
) {
    val state: Flow<AppPreferencesState> = dataStore.data.map { prefs -> toState(prefs) }

    val onboardingCompleted: Flow<Boolean> = dataStore.data.map { it[ONBOARDING_COMPLETED_KEY] ?: false }

    val aiPreset: Flow<AiPreset> = dataStore.data.map { prefs ->
        enumOrDefault(prefs[AI_PRESET_KEY], AiPreset.GEMINI)
    }

    val customPromptTemplate: Flow<String> = dataStore.data.map { it[CUSTOM_PROMPT_TEMPLATE_KEY].orEmpty() }

    val exportPromptLanguage: Flow<ExportPromptLanguage> = dataStore.data.map { prefs ->
        enumOrDefault(prefs[EXPORT_PROMPT_LANG_KEY], ExportPromptLanguage.FOLLOW_APP)
    }

    val themeMode: Flow<ThemeMode> = dataStore.data.map { prefs ->
        enumOrDefault(prefs[THEME_KEY], ThemeMode.SYSTEM)
    }

    val bubbleAlignment: Flow<BubbleAlignment> = dataStore.data.map { prefs ->
        enumOrDefault(prefs[ALIGNMENT_KEY], BubbleAlignment.RIGHT)
    }

    val categories: Flow<List<String>> = dataStore.data.map { prefs ->
        prefs[CATEGORIES_KEY]?.let(::decodeCategories) ?: defaultCategories()
    }

    val dyslexiaMode: Flow<Boolean> = dataStore.data.map { it[DYSLEXIA_MODE_KEY] ?: false }

    val fontScale: Flow<Float> = dataStore.data.map { prefs ->
        (prefs[FONT_SCALE_KEY] ?: DEFAULT_FONT_SCALE).coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
    }

    val bubbleDensity: Flow<BubbleDensity> = dataStore.data.map { prefs ->
        enumOrDefault(prefs[BUBBLE_DENSITY_KEY], BubbleDensity.NORMAL)
    }

    val reduceMotion: Flow<Boolean> = dataStore.data.map { it[REDUCE_MOTION_KEY] ?: false }

    val appLockEnabled: Flow<Boolean> = dataStore.data.map { it[APP_LOCK_ENABLED_KEY] ?: false }

    val appLockTimeout: Flow<AppLockTimeout> = dataStore.data.map { prefs ->
        enumOrDefault(prefs[APP_LOCK_TIMEOUT_KEY], AppLockTimeout.IMMEDIATE)
    }

    val appIconPreset: Flow<AppIconPreset> = dataStore.data.map { prefs ->
        enumOrDefault(prefs[APP_ICON_PRESET_KEY], AppIconPreset.SLOPNOTES)
    }

    val customAppTitle: Flow<String> = dataStore.data.map { it[CUSTOM_APP_TITLE_KEY].orEmpty() }

    suspend fun readState(): AppPreferencesState = toState(dataStore.data.first())

    /** Reads the saved draft once (used to restore the input field on launch). */
    suspend fun readDraft(): String = dataStore.data.first()[DRAFT_KEY].orEmpty()

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[ONBOARDING_COMPLETED_KEY] = completed }
    }

    suspend fun setAiPreset(preset: AiPreset) {
        dataStore.edit { it[AI_PRESET_KEY] = preset.name }
    }

    suspend fun setCustomPromptTemplate(template: String) {
        dataStore.edit { prefs ->
            if (template.isBlank()) prefs.remove(CUSTOM_PROMPT_TEMPLATE_KEY) else prefs[CUSTOM_PROMPT_TEMPLATE_KEY] = template
        }
    }

    suspend fun setExportPromptLanguage(language: ExportPromptLanguage) {
        dataStore.edit { it[EXPORT_PROMPT_LANG_KEY] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_KEY] = mode.name }
        onWidgetPrefsChanged()
    }

    suspend fun setBubbleAlignment(alignment: BubbleAlignment) {
        dataStore.edit { it[ALIGNMENT_KEY] = alignment.name }
    }

    suspend fun setDraft(text: String) {
        dataStore.edit { prefs ->
            if (text.isEmpty()) prefs.remove(DRAFT_KEY) else prefs[DRAFT_KEY] = text
        }
    }

    suspend fun setCategories(categories: List<String>) {
        dataStore.edit { it[CATEGORIES_KEY] = encodeCategories(categories) }
    }

    suspend fun setDyslexiaMode(enabled: Boolean) {
        dataStore.edit { it[DYSLEXIA_MODE_KEY] = enabled }
    }

    suspend fun setFontScale(scale: Float) {
        val clamped = scale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        dataStore.edit { it[FONT_SCALE_KEY] = clamped }
    }

    suspend fun setBubbleDensity(density: BubbleDensity) {
        dataStore.edit { it[BUBBLE_DENSITY_KEY] = density.name }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        dataStore.edit { it[REDUCE_MOTION_KEY] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        dataStore.edit { it[APP_LOCK_ENABLED_KEY] = enabled }
        onWidgetPrefsChanged()
    }

    suspend fun setAppLockTimeout(timeout: AppLockTimeout) {
        dataStore.edit { it[APP_LOCK_TIMEOUT_KEY] = timeout.name }
    }

    suspend fun setAppIconPreset(preset: AppIconPreset) {
        dataStore.edit { it[APP_ICON_PRESET_KEY] = preset.name }
        onWidgetPrefsChanged()
    }

    suspend fun setCustomAppTitle(title: String) {
        dataStore.edit { prefs ->
            if (title.isBlank()) prefs.remove(CUSTOM_APP_TITLE_KEY) else prefs[CUSTOM_APP_TITLE_KEY] = title
        }
        onWidgetPrefsChanged()
    }

    suspend fun readBackupPreferences(): BackupPreferences {
        val current = readState()
        return BackupPreferences(
            themeMode = current.themeMode,
            bubbleAlignment = current.bubbleAlignment,
            categories = current.categories,
            aiPreset = current.aiPreset,
            customPromptTemplate = current.customPromptTemplate,
            exportPromptLanguage = current.exportPromptLanguage,
            dyslexiaMode = current.dyslexiaMode,
            fontScale = current.fontScale,
            bubbleDensity = current.bubbleDensity,
            reduceMotion = current.reduceMotion,
            customAppTitle = current.customAppTitle,
        )
    }

    suspend fun applyBackupPreferences(backup: BackupPreferences) {
        dataStore.edit { prefs ->
            prefs[THEME_KEY] = backup.themeMode.name
            prefs[ALIGNMENT_KEY] = backup.bubbleAlignment.name
            prefs[CATEGORIES_KEY] = encodeCategories(backup.categories)
            prefs[AI_PRESET_KEY] = backup.aiPreset.name
            if (backup.customPromptTemplate.isBlank()) {
                prefs.remove(CUSTOM_PROMPT_TEMPLATE_KEY)
            } else {
                prefs[CUSTOM_PROMPT_TEMPLATE_KEY] = backup.customPromptTemplate
            }
            prefs[EXPORT_PROMPT_LANG_KEY] = backup.exportPromptLanguage.name
            prefs[DYSLEXIA_MODE_KEY] = backup.dyslexiaMode
            prefs[FONT_SCALE_KEY] = backup.fontScale.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
            prefs[BUBBLE_DENSITY_KEY] = backup.bubbleDensity.name
            prefs[REDUCE_MOTION_KEY] = backup.reduceMotion
            val cleanTitle = backup.customAppTitle.trim()
            if (cleanTitle.isEmpty()) {
                prefs.remove(CUSTOM_APP_TITLE_KEY)
            } else {
                prefs[CUSTOM_APP_TITLE_KEY] = cleanTitle
            }
            prefs.remove(DRAFT_KEY)
        }
        onWidgetPrefsChanged()
    }

    private fun toState(prefs: Preferences): AppPreferencesState = AppPreferencesState(
        onboardingCompleted = prefs[ONBOARDING_COMPLETED_KEY] ?: false,
        aiPreset = enumOrDefault(prefs[AI_PRESET_KEY], AiPreset.GEMINI),
        customPromptTemplate = prefs[CUSTOM_PROMPT_TEMPLATE_KEY].orEmpty(),
        exportPromptLanguage = enumOrDefault(prefs[EXPORT_PROMPT_LANG_KEY], ExportPromptLanguage.FOLLOW_APP),
        themeMode = enumOrDefault(prefs[THEME_KEY], ThemeMode.SYSTEM),
        bubbleAlignment = enumOrDefault(prefs[ALIGNMENT_KEY], BubbleAlignment.RIGHT),
        categories = prefs[CATEGORIES_KEY]?.let(::decodeCategories) ?: defaultCategories(),
        dyslexiaMode = prefs[DYSLEXIA_MODE_KEY] ?: false,
        fontScale = (prefs[FONT_SCALE_KEY] ?: DEFAULT_FONT_SCALE).coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE),
        bubbleDensity = enumOrDefault(prefs[BUBBLE_DENSITY_KEY], BubbleDensity.NORMAL),
        reduceMotion = prefs[REDUCE_MOTION_KEY] ?: false,
        appLockEnabled = prefs[APP_LOCK_ENABLED_KEY] ?: false,
        appLockTimeout = enumOrDefault(prefs[APP_LOCK_TIMEOUT_KEY], AppLockTimeout.IMMEDIATE),
        appIconPreset = enumOrDefault(prefs[APP_ICON_PRESET_KEY], AppIconPreset.SLOPNOTES),
        customAppTitle = prefs[CUSTOM_APP_TITLE_KEY].orEmpty(),
    )

    companion object {
        const val MIN_FONT_SCALE = 0.85f
        const val MAX_FONT_SCALE = 1.40f
        const val DEFAULT_FONT_SCALE = 1.0f

        private val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
        private val AI_PRESET_KEY = stringPreferencesKey("ai_preset")
        private val CUSTOM_PROMPT_TEMPLATE_KEY = stringPreferencesKey("custom_prompt_template")
        private val EXPORT_PROMPT_LANG_KEY = stringPreferencesKey("export_prompt_language")
        private val THEME_KEY = stringPreferencesKey("theme_mode")
        private val ALIGNMENT_KEY = stringPreferencesKey("bubble_alignment")
        private val DRAFT_KEY = stringPreferencesKey("draft_text")
        private val CATEGORIES_KEY = stringPreferencesKey("categories")
        private val DYSLEXIA_MODE_KEY = booleanPreferencesKey("dyslexia_mode")
        private val FONT_SCALE_KEY = floatPreferencesKey("font_scale")
        private val BUBBLE_DENSITY_KEY = stringPreferencesKey("bubble_density")
        private val REDUCE_MOTION_KEY = booleanPreferencesKey("reduce_motion")
        private val APP_LOCK_ENABLED_KEY = booleanPreferencesKey("app_lock_enabled")
        private val APP_LOCK_TIMEOUT_KEY = stringPreferencesKey("app_lock_timeout")
        private val APP_ICON_PRESET_KEY = stringPreferencesKey("app_icon_preset")
        private val CUSTOM_APP_TITLE_KEY = stringPreferencesKey("custom_app_title")

        private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
            raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default

        fun encodeCategories(list: List<String>): String = list.joinToString("\n")

        fun decodeCategories(raw: String): List<String> =
            raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }
}
