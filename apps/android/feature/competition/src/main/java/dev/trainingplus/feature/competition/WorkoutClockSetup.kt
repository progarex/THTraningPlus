package dev.trainingplus.feature.competition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.WorkoutClock
import dev.trainingplus.core.domain.WorkoutClockConfig
import dev.trainingplus.core.domain.WorkoutClockMode

private fun say(
    spanish: Boolean,
    english: String,
    spanishText: String,
) = if (spanish) spanishText else english

fun WorkoutClockMode.label(spanish: Boolean): String =
    when (this) {
        WorkoutClockMode.COUNT_UP -> say(spanish, "Count up", "Ascendente")
        WorkoutClockMode.COUNT_DOWN -> say(spanish, "Countdown", "Cuenta regresiva")
        WorkoutClockMode.TABATA -> "Tabata"
        WorkoutClockMode.INTERVALS -> say(spanish, "Work / rest", "Trabajo / descanso")
        WorkoutClockMode.EMOM -> "EMOM"
    }

/** Time-digit entry (e.g. "130" = 01:30); blank or all zeros means 0 s. */
fun clockSeconds(digits: String): Int? =
    if (digits.isNotEmpty() && digits.all { it == '0' }) 0 else runCatching { ScoreRules.time(digits).toInt() }.getOrNull()

fun clockDigits(seconds: Int): String = if (seconds <= 0) "0" else ScoreRules.timeDigits(seconds.toLong())

/** Editable state shared by the full-screen workout timer and the competition "Configure timer" panel. */
class WorkoutClockSetupState(
    mode: WorkoutClockMode,
    work: String,
    rest: String,
    rounds: String,
    prepare: String,
    sound: Boolean,
) {
    var mode by mutableStateOf(mode)
    var work by mutableStateOf(work)
    var rest by mutableStateOf(rest)
    var rounds by mutableStateOf(rounds)
    var prepare by mutableStateOf(prepare)
    var sound by mutableStateOf(sound)

    val interval get() = mode in setOf(WorkoutClockMode.TABATA, WorkoutClockMode.INTERVALS, WorkoutClockMode.EMOM)
    val withRest get() = mode == WorkoutClockMode.TABATA || mode == WorkoutClockMode.INTERVALS

    fun select(option: WorkoutClockMode) {
        val preset = WorkoutClock.preset(option)
        mode = option
        work = clockDigits(preset.workSeconds)
        rest = clockDigits(preset.restSeconds)
        rounds = preset.rounds.toString()
    }

    /** Null while any field is invalid. */
    fun config(): WorkoutClockConfig? {
        val workSeconds = clockSeconds(work)?.takeIf { it in 1..5999 } ?: return null
        val restSeconds = if (withRest) clockSeconds(rest)?.takeIf { it in 0..5999 } ?: return null else 0
        val roundCount = if (interval) rounds.toIntOrNull()?.takeIf { it in 1..999 } ?: return null else 1
        val prepareSeconds = prepare.toIntOrNull()?.takeIf { it in 0..120 } ?: return null
        return WorkoutClockConfig(mode, workSeconds, restSeconds, roundCount, prepareSeconds)
    }

    fun load(config: WorkoutClockConfig) {
        mode = config.mode
        work = clockDigits(config.workSeconds)
        rest = clockDigits(config.restSeconds)
        rounds = config.rounds.toString()
        prepare = config.prepareSeconds.toString()
    }

    companion object {
        val Saver: Saver<WorkoutClockSetupState, Any> =
            listSaver(
                save = { listOf(it.mode.name, it.work, it.rest, it.rounds, it.prepare, it.sound.toString()) },
                restore = {
                    WorkoutClockSetupState(
                        WorkoutClockMode.valueOf(it[0]),
                        it[1],
                        it[2],
                        it[3],
                        it[4],
                        it[5].toBoolean(),
                    )
                },
            )
    }
}

val DefaultClockSetup = WorkoutClockConfig(WorkoutClockMode.COUNT_DOWN, 600)

@Composable
fun rememberWorkoutClockSetupState(
    initial: WorkoutClockConfig = DefaultClockSetup,
    initialSound: Boolean = true,
) = rememberSaveable(saver = WorkoutClockSetupState.Saver) {
    WorkoutClockSetupState(
        initial.mode,
        clockDigits(initial.workSeconds),
        clockDigits(initial.restSeconds),
        initial.rounds.toString(),
        initial.prepareSeconds.toString(),
        initialSound,
    )
}

/**
 * All main-timer options: mode presets, work/duration, rest, rounds, pre-start countdown and sounds. Test tags use
 * [tagPrefix] (e.g. "clock-work", "clock-mode-TABATA") so both hosts stay scriptable. [maxTrainingSeconds] adds a
 * total-length limit (competition takes must fit one recording).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutClockSetupForm(
    state: WorkoutClockSetupState,
    spanish: Boolean,
    modifier: Modifier = Modifier,
    tagPrefix: String = "clock",
    maxTrainingSeconds: Long? = null,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WorkoutClockMode.entries.forEach { option ->
                FilterChip(
                    selected = state.mode == option,
                    onClick = { state.select(option) },
                    label = { Text(option.label(spanish)) },
                    modifier = Modifier.testTag("$tagPrefix-mode-${option.name}"),
                )
            }
        }
        Text(modeHint(state.mode, spanish), style = MaterialTheme.typography.bodySmall)
        ClockTime(
            state.work,
            { state.work = it },
            say(spanish, "Duration / work", "Duración / trabajo"),
            1..5999,
            "$tagPrefix-work",
            spanish,
        )
        if (state.withRest) {
            ClockTime(state.rest, { state.rest = it }, say(spanish, "Rest", "Descanso"), 0..5999, "$tagPrefix-rest", spanish)
        }
        if (state.interval) {
            ClockNumber(state.rounds, { state.rounds = it }, say(spanish, "Rounds", "Rondas"), 1..999, "$tagPrefix-rounds", spanish)
        }
        ClockNumber(
            state.prepare,
            { state.prepare = it },
            say(spanish, "Pre-start countdown (seconds)", "Cuenta previa (segundos)"),
            0..120,
            "$tagPrefix-prepare",
            spanish,
        )
        Text(
            say(spanish, "Use 0 to start immediately. 60 seconds = 1 minute.", "Usa 0 para comenzar de inmediato. 60 segundos = 1 minuto."),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(state.sound, { state.sound = it }, Modifier.testTag("$tagPrefix-sound"))
            Text(say(spanish, "Countdown and phase sounds", "Sonidos de cuenta previa y fases"))
        }
        val total = state.config()?.trainingMs?.div(1000)
        if (total != null) {
            val tooLong = maxTrainingSeconds != null && total > maxTrainingSeconds
            Text(
                if (tooLong) {
                    say(
                        spanish,
                        "Total ${ScoreRules.clock(total)} is longer than the ${ScoreRules.clock(maxTrainingSeconds!!)} limit.",
                        "El total ${ScoreRules.clock(total)} supera el límite de ${ScoreRules.clock(maxTrainingSeconds!!)}.",
                    )
                } else {
                    say(spanish, "Total time ${ScoreRules.clock(total)}", "Tiempo total ${ScoreRules.clock(total)}")
                },
                color = if (tooLong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.testTag("$tagPrefix-total"),
            )
        }
    }
}

private fun modeHint(
    mode: WorkoutClockMode,
    spanish: Boolean,
) = when (mode) {
    WorkoutClockMode.TABATA ->
        say(spanish, "Classic: 8 × 20 s work / 10 s rest. Fully adjustable.", "Clásico: 8 × 20 s de trabajo / 10 s de descanso. Ajustable.")
    WorkoutClockMode.EMOM ->
        say(
            spanish,
            "A new round every interval. Finish your reps, then rest until the next round.",
            "Una ronda cada intervalo. Termina las repeticiones y descansa hasta la siguiente.",
        )
    WorkoutClockMode.COUNT_UP -> say(spanish, "Counts from zero to your target duration.", "Cuenta desde cero hasta tu tiempo objetivo.")
    WorkoutClockMode.COUNT_DOWN -> say(spanish, "Counts down to zero.", "Cuenta hasta llegar a cero.")
    WorkoutClockMode.INTERVALS ->
        say(
            spanish,
            "Repeat work and rest. No rest after the last round.",
            "Repite trabajo y descanso. Sin descanso después de la última ronda.",
        )
}

/** One-line description such as "Tabata · 8 × 00:20 / 00:10 · 3 s pre-start". */
fun WorkoutClockConfig.summary(spanish: Boolean): String {
    val pre = say(spanish, "$prepareSeconds s pre-start", "$prepareSeconds s de cuenta previa")
    val body =
        when (mode) {
            WorkoutClockMode.COUNT_UP, WorkoutClockMode.COUNT_DOWN -> ScoreRules.clock(workSeconds.toLong())
            WorkoutClockMode.EMOM -> "$rounds × ${ScoreRules.clock(workSeconds.toLong())}"
            else -> "$rounds × ${ScoreRules.clock(workSeconds.toLong())} / ${ScoreRules.clock(restSeconds.toLong())}"
        }
    return "${mode.label(spanish)} · $body · $pre"
}

private val MicrowaveTime =
    VisualTransformation { value ->
        val formatted = if (value.text.isEmpty()) "" else ScoreRules.previewTime(value.text)
        val positions = formatted.indices.filter { formatted[it].isDigit() }.takeLast(value.length)
        val offsets =
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int): Int =
                    if (offset == 0) positions.firstOrNull() ?: 0 else positions[offset - 1] + 1

                override fun transformedToOriginal(offset: Int): Int = positions.count { it < offset }
            }
        TransformedText(AnnotatedString(formatted), offsets)
    }

@Composable
private fun ClockTime(
    value: String,
    change: (String) -> Unit,
    label: String,
    range: IntRange,
    tag: String,
    spanish: Boolean,
) {
    val valid = clockSeconds(value) in range
    OutlinedTextField(
        value,
        { input -> if (input.length <= 4 && input.all(Char::isDigit)) change(input) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = MicrowaveTime,
        isError = !valid,
        supportingText = {
            val bounds = "${ScoreRules.clock(range.first.toLong())}–${ScoreRules.clock(range.last.toLong())}"
            Text(if (valid) "mm:ss" else say(spanish, "Enter $bounds (mm:ss).", "Introduce $bounds (mm:ss)."))
        },
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun ClockNumber(
    value: String,
    change: (String) -> Unit,
    label: String,
    range: IntRange,
    tag: String,
    spanish: Boolean,
) {
    val valid = value.toIntOrNull() in range
    OutlinedTextField(
        value,
        { input -> if (input.length <= 3 && input.all(Char::isDigit)) change(input) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = !valid,
        supportingText = {
            if (!valid) Text(say(spanish, "Enter ${range.first}–${range.last}.", "Introduce ${range.first}–${range.last}."))
        },
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}
