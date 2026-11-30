package dev.trainingplus.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.domain.ExchangeText
import dev.trainingplus.core.domain.ImportPlanner
import dev.trainingplus.core.model.Enrollment
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.SessionCompletionStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProgramPersistenceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "programs-${UUID.randomUUID()}.db"

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, JournalDatabase::class.java)

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun migratingTenToElevenKeepsJournalDataAndAddsProgramTables() {
        helper.createDatabase(name, 10).use { db ->
            db.execSQL("INSERT INTO app_settings VALUES (1, '{\"locale\":\"es\"}')")
            db.execSQL("INSERT INTO custom_workouts VALUES ('custom-1', 'payload')")
            db.execSQL("INSERT INTO log_drafts VALUES ('w', 'draft')")
        }
        helper.runMigrationsAndValidate(name, 11, true, MIGRATION_10_11).use { db ->
            db.query("SELECT payload FROM app_settings").use {
                assertTrue(it.moveToFirst())
                assertEquals("{\"locale\":\"es\"}", it.getString(0))
            }
            db.query("SELECT count(*) FROM custom_workouts").use {
                assertTrue(it.moveToFirst())
                assertEquals(1, it.getInt(0))
            }
            db.execSQL("INSERT INTO programs VALUES ('p','P','','RUNNING','BEGINNER',1,1,'USER',1,0,0,0)")
            db.execSQL("INSERT INTO session_completions VALUES ('c','e','s',NULL,0,0)")
        }
    }

    @Test
    fun migratingThirteenToFourteenPreservesProgressAndDefaultsScheduleData() {
        helper.createDatabase(name, 13).use { db ->
            db.execSQL(
                "INSERT INTO programs VALUES ('p','P','','RUNNING','BEGINNER',1,1,'USER',1,0,0,0)",
            )
            db.execSQL(
                "INSERT INTO program_sessions VALUES " +
                    "('s','p',1,1,'custom-w1','Session',NULL,1)",
            )
            db.execSQL(
                "INSERT INTO enrollments VALUES ('e','p','2025-01-06','PAUSED',1,1)",
            )
            db.execSQL(
                "INSERT INTO session_completions VALUES ('c','e','s',NULL,1,1)",
            )
        }
        helper.runMigrationsAndValidate(name, 14, true, MIGRATION_13_14).use { db ->
            db.query("SELECT scheduleMode, restDaysBetweenSessions, targetsJson FROM programs").use {
                assertTrue(it.moveToFirst())
                assertEquals("CALENDAR", it.getString(0))
                assertEquals(0, it.getInt(1))
                assertEquals("[]", it.getString(2))
            }
            db.query("SELECT status FROM session_completions").use {
                assertTrue(it.moveToFirst())
                assertEquals("SKIPPED", it.getString(0))
            }
        }
        val db = JournalDatabase.open(context, name)
        try {
            val program = db.readPrograms().single()
            assertEquals(ProgramScheduleMode.CALENDAR, program.scheduleMode)
            assertTrue(program.sessions.single().targets.isEmpty())
            assertTrue(db.programs().enrollments().single().toModel().adjustments.isEmpty())
            assertEquals(
                SessionCompletionStatus.SKIPPED,
                db.programs().completions().single().toModel().status,
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun importApplyAndUndoRoundTrip() {
        val db = JournalDatabase.open(context, name)
        try {
            db.library().insertMovements(
                listOf(
                    LibraryMovementRow(
                        "air_squat",
                        """{"key":"air_squat","nameEn":"Air squat","nameEs":"Sentadilla","measure":"REPS","category":"GYMNASTICS"}""",
                    ),
                ),
            )
            db.library().markImported(LibraryMetadataRow("bundled", 1))
            val text =
                """
                {"workouts":[{"id":"w1","name":"Squats","type":"FOR_TIME","movements":[{"movement":"air_squat","reps":50}]}],
                 "programs":[{"id":"plan","name":"Plan","weeks":1,"sessionsPerWeek":1,"sessions":[{"week":1,"index":1,"workoutId":"w1"}]}],
                 "enrollments":[{"id":"e1","programId":"plan","startDate":"2025-01-06","status":"ACTIVE","isPrimary":true}]}
                """.trimIndent()
            val plan =
                ImportPlanner.plan(
                    ExchangeText.parse(text),
                    ExchangeStore.existing(db),
                    ExchangeStore.converter(db),
                    includeResults = true,
                )
            assertTrue(plan.errors.toString(), plan.canImport)
            val summary = ExchangeStore.apply(db, plan)
            val workout = LibraryJson.decodeFromString<LibraryWorkout>(db.tracking().customWorkout("custom-w1")!!.payload)
            assertEquals("Squats", workout.name)
            val program = db.readPrograms().single()
            assertEquals("custom-w1", program.sessions.single().workoutId)
            assertEquals(
                Enrollment("e1", "plan", "2025-01-06", EnrollmentStatus.ACTIVE, true),
                db.programs().enrollments().single().toModel(),
            )

            val again =
                ImportPlanner.plan(
                    ExchangeText.parse(text),
                    ExchangeStore.existing(db),
                    ExchangeStore.converter(db),
                    includeResults = true,
                )
            assertFalse("Re-importing identical data must not duplicate it", again.canImport)

            assertTrue(ExchangeStore.undo(db, summary.batchId))
            assertEquals(null, db.tracking().customWorkout("custom-w1"))
            assertTrue(db.readPrograms().isEmpty())
            assertTrue(db.programs().enrollments().isEmpty())
            assertFalse(ExchangeStore.undo(db, summary.batchId))
        } finally {
            db.close()
        }
    }
}
