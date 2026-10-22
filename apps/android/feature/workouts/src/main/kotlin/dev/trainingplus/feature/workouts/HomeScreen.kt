package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.LibraryWorkout

@Composable
internal fun GpsBadge(spanish: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Default.LocationOn, contentDescription = null)
        Text(wording(spanish, "GPS available", "GPS disponible"))
    }
}

@Composable
internal fun HomeScreen(
    state: LibraryState,
    find: () -> Unit,
    create: () -> Unit,
    live: (LibraryWorkout?) -> Unit,
    resume: (LibraryWorkout) -> Unit,
    activeTracking: Boolean,
) {
    val spanish = state.preferences.locale == "es"
    var query by rememberSaveable { mutableStateOf("") }
    val activities = TrackingRules.activities + if (query.isBlank()) emptyList() else state.workouts.filter { it.supportsGps }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                wording(spanish, "Your training starts here", "Tu entrenamiento empieza aqu\u00ed"),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(state.profile?.name.orEmpty())
            Button(
                onClick = find,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(wording(spanish, "Find a workout", "Buscar un entrenamiento")) }
            Button(
                onClick = create,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(wording(spanish, "Create a new workout", "Crear un entrenamiento")) }
            Button(onClick = { live(null) }, modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (activeTracking) {
                        wording(
                            spanish,
                            "Return to active GPS workout",
                            "Volver al entrenamiento GPS activo",
                        )
                    } else {
                        wording(spanish, "GPS sessions", "Sesiones GPS")
                    },
                )
            }
        }
        state.drafts.values.forEach { draft ->
            item(key = "resume-${draft.workout.id}") {
                Card(onClick = { resume(draft.workout) }, modifier = Modifier.fillMaxWidth()) {
                    Text("${wording(spanish, "Resume draft", "Continuar borrador")}: ${draft.workout.name}", Modifier.padding(16.dp))
                }
            }
        }
        item {
            Text(wording(spanish, "Live tracking", "Seguimiento en vivo"), style = MaterialTheme.typography.headlineSmall)
            Text(wording(spanish, "Choose an outdoor activity. GPS is optional.", "Elige una actividad al aire libre. El GPS es opcional."))
            OutlinedTextField(
                query,
                { query = it },
                label = { Text(wording(spanish, "Search live activities", "Buscar actividades en vivo")) },
                singleLine = true,
                colors = trainingFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        activities.distinctBy { it.id }.filter {
            LibraryRules.searchable(
                it.name + " " + TrackingRules.activityName(it, spanish) + " " + it.tags.joinToString(" "),
            ).contains(LibraryRules.searchable(query.trim()))
        }.forEach { workout ->
            item(key = workout.id) {
                Card(onClick = { live(workout) }, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(TrackingRules.activityName(workout, spanish), style = MaterialTheme.typography.titleLarge)
                        GpsBadge(spanish)
                    }
                }
            }
        }
    }
}
