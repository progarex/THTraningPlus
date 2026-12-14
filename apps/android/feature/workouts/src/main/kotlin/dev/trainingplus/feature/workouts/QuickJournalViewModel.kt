package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.JournalDayRow
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.domain.EnergyEstimates
import dev.trainingplus.core.domain.JournalBuild
import dev.trainingplus.core.domain.JournalError
import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.JournalDay
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.TrainingResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

data class QuickJournalState(
    val date: String,
    val day: JournalDay = JournalDay(date),
    val loading: Boolean = true,
    val saving: Boolean = false,
    /** Keyed by [dev.trainingplus.core.model.JournalBlock.id]. */
    val errors: Map<String, JournalError> = emptyMap(),
    val dayError: JournalError? = null,
    /** Number of unchecked sets with data while asking whether to mark them done; null when not asking. */
    val pendingPrompt: Int? = null,
    /** One-shot: the day was just saved; cleared with [QuickJournalEvent.ConsumeSaved]. */
    val saved: Boolean = false,
    val storageError: String? = null,
) {
    val saveLabel: JournalSaveLabel get() = QuickJournalEditor.saveLabel(day)
}

/**
 * Quick Journal canvas (MVVM/UDF): edits arrive through [onEvent]; the canvas autosaves to `journal_days` with a short
 * debounce, and [QuickJournalEvent.Save] writes one ordinary [TrainingResult] per day (re-saving updates it in place).
 * Profile, movements and results come from the library through [bind].
 */
class QuickJournalViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    private val io: CoroutineDispatcher = Dispatchers.IO
    private val writes = Mutex()
    internal var today: () -> LocalDate = LocalDate::now
    private var library: LibraryState? = null
    private var workoutName: (String) -> String = { "Quick Journal · $it" }
    private val created = mutableMapOf<String, CatalogMovement>()
    private var started = false
    private var loadJob: Job? = null
    private var autosaveJob: Job? = null

    @Volatile private var pendingWrite: JournalDay? = null

    private val restoredDate = savedState.get<String>(DATE) ?: LocalDate.now().toString()
    private val mutableState = MutableStateFlow(QuickJournalState(date = restoredDate))
    val state: StateFlow<QuickJournalState> = mutableState.asStateFlow()

    /**
     * Supplies library data and the localized result name ("Quick Journal · <date>"). Once the library has loaded, a new
     * [session] (one per opening of the screen) or a new [initialDate] opens that date, or today; otherwise the date
     * restored after recreation stays.
     */
    fun bind(
        library: LibraryState,
        initialDate: String? = null,
        session: String? = null,
        workoutName: (String) -> String = this.workoutName,
    ) {
        this.library = library
        this.workoutName = workoutName
        if (library.loading) return
        val newSession = session != null && savedState.get<String>(SESSION) != session
        val newInitial = initialDate != null && savedState.get<String>(INITIAL) != initialDate
        if (started && !newSession && !newInitial) return
        started = true
        session?.let { savedState[SESSION] = it }
        initialDate?.let { savedState[INITIAL] = it }
        val requested = if (newSession || newInitial) initialDate else savedState.get<String>(DATE)
        val date = requested?.let { QuickJournalEditor.selectableDate(it, today()) } ?: today()
        load(date.toString(), force = true)
    }

    fun onEvent(event: QuickJournalEvent) {
        when (event) {
            is QuickJournalEvent.SelectDate -> QuickJournalEditor.selectableDate(event.date, today())?.let { load(it.toString()) }
            QuickJournalEvent.PreviousDay -> shift(-1)
            QuickJournalEvent.NextDay -> shift(1)
            is QuickJournalEvent.Save -> save(event.markPendingDone)
            QuickJournalEvent.DismissPrompt -> mutableState.update { it.copy(pendingPrompt = null) }
            QuickJournalEvent.ConsumeSaved -> mutableState.update { it.copy(saved = false) }
            else -> edit(event)
        }
    }

    private fun shift(days: Long) {
        val current = runCatching { LocalDate.parse(state.value.date) }.getOrNull() ?: today()
        val target = current.plusDays(days)
        if (!target.isAfter(today())) load(target.toString())
    }

    private fun movements(): Map<String, CatalogMovement> = library?.movements.orEmpty() + created

    private fun edit(event: QuickJournalEvent) {
        val current = state.value
        if (current.loading) return
        (event as? QuickJournalEvent.SelectMovement)?.movement?.let { created[it.key] = it }
        val edited = QuickJournalEditor.edit(current.day, event, movements()) ?: return
        if (edited == current.day) return
        val day = edited.copy(unsavedChanges = true)
        val touched = QuickJournalEditor.blockId(event)
        mutableState.update {
            it.copy(day = day, errors = if (touched == null) it.errors else it.errors - touched, dayError = null, saved = false)
        }
        scheduleAutosave(day)
    }

    private fun load(
        date: String,
        force: Boolean = false,
    ) {
        if (!force && date == state.value.date && !state.value.loading) return
        // The pending canvas is written by the load itself, before reading, so a reload never sees a stale row.
        autosaveJob?.cancel()
        loadJob?.cancel()
        savedState[DATE] = date
        val snapshot = library
        mutableState.update {
            QuickJournalState(date = date, day = JournalDay(date, pounds = snapshot.pounds()), saving = it.saving)
        }
        loadJob =
            viewModelScope.launch {
                val pending = pendingWrite
                var failure: String? = null
                val loaded =
                    try {
                        withContext(io) {
                            writes.withLock {
                                if (pending != null) {
                                    try {
                                        writeCanvas(pending)
                                    } catch (error: Exception) {
                                        failure = error.message ?: error.javaClass.simpleName
                                    }
                                }
                                read(date, snapshot)
                            }
                        }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        failure = error.message ?: error.javaClass.simpleName
                        JournalDay(date, pounds = snapshot.pounds())
                    }
                if (pending != null && failure == null && pendingWrite == pending) pendingWrite = null
                mutableState.update {
                    if (it.date == date) it.copy(day = loaded, loading = false, storageError = failure) else it
                }
            }
    }

    /** Journal row first; else the saved result for the date; else an empty day in the preferred unit. */
    private fun read(
        date: String,
        snapshot: LibraryState?,
    ): JournalDay {
        database.journal().day(date)?.let { row ->
            return LibraryJson.decodeFromString<JournalDay>(row.payload).copy(date = date)
        }
        val saved = snapshot?.results?.firstOrNull { it.id == QuickJournal.resultId(date) }
        return saved?.let { QuickJournal.fromResult(it, snapshot.pounds()) } ?: JournalDay(date, pounds = snapshot.pounds())
    }

    private fun LibraryState?.pounds(): Boolean = this?.preferences?.unit == "lb"

    private fun scheduleAutosave(day: JournalDay) {
        pendingWrite = day
        autosaveJob?.cancel()
        autosaveJob =
            viewModelScope.launch {
                delay(AUTOSAVE_DELAY_MS)
                persist(day)
            }
    }

    private suspend fun persist(day: JournalDay) {
        try {
            withContext(io) { writes.withLock { writeCanvas(day) } }
            if (pendingWrite == day) pendingWrite = null
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            mutableState.update { it.copy(storageError = error.message ?: error.javaClass.simpleName) }
        }
    }

    private fun writeCanvas(day: JournalDay) {
        if (QuickJournalEditor.isBlank(day)) {
            database.journal().delete(day.date)
        } else {
            database.journal().upsert(JournalDayRow(day.date, LibraryJson.encodeToString(day), System.currentTimeMillis(), day.resultId))
        }
    }

    private fun save(markPendingDone: Boolean?) {
        val current = state.value
        if (current.loading || current.saving) return
        val snapshot = library ?: return
        val profile = snapshot.profile
        if (profile == null) {
            mutableState.update { it.copy(pendingPrompt = null, storageError = "No local profile.") }
            return
        }
        val pending = QuickJournal.pendingSets(current.day)
        if (pending > 0 && markPendingDone == null) {
            mutableState.update { it.copy(pendingPrompt = pending) }
            return
        }
        val day = current.day
        val name = workoutName(day.date)
        val movements = movements()
        autosaveJob?.cancel()
        mutableState.update { it.copy(saving = true, pendingPrompt = null, storageError = null) }
        viewModelScope.launch {
            try {
                val outcome = withContext(io) { writes.withLock { write(day, profile, movements, name, markPendingDone == true) } }
                if (outcome.result == null) {
                    mutableState.update {
                        if (it.date == day.date) it.copy(errors = outcome.errors, dayError = outcome.dayError) else it
                    }
                    if (pendingWrite != null) scheduleAutosave(state.value.day)
                } else {
                    saved(day, markPendingDone == true)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                mutableState.update { it.copy(storageError = error.message ?: error.javaClass.simpleName) }
                if (pendingWrite != null) scheduleAutosave(state.value.day)
            } finally {
                mutableState.update { it.copy(saving = false) }
            }
        }
    }

    private fun saved(
        day: JournalDay,
        marked: Boolean,
    ) {
        val id = QuickJournal.resultId(day.date)
        val savedDay = stored(day, marked)
        var changedMeanwhile: JournalDay? = null
        mutableState.update {
            when {
                it.date != day.date -> it
                it.day == day -> it.copy(day = savedDay, errors = emptyMap(), dayError = null, saved = true)
                else ->
                    it.copy(day = it.day.copy(resultId = id), errors = emptyMap(), dayError = null, saved = true).also { next ->
                        changedMeanwhile = next.day
                    }
            }
        }
        if (pendingWrite == day) pendingWrite = null
        changedMeanwhile?.let(::scheduleAutosave)
    }

    private fun stored(
        day: JournalDay,
        marked: Boolean,
    ): JournalDay =
        (if (marked) QuickJournalEditor.markPendingDone(day) else day).copy(
            resultId = QuickJournal.resultId(day.date),
            unsavedChanges = false,
        )

    /** Builds and stores the day's result and canvas in one transaction; returns the build (errors when invalid). */
    private fun write(
        day: JournalDay,
        profile: LocalProfile,
        movements: Map<String, CatalogMovement>,
        name: String,
        markPendingDone: Boolean,
    ): JournalBuild {
        val id = QuickJournal.resultId(day.date)
        val training = database.training()
        val existing = training.results().firstOrNull { it.id == id }
        val previous = existing?.let { runCatching { LibraryJson.decodeFromString<TrainingResult>(it.payload) }.getOrNull() }
        val now = System.currentTimeMillis()
        val build = QuickJournal.build(day, profile, movements, name, existing?.savedAt ?: now, markPendingDone, today())
        val result = build.result ?: return build
        val zoned = result.copy(zoneId = previous?.zoneId ?: ZoneId.systemDefault().id)
        val frozen = zoned.copy(energyEstimate = EnergyEstimates.forResult(zoned))
        val payload = LibraryJson.encodeToString(frozen)
        val canvas = stored(day, markPendingDone)
        database.runInTransaction {
            if (existing != null) {
                training.updateResultPayload(id, payload)
            } else {
                training.insertResult(TrainingResultRow(id, frozen.savedAt, payload))
            }
            SessionIndex.rebuild(database)
            database.journal().upsert(JournalDayRow(day.date, LibraryJson.encodeToString(canvas), now, id))
        }
        return build.copy(result = frozen)
    }

    override fun onCleared() {
        autosaveJob?.cancel()
        val day = pendingWrite
        // viewModelScope is already cancelled: flush the last canvas and close on a short-lived scope.
        CoroutineScope(SupervisorJob() + io).launch {
            writes.withLock {
                try {
                    day?.let(::writeCanvas)
                } finally {
                    database.close()
                }
            }
        }
    }

    private companion object {
        const val DATE = "journal_date"
        const val INITIAL = "journal_initial_date"
        const val SESSION = "journal_session"
        const val AUTOSAVE_DELAY_MS = 400L
    }
}
