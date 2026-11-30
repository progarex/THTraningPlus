package dev.trainingplus.core.domain

import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramSession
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

    @Test
    fun remapsEnrollmentAdjustmentsAndCompletionsWhenAProgramIsCopied() {
        val libraryId = library.workouts.first().id
        val source =
            """
            {"programs":[{"id":"plan","name":"Plan","weeks":1,"sessionsPerWeek":1,
              "sessions":[{"id":"a","week":1,"index":1,"workoutId":"$libraryId"}]}],
             "enrollments":[{"id":"e1","programId":"plan","startDate":"2025-01-06","status":"ACTIVE","isPrimary":true,
               "adjustments":[{"id":"move","type":"RESCHEDULE","createdAt":1,"programSessionId":"a",
                 "scheduledDate":"2025-01-08"}]}],
             "sessionCompletions":[{"id":"c1","enrollmentId":"e1","programSessionId":"a","completedAt":1}]}
            """.trimIndent()
        val existingProgram =
            Program(
                id = "plan",
                name = "Different",
                discipline = ProgramDiscipline.RUNNING,
                level = ProgramLevel.BEGINNER,
                weeks = 1,
                sessionsPerWeek = 1,
                source = ProgramSource.USER,
                sessions = listOf(ProgramSession("old-a", 1, 1, libraryId)),
            )
        val existing =
            ExistingData(
                workouts = library.workouts.associateBy { it.id },
                programs = mapOf(existingProgram.id to existingProgram),
                sessionOwners = mapOf("old-a" to "plan"),
            )

        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(source),
                existing,
                converter,
                mapOf("program:plan" to ConflictChoice.COPY),
                includeResults = true,
                now = 5,
                newId = ids,
            )

        assertTrue(plan.canImport, plan.errors.toString())
        val copied = plan.newPrograms.single()
        val copiedSessionId = copied.sessions.single().id
        assertEquals(copied.id, plan.enrollments.single().programId)
        assertEquals(copiedSessionId, plan.enrollments.single().adjustments.single().programSessionId)
        assertEquals(copiedSessionId, plan.completions.single().programSessionId)
    }

    @Test
    fun rejectsCompletionsForAnExistingEnrollmentWhenTheImportedProgramWasRemappedElsewhere() {
        val workoutId = library.workouts.first().id
        val source =
            """
            {"programs":[{"id":"plan","name":"Imported plan","weeks":1,"sessionsPerWeek":1,
              "sessions":[{"id":"a","week":1,"index":1,"workoutId":"$workoutId"}]}],
             "enrollments":[{"id":"e1","programId":"plan","startDate":"2025-01-06","status":"ACTIVE","isPrimary":true}],
             "sessionCompletions":[{"id":"c1","enrollmentId":"e1","programSessionId":"a","completedAt":1}]}
            """.trimIndent()
        val other =
            Program(
                id = "other",
                name = "Other plan",
                discipline = ProgramDiscipline.STRENGTH,
                level = ProgramLevel.BEGINNER,
                weeks = 1,
                sessionsPerWeek = 1,
                source = ProgramSource.USER,
                sessions = listOf(ProgramSession("other-session", 1, 1, workoutId)),
            )
        val existingEnrollment =
            Enrollment(
                "e1",
                other.id,
                "2025-01-06",
                EnrollmentStatus.ACTIVE,
                isPrimary = true,
            )
        val existing =
            ExistingData(
                workouts = library.workouts.associateBy { it.id },
                programs = mapOf(other.id to other),
                sessionOwners = mapOf("other-session" to other.id),
                enrollmentIds = setOf(existingEnrollment.id),
                enrollments = mapOf(existingEnrollment.id to existingEnrollment),
            )

        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(source),
                existing,
                converter,
                includeResults = true,
                now = 5,
                newId = ids,
            )

        assertTrue(plan.canImport, plan.errors.toString())
        assertEquals("plan", plan.newPrograms.single().id)
        assertTrue(plan.enrollments.isEmpty())
        assertTrue(plan.completions.isEmpty())
        assertTrue(plan.warnings.any { it.contains("completion") })
    }

    @Test
    fun rejectsASecondCompletionIdForAnExistingEnrollmentSessionPair() {
        val workoutId = library.workouts.first().id
        val program =
            Program(
                id = "existing",
                name = "Existing plan",
                discipline = ProgramDiscipline.STRENGTH,
                level = ProgramLevel.BEGINNER,
                weeks = 1,
                sessionsPerWeek = 1,
                source = ProgramSource.USER,
                sessions = listOf(ProgramSession("s1", 1, 1, workoutId)),
            )
        val enrollment =
            Enrollment(
                "e1",
                program.id,
                "2025-01-06",
                EnrollmentStatus.ACTIVE,
                isPrimary = true,
            )
        val existing =
            ExistingData(
                workouts = library.workouts.associateBy { it.id },
                programs = mapOf(program.id to program),
                sessionOwners = mapOf("s1" to program.id),
                enrollmentIds = setOf(enrollment.id),
                enrollments = mapOf(enrollment.id to enrollment),
                completionIds = setOf("old-completion"),
                completionKeys = setOf(enrollment.id to "s1"),
            )
        val source =
            """
            {"format":"opentraining","schemaVersion":3,"contents":{
              "sessionCompletions":[{"id":"new-completion","enrollmentId":"e1",
                "programSessionId":"s1","completedAt":2}]}}
            """.trimIndent()

        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(source),
                existing,
                converter,
                includeResults = true,
                now = 5,
                newId = ids,
            )

        assertTrue(plan.completions.isEmpty())
        assertTrue(plan.warnings.any { it.contains("completion") })
    }

    @Test
    fun replacementCannotRemoveSessionsUsedByExistingProgramProgress() {
        val workoutId = library.workouts.first().id
        val existingProgram =
            Program(
                id = "plan",
                name = "Old plan",
                discipline = ProgramDiscipline.STRENGTH,
                level = ProgramLevel.BEGINNER,
                weeks = 1,
                sessionsPerWeek = 1,
                source = ProgramSource.USER,
                sessions = listOf(ProgramSession("old-session", 1, 1, workoutId)),
            )
        val enrollment =
            Enrollment(
                "e1",
                existingProgram.id,
                "2025-01-06",
                EnrollmentStatus.ACTIVE,
                isPrimary = true,
            )
        val existing =
            ExistingData(
                workouts = library.workouts.associateBy { it.id },
                programs = mapOf(existingProgram.id to existingProgram),
                sessionOwners = mapOf("old-session" to existingProgram.id),
                enrollmentIds = setOf(enrollment.id),
                enrollments = mapOf(enrollment.id to enrollment),
                completionIds = setOf("old-completion"),
                completionKeys = setOf(enrollment.id to "old-session"),
            )
        val source =
            """
            {"programs":[{"id":"plan","name":"Replacement plan","weeks":1,"sessionsPerWeek":1,
              "sessions":[{"id":"new-session","week":1,"index":1,"workoutId":"$workoutId"}]}]}
            """.trimIndent()

        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(source),
                existing,
                converter,
                mapOf("program:plan" to ConflictChoice.REPLACE),
                now = 5,
                newId = ids,
            )

        assertTrue(plan.replacedPrograms.isEmpty())
        assertFalse(plan.conflicts.single().replaceAllowed)
    }

    @Test
    fun reservesSessionIdsAcrossEveryProgramInTheSameImport() {
        val workoutId = library.workouts.first().id
        val source =
            """
            {"programs":[
              {"id":"p1","name":"One","weeks":1,"sessionsPerWeek":1,
                "sessions":[{"id":"shared","week":1,"index":1,"workoutId":"$workoutId"}]},
              {"id":"p2","name":"Two","weeks":1,"sessionsPerWeek":1,
                "sessions":[{"id":"shared","week":1,"index":1,"workoutId":"$workoutId"}]}
            ]}
            """.trimIndent()

        val plan = plan(source = source)
        assertTrue(plan.canImport, plan.errors.toString())
        assertEquals(listOf("shared", "p2-w1-s1"), plan.newPrograms.map { it.sessions.single().id })
    }

    @Test
    fun remapsPerformedWorkoutWhenAWorkoutConflictIsCopied() {
        val source =
            """
            {"workouts":[{"id":"w1","name":"Copied squats","type":"FOR_TIME",
              "movements":[{"movement":"air_squat","reps":10}]}],
             "programs":[{"id":"plan","name":"Plan","weeks":1,"sessionsPerWeek":1,
              "sessions":[{"id":"a","week":1,"index":1,"workoutId":"w1"}]}],
             "enrollments":[{"id":"e1","programId":"plan","startDate":"2025-01-06",
              "status":"ACTIVE","isPrimary":true}],
             "sessionCompletions":[{"id":"c1","enrollmentId":"e1","programSessionId":"a",
              "performedWorkoutId":"w1","completedAt":1}]}
            """.trimIndent()
        val duplicate =
            plan(source = source).newWorkouts.single().copy(
                description = "Existing description",
            )
        val existing =
            ExistingData(
                workouts = library.workouts.associateBy { it.id } + (duplicate.id to duplicate),
                customWorkoutIds = setOf(duplicate.id),
            )

        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(source),
                existing,
                converter,
                mapOf("workout:w1" to ConflictChoice.COPY),
                includeResults = true,
                now = 5,
                newId = ids,
            )

        val copiedWorkoutId = plan.newWorkouts.single().id
        assertEquals(copiedWorkoutId, plan.newPrograms.single().sessions.single().workoutId)
        assertEquals(copiedWorkoutId, plan.completions.single().performedWorkoutId)
    }
}
