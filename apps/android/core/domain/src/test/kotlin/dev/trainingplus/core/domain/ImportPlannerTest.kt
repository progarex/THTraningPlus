package dev.trainingplus.core.domain

import dev.trainingplus.core.model.ProgramSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class ImportPlannerTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val library = ExpansionLibrary.validated(seed.movements)
    private val converter = ExchangeConverter(library.movements)
    private var counter = 0
    private val ids = { "id${++counter}" }

    private val text =
        """
        {"format":"opentraining","schemaVersion":1,"metadata":{"reviewed":false},"contents":{
          "workouts":[{"id":"w1","name":"Squat Day","type":"FOR_TIME","movements":[{"movement":"air_squat","reps":50}]}],
          "programs":[{"id":"plan","name":"Plan","weeks":1,"sessionsPerWeek":2,"sessions":[
             {"id":"a","week":1,"index":1,"workoutId":"w1"},
             {"week":1,"index":2,"workoutId":"${library.workouts.first().id}"}]}],
          "enrollments":[{"id":"e1","programId":"plan","startDate":"2025-01-06","status":"ACTIVE","isPrimary":true}]
        }}
        """.trimIndent()

    private fun plan(
        existing: ExistingData = ExistingData(workouts = library.workouts.associateBy { it.id }),
        choices: Map<String, ConflictChoice> = emptyMap(),
        includeResults: Boolean = false,
        source: String = text,
    ) = ImportPlanner.plan(ExchangeText.parse(source), existing, converter, choices, includeResults, now = 5, newId = ids)

    @Test
    fun importsNewWorkoutsAndProgramsWithRemappedIds() {
        val plan = plan()
        assertTrue(plan.canImport, plan.errors.toString())
        assertEquals("custom-w1", plan.newWorkouts.single().id)
        val program = plan.newPrograms.single()
        assertEquals(ProgramSource.IMPORTED, program.source)
        assertFalse(program.reviewed)
        assertEquals(listOf("a", "plan-w1-s2"), program.sessions.map { it.id })
        assertEquals("custom-w1", program.sessions.first().workoutId)
        assertEquals(1, plan.availableResults)
        assertTrue(plan.enrollments.isEmpty())
    }

    @Test
    fun includesProgressOnlyWhenAsked() {
        val plan = plan(includeResults = true)
        assertEquals("plan", plan.enrollments.single().programId)
        assertEquals(0, plan.availableResults)
    }

    @Test
    fun conflictsDefaultToSkipForIdsAndCopyForNames() {
        val first = plan()
        val workout = first.newWorkouts.single()
        val existing =
            ExistingData(
                workouts = library.workouts.associateBy { it.id } + (workout.id to workout.copy(description = "edited")),
                customWorkoutIds = setOf(workout.id),
            )
        val skip = plan(existing)
        val conflict = skip.conflicts.first { it.key == "workout:w1" }
        assertEquals(ConflictKind.SAME_ID, conflict.kind)
        assertEquals(ConflictChoice.SKIP, conflict.default)
        assertTrue(conflict.replaceAllowed)
        assertTrue(skip.newWorkouts.isEmpty())
        assertEquals(workout.id, skip.newPrograms.single().sessions.first().workoutId)

        val replace = plan(existing, mapOf("workout:w1" to ConflictChoice.REPLACE))
        assertEquals(workout.id, replace.replacedWorkouts.single().id)

        val renamed = text.replace("\"id\":\"w1\"", "\"id\":\"w9\"").replace("\"workoutId\":\"w1\"", "\"workoutId\":\"w9\"")
        val byName = plan(existing, source = renamed)
        val nameConflict = byName.conflicts.single { it.key == "workout:w9" }
        assertEquals(ConflictKind.SAME_NAME, nameConflict.kind)
        assertEquals("custom-id1", byName.newWorkouts.single().id)
    }

    @Test
    fun identicalItemsAreSkippedSilentlyAndBuiltInsCannotBeReplaced() {
        val first = plan()
        val program = first.newPrograms.single()
        val existing =
            ExistingData(
                workouts = library.workouts.associateBy { it.id } + first.newWorkouts.associateBy { it.id },
                customWorkoutIds = first.newWorkouts.map { it.id }.toSet(),
                programs = mapOf(program.id to program.copy(source = ProgramSource.BUILT_IN, name = "Plan", description = "Other")),
                sessionOwners = program.sessions.associate { it.id to program.id },
            )
        val again = plan(existing, mapOf("program:plan" to ConflictChoice.REPLACE))
        assertTrue(again.conflicts.none { it.key == "workout:w1" })
        val conflict = again.conflicts.single()
        assertFalse(conflict.replaceAllowed)
        assertTrue(again.replacedPrograms.isEmpty())
        assertEquals(2, again.skipped)
        assertFalse(again.canImport)
    }

    @Test
    fun reportsDanglingReferencesAndLimits() {
        val dangling = plan(source = text.replace("\"workoutId\":\"w1\"", "\"workoutId\":\"nope\""))
        assertFalse(dangling.canImport)
        assertTrue(dangling.errors.single().contains("nope"))

        val many =
            (1..201).joinToString(",") {
                """{"id":"w$it","name":"W$it","type":"FOR_TIME","movements":[{"movement":"run","distanceM":400}]}"""
            }
        val tooMany = plan(source = """{"workouts":[$many]}""")
        assertTrue(tooMany.errors.single().contains("limit"))

        val empty = plan(source = """{"format":"opentraining","contents":{}}""")
        assertTrue(empty.errors.single().contains("Nothing to import"))
    }

    @Test
    fun skipsEnrollmentsForMissingPrograms() {
        val orphan =
            text.replace("\"programId\":\"plan\"", "\"programId\":\"ghost\"")
        val plan = plan(includeResults = true, source = orphan)
        assertTrue(plan.enrollments.isEmpty())
        assertTrue(plan.warnings.any { it.contains("enrollment") })
    }
}
