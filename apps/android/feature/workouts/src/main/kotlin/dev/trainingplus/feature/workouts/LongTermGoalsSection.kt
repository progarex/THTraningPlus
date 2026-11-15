package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.domain.LongTermGoal
import dev.trainingplus.core.domain.LongTermGoals
import dev.trainingplus.core.domain.LongTermKind
import dev.trainingplus.core.domain.RunTrack
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.PerformedScore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

private const val METRES_PER_MILE = 1609.344
private const val DEFAULT_LIFT = "back_squat"

/** Long-term goals: one heavy lift or the longest run, tracked only from confirmed sets and finished runs. */
internal fun LazyListScope.longTermGoalItems(
    library: LibraryState,
    tracks: List<LiveTrackRow>,
    model: TrainingToolsViewModel,
    state: TrainingToolsState,
) {
    item { LongTermGoalForm(library, model) }
    items(state.data.longTerm, key = { it.id }) { goal -> LongTermGoalRow(goal, library, tracks, model) }
}

internal fun movementLabel(
    library: LibraryState,
    key: String,
): String =
    library.movements[key]?.name(library.preferences.language)
        ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }

private fun distanceLabel(
    metres: Double,
    pounds: Boolean,
): String =
    if (pounds) {
        String.format(Locale.getDefault(), "%.1f mi", metres / METRES_PER_MILE)
    } else {
        String.format(Locale.getDefault(), "%.1f km", metres / 1000.0)
    }

@Composable
private fun LongTermGoalForm(
    library: LibraryState,
    model: TrainingToolsViewModel,
) {
    val language = library.preferences.language
    val pounds = library.preferences.unit == "lb"

    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    var kind by rememberSaveable { mutableStateOf(LongTermKind.LOAD) }
    var movement by rememberSaveable { mutableStateOf(DEFAULT_LIFT) }
    var target by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val entered = target.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    val canonical =
        entered?.let {
            when (kind) {
                LongTermKind.LOAD -> Math.round((if (pounds) it * ScoreRules.POUNDS_TO_KG else it) * 100) / 100.0
                LongTermKind.DISTANCE -> Math.round(it * if (pounds) METRES_PER_MILE else 1000.0).toDouble()
            }
        }
    val valid =
        canonical != null &&
            when (kind) {
                LongTermKind.LOAD -> canonical in 1.0..1000.0
                LongTermKind.DISTANCE -> canonical in 100.0..1_000_000.0
            }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("long-term")) {
        Text(
            text("Long-term goals", "Metas a largo plazo", "Metes a llarg termini", "Obiettivi a lungo termine"),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text(
                "Pick a lift or a run distance. Progress only counts sets you confirmed and runs you finished.",
                "Elige un movimiento o una distancia de carrera. El avance solo cuenta series confirmadas y carreras terminadas.",
                "Tria un moviment o una distància de cursa. El progrés només compta sèries confirmades i curses acabades.",
                "Scegli un movimento o una distanza di corsa. I progressi contano solo serie confermate e corse concluse.",
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = kind == LongTermKind.LOAD,
                onClick = { kind = LongTermKind.LOAD },
                label = { Text(text("Lift (weight)", "Levantamiento (peso)", "Aixecament (pes)", "Sollevamento (peso)")) },
                modifier = Modifier.testTag("lt-kind-load"),
            )
            FilterChip(
                selected = kind == LongTermKind.DISTANCE,
                onClick = { kind = LongTermKind.DISTANCE },
                label = { Text(text("Run (distance)", "Carrera (distancia)", "Cursa (distància)", "Corsa (distanza)")) },
                modifier = Modifier.testTag("lt-kind-distance"),
            )
        }
        if (kind == LongTermKind.LOAD) {
            Box {
                OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth().testTag("lt-movement")) {
                    Text(movementLabel(library, movement))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    LongTermGoals.loadMovements.forEach { key ->
                        DropdownMenuItem(text = { Text(movementLabel(library, key)) }, onClick = {
                            movement = key
                            menu = false
                        })
                    }
                }
            }
        }
        ToolNumber(
            target,
            { target = it.take(8) },
            when (kind) {
                LongTermKind.LOAD ->
                    text(
                        "Target weight (${if (pounds) "lb" else "kg"})",
                        "Peso objetivo (${if (pounds) "lb" else "kg"})",
                        "Pes objectiu (${if (pounds) "lb" else "kg"})",
                        "Peso obiettivo (${if (pounds) "lb" else "kg"})",
                    )
                LongTermKind.DISTANCE ->
                    text(
                        "Target distance (${if (pounds) "mi" else "km"})",
                        "Distancia objetivo (${if (pounds) "mi" else "km"})",
                        "Distància objectiu (${if (pounds) "mi" else "km"})",
                        "Distanza obiettivo (${if (pounds) "mi" else "km"})",
                    )
            },
            "lt-target",
        )
        Button(
            onClick = {
                val value = requireNotNull(canonical)
                model.update { data ->
                    data.copy(
                        longTerm =
                            data.longTerm +
                                LongTermGoal(
                                    id = "lt-" + UUID.randomUUID().toString().take(12),
                                    kind = kind,
                                    target = value,
                                    createdOn = LocalDate.now().toString(),
                                    movement = movement.takeIf { kind == LongTermKind.LOAD },
                                ),
                    )
                }
                target = ""
            },
            enabled = valid,
            modifier = Modifier.testTag("lt-add"),
        ) { Text(text("Add goal", "Añadir meta", "Afegeix meta", "Aggiungi obiettivo")) }
    }
}

@Composable
private fun LongTermGoalRow(
    goal: LongTermGoal,
    library: LibraryState,
    tracks: List<LiveTrackRow>,
    model: TrainingToolsViewModel,
) {
    val language = library.preferences.language
    val pounds = library.preferences.unit == "lb"

    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    val runs =
        remember(tracks) {
            tracks.filter { it.status == "FINISHED" && it.discardedAt == null && it.distanceM > 0 }.map { row ->
                val zone = row.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
                RunTrack(
                    id = row.id,
                    date = Instant.ofEpochMilli(row.startedAt).atZone(zone).toLocalDate().toString(),
                    distanceM = row.distanceM,
                    movingMs = row.movingMs ?: 0L,
                    points = emptyList(),
                    sport = row.sport,
                )
            }
        }
    val progress = remember(goal, library.results, runs) { LongTermGoals.progress(goal, library.results, runs) }
    val title =
        when (goal.kind) {
            LongTermKind.LOAD ->
                "${movementLabel(library, requireNotNull(goal.movement))} · ${ScoreRules.summary(PerformedScore.Load(goal.target), pounds)}"
            LongTermKind.DISTANCE ->
                "${text("Longest run", "Carrera más larga", "Cursa més llarga", "Corsa più lunga")} · ${distanceLabel(goal.target, pounds)}"
        }
    val current =
        progress.current?.let {
            when (goal.kind) {
                LongTermKind.LOAD -> ScoreRules.summary(PerformedScore.Load(it), pounds)
                LongTermKind.DISTANCE -> distanceLabel(it, pounds)
            }
        }
    Column(Modifier.fillMaxWidth().testTag("lt-goal-${goal.id}"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        LinearProgressIndicator(progress = { progress.fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
        Text(
            when {
                progress.achieved -> text("Goal reached! 🎉", "¡Meta lograda! 🎉", "Meta assolida! 🎉", "Obiettivo raggiunto! 🎉")
                current == null ->
                    text(
                        "No confirmed record yet.",
                        "Aún no hay un registro confirmado.",
                        "Encara no hi ha cap registre confirmat.",
                        "Nessun record confermato per ora.",
                    )
                else ->
                    text(
                        "Best so far: $current (${Math.round(progress.fraction * 100)}%)",
                        "Mejor marca: $current (${Math.round(progress.fraction * 100)}%)",
                        "Millor marca: $current (${Math.round(progress.fraction * 100)}%)",
                        "Miglior risultato: $current (${Math.round(progress.fraction * 100)}%)",
                    )
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(
            onClick = { model.update { data -> data.copy(longTerm = data.longTerm.filterNot { it.id == goal.id }) } },
            modifier = Modifier.testTag("lt-remove-${goal.id}"),
        ) { Text(text("Remove", "Quitar", "Treu", "Rimuovi")) }
    }
}
