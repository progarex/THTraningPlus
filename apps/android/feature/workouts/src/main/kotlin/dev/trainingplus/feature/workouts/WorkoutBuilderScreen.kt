package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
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
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    var inputs by rememberSaveable { mutableStateOf("{}") }
    var rounds by rememberSaveable { mutableStateOf("") }
    var duration by rememberSaveable { mutableStateOf("") }
    var interval by rememberSaveable { mutableStateOf("") }
    var cap by rememberSaveable { mutableStateOf("") }
    var gps by rememberSaveable { mutableStateOf(false) }
    var blocksJson by rememberSaveable { mutableStateOf("[]") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val fields = LibraryJson.parseToJsonElement(inputs).jsonObject
    val blocks = LibraryJson.decodeFromString<List<WorkoutBlock>>(blocksJson)
    val workoutFormat = WorkoutFormat.valueOf(format)
    val allowed = LibraryRules.allowedScores(workoutFormat, cap.isNotBlank())

    fun input(key: String): String = fields[key]?.jsonPrimitive?.content ?: ""

    fun update(
        key: String,
        value: String,
    ) {
        inputs = JsonObject(fields + (key to JsonPrimitive(value))).toString()
    }

    fun integer(value: String): Int? =
        if (value.isBlank()) null else requireNotNull(value.toIntOrNull()) { "Enter positive whole numbers." }.also { require(it > 0) }

    fun currentBlock(): WorkoutBlock {
        require(selected.isNotEmpty()) { "Add at least one movement." }
        val block =
            WorkoutBlock(
                workoutFormat,
                if (workoutFormat == WorkoutFormat.FOR_TIME && cap.isNotBlank()) ScoreType.TIME_OR_REPS else ScoreType.valueOf(score),
                selected.map { key ->
                    val load = input("$key-load")
                    val kg =
                        if (load.isBlank()) {
                            null
                        } else {
                            requireNotNull(load.replace(',', '.').toDoubleOrNull()).also {
                                require(it.isFinite() && it > 0) { "Enter a positive load." }
                            } * if (state.preferences.unit == "lb") 0.45359237 else 1.0
                        }
                    Prescription(key, reps = integer(input("$key-reps")), rxLoadKg = kg?.let { RxLoad(it, it) })
                },
                rounds = integer(rounds),
                durationSec = integer(duration),
                intervalSec = integer(interval),
                timeCapSec = if (workoutFormat == WorkoutFormat.FOR_TIME) integer(cap) else null,
            )
        require(block.format != WorkoutFormat.AMRAP || block.durationSec != null) { "Set the AMRAP duration in seconds." }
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
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OpenTrainingOutlinedButton(onClick = back, enabled = !state.saving) { Text(text("Back", "Volver")) }
        Text(text("Create a new workout", "Crear un entrenamiento"), style = MaterialTheme.typography.headlineMedium)
        MuscleEducationNote(spanish)
        val overviewMovements = blocks.flatMap { it.items }.map { it.movement } + selected
        if (overviewMovements.isNotEmpty()) WorkoutMuscleGroups(overviewMovements, spanish)
        OutlinedTextField(name, {
            name = it.take(100)
        }, label = { Text(text("Workout name", "Nombre del entrenamiento")) }, colors = trainingFieldColors())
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
            block.items.forEach { item ->
                Text(state.movements[item.movement]?.name(spanish) ?: item.movement, style = MaterialTheme.typography.titleSmall)
                MuscleGroups(item.movement, spanish)
            }
            OpenTrainingOutlinedButton(onClick = {
                blocksJson = LibraryJson.encodeToString(blocks.filterIndexed { other, _ -> other != index })
            }) { Text(text("Remove block", "Quitar bloque")) }
        }
        BuilderChoice(text("Format", "Formato"), format, WorkoutFormat.entries.map { it.name }) {
            format = it
            cap = ""
            score = LibraryRules.allowedScores(WorkoutFormat.valueOf(it)).first().name
        }
        BuilderChoice(
            text("Score type", "Tipo de resultado"),
            if (allowed.size == 1) allowed.first().name else score,
            allowed.map {
                it.name
            },
        ) { score = it }
        if (workoutFormat == WorkoutFormat.FOR_TIME) {
            NumericEntry(
                text(
                    "Time cap in seconds (optional)",
                    "L\u00edmite en segundos (opcional)",
                ),
                cap,
                {
                    cap = it
                },
            )
        }
        NumericEntry(text("Rounds / sets (optional)", "Rondas / series (opcional)"), rounds, { rounds = it })
        NumericEntry(text("Duration in seconds (optional)", "Duraci\u00f3n en segundos (opcional)"), duration, { duration = it })
        NumericEntry(text("Interval in seconds (optional)", "Intervalo en segundos (opcional)"), interval, { interval = it })
        OutlinedTextField(
            query,
            { query = it },
            label = { Text(text("Search movements", "Buscar movimientos")) },
            colors = trainingFieldColors(),
        )
        if (query.isNotBlank()) {
            state.movements.values.filter {
                LibraryRules.searchable(it.name(spanish)).contains(LibraryRules.searchable(query.trim()))
            }.take(8).forEach { movement ->
                OpenTrainingOutlinedButton(onClick = {
                    if (movement.key !in selected) selected = selected + movement.key
                    query = ""
                }) {
                    Text(movement.name(spanish))
                }
            }
        }
        selected.forEach { key ->
            Text(state.movements[key]?.name(spanish) ?: key, style = MaterialTheme.typography.titleMedium)
            MuscleGroups(key, spanish)
            NumericEntry(text("Prescribed reps", "Repeticiones prescritas"), input("$key-reps"), { update("$key-reps", it) })
            if (state.movements[key]?.supportsLoad == true) {
                NumericEntry("Rx (${state.preferences.unit})", input("$key-load"), { update("$key-load", it) })
            }
            OpenTrainingOutlinedButton(onClick = { selected = selected - key }) { Text(text("Remove movement", "Quitar movimiento")) }
        }
        (error ?: state.error)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OpenTrainingOutlinedButton(onClick = {
            try {
                val updated = blocks + currentBlock()
                candidate(updated)
                blocksJson = LibraryJson.encodeToString(updated)
                selected = emptyList()
                inputs = "{}"
                error = null
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message ?: "Invalid block."
            }
        }, enabled = !state.saving) { Text(text("Add another block", "Agregar otro bloque")) }
        Button(onClick = {
            try {
                save(candidate(if (selected.isEmpty()) blocks else blocks + currentBlock()))
            } catch (invalid: IllegalArgumentException) {
                error = invalid.message ?: "Invalid workout."
            }
        }, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
            Text(text(if (state.saving) "Saving..." else "Save workout", if (state.saving) "Guardando..." else "Guardar entrenamiento"))
        }
    }
}

@Composable
private fun BuilderChoice(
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
