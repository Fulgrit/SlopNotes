package com.slopnotes.app.ui.common

import androidx.annotation.StringRes
import com.slopnotes.app.R
import com.slopnotes.app.data.prefs.AiPreset
import com.slopnotes.app.data.prefs.AppIconPreset
import com.slopnotes.app.data.prefs.AppLockTimeout
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.data.prefs.ExportPromptLanguage
import com.slopnotes.app.data.prefs.ThemeMode

@StringRes
fun AiPreset.labelRes(): Int = when (this) {
    AiPreset.GEMINI -> R.string.ai_preset_gemini
    AiPreset.CHATGPT -> R.string.ai_preset_chatgpt
    AiPreset.CLAUDE -> R.string.ai_preset_claude
    AiPreset.OBSIDIAN -> R.string.ai_preset_obsidian
    AiPreset.UNIVERSAL -> R.string.ai_preset_universal
}

@StringRes
fun AiPreset.descriptionRes(): Int = when (this) {
    AiPreset.GEMINI -> R.string.ai_preset_gemini_desc
    AiPreset.CHATGPT -> R.string.ai_preset_chatgpt_desc
    AiPreset.CLAUDE -> R.string.ai_preset_claude_desc
    AiPreset.OBSIDIAN -> R.string.ai_preset_obsidian_desc
    AiPreset.UNIVERSAL -> R.string.ai_preset_universal_desc
}

@StringRes
fun ExportPromptLanguage.labelRes(): Int = when (this) {
    ExportPromptLanguage.FOLLOW_APP -> R.string.export_lang_follow_app
    ExportPromptLanguage.EN -> R.string.export_lang_en
    ExportPromptLanguage.RU -> R.string.export_lang_ru
    ExportPromptLanguage.UK -> R.string.export_lang_uk
    ExportPromptLanguage.PL -> R.string.export_lang_pl
    ExportPromptLanguage.ES -> R.string.export_lang_es
    ExportPromptLanguage.DE -> R.string.export_lang_de
    ExportPromptLanguage.FR -> R.string.export_lang_fr
    ExportPromptLanguage.IT -> R.string.export_lang_it
    ExportPromptLanguage.PT -> R.string.export_lang_pt
}

@StringRes
fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.AMOLED -> R.string.theme_amoled
    ThemeMode.SEPIA -> R.string.theme_sepia
}

@StringRes
fun BubbleDensity.labelRes(): Int = when (this) {
    BubbleDensity.COMPACT -> R.string.density_compact
    BubbleDensity.NORMAL -> R.string.density_normal
    BubbleDensity.SPACIOUS -> R.string.density_spacious
}

@StringRes
fun AppLockTimeout.labelRes(): Int = when (this) {
    AppLockTimeout.IMMEDIATE -> R.string.lock_timeout_immediate
    AppLockTimeout.ONE_MIN -> R.string.lock_timeout_1m
    AppLockTimeout.FIVE_MIN -> R.string.lock_timeout_5m
    AppLockTimeout.FIFTEEN_MIN -> R.string.lock_timeout_15m
}

@StringRes
fun AppIconPreset.labelRes(): Int = when (this) {
    AppIconPreset.SLOPNOTES -> R.string.icon_label_slopnotes
    AppIconPreset.NOTES -> R.string.icon_label_notes
    AppIconPreset.INBOX -> R.string.icon_label_inbox
    AppIconPreset.MEMO -> R.string.icon_label_memo
    AppIconPreset.LOG -> R.string.icon_label_log
    AppIconPreset.DRAFTS -> R.string.icon_label_drafts
}
