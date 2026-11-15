package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.RmCalculator
import dev.trainingplus.core.domain.RmConfirmedLiftSet
import dev.trainingplus.core.domain.RmExercise
import dev.trainingplus.core.domain.RmExerciseVariant
import dev.trainingplus.core.domain.RmMethod
import dev.trainingplus.core.domain.RmUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory

class RmPrivacyAndResourcesTest {
    private val module =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { if (File(it, "settings.gradle.kts").exists()) File(it, "feature/workouts") else it }
            .first { File(it, "src/main/res/values/rm_strings.xml").exists() }

    @Test
    fun savingPrivateEstimateDoesNotChangeExistingLocalExport() {
        val root = File(module, "build/rm-export-tests/${UUID.randomUUID()}").apply { check(mkdirs()) }
        try {
            val exporter = LocalDataExporter()
            val before = exporter.assemble(null, emptyList(), emptyList())
            val source =
                RmConfirmedLiftSet(
                    87.123456789,
                    7,
                    true,
                    RmExerciseVariant(RmExercise.OTHER, "Private RM sentinel"),
                    LocalDate.of(2026, 1, 1),
                )
            RmHistoryRepository(File(root, "no_backup")).save(RmCalculator.estimate(source, RmMethod.EPLEY), RmUnit.LB)
            val after = exporter.assemble(null, emptyList(), emptyList())
            assertEquals(before, after)
            assertFalse(after.contains("Private RM sentinel"))
            assertFalse(after.contains("87.123456789"))
            val viewModel = File(module, "src/main/kotlin/dev/trainingplus/feature/workouts/RmCalculatorViewModel.kt").readText()
            assertTrue(viewModel.contains("RmHistoryRepository(application.noBackupFilesDir)"))
            listOf("TrainingLog", "TrainingResult", "LocalDataExporter", "Exchange", "AiInstructions", "Log.").forEach {
                assertFalse("RM cannot depend on $it", viewModel.contains(it))
            }
        } finally {
            check(root.deleteRecursively())
        }
    }

    @Test
    fun everyNewStringHasAllFourTranslationsWithMatchingFormatArguments() {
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

    private fun arguments(value: String): List<String> = Regex("%(?:\\d+\\$)?[a-zA-Z]").findAll(value).map { it.value }.sorted().toList()

    private fun strings(directory: String): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        val nodes =
            factory.newDocumentBuilder().parse(
                File(module, "src/main/res/$directory/rm_strings.xml"),
            ).getElementsByTagName("string")
        return (0 until nodes.length).associate {
            val node = nodes.item(it) as org.w3c.dom.Element
            node.getAttribute("name") to node.textContent
        }
    }
}
