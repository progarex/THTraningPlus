package dev.trainingplus.feature.competition

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Local durable attempt journal. Result IDs are opaque host-owned identifiers; no score is inferred.
 * Call recoverInterrupted only when no recorder in this process is active.
 */
class CompetitionAttemptStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "competition-attempts.db", null, 1) {
    private val resolver = context.applicationContext.contentResolver

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE attempts (id TEXT PRIMARY KEY NOT NULL, payload TEXT NOT NULL)")
    }

    override fun onUpgrade(
        db: SQLiteDatabase,
        oldVersion: Int,
        newVersion: Int,
    ) = Unit

    @Synchronized
    fun list(): List<CompetitionAttempt> =
        readableDatabase.rawQuery("SELECT payload FROM attempts ORDER BY rowid DESC", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(decode(cursor.getString(0)))
            }
        }

    @Synchronized
    fun get(id: String): CompetitionAttempt? =
        readableDatabase.rawQuery("SELECT payload FROM attempts WHERE id = ?", arrayOf(id)).use {
            if (it.moveToFirst()) decode(it.getString(0)) else null
        }

    @Synchronized
    internal fun save(attempt: CompetitionAttempt) {
        val previous = get(attempt.id)
        require(previous == null || previous.state == attempt.state || AttemptTransitions.canMove(previous.state, attempt.state)) {
            "Invalid attempt transition: ${previous?.state} -> ${attempt.state}"
        }
        require(previous == null || previous.timerPosition == attempt.timerPosition) {
            "Timer position is immutable after an attempt is created"
        }
        require(
            previous == null || previous.overlayOptions == attempt.overlayOptions && previous.videoOrientation == attempt.videoOrientation,
        ) {
            "Video orientation and overlay options are immutable after an attempt is created"
        }
        require(previous?.discardRequested != true || attempt.discardRequested) { "Discard intent cannot be undone" }
        require(
            !attempt.discardRequested ||
                previous?.published != true && previous?.resultId == null && !attempt.published && attempt.resultId == null,
        ) { "Published or linked takes cannot be discarded" }
        val values =
            ContentValues().apply {
                put("id", attempt.id)
                put("payload", encode(attempt))
            }
        check(writableDatabase.insertWithOnConflict("attempts", null, values, SQLiteDatabase.CONFLICT_REPLACE) != -1L)
    }

    @Synchronized
    fun linkResult(
        attemptId: String,
        resultId: String,
        summary: String?,
    ) {
        require(resultId.isNotBlank())
        val attempt = requireNotNull(get(attemptId)) { "Unknown attempt" }
        check(attempt.published) { "Only reviewed saved video may be linked" }
        save(attempt.copy(resultId = resultId, resultSummary = summary))
    }

    suspend fun linkSavedResult(
        attemptId: String,
        resultId: String,
        summary: String?,
    ): CompetitionAttempt =
        withContext(Dispatchers.IO) {
            synchronized(this@CompetitionAttemptStore) {
                linkResult(attemptId, resultId, summary)
                checkNotNull(get(attemptId))
            }
        }

    /** Clears a deleted host result from every linked attempt. Videos and attempt metadata are retained. */
    suspend fun unlinkSavedResult(resultId: String): Int =
        withContext(Dispatchers.IO) {
            require(resultId.isNotBlank())
            synchronized(this@CompetitionAttemptStore) {
                val linked = list().filter { it.resultId == resultId }
                linked.forEach { save(it.copy(resultId = null, resultSummary = null)) }
                linked.size
            }
        }

    /**
     * Deletes only journal metadata. Published/shared videos remain in Movies/TrainingPlus/Competition.
     * Abandoned, unpublished pending rows are recovered first. Rejects any active recorder atomically.
     */
    suspend fun clearLocalMetadata(): Int =
        withContext(Dispatchers.IO) {
            RecorderLease.whenIdle {
                synchronized(this@CompetitionAttemptStore) {
                    if (Build.VERSION.SDK_INT >= 29) recoverInterrupted()
                    writableDatabase.delete("attempts", null, null)
                }
            }
        }

    /** Same retention and active-recording guarantees as [clearLocalMetadata], for one attempt ID. */
    suspend fun deleteAttemptMetadata(attemptId: String): Boolean =
        withContext(Dispatchers.IO) {
            RecorderLease.whenIdle {
                synchronized(this@CompetitionAttemptStore) {
                    if (Build.VERSION.SDK_INT >= 29) recoverInterrupted()
                    writableDatabase.delete("attempts", "id = ?", arrayOf(attemptId)) > 0
                }
            }
        }

    internal fun discardPending(attemptId: String) =
        RecorderLease.withLock {
            synchronized(this) {
                val item = requireNotNull(get(attemptId)) { "Unknown discard attempt" }
                check(item.discardRequested && !item.published && item.resultId == null) { "Only an explicitly discarded pending take may be deleted" }
                check(!RecorderLease.isActive(attemptId) || item.state == AttemptState.FINALIZING) { "Wait for recording finalization" }
                val uri = item.videoUri?.let(Uri::parse) ?: findPending(attemptId)
                if (uri != null) {
                    val pending = pendingStatus(uri)
                    check(pending != 0) { "Refusing to discard published video" }
                    if (pending != null) check(resolver.delete(uri, null, null) == 1) { "Pending video deletion failed" }
                }
                check(writableDatabase.delete("attempts", "id = ?", arrayOf(attemptId)) == 1) { "Discarded attempt deletion failed" }
            }
        }

    fun recoverInterrupted(): List<CompetitionAttempt> =
        RecorderLease.withLock {
            synchronized(this) {
                check(Build.VERSION.SDK_INT >= 29) { "Competition recording requires Android 10" }
                list().filter {
                    !RecorderLease.isActive(it.id) && (
                        it.discardRequested ||
                            it.state in setOf(AttemptState.PREPARING, AttemptState.RECORDING, AttemptState.FINALIZING)
                    )
                }.forEach { attempt ->
                    if (attempt.discardRequested) {
                        discardPending(attempt.id)
                        return@forEach
                    }
                    val uri = attempt.videoUri?.let(Uri::parse) ?: findPending(attempt.id)
                    val pending = uri?.let(::pendingStatus)
                    val published = pending == 0
                    if (uri != null && pending != null && !published) resolver.delete(uri, null, null)
                    save(
                        attempt.copy(
                            state = AttemptState.INTERRUPTED,
                            videoUri = if (published) uri.toString() else null,
                            published = published,
                            detail = "PROCESS_INTERRUPTED",
                        ),
                    )
                }
                list()
            }
        }

    internal fun createPending(id: String): Uri {
        check(Build.VERSION.SDK_INT >= 29)
        val values =
            ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename(id))
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/TrainingPlus/Competition")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        return checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)) { "MediaStore insert failed" }
    }

    internal fun publish(uri: Uri) {
        check(Build.VERSION.SDK_INT >= 29)
        val rows = resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        check(rows == 1) { "MediaStore publish failed" }
    }

    internal fun deleteVideo(uri: Uri) {
        resolver.delete(uri, null, null)
    }

    private fun pendingStatus(uri: Uri): Int? =
        resolver.query(uri, arrayOf(MediaStore.Video.Media.IS_PENDING), null, null, null)?.use {
            if (it.moveToFirst()) it.getInt(0) else null
        }

    @Suppress("DEPRECATION")
    private fun findPending(id: String): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            resolver.query(
                MediaStore.setIncludePending(MediaStore.Video.Media.EXTERNAL_CONTENT_URI),
                arrayOf(MediaStore.Video.Media._ID),
                "${MediaStore.Video.Media.DISPLAY_NAME} = ? AND ${MediaStore.Video.Media.RELATIVE_PATH} = ?",
                arrayOf(filename(id), "Movies/TrainingPlus/Competition/"),
                null,
            )?.use {
                if (it.moveToFirst()) Uri.withAppendedPath(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, it.getLong(0).toString()) else null
            }
        } else {
            error("Competition recording requires Android 10")
        }

    private fun filename(id: String) = "trainingplus-competition-$id.mp4"
}

internal fun encode(attempt: CompetitionAttempt): String =
    JSONObject().apply {
        put("id", attempt.id)
        put("athlete", attempt.athlete)
        put("category", attempt.category)
        put("workoutId", attempt.workout.id)
        put("title", attempt.workout.title)
        put("description", attempt.workout.description)
        put("workoutPayload", attempt.workout.payload)
        put("intervalMillis", attempt.workout.intervalMillis)
        put("restMillis", attempt.workout.restMillis)
        put("rounds", attempt.workout.rounds)
        put("sourceTimer", attempt.workout.timerKind.name)
        put("sourceDuration", attempt.workout.durationMillis)
        put("timer", attempt.timerKind.name)
        put("duration", attempt.timerDurationMillis)
        put("quality", attempt.quality)
        put("audio", attempt.audio)
        put("createdAt", attempt.createdAtMillis)
        put("state", attempt.state.name)
        put("uri", attempt.videoUri)
        put("published", attempt.published)
        put("elapsed", attempt.elapsedMillis)
        put("started", attempt.workoutStarted)
        put("finished", attempt.workoutFinished)
        put("detail", attempt.detail)
        put("resultId", attempt.resultId)
        put("resultSummary", attempt.resultSummary)
        put("recordingDuration", attempt.recordingDurationMillis)
        put("countdown", attempt.countdownMillis)
        put("workoutStartOffset", attempt.workoutStartOffsetMillis)
        put("timerPosition", attempt.timerPosition.name)
        put("pauseCount", attempt.pauseCount)
        put("clockSetup", attempt.clockSetup)
        put("videoOrientation", attempt.videoOrientation.name)
        put("discardRequested", attempt.discardRequested)
        put("overlayTimerSize", attempt.overlayOptions.timerSize.name)
        put("overlayTimerBackground", attempt.overlayOptions.timerBackground)
        put("overlayIdentityPosition", attempt.overlayOptions.identityPosition.name)
        put("overlayIdentitySize", attempt.overlayOptions.identitySize.name)
        put("overlayIdentityBackground", attempt.overlayOptions.identityBackground)
    }.toString()

internal fun decode(payload: String): CompetitionAttempt {
    val j = JSONObject(payload)

    fun text(key: String): String? = if (j.has(key) && !j.isNull(key)) j.getString(key) else null

    fun number(key: String): Long? = if (j.has(key) && !j.isNull(key)) j.getLong(key) else null
    return CompetitionAttempt(
        id = j.getString("id"),
        athlete = j.getString("athlete"),
        category = j.getString("category"),
        workout =
            CompetitionWorkoutSnapshot(
                j.getString("workoutId"),
                j.getString("title"),
                j.getString("description"),
                CompetitionTimerKind.valueOf(j.getString("sourceTimer")),
                number("sourceDuration"),
                text("workoutPayload"),
                number("intervalMillis"),
                number("restMillis"),
                number("rounds")?.toInt(),
            ),
        timerKind = CompetitionTimerKind.valueOf(j.getString("timer")),
        timerDurationMillis = number("duration"),
        quality = j.getString("quality"),
        audio = j.getBoolean("audio"),
        createdAtMillis = j.getLong("createdAt"),
        state = AttemptState.valueOf(j.getString("state")),
        videoUri = text("uri"),
        published = j.getBoolean("published"),
        elapsedMillis = j.getLong("elapsed"),
        workoutStarted = j.getBoolean("started"),
        workoutFinished = j.getBoolean("finished"),
        detail = text("detail"),
        resultId = text("resultId"),
        resultSummary = text("resultSummary"),
        recordingDurationMillis = j.optLong("recordingDuration", 0),
        countdownMillis = j.optLong("countdown", 0),
        pauseCount = j.optInt("pauseCount", 0),
        workoutStartOffsetMillis = number("workoutStartOffset"),
        timerPosition =
            CompetitionTimerPosition.entries.firstOrNull { it.name == text("timerPosition") }
                ?: CompetitionTimerPosition.TOP_LEFT,
        clockSetup = text("clockSetup"),
        videoOrientation = text("videoOrientation")?.let(CompetitionVideoOrientation::valueOf) ?: CompetitionVideoOrientation.PORTRAIT,
        discardRequested = if (j.has("discardRequested")) j.getBoolean("discardRequested") else false,
        overlayOptions =
            CompetitionOverlayOptions(
                timerSize = text("overlayTimerSize")?.let(CompetitionOverlaySize::valueOf) ?: CompetitionOverlaySize.MEDIUM,
                timerBackground = if (j.has("overlayTimerBackground")) j.getBoolean("overlayTimerBackground") else true,
                identityPosition =
                    text("overlayIdentityPosition")?.let(CompetitionTimerPosition::valueOf) ?: CompetitionTimerPosition.TOP_LEFT,
                identitySize = text("overlayIdentitySize")?.let(CompetitionOverlaySize::valueOf) ?: CompetitionOverlaySize.MEDIUM,
                identityBackground = if (j.has("overlayIdentityBackground")) j.getBoolean("overlayIdentityBackground") else true,
            ),
    )
}
