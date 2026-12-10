package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.domain.WorkoutSchemes
import dev.trainingplus.core.domain.WorkoutTextParser
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScanBlock
import dev.trainingplus.core.model.ScanMovement
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.WorkoutScanDraft
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

@Composable
internal fun WorkoutBuilderScreen(
    state: LibraryState,
    save: (LibraryWorkout) -> Unit,
    showGuide: Boolean = false,
    onGuideFinished: () -> Unit = {},
    back: () -> Unit,
) {
    val spanish = state.preferences.locale == "es"

    fun text(
        en: String,
        es: String,
    ): String = wording(spanish, en, es)
    val id by rememberSaveable { mutableStateOf("custom-${UUID.randomUUID()}") }
    var name by rememberSaveable { mutableStateOf("") }
    var format by rememberSaveable { mutableStateOf(WorkoutFormat.FOR_TIME.name) }
    var score by rememberSaveable { mutableStateOf(ScoreType.TIME.name) }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var inputs by rememberSaveable { mutableStateOf("{}") }
    var rounds by rememberSaveable { mutableStateOf("") }
    var repScheme by rememberSaveable { mutableStateOf("") }
    var duration by rememberSaveable { mutableStateOf("") }
    var interval by rememberSaveable { mutableStateOf("") }
    var cap by rememberSaveable { mutableStateOf("") }
    var gps by rememberSaveable { mutableStateOf(false) }
    var blocksJson by rememberSaveable { mutableStateOf("[]") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var reviewJson by rememberSaveable { mutableStateOf<String?>(null) }
    var guideStep by rememberSaveable { mutableIntStateOf(0) }
    var replayGuide by rememberSaveable { mutableStateOf(false) }
    val currentGuideStep = guideStep.takeIf { showGuide || replayGuide }

    @Composable
    fun guideAt(index: Int) {
        WorkoutGuideAnchor(
            index,
            currentGuideStep,
            onStep = { guideStep = it },
            onFinish = {
                replayGuide = false
                onGuideFinished()
            },
            error = state.error,
        )
    }
    val fields = LibraryJson.parseToJsonElement(inputs).jsonObject
    val blocks = LibraryJson.decodeFromString<List<WorkoutBlock>>(blocksJson)
    val workoutFormat = WorkoutFormat.valueOf(format)
    val allowed = LibraryRules.allowedScores(workoutFormat, cap.isNotBlank())
    val schemeEnabled =
        workoutFormat == WorkoutFormat.FOR_TIME ||
            (workoutFormat == WorkoutFormat.AMRAP && score == ScoreType.ROUNDS_REPS.name)

    fun input(key: String): String = fields[key]?.jsonPrimitive?.content ?: ""

    fun update(
        key: String,
        value: String,
    ) {
        inputs = JsonObject(fields + (key to JsonPrimitive(value))).toString()
    }

    fun integer(value: String): Int? =
        if (value.isBlank()) null else requireNotNull(value.toIntOrNull()) { "Enter positive whole numbers." }.also { require(it > 0) }

    fun seconds(value: String): Int? = if (value.isBlank()) null else ScoreRules.time(value).toInt()

    fun currentBlock(): WorkoutBlock {
        require(selected.isNotEmpty()) { "Add at least one movement." }
        val scheme = if (schemeEnabled) WorkoutSchemes.parse(repScheme) else null
        val block =
            WorkoutBlock(
                workoutFormat,
                if (workoutFormat == WorkoutFormat.FOR_TIME && cap.isNotBlank()) ScoreType.TIME_OR_REPS else ScoreType.valueOf(score),
                selected.map { row ->
                    val key = input("$row-movement")
                    val movement = state.movements.getValue(key)
                    val load = input("$row-load")
                    val kg =
                        if (load.isBlank()) {
                            null
                        } else {
                            requireNotNull(load.replace(',', '.').toDoubleOrNull()).also {
                                require(it.isFinite() && it > 0) { "Enter a positive load." }
                            } * if (state.preferences.unit == "lb") 0.45359237 else 1.0
                        }
                    val quantity = input("$row-reps")
                    Prescription(
                        key,
                        reps = if (movement.measure == Measure.REPS && scheme == null) integer(quantity) else null,
                        distanceM =
                            if (movement.measure == Measure.DISTANCE && quantity.isNotBlank()) {
                                requireNotNull(quantity.replace(',', '.').toDoubleOrNull()).also {
                                    require(it.isFinite() && it > 0) { "Enter a positive distance in metres." }
                                }
                            } else {
                                null
                            },
                        calories = if (movement.measure == Measure.CALORIES) integer(quantity) else null,
                        durationSec = if (movement.measure == Measure.TIME) seconds(quantity) else null,
                        rxLoadKg = kg?.let { RxLoad(it, it) },
                    )
                },
                rounds = if (scheme == null) integer(rounds) else null,
                repScheme = scheme,
                durationSec = seconds(duration),
                intervalSec = seconds(interval),
                timeCapSec = if (workoutFormat == WorkoutFormat.FOR_TIME) seconds(cap) else null,
            )
        require(block.format != WorkoutFormat.AMRAP || block.durationSec != null) { "Set the AMRAP duration (mm:ss)." }
        require(block.format !in setOf(WorkoutFormat.EMOM, WorkoutFormat.INTERVALS, WorkoutFormat.TABATA) || block.rounds != null) {
            "Enter the number of rounds."
        }
        return block
    }

    fun candidate(parts: List<WorkoutBlock>) =
        LibraryWorkout(
            id,
            name.trim(),
            "CUSTOM",
            blocks = parts,
            tags = listOf("custom"),
            gpsTracking = gps,
        ).also { TrackingRules.validateCustom(it, state.movements.keys) }
    if (reviewJson != null) {
        val review = LibraryJson.decodeFromString<WorkoutScanDraft>(requireNotNull(reviewJson))
        Column(
            Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OpenTrainingOutlinedButton(onClick = { reviewJson = null }, enabled = !state.saving) {
                Text(text("Discard review edits / back to builder", "Descartar cambios / volver al creador"))
            }
            WorkoutDraftFields(review, state.movements.values.toList(), spanish) { reviewJson = LibraryJson.encodeToString(it) }
            (error ?: state.error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = {
                try {
                    save(WorkoutTextParser(state.movements.values).workout(review, id).copy(tags = listOf("custom"), gpsTracking = gps))
                } catch (invalid: IllegalArgumentException) {
                    error = invalid.message ?: "Invalid workout."
                }
            }, enabled = !state.saving) { Text(text("Save workout", "Guardar entrenamiento")) }
        }
        return
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp).testTag("workout-builder"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OpenTrainingOutlinedButton(onClick = back, enabled = !state.saving) { Text(text("Back", "Volver")) }
        Text(text("Create a new workout", "Crear un entrenamiento"), style = MaterialTheme.typography.headlineMedium)
        if (currentGuideStep == null) {
            TextButton(
                onClick = {
                    guideStep = 0
                    replayGuide = true
                },
                modifier = Modifier.testTag("builder-guide-replay"),
            ) { Text(stringResource(R.string.guide_builder_help)) }
        }
        guideAt(0)
        OutlinedTextField(
            name,
            {
                name = it.take(100)
            },
            label = { Text(text("Workout name", "Nombre del entrenamiento")) },
            colors = trainingFieldColors(),
            modifier = Modifier.testTag("builder-name"),
        )
        Row(Modifier.toggleable(gps, role = Role.Checkbox, onValueChange = { gps = it }).testTag("custom-gps")) {
            Checkbox(gps, null)
            Text(text("GPS tracking", "Seguimiento GPS"))
        }
        if (gps) {
            GpsBadge(spanish)
            Text(
                text(
                    "GPS is available, not automatic. Enable it when starting this workout.",
                    "GPS disponible, no autom\u00e1tico. Act\u00edvalo al iniciar este entrenamiento.",
                ),
            )
        }
        blocks.forEachIndexed { index, block ->
            Text("${index + 1} \u00b7 ${block.format} \u00b7 ${block.effectiveScoreType}")
            block.repScheme?.let { Text(it.joinToString("-")) }
            block.items.forEach { item ->
                state.movements[item.movement]?.let {
                    MovementDetailLink(it, style = MaterialTheme.typography.titleSmall)
                } ?: Text(item.movement, style = MaterialTheme.typography.titleSmall)
            }
            OpenTrainingOutlinedButton(onClick = {
                blocksJson = LibraryJson.encodeToString(blocks.filterIndexed { other, _ -> other != index })
            }) { Text(text("Remove block", "Quitar bloque")) }
        }
        guideAt(1)
        BuilderChoice(text("Format", "Formato"), format, WorkoutFormat.entries.map { it.name }) {
            format = it
            cap = ""
            repScheme = ""
            score = LibraryRules.allowedScores(WorkoutFormat.valueOf(it)).first().name
        }
        BuilderChoice(
            text("Score type", "Tipo de resultado"),
            if (allowed.size == 1) allowed.first().name else score,
            allowed.map {
                it.name
            },
        ) {
            score = it
            if (it != ScoreType.ROUNDS_REPS.name && workoutFormat != WorkoutFormat.FOR_TIME) repScheme = ""
        }
        guideAt(2)
        if (schemeEnabled) {
            OutlinedTextField(
                repScheme,
                { repScheme = it },
                label = { Text(text("Rep scheme (optional)", "Esquema de repeticiones (opcional)")) },
                supportingText = {
                    Text(
                        if (workoutFormat == WorkoutFormat.AMRAP) {
                            text(
                                "Ladder, e.g. 3-6-9-12-15-18: list every round you could reach. " +
                                    "Score = completed rounds + reps into the next round.",
                                "Escalera, p. ej. 3-6-9-12-15-18: escribe cada ronda que podr\u00edas alcanzar. " +
                                    "Resultado = rondas completas + repeticiones de la siguiente.",
                            )
                        } else {
                            text(
                                "21-15-9 or 3-6-9: reps per movement per round; other quantities stay fixed. Leave blank for a chipper.",
                                "21-15-9 o 3-6-9: repeticiones por movimiento y ronda; " +
                                    "otras cantidades no cambian. Vac\u00edo para un chipper.",
                            )
                        },
                    )
                },
                colors = trainingFieldColors(),
                modifier = Modifier.testTag("builder-rep-scheme"),
            )
        }
        if (workoutFormat == WorkoutFormat.FOR_TIME) {
            NumericEntry(
                text("Time cap (optional)", "L\u00edmite de tiempo (opcional)"),
                cap,
                {
                    cap = it
                },
                time = true,
            )
        }
        if (!schemeEnabled || repScheme.isBlank()) {
            NumericEntry(text("Rounds / sets (optional)", "Rondas / series (opcional)"), rounds, { rounds = it })
        }
        NumericEntry(text("Duration (optional)", "Duraci\u00f3n (opcional)"), duration, { duration = it }, time = true)
        NumericEntry(text("Interval (optional)", "Intervalo (opcional)"), interval, { interval = it }, time = true)
        guideAt(3)
        MovementSearchPicker(
            state.movements.values.toList(),
            spanish,
            text("Search movements", "Buscar movimientos"),
        ) { movement ->
            val row = UUID.randomUUID().toString()
            inputs = JsonObject(fields + ("$row-movement" to JsonPrimitive(movement.key))).toString()
            selected = selected + row
        }
        selected.forEachIndexed { index, row ->
            val key = input("$row-movement")
            val movement = state.movements.getValue(key)
            Column(Modifier.testTag("builder-row-$index"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("${index + 1}. ", style = MaterialTheme.typography.titleMedium)
                    MovementDetailLink(movement, style = MaterialTheme.typography.titleMedium)
                }
                if (schemeEnabled && repScheme.isNotBlank() && movement.measure == Measure.REPS) {
                    Text(text("Reps follow the scheme above.", "Las repeticiones siguen el esquema anterior."))
                } else {
                    val quantityLabel =
                        when (movement.measure) {
                            Measure.REPS -> text("Prescribed reps", "Repeticiones prescritas")
                            Measure.DISTANCE -> text("Distance (metres)", "Distancia (metros)")
                            Measure.CALORIES -> text("Calories", "Calor\u00edas")
                            Measure.TIME -> text("Duration", "Duraci\u00f3n")
                        }
                    NumericEntry(quantityLabel, input("$row-reps"), { update("$row-reps", it) }, time = movement.measure == Measure.TIME)
                }
                if (movement.supportsLoad) {
                    NumericEntry("Rx (${state.preferences.unit})", input("$row-load"), { update("$row-load", it) })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (index > 0) {
                        OpenTrainingOutlinedButton(onClick = {
                            selected = selected.toMutableList().apply { add(index - 1, removeAt(index)) }
                        }) { Text(text("Move up", "Subir")) }
                    }
                    if (index < selected.lastIndex) {
                        OpenTrainingOutlinedButton(onClick = {
                            selected = selected.toMutableList().apply { add(index + 1, removeAt(index)) }
                        }) { Text(text("Move down", "Bajar")) }
                    }
                }
                OpenTrainingOutlinedButton(onClick = { selected = selected - row }) {
                    Text(text("Remove movement", "Quitar movimiento"))
                }
            }
        }
        guideAt(4)
        (error ?: state.error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OpenTrainingOutlinedButton(onClick = {
            try {
                val updated = blocks + currentBlock()
                candidate(updated)
                blocksJson = LibraryJson.encodeToString(updated)
                selected = emptyList()
                inputs = "{}"
                rounds = ""
                repScheme = ""
                error = null
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message ?: "Invalid block."
            }
        }, enabled = !state.saving) { Text(text("Add another block", "Agregar otro bloque")) }
        OpenTrainingOutlinedButton(onClick = {
            try {
                val parts = if (selected.isEmpty()) blocks else blocks + currentBlock()
                val review =
                    WorkoutScanDraft(
                        name = name,
                        blocks =
                            parts.map { block ->
                                ScanBlock(
                                    format = block.format.name,
                                    score = block.effectiveScoreType.name,
                                    rounds = block.rounds?.toString().orEmpty(),
                                    scheme = block.repScheme?.joinToString("-").orEmpty(),
                                    durationSec = block.durationSec?.toString().orEmpty(),
                                    capSec = block.timeCapSec?.toString().orEmpty(),
                                    intervalSec = block.intervalSec?.toString().orEmpty(),
                                    restSec = block.restBetweenRoundsSec?.toString().orEmpty(),
                                    items =
                                        block.items.map { item ->
                                            ScanMovement(
                                                movement = item.movement,
                                                quantity =
                                                    (item.reps ?: item.distanceM ?: item.calories ?: item.durationSec)
                                                        ?.toString().orEmpty(),
                                                load = item.rxLoadKg?.male?.toString().orEmpty(),
                                                femaleLoad = item.rxLoadKg?.female?.toString().orEmpty(),
                                                loadUnit = if (item.rxLoadKg != null) "kg" else "",
                                                note = item.note.orEmpty(),
                                            )
                                        },
                                )
                            },
                    )
                reviewJson = LibraryJson.encodeToString(review)
                error = null
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message ?: "Invalid block."
            }
        }, enabled = !state.saving) { Text(text("Review / edit all blocks", "Revisar / editar todos los bloques")) }
        Button(onClick = {
            try {
                save(candidate(if (selected.isEmpty()) blocks else blocks + currentBlock()))
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message ?: "Invalid workout."
            }
        }, enabled = !state.saving, modifier = Modifier.fillMaxWidth().testTag("builder-save")) {
            Text(text(if (state.saving) "Saving..." else "Save workout", if (state.saving) "Guardando..." else "Guardar entrenamiento"))
        }
    }
}

@Composable
internal fun BuilderChoice(
    label: String,
    selected: String,
    options: List<String>,
    change: (String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        OpenTrainingOutlinedButton(onClick = { open = true }) { Text("$label: ${selected.replace('_', ' ')}") }
        androidx.compose.material3.DropdownMenu(open, { open = false }) {
            options.forEach { item ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(item.replace('_', ' ')) },
                    onClick = {
                        change(item)
                        open = false
                    },
                )
            }
        }
    }
}
