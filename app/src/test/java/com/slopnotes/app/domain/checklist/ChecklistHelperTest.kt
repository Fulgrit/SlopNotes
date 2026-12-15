package com.slopnotes.app.domain.checklist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChecklistHelperTest {

    @Test
    fun `toggle adds prefix on empty or plain line`() {
        val empty = ChecklistHelper.toggleChecklistOnCurrentLine("", 0)
        assertEquals("- [ ] ", empty.text)
        assertEquals(6, empty.cursor)

        val plain = ChecklistHelper.toggleChecklistOnCurrentLine("Buy coffee", 3)
        assertEquals("- [ ] Buy coffee", plain.text)
        assertEquals(9, plain.cursor)
    }

    @Test
    fun `toggle removes unchecked or checked prefix on current line`() {
        val unchecked = ChecklistHelper.toggleChecklistOnCurrentLine("- [ ] Buy coffee", 8)
        assertEquals("Buy coffee", unchecked.text)
        assertEquals(2, unchecked.cursor)

        val checked = ChecklistHelper.toggleChecklistOnCurrentLine("Title\n- [x] Done\nEnd", 12)
        assertEquals("Title\nDone\nEnd", checked.text)
        assertEquals(6, checked.cursor)
    }

    @Test
    fun `enter on non-empty checklist item continues with new checkbox`() {
        val oldText = "- [ ] Buy coffee"
        val newText = "$oldText\n"
        val edit = ChecklistHelper.handleInputChange(oldText, oldText.length, newText, newText.length)!!
        assertEquals("- [ ] Buy coffee\n- [ ] ", edit.text)
        assertEquals(edit.text.length, edit.cursor)
    }

    @Test
    fun `enter on checked item also continues with unchecked item`() {
        val oldText = "- [x] First"
        val newText = "$oldText\n"
        val edit = ChecklistHelper.handleInputChange(oldText, oldText.length, newText, newText.length)!!
        assertEquals("- [x] First\n- [ ] ", edit.text)
    }

    @Test
    fun `enter on empty checklist item exits checklist mode`() {
        val oldText = "- [ ] First\n- [ ] "
        val newText = "$oldText\n"
        val edit = ChecklistHelper.handleInputChange(oldText, oldText.length, newText, newText.length)!!
        assertEquals("- [ ] First\n", edit.text)
        assertEquals(edit.text.length, edit.cursor)
    }

    @Test
    fun `enter on plain text returns null`() {
        val oldText = "Hello world"
        val newText = "$oldText\n"
        assertNull(ChecklistHelper.handleInputChange(oldText, oldText.length, newText, newText.length))
    }

    @Test
    fun `parseLines and toggleLineCheckbox handle multiline notes`() {
        val text = "Shopping:\n- [ ] Milk\n- [x] Bread\nNote"
        val lines = ChecklistHelper.parseLines(text)
        assertEquals(4, lines.size)
        assertTrue(lines[0] is NoteLine.Plain)
        assertEquals(NoteLine.Checklist(1, false, "Milk"), lines[1])
        assertEquals(NoteLine.Checklist(2, true, "Bread"), lines[2])
        assertTrue(lines[3] is NoteLine.Plain)

        val toggled = ChecklistHelper.toggleLineCheckbox(text, 1)
        assertEquals("Shopping:\n- [x] Milk\n- [x] Bread\nNote", toggled)
        assertEquals(text, ChecklistHelper.toggleLineCheckbox(toggled, 1))
    }
}
