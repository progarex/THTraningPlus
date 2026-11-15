package dev.trainingplus.feature.workouts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.domain.RoutineAnswers
import dev.trainingplus.core.domain.RoutineCatalog
import dev.trainingplus.core.domain.RoutineProblem
import dev.trainingplus.core.domain.RoutineStep
import dev.trainingplus.core.domain.RoutineSuggestion
import dev.trainingplus.core.domain.RoutineSuggestionException
import dev.trainingplus.core.domain.RoutineSuggestions
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.LibraryJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString

internal data class RoutineUiState(
    val answers: RoutineAnswers = RoutineAnswers(),
    val step: RoutineStep = RoutineStep.GOAL,
    val suggestions: List<RoutineSuggestion> = emptyList(),
    val selected: String? = null,
    val busy: Boolean = false,
    val error: RoutineProblem? = null,
)

class RoutineSuggestionViewModel(private val saved: SavedStateHandle) : ViewModel() {
    private val mutable = MutableStateFlow(restore())
    internal val state = mutable.asStateFlow()
    private var keys: Set<String> = emptySet()
    private var available: Set<String> = emptySet()
    private var language = AppLanguage.ENGLISH
    private var job: Job? = null
    private var material: dev.trainingplus.core.domain.MaterialProfile? = null

    internal fun steps(): List<RoutineStep> =
        RoutineSuggestions.steps(state.value.answers.goal).filter {
            material == null || it !in setOf(RoutineStep.PLACE, RoutineStep.EQUIPMENT)
        }

    private fun restore(): RoutineUiState =
        try {
            val answers = saved.get<String>("routine-answers")?.let { LibraryJson.decodeFromString<RoutineAnswers>(it) } ?: RoutineAnswers()
            val step = saved.get<String>("routine-step")?.let(RoutineStep::valueOf) ?: RoutineStep.GOAL
            if (step !in RoutineSuggestions.steps(answers.goal)) throw RoutineSuggestionException(RoutineProblem.INVALID_DRAFT)
            RoutineUiState(answers = answers, step = step, selected = saved["routine-selected"])
        } catch (_: SerializationException) {
            RoutineUiState(error = RoutineProblem.INVALID_DRAFT)
        } catch (_: IllegalArgumentException) {
            RoutineUiState(error = RoutineProblem.INVALID_DRAFT)
        }

    internal fun bind(
        movements: Set<String>,
        workouts: Set<String>,
        locale: AppLanguage,
        inventory: dev.trainingplus.core.domain.MaterialProfile? = null,
    ) {
        if (movements == keys && workouts == available && locale == language && inventory == material) return
        val inventoryJson = inventory?.let { LibraryJson.encodeToString(it) }
        val inventoryChanged = saved.get<String>("routine-inventory") != inventoryJson
        saved["routine-inventory"] = inventoryJson
        material = inventory
        keys = movements
        available = workouts
        language = locale
        if (inventoryChanged) {
            edit { it.copy(place = inventory?.place, equipment = null) }
            move(RoutineStep.GOAL)
        }
        if (state.value.step !in steps()) move(RoutineStep.GOAL)
        if (state.value.step == RoutineStep.RESULTS) generate()
    }

    internal fun edit(transform: (RoutineAnswers) -> RoutineAnswers) {
        job?.cancel()
        val edited = transform(state.value.answers)
        val answers = material?.let { edited.copy(place = it.place, equipment = null) } ?: edited
        saved["routine-answers"] = LibraryJson.encodeToString(answers)
        saved["routine-step"] = state.value.step.name
        saved["routine-selected"] = null
        mutable.update { it.copy(answers = answers, suggestions = emptyList(), selected = null, busy = false, error = null) }
    }

    internal fun next() {
        val current = state.value
        if (!current.answers.answered(current.step)) {
            mutable.update { it.copy(error = RoutineProblem.INCOMPLETE) }
            return
        }
        val steps = steps()
        move(steps[steps.indexOf(current.step) + 1])
        if (state.value.step == RoutineStep.RESULTS) generate()
    }

    internal fun back(): Boolean {
        if (state.value.selected != null) {
            select(null)
            return true
        }
        val steps = steps()
        val index = steps.indexOf(state.value.step)
        if (index <= 0) return false
        move(steps[index - 1])
        return true
    }

    internal fun select(id: String?) {
        saved["routine-selected"] = id
        mutable.update { it.copy(selected = id) }
    }

    internal fun restart() {
        job?.cancel()
        val answers = RoutineAnswers(place = material?.place)
        saved["routine-answers"] = LibraryJson.encodeToString(answers)
        saved["routine-step"] = RoutineStep.GOAL.name
        saved["routine-selected"] = null
        mutable.value = RoutineUiState(answers = answers)
    }

    private fun move(step: RoutineStep) {
        job?.cancel()
        saved["routine-step"] = step.name
        saved["routine-selected"] = null
        mutable.update { it.copy(step = step, selected = null, busy = false, error = null) }
    }

    internal fun generate() {
        job?.cancel()
        val answers = state.value.answers
        val movementKeys = keys
        val workoutIds = available
        val locale = language
        val profile = material
        mutable.update { it.copy(busy = true, error = null) }
        job =
            viewModelScope.launch {
                try {
                    val suggestions =
                        withContext(Dispatchers.Default) {
                            val variants =
                                if (profile == null) {
                                    listOf(answers)
                                } else {
                                    RoutineSuggestions.equipmentOptions(answers).map { answers.copy(equipment = it) }
                                }
                            val candidates =
                                variants.flatMap { variant ->
                                    RoutineCatalog.recommendations(variant, workoutIds, locale) +
                                        RoutineSuggestions.generate(variant, movementKeys, locale)
                                }.filter { profile == null || dev.trainingplus.core.domain.MaterialRules.fits(it.workout, profile) }
                                    .distinctBy { it.workout.id }.take(3)
                            if (candidates.isEmpty()) throw RoutineSuggestionException(RoutineProblem.INCOMPATIBLE)
                            candidates
                        }
                    mutable.update { it.copy(suggestions = suggestions, busy = false) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: RoutineSuggestionException) {
                    mutable.update { it.copy(busy = false, suggestions = emptyList(), error = e.problem) }
                }
            }
    }
}
