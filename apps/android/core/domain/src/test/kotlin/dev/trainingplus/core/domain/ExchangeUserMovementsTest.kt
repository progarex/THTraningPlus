package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExchangeUserMovementsTest {
    private val squat = CatalogMovement("air_squat", "Air squat", "Sentadilla", Measure.REPS, "GYMNASTICS")
    private val sandbag = CatalogMovement("user-sandbag-clean", "Sandbag clean", "Sandbag clean", Measure.REPS, "STRONGMAN")
    private val catalog = ExchangeConverter(listOf(squat))
    private val device = ExchangeConverter(listOf(squat, sandbag))

    private val workout =
        LibraryWorkout(
            id = "custom-sandbag",
            name = "Sandbag day",
            category = "CUSTOM",
            blocks =
                listOf(
                    WorkoutBlock(
                        WorkoutFormat.FOR_TIME,
                        ScoreType.TIME,
                        listOf(
                            Prescription("user-sandbag-clean", reps = 20, rxLoadKg = RxLoad(40.0, 40.0)),
                            Prescription("air_squat", reps = 30),
                        ),
                    ),
                ),
            tags = emptyList(),
        )

    private val result =
        TrainingResult(
            id = "journal-2026-12-01",
            workout = workout.copy(id = "journal", tags = listOf("quick-journal")),
            profile = LocalProfile("Ana"),
            blocks = listOf(BlockResult(PerformedScore.Time(400), Division.RX)),
            date = "2026-12-01",
            savedAt = 1,
        )

    private fun file(movements: List<CatalogMovement>) =
        ExchangeEnvelope(
            contents =
                ExchangeContents(
                    workouts = listOf(device.export(workout)),
                    results = listOf(result),
                    movements = movements,
                ),
        ).encode()

    @Test
    fun filesWithoutUserMovementsKeepTheirShapeAndOldFilesStillDecode() {
        val plain = ExchangeEnvelope(contents = ExchangeContents(workouts = listOf(catalog.export(workout.copy(blocks = emptyList())))))
        val text = plain.encode()
        assertFalse("movements" in ExchangeJson.parseToJsonElement(text).jsonObject.getValue("contents").jsonObject, text)
        assertTrue(text.contains("\"schemaVersion\": 1"))
        val old = ExchangeText.parse("""{"format":"opentraining","schemaVersion":4,"contents":{"workouts":[]}}""")
        assertTrue(old.contents.movements.isEmpty())
    }

    @Test
    fun userMovementsRaiseTheSchemaSoOlderAppsRejectInsteadOfBreaking() {
        val text = file(listOf(sandbag))
        assertTrue(text.contains("\"schemaVersion\": 5"))
        val parsed = ExchangeText.parse(text)
        assertEquals(listOf(sandbag), parsed.contents.movements)
        assertEquals(setOf("user-sandbag-clean"), ExchangeMovements.referenced(parsed.contents))
        // A reference alone (e.g. a results-only export) also needs the newer schema.
        assertTrue(file(emptyList()).contains("\"schemaVersion\": 5"))
    }

    @Test
    fun importAddsMissingUserMovementsSoWorkoutsStayStructuredAndResultsValidate() {
        val invalid = listOf(squat.copy(nameEn = "Hijacked squat"), sandbag.copy(key = "user-bad key"), sandbag.copy(category = "x"))
        val plan =
            ImportPlanner.plan(ExchangeText.parse(file(listOf(sandbag) + invalid)), ExistingData(), catalog, includeResults = true)
        assertTrue(plan.canImport, plan.errors.toString())
        assertEquals(listOf(sandbag), plan.movements)
        assertEquals(workout.blocks, plan.newWorkouts.single().blocks)
        assertFalse(plan.newWorkouts.single().tags.contains(FreeformWorkouts.TAG))
        assertEquals(listOf(result), plan.results)
        assertEquals(listOf("3 custom movement(s) were skipped because they are invalid."), plan.warnings)
    }

    @Test
    fun movementsAlreadyOnTheDeviceAreKept() {
        val renamed = sandbag.copy(nameEn = "Renamed elsewhere")
        val plan = ImportPlanner.plan(ExchangeText.parse(file(listOf(renamed))), ExistingData(), device, includeResults = true)
        assertTrue(plan.canImport, plan.errors.toString())
        assertTrue(plan.movements.isEmpty())
        assertEquals(workout.blocks, plan.newWorkouts.single().blocks)
    }

    @Test
    fun missingDefinitionsFallBackToQuickLogAndWarnForResults() {
        val plan = ImportPlanner.plan(ExchangeText.parse(file(emptyList())), ExistingData(), catalog, includeResults = true)
        assertTrue(plan.canImport, plan.errors.toString())
        assertTrue(plan.newWorkouts.single().tags.contains(FreeformWorkouts.TAG))
        assertTrue(plan.warnings.any { it.contains("custom movements") }, plan.warnings.toString())
        assertEquals(listOf(result), plan.results)
    }

    @Test
    fun sanitizeKeepsOnlyUsableUserMovements() {
        val cleaned = ExchangeMovements.sanitize(sandbag.copy(nameEn = "  Sandbag\u0000 clean  ", nameEs = " ", nameIt = ""))
        assertEquals(sandbag.copy(nameEn = "Sandbag clean", nameEs = "Sandbag clean"), cleaned)
        assertNull(ExchangeMovements.sanitize(squat))
        assertNull(ExchangeMovements.sanitize(sandbag.copy(nameEn = " ")))
        assertNull(ExchangeMovements.sanitize(sandbag.copy(key = "user-")))
        assertTrue(ExchangeMovements.isUser("user-x"))
        assertFalse(ExchangeMovements.isUser("pull_up"))
    }
}
