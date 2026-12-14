package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.CustomWorkoutRow
import dev.trainingplus.core.database.LibraryMovementRow
import dev.trainingplus.core.database.ExchangeStore
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.LogDraftRow
import dev.trainingplus.core.database.SessionBackfill
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.database.completeProgramSession
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.MovementKnowledge
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.StrengthSets
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.domain.UserMovements
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.ProgramContext
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.competition.CompetitionAttempt
import dev.trainingplus.feature.competition.CompetitionAttemptStore
import dev.trainingplus.feature.competition.isCompetitionRecordingActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.util.UUID

/** Bump when the bundled programs in assets/programs change so they are re-seeded. */
internal const val PROGRAMS_VERSION = 5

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
    val competitionLinkError: String? = null,
)

class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    private val mutableState = MutableStateFlow(LibraryState())
    val state = mutableState.asStateFlow()
    private val storageMutex = Mutex()

    init {
        load()
        SessionBackfill.enqueue(application)
        viewModelScope.launch(Dispatchers.IO) {
            try {
                combine(database.tracking().observeCustomWorkouts(), state.map { it.loading }.distinctUntilChanged()) { rows, loading ->
                    rows to loading
                }.collect { (rows, loading) ->
                    if (!loading) {
                        val custom = rows.map { LibraryJson.decodeFromString<LibraryWorkout>(it.payload) }
                        val indexed = custom.associate { it.id to searchText(it, mutableState.value.movements) }
                        mutableState.update { current ->
                            current.copy(
                                workouts = current.workouts.filterNot { it.id.startsWith("custom-") } + custom,
                                search = current.search.filterKeys { !it.startsWith("custom-") } + indexed,
                            )
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableState.update { it.copy(error = error.message ?: error.javaClass.simpleName) }
            }
        }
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
                check(!isCompetitionRecordingActive()) { "Finish competition recording before deleting local data." }
                dev.trainingplus.feature.health.HealthConnectManager.resetLocalData(getApplication())
                CompetitionAttemptStore(getApplication()).use { it.clearLocalMetadata() }
                dev.trainingplus.feature.competition.CompetitionSettingsStore(getApplication()).clear()
                WorkoutScanViewModel.deleteTemporaryData(getApplication())
                cancelRetiredVideoJobs()
                val retiredVideos = java.io.File(getApplication<Application>().noBackupFilesDir, "video-analysis")
                check(!retiredVideos.exists() || retiredVideos.deleteRecursively()) {
                    "Could not delete retired video analysis data."
                }
                clearRmData(getApplication())
                TrainingToolsRepository(getApplication<Application>().noBackupFilesDir).clear()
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
                            cancelRetiredVideoJobs()
                            val preferences = database.settings().read()?.let(AppPreferences::decode) ?: AppPreferences()
                            BundledLibrary.importOnce(database) {
                                getApplication<Application>().assets.open("opentraining_workout_library.json")
                                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                            }
                            BundledLibrary.importExpansion(database)
                            val assets = getApplication<Application>().assets
                            ExchangeStore.seedPrograms(
                                database,
                                PROGRAMS_VERSION,
                                {
                                    assets.list("programs").orEmpty().filter { it.endsWith(".json") }.sorted().map { file ->
                                        assets.open("programs/$file").bufferedReader(Charsets.UTF_8).use { it.readText() }
                                    }
                                },
                                additionalPrograms =
                                    dev.trainingplus.core.domain.RoutineCatalog.programs(
                                        dev.trainingplus.core.model.AppLanguage.ENGLISH,
                                    ),
                            )
                            val library = BundledLibrary.read(database)
                            SessionIndex.rebuild(database)
                            val custom =
                                database.tracking().customWorkouts().map {
                                    LibraryJson.decodeFromString<LibraryWorkout>(it.payload)
                                }
                            val movements =
                                (library.movements + TrackingRules.movements)
                                    .map(MovementKnowledge::withLocalDetail)
                                    .associateBy { it.key }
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
                                    workouts.associate {
                                        it.id to dev.trainingplus.core.domain.ContentLocalization.searchText(it, movements)
                                    } +
                                        custom.associate { it.id to searchText(it, movements) },
                                preferences = preferences,
                                profile = profile,
                                results = results,
                                drafts = drafts,
                                activeDraft = mutableState.value.activeDraft?.let { drafts[it.workout.id] },
                            )
                        }
                    mutableState.value = loaded
                    syncCompetitionLinks()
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
        action: suspend () -> Unit,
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

    private fun cancelRetiredVideoJobs() {
        WorkManager.getInstance(getApplication()).cancelAllWorkByTag("private-video-analysis").result.get()
    }

    fun saveProfile(profile: LocalProfile) {
        mutableState.value = mutableState.value.copy(saving = true, error = null)
        write(
            { database.training().saveProfile(LocalProfileRow(payload = LibraryJson.encodeToString(profile))) },
            { mutableState.value = mutableState.value.copy(profile = profile, saving = false) },
        )
    }

    fun beginLog(
        workout: LibraryWorkout,
        programContext: ProgramContext? = null,
    ) {
        val current = mutableState.value
        val loggingWorkout = StrengthSets.withActualSets(workout)
        check(current.profile != null) { "Create your local profile first." }
        check(loggingWorkout.blocks.flatMap { it.items }.all { it.movement in current.movements }) {
            "This WOD uses movements not available in this app. Update the app before logging."
        }
        val draft =
            current.drafts[workout.id]?.let {
                StrengthSets.migrateDraft(it, loggingWorkout).let { migrated ->
                    if (programContext != null) migrated.copy(programContext = programContext) else migrated
                }
            }
                ?: LogDraft(
                    workout = loggingWorkout,
                    date = LocalDate.now().toString(),
                    pounds = current.preferences.unit == "lb",
                    zoneId = java.time.ZoneId.systemDefault().id,
                    programContext = programContext,
                )
        updateDraft(draft)
    }

    fun beginCompetitionLog(
        workout: LibraryWorkout,
        attempt: CompetitionAttempt,
    ) {
        val current = mutableState.value
        val loggingWorkout = StrengthSets.withActualSets(workout)
        val existing = current.drafts[workout.id]
        if (existing != null && existing.competitionAttemptId != attempt.id) {
            mutableState.value = current.copy(error = "Finish or discard the existing workout draft before linking this attempt.")
            return
        }
        if (existing != null) {
            updateDraft(StrengthSets.migrateDraft(existing, loggingWorkout))
            return
        }
        updateDraft(
            LogDraft(
                workout = loggingWorkout,
                date =
                    java.time.Instant.ofEpochMilli(attempt.createdAtMillis)
                        .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString(),
                pounds = current.preferences.unit == "lb",
                competitionAttemptId = attempt.id,
                performedDuration = if (attempt.elapsedMillis >= 1000) ScoreRules.timeDigits(attempt.elapsedMillis / 1000) else "",
            ),
        )
    }

    fun syncCompetitionLinks() {
        viewModelScope.launch {
            try {
                val results = mutableState.value.results.filter { it.competitionAttemptId != null }
                withContext(Dispatchers.IO) {
                    CompetitionAttemptStore(getApplication()).use { store ->
                        results.forEach { result ->
                            val id = requireNotNull(result.competitionAttemptId)
                            val attempt = store.get(id)
                            if (attempt != null && attempt.resultId != result.id) {
                                check(attempt.workout.id == result.workout.id) { "Competition workout association does not match." }
                                store.linkSavedResult(id, result.id, result.notes.ifBlank { result.workout.name })
                            }
                        }
                    }
                }
                mutableState.value = mutableState.value.copy(competitionLinkError = null)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableState.value =
                    mutableState.value.copy(
                        competitionLinkError = error.message ?: "Result saved, but competition video association failed. Retry linking.",
                    )
            }
        }
    }

    fun saveCustom(
        workout: LibraryWorkout,
        log: Boolean = true,
        onSaved: () -> Unit = {},
    ) {
        val current = mutableState.value
        val storedWorkout = StrengthSets.withActualSets(workout)
        if (current.saving) return
        mutableState.value = current.copy(saving = true, error = null)
        write(
            {
                TrackingRules.validateCustom(storedWorkout, current.movements.keys)
                database.tracking().insertWorkout(CustomWorkoutRow(storedWorkout.id, LibraryJson.encodeToString(storedWorkout)))
            },
            {
                mutableState.value =
                    mutableState.value.copy(
                        workouts = mutableState.value.workouts + storedWorkout,
                        search = mutableState.value.search + (storedWorkout.id to searchText(storedWorkout, current.movements)),
                        saving = false,
                    )
                onSaved()
                if (log) beginLog(storedWorkout)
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
            check(existing.trackId == draft.trackId) { "GPS association cannot be changed." }
            if (existing.trackId != null) {
                val index = TrackingRules.gpsScoreIndex(existing.workout)
                if (index != null && TrackingRules.gpsDistanceLocked(existing.workout, index)) {
                    if (existing.blocks[index].primary != draft.blocks[index].primary ||
                        existing.blocks[index].distanceUnit != draft.blocks[index].distanceUnit
                    ) {
                        mutableState.value = current.copy(error = "GPS distance is read-only.")
                        return
                    }
                }
            }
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
                val recordedDraft =
                    draft.trackId?.let { trackId ->
                        val track = requireNotNull(database.tracking().track(trackId)) { "GPS track unavailable." }
                        require(track.status == "FINISHED" && track.resultId == null) { "GPS track is not available for logging." }
                        require(LibraryJson.decodeFromString<LibraryWorkout>(track.workoutPayload) == draft.workout) {
                            "GPS workout snapshot cannot be changed."
                        }
                        val index = TrackingRules.gpsScoreIndex(draft.workout)
                        if (index != null && TrackingRules.gpsDistanceLocked(draft.workout, index)) {
                            val expected = TrackingRules.prefill(draft.workout, track.elapsedMs, track.distanceM)[index]
                            val supplied = draft.blocks[index]
                            val metres =
                                supplied.primary.replace(',', '.').toDoubleOrNull()
                                    ?.times(ScoreRules.metresPerUnit(supplied.distanceUnit))
                            require(
                                metres != null &&
                                    dev.trainingplus.core.domain.DistanceFormat.wholeMetres(metres) == expected.primary.toDoubleOrNull(),
                            ) {
                                "GPS distance cannot be changed. Reopen the recorded activity to log it."
                            }
                            draft.copy(
                                blocks =
                                    draft.blocks.mapIndexed { i, raw ->
                                        if (i == index) raw.copy(primary = expected.primary, distanceUnit = "m") else raw
                                    },
                            )
                        } else {
                            draft
                        }
                    } ?: draft
                val result =
                    TrainingResult(
                        id = UUID.randomUUID().toString(),
                        workout = draft.workout,
                        profile = requireNotNull(current.profile),
                        blocks = ScoreRules.blocks(recordedDraft),
                        date = draft.date,
                        savedAt = System.currentTimeMillis(),
                        rpe = rpe,
                        notes = draft.notes.trim(),
                        trackId = draft.trackId,
                        startedAt = draft.startedAt,
                        endedAt = draft.endedAt,
                        zoneId = draft.zoneId ?: java.time.ZoneId.systemDefault().id,
                        clubProvenance = draft.clubProvenance,
                        competitionAttemptId = draft.competitionAttemptId,
                        programContext = draft.programContext,
                        performedDurationSec =
                            if (draft.performedDuration.isNotBlank()) {
                                ScoreRules.time(draft.performedDuration).also {
                                    require(it <= 86_400) { "Recorded duration must be between 1 second and 24 hours." }
                                }
                            } else if (draft.performedDurationMinutes.isBlank()) {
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
                    draft.programContext?.let {
                        database.completeProgramSession(it.enrollmentId, it.programSessionId, result.id, false, result.savedAt)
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
                syncCompetitionLinks()
            },
        )
    }

    /**
     * Returns the movement named [name] (any language, ignoring case and accents) or creates a user movement for it. The
     * new movement is available in [LibraryState.movements] immediately and persisted in `library_movements`
     * asynchronously; if storing fails it is removed again and [LibraryState.error] explains why. Null when the library
     * is not loaded yet or the name is not valid.
     */
    fun createMovement(
        name: String,
        kind: UserMovements.Kind,
    ): CatalogMovement? {
        val current = mutableState.value
        if (current.loading) return null
        UserMovements.findExisting(name, current.movements.values)?.let { return it }
        val created =
            try {
                UserMovements.create(name, kind, current.movements.keys)
            } catch (error: IllegalArgumentException) {
                mutableState.update { it.copy(error = error.message ?: error.javaClass.simpleName) }
                return null
            }
        val movement = MovementKnowledge.withLocalDetail(created)
        mutableState.update { it.copy(movements = it.movements + (movement.key to movement), error = null) }
        viewModelScope.launch {
            storageMutex.withLock {
                try {
                    withContext(Dispatchers.IO) {
                        database.library().insertMovements(listOf(LibraryMovementRow(created.key, LibraryJson.encodeToString(created))))
                    }
                    // A reload that finished before the insert replaced the movement map; keep the stored movement visible.
                    mutableState.update { it.copy(movements = it.movements + (movement.key to movement)) }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    mutableState.update {
                        it.copy(movements = it.movements - movement.key, error = error.message ?: error.javaClass.simpleName)
                    }
                }
            }
        }
        return movement
    }

    fun deleteResult(id: String) {
        val trackId = mutableState.value.results.firstOrNull { it.id == id }?.trackId
        write(
            {
                CompetitionAttemptStore(getApplication()).use { it.unlinkSavedResult(id) }
                database.runInTransaction {
                    dev.trainingplus.core.database.HealthJournal.suppressResultImport(database, id)
                    database.training().deleteResult(id)
                    database.programs().unlinkResult(id)
                    // A Quick Journal day saved as this result loses its canvas too, so it cannot silently re-save it.
                    database.journal().deleteForResult(id)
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
    ) = updatePreferences { it.update(key, value) }

    fun resetAppearance() = updatePreferences { it.resetAppearance() }

    private fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        viewModelScope.launch {
            storageMutex.withLock {
                try {
                    val preferences =
                        withContext(Dispatchers.IO) {
                            database.runInTransaction(
                                java.util.concurrent.Callable {
                                    val stored = database.settings().read()?.let(AppPreferences::decode) ?: mutableState.value.preferences
                                    val updated = transform(stored)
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
): String = dev.trainingplus.core.domain.ContentLocalization.searchText(workout, movements)
