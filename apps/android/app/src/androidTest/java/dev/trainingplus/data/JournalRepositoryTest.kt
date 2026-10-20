package dev.trainingplus.data

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.domain.Journal
import dev.trainingplus.domain.copy
import dev.trainingplus.domain.rows
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class JournalRepositoryTest {
    private lateinit var context: Context
    private lateinit var repository: JournalRepository

    @Before
    fun resetJournal() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        repository = JournalRepository.getInstance(context)
        runBlocking {
            repository.initialize()
            repository.importBackup(Journal.initialData())
        }
    }

    @After
    fun restoreJournal() {
        if (::repository.isInitialized) runBlocking {
            repository.importBackup(Journal.initialData())
        }
    }

    @Test
    fun offlineInitializationCreatesPrivateDurableSchemaTwoJournal() = runBlocking {
        repository.initialize()

        val state = repository.state.value
        assertFalse(state.loading)
        assertFalse(state.recovery)
        assertNull(state.error)
        assertNotNull(state.data)
        assertEquals(2L, data().getLong("schemaVersion"))
        assertEquals(canonical(Journal.initialData()), canonical(durableData()))
        assertTrue(context.getDatabasePath("journal.db").isFile)
        assertTrue(context.getDatabasePath("journal.db").canonicalPath.startsWith(context.dataDir.canonicalPath))
    }

    @Test
    fun dismissingOpenFailureKeepsRetryAvailableUntilInitializationSucceeds() = runBlocking {
        var unavailable = true
        val failingContext = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this

            override fun openOrCreateDatabase(
                name: String,
                mode: Int,
                factory: SQLiteDatabase.CursorFactory?,
                errorHandler: DatabaseErrorHandler?,
            ): SQLiteDatabase {
                if (unavailable) throw SQLiteException("Storage unavailable for regression")
                return super.openOrCreateDatabase(name, mode, factory, errorHandler)
            }
        }
        val isolated = JournalRepository::class.java.getDeclaredConstructor(Context::class.java).run {
            isAccessible = true
            newInstance(failingContext)
        }
        isolated.initialize()
        val failure = isolated.state.value.error
        assertNotNull(failure)
        assertFalse(isolated.state.value.loading)

        isolated.clearError()

        assertEquals(failure, isolated.state.value.error)
        assertFalse(isolated.state.value.loading)
        assertNull(isolated.state.value.data)

        unavailable = false
        isolated.initialize()
        assertNotNull(isolated.state.value.data)
        assertNull(isolated.state.value.error)
        assertFalse(isolated.state.value.loading)
    }

    @Test
    fun duplicateDraftSaveAndStartCommitBeforeReturning() = runBlocking {
        val id = repository.duplicateWorkout(Journal.SAMPLE_WORKOUT_ID)
        val workout = workout(id).put("name", "Offline practice")
        repository.saveDraft(workout)
        assertEquals(id, data().rows("drafts").single().getString("id"))

        repository.saveWorkout(workout)
        assertTrue(data().rows("drafts").isEmpty())
        assertEquals("Offline practice", workout(id).getString("name"))
        assertEquals(2L, workout(id).getLong("version"))

        val sessionId = repository.start(id)
        val session = session(sessionId)
        assertEquals("running", session.getString("status"))
        assertEquals("Offline practice", session.getJSONObject("snapshot").getString("name"))
        assertEquals(sessionId, repository.state.value.active?.getString("id"))
        assertEquals(canonical(data()), canonical(durableData()))
    }

    @Test
    fun emittedDocumentsAndHistoricalSnapshotsCannotMutateStoredData() = runBlocking {
        val id = repository.duplicateWorkout(Journal.SAMPLE_WORKOUT_ID)
        val originalName = workout(id).getString("name")
        val sessionId = repository.start(id)

        val emitted = repository.state.value
        emitted.data!!.rows("workouts").first { it.getString("id") == id }.put("name", "External mutation")
        emitted.active!!.getJSONObject("snapshot").put("name", "External session mutation")
        emitted.preferences!!.put("unit", "invalid")
        assertEquals(originalName, workout(id).getString("name"))
        assertEquals(originalName, session(sessionId).getJSONObject("snapshot").getString("name"))
        assertEquals("kg", data().getJSONObject("preferences").getString("unit"))

        repository.saveWorkout(workout(id).put("name", "Later revision"))
        repository.deleteWorkout(id)
        assertEquals(originalName, session(sessionId).getJSONObject("snapshot").getString("name"))
        assertEquals(canonical(data()), canonical(durableData()))
    }

    @Test
    fun completedActualAllowsFinishAndHistoryEditsWithoutInventingResults() = runBlocking {
        val workoutId = repository.duplicateWorkout(Journal.SAMPLE_WORKOUT_ID)
        val sessionId = repository.start(workoutId)
        var rejected = false
        try {
            repository.sessionStatus(sessionId, "finished")
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("Targets alone must not finish a session", rejected)
        assertTrue(session(sessionId).rows("logs").isEmpty())

        val section = session(sessionId).getJSONObject("snapshot").rows("sections").first()
        val exercise = section.rows("exercises").first()
        val log = JSONObject()
            .put("id", UUID.randomUUID().toString())
            .put("sectionId", section.getString("id"))
            .put("exerciseId", exercise.getString("id"))
            .put("reps", 7L)
            .put("loadGrams", 0L)
            .put("completed", true)
        repository.saveLog(sessionId, log)
        repository.sessionStatus(sessionId, "finished")

        assertNull(repository.state.value.active)
        assertEquals("finished", session(sessionId).getString("status"))
        assertFalse(session(sessionId).isNull("endedAt"))
        assertEquals(7L, session(sessionId).rows("logs").single().getLong("reps"))

        repository.saveLog(sessionId, log.copy().put("reps", 8L))
        assertEquals(8L, session(sessionId).rows("logs").single().getLong("reps"))
        assertEquals("finished", session(sessionId).getString("status"))
        assertEquals(canonical(data()), canonical(durableData()))
    }

    @Test
    fun exportedBackupRoundTripPreservesAllCanonicalJournalData() = runBlocking {
        repository.addMovement("Offline custom movement")
        val id = repository.duplicateWorkout(Journal.SAMPLE_WORKOUT_ID)
        repository.saveDraft(workout(id).put("name", "Unsaved draft"))
        repository.preferences(JSONObject().put("unit", "lb").put("locale", "es"))
        val expected = canonical(data())
        val backup = repository.exportBackup()

        repository.importBackup(Journal.initialData())
        repository.importBackup(backup)

        assertEquals(expected, canonical(data()))
        assertEquals(expected, canonical(durableData()))
        assertFalse(repository.state.value.recovery)
    }

    @Test
    fun invalidImportLeavesMemoryAndDurableDocumentUnchanged() = runBlocking {
        repository.addMovement("Keep this movement")
        val before = canonical(data())
        val invalid = data().copy()
        invalid.rows("workouts").first().put("name", "Changed read-only sample")
        var rejected = false

        try {
            repository.importBackup(invalid)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }

        assertTrue(rejected)
        assertNotNull(repository.state.value.error)
        assertEquals(before, canonical(data()))
        assertEquals(before, canonical(durableData()))
    }

    @Test
    fun importedRunningSessionWaitsForPersistedDiscardDecision() = runBlocking {
        val sessionId = repository.start(Journal.SAMPLE_WORKOUT_ID)
        val imported = data()
        imported.rows("sessions").single()
            .put("elapsedMilliseconds", 2_000L)
            .put("anchor", Instant.now().minusSeconds(10).toString())
        repository.importBackup(imported)

        assertTrue(repository.state.value.recovery)
        assertEquals(2_000L, repository.elapsed(session(sessionId)))
        val before = canonical(durableData())
        repository.checkpoint()
        assertEquals(before, canonical(durableData()))
        var rejected = false
        try {
            repository.sessionStatus(sessionId, "running")
        } catch (_: IllegalStateException) {
            rejected = true
        }
        assertTrue("A restored timer cannot auto-resume", rejected)

        repository.recover(includeGap = false)

        assertFalse(repository.state.value.recovery)
        assertEquals("paused", session(sessionId).getString("status"))
        assertEquals(2_000L, session(sessionId).getLong("elapsedMilliseconds"))
        assertTrue(session(sessionId).isNull("anchor"))
        assertEquals(canonical(data()), canonical(durableData()))
    }

    @Test
    fun explicitIncludeGapDecisionPersistsPausedElapsedTime() = runBlocking {
        val sessionId = repository.start(Journal.SAMPLE_WORKOUT_ID)
        val imported = data()
        imported.rows("sessions").single()
            .put("elapsedMilliseconds", 2_000L)
            .put("anchor", Instant.now().minusSeconds(10).toString())
        repository.importBackup(imported)

        repository.recover(includeGap = true)

        assertFalse(repository.state.value.recovery)
        assertEquals("paused", session(sessionId).getString("status"))
        assertTrue(session(sessionId).getLong("elapsedMilliseconds") >= 12_000L)
        assertEquals(canonical(data()), canonical(durableData()))
    }

    @Test
    fun pausedTimeRemainsFixedAcrossCheckpointAndRealTime() = runBlocking {
        val sessionId = repository.start(Journal.SAMPLE_WORKOUT_ID)
        SystemClock.sleep(30L)
        assertTrue(repository.elapsed(session(sessionId)) >= 30L)
        repository.sessionStatus(sessionId, "paused")
        val paused = repository.elapsed(session(sessionId))
        SystemClock.sleep(50L)
        repository.checkpoint()

        assertEquals(paused, repository.elapsed(session(sessionId)))
        assertEquals(paused, session(sessionId).getLong("elapsedMilliseconds"))
        assertEquals(canonical(data()), canonical(durableData()))
    }

    @Test
    fun sectionTimerAcceptsCanonicalDurationWithoutLegacyDuration() = runBlocking {
        val workoutId = repository.duplicateWorkout(Journal.SAMPLE_WORKOUT_ID)
        val workout = workout(workoutId)
        val section = workout.rows("sections").first()
        section.put("durationMs", JSONObject.NULL)
            .put("canonicalTiming", JSONObject().put("timeCapMs", 60_000L))
        repository.saveWorkout(workout)
        val sessionId = repository.start(workoutId)

        repository.startSectionTimer(sessionId, section.getString("id"))

        assertEquals(section.getString("id"), session(sessionId).getString("timerSectionId"))
        assertEquals(60_000L, session(sessionId).getJSONObject("snapshot")
            .rows("sections").first().getJSONObject("canonicalTiming").getLong("timeCapMs"))
        assertEquals(canonical(data()), canonical(durableData()))
    }

    @Test
    fun sectionTimerDoesNotReviveLegacyDurationWhenCanonicalTimingIsUnknown() = runBlocking {
        val workoutId = repository.duplicateWorkout(Journal.SAMPLE_WORKOUT_ID)
        val workout = workout(workoutId)
        val section = workout.rows("sections").first()
        section.put("canonicalTiming", JSONObject())
        repository.saveWorkout(workout)
        val sessionId = repository.start(workoutId)
        var rejected = false

        try {
            repository.startSectionTimer(sessionId, section.getString("id"))
        } catch (_: IllegalArgumentException) {
            rejected = true
        }

        assertTrue(rejected)
        assertTrue(session(sessionId).isNull("timerSectionId"))
        assertEquals(canonical(data()), canonical(durableData()))
    }

    private fun data(): JSONObject = requireNotNull(repository.state.value.data)
    private fun workout(id: String): JSONObject = data().rows("workouts").first { it.getString("id") == id }
    private fun session(id: String): JSONObject = data().rows("sessions").first { it.getString("id") == id }

    private fun durableData(): JSONObject = SQLiteDatabase.openDatabase(
        context.getDatabasePath("journal.db").absolutePath, null, SQLiteDatabase.OPEN_READONLY,
    ).use { db ->
        db.rawQuery("SELECT payload FROM journal_snapshot WHERE id = 1", null).use { cursor ->
            check(cursor.moveToFirst()) { "No durable journal snapshot." }
            JSONObject(cursor.getString(0))
        }
    }

    private fun canonical(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "null"
        is JSONObject -> value.keys().asSequence().toList().sorted().joinToString(",", "{", "}") {
            "${JSONObject.quote(it)}:${canonical(value.get(it))}"
        }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonical(value.get(it)) }
        is String -> JSONObject.quote(value)
        else -> value.toString()
    }
}
