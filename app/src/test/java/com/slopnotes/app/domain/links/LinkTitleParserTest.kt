package com.slopnotes.app.domain.links

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkTitleParserTest {

    @Test
    fun `extracts title case-insensitively and normalizes whitespace`() {
        val html = """
            <html><head>
            <TITLE lang="en">  Kotlin   Coroutines
              Guide </TITLE>
            </head></html>
        """.trimIndent()
        assertEquals("Kotlin Coroutines Guide", LinkTitleParser.extractTitle(html))
    }

    @Test
    fun `decodes basic and numeric html entities`() {
        val html = "<title>A &amp; B &quot;C&quot; &#39;D&#39; &lt;E&gt;&nbsp;&#8212; &#x2605;</title>"
        assertEquals("A & B \"C\" 'D' <E> — ★", LinkTitleParser.extractTitle(html))
    }

    @Test
    fun `returns null when title is absent or empty`() {
        assertNull(LinkTitleParser.extractTitle("<html><body>hi</body></html>"))
        assertNull(LinkTitleParser.extractTitle("<title>   </title>"))
    }

    @Test
    fun `extractUrls strips trailing sentence punctuation`() {
        val text = "Look at https://example.com/a?x=1, and (https://kotlinlang.org/docs/home.html)."
        assertEquals(
            listOf("https://example.com/a?x=1", "https://kotlinlang.org/docs/home.html"),
            LinkTitleParser.extractUrls(text),
        )
    }

    @Test
    fun `replaceBareUrls replaces bare urls and leaves markdown links intact`() {
        val text = "Read https://a.test/post and [Existing](https://b.test/old) today."
        val titles = mapOf(
            "https://a.test/post" to "Post [1]",
            "https://b.test/old" to "Should not override",
        )
        assertEquals(
            "Read [Post \\[1\\]](https://a.test/post) and [Existing](https://b.test/old) today.",
            LinkTitleParser.replaceBareUrls(text, titles),
        )
    }

    @Test
    fun `replaceBareUrls merges matching title on preceding line instead of duplicating`() {
        val text = "Amazon.pl: Zakupy online\nhttps://www.amazon.pl/"
        val titles = mapOf("https://www.amazon.pl/" to "Amazon.pl: Zakupy online")
        assertEquals(
            "[Amazon.pl: Zakupy online](https://www.amazon.pl/)",
            LinkTitleParser.replaceBareUrls(text, titles),
        )
    }

    @Test
    fun `replaceBareUrls merges preceding line case-insensitively and across blank line`() {
        val text = "Notes:\n  amazon.pl: zakupy online  \n\nhttps://www.amazon.pl/\nDone"
        val titles = mapOf("https://www.amazon.pl/" to "Amazon.pl: Zakupy online")
        assertEquals(
            "Notes:\n  [Amazon.pl: Zakupy online](https://www.amazon.pl/)\nDone",
            LinkTitleParser.replaceBareUrls(text, titles),
        )
    }

    @Test
    fun `replaceBareUrls merges matching title right before url on the same line`() {
        val text = "Buy here: Amazon.pl: Zakupy online https://www.amazon.pl/"
        val titles = mapOf("https://www.amazon.pl/" to "Amazon.pl: Zakupy online")
        assertEquals(
            "Buy here: [Amazon.pl: Zakupy online](https://www.amazon.pl/)",
            LinkTitleParser.replaceBareUrls(text, titles),
        )
    }

    @Test
    fun `replaceBareUrls preserves non-matching preceding line`() {
        val text = "Gift idea for mom\nhttps://www.amazon.pl/"
        val titles = mapOf("https://www.amazon.pl/" to "Amazon.pl: Zakupy online")
        assertEquals(
            "Gift idea for mom\n[Amazon.pl: Zakupy online](https://www.amazon.pl/)",
            LinkTitleParser.replaceBareUrls(text, titles),
        )
    }
}
