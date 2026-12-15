package com.slopnotes.app.domain.links

import com.slopnotes.app.data.db.LinkPreviewDao
import com.slopnotes.app.data.db.LinkPreviewEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Best-effort background fetcher for `<title>` metadata of URLs in saved notes.
 * Silently ignores any network/offline error so the app remains 100% offline-friendly.
 */
class LinkTitleFetcher(private val linkPreviewDao: LinkPreviewDao) {

    suspend fun fetchMissingTitles(text: String) = withContext(Dispatchers.IO) {
        val urls = LinkTitleParser.extractUrls(text)
        if (urls.isEmpty()) return@withContext
        for (url in urls) {
            if (linkPreviewDao.getByUrl(url) != null) continue
            val title = runCatching { fetchTitle(url) }.getOrNull() ?: continue
            linkPreviewDao.upsert(
                LinkPreviewEntity(
                    url = url,
                    title = title,
                    fetchedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    private fun fetchTitle(rawUrl: String): String? {
        val connection = (URL(rawUrl).openConnection() as? HttpURLConnection) ?: return null
        return try {
            connection.instanceFollowRedirects = true
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code !in 200..299) return null
            val contentType = connection.contentType.orEmpty()
            if (contentType.isNotEmpty() && !contentType.contains("html", ignoreCase = true)) return null

            val bytes = connection.inputStream.use { input ->
                val buffer = ByteArray(4096)
                val out = ByteArrayOutputStream()
                var total = 0
                while (total < MAX_BYTES) {
                    val read = input.read(buffer, 0, minOf(buffer.size, MAX_BYTES - total))
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    total += read
                }
                out.toByteArray()
            }
            val charset = parseCharset(contentType) ?: Charsets.UTF_8
            LinkTitleParser.extractTitle(String(bytes, charset))
        } finally {
            connection.disconnect()
        }
    }

    private fun parseCharset(contentType: String): java.nio.charset.Charset? {
        val match = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(contentType) ?: return null
        return runCatching { java.nio.charset.Charset.forName(match.groupValues[1]) }.getOrNull()
    }

    private companion object {
        const val TIMEOUT_MS = 3_000
        const val MAX_BYTES = 64 * 1024
        const val USER_AGENT = "SlopNotes/1.0"
    }
}
