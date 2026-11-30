package dev.trainingplus.feature.workouts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import dev.trainingplus.core.domain.MaterialRules
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.PerformedStrengthSet
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import java.util.UUID

@Composable
internal fun StrengthTrainingScreen(
    library: LibraryState,
    onStart: (LibraryWorkout) -> Unit,
    onBack: () -> Unit,
) {
    val language = library.preferences.language

    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(listOf<String>()) }
    val candidates =
        remember(library.movements) {
            library.movements.values.filter { it.supportsLoad || it.key in MaterialRules.families.flatten() }
        }
    var historyMovement by rememberSaveable { mutableStateOf<String?>(null) }
    val historicalMovements =
        remember(library.results) {
            library.results.flatMap { result ->
                result.workout.blocks.mapIndexedNotNull { index, block ->
                    block.items.singleOrNull()?.movement?.takeIf {
                        block.recordActualSets && result.blocks.getOrNull(index)?.performedSets?.isNotEmpty() == true
                    }
                }
            }.distinct().sorted()
        }
    val historyChoices = (selected + historicalMovements).distinct()
    val shownHistory = historyMovement?.takeIf { it in historyChoices } ?: historyChoices.firstOrNull()
    val pounds = library.preferences.unit == "lb"
    LazyColumn(
        Modifier.fillMaxSize().testTag("strength-tool"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text("Strength sets", "Fuerza por series", "Força per sèries", "Forza per serie"),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text(
                    "Choose up to 8 movements. Only confirmed sets count. No automatic load increases.",
                    "Elige hasta 8 movimientos. Solo cuentan series confirmadas. Sin aumentos automáticos de carga.",
                    "Tria fins a 8 moviments. Només compten sèries confirmades. Sense augments automàtics de càrrega.",
                    "Scegli fino a 8 movimenti. Contano solo le serie confermate. Nessun aumento automatico del carico.",
                ),
            )
            TextButton(onClick = onBack) { Text(text("Back", "Volver", "Torna", "Indietro")) }
            OutlinedTextField(
                query,
                { query = it },
                label = { Text(text("Find movement", "Buscar movimiento", "Cerca moviment", "Cerca movimento")) },
                modifier = Modifier.fillMaxWidth().testTag("strength-search"),
                singleLine = true,
            )
        }
        items(selected, key = { "selected-$it" }) { key ->
            Row(Modifier.fillMaxWidth()) {
                Text(library.movements.getValue(key).name(language), Modifier.weight(1f))
                TextButton(onClick = { selected = selected - key }) { Text(text("Remove", "Quitar", "Treu", "Rimuovi")) }
            }
        }
        item {
            Button(
                onClick = {
                    val workout =
                        LibraryWorkout(
                            id = "custom-${UUID.randomUUID()}",
                            name = text("Strength sets", "Fuerza por series", "Força per sèries", "Forza per serie"),
                            category = "STRENGTH",
                            tags = listOf("strength-sets"),
                            blocks =
                                selected.map { key ->
                                    WorkoutBlock(
                                        WorkoutFormat.STRENGTH,
                                        ScoreType.LOAD_SETS,
                                        listOf(Prescription(key, reps = 1)),
                                        rounds = 3,
                                        restBetweenRoundsSec = 120,
                                        recordActualSets = true,
                                        label = library.movements.getValue(key).name(language),
                                    )
                                },
                        )
                    onStart(workout)
                },
                enabled = selected.isNotEmpty() && !library.saving,
                modifier = Modifier.fillMaxWidth().testTag("strength-start"),
            ) { Text(text("Start session", "Iniciar sesión", "Comença sessió", "Inizia sessione")) }
            library.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        items(
            candidates.filter { it.key !in selected && it.name(language).contains(query, ignoreCase = true) }
                .sortedBy { it.name(language) }.take(30),
            key = { "movement-${it.key}" },
        ) { movement ->
            OutlinedButton(
                onClick = { selected = selected + movement.key },
                enabled = selected.size < 8,
                modifier = Modifier.fillMaxWidth().testTag("strength-add-${movement.key}"),
            ) { Text("+ ${movement.name(language)}") }
        }
        item {
            Text(
                text("Recent confirmed work", "Trabajo confirmado reciente", "Treball confirmat recent", "Lavoro confermato recente"),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text(
                    "External load × completed reps; excludes warm-ups. Not muscle stimulus or mechanical work. " +
                        "Compare the same exercise and technique.",
                    "Carga externa × reps completadas; excluye calentamiento. No mide estímulo muscular ni trabajo mecánico. " +
                        "Compara el mismo ejercicio y técnica.",
                    "Càrrega externa × reps fetes; exclou escalfament. No mesura estímul muscular ni treball mecànic. " +
                        "Compara el mateix exercici i tècnica.",
                    "Carico esterno × reps completate; esclude riscaldamento. Non misura stimolo muscolare o lavoro meccanico. " +
                        "Confronta lo stesso esercizio e tecnica.",
                ),
            )
        }
        if (historyChoices.isEmpty()) {
            item {
                Text(
                    text(
                        "No confirmed sets yet.",
                        "Aún no hay series confirmadas.",
                        "Encara no hi ha sèries confirmades.",
                        "Nessuna serie confermata.",
                    ),
                    modifier = Modifier.testTag("strength-history-empty"),
                )
            }
        } else {
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    historyChoices.forEach { movement ->
                        val label = library.movements[movement]?.name(language) ?: movement.replace('_', ' ')
                        FilterChip(
                            selected = movement == shownHistory,
                            onClick = { historyMovement = movement },
                            label = { Text(label) },
                            modifier = Modifier.testTag("strength-history-select-$movement"),
                        )
                    }
                }
            }
            shownHistory?.let { movement ->
                item {
                    StrengthMovementHistory(
                        library.results,
                        movement,
                        library.movements[movement]?.name(language) ?: movement.replace('_', ' '),
                        pounds,
                    )
                }
            }
        }
    }
}

@Composable
internal fun PerformedSetsText(
    sets: List<PerformedStrengthSet>,
    pounds: Boolean,
) {
    val language = currentAppLanguage()
    sets.forEachIndexed { index, set ->
        val status =
            if (set.status == StrengthSetStatus.SKIPPED) {
                appText(language, "Skipped", "Omitida", "Omesa", "Saltata")
            } else {
                val load = requireNotNull(set.loadKg) / if (pounds) 0.45359237 else 1.0
                "${"%.1f".format(load)} ${if (pounds) "lb" else "kg"} × ${set.reps}" +
                    (set.rir?.let { " · RIR $it" } ?: "")
            }
        val warmUp =
            if (set.warmUp) {
                " · " + appText(language, "Warm-up", "Calentamiento", "Escalfament", "Riscaldamento")
            } else {
                ""
            }
        val notes = set.notes.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
        Text("${index + 1}. $status$warmUp$notes")
    }
}
