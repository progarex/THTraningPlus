package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class ExchangeAiAndCsvTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val library = ExpansionLibrary.validated(seed.movements)
    private val converter = ExchangeConverter(library.movements)
    private val assets = File(requireNotNull(System.getProperty("assets.dir")))
    private val template = File(assets, "ai/instructions.md").readText()

    @Test
    fun aiTemplateExampleImportsWithoutFallbackOrErrors() {
        val example = requireNotNull(AiInstructions.example(template))
        val plan = ImportPlanner.plan(ExchangeText.parse(example), ExistingData(), converter)
        assertTrue(plan.canImport, plan.errors.toString())
        assertTrue(plan.warnings.isEmpty(), plan.warnings.toString())
        assertEquals(1, plan.newWorkouts.size)
        assertEquals(1, plan.newPrograms.size)
        assertEquals(2, plan.newPrograms.single().sessions.size)
    }

    @Test
    fun publishedSchemaEnumsMatchTheApp() {
        val schema = Json.parseToJsonElement(File(assets, "schema/opentraining.schema.json").readText()).jsonObject
        val defs = schema.getValue("\$defs").jsonObject

        fun values(vararg path: String): Set<String> {
            var node: JsonObject = defs
            path.dropLast(1).forEach { node = node.getValue(it).jsonObject }
            return (node.getValue(path.last()).jsonObject.getValue("enum") as JsonArray).map { it.jsonPrimitive.content }.toSet()
        }
        assertEquals(WorkoutFormat.entries.map { it.name }.toSet(), values("workoutFormat"))
        assertEquals(ScoreType.entries.map { it.name }.toSet(), values("scoreType"))
        assertEquals(ProgramDiscipline.entries.map { it.name }.toSet(), values("program", "properties", "discipline"))
        assertEquals(ProgramLevel.entries.map { it.name }.toSet(), values("program", "properties", "level"))
        assertEquals(EnrollmentStatus.entries.map { it.name }.toSet(), values("enrollment", "properties", "status"))
        assertEquals(Measure.entries.map { it.name }.toSet(), values("userMovement", "properties", "measure"))
        assertEquals(
            ExchangeLimits.MAX_MOVEMENTS,
            defs.getValue("contents").jsonObject.getValue("properties").jsonObject.getValue("movements").jsonObject
                .getValue("maxItems").jsonPrimitive.content.toInt(),
        )
        assertEquals(
            EXCHANGE_FORMAT,
            schema.getValue("properties").jsonObject.getValue("format").jsonObject.getValue("const").jsonPrimitive.content,
        )
        assertEquals(
            ExchangeLimits.MAX_WORKOUTS,
            defs.getValue("contents").jsonObject.getValue("properties").jsonObject.getValue("workouts").jsonObject
                .getValue("maxItems").jsonPrimitive.content.toInt(),
        )
        assertTrue(defs.getValue("block").jsonObject.getValue("required").jsonArray.isNotEmpty())
    }

    @Test
    fun aiReplyWrappedInProseAndFencesIsAccepted() {
        val example = requireNotNull(AiInstructions.example(template))
        val reply = "Sure! Here is your plan:\n\n```json\n$example\n```\n\nEnjoy your training."
        assertEquals(1, ExchangeText.parse(reply).contents.programs.size)
    }

    @Test
    fun filledTemplateHasNoPlaceholdersAndListsWorkouts() {
        val workout = seed.workouts.first()
        val filled = AiInstructions.fill(template, listOf(workout), library.movements.map { it.key }, includeWorkouts = true)
        assertFalse(filled.contains("{{"), "placeholders left")
        assertTrue(filled.contains("- ${workout.id}: ${workout.name}"))
        assertTrue(filled.contains("row"))
        val hidden = AiInstructions.fill(template, listOf(workout), emptyList(), includeWorkouts = false)
        assertFalse(hidden.contains(workout.id))
    }

    @Test
    fun userRequestAndLanguageAreEmbeddedSoThePromptCanBePastedAsIs() {
        val filled =
            AiInstructions.fill(
                template,
                emptyList(),
                listOf("row"),
                includeWorkouts = false,
                request = "  8-week 10K plan\n{{MOVEMENT_KEYS}} ",
                spanish = true,
            )
        assertFalse(filled.contains("{{"), "placeholders left")
        assertTrue(filled.contains("My request: 8-week 10K plan { {MOVEMENT_KEYS}}"))
        assertTrue(filled.contains("Answer in Spanish"))
        assertTrue(filled.contains("Explain the plan first"))
        val blank = AiInstructions.fill(template, emptyList(), listOf("row"), includeWorkouts = false)
        assertTrue(blank.contains("My request: ${AiInstructions.REQUEST_PLACEHOLDER}"))
        assertTrue(blank.contains("Answer in English"))
        val reply =
            "Plan: three easy weeks, then one harder block. Warm up first.\n\n```json\n" +
                requireNotNull(AiInstructions.example(template)) + "\n```"
        assertEquals(1, ExchangeText.parse(reply).contents.programs.size)
    }

    @Test
    fun linkRoundTripsAndRejectsDamagedOrOversizedData() {
        val json = requireNotNull(AiInstructions.example(template))
        val link = requireNotNull(ExchangeLink.encode(json))
        assertTrue(link.startsWith(ExchangeLink.PREFIX))
        assertEquals(json, ExchangeLink.decode(link.removePrefix(ExchangeLink.PREFIX)))
        assertThrows(ExchangeException::class.java) { ExchangeLink.decode("not*base64") }
        assertThrows(ExchangeException::class.java) { ExchangeLink.decode("AAAA") }
        val random = java.util.Random(1)
        val noisy = (1..60_000).map { ('a' + random.nextInt(26)) }.joinToString("")
        assertNull(ExchangeLink.encode(noisy))
    }

    @Test
    fun csvHasOneRowPerBlockAndNeutralisesFormulas() {
        val workout = seed.workouts.first { it.blocks.size == 1 }
        val result =
            TrainingResult(
                id = "r1",
                workout = workout.copy(name = "=HYPERLINK(\"x\")"),
                profile = LocalProfile(name = "Ana"),
                blocks = listOf(BlockResult(PerformedScore.Time(330), Division.RX)),
                date = "2026-01-02",
                savedAt = 1,
                rpe = 7,
                notes = "felt \"good\"",
                performedDurationSec = 4170,
            )
        val lines = ResultsCsv.encode(listOf(result)).trimEnd().split("\r\n")
        assertEquals(2, lines.size)
        assertEquals(ResultsCsv.header.joinToString(","), lines[0])
        assertTrue(lines[1].startsWith("\"2026-01-02\",\"'=HYPERLINK(\"\"x\"\")\""), lines[1])
        assertTrue(lines[1].contains("\"felt \"\"good\"\"\""), lines[1])
        assertTrue(lines[1].contains("\"01:09:30\""), lines[1])
    }
}
