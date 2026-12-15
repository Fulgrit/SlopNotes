package com.slopnotes.app.domain.export

import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.prefs.AiPreset
import com.slopnotes.app.data.prefs.ExportPromptLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import javax.xml.parsers.DocumentBuilderFactory

class PromptTemplateProviderTest {

    private val zone = ZoneOffset.UTC
    private val baseTime = Instant.parse("2026-12-13T10:00:00Z").toEpochMilli()

    private val enResources by lazy { loadResources("src/main/res/values/strings.xml") }
    private val ruResources by lazy { loadResources("src/main/res/values-ru/strings.xml") }
    private val allLocaleDirs = listOf(
        "values",
        "values-ru",
        "values-uk",
        "values-pl",
        "values-es",
        "values-de",
        "values-fr",
        "values-it",
        "values-pt",
    )

    private fun loadResources(relativePath: String): PromptTemplateResources {
        val file = listOf(File(relativePath), File("app/$relativePath")).first { it.exists() }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val map = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes?.getNamedItem("name")?.nodeValue ?: continue
            val raw = node.textContent
                .replace("\\n", "\n")
                .replace("\\'", "'")
                .replace("\\\"", "\"")
            map[name] = raw
        }
        fun req(key: String): String = map[key] ?: error("Missing string resource '$key' in ${file.path}")
        return PromptTemplateResources(
            headerBlock = req("export_header_block"),
            introBlock = req("export_intro_block"),
            strictRulesBlock = req("export_strict_rules_block"),
            categoriesBlock = req("export_categories_block"),
            formatGemini = req("export_format_gemini"),
            formatChatGpt = req("export_format_chatgpt"),
            formatClaude = req("export_format_claude"),
            formatObsidian = req("export_format_obsidian"),
            formatUniversal = req("export_format_universal"),
            metadataBlock = req("export_metadata_block"),
            contextTemplate = req("export_context_template"),
            notesTemplate = req("export_notes_template"),
            noCategories = req("export_no_categories"),
            attachmentsLabel = req("export_attachments_label"),
        )
    }

    private fun sampleNote(id: Long, text: String, status: NoteStatus = NoteStatus.NEW, replyTo: Long? = null) =
        NoteEntity(
            id = id,
            text = text,
            replyToId = replyTo,
            status = status,
            createdAt = baseTime + id * 60_000L,
            updatedAt = baseTime + id * 60_000L,
            categories = CategoryCodec.encode(listOf("Projects")),
        )

    @Test
    fun `all 5 presets generate valid templates with all placeholders across all 9 locales`() {
        for (localeDir in allLocaleDirs) {
            val resources = loadResources("src/main/res/$localeDir/strings.xml")
            for (preset in AiPreset.entries) {
                val template = PromptTemplateProvider.buildDefaultTemplate(preset, resources)
                for (placeholder in PromptTemplateProvider.AVAILABLE_PLACEHOLDERS) {
                    assertTrue("$localeDir $preset missing $placeholder", placeholder in template)
                }
            }
        }
    }

    @Test
    fun `each preset includes its platform-specific response instructions in both EN and RU`() {
        assertTrue("Google Docs" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.GEMINI, enResources))
        assertTrue("Google Документы" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.GEMINI, ruResources))

        assertTrue("Canvas" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.CHATGPT, enResources))
        assertTrue("Canvas" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.CHATGPT, ruResources))

        assertTrue("Artifact" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.CLAUDE, enResources))
        assertTrue("Artifact" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.CLAUDE, ruResources))

        val obsidianEn = PromptTemplateProvider.buildDefaultTemplate(AiPreset.OBSIDIAN, enResources)
        val obsidianRu = PromptTemplateProvider.buildDefaultTemplate(AiPreset.OBSIDIAN, ruResources)
        assertTrue("YAML frontmatter" in obsidianEn && "![[note_ID_N.jpg]]" in obsidianEn)
        assertTrue("YAML frontmatter" in obsidianRu && "![[note_ID_N.jpg]]" in obsidianRu)

        assertTrue("RESPONSE FORMAT" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.UNIVERSAL, enResources))
        assertTrue("ФОРМАТ ОТВЕТА" in PromptTemplateProvider.buildDefaultTemplate(AiPreset.UNIVERSAL, ruResources))
    }

    @Test
    fun `full template renders notes and optional context cleanly without extra blank lines`() {
        val strings = PromptTemplateProvider.buildExportStrings(AiPreset.GEMINI, "", enResources)
        val noContextResult = MarkdownExportGenerator.generate(
            allNotes = listOf(sampleNote(1, "First thought #idea")),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = baseTime,
            categories = listOf("Projects", "Ideas"),
            strings = strings,
            zone = zone,
        )
        assertTrue(noContextResult.markdown.contains("- Projects\n- Ideas"))
        assertTrue(noContextResult.markdown.contains("First thought #idea"))
        assertFalse(noContextResult.markdown.contains("{{CONTEXT_BLOCK}}"))
        assertFalse(noContextResult.markdown.contains("{{NOTES_BODY}}"))
        assertFalse(noContextResult.markdown.contains("\n\n\n"))

        val withContextResult = MarkdownExportGenerator.generate(
            allNotes = listOf(
                sampleNote(1, "Old context", status = NoteStatus.EXPORTED),
                sampleNote(2, "New reply", status = NoteStatus.NEW, replyTo = 1),
            ),
            tagFilter = null,
            exportNumber = 2,
            exportTimeMillis = baseTime,
            categories = listOf("Projects"),
            strings = strings,
            zone = zone,
        )
        assertTrue(withContextResult.markdown.contains("CONTEXT (EXPORTED EARLIER"))
        assertTrue(withContextResult.markdown.contains("Old context"))
        assertTrue(withContextResult.markdown.contains("New reply"))
    }

    @Test
    fun `custom template missing NOTES_BODY safely appends metadata, context, and notes`() {
        val customWithoutNotes = "My custom short prompt for AI.\nCategories:\n{{CATEGORIES_LIST}}"
        val strings = PromptTemplateProvider.buildExportStrings(AiPreset.UNIVERSAL, customWithoutNotes, enResources)
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(
                sampleNote(1, "Earlier note", status = NoteStatus.EXPORTED),
                sampleNote(2, "Important follow-up", status = NoteStatus.NEW, replyTo = 1),
            ),
            tagFilter = null,
            exportNumber = 7,
            exportTimeMillis = baseTime,
            categories = listOf("Work"),
            strings = strings,
            zone = zone,
        )
        assertTrue(result.markdown.startsWith("My custom short prompt for AI.\nCategories:\n- Work"))
        assertTrue(result.markdown.contains("EXPORT METADATA"))
        assertTrue(result.markdown.contains("#7"))
        assertTrue(result.markdown.contains("Earlier note"))
        assertTrue(result.markdown.contains("Important follow-up"))
    }

    @Test
    fun `exportPromptLanguage maps to expected locale tags and selects matching template language`() {
        val expectedTags = mapOf(
            ExportPromptLanguage.FOLLOW_APP to null,
            ExportPromptLanguage.EN to "en",
            ExportPromptLanguage.RU to "ru",
            ExportPromptLanguage.UK to "uk",
            ExportPromptLanguage.PL to "pl",
            ExportPromptLanguage.ES to "es",
            ExportPromptLanguage.DE to "de",
            ExportPromptLanguage.FR to "fr",
            ExportPromptLanguage.IT to "it",
            ExportPromptLanguage.PT to "pt",
        )
        assertEquals(expectedTags.size, ExportPromptLanguage.entries.size)
        for (lang in ExportPromptLanguage.entries) {
            assertEquals(expectedTags.getValue(lang), lang.languageTag)
        }

        val enExport = MarkdownExportGenerator.generate(
            allNotes = listOf(sampleNote(1, "Note")),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = baseTime,
            categories = emptyList(),
            strings = PromptTemplateProvider.buildExportStrings(AiPreset.CLAUDE, "", enResources),
            zone = zone,
        )
        val ruExport = MarkdownExportGenerator.generate(
            allNotes = listOf(sampleNote(1, "Note")),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = baseTime,
            categories = emptyList(),
            strings = PromptTemplateProvider.buildExportStrings(AiPreset.CLAUDE, "", ruResources),
            zone = zone,
        )
        assertTrue(enExport.markdown.contains("INSTRUCTIONS FOR THE AI NOTE PROCESSOR"))
        assertTrue(ruExport.markdown.contains("ИНСТРУКЦИЯ ДЛЯ ИИ-ОБРАБОТЧИКА ЗАМЕТОК"))
    }
}
