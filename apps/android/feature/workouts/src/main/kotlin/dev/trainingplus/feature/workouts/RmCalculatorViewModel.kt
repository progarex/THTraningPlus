package dev.trainingplus.feature.workouts

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.domain.RmConfirmedLiftSet
import dev.trainingplus.core.domain.RmKnownMax
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

internal data class RmScreenState(
    val form: RmForm,
    val calculation: RmCalculation = RmCalculation(),
    val history: List<RmSavedEstimate> = emptyList(),
    val busy: Boolean = false,
    val storageError: Boolean = false,
    val saved: Boolean = false,
)

class RmCalculatorViewModel(
    application: Application,
    private val savedState: SavedStateHandle,
) : AndroidViewModel(application) {
    private val repository = RmHistoryRepository(application.noBackupFilesDir)
    private val io: CoroutineDispatcher = Dispatchers.IO
    private val restored = RmForm.restore(savedState["rm_form"])
    private val mutableState =
        MutableStateFlow(
            RmScreenState(
                form = restored,
                calculation = if (savedState.get<Boolean>("rm_calculated") == true) restored.calculate() else RmCalculation(),
                saved = savedState["rm_saved"] ?: false,
            ),
        )
    internal val state = mutableState.asStateFlow()

    init {
        val initialVersion = RmDataReset.version.value
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            RmDataReset.version.collect { version ->
                if (version != initialVersion) {
                    val form = RmForm()
                    savedState["rm_form"] = form.snapshot()
                    savedState["rm_calculated"] = false
                    savedState["rm_saved"] = false
                    mutableState.update { RmScreenState(form = form, busy = it.busy) }
                    if (!state.value.busy) historyOperation { repository.load() }
                }
            }
        }
        historyOperation { repository.load() }
    }

    internal fun edit(form: RmForm) {
        savedState["rm_form"] = form.snapshot()
        savedState["rm_calculated"] = false
        savedState["rm_saved"] = false
        mutableState.update { it.copy(form = form, calculation = RmCalculation(), saved = false) }
    }

    internal fun calculate() {
        val calculation = state.value.form.calculate()
        savedState["rm_calculated"] = calculation.result != null
        savedState["rm_saved"] = false
        mutableState.update { it.copy(calculation = calculation, saved = false) }
    }

    internal fun save() {
        val current = state.value
        val result = current.calculation.result ?: return
        if (current.saved || current.busy) return
        historyOperation {
            repository.save(result.estimate, result.unit).also {
                withContext(Dispatchers.Main) {
                    if (state.value.calculation.result == result) {
                        savedState["rm_saved"] = true
                        mutableState.update { value -> value.copy(saved = true) }
                    }
                }
            }
        }
    }

    internal fun delete(id: String) =
        historyOperation {
            repository.delete(id).also {
                withContext(Dispatchers.Main) {
                    savedState["rm_saved"] = false
                    mutableState.update { value -> value.copy(saved = false) }
                }
            }
        }

    internal fun clearHistory() =
        historyOperation {
            repository.clear()
            withContext(Dispatchers.Main) {
                savedState["rm_saved"] = false
                mutableState.update { it.copy(saved = false) }
            }
            emptyList()
        }

    internal fun retryHistory() = historyOperation { repository.load() }

    internal fun restore(entry: RmSavedEstimate) {
        val source = entry.estimate.source
        edit(
            RmForm(
                exercise = source.exercise.exercise,
                customExercise = source.exercise.customName,
                customOlympic = source.exercise.customOlympic,
                mode = if (source is RmKnownMax) RmMode.KNOWN_MAX else RmMode.SET,
                load = source.loadKg.toString(),
                loadKg = source.loadKg,
                reps = (source as? RmConfirmedLiftSet)?.repetitions?.toString().orEmpty(),
                date = source.performedOn.toString(),
                nearLimit = (source as? RmConfirmedLiftSet)?.nearLimit ?: false,
                method = entry.estimate.method,
            ).changeUnit(entry.unit),
        )
    }

    private fun historyOperation(operation: suspend () -> List<RmSavedEstimate>) {
        if (state.value.busy) return
        val version = RmDataReset.version.value
        mutableState.update { it.copy(busy = true, storageError = false) }
        viewModelScope.launch {
            try {
                val history = withContext(io) { operation() }
                if (version == RmDataReset.version.value) mutableState.update { it.copy(history = history) }
            } catch (_: IOException) {
                if (version == RmDataReset.version.value) mutableState.update { it.copy(storageError = true) }
            } catch (_: SecurityException) {
                if (version == RmDataReset.version.value) mutableState.update { it.copy(storageError = true) }
            } finally {
                if (version != RmDataReset.version.value) {
                    try {
                        withContext(io) { repository.load() }
                    } catch (_: IOException) {
                        mutableState.update { it.copy(storageError = true) }
                    } catch (_: SecurityException) {
                        mutableState.update { it.copy(storageError = true) }
                    }
                }
                mutableState.update { it.copy(busy = false) }
            }
        }
    }
}
