package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class LocalizationResourceTest {
    private val android =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .first { File(it, "settings.gradle.kts").exists() }
    private val modules =
        listOf("core/designsystem", "feature/competition", "feature/gps", "feature/health", "feature/share", "feature/workouts")

    @Test
    fun packagedCatalanAndItalianResourcesHaveEveryKeyAndMatchingFormatArguments() {
        modules.forEach { module ->
            val resources = File(android, "$module/src/main/res")
            val base = strings(File(resources, "values"))
            listOf("ca", "it").forEach { language ->
                val localized = strings(File(resources, "values-$language"))
                assertTrue("$module/$language missing ${base.keys - localized.keys}", localized.keys.containsAll(base.keys))
                base.forEach { (key, text) ->
                    val expected = arguments(text)
                    assertEquals("$module/$language/$key arguments", expected, arguments(localized.getValue(key)))
                }
            }
        }
    }

    private fun arguments(text: String): List<String> = Regex("%(?:\\d+\\$)?[a-zA-Z]").findAll(text).map { it.value }.sorted().toList()

    private fun strings(directory: File): Map<String, String> =
        buildMap {
            val factory = DocumentBuilderFactory.newInstance()
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            directory.listFiles { file -> file.extension == "xml" }.orEmpty().forEach { file ->
                val nodes = factory.newDocumentBuilder().parse(file).getElementsByTagName("string")
                for (i in 0 until nodes.length) {
                    val element = nodes.item(i) as org.w3c.dom.Element
                    if (element.getAttribute("translatable") != "false") {
                        put(element.getAttribute("name"), element.textContent)
                    }
                }
            }
        }
}
