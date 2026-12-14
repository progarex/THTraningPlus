package dev.trainingplus.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.domain.ExchangeException
import dev.trainingplus.core.domain.ExchangeJson
import dev.trainingplus.core.domain.ExchangeText
import dev.trainingplus.core.domain.ImportPlan
import dev.trainingplus.core.domain.ImportPlanner
import dev.trainingplus.core.domain.encode
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentAdjustment
import dev.trainingplus.core.model.EnrollmentAdjustmentType
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.ProgramTarget
import dev.trainingplus.core.model.ProgramTargetMetric
import dev.trainingplus.core.model.SessionCompletionStatus
import dev.trainingplus.core.model.TrainingResult
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ExchangeRoundTripTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val names = mutableListOf<String>()
    private val opened = mutableListOf<JournalDatabase>()

    @After
    fun cleanUp() {
        opened.forEach { it.close() }
        names.forEach { context.deleteDatabase(it) }
    }

    private fun database(): JournalDatabase {
        val name = "exchange-${UUID.randomUUID()}.db"
        names += name
        return JournalDatabase.open(context, name).also { db ->
            opened += db
            db.library().insertMovements(
                listOf(
                    LibraryMovementRow(
                        "air_squat",
                        """{"key":"air_squat","nameEn":"Air squat","nameEs":"Sentadilla","measure":"REPS","category":"GYMNASTICS"}""",
                    ),
                ),
            )
            db.library().markImported(LibraryMetadataRow("bundled", 1))
        }
    }

    private val seedText =
        """
        {"workouts":[{"id":"w1","name":"Squats","type":"FOR_TIME","movements":[{"movement":"air_squat","reps":50}]}],
         "programs":[{"id":"plan","name":"Plan","discipline":"HYBRID","level":"INTERMEDIATE","weeks":2,"sessionsPerWeek":1,
           "sessions":[{"week":1,"index":1,"workoutId":"w1","title":"Day 1"},{"week":2,"index":1,"workoutId":null,"notes":"Rest"}]}],
         "enrollments":[{"id":"e1","programId":"plan","startDate":"2025-01-06","status":"ACTIVE","isPrimary":true}],
         "profile":{"name":"Ana","bodyweightKg":61.5},
         "settings":{"locale":"es","palette":"ocean"}}
        """.trimIndent()

    private fun importText(
        db: JournalDatabase,
        text: String,
        includeResults: Boolean = true,
    ) {
        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(text),
                ExchangeStore.existing(db),
                ExchangeStore.converter(db),
                includeResults = includeResults,
            )
        assertTrue(plan.errors.toString(), plan.canImport)
        ExchangeStore.apply(db, plan)
    }

    private fun backupJson(db: JournalDatabase): String =
        ExchangeJson.encodeToString(
            dev.trainingplus.core.domain.ExchangeContents.serializer(),
            ExchangeStore.backup(db),
        )

    private fun journalCounts(db: JournalDatabase) =
        listOf(
            db.tracking().customWorkouts().size,
            db.readPrograms().size,
            db.training().results().size,
            db.programs().enrollments().size,
            db.programs().completions().size,
            if (db.training().profile() == null) 0 else 1,
            if (db.settings().read() == null) 0 else 1,
        )

    @Test
    fun fullBackupRestoresIdenticallyOnAFreshDevice() {
        val source = database()
        importText(source, seedText)
        val workout = LibraryJson.decodeFromString<LibraryWorkout>(source.tracking().customWorkouts().single().payload)
        val profile = LibraryJson.decodeFromString<LocalProfile>(requireNotNull(source.training().profile()))
        val result =
            TrainingResult(
                id = "r1",
                workout = workout,
                profile = profile,
                blocks = listOf(BlockResult(PerformedScore.Time(345), Division.RX)),
                date = "2025-01-06",
                savedAt = 1_736_150_400_000,
                rpe = 7,
                notes = "Felt good, \"unbroken\"",
                performedDurationSec = 345,
            )
        source.training().insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))
        val originalProgram = source.readPrograms().single()
        val structured =
            originalProgram.copy(
                scheduleMode = ProgramScheduleMode.FLEXIBLE_WEEK,
                targets = listOf(ProgramTarget(ProgramTargetMetric.SESSIONS, 1.0)),
                sessions =
                    originalProgram.sessions.map {
                        if (it.week == 1) {
                            it.copy(targets = listOf(ProgramTarget(ProgramTargetMetric.DURATION_SEC, 600.0)))
                        } else {
                            it
                        }
                    },
            )
        source.writeProgram(structured)
        val session = structured.sessions.first { it.week == 1 }
        source.programs().upsertEnrollment(
            source.programs().enrollments().single().toModel().copy(
                scheduleShiftDays = 1,
                adjustments =
                    listOf(
                        EnrollmentAdjustment(
                            id = "move-first",
                            type = EnrollmentAdjustmentType.RESCHEDULE,
                            createdAt = 1,
                            programSessionId = session.id,
                            scheduledDate = "2025-01-08",
                        ),
                    ),
            ).toRow(),
        )
        source.programs().upsertCompletion(
            dev.trainingplus.core.model.SessionCompletion(
                "c1",
                "e1",
                session.id,
                "r1",
                result.savedAt,
                status = SessionCompletionStatus.MODIFIED,
                performedWorkoutId = workout.id,
            ).toRow(),
        )
        val before = backupJson(source)
        val file = ExchangeStore.envelope(ExchangeStore.backup(source), "test").encode()

        val target = database()
        importText(target, file)

        assertEquals(before, backupJson(target))
        assertEquals(journalCounts(source), journalCounts(target))
        assertEquals("r1", target.programs().completions().single().resultId)
        assertEquals(ProgramScheduleMode.FLEXIBLE_WEEK, target.readPrograms().single().scheduleMode)
        assertEquals("move-first", target.programs().enrollments().single().toModel().adjustments.single().id)
        assertEquals(SessionCompletionStatus.MODIFIED, target.programs().completions().single().toModel().status)
    }

    @Test
    fun userMovementsTravelInBackupsAndStayAfterUndo() {
        val sandbag =
            CatalogMovement("user-sandbag-clean", "Sandbag clean", "Sandbag clean", Measure.REPS, "STRONGMAN")
        val unused = CatalogMovement("user-yoke-walk", "Yoke walk", "Yoke walk", Measure.DISTANCE, "STRONGMAN")
        val source = database()
        source.library().insertMovements(
            listOf(sandbag, unused).map { LibraryMovementRow(it.key, LibraryJson.encodeToString(it)) },
        )
        importText(
            source,
            """{"workouts":[{"id":"w2","name":"Sandbags","type":"FOR_TIME",""" +
                """"movements":[{"movement":"user-sandbag-clean","reps":20},{"movement":"air_squat","reps":30}]}]}""",
        )
        val workout = LibraryJson.decodeFromString<LibraryWorkout>(source.tracking().customWorkouts().single().payload)
        assertEquals("user-sandbag-clean", workout.blocks.single().items.first().movement)
        val result =
            TrainingResult(
                "journal-2025-01-06",
                workout.copy(tags = listOf("quick-journal")),
                LocalProfile("Ana"),
                listOf(BlockResult(PerformedScore.Time(400), Division.RX)),
                "2025-01-06",
                1L,
            )
        source.training().insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))
        val backup = ExchangeStore.backup(source)
        assertEquals(listOf(sandbag, unused), backup.movements)
        val file = ExchangeStore.envelope(backup, "test").encode()
        assertEquals(5, ExchangeText.parse(file).schemaVersion)

        val target = database()
        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(file),
                ExchangeStore.existing(target),
                ExchangeStore.converter(target),
                includeResults = true,
            )
        assertTrue(plan.errors.toString(), plan.canImport)
        assertEquals(listOf(sandbag, unused), plan.movements)
        val imported = ExchangeStore.apply(target, plan)
        val restored = LibraryJson.decodeFromString<LibraryWorkout>(target.tracking().customWorkouts().single().payload)
        assertEquals(workout.blocks, restored.blocks)
        assertEquals(result, LibraryJson.decodeFromString<TrainingResult>(target.training().results().single().payload))
        assertEquals(backupJson(source), backupJson(target))

        assertTrue(ExchangeStore.undo(target, imported.batchId))
        assertTrue(target.training().results().isEmpty())
        assertEquals(
            "Undo keeps imported movements",
            setOf(sandbag.key, unused.key),
            ExchangeStore.userMovements(target).map { it.key }.toSet(),
        )
    }

    @Test
    fun resultsAreOnlyRestoredWhenRequested() {
        val source = database()
        importText(source, seedText)
        val workout = LibraryJson.decodeFromString<LibraryWorkout>(source.tracking().customWorkouts().single().payload)
        val profile = LibraryJson.decodeFromString<LocalProfile>(requireNotNull(source.training().profile()))
        val result = TrainingResult("r1", workout, profile, listOf(BlockResult(PerformedScore.Time(300), Division.RX)), "2025-01-06", 1L)
        source.training().insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))

        val target = database()
        importText(target, ExchangeStore.envelope(ExchangeStore.backup(source), "test").encode(), includeResults = false)
        assertTrue(target.training().results().isEmpty())
        assertEquals(1, target.readPrograms().size)
    }

    @Test
    fun invalidFilesNeverWriteToTheJournal() {
        val db = database()
        val empty = journalCounts(db)

        assertThrows(ExchangeException::class.java) { ExchangeText.parse("{ this is not json") }
        assertThrows(ExchangeException::class.java) { ExchangeText.parse("""{"format":"opentraining","schemaVersion":99,"contents":{}}""") }

        val dangling =
            """{"programs":[{"id":"p","name":"Broken","weeks":1,"sessionsPerWeek":1,""" +
                """"sessions":[{"week":1,"index":1,"workoutId":"missing"}]}]}"""
        val plan = ImportPlanner.plan(ExchangeText.parse(dangling), ExchangeStore.existing(db), ExchangeStore.converter(db))
        assertFalse(plan.canImport)
        assertThrows(IllegalArgumentException::class.java) { ExchangeStore.apply(db, plan) }
        assertEquals(empty, journalCounts(db))

        val badSettings =
            ImportPlanner.plan(
                ExchangeText.parse(seedText),
                ExchangeStore.existing(db),
                ExchangeStore.converter(db),
                includeResults = true,
            )
        assertTrue(badSettings.canImport && badSettings.settings != null)
        assertThrows(IllegalStateException::class.java) {
            ExchangeStore.apply(db, badSettings, validateSettings = { error("Unreadable settings") })
        }
        assertEquals("A failed import must not leave partial data", empty, journalCounts(db))
        assertNull(db.programs().latestBatch())
    }

    @Test
    fun unsafeProgramReplacementCannotInvalidateFollowedProgress() {
        val db = database()
        importText(db, seedText)
        val program = db.readPrograms().single()
        val enrollment = db.programs().enrollments().single().toModel()
        val session = program.sessions.first { !it.rest }
        db.programs().upsertEnrollment(
            enrollment.copy(
                adjustments =
                    listOf(
                        EnrollmentAdjustment(
                            id = "reschedule",
                            type = EnrollmentAdjustmentType.RESCHEDULE,
                            createdAt = 1,
                            programSessionId = session.id,
                            scheduledDate = "2025-01-08",
                        ),
                    ),
            ).toRow(),
        )
        db.programs().upsertCompletion(
            dev.trainingplus.core.model.SessionCompletion(
                "completion",
                enrollment.id,
                session.id,
                completedAt = 2,
            ).toRow(),
        )
        val replacement = program.copy(sessions = program.sessions.filterNot { it.id == session.id })

        assertThrows(IllegalArgumentException::class.java) {
            ExchangeStore.apply(db, ImportPlan(replacedPrograms = listOf(replacement)))
        }
        assertEquals(listOf(session.id), db.readPrograms().single().sessions.map { it.id }.filter { it == session.id })
        assertEquals("completion", db.programs().completions().single().id)
        assertNull(db.programs().latestBatch())
    }

    @Test
    fun undoCannotDeleteProgressCreatedAfterAnImport() {
        val db = database()
        val plan =
            ImportPlanner.plan(
                ExchangeText.parse(seedText),
                ExchangeStore.existing(db),
                ExchangeStore.converter(db),
                includeResults = true,
            )
        assertTrue(plan.errors.toString(), plan.canImport)
        val imported = ExchangeStore.apply(db, plan)
        val program = db.readPrograms().single()
        db.programs().upsertEnrollment(
            Enrollment(
                id = "late-enrollment",
                programId = program.id,
                startDate = "2025-02-03",
                status = EnrollmentStatus.ACTIVE,
                isPrimary = false,
            ).toRow(),
        )

        assertFalse(ExchangeStore.undo(db, imported.batchId))
        assertEquals(setOf("e1", "late-enrollment"), db.programs().enrollments().map { it.id }.toSet())
        assertEquals(program.id, db.readPrograms().single().id)
    }

    @Test
    fun agentProposalsOnlyReachTheInbox() {
        val db = database()
        val facade = AgentFacade(db, clock = { 42L })
        val program =
            """
            Here you go:
            ```json
            {"workouts":[{"id":"w9","name":"AI squats","type":"AMRAP","durationSec":600,"movements":[{"movement":"air_squat","reps":20}]}],
             "programs":[{"id":"ai-plan","name":"AI plan","weeks":1,"sessionsPerWeek":1,"sessions":[{"week":1,"index":1,"workoutId":"w9"}]}],
             "results":[], "settings":{"locale":"en"}}
            ```
            """.trimIndent()

        val id = facade.propose(AgentFacade.ProposalKind.PROGRAM, program, "test-agent")

        val stored = requireNotNull(db.programs().proposal(id))
        assertEquals("AI plan", stored.title)
        assertEquals("PROGRAM", stored.kind)
        assertEquals(42L, stored.createdAt)
        val envelope = ExchangeText.parse(stored.payload)
        assertEquals(false, envelope.metadata?.reviewed)
        assertEquals("ai:test-agent", envelope.metadata?.source)
        assertNull("Settings are dropped from proposals", envelope.contents.settings)
        assertTrue("Nothing reaches the journal before the user confirms", db.readPrograms().isEmpty())
        assertTrue(db.tracking().customWorkouts().isEmpty())
        assertEquals(1, db.programs().inboxCount())

        assertThrows(ExchangeException::class.java) { facade.propose(AgentFacade.ProposalKind.WORKOUT, program, "x") }
        assertThrows(ExchangeException::class.java) {
            facade.propose(
                AgentFacade.ProposalKind.PROGRAM,
                """{"programs":[{"id":"p","name":"Broken","weeks":1,"sessionsPerWeek":1,""" +
                    """"sessions":[{"week":1,"index":1,"workoutId":"nope"}]}]}""",
                "x",
            )
        }
        assertEquals(1, db.programs().inboxCount())
    }

    @Test
    fun agentQueriesReadTheJournal() {
        val db = database()
        val facade = AgentFacade(db)
        assertNull(facade.getTodaysWorkout())
        val today = LocalDate.of(2025, 1, 6)
        importText(db, seedText.replace("2025-01-06", today.toString()))

        assertEquals(listOf("Squats"), facade.searchLibrary("squat").map { it.name })
        assertTrue(facade.searchLibrary("zzz-not-there").isEmpty())

        val programs = facade.listPrograms()
        assertEquals(1, programs.size)
        assertEquals("ACTIVE", programs.single().status)
        assertEquals(1, facade.listPrograms(EnrollmentStatus.ACTIVE).size)
        assertTrue(facade.listPrograms(EnrollmentStatus.PAUSED).isEmpty())

        val todays = requireNotNull(facade.getTodaysWorkout(today))
        assertEquals("Plan", todays.programName)
        assertEquals(1, todays.week)
        assertEquals("Squats", todays.workout?.name)
    }
}
