package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.StrengthMovementSession
import dev.trainingplus.core.domain.StrengthRecordKind
import dev.trainingplus.core.domain.StrengthSets
import dev.trainingplus.core.domain.WorkoutClock
import dev.trainingplus.core.domain.WorkoutClockConfig
import dev.trainingplus.core.domain.WorkoutClockMode
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.StrengthSetDraft
import dev.trainingplus.core.model.StrengthSetStatus
import kotlin.math.abs

@Composable
internal fun ActualSetsInput(
    key: String,
    raw: ScoreDraft,
    pounds: Boolean,
    previous: StrengthMovementSession?,
    history: List<StrengthMovementSession>,
    change: (ScoreDraft) -> Unit,
) {
    val language = currentAppLanguage()

    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    var error by remember { mutableStateOf<String?>(null) }
    var rest by rememberSaveable(key) { mutableStateOf("120") }
    val timer: WorkoutClockViewModel = viewModel(key = "rest-$key")

    fun update(
        index: Int,
        value: StrengthSetDraft,
    ) {
        error = null
        change(raw.copy(sets = raw.sets.mapIndexed { i, row -> if (index == i) value else row }))
    }
    Text(
        text(
            "Total external load, including bar / both dumbbells. Enter 0 for bodyweight. " +
                "RIR = reps you think you had left; optional, not measured.",
            "Carga externa total: barra / ambas mancuernas incluidas. Usa 0 sin carga externa. " +
                "RIR = reps que crees que quedaban; opcional, no medido.",
            "Càrrega externa total: barra / ambdues manuelles incloses. Usa 0 sense càrrega. " +
                "RIR = reps que creus que quedaven; opcional, no mesurat.",
            "Carico esterno totale: barra / entrambi i manubri inclusi. Usa 0 senza carico esterno. " +
                "RIR = reps residue stimate; opzionale, non misurato.",
        ),
    )
    val previousSets = previous?.sets.orEmpty()
    if (previous != null && previousSets.isNotEmpty()) {
        TextButton(onClick = {
            change(
                raw.copy(
                    sets =
                        raw.sets.mapIndexed { index, row ->
                            val old = previousSets.getOrNull(index)
                            if (old?.status != StrengthSetStatus.COMPLETED) {
                                row
                            } else {
                                row.copy(
                                    load =
                                        "%.2f".format(
                                            java.util.Locale.ROOT,
                                            requireNotNull(old.loadKg) / if (pounds) ScoreRules.POUNDS_TO_KG else 1.0,
                                        ),
                                    reps = old.reps.toString(),
                                    rir = old.rir?.toString().orEmpty(),
                                    warmUp = old.warmUp,
                                    status = StrengthSetStatus.PENDING,
                                    notes = old.notes,
                                )
                            }
                        },
                ),
            )
        }) {
            Text(
                text(
                    "Copy last (unconfirmed)",
                    "Copiar última vez (sin confirmar)",
                    "Copia l'últim (sense confirmar)",
                    "Copia ultimo (da confermare)",
                ),
            )
        }
        Text(
            appText(
                language,
                "Last time · ${previous.date}",
                "Última vez · ${previous.date}",
                "L'últim cop · ${previous.date}",
                "Ultima volta · ${previous.date}",
            ),
            modifier = Modifier.testTag("last-time-label"),
        )
        PerformedSetsText(previousSets, pounds)
    }
    raw.sets.forEachIndexed { index, set ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${text("Set", "Serie", "Sèrie", "Serie")} ${index + 1}", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    set.load,
                    { update(index, set.copy(load = it, status = StrengthSetStatus.PENDING)) },
                    label = { Text(if (pounds) "lb" else "kg") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("set-$index-load"),
                    keyboardOptions =
                        androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        ),
                )
                OutlinedTextField(
                    set.reps,
                    { update(index, set.copy(reps = it, status = StrengthSetStatus.PENDING)) },
                    label = { Text("Reps") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("set-$index-reps"),
                    keyboardOptions =
                        androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        ),
                )
            }
            var extra by rememberSaveable(key, index) { mutableStateOf(false) }
            TextButton(onClick = { extra = !extra }, modifier = Modifier.testTag("set-$index-optional")) {
                Text(
                    text(
                        "RIR / warm-up / notes (optional)",
                        "RIR / calentamiento / notas (opcional)",
                        "RIR / escalfament / notes (opcional)",
                        "RIR / riscaldamento / note (opzionale)",
                    ),
                )
            }
            if (extra) {
                OutlinedTextField(
                    set.rir,
                    { update(index, set.copy(rir = it, status = StrengthSetStatus.PENDING)) },
                    label = { Text("RIR 0–10") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("set-$index-rir"),
                    keyboardOptions =
                        androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        ),
                )
                Row {
                    Checkbox(set.warmUp, { update(index, set.copy(warmUp = it, status = StrengthSetStatus.PENDING)) })
                    Text(text("Warm-up", "Calentamiento", "Escalfament", "Riscaldamento"))
                }
                OutlinedTextField(
                    set.notes,
                    { update(index, set.copy(notes = it.take(StrengthSets.SET_NOTES_LIMIT), status = StrengthSetStatus.PENDING)) },
                    label = { Text(text("Set notes", "Notas de la serie", "Notes de la sèrie", "Note della serie")) },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("set-$index-notes"),
                )
            }
            val preview = StrengthSets.preview(set, pounds)
            val comparison = previousSets.getOrNull(index)?.let { old -> preview?.let { StrengthSets.compare(it, old) } }
            if (comparison != null) {
                val load =
                    comparison.loadDeltaKg.let { delta ->
                        val value = abs(delta) / if (pounds) ScoreRules.POUNDS_TO_KG else 1.0
                        val arrow =
                            when {
                                abs(delta) < 0.000_001 -> "→"
                                delta > 0 -> "↑"
                                else -> "↓"
                            }
                        "$arrow ${"%.1f".format(value)} ${if (pounds) "lb" else "kg"}"
                    }
                val reps =
                    comparison.repsDelta.let { delta ->
                        val arrow =
                            when {
                                delta == 0 -> "→"
                                delta > 0 -> "↑"
                                else -> "↓"
                            }
                        "$arrow ${abs(delta)} ${text("reps", "reps", "reps", "reps")}"
                    }
                Text(
                    "$load · $reps · ${text("vs last set", "vs última serie", "vs última sèrie", "vs ultima serie")}",
                    modifier = Modifier.testTag("set-$index-delta"),
                )
            }
            if (preview != null && set.status == StrengthSetStatus.COMPLETED && !preview.warmUp) {
                val sameSessionSets =
                    raw.sets.mapIndexedNotNull { otherIndex, row ->
                        if (otherIndex != index && row.status == StrengthSetStatus.COMPLETED) {
                            StrengthSets.preview(row, pounds)
                        } else {
                            null
                        }
                    }
                val records =
                    StrengthSets.personalRecords(listOf(preview), null, history, sameSessionSets)
                        .filter { it.kind != StrengthRecordKind.MOVEMENT_VOLUME }
                if (records.isNotEmpty()) {
                    Text(
                        "PR · " +
                            text(
                                "confirmed set is a local best",
                                "serie confirmada, mejor marca local",
                                "sèrie confirmada, millor marca local",
                                "serie confermata, record locale",
                            ),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.testTag("set-$index-pr"),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    try {
                        val confirmed = set.copy(status = StrengthSetStatus.COMPLETED)
                        StrengthSets.parse(listOf(confirmed), pounds)
                        update(index, confirmed)
                    } catch (e: IllegalArgumentException) {
                        error =
                            text(
                                "Check load, reps and RIR before confirming.",
                                "Revisa carga, reps y RIR antes de confirmar.",
                                "Revisa càrrega, reps i RIR abans de confirmar.",
                                "Controlla carico, reps e RIR prima di confermare.",
                            )
                    }
                }, modifier = Modifier.weight(1f).testTag("set-$index-complete")) {
                    Text(
                        if (set.status == StrengthSetStatus.COMPLETED) {
                            text("Completed", "Completada", "Completada", "Completata")
                        } else {
                            text("Confirm", "Confirmar", "Confirma", "Conferma")
                        },
                    )
                }
                TextButton(
                    onClick = {
                        update(
                            index,
                            set.copy(
                                status =
                                    if (set.status == StrengthSetStatus.SKIPPED) {
                                        StrengthSetStatus.PENDING
                                    } else {
                                        StrengthSetStatus.SKIPPED
                                    },
                            ),
                        )
                    },
                    modifier = Modifier.testTag("set-$index-skip"),
                ) {
                    Text(
                        if (set.status == StrengthSetStatus.SKIPPED) {
                            text("Skipped", "Omitida", "Omesa", "Saltata")
                        } else {
                            text("Skip", "Omitir", "Omet", "Salta")
                        },
                    )
                }
            }
        }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    Row {
        TextButton(onClick = { change(raw.copy(sets = raw.sets + StrengthSetDraft())) }, enabled = raw.sets.size < 20) {
            Text(text("+ Set", "+ Serie", "+ Sèrie", "+ Serie"))
        }
        TextButton(
            onClick = { change(raw.copy(sets = raw.sets.dropLast(1))) },
            enabled = raw.sets.size > 1 && raw.sets.last().status != StrengthSetStatus.COMPLETED,
        ) {
            Text(text("Remove last", "Quitar última", "Treu l'última", "Rimuovi ultima"))
        }
    }
    OutlinedTextField(
        rest,
        { rest = it },
        label = {
            Text(text("Rest (seconds)", "Descanso (segundos)", "Descans (segons)", "Riposo (secondi)"))
        },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions =
            androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
            ),
    )
    Button(
        onClick = { timer.start(WorkoutClockConfig(WorkoutClockMode.COUNT_DOWN, rest.toInt(), prepareSeconds = 0)) },
        enabled = rest.toIntOrNull() in 1..5999,
        modifier = Modifier.testTag("set-rest-start"),
    ) {
        Text(text("Start rest", "Iniciar descanso", "Comença descans", "Inizia riposo"))
    }
    timer.config?.let {
        Text(ScoreRules.clock(WorkoutClock.frame(it, timer.elapsedMs).displaySeconds), style = MaterialTheme.typography.headlineMedium)
        TextButton(onClick = timer::reset) { Text(text("Stop", "Detener", "Atura", "Ferma")) }
    }
}
