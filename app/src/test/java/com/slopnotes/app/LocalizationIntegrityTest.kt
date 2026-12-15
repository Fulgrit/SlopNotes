package com.slopnotes.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizationIntegrityTest {

    private val allLocales = listOf(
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

    private val formatSpecRegex = Regex("%(?:\\d+\\$)?[sd]|%%")
    private val templateVarRegex = Regex("\\{\\{\\w+\\}\\}")
    private val unescapedApostropheRegex = Regex("(?<!\\\\)'")

    private fun resolveStringsFile(valuesDir: String): File {
        val candidates = listOf(
            File("src/main/res/$valuesDir/strings.xml"),
            File("app/src/main/res/$valuesDir/strings.xml"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Missing strings.xml for $valuesDir (checked ${candidates.map { it.path }})")
    }

    private data class ParsedResources(
        val strings: Map<String, String>,
        val plurals: Set<String>,
        val stringArrays: Map<String, List<String>>,
    )

    private fun parseStringsXml(valuesDir: String): ParsedResources {
        val file = resolveStringsFile(valuesDir)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val root = doc.documentElement
        val children = root.childNodes

        val strings = linkedMapOf<String, String>()
        val plurals = linkedSetOf<String>()
        val arrays = linkedMapOf<String, List<String>>()

        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            val name = node.getAttribute("name")
            when (node.tagName) {
                "string" -> {
                    val value = node.textContent
                    assertTrue(
                        "$valuesDir key '$name' contains unescaped apostrophe",
                        !unescapedApostropheRegex.containsMatchIn(value),
                    )
                    assertTrue(
                        "$valuesDir duplicate <string name=\"$name\">",
                        !strings.containsKey(name),
                    )
                    strings[name] = value
                }
                "plurals" -> {
                    plurals += name
                    val itemNodes = node.getElementsByTagName("item")
                    assertTrue("$valuesDir plurals '$name' must not be empty", itemNodes.length > 0)
                    for (j in 0 until itemNodes.length) {
                        val itemValue = itemNodes.item(j).textContent
                        assertTrue(
                            "$valuesDir plurals '$name' contains unescaped apostrophe",
                            !unescapedApostropheRegex.containsMatchIn(itemValue),
                        )
                    }
                }
                "string-array" -> {
                    val items = mutableListOf<String>()
                    val itemNodes = node.getElementsByTagName("item")
                    for (j in 0 until itemNodes.length) {
                        val itemValue = itemNodes.item(j).textContent
                        assertTrue(
                            "$valuesDir string-array '$name' contains unescaped apostrophe",
                            !unescapedApostropheRegex.containsMatchIn(itemValue),
                        )
                        items += itemValue
                    }
                    arrays[name] = items
                }
            }
        }
        return ParsedResources(strings, plurals, arrays)
    }

    @Test
    fun `all 9 locale strings xml files are valid and match English keys and placeholders`() {
        val base = parseStringsXml("values")
        assertTrue("Base strings.xml must contain strings", base.strings.isNotEmpty())
        assertEquals(4, base.stringArrays["default_categories"]?.size)

        for (localeDir in allLocales.drop(1)) {
            val localized = parseStringsXml(localeDir)

            val missingKeys = base.strings.keys - localized.strings.keys
            val extraKeys = localized.strings.keys - base.strings.keys
            assertTrue("$localeDir missing keys: $missingKeys", missingKeys.isEmpty())
            assertTrue("$localeDir extra keys: $extraKeys", extraKeys.isEmpty())

            assertEquals("$localeDir plurals mismatch", base.plurals, localized.plurals)
            assertEquals("$localeDir string-array keys mismatch", base.stringArrays.keys, localized.stringArrays.keys)
            assertEquals(
                "$localeDir default_categories count mismatch",
                base.stringArrays["default_categories"]?.size,
                localized.stringArrays["default_categories"]?.size,
            )

            for ((key, baseValue) in base.strings) {
                val locValue = localized.strings.getValue(key)
                assertTrue("$localeDir key '$key' must not be blank", locValue.isNotBlank())

                val expectedSpecs = formatSpecRegex.findAll(baseValue).map { it.value }.sorted().toList()
                val actualSpecs = formatSpecRegex.findAll(locValue).map { it.value }.sorted().toList()
                assertEquals(
                    "$localeDir key '$key' format specifiers mismatch",
                    expectedSpecs,
                    actualSpecs,
                )

                val expectedVars = templateVarRegex.findAll(baseValue).map { it.value }.sorted().toList()
                val actualVars = templateVarRegex.findAll(locValue).map { it.value }.sorted().toList()
                assertEquals(
                    "$localeDir key '$key' template placeholders mismatch",
                    expectedVars,
                    actualVars,
                )
            }
        }
    }
}
