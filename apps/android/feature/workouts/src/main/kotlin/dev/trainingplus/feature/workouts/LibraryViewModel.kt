package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.CustomWorkoutRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.LogDraftRow
import dev.trainingplus.core.database.SessionBackfill
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.TrainingResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.util.UUID

data class LibraryState(
    val loading: Boolean = true,
    val error: String? = null,
    val workouts: List<LibraryWorkout> = emptyList(),
    val movements: Map<String, CatalogMovement> = emptyMap(),
    val search: Map<String, String> = emptyMap(),
    val preferences: AppPreferences = AppPreferences(),
    val profile: LocalProfile? = null,
    val results: List<TrainingResult> = emptyList(),
    val drafts: Map<String, LogDraft> = emptyMap(),
    val activeDraft: LogDraft? = null,
    val saving: Boolean = false,
    val lastSavedId: String? = null,
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    private val mutableState = MutableStateFlow(LibraryState())
    val state = mutableState.asStateFlow()
    private val storageMutex = Mutex()

    init {
        load()
        SessionBackfill.enqueue(application)
        viewModelScope.launch {
            try {
                database.training().observeResults().collect { rows ->
                    val results =
                        withContext(Dispatchers.IO) {
                            rows.map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }
                        }
                    mutableState.value = mutableState.value.copy(results = results)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableState.value = mutableState.value.copy(error = error.message ?: error.javaClass.simpleName)
            }
        }
    }

    suspend fun exportLocalData(): String =
        withContext(Dispatchers.IO) {
            storageMutex.withLock {
                val tracks = database.tracking().observe().first()
                database.runInTransaction(
                    java.util.concurrent.Callable {
                        LocalDataExporter().assemble(
                            database.training().profile()?.let { LibraryJson.decodeFromString<LocalProfile>(it) },
                            database.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) },
                            tracks,
                        )
                    },
                )
            }
        }

    suspend fun deleteLocalData() {
        withContext(Dispatchers.IO) {
            storageMutex.withLock {
                check(database.tracking().active() == null) { "Finish the active GPS session before deleting local data." }
                database.clearAllTables()
                java.io.File(getApplication<Application>().cacheDir, "share").deleteRecursively()
                getApplication<Application>().getSharedPreferences("public-clubs-v1", android.content.Context.MODE_PRIVATE)
                    .edit().clear().commit()
            }
        }
        mutableState.value = LibraryState()
        load()
    }

    fun load() {
        viewModelScope.launch {
            storageMutex.withLock {
                mutableState.value = mutableState.value.copy(loading = true, error = null)
                try {
                    val loaded =
                        withContext(Dispatchers.IO) {
                            val preferences = database.settings().read()?.let(AppPreferences::decode) ?: AppPreferences()
                            BundledLibrary.importOnce(database) {
                                getApplication<Application>().assets.open("opentraining_workout_library.json")
                                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                            }
                            val library = BundledLibrary.read(database)
                            SessionIndex.rebuild(database)
                            val custom =
                                database.tracking().customWorkouts().map {
                                    LibraryJson.decodeFromString<LibraryWorkout>(it.payload)
                                }
                            val movements = (library.movements + TrackingRules.movements).associateBy { it.key }
                            custom.forEach { TrackingRules.validateCustom(it, movements.keys) }
                            val workouts = library.workouts + custom
                            val profile = database.training().profile()?.let { LibraryJson.decodeFromString<LocalProfile>(it) }
                            val results =
                                database.training().results().map {
                                    LibraryJson.decodeFromString<TrainingResult>(it.payload).also { result ->
                                        ScoreRules.validate(result, checkFutureDate = false)
                                    }
                                }
                            val drafts =
                                database.training().drafts().associate {
                                    it.id to LibraryJson.decodeFromString<LogDraft>(it.payload)
                                }
                            LibraryState(
                                loading = false,
                                workouts = workouts,
                                movements = movements,
                                search =
                                    database.library().workouts().associate { it.id to it.searchText } +
                                        custom.associate { it.id to searchText(it, movements) },
                                preferences = preferences,
                                profile = profile,
                                results = results,
                                drafts = drafts,
                                activeDraft = mutableState.value.activeDraft?.let { drafts[it.workout.id] },
                            )
                        }
                    mutableState.value = loaded
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value =
                        mutableState.value.copy(loading = false, error = error.message ?: error.javaClass.simpleName)
                }
            }
        }
    }

    private fun write(
        action: () -> Unit,
        success: () -> Unit = {},
    ) {
        viewModelScope.launch {
            storageMutex.withLock {
                try {
                    withContext(Dispatchers.IO) { action() }
                    success()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value =
                        mutableState.value.copy(saving = false, error = error.message ?: error.javaClass.simpleName)
                }
            }
        }
    }

    fun saveProfile(profile: LocalProfile) {
        mutableState.value = mutableState.value.copy(saving = true, error = null)
        write(
            { database.training().saveProfile(LocalProfileRow(payload = LibraryJson.encodeToString(profile))) },
            { mutableState.value = mutableState.value.copy(profile = profile, saving = false) },
        )
    }

    fun beginLog(workout: LibraryWorkout) {
        val current = mutableState.value
        check(current.profile != null) { "Create your local profile first." }
        check(workout.blocks.flatMap { it.items }.all { it.movement in current.movements }) {
            "This WOD uses movements not available in this app. Update the app before logging."
        }
        val draft =
            current.drafts[workout.id] ?: LogDraft(
                workout = workout,
                date = LocalDate.now().toString(),
                pounds = current.preferences.unit == "lb",
                zoneId = java.time.ZoneId.systemDefault().id,
            )
        updateDraft(draft)
    }

    fun saveCustom(workout: LibraryWorkout) {
        val current = mutableState.value
        if (current.saving) return
        mutableState.value = current.copy(saving = true, error = null)
        write(
            {
                TrackingRules.validateCustom(workout, current.movements.keys)
                database.tracking().insertWorkout(CustomWorkoutRow(workout.id, LibraryJson.encodeToString(workout)))
            },
            {
                mutableState.value =
                    mutableState.value.copy(
                        workouts = mutableState.value.workouts + workout,
                        search = mutableState.value.search + (workout.id to searchText(workout, current.movements)),
                        saving = false,
                    )
                beginLog(workout)
            },
        )
    }

    fun logTrack(track: LiveTrackRow) {
        if (track.resultId != null || track.status != "FINISHED") {
            mutableState.value = mutableState.value.copy(error = "This track is not available for logging.")
            return
        }
        val workout = LibraryJson.decodeFromString<LibraryWorkout>(track.workoutPayload)
        mutableState.value.drafts[workout.id]?.let {
            if (it.trackId == track.id) {
                updateDraft(it)
            } else {
                mutableState.value =
                    mutableState.value.copy(
                        error = "Finish or discard the existing draft for this workout before logging another track.",
                    )
            }
            return
        }
        val draft =
            LogDraft(
                workout = workout,
                date =
                    java.time.Instant.ofEpochMilli(track.startedAt)
                        .atZone(track.zoneId?.let(java.time.ZoneId::of) ?: java.time.ZoneId.systemDefault()).toLocalDate().toString(),
                pounds = mutableState.value.preferences.unit == "lb",
                trackId = track.id,
                startedAt = track.startedAt,
                endedAt = track.endedAt,
                zoneId = track.zoneId ?: java.time.ZoneId.systemDefault().id,
                blocks = TrackingRules.prefill(workout, track.elapsedMs, track.distanceM),
            )
        updateDraft(draft)
    }

    fun updateDraft(draft: LogDraft) {
        val current = mutableState.value
        if (current.saving) return
        check(draft.clubProvenance == draft.workout.clubProvenance) { "Club attribution cannot be changed." }
        current.drafts[draft.workout.id]?.let { existing ->
            check(existing.clubProvenance == draft.clubProvenance) { "Club attribution cannot be changed." }
        }
        mutableState.value =
            current.copy(activeDraft = draft, drafts = current.drafts + (draft.workout.id to draft), error = null)
        write({ database.training().saveDraft(LogDraftRow(draft.workout.id, LibraryJson.encodeToString(draft))) })
    }

    fun closeLog() {
        if (!mutableState.value.saving) mutableState.value = mutableState.value.copy(activeDraft = null)
    }

    fun discardDraft(id: String) {
        write(
            { database.training().deleteDraft(id) },
            {
                mutableState.value =
                    mutableState.value.copy(activeDraft = null, drafts = mutableState.value.drafts - id, error = null)
            },
        )
    }

    fun saveResult() {
        val current = mutableState.value
        val draft = current.activeDraft ?: return
        if (current.saving) return
        mutableState.value = current.copy(saving = true, error = null)
        var saved: TrainingResult? = null
        write(
            {
                val rpe = if (draft.rpe.isBlank()) null else requireNotNull(draft.rpe.toIntOrNull()) { "RPE must be 1-10." }
                val result =
                    TrainingResult(
                        id = UUID.randomUUID().toString(),
                        workout = draft.workout,
                        profile = requireNotNull(current.profile),
                        blocks = ScoreRules.blocks(draft),
                        date = draft.date,
                        savedAt = System.currentTimeMillis(),
                        rpe = rpe,
                        notes = draft.notes.trim(),
                        trackId = draft.trackId,
                        startedAt = draft.startedAt,
                        endedAt = draft.endedAt,
                        zoneId = draft.zoneId ?: java.time.ZoneId.systemDefault().id,
                        clubProvenance = draft.clubProvenance,
                        performedDurationSec =
                            if (draft.performedDurationMinutes.isBlank()) {
                                null
                            } else {
                                val minutes = draft.performedDurationMinutes.replace(',', '.').toDoubleOrNull()
                                require(minutes != null && minutes.isFinite() && minutes in (1.0 / 60)..1440.0) {
                                    "Recorded duration must be between 1 second and 1440 minutes."
                                }
                                (minutes * 60).toLong()
                            },
                    )
                ScoreRules.validate(result)
                val frozenResult = result.copy(energyEstimate = dev.trainingplus.core.domain.EnergyEstimates.forResult(result))
                database.runInTransaction {
                    database.training().complete(
                        TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(frozenResult)),
                        draft.workout.id,
                    )
                    draft.trackId?.let {
                        check(database.tracking().linkResult(it, result.id) == 1) { "This GPS track has already been logged." }
                    }
                    SessionIndex.rebuild(database)
                }
                saved = frozenResult
            },
            {
                val result = requireNotNull(saved)
                mutableState.value =
                    mutableState.value.copy(
                        results = listOf(result) + mutableState.value.results.filterNot { it.id == result.id },
                        activeDraft = null,
                        drafts = mutableState.value.drafts - draft.workout.id,
                        saving = false,
                        lastSavedId = result.id,
                    )
            },
        )
    }

    fun deleteResult(id: String) {
        val trackId = mutableState.value.results.firstOrNull { it.id == id }?.trackId
        write(
            {
                database.runInTransaction {
                    database.training().deleteResult(id)
                    trackId?.let {
                        database.tracking().deletePoints(it)
                        database.tracking().deleteTrack(it)
                    }
                    SessionIndex.rebuild(database)
                }
            },
            {
                mutableState.value =
                    mutableState.value.copy(
                        results = mutableState.value.results.filterNot { it.id == id },
                        lastSavedId = null,
                        error = null,
                    )
            },
        )
    }

    fun updatePreference(
        key: String,
        value: String,
    ) {
        viewModelScope.launch {
            storageMutex.withLock {
                try {
                    val preferences =
                        withContext(Dispatchers.IO) {
                            database.runInTransaction(
                                java.util.concurrent.Callable {
                                    val stored = database.settings().read()?.let(AppPreferences::decode) ?: mutableState.value.preferences
                                    val updated = stored.update(key, value)
                                    database.settings().write(AppSettingsRow(payload = updated.values.toString()))
                                    updated
                                },
                            )
                        }

                    mutableState.value = mutableState.value.copy(preferences = preferences, error = null)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.value =
                        mutableState.value.copy(error = error.message ?: error.javaClass.simpleName)
                }
            }
        }
    }

    fun loadQaFixtures() {
        if (mutableState.value.saving) return
        val workouts = mutableState.value.workouts
        mutableState.value = mutableState.value.copy(saving = true, error = null)
        write(
            {
                QaFixtures.insert(database, workouts)
                SessionIndex.rebuild(database)
            },
            { mutableState.value = mutableState.value.copy(saving = false) },
        )
    }

    override fun onCleared() {
        database.close()
    }
}

fun LibraryState.find(
    query: String,
    category: String?,
    score: String?,
    tag: String?,
): List<LibraryWorkout> {
    val words = LibraryRules.searchable(query).split(Regex("\\s+")).filter { it.isNotBlank() }
    return workouts.filter { workout ->
        (category == null || workout.category == category) &&
            (score == null || workout.blocks.any { it.effectiveScoreType.name == score }) &&
            (tag == null || tag in workout.tags) &&
            words.all { it in search.getValue(workout.id) }
    }
}

private fun searchText(
    workout: LibraryWorkout,
    movements: Map<String, CatalogMovement>,
): String =
    LibraryRules.searchable(
        workout.name + " " + workout.tags.joinToString(" ") + " " +
            workout.blocks.flatMap { it.items }.joinToString(" ") {
                movements.getValue(it.movement).let { movement -> "${movement.nameEn} ${movement.nameEs}" }
            },
    )
