package dev.trainingplus.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class TrackingPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "tracking-${UUID.randomUUID()}.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), JournalDatabase::class.java)

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun migrationPreservesProfilePreferencesLibraryDraftAndResults() {
        helper.createDatabase(name, 5).apply {
            execSQL("INSERT INTO app_settings VALUES (1, '{\"locale\":\"es\"}')")
            execSQL("INSERT INTO local_profile VALUES (1, '{\"name\":\"Athlete\"}')")
            execSQL("INSERT INTO library_metadata VALUES ('bundled', 1)")
            execSQL("INSERT INTO log_drafts VALUES ('fran', 'draft')")
            execSQL("INSERT INTO training_results VALUES ('result', 1, 'result')")
            close()
        }
        helper.runMigrationsAndValidate(name, 6, true, JournalDatabase.MIGRATION_5_6).close()
        val db = JournalDatabase.open(context, name)
        try {
            assertEquals("""{"locale":"es"}""", db.settings().read())
            assertEquals("""{"name":"Athlete"}""", db.training().profile())
            assertEquals(1, db.library().seedVersion())
            assertEquals("draft", db.training().drafts().single().payload)
            assertEquals("result", db.training().results().single().payload)
            assertNull(db.tracking().active())
        } finally {
            db.close()
        }
    }

    @Test
    fun customRoutesPersistAndDuplicateResultLinkRollsBackAtomically() {
        val db = JournalDatabase.open(context, name)
        try {
            db.tracking().insertWorkout(CustomWorkoutRow("custom-test", "custom"))
            db.tracking().write(LiveTrackRow("track", "workout", 1, 5000, 10.0, "FINISHED"))
            db.tracking().insertPoint(TrackPointRow("track", 0, 1.0, 2.0, 5f, 100))
            db.training().saveDraft(LogDraftRow("custom-test", "draft"))
            db.runInTransaction {
                db.training().complete(TrainingResultRow("one", 1, "result"), "custom-test")
                check(db.tracking().linkResult("track", "one") == 1)
            }
            db.training().saveDraft(LogDraftRow("custom-test", "keep draft"))
            assertThrows(IllegalStateException::class.java) {
                db.runInTransaction {
                    db.training().complete(TrainingResultRow("two", 2, "duplicate"), "custom-test")
                    check(db.tracking().linkResult("track", "two") == 1)
                }
            }
            assertEquals(1, db.training().results().size)
            assertEquals("keep draft", db.training().drafts().single().payload)
        } finally {
            db.close()
        }
        val reopened = JournalDatabase.open(context, name)
        try {
            assertEquals("custom", reopened.tracking().customWorkouts().single().payload)
            assertEquals("one", reopened.tracking().track("track")?.resultId)
            assertEquals(1, reopened.tracking().pointCount("track"))
        } finally {
            reopened.close()
        }
    }
}
