package com.slopnotes.app.domain.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TagParserTest {

    @Test
    fun `finds latin and cyrillic tags`() {
        val tags = TagParser.extractTags("Idea #Project and #идея про #Кошки_2 и #to-do")
        assertEquals(listOf("#project", "#идея", "#кошки_2", "#to-do"), tags)
    }

    @Test
    fun `punctuation does not become part of a tag`() {
        assertEquals(listOf("#a", "#б", "#c", "#d"), TagParser.extractTags("(#a), #б. #c! \"#d\""))
    }

    @Test
    fun `hash inside a word is not a tag`() {
        assertTrue(TagParser.extractTags("mail#test слово#тег C#").isEmpty())
    }

    @Test
    fun `lone hash is not a tag`() {
        assertTrue(TagParser.extractTags("# heading and # alone #").isEmpty())
    }

    @Test
    fun `tags are deduplicated case-insensitively`() {
        assertEquals(listOf("#work"), TagParser.extractTags("#Work #work #WORK"))
    }

    @Test
    fun `tag at line boundaries is found`() {
        assertEquals(listOf("#one", "#два"), TagParser.extractTags("#one\n#два"))
    }

    @Test
    fun `match ranges include the hash`() {
        val text = "hi #тег!"
        val match = TagParser.findTags(text).single()
        assertEquals("#тег", text.substring(match.range))
        assertEquals("#тег", match.tag)
    }

    @Test
    fun `query is detected while typing a tag`() {
        val text = "note #pro"
        val query = TagParser.tagQueryAt(text, text.length)!!
        assertEquals(5, query.start)
        assertEquals("pro", query.prefix)
    }

    @Test
    fun `query works for cyrillic and an empty prefix`() {
        assertEquals("ид", TagParser.tagQueryAt("#ид", 3)!!.prefix)
        assertEquals("", TagParser.tagQueryAt("text #", 6)!!.prefix)
    }

    @Test
    fun `query is null outside of a tag`() {
        assertNull(TagParser.tagQueryAt("plain text", 5))
        assertNull(TagParser.tagQueryAt("mail#tag", 8))
        assertNull(TagParser.tagQueryAt("#tag ", 5))
    }

    @Test
    fun `cursor in the middle of a tag keeps the whole word as range`() {
        val query = TagParser.tagQueryAt("#hello world", 3)!!
        assertEquals("he", query.prefix)
        assertEquals(0, query.start)
        assertEquals(6, query.end)
    }

    @Test
    fun `suggestion replaces the tag word and adds a space`() {
        val (text, cursor) = TagParser.applySuggestion("see #pr now", 7, "#project")!!
        assertEquals("see #project  now", text)
        assertEquals(13, cursor)
    }

    @Test
    fun `suggestion at the end of text`() {
        val (text, cursor) = TagParser.applySuggestion("a #и", 4, "#идея")!!
        assertEquals("a #идея ", text)
        assertEquals(8, cursor)
    }
}
