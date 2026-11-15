package dev.trainingplus.feature.workouts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.OneRmReference
import dev.trainingplus.core.domain.RoutineEquipment
import dev.trainingplus.core.domain.RoutineFocus
import dev.trainingplus.core.domain.RoutineGoal
import dev.trainingplus.core.domain.RoutineIntensity
import dev.trainingplus.core.domain.RoutinePlace
import dev.trainingplus.core.domain.RoutineStep
import dev.trainingplus.core.domain.RoutineSuggestion
import dev.trainingplus.core.domain.RoutineSuggestions
import dev.trainingplus.core.model.LibraryWorkout
import java.time.LocalDate

@Composable
internal fun RoutineSuggestionScreen(
    library: LibraryState,
    onSave: (LibraryWorkout) -> Unit,
    onLog: (LibraryWorkout) -> Unit,
    onPlans: () -> Unit,
    onBack: () -> Unit,
    onMaterial: () -> Unit = {},
) {
    val tools: TrainingToolsViewModel = viewModel()
    val toolsState by tools.state.collectAsStateWithLifecycle()
    val material = toolsState.data.profiles.firstOrNull { it.id == toolsState.data.activeProfile }
    val model: RoutineSuggestionViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(library.movements, library.workouts, library.preferences.language, material, toolsState.readable) {
        if (toolsState.readable) {
            model.bind(
                library.movements.keys,
                library.workouts.map { it.id }.toSet(),
                library.preferences.language,
                material,
            )
        }
    }
    val back = { if (!model.back()) onBack() }
    BackHandler(onBack = back)
    if (!toolsState.readable || toolsState.busy) {
        Column(Modifier.padding(20.dp)) {
            if (toolsState.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            toolsState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            OpenTrainingTextButton(onClick = tools::reload) { Text(stringResource(R.string.routine_retry)) }
            OpenTrainingTextButton(onClick = onBack) { Text(stringResource(R.string.routine_back)) }
        }
        return
    }
    val answers = state.answers
    val selected = state.suggestions.firstOrNull { it.workout.id == state.selected }
    val listState = rememberLazyListState()
    LaunchedEffect(state.step, state.selected) { listState.scrollToItem(0) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("routine-suggestion"),
        state = listState,
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.routine_title),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
                OpenTrainingTextButton(
                    onClick = back,
                    modifier = Modifier.testTag("routine-back"),
                ) { Text(stringResource(R.string.routine_back)) }
            }
            material?.let {
                Text(
                    "${appText(
                        library.preferences.language,
                        "My equipment",
                        "Mi material",
                        "El meu material",
                        "La mia attrezzatura",
                    )}: ${it.name}",
                )
                OpenTrainingTextButton(onClick = onMaterial) {
                    Text(appText(library.preferences.language, "Change profile", "Cambiar perfil", "Canvia perfil", "Cambia profilo"))
                }
            }
        }
        if (state.step != RoutineStep.RESULTS) {
            item(key = "progress") {
                val questions = model.steps().filterNot { it == RoutineStep.RESULTS }
                Text(stringResource(R.string.routine_progress, questions.indexOf(state.step) + 1, questions.size))
                Text(stringResource(stepTitle(state.step)), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            }
            when (state.step) {
                RoutineStep.GOAL ->
                    items(RoutineGoal.entries, key = { it.name }) { goal ->
                        RoutineOption(
                            goalName(goal),
                            answers.goal == goal,
                            "routine-goal-${goal.name}",
                        ) { model.edit { it.withGoal(goal) } }
                    }
                RoutineStep.FOCUS ->
                    items(RoutineFocus.entries, key = { it.name }) { focus ->
                        RoutineOption(
                            focusName(focus),
                            answers.focus == focus,
                            "routine-focus-${focus.name}",
                        ) { model.edit { it.withFocus(focus) } }
                    }
                RoutineStep.PLACE ->
                    items(RoutinePlace.entries, key = { it.name }) { place ->
                        RoutineOption(
                            placeName(place),
                            answers.place == place,
                            "routine-place-${place.name}",
                        ) { model.edit { it.withPlace(place) } }
                    }
                RoutineStep.EQUIPMENT -> {
                    items(RoutineSuggestions.equipmentOptions(answers), key = { it.name }) { equipment ->
                        RoutineOption(equipmentName(equipment), answers.equipment == equipment, "routine-equipment-${equipment.name}") {
                            model.edit { it.copy(equipment = equipment) }
                        }
                    }
                    item(key = "equipment-help") {
                        Text(stringResource(equipmentHelp(answers.equipment, answers.focus)), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                RoutineStep.DURATION -> {
                    item(key = "time-note") { Text(stringResource(R.string.routine_duration_help)) }
                    items(RoutineSuggestions.durations, key = { it }) { minutes ->
                        RoutineOption(
                            stringResource(R.string.routine_minutes, minutes),
                            answers.minutes == minutes,
                            "routine-duration-$minutes",
                        ) {
                            model.edit { it.copy(minutes = minutes) }
                        }
                    }
                }
                RoutineStep.INTENSITY -> {
                    items(RoutineIntensity.entries, key = { it.name }) { intensity ->
                        RoutineOption(intensityName(intensity), answers.intensity == intensity, "routine-intensity-${intensity.name}") {
                            model.edit { it.copy(intensity = intensity) }
                        }
                    }
                    item(key = "impact") {
                        Row(
                            Modifier.fillMaxWidth().toggleable(answers.avoidImpact, role = Role.Checkbox) {
                                    value ->
                                model.edit { it.copy(avoidImpact = value) }
                            }.testTag("routine-avoid-impact").padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = answers.avoidImpact, onCheckedChange = null)
                            Text(stringResource(R.string.routine_avoid_impact))
                        }
                        Text(stringResource(R.string.routine_intensity_help), style = MaterialTheme.typography.bodySmall)
                    }
                }
                RoutineStep.RESULTS -> Unit
            }
            item(key = "next") {
                OpenTrainingOutlinedButton(
                    onClick = model::next,
                    enabled = answers.answered(state.step),
                    modifier = Modifier.fillMaxWidth().testTag("routine-next"),
                ) { Text(stringResource(if (state.step == RoutineStep.INTENSITY) R.string.routine_find else R.string.routine_next)) }
            }
        } else {
            item(key = "summary") {
                Text(
                    stringResource(if (selected == null) R.string.routine_results else R.string.routine_detail),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    listOfNotNull(
                        answers.goal?.let { goalName(it) },
                        answers.focus?.let { focusName(it) },
                        answers.place?.let { placeName(it) },
                        answers.equipment?.let { equipmentName(it) },
                        answers.minutes?.let { stringResource(R.string.routine_up_to_minutes, it) },
                        answers.intensity?.let { intensityName(it) },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (selected == null) {
                items(state.suggestions, key = { it.workout.id }) { suggestion ->
                    RoutineCard(suggestion, { model.select(suggestion.workout.id) })
                }
            } else {
                item(key = "actions") {
                    val workout = selected.workout
                    val existing = library.workouts.any { it.id == workout.id }
                    Text(workout.name, style = MaterialTheme.typography.titleLarge)
                    Text(selected.summary, style = MaterialTheme.typography.titleSmall)
                    Text(workout.description.orEmpty())
                    Text(stringResource(R.string.routine_timing, selected.warmUpMinutes, selected.mainMinutes, selected.coolDownMinutes))
                    EquipmentFacts(workout)
                    if (answers.focus == RoutineFocus.UPPER && answers.equipment == RoutineEquipment.NONE) {
                        Text(stringResource(R.string.routine_upper_limit), style = MaterialTheme.typography.bodySmall)
                    }
                    OpenTrainingOutlinedButton(
                        onClick = { onSave(workout) },
                        enabled = !existing && !library.saving,
                        modifier = Modifier.fillMaxWidth().testTag("routine-save"),
                    ) {
                        Text(stringResource(if (existing) R.string.routine_saved else R.string.routine_save))
                    }
                    OpenTrainingOutlinedButton(
                        onClick = { onLog(workout) },
                        enabled = !library.saving,
                        modifier = Modifier.fillMaxWidth().testTag("routine-log"),
                    ) { Text(stringResource(R.string.routine_log)) }
                }
                if (selected.lifts.isNotEmpty()) {
                    item(key = "loads") {
                        RoutineLoads(selected.lifts, library, toolsState.data.maxes) { movement, kg ->
                            tools.update { data ->
                                data.copy(
                                    maxes =
                                        data.maxes.filterNot { it.movement == movement } +
                                            OneRmReference(movement, kg, LocalDate.now().toString()),
                                )
                            }
                        }
                    }
                }
                itemsIndexed(selected.workout.blocks, key = { index, _ -> "block-$index" }) { _, block ->
                    RoutineBlockCard(block, library)
                }
            }
            item(key = "review") {
                Text(stringResource(R.string.routine_safety), style = MaterialTheme.typography.bodySmall)
                OpenTrainingTextButton(onClick = model::restart, modifier = Modifier.testTag("routine-restart")) {
                    Text(stringResource(R.string.routine_restart))
                }
                OpenTrainingTextButton(
                    onClick = onPlans,
                    modifier = Modifier.testTag("routine-plans"),
                ) { Text(stringResource(R.string.routine_plans)) }
            }
        }
        state.error?.let { problem ->
            item(key = "error") {
                if (problem == dev.trainingplus.core.domain.RoutineProblem.INCOMPATIBLE && material != null) {
                    Text(
                        appText(
                            library.preferences.language,
                            "No complete match for this inventory. Review equipment or change the goal; " +
                                "missing equipment is never assumed.",
                            "No hay coincidencia completa con tu inventario. Revisa el material o cambia el objetivo; " +
                                "no se supone material faltante.",
                            "No hi ha coincidència completa amb l'inventari. Revisa material o objectiu; no es pressuposa material.",
                            "Nessuna corrispondenza completa. Controlla attrezzatura o obiettivo; " +
                                "gli attrezzi mancanti non vengono presunti.",
                        ),
                    )
                }
                Text(
                    stringResource(
                        if (problem == dev.trainingplus.core.domain.RoutineProblem.INVALID_DRAFT) {
                            R.string.routine_draft_error
                        } else {
                            R.string.routine_error
                        },
                    ),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error,
                )
                if (state.step == RoutineStep.RESULTS) {
                    OpenTrainingTextButton(
                        onClick = model::generate,
                    ) { Text(stringResource(R.string.routine_retry)) }
                }
            }
        }
        library.error?.let { error ->
            item(key = "storage-error") { Text(error, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun RoutineCard(
    suggestion: RoutineSuggestion,
    open: () -> Unit,
) {
    OpenTrainingCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(suggestion.workout.name, style = MaterialTheme.typography.titleMedium)
            Text(suggestion.summary)
            Text(
                stringResource(R.string.routine_timing, suggestion.warmUpMinutes, suggestion.mainMinutes, suggestion.coolDownMinutes),
                style = MaterialTheme.typography.bodySmall,
            )
            OpenTrainingTextButton(onClick = open, modifier = Modifier.testTag("routine-open-${suggestion.workout.id}")) {
                Text(stringResource(R.string.routine_view))
            }
        }
    }
}

@Composable
private fun RoutineOption(
    label: String,
    selected: Boolean,
    tag: String,
    choose: () -> Unit,
) {
    OpenTrainingCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = choose).testTag(tag).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Text(label, Modifier.padding(start = 8.dp))
        }
    }
}

private fun stepTitle(step: RoutineStep): Int =
    when (step) {
        RoutineStep.GOAL -> R.string.routine_question_goal
        RoutineStep.FOCUS -> R.string.routine_question_focus
        RoutineStep.PLACE -> R.string.routine_question_place
        RoutineStep.EQUIPMENT -> R.string.routine_question_equipment
        RoutineStep.DURATION -> R.string.routine_question_duration
        RoutineStep.INTENSITY -> R.string.routine_question_intensity
        RoutineStep.RESULTS -> R.string.routine_results
    }

@Composable
private fun goalName(goal: RoutineGoal): String =
    stringResource(
        when (goal) {
            RoutineGoal.CARDIO -> R.string.routine_cardio
            RoutineGoal.STRENGTH -> R.string.routine_strength
            RoutineGoal.MIXED -> R.string.routine_mixed
        },
    )

@Composable
private fun focusName(focus: RoutineFocus): String =
    stringResource(
        when (focus) {
            RoutineFocus.UPPER -> R.string.routine_upper
            RoutineFocus.LOWER -> R.string.routine_lower
            RoutineFocus.FULL -> R.string.routine_full
        },
    )

@Composable
private fun placeName(place: RoutinePlace): String =
    stringResource(if (place == RoutinePlace.INDOOR) R.string.routine_indoor else R.string.routine_outdoor)

@Composable
private fun intensityName(intensity: RoutineIntensity): String =
    stringResource(
        when (intensity) {
            RoutineIntensity.EASY -> R.string.routine_easy
            RoutineIntensity.MODERATE -> R.string.routine_moderate
            RoutineIntensity.CHALLENGING -> R.string.routine_challenging
        },
    )

@Composable
internal fun equipmentName(equipment: RoutineEquipment): String =
    stringResource(
        when (equipment) {
            RoutineEquipment.NONE -> R.string.routine_none
            RoutineEquipment.STATIONARY_BIKE -> R.string.routine_stationary_bike
            RoutineEquipment.ROWER -> R.string.routine_rower
            RoutineEquipment.TREADMILL -> R.string.routine_treadmill
            RoutineEquipment.BICYCLE -> R.string.routine_bicycle
            RoutineEquipment.DUMBBELLS -> R.string.routine_dumbbells
            RoutineEquipment.BARBELL -> R.string.routine_barbell
            RoutineEquipment.GYM_MACHINES -> R.string.routine_gym
            RoutineEquipment.PULL_UP_BAR -> R.string.routine_pull_up_bar
        },
    )

private fun equipmentHelp(
    equipment: RoutineEquipment?,
    focus: RoutineFocus?,
): Int =
    when (equipment) {
        RoutineEquipment.GYM_MACHINES ->
            when (focus) {
                RoutineFocus.UPPER -> R.string.routine_gym_upper
                RoutineFocus.LOWER -> R.string.routine_gym_lower
                else -> R.string.routine_gym_full
            }
        RoutineEquipment.DUMBBELLS -> R.string.routine_dumbbells_help
        RoutineEquipment.BARBELL -> R.string.routine_barbell_help
        RoutineEquipment.PULL_UP_BAR -> R.string.routine_bar_help
        else -> R.string.routine_equipment_help
    }
