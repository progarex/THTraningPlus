package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.JournalError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class QuickJournalResourcesTest {
    private val module =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { if (File(it, "settings.gradle.kts").exists()) File(it, "feature/workouts") else it }
            .first { File(it, "src/main/res/values/journal_strings.xml").exists() }

    @Test
    fun everyJournalStringHasAllFourTranslationsWithMatchingFormatArguments() {
        val base = strings("values")
        assertTrue(base.size > 80)
        for (locale in listOf("values-es", "values-ca", "values-it")) {
            val translated = strings(locale)
            assertEquals(locale, base.keys, translated.keys)
            base.forEach { (key, value) ->
                assertEquals("$locale/$key", arguments(value), arguments(translated.getValue(key)))
                assertTrue("$locale/$key", translated.getValue(key).isNotBlank())
            }
        }
    }

    @Test
    fun everyJournalErrorHasAMessage() {
        val keys = strings("values").keys
        JournalError.entries.forEach { assertTrue(it.name, "journal_error_${it.name.lowercase()}" in keys) }
    }

    @Test
    fun journalUiUsesStringResourcesOnly() {
        listOf("QuickJournalScreen.kt", "QuickJournalBlocks.kt", "MovementPickerSheet.kt", "JournalInputs.kt").forEach { name ->
            val source = File(module, "src/main/kotlin/dev/trainingplus/feature/workouts/$name").readText()
            assertTrue("$name must not use wording()", !source.contains("wording("))
            assertTrue("$name must not use appText()", !source.contains("appText("))
            assertTrue("$name must not use fixed sp sizes", !Regex("\\d+\\.sp\\b").containsMatchIn(source))
        }
    }

    private fun arguments(value: String): List<String> = Regex("%(?:\\d+\\$)?[a-zA-Z]").findAll(value).map { it.value }.sorted().toList()

    private fun strings(directory: String): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val nodes =
            factory.newDocumentBuilder().parse(
                File(module, "src/main/res/$directory/journal_strings.xml"),
            ).getElementsByTagName("string")
        return (0 until nodes.length).associate {
            val node = nodes.item(it) as org.w3c.dom.Element
            node.getAttribute("name") to node.textContent
        }
    }
}
