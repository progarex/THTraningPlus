package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
internal fun CompetitionWorkoutPicker(
    state: LibraryState,
    select: (LibraryWorkout) -> Unit,
    back: () -> Unit,
) {
    val spanish = state.preferences.locale == "es"
    var query by rememberSaveable { mutableStateOf("") }
    var showSaved by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().padding(20.dp).testTag("competition-workout-picker"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = back) { Text(wording(spanish, "Back", "Volver")) }
            Text(wording(spanish, "Competition recording", "Grabación de competición"), style = MaterialTheme.typography.headlineMedium)
            Text(
                wording(
                    spanish,
                    "Name your recording. No saved workout is required.",
                    "Pon nombre a tu grabación. No necesitas un entrenamiento guardado.",
                ),
            )
            OutlinedTextField(
                query,
                { query = it },
                label = { Text(wording(spanish, "Workout name", "Nombre del entrenamiento")) },
                modifier = Modifier.fillMaxWidth().testTag("competition-picker-query"),
                singleLine = true,
            )
            Button(
                onClick = {
                    select(
                        LibraryWorkout(
                            "recording-${java.util.UUID.randomUUID()}",
                            query.trim().take(80),
                            "CUSTOM",
                            blocks = emptyList(),
                            tags = emptyList(),
                        ),
                    )
                },
                enabled = query.isNotBlank() && query.trim().length <= 80,
                modifier = Modifier.testTag("competition-name-continue"),
            ) { Text(wording(spanish, "Set up recording", "Preparar grabación")) }
            TextButton(onClick = { showSaved = !showSaved }, modifier = Modifier.testTag("competition-use-saved")) {
                Text(wording(spanish, "Use a saved workout (optional)", "Usar un entrenamiento guardado (opcional)"))
            }
        }
        if (showSaved) {
            val workouts =
                state.workouts.filter {
                    LibraryRules.searchable(it.name + " " + it.tags.joinToString(" ")).contains(LibraryRules.searchable(query))
                }
            if (workouts.isEmpty()) item { Text(wording(spanish, "No local workouts match.", "No hay entrenamientos coincidentes.")) }
            items(workouts, key = { it.id }) { workout ->
                Card(onClick = { select(workout) }, modifier = Modifier.fillMaxWidth().testTag("competition-pick-${workout.id}")) {
                    Column(Modifier.padding(16.dp)) {
                        Text(workout.name, style = MaterialTheme.typography.titleMedium)
                        Text(workout.blocks.joinToString(" · ") { it.format.name.replace('_', ' ') })
                    }
                }
            }
        }
    }
}
