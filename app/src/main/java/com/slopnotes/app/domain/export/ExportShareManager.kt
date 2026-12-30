package com.slopnotes.app.domain.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.core.content.FileProvider
import com.slopnotes.app.R
import com.slopnotes.app.data.prefs.AiPreset
import com.slopnotes.app.data.prefs.ExportPromptLanguage
import com.slopnotes.app.data.repository.ExportCommit
import com.slopnotes.app.domain.media.MediaStorageManager
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportMode {
    MD_WITH_PHOTOS,
    ZIP,
    MD_ONLY,
}

/** Writes export files/bundles to cache, builds share intents, copies to clipboard and loads localized templates. */
class ExportShareManager(private val context: Context) {

    /** Loads template resources using either the current app locale or an explicit export prompt language. */
    fun templateResources(language: ExportPromptLanguage = ExportPromptLanguage.FOLLOW_APP): PromptTemplateResources {
        val localizedContext = localizedContextFor(language)
        val res = localizedContext.resources
        return PromptTemplateResources(
            headerBlock = res.getString(R.string.export_header_block),
            introBlock = res.getString(R.string.export_intro_block),
            strictRulesBlock = res.getString(R.string.export_strict_rules_block),
            categoriesBlock = res.getString(R.string.export_categories_block),
            formatGemini = res.getString(R.string.export_format_gemini),
            formatChatGpt = res.getString(R.string.export_format_chatgpt),
            formatClaude = res.getString(R.string.export_format_claude),
            formatObsidian = res.getString(R.string.export_format_obsidian),
            formatUniversal = res.getString(R.string.export_format_universal),
            metadataBlock = res.getString(R.string.export_metadata_block),
            contextTemplate = res.getString(R.string.export_context_template),
            notesTemplate = res.getString(R.string.export_notes_template),
            noCategories = res.getString(R.string.export_no_categories),
            attachmentsLabel = res.getString(R.string.export_attachments_label),
            voiceNoteLabel = res.getString(R.string.export_voice_note),
            videoLabel = res.getString(R.string.export_video),
        )
    }

    fun defaultTemplate(
        preset: AiPreset,
        language: ExportPromptLanguage = ExportPromptLanguage.FOLLOW_APP,
    ): String = PromptTemplateProvider.buildDefaultTemplate(preset, templateResources(language))

    /** Template pieces resolved for the active AI preset, optional custom template, and prompt language. */
    fun exportStrings(
        preset: AiPreset = AiPreset.GEMINI,
        customTemplate: String = "",
        language: ExportPromptLanguage = ExportPromptLanguage.FOLLOW_APP,
    ): ExportStrings = PromptTemplateProvider.buildExportStrings(
        preset = preset,
        customTemplate = customTemplate,
        resources = templateResources(language),
    )

    private fun localizedContextFor(language: ExportPromptLanguage): Context {
        val tag = language.languageTag ?: return context
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return context.createConfigurationContext(config)
    }

    fun cleanExportsDir(): File {
        val dir = File(context.cacheDir, EXPORTS_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.deleteRecursively() }
        return dir
    }

    /** Writes [markdown] to `cacheDir/exports/[fileName]`, removing older export files/folders. */
    fun writeExportFile(fileName: String, markdown: String): File {
        val dir = cleanExportsDir()
        return File(dir, fileName).also { it.writeText(markdown, Charsets.UTF_8) }
    }

    /**
     * Packages [commit] according to [mode] inside `cacheDir/exports/` (cleaning previous runs first)
     * and returns a system share chooser [Intent].
     */
    fun createShareIntent(
        commit: ExportCommit,
        mode: ExportMode,
        mediaManager: MediaStorageManager,
    ): Intent {
        val effectiveMode = if (commit.result.attachments.isEmpty()) ExportMode.MD_ONLY else mode
        return when (effectiveMode) {
            ExportMode.MD_ONLY -> {
                val file = writeExportFile(commit.fileName, commit.result.markdown)
                createSingleFileIntent(file, "text/markdown")
            }
            ExportMode.MD_WITH_PHOTOS -> {
                val root = cleanExportsDir()
                val runDir = File(root, "run_${System.currentTimeMillis()}").apply { mkdirs() }
                val mdFile = File(runDir, commit.fileName).also {
                    it.writeText(commit.result.markdown, Charsets.UTF_8)
                }
                val files = mutableListOf(mdFile)
                for (att in commit.result.attachments) {
                    val src = mediaManager.resolveFile(att.localPath)
                    if (src.exists()) {
                        val dst = File(runDir, att.canonicalName)
                        src.copyTo(dst, overwrite = true)
                        files += dst
                    }
                }
                if (files.size == 1) {
                    createSingleFileIntent(mdFile, "text/markdown")
                } else {
                    createMultipleFilesIntent(files)
                }
            }
            ExportMode.ZIP -> {
                val root = cleanExportsDir()
                val zipFile = File(root, commit.zipFileName)
                ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                    zos.putNextEntry(ZipEntry(commit.fileName))
                    zos.write(commit.result.markdown.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    for (att in commit.result.attachments) {
                        val src = mediaManager.resolveFile(att.localPath)
                        if (src.exists()) {
                            zos.putNextEntry(ZipEntry(att.canonicalName))
                            src.inputStream().use { input -> input.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
                createSingleFileIntent(zipFile, "application/zip")
            }
        }
    }

    /** Builds an `ACTION_SEND` chooser for [file] through the app's FileProvider. */
    fun createShareIntent(file: File): Intent = createSingleFileIntent(file, "text/markdown")

    private fun createSingleFileIntent(file: File, mimeType: String): Intent {
        val uri = uriFor(file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, context.getString(R.string.export_chooser_title)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun createMultipleFilesIntent(files: List<File>): Intent {
        val uris = ArrayList<Uri>(files.map(::uriFor))
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = ClipData.newUri(context.contentResolver, context.getString(R.string.export_title), uris.first()).apply {
                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, context.getString(R.string.export_chooser_title)).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.export_title), text))
    }

    private companion object {
        const val EXPORTS_DIR = "exports"
    }
}
