package com.slopnotes.app.domain.export

import com.slopnotes.app.data.prefs.AiPreset

/** Localized building blocks used by [PromptTemplateProvider] to assemble a full `.md` export template. */
data class PromptTemplateResources(
    val headerBlock: String,
    val introBlock: String,
    val strictRulesBlock: String,
    val categoriesBlock: String,
    val formatGemini: String,
    val formatChatGpt: String,
    val formatClaude: String,
    val formatObsidian: String,
    val formatUniversal: String,
    val metadataBlock: String,
    val contextTemplate: String,
    val notesTemplate: String,
    val noCategories: String,
    val attachmentsLabel: String,
    val voiceNoteLabel: String = "Voice note",
    val videoLabel: String = "Video",
)

/**
 * Builds localized export templates for the 5 supported AI presets and resolves the effective
 * [ExportStrings] from preset + optional user custom template.
 */
object PromptTemplateProvider {

    val AVAILABLE_PLACEHOLDERS: List<String> = listOf(
        "{{CATEGORIES_LIST}}",
        "{{EXPORT_NUMBER}}",
        "{{EXPORT_TIMESTAMP}}",
        "{{NOTES_COUNT}}",
        "{{CONTEXT_BLOCK}}",
        "{{NOTES_BODY}}",
    )

    fun buildDefaultTemplate(preset: AiPreset, resources: PromptTemplateResources): String {
        val formatBlock = when (preset) {
            AiPreset.GEMINI -> resources.formatGemini
            AiPreset.CHATGPT -> resources.formatChatGpt
            AiPreset.CLAUDE -> resources.formatClaude
            AiPreset.OBSIDIAN -> resources.formatObsidian
            AiPreset.UNIVERSAL -> resources.formatUniversal
        }
        return listOf(
            resources.headerBlock,
            resources.introBlock,
            resources.strictRulesBlock,
            resources.categoriesBlock,
            formatBlock,
            resources.metadataBlock,
            "{{CONTEXT_BLOCK}}",
            resources.notesTemplate,
        ).joinToString("\n\n")
    }

    fun buildExportStrings(
        preset: AiPreset,
        customTemplate: String,
        resources: PromptTemplateResources,
    ): ExportStrings {
        val template = customTemplate.takeIf { it.isNotBlank() } ?: buildDefaultTemplate(preset, resources)
        return ExportStrings(
            mainTemplate = template,
            contextTemplate = resources.contextTemplate,
            notesTemplate = resources.notesTemplate,
            noCategories = resources.noCategories,
            attachmentsLabel = resources.attachmentsLabel,
            voiceNoteLabel = resources.voiceNoteLabel,
            videoLabel = resources.videoLabel,
            metadataFallbackTemplate = resources.metadataBlock,
        )
    }
}
