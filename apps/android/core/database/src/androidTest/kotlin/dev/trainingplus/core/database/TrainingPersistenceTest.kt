package dev.trainingplus.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class TrainingPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "training-${UUID.randomUUID()}.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), JournalDatabase::class.java)

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun additiveMigrationRetainsSettingsAndLibraryAndRequiresOnboarding() {
        helper.createDatabase(name, 4).apply {
            execSQL("INSERT INTO app_settings (id, payload) VALUES (1, '{\"locale\":\"es\"}')")
            execSQL("INSERT INTO library_metadata (id, version) VALUES ('bundled', 1)")
            close()
        }
        helper.runMigrationsAndValidate(name, 5, true, JournalDatabase.MIGRATION_4_5).close()
        val database = JournalDatabase.open(context, name)
        try {
            assertEquals("""{"locale":"es"}""", database.settings().read())
            assertEquals(1, database.library().seedVersion())
            assertNull(database.training().profile())
            assertTrue(database.training().results().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun profileDraftAndCompletedResultsSurviveCloseAndReopen() {
        val database = JournalDatabase.open(context, name)
        try {
            database.training().saveProfile(LocalProfileRow(payload = """{"name":"Local athlete"}"""))
            database.training().saveDraft(LogDraftRow("fran", "draft payload"))
        } finally {
            database.close()
        }
        val reopened = JournalDatabase.open(context, name)
        try {
            assertEquals("""{"name":"Local athlete"}""", reopened.training().profile())
            assertEquals("draft payload", reopened.training().drafts().single().payload)
            reopened.training().complete(TrainingResultRow("result", 123L, "frozen result"), "fran")
            assertTrue(reopened.training().drafts().isEmpty())
        } finally {
            reopened.close()
        }
        val final = JournalDatabase.open(context, name)
        try {
            assertEquals("frozen result", final.training().results().single().payload)
            final.training().saveDraft(LogDraftRow("fran", "second attempt"))
            var failed = false
            try {
                final.training().complete(TrainingResultRow("result", 124L, "duplicate"), "fran")
            } catch (expected: android.database.sqlite.SQLiteConstraintException) {
                failed = true
            }
            assertTrue(failed)
            assertEquals("second attempt", final.training().drafts().single().payload)
            assertEquals("frozen result", final.training().results().single().payload)
            final.training().deleteResult("result")
            assertTrue(final.training().results().isEmpty())
        } finally {
            final.close()
        }
    }
}
