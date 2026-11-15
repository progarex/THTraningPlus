package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.RmCalculator
import dev.trainingplus.core.domain.RmExercise
import dev.trainingplus.core.domain.RmExerciseVariant
import java.text.NumberFormat

@Composable
fun RmCalculatorScreen(onBack: () -> Unit) {
    val model: RmCalculatorViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    RmCalculatorContent(
        state, onBack, model::edit, model::calculate, model::save,
        model::restore, model::delete, model::clearHistory, model::retryHistory,
    )
}

@Composable
internal fun RmCalculatorContent(
    state: RmScreenState,
    onBack: () -> Unit,
    edit: (RmForm) -> Unit,
    calculate: () -> Unit,
    save: () -> Unit,
    restore: (RmSavedEstimate) -> Unit,
    delete: (String) -> Unit,
    clear: () -> Unit,
    retry: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val numbers =
        remember(locale) {
            NumberFormat.getNumberInstance(locale).apply {
                maximumFractionDigits = 1
                isGroupingUsed = false
            }
        }
    var help by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    var clearRequested by rememberSaveable { mutableStateOf(false) }
    val form = state.form
    val errors = state.calculation.errors
    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding().testTag("rm-calculator"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.rm_title),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                OpenTrainingTextButton(onClick = onBack, modifier = Modifier.testTag("rm-back")) { Text(stringResource(R.string.rm_back)) }
            }
        }
        item(key = "source") {
            RmSection(stringResource(R.string.rm_simple_source)) {
                RmChoice(form.exercise, RmExercise.entries, "rm-exercise", { exerciseName(it) }) { edit(form.selectExercise(it)) }
                if (form.exercise == RmExercise.OTHER) {
                    RmTextField(
                        form.customExercise,
                        stringResource(R.string.rm_custom_exercise),
                        "rm-custom-exercise",
                        errors[RmField.EXERCISE],
                        KeyboardType.Text,
                    ) {
                        edit(form.copy(customExercise = it.take(80)))
                    }
                }
                RmChoice(form.mode, RmMode.entries, "rm-mode", {
                    stringResource(if (it == RmMode.KNOWN_MAX) R.string.rm_mode_known else R.string.rm_simple_set)
                }) { edit(form.copy(mode = it)) }
                RmTextField(form.load, stringResource(R.string.rm_load, form.unit.symbol), "rm-load", errors[RmField.LOAD]) {
                    edit(form.copy(load = it, loadKg = RmCalculator.parseDecimal(it)?.let(form.unit::toKg)))
                }
                if (form.mode == RmMode.SET) {
                    RmTextField(form.reps, stringResource(R.string.rm_reps), "rm-reps", errors[RmField.REPS], KeyboardType.Number) {
                        edit(form.copy(reps = it))
                    }
                    Text(stringResource(R.string.rm_simple_reps_help), style = MaterialTheme.typography.bodySmall)
                }
                OpenTrainingOutlinedButton(onClick = calculate, modifier = Modifier.fillMaxWidth().testTag("rm-calculate")) {
                    Text(stringResource(R.string.rm_calculate))
                }
                if (errors.isNotEmpty()) {
                    Text(
                        stringResource(R.string.rm_simple_errors),
                        Modifier.semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        state.calculation.result?.let { result ->
            item(key = "maximum") {
                RmSection(stringResource(if (result.estimate.isKnownMax) R.string.rm_known_result else R.string.rm_estimated_result)) {
                    Text(
                        stringResource(
                            R.string.rm_weight_value,
                            weight(numbers, result.unit.fromKg(result.estimate.maximumKg)),
                            result.unit.symbol,
                        ),
                        Modifier.testTag("rm-maximum").semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(stringResource(R.string.rm_simple_warning), style = MaterialTheme.typography.bodySmall)
                    if (result.estimate.source.exercise.olympic) {
                        Text(stringResource(R.string.rm_olympic_warning), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item(key = "repetition-table") {
                RmTable(stringResource(R.string.rm_simple_rep_table), result.repetitionRows, result, numbers, false)
            }
            item(key = "percentage-table") {
                RmTable(stringResource(R.string.rm_table_percentages), result.percentageRows, result, numbers, true)
            }
            item(key = "save") {
                OpenTrainingTextButton(onClick = save, enabled = !state.busy && !state.saved, modifier = Modifier.testTag("rm-save")) {
                    Text(stringResource(if (state.saved) R.string.rm_saved else R.string.rm_save))
                }
            }
        }
        item(key = "secondary") {
            OpenTrainingTextButton(onClick = { help = !help }) { Text(stringResource(R.string.rm_help)) }
            if (help) {
                Text(stringResource(R.string.rm_simple_formula), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.rm_safety), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.rm_privacy), style = MaterialTheme.typography.bodySmall)
            }
            OpenTrainingTextButton(onClick = {
                history = !history
            }, modifier = Modifier.testTag("rm-history")) { Text(stringResource(R.string.rm_history)) }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().testTag("rm-history-busy"))
            if (state.storageError) {
                Text(stringResource(R.string.rm_storage_error), color = MaterialTheme.colorScheme.error)
                OpenTrainingTextButton(onClick = retry, enabled = !state.busy) { Text(stringResource(R.string.rm_retry)) }
            }
            if (history && state.history.isEmpty() && !state.busy) Text(stringResource(R.string.rm_history_empty))
            if (history && (state.history.isNotEmpty() || state.storageError)) {
                OpenTrainingTextButton(
                    onClick = { clearRequested = true },
                    enabled = !state.busy,
                    modifier = Modifier.testTag("rm-clear-history"),
                ) {
                    Text(stringResource(R.string.rm_clear_history))
                }
            }
        }
        items(if (history) state.history else emptyList(), key = { it.id }, contentType = { "saved-estimate" }) { entry ->
            RmSection(variantName(entry.estimate.source.exercise)) {
                Text(
                    stringResource(if (entry.estimate.isKnownMax) R.string.rm_known_result else R.string.rm_estimated_result) + ": " +
                        stringResource(
                            R.string.rm_weight_value,
                            weight(numbers, entry.unit.fromKg(entry.estimate.maximumKg)),
                            entry.unit.symbol,
                        ),
                )
                Row {
                    OpenTrainingTextButton(
                        onClick = { restore(entry) },
                        enabled = !state.busy,
                    ) { Text(stringResource(R.string.rm_restore)) }
                    OpenTrainingTextButton(
                        onClick = { delete(entry.id) },
                        enabled = !state.busy,
                    ) { Text(stringResource(R.string.rm_delete)) }
                }
            }
        }
    }
    if (clearRequested) {
        AlertDialog(
            onDismissRequest = { clearRequested = false },
            title = { Text(stringResource(R.string.rm_clear_history)) },
            text = { Text(stringResource(R.string.rm_clear_history_confirm)) },
            confirmButton = {
                OpenTrainingTextButton(onClick = {
                    clearRequested = false
                    clear()
                }) { Text(stringResource(R.string.rm_delete)) }
            },
            dismissButton = { OpenTrainingTextButton(onClick = { clearRequested = false }) { Text(stringResource(R.string.rm_cancel)) } },
        )
    }
}

@Composable
private fun RmTable(
    title: String,
    rows: List<RmTargetRow>,
    result: RmResult,
    numbers: NumberFormat,
    percentages: Boolean,
) {
    RmSection(title) {
        Text(
            stringResource(if (percentages) R.string.rm_simple_percent_help else R.string.rm_simple_table_help),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.fillMaxWidth()) {
            Text(stringResource(if (percentages) R.string.rm_simple_percent_header else R.string.rm_simple_rep_header), Modifier.weight(1f))
            Text(stringResource(R.string.rm_load, result.unit.symbol))
        }
        rows.forEach { row ->
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().testTag(if (percentages) "rm-percent-${row.target}" else "rm-repetition-${row.target}")
                    .semantics(mergeDescendants = true) {}.padding(vertical = 6.dp),
            ) {
                Text(if (percentages) "${row.target} %" else "${row.target}RM", Modifier.weight(1f))
                Text(stringResource(R.string.rm_weight_value, weight(numbers, result.unit.fromKg(row.weightKg)), result.unit.symbol))
            }
        }
    }
}

@Composable
private fun RmSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    OpenTrainingCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun RmTextField(
    value: String,
    label: String,
    tag: String,
    error: RmError? = null,
    keyboard: KeyboardType = KeyboardType.Decimal,
    change: (String) -> Unit,
) {
    val message =
        error?.let {
            stringResource(
                when (it) {
                    RmError.EXERCISE -> R.string.rm_error_exercise
                    RmError.LOAD -> R.string.rm_error_load
                    RmError.REPS -> R.string.rm_error_reps
                    RmError.SINGLE -> R.string.rm_error_single
                },
            )
        }
    OutlinedTextField(
        value = value,
        onValueChange = { change(it.take(200)) },
        label = { Text(label) },
        isError = message != null,
        singleLine = true,
        supportingText = message?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().testTag(tag).semantics { if (message != null) error(message) },
    )
}

@Composable
private fun <T> RmChoice(
    selected: T,
    options: List<T>,
    tag: String,
    name: @Composable (T) -> String,
    choose: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OpenTrainingOutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().testTag(tag)) { Text(name(selected)) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { value ->
                DropdownMenuItem(text = { Text(name(value)) }, onClick = {
                    expanded = false
                    choose(value)
                })
            }
        }
    }
}

@Composable
private fun variantName(variant: RmExerciseVariant): String =
    if (variant.exercise == RmExercise.OTHER) variant.customName else exerciseName(variant.exercise)

private fun weight(
    numbers: NumberFormat,
    value: Double,
): String = if (value > 0 && value < 0.1) value.toString() else numbers.format(value)

@Composable
private fun exerciseName(exercise: RmExercise): String =
    stringResource(
        when (exercise) {
            RmExercise.BACK_SQUAT -> R.string.rm_exercise_back_squat
            RmExercise.FRONT_SQUAT -> R.string.rm_exercise_front_squat
            RmExercise.BENCH_PRESS -> R.string.rm_exercise_bench
            RmExercise.DEADLIFT -> R.string.rm_exercise_deadlift
            RmExercise.STRICT_PRESS -> R.string.rm_exercise_press
            RmExercise.SNATCH -> R.string.rm_exercise_snatch
            RmExercise.POWER_SNATCH -> R.string.rm_exercise_power_snatch
            RmExercise.SQUAT_CLEAN -> R.string.rm_exercise_squat_clean
            RmExercise.POWER_CLEAN -> R.string.rm_exercise_power_clean
            RmExercise.SPLIT_JERK -> R.string.rm_exercise_split_jerk
            RmExercise.POWER_JERK -> R.string.rm_exercise_power_jerk
            RmExercise.OTHER -> R.string.rm_exercise_other
        },
    )
