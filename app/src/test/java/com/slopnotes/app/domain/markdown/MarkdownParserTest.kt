package com.slopnotes.app.domain.markdown

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `parses bold italic strikethrough and inline code`() {
        val tokens = MarkdownParser.parseInline("**bold** __strong__ *em* _ital_ ~~del~~ `code *not* #tag`")
        assertTrue(tokens.contains(InlineToken.Bold(listOf(InlineToken.Plain("bold")))))
        assertTrue(tokens.contains(InlineToken.Bold(listOf(InlineToken.Plain("strong")))))
        assertTrue(tokens.contains(InlineToken.Italic(listOf(InlineToken.Plain("em")))))
        assertTrue(tokens.contains(InlineToken.Italic(listOf(InlineToken.Plain("ital")))))
        assertTrue(tokens.contains(InlineToken.Strikethrough(listOf(InlineToken.Plain("del")))))
        assertTrue(tokens.contains(InlineToken.Code("code *not* #tag")))
    }

    @Test
    fun `does not italicize snake_case identifiers`() {
        val tokens = MarkdownParser.parseInline("use my_variable_name here")
        assertEquals(listOf(InlineToken.Plain("use my_variable_name here")), tokens)
    }

    @Test
    fun `parses markdown links bare urls and tags without conflicts`() {
        val tokens = MarkdownParser.parseInline("Read [Docs](https://example.com) and https://foo.bar/path #work")
        assertTrue(tokens.contains(InlineToken.Link("Docs", "https://example.com")))
        assertTrue(tokens.contains(InlineToken.AutoUrl("https://foo.bar/path")))
        assertTrue(tokens.contains(InlineToken.Tag("#work")))
    }

    @Test
    fun `headings require space so hashtags stay paragraphs`() {
        val blocks = MarkdownParser.parseBlocks("# Title 1\n## Title 2\n### Title 3\n#notheading text")
        assertEquals(
            listOf(
                MarkdownBlock.Heading(1, "Title 1"),
                MarkdownBlock.Heading(2, "Title 2"),
                MarkdownBlock.Heading(3, "Title 3"),
                MarkdownBlock.Paragraph("#notheading text"),
            ),
            blocks,
        )
    }

    @Test
    fun `blockquotes merge consecutive quote lines`() {
        val blocks = MarkdownParser.parseBlocks("> line one\n> line two\nafter")
        assertEquals(
            listOf(
                MarkdownBlock.Blockquote("line one\nline two"),
                MarkdownBlock.Paragraph("after"),
            ),
            blocks,
        )
    }

    @Test
    fun `fenced code blocks ignore headings checklists and tags`() {
        val raw = "Intro\n```kotlin\n# comment\n- [ ] not checklist #tag\n```\nEnd"
        val blocks = MarkdownParser.parseBlocks(raw)
        assertEquals(
            listOf(
                MarkdownBlock.Paragraph("Intro"),
                MarkdownBlock.CodeBlock("# comment\n- [ ] not checklist #tag", "kotlin"),
                MarkdownBlock.Paragraph("End"),
            ),
            blocks,
        )
    }

    @Test
    fun `checklists preserve exact lineIndex and allow inline markdown`() {
        val raw = "# Groceries\n- [ ] Buy **milk** #shop\n- [x] Call [Alex](https://example.com)"
        val blocks = MarkdownParser.parseBlocks(raw)
        assertEquals(3, blocks.size)
        val item1 = blocks[1] as MarkdownBlock.ChecklistItem
        val item2 = blocks[2] as MarkdownBlock.ChecklistItem

        assertEquals(1, item1.lineIndex)
        assertFalse(item1.checked)
        assertTrue(MarkdownParser.parseInline(item1.text).contains(InlineToken.Bold(listOf(InlineToken.Plain("milk")))))
        assertTrue(MarkdownParser.parseInline(item1.text).contains(InlineToken.Tag("#shop")))

        assertEquals(2, item2.lineIndex)
        assertTrue(item2.checked)
        assertTrue(MarkdownParser.parseInline(item2.text).contains(InlineToken.Link("Alex", "https://example.com")))
    }
}
