package dev.trainingplus.core.database

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class TrainingPersistenceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "training-${UUID.randomUUID()}.db"

    @After
    fun cleanUp() {
        context.deleteDatabase(name)
    }

    @Test
    fun profileDraftAndCompletedResultsSurviveCloseAndReopen() {
        val database = JournalDatabase.open(context, name)
        try {
            database.training().saveProfile(LocalProfileRow(payload = """{"name":"Local athlete"}"""))
            database.training().saveDraft(LogDraftRow("draft-workout", "draft payload"))
        } finally {
            database.close()
        }
        val reopened = JournalDatabase.open(context, name)
        try {
            assertEquals("""{"name":"Local athlete"}""", reopened.training().profile())
            assertEquals("draft payload", reopened.training().drafts().single().payload)
            reopened.training().complete(TrainingResultRow("result", 123L, "frozen result"), "draft-workout")
            assertTrue(reopened.training().drafts().isEmpty())
        } finally {
            reopened.close()
        }
        val final = JournalDatabase.open(context, name)
        try {
            assertEquals("frozen result", final.training().results().single().payload)
            final.training().saveDraft(LogDraftRow("draft-workout", "second attempt"))
            var failed = false
            try {
                final.training().complete(TrainingResultRow("result", 124L, "duplicate"), "draft-workout")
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
