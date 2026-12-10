package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class GuidedHelpResourcesTest {
    private val module =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "src/main/res/values/guided_help.xml").exists() }

    @Test
    fun allGuideInstructionsAndRatingMessagesHaveMatchingTranslationsAndArguments() {
        val base = strings("values")
        for (locale in listOf("values-es", "values-ca", "values-it")) {
            val translated = strings(locale)
            assertEquals(locale, base.keys, translated.keys)
            base.forEach { (key, value) ->
                assertTrue("$locale/$key must explain the feature", translated.getValue(key).isNotBlank())
                assertEquals("$locale/$key", arguments(value), arguments(translated.getValue(key)))
            }
        }
    }

    private fun arguments(value: String) = Regex("%(?:\\d+\\$)?[a-zA-Z]").findAll(value).map { it.value }.sorted().toList()

    private fun strings(locale: String): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val document = factory.newDocumentBuilder().parse(File(module, "src/main/res/$locale/guided_help.xml"))
        val nodes = document.getElementsByTagName("string")
        return (0 until nodes.length).associate { index ->
            val node = nodes.item(index) as org.w3c.dom.Element
            node.getAttribute("name") to node.textContent
        }
    }
}
