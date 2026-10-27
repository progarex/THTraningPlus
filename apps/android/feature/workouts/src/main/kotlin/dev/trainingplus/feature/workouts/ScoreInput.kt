package dev.trainingplus.feature.workouts

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.math.BigDecimal

internal val MicrowaveTime =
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
internal fun trainingFieldColors() =
    OutlinedTextFieldDefaults.colors(
        focusedLabelColor = MaterialTheme.colorScheme.onSurface,
        cursorColor = MaterialTheme.colorScheme.onSurface,
    )

@Composable
private fun RepeatButton(
    label: String,
    action: () -> Unit,
) {
    val current by rememberUpdatedState(action)
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.small,
        modifier =
            Modifier.sizeIn(minWidth = 56.dp, minHeight = 56.dp)
                .semantics {
                    role = Role.Button
                    onClick {
                        current()
                        true
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { current() },
                        onPress = {
                            coroutineScope {
                                val repeat =
                                    launch {
                                        delay(450)
                                        while (isActive) {
                                            current()
                                            delay(120)
                                        }
                                    }
                                tryAwaitRelease()
                                repeat.cancel()
                            }
                        },
                    )
                },
    ) { Box(contentAlignment = Alignment.Center) { Text(label) } }
}

@Composable
internal fun NumericEntry(
    label: String,
    value: String,
    change: (String) -> Unit,
    time: Boolean = false,
    step: Double? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (step != null) {
            RepeatButton("-") {
                val next = ((value.replace(',', '.').toDoubleOrNull() ?: 0.0) - step).coerceAtLeast(0.0)
                change(BigDecimal.valueOf(next).stripTrailingZeros().toPlainString())
            }
        }
        OutlinedTextField(
            value = value,
            colors = trainingFieldColors(),
            onValueChange = { input ->
                if (input.length <= 12 && (
                        if (time) {
                            input.all(Char::isDigit) && input.length <= 6
                        } else {
                            input.all {
                                it.isDigit() || it == '.' || it == ','
                            }
                        }
                    )
                ) {
                    change(input)
                }
            },
            label = { Text(label) },
            supportingText =
                if (time) {
                    { Text("mm:ss / hh:mm:ss") }
                } else {
                    null
                },
            visualTransformation = if (time) MicrowaveTime else VisualTransformation.None,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = if (time) KeyboardType.Number else KeyboardType.Decimal),
            modifier = Modifier.weight(1f),
        )
        if (step != null) {
            RepeatButton("+") {
                change(BigDecimal.valueOf((value.replace(',', '.').toDoubleOrNull() ?: 0.0) + step).stripTrailingZeros().toPlainString())
            }
        }
    }
}

@Composable
internal fun ScoreInput(
    block: WorkoutBlock,
    raw: ScoreDraft,
    pounds: Boolean,
    female: Boolean,
    spanish: Boolean,
    distanceLocked: Boolean = false,
    change: (ScoreDraft) -> Unit,
) {
    fun label(
        en: String,
        es: String,
    ): String = wording(spanish, en, es)
    val type = block.effectiveScoreType
    val unit = if (pounds) "lb" else "kg"
    var increment by remember(pounds) { mutableStateOf(if (pounds) 5.0 else 2.5) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (type == ScoreType.LOAD || type == ScoreType.LOAD_SETS) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (pounds) listOf(5.0, 10.0) else listOf(1.0, 2.5, 5.0)).forEach { step ->
                    FilterChip(increment == step, { increment = step }, label = { Text("+$step $unit") })
                }
            }
            block.items.firstNotNullOfOrNull { it.rxLoadKg }?.let { rx ->
                val kg = if (female) rx.female else rx.male
                OpenTrainingOutlinedButton(onClick = {
                    val value = (if (pounds) kg / ScoreRules.POUNDS_TO_KG else kg).toString()
                    change(
                        if (type == ScoreType.LOAD) {
                            raw.copy(
                                primary = value,
                            )
                        } else {
                            raw.copy(
                                rows =
                                    List(raw.rows.size.coerceAtLeast(ScoreRules.rowCount(block) ?: 1)) {
                                        value
                                    },
                            )
                        },
                    )
                }) { Text("Rx: ${ScoreRules.summary(dev.trainingplus.core.model.PerformedScore.Load(kg), pounds)}") }
            }
        }
        when (type) {
            ScoreType.TIME ->
                NumericEntry(label("Time (mm:ss)", "Tiempo (mm:ss)"), raw.primary, {
                    change(raw.copy(primary = it))
                }, time = true)
            ScoreType.TIME_OR_REPS -> {
                Row {
                    FilterChip(
                        raw.finished,
                        { change(raw.copy(finished = true, primary = "")) },
                        label = { Text(label("Finished", "Finalizado")) },
                    )
                    FilterChip(!raw.finished, {
                        change(raw.copy(finished = false, primary = ""))
                    }, label = { Text(label("Time-capped", "Tiempo l\u00edmite")) })
                }
                NumericEntry(
                    if (raw.finished) {
                        label(
                            "Time (mm:ss)",
                            "Tiempo (mm:ss)",
                        )
                    } else {
                        label("Reps completed", "Repeticiones completadas")
                    },
                    raw.primary,
                    {
                        change(raw.copy(primary = it))
                    },
                    time = raw.finished,
                )
            }
            ScoreType.ROUNDS_REPS -> {
                NumericEntry(label("Rounds", "Rondas"), raw.primary, { change(raw.copy(primary = it)) }, step = 1.0)
                NumericEntry(label("Extra reps", "Repeticiones extra"), raw.secondary, { change(raw.copy(secondary = it)) }, step = 1.0)
            }
            ScoreType.ROUNDS -> NumericEntry(label("Rounds", "Rondas"), raw.primary, { change(raw.copy(primary = it)) }, step = 1.0)
            ScoreType.REPS -> NumericEntry(label("Total reps", "Repeticiones totales"), raw.primary, { change(raw.copy(primary = it)) })
            ScoreType.CALORIES -> NumericEntry(label("Calories", "Calor\u00edas"), raw.primary, { change(raw.copy(primary = it)) })
            ScoreType.LOAD ->
                NumericEntry(
                    label("Load", "Carga") + " ($unit)",
                    raw.primary,
                    { change(raw.copy(primary = it)) },
                    step = increment,
                )
            ScoreType.DISTANCE, ScoreType.DISTANCE_TIME -> {
                if (distanceLocked) {
                    Text(
                        "${label("GPS distance (read-only)", "Distancia GPS (solo lectura)")}: " +
                            (raw.primary.toDoubleOrNull()?.let { DistanceFormat.display(it, spanish) } ?: "\u2014"),
                        modifier = Modifier.testTag("gps-distance-locked"),
                    )
                } else {
                    Row {
                        listOf("m", "km", "mi").forEach { item ->
                            FilterChip(
                                raw.distanceUnit == item,
                                {
                                    val amount = raw.primary.replace(',', '.').toDoubleOrNull()
                                    val converted =
                                        amount?.let {
                                            BigDecimal.valueOf(
                                                it * ScoreRules.metresPerUnit(raw.distanceUnit) / ScoreRules.metresPerUnit(item),
                                            )
                                                .stripTrailingZeros().toPlainString()
                                        }
                                    change(raw.copy(distanceUnit = item, primary = converted ?: raw.primary))
                                },
                                label = { Text(item) },
                            )
                        }
                    }
                    NumericEntry("${label("Distance", "Distancia")} (${raw.distanceUnit})", raw.primary, {
                        change(raw.copy(primary = it))
                    })
                }
                if (type == ScoreType.DISTANCE_TIME) {
                    NumericEntry(label("Time (mm:ss)", "Tiempo (mm:ss)"), raw.secondary, {
                        change(raw.copy(secondary = it))
                    }, time = true)
                }
            }
            ScoreType.LOAD_SETS, ScoreType.EACH_ROUND_REPS, ScoreType.EACH_ROUND_TIME -> {
                val count = ScoreRules.rowCount(block) ?: raw.rows.size.coerceAtLeast(1)
                val rows = List(count) { raw.rows.getOrElse(it) { "" } }
                if (type == ScoreType.LOAD_SETS) {
                    Text(
                        label(
                            "Only completed sets at the prescribed reps. Best set ranks; volume does not break ties.",
                            "Solo series completas con las repeticiones prescritas. Se compara la mejor carga, no el volumen.",
                        ),
                    )
                    OpenTrainingOutlinedButton(onClick = { change(raw.copy(rows = List(count) { rows.first() })) }) {
                        Text(label("Copy first load down", "Copiar primera carga"))
                    }
                }
                rows.forEachIndexed { index, value ->
                    NumericEntry(
                        "${label("Round / set", "Ronda / serie")} ${index + 1}" + if (type == ScoreType.LOAD_SETS) " ($unit)" else "",
                        value,
                        { input -> change(raw.copy(rows = rows.toMutableList().apply { set(index, input) })) },
                        time = type == ScoreType.EACH_ROUND_TIME,
                        step = if (type == ScoreType.LOAD_SETS) increment else null,
                    )
                }
                if (ScoreRules.rowCount(block) == null) {
                    OpenTrainingOutlinedButton(onClick = {
                        change(raw.copy(rows = rows + ""))
                    }, enabled = count < 1000) { Text(label("Add round / set", "Agregar ronda / serie")) }
                    if (count > 1) {
                        OpenTrainingOutlinedButton(onClick = {
                            change(raw.copy(rows = rows.dropLast(1)))
                        }) { Text(label("Remove last", "Quitar \u00faltima")) }
                    }
                }
            }
            ScoreType.COMPLETION ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(raw.finished, { change(raw.copy(finished = it)) })
                    Text(label("Done", "Completado"))
                }
        }
    }
}
