package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.domain.MaterialProfile
import dev.trainingplus.core.domain.MaterialRules
import dev.trainingplus.core.domain.MovementEquipment
import dev.trainingplus.core.domain.RoutinePlace
import dev.trainingplus.core.domain.TrainingEquipment
import dev.trainingplus.core.model.LibraryWorkout
import java.util.UUID

@Composable
internal fun MaterialProfilesScreen(
    library: LibraryState,
    model: TrainingToolsViewModel,
    state: TrainingToolsState,
    onSaveWorkout: (LibraryWorkout) -> Unit,
    onSuggest: () -> Unit,
    onBack: () -> Unit,
) {
    val language = library.preferences.language

    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    var editId by rememberSaveable { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf(RoutinePlace.INDOOR.name) }
    var equipment by rememberSaveable { mutableStateOf(listOf<String>()) }
    var machines by rememberSaveable { mutableStateOf(listOf<String>()) }
    var machineQuery by rememberSaveable { mutableStateOf("") }
    var workoutQuery by rememberSaveable { mutableStateOf("") }
    var workoutId by rememberSaveable { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Triple<Int, Int, String>?>(null) }
    var deleteProfile by rememberSaveable { mutableStateOf<String?>(null) }
    val active = state.data.profiles.firstOrNull { it.id == state.data.activeProfile }
    val workout = library.workouts.firstOrNull { it.id == workoutId }
    ToolsPage(
        text("My equipment", "Mi material", "El meu material", "La mia attrezzatura"),
        "material-tool",
        model,
        state,
        onBack,
    ) {
        if (editId == null) {
            item {
                Text(
                    text(
                        "Save a home, gym or outdoor inventory. Unknown requirements are never treated as equipment-free.",
                        "Guarda un inventario de casa, gimnasio o exterior. Material desconocido nunca significa sin material.",
                        "Desa un inventari de casa, gimnàs o exterior. Material desconegut no significa sense material.",
                        "Salva un inventario casa, palestra o esterno. Requisiti sconosciuti non significano assenza di attrezzi.",
                    ),
                )
                Button(onClick = {
                    editId = UUID.randomUUID().toString()
                    name = ""
                    equipment = emptyList()
                    machines = emptyList()
                    place = RoutinePlace.INDOOR.name
                }, enabled = state.data.profiles.size < 20, modifier = Modifier.testTag("material-new")) {
                    Text(text("New profile", "Nuevo perfil", "Nou perfil", "Nuovo profilo"))
                }
            }
            items(state.data.profiles, key = { it.id }) { profile ->
                Text(profile.name + if (active?.id == profile.id) " ✓" else "", style = MaterialTheme.typography.titleMedium)
                Text(
                    profile.equipment.joinToString(" · ") { it.label(language) }.ifEmpty {
                        text("No equipment", "Sin material", "Sense material", "Senza attrezzi")
                    },
                )
                Row {
                    TextButton(onClick = { model.update { it.copy(activeProfile = profile.id) } }) {
                        Text(text("Use", "Usar", "Usa", "Usa"))
                    }
                    TextButton(onClick = {
                        editId = profile.id
                        name = profile.name
                        place = profile.place.name
                        equipment = profile.equipment.map { it.name }
                        machines = profile.machineMovements.toList()
                    }) { Text(text("Edit", "Editar", "Edita", "Modifica")) }
                    TextButton(onClick = { deleteProfile = profile.id }) { Text(text("Delete", "Eliminar", "Elimina", "Elimina")) }
                }
            }
            if (active != null) {
                item {
                    OutlinedButton(onClick = onSuggest, modifier = Modifier.fillMaxWidth().testTag("material-suggest")) {
                        Text(
                            text(
                                "Suggest with ${active.name}",
                                "Sugerir con ${active.name}",
                                "Suggereix amb ${active.name}",
                                "Suggerisci con ${active.name}",
                            ),
                        )
                    }
                    TextButton(onClick = { model.update { it.copy(activeProfile = null) } }) {
                        Text(text("Stop using profile", "Dejar de usar perfil", "Deixa d'usar el perfil", "Disattiva profilo"))
                    }
                    Text(
                        text(
                            "Check a workout / substitutions",
                            "Revisar rutina / sustituciones",
                            "Revisa rutina / substitucions",
                            "Verifica routine / sostituzioni",
                        ),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    OutlinedTextField(workoutQuery, { workoutQuery = it }, label = {
                        Text(text("Find workout", "Buscar rutina", "Cerca rutina", "Cerca routine"))
                    }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                if (workout == null) {
                    items(
                        library.workouts.filter { it.name.contains(workoutQuery, ignoreCase = true) }.take(20),
                        key = { "workout-${it.id}" },
                    ) { option ->
                        TextButton(onClick = { workoutId = option.id }) { Text(option.name) }
                    }
                } else {
                    item {
                        Text(workout.name, style = MaterialTheme.typography.titleMedium)
                        TextButton(
                            onClick = { workoutId = null },
                        ) { Text(text("Other workout", "Otra rutina", "Altra rutina", "Altra routine")) }
                        Text(
                            if (MaterialRules.fits(workout, active)) {
                                text("Equipment compatible.", "Material compatible.", "Material compatible.", "Attrezzatura compatibile.")
                            } else {
                                text(
                                    "Missing or unknown equipment. Review each movement.",
                                    "Falta material o es desconocido. Revisa cada movimiento.",
                                    "Falta material o és desconegut. Revisa cada moviment.",
                                    "Attrezzatura mancante o sconosciuta. Controlla ogni movimento.",
                                )
                            },
                        )
                        Text(
                            text(
                                "Alternatives share a broad movement pattern, not difficulty or clinical suitability. " +
                                    "Review technique, reps, load and rest. Stop if painful.",
                                "Las alternativas comparten un patrón general, no dificultad ni idoneidad clínica. " +
                                    "Revisa técnica, reps, carga y descanso. Detente si hay dolor.",
                                "Les alternatives comparteixen patró general, no dificultat ni idoneïtat clínica. " +
                                    "Revisa tècnica, reps, càrrega i descans. Atura't si hi ha dolor.",
                                "Le alternative condividono un movimento generale, non difficoltà o idoneità clinica. " +
                                    "Rivedi tecnica, reps, carico e riposo. Fermati in caso di dolore.",
                            ),
                        )
                        workout.blocks.forEachIndexed { blockIndex, block ->
                            block.items.forEachIndexed { itemIndex, item ->
                                Text(library.movements[item.movement]?.name(language) ?: item.movement)
                                if (!MaterialRules.fits(item.movement, active)) {
                                    val options =
                                        if (item.distanceM == null && item.calories == null) {
                                            MaterialRules.alternatives(item.movement, active).filter { it in library.movements }
                                        } else {
                                            emptyList()
                                        }
                                    if (options.isEmpty()) {
                                        Text(
                                            text(
                                                "No supported alternative.",
                                                "Sin alternativa verificada.",
                                                "Sense alternativa verificada.",
                                                "Nessuna alternativa verificata.",
                                            ),
                                        )
                                    }
                                    options.forEach { alternative ->
                                        TextButton(
                                            onClick = { pending = Triple(blockIndex, itemIndex, alternative) },
                                            enabled = !library.saving,
                                        ) {
                                            Text("→ ${library.movements.getValue(alternative).name(language)}")
                                        }
                                    }
                                }
                            }
                        }
                        library.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        } else {
            item {
                TextButton(
                    onClick = { editId = null },
                ) { Text(text("Back to profiles", "Volver a perfiles", "Torna als perfils", "Torna ai profili")) }
                OutlinedTextField(
                    name,
                    { name = it.take(50) },
                    label = { Text(text("Profile name", "Nombre del perfil", "Nom del perfil", "Nome profilo")) },
                    modifier = Modifier.fillMaxWidth().testTag("material-name"),
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoutinePlace.entries.forEach { value ->
                        FilterChip(place == value.name, { place = value.name }, label = {
                            Text(
                                if (value == RoutinePlace.INDOOR) {
                                    text("Indoors", "Interior", "Interior", "Interno")
                                } else {
                                    text("Outdoors", "Exterior", "Exterior", "Esterno")
                                },
                            )
                        })
                    }
                }
                Button(
                    onClick = {
                        val id = requireNotNull(editId)
                        model.update { data ->
                            data.copy(
                                profiles =
                                    data.profiles.filterNot { it.id == id } +
                                        MaterialProfile(
                                            id, name.trim(), RoutinePlace.valueOf(place),
                                            equipment.map(TrainingEquipment::valueOf).toSet(), machines.toSet(),
                                        ),
                                activeProfile = data.activeProfile ?: id,
                            )
                        }
                    },
                    modifier =
                        Modifier.testTag(
                            "material-save",
                        ),
                ) { Text(text("Save profile", "Guardar perfil", "Desa perfil", "Salva profilo")) }
                if (state.data.profiles.any {
                        it.id == editId && it.name == name.trim() &&
                            it.place.name == place && it.equipment.map { e -> e.name }.toSet() == equipment.toSet() &&
                            it.machineMovements == machines.toSet()
                    }
                ) {
                    Text(
                        text(
                            "Saved on this phone.",
                            "Guardado en este teléfono.",
                            "Desat en aquest telèfon.",
                            "Salvato su questo telefono.",
                        ),
                    )
                }
            }
            items(TrainingEquipment.entries, key = { it.name }) { kit ->
                FilterChip(
                    kit.name in equipment,
                    { equipment = if (kit.name in equipment) equipment - kit.name else equipment + kit.name },
                    label = { Text(kit.label(language)) },
                    modifier = Modifier.fillMaxWidth().testTag("material-${kit.name}"),
                )
            }
            if (TrainingEquipment.MACHINE.name in equipment || TrainingEquipment.CABLE.name in equipment) {
                item {
                    Text(
                        text(
                            "Which machine movements are actually available?",
                            "¿Qué movimientos de máquina están realmente disponibles?",
                            "Quins moviments de màquina hi ha realment?",
                            "Quali movimenti alle macchine sono disponibili?",
                        ),
                    )
                    OutlinedTextField(machineQuery, { machineQuery = it }, label = {
                        Text(
                            text(
                                "Find machine movement",
                                "Buscar movimiento de máquina",
                                "Cerca moviment de màquina",
                                "Cerca movimento macchina",
                            ),
                        )
                    }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                val machineOptions =
                    library.movements.values.filter { movement ->
                        MovementEquipment.forMovement(movement.key).required.any {
                            it == TrainingEquipment.MACHINE || it == TrainingEquipment.CABLE
                        } &&
                            (movement.key in machines || movement.name(language).contains(machineQuery, ignoreCase = true))
                    }.sortedBy { it.name(language) }.take(80)
                items(machineOptions, key = { "machine-${it.key}" }) { movement ->
                    FilterChip(
                        movement.key in machines,
                        { machines = if (movement.key in machines) machines - movement.key else machines + movement.key },
                        label = { Text(movement.name(language)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
    pending?.let { choice ->
        if (active != null && workout != null) {
            AlertDialog(
                onDismissRequest = { pending = null },
                title = {
                    Text(
                        text(
                            "Create adapted copy?",
                            "¿Crear copia adaptada?",
                            "Vols crear una còpia adaptada?",
                            "Creare una copia adattata?",
                        ),
                    )
                },
                text = {
                    Text(
                        text(
                            "The original stays unchanged. The replacement loses prescribed loads. " +
                                "The copy is not a benchmark; review other missing equipment too.",
                            "El original no cambia. La sustitución pierde las cargas prescritas. " +
                                "La copia no es un benchmark; revisa también el resto del material faltante.",
                            "L'original no canvia. La substitució perd càrregues prescrites. " +
                                "La còpia no és un benchmark; revisa la resta de material.",
                            "L'originale non cambia. La sostituzione perde i carichi prescritti. " +
                                "La copia non è un benchmark; verifica gli altri attrezzi mancanti.",
                        ),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        try {
                            val copy =
                                MaterialRules.substitute(
                                    workout,
                                    choice.first,
                                    choice.second,
                                    choice.third,
                                    active,
                                    "custom-${UUID.randomUUID()}",
                                    workout.name.take(80) + text(" (adapted)", " (adaptado)", " (adaptat)", " (adattato)"),
                                )
                            onSaveWorkout(copy)
                            pending = null
                        } catch (e: IllegalArgumentException) {
                            model.showError(e.message ?: "Invalid substitution")
                            pending = null
                        }
                    }) { Text(text("Create copy", "Crear copia", "Crea còpia", "Crea copia")) }
                },
                dismissButton = { TextButton(onClick = { pending = null }) { Text(text("Cancel", "Cancelar", "Cancel·la", "Annulla")) } },
            )
        }
    }
    deleteProfile?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteProfile = null },
            title = { Text(text("Delete profile?", "¿Eliminar perfil?", "Vols eliminar el perfil?", "Eliminare profilo?")) },
            confirmButton = {
                TextButton(onClick = {
                    model.update {
                        it.copy(
                            profiles = it.profiles.filterNot { profile -> profile.id == id },
                            activeProfile = it.activeProfile.takeUnless { activeId -> activeId == id },
                        )
                    }
                    deleteProfile = null
                }) { Text(text("Delete", "Eliminar", "Elimina", "Elimina")) }
            },
            dismissButton = { TextButton(onClick = { deleteProfile = null }) { Text(text("Cancel", "Cancelar", "Cancel·la", "Annulla")) } },
        )
    }
}
