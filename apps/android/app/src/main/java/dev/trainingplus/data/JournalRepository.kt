package dev.trainingplus.data

import android.content.ContentValues
import android.content.Context
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import android.database.sqlite.SQLiteOpenHelper
import android.os.SystemClock
import dev.trainingplus.domain.Journal
import dev.trainingplus.domain.copy
import dev.trainingplus.domain.rows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max

/** Each getter returns a detached snapshot; callers cannot mutate repository state. */
class JournalState(data: JSONObject? = null, val error: String? = null, val recovery: Boolean = false) {
    private val encoded = data?.toString()
    val data: JSONObject? get() = encoded?.let(::JSONObject)
    val loading: Boolean get() = encoded == null && error == null
    val preferences: JSONObject? get() = data?.getJSONObject("preferences")
    val active: JSONObject? get() = data?.rows("sessions")?.firstOrNull {
        it.optString("status") in listOf("running", "paused")
    }
}

/** A private, atomic schema-2 JSON document. Never recreates a damaged database. */
class JournalRepository private constructor(context: Context) {
    private class Store(context: Context) : SQLiteOpenHelper(
        context, "journal.db", null, 1,
        DatabaseErrorHandler {
            throw SQLiteDatabaseCorruptException("Journal database is damaged; original files were preserved.")
        },
    ) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE journal_snapshot (id INTEGER PRIMARY KEY CHECK(id = 1), payload TEXT NOT NULL)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            error("Unsupported journal database version. Original data was preserved.")
        }

        override fun onOpen(db: SQLiteDatabase) {
            super.onOpen(db)
            db.rawQuery("PRAGMA quick_check", null).use {
                check(it.moveToFirst() && it.getString(0) == "ok") {
                    "Journal integrity check failed. Original data was preserved."
                }
            }
        }

        fun read(): JSONObject? = readableDatabase.rawQuery(
            "SELECT payload FROM journal_snapshot WHERE id = 1", null,
        ).use { if (it.moveToFirst()) JSONObject(it.getString(0)) else null }

        fun write(data: JSONObject) {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val values = ContentValues().apply {
                    put("id", 1)
                    put("payload", data.toString())
                }
                check(db.insertWithOnConflict("journal_snapshot", null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L) {
                    "Could not save journal."
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private val store = Store(context.applicationContext)
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(JournalState())
    val state: StateFlow<JournalState> = mutableState.asStateFlow()
    private var document: JSONObject? = null
    private var needsRecovery = false
    private data class Clock(val id: String, val base: Long, val monotonic: Long, val wall: Long)
    @Volatile private var clock: Clock? = null

    private fun publish(error: String? = null) {
        mutableState.value = JournalState(document, error, needsRecovery)
    }

    suspend fun initialize() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (document != null) return@withLock
            try {
                val saved = store.read()
                val next = saved ?: Journal.initialData()
                Journal.validate(next)
                if (saved == null) store.write(next)
                document = next.copy()
                needsRecovery = hasRecovery(next)
                clock = null
                publish()
            } catch (e: Exception) {
                publish("Could not open local data: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    suspend fun clearError() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (document != null) publish()
        }
    }

    suspend fun reportError(message: String) = withContext(Dispatchers.IO) {
        mutex.withLock { publish(message) }
    }

    private fun hasRecovery(data: JSONObject) = data.rows("sessions").any {
        it.optString("status") == "running" || it.optJSONObject("timerRecovery") != null
    }

    private fun anchor(data: JSONObject) {
        val running = data.rows("sessions").firstOrNull { it.optString("status") == "running" }
        val existing = clock
        if (!needsRecovery && running != null && existing?.id == running.getString("id")) return
        clock = if (needsRecovery || running == null) null else Clock(
            running.getString("id"), running.getLong("elapsedMilliseconds"),
            SystemClock.elapsedRealtime(), System.currentTimeMillis(),
        )
    }

    fun elapsed(session: JSONObject): Long {
        val current = clock
        return if (current != null && current.id == session.optString("id") &&
            session.optString("status") == "running"
        ) current.base + max(0L, SystemClock.elapsedRealtime() - current.monotonic)
        else session.optLong("elapsedMilliseconds", 0L)
    }

    private fun commit(next: JSONObject, recovery: Boolean = needsRecovery) {
        Journal.validate(next)
        store.write(next)
        document = next.copy()
        needsRecovery = recovery
        anchor(next)
        publish()
    }

    private fun guardClock() {
        val current = clock ?: return
        val monoDelta = SystemClock.elapsedRealtime() - current.monotonic
        val wallDelta = System.currentTimeMillis() - current.wall
        if (monoDelta >= 0 && abs(wallDelta - monoDelta) <= 2_000L) return
        val next = requireNotNull(document).copy()
        val session = find(next, "sessions", current.id)
        session.put("timerRecovery", JSONObject()
            .put("reason", "wallClockJump")
            .put("trustedElapsedMs", current.base + max(0L, monoDelta)))
        session.put("status", "paused").put("anchor", JSONObject.NULL)
        commit(next, recovery = true)
    }

    suspend fun checkClock() = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                guardClock()
            } catch (e: Exception) {
                publish("Could not save timer recovery: ${e.message}")
            }
        }
    }

    private suspend fun <T> change(update: (JSONObject) -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                check(document != null) { "Local data is not loaded." }
                guardClock()
                val next = requireNotNull(document).copy()
                // Normalize all live elapsed time using the monotonic clock, never wall time.
                if (!needsRecovery) next.rows("sessions").filter { it.optString("status") == "running" }.forEach {
                    it.put("elapsedMilliseconds", elapsed(it)).put("anchor", now())
                }
                val result = update(next)
                commit(next)
                result
            } catch (e: Exception) {
                publish(e.message ?: "Could not save local data.")
                throw e
            }
        }
    }

    suspend fun preferences(values: JSONObject) {
        val snapshot = values.copy()
        change { data ->
            val preferences = data.getJSONObject("preferences")
            snapshot.keys().forEach { preferences.put(it, snapshot.get(it)) }
        }
    }

    suspend fun addMovement(name: String): String {
        val id = UUID.randomUUID().toString()
        change { data ->
            val normalized = movementName(data, name)
            data.getJSONArray("movements").put(JSONObject()
                .put("id", id).put("name", normalized).put("custom", true).put("archived", false))
        }
        return id
    }

    private fun movementName(data: JSONObject, name: String, except: String? = null): String {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty() && trimmed.length <= 200) { "Movement name must contain 1–200 characters." }
        require(data.rows("movements").none {
            it.getString("id") != except && it.getString("name").equals(trimmed, ignoreCase = true)
        }) { "A movement with that name already exists." }
        return trimmed
    }

    suspend fun renameMovement(id: String, name: String) {
        change { data ->
            val movement = find(data, "movements", id)
            require(movement.optBoolean("custom")) { "Sample movements are read-only." }
            movement.put("name", movementName(data, name, id))
        }
    }

    suspend fun archiveMovement(id: String) {
        change { data ->
            val movement = find(data, "movements", id)
            require(movement.optBoolean("custom")) { "Sample movements are read-only." }
            movement.put("archived", !movement.optBoolean("archived"))
        }
    }

    suspend fun saveDraft(draft: JSONObject) {
        val snapshot = draft.copy()
        change { replace(it, "drafts", snapshot) }
    }

    suspend fun discardDraft(id: String) { change { remove(it, "drafts", id) } }

    suspend fun saveWorkout(workout: JSONObject) {
        val snapshot = applyDraftInputs(workout)
        change { data ->
            val existing = data.rows("workouts").firstOrNull { it.getString("id") == snapshot.getString("id") }
            require(existing?.optBoolean("source") != true) { "Original samples are read-only. Duplicate first." }
            snapshot.put("source", false)
            if (existing != null) snapshot.put("version", existing.getLong("version") + 1L)
            snapshot.optJSONObject("domainMetadata")?.put("version", snapshot.getLong("version"))
            replace(data, "workouts", snapshot)
            remove(data, "drafts", snapshot.getString("id"))
        }
    }

    private fun applyDraftInputs(workout: JSONObject): JSONObject {
        val next = workout.copy()
        val raw = next.optJSONObject("rawInputs") ?: JSONObject()
        val unit = next.optString("inputUnit", "kg")
        fun parse(value: JSONObject, key: String) {
            val rawKey = "${value.getString("id")}:$key"
            if (!raw.has(rawKey)) return
            val input = raw.getString(rawKey)
            val parsed = if (key == "loadGrams") Journal.parseLoad(input, unit)
            else Journal.parseQuantity(input, if (key in listOf("durationMs", "restMs", "distanceMm")) 1000L else 1L)
            require(parsed == null || parsed >= 0L) { "Invalid numeric input for $key: $input" }
            value.put(key, parsed ?: JSONObject.NULL)
        }
        next.rows("sections").forEach { section ->
            listOf("rounds", "durationMs", "restMs").forEach { key ->
                if (raw.has("${section.getString("id")}:$key")) {
                    parse(section, key)
                    section.optJSONObject("canonicalTiming")?.let { timing ->
                        val canonicalKey = if (key != "durationMs") key else when (section.optString("format")) {
                            "emom", "intervals", "tabata" -> "workMs"
                            "forTime", "chipper" -> "timeCapMs"
                            else -> "durationMs"
                        }
                        timing.put(canonicalKey, section.opt(key) ?: JSONObject.NULL)
                    }
                }
            }
            section.rows("exercises").forEach { exercise ->
                listOf("reps", "loadGrams", "durationMs", "distanceMm", "calories").forEach { parse(exercise, it) }
            }
        }
        next.remove("rawInputs")
        next.remove("inputUnit")
        return next
    }

    suspend fun duplicateWorkout(id: String): String = change { data ->
        val duplicate = Journal.duplicateWorkout(find(data, "workouts", id))
        data.getJSONArray("workouts").put(duplicate)
        duplicate.getString("id")
    }

    suspend fun archiveWorkout(id: String) {
        change { data ->
            val workout = editableWorkout(data, id)
            workout.put("archived", !workout.optBoolean("archived"))
        }
    }

    suspend fun deleteWorkout(id: String) {
        change { data ->
            editableWorkout(data, id)
            remove(data, "workouts", id)
            remove(data, "drafts", id)
        }
    }

    private fun editableWorkout(data: JSONObject, id: String): JSONObject = find(data, "workouts", id).also {
        require(!it.optBoolean("source")) { "Original samples are read-only." }
    }

    suspend fun start(workoutId: String): String = change { data ->
        require(data.rows("sessions").none { it.optString("status") in listOf("running", "paused") }) {
            "Finish or abandon the active session first."
        }
        val workout = find(data, "workouts", workoutId).copy()
        require(!workout.optBoolean("archived")) { "Restore the workout before starting." }
        val id = UUID.randomUUID().toString()
        val time = now()
        data.getJSONArray("sessions").put(JSONObject()
            .put("id", id).put("snapshot", workout)
            .put("variant", data.getJSONObject("preferences").getString("variant"))
            .put("startedAt", time).put("endedAt", JSONObject.NULL)
            .put("elapsedMilliseconds", 0L).put("anchor", time).put("status", "running")
            .put("timerSectionId", JSONObject.NULL).put("timerStartedElapsedMs", 0L)
            .put("logs", JSONArray()))
        id
    }

    suspend fun checkpoint() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    guardClock()
                    if (needsRecovery || clock == null) return@withLock
                    val next = requireNotNull(document).copy()
                    next.rows("sessions").filter { it.optString("status") == "running" }.forEach {
                        it.put("elapsedMilliseconds", elapsed(it)).put("anchor", now())
                    }
                    commit(next)
                } catch (e: Exception) {
                    publish("Timer save failed: ${e.message}")
                    throw e
                }
            }
        }
    }

    suspend fun recover(includeGap: Boolean) = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val next = requireNotNull(document) { "Local data is not loaded." }.copy()
                val session = next.rows("sessions").firstOrNull {
                    it.optString("status") == "running" || it.optJSONObject("timerRecovery") != null
                }
                if (session != null) {
                    if (includeGap) session.put("elapsedMilliseconds",
                        session.optJSONObject("timerRecovery")?.getLong("trustedElapsedMs") ?: Journal.elapsed(session))
                    session.put("status", "paused").put("anchor", JSONObject.NULL)
                    session.remove("timerRecovery")
                }
                commit(next, recovery = false)
            } catch (e: Exception) {
                publish("Could not save timer decision: ${e.message}")
                throw e
            }
        }
    }

    private fun requireResolved() { check(!needsRecovery) { "Resolve the recovered timer first." } }

    suspend fun sessionStatus(id: String, status: String) {
        change { data ->
            requireResolved()
            val session = find(data, "sessions", id)
            require(session.optString("status") in listOf("running", "paused")) { "This session has already ended." }
            require(status in listOf("running", "paused", "finished", "abandoned")) { "Invalid session transition." }
            if (status == "finished") require(session.rows("logs").any { it.optBoolean("completed") } ||
                session.getJSONObject("snapshot").rows("sections").all { it.optString("format") == "notes" }) {
                "Complete at least one actual result before finishing."
            }
            session.put("status", status).put("anchor", if (status == "running") now() else JSONObject.NULL)
            if (status in listOf("finished", "abandoned")) session.put("endedAt", now())
        }
    }

    suspend fun startSectionTimer(sessionId: String, sectionId: String) {
        change { data ->
            requireResolved()
            val session = find(data, "sessions", sessionId)
            require(session.optString("status") == "running") { "Resume the session first." }
            val section = find(session.getJSONObject("snapshot"), "sections", sectionId)
            require((Journal.sectionDuration(section) ?: 0L) > 0L) { "Enter an explicit work duration or cap first." }
            session.put("timerSectionId", sectionId)
                .put("timerStartedElapsedMs", session.getLong("elapsedMilliseconds"))
        }
    }

    suspend fun saveLog(sessionId: String, log: JSONObject) {
        val snapshot = log.copy()
        change { data ->
            requireResolved()
            replace(find(data, "sessions", sessionId), "logs", snapshot)
        }
    }

    suspend fun deleteLog(sessionId: String, id: String) {
        change { data -> remove(find(data, "sessions", sessionId), "logs", id) }
    }

    suspend fun setSessionOutcome(sessionId: String, passed: Boolean?) {
        change { data ->
            requireResolved()
            val session = find(data, "sessions", sessionId)
            require(session.getJSONObject("snapshot").optString("scoring") == "passFail") {
                "This workout does not use pass/fail scoring."
            }
            session.put("passed", passed ?: JSONObject.NULL)
        }
    }

    fun exportBackup(): String = Journal.encodeBackup(requireNotNull(state.value.data) { "Local data is not loaded." })
    fun parseBackup(text: String): JSONObject = Journal.decodeBackup(text)

    suspend fun importBackup(text: String) = withContext(Dispatchers.IO) {
        importBackup(Journal.decodeBackup(text))
    }

    suspend fun importBackup(imported: JSONObject) {
        val snapshot = imported.copy()
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    val checked = Journal.decodeBackup(Journal.encodeBackup(snapshot))
                    commit(checked, recovery = hasRecovery(checked))
                } catch (e: Exception) {
                    publish("Could not import backup: ${e.message}")
                    throw e
                }
            }
        }
    }

    private fun find(data: JSONObject, key: String, id: String): JSONObject =
        data.rows(key).firstOrNull { it.getString("id") == id }
            ?: throw IllegalArgumentException("Record not found: $key.")

    private fun remove(data: JSONObject, key: String, id: String) {
        data.put(key, JSONArray().also { result ->
            data.rows(key).filter { it.getString("id") != id }.forEach { result.put(it) }
        })
    }

    private fun replace(data: JSONObject, key: String, value: JSONObject) {
        remove(data, key, value.getString("id"))
        data.getJSONArray(key).put(value)
    }

    private fun now(): String = Instant.now().toString()

    companion object {
        @Volatile private var instance: JournalRepository? = null
        fun getInstance(context: Context): JournalRepository =
            instance ?: synchronized(this) {
                instance ?: JournalRepository(context).also { instance = it }
            }
    }
}
