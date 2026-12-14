package dev.trainingplus.feature.workouts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.designsystem.ResultDescriptionButton
import dev.trainingplus.core.designsystem.SummaryMetricsGrid
import dev.trainingplus.core.domain.EnergyEstimates
import dev.trainingplus.core.domain.ExpansionWorkouts
import dev.trainingplus.core.domain.LocalizedText
import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.domain.ResultMetrics
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.RxSex
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.usesRepScheme
import dev.trainingplus.feature.gps.GpsResultMetrics
import dev.trainingplus.feature.gps.energyCell
import dev.trainingplus.feature.share.ShareResultAction
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
internal fun LoggingScreen(
    state: LibraryState,
    draft: LogDraft,
    change: (LogDraft) -> Unit,
    save: () -> Unit,
    close: () -> Unit,
    discard: () -> Unit,
) {
    val spanish = state.preferences.locale == "es"

    fun label(
        en: String,
        es: String,
    ): String = wording(spanish, en, es)
    var submitted by rememberSaveable(draft.workout.id) { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var showNotes by rememberSaveable(draft.workout.id) { mutableStateOf(draft.notes.isNotEmpty()) }
    BackHandler { if (!state.saving) close() }
    LazyColumn(
        Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp).testTag("log-form"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OpenTrainingTextButton(
                onClick = close,
                enabled = !state.saving,
            ) { Text(label("Back (keep draft)", "Volver (conservar borrador)")) }
            Text(draft.workout.name, style = MaterialTheme.typography.headlineMedium)
            dev.trainingplus.feature.share.ClubBranding(draft.clubProvenance, spanish)
            if (dev.trainingplus.core.domain.FreeformWorkouts.isFreeform(draft.workout)) {
                FreeformBadge(spanish, dev.trainingplus.core.domain.PersonalBests.isHybridEvent(draft.workout))
                draft.workout.description?.let {
                    Text(
                        LocalizedText.pick(it, spanish),
                        modifier = Modifier.testTag("log-freeform-description"),
                    )
                }
            }
            Text(label("Log result", "Registrar resultado"), style = MaterialTheme.typography.titleLarge)
            Text(label("Draft saved on this device as you type.", "El borrador se guarda en este dispositivo mientras escribes."))
            if (draft.competitionAttemptId != null) {
                Text(
                    label(
                        "Competition video attached. Recorded workout duration is suggested below; enter and confirm your score. " +
                            "The video does not verify repetitions or competition acceptance.",
                        "Vídeo de competición adjunto. La duración grabada se sugiere abajo; introduce y confirma tu resultado. " +
                            "El vídeo no verifica repeticiones ni aceptación en la competición.",
                    ),
                    modifier = Modifier.testTag("log-competition"),
                )
            }
            if (draft.trackId != null) {
                Text(
                    label(
                        "GPS track attached. Measured distance is read-only; metres are rounded up.",
                        "Ruta GPS adjunta. La distancia medida no se puede editar; los metros se redondean hacia arriba.",
                    ),
                )
            }
        }
        draft.workout.blocks.forEachIndexed { index, block ->
            item(key = "block-$index") {
                val raw = draft.blocks[index]
                val error =
                    if (submitted) {
                        try {
                            ScoreRules.parse(block, raw, draft.pounds)
                            null
                        } catch (invalid: IllegalArgumentException) {
                            invalid.message ?: label("Invalid score", "Resultado no v\u00e1lido")
                        }
                    } else {
                        null
                    }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            block.label ?: "${index + 1} \u00b7 ${block.format.name.replace('_', ' ')}",
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(block.effectiveScoreType.name.replace('_', ' '))
                        block.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        block.repScheme?.let {
                            Text("${label("Rep scheme", "Esquema de repeticiones")}: ${it.joinToString("-")}")
                            Text(
                                label(
                                    "Repeat the ordered rows each round; reps follow the scheme, other quantities stay fixed.",
                                    "Repite las filas en orden cada ronda; las repeticiones siguen el esquema " +
                                        "y las otras cantidades no cambian.",
                                ),
                            )
                        }
                        block.rounds?.let { Text("${label("Rounds / sets", "Rondas / series")}: $it") }
                        block.items.forEachIndexed { itemIndex, item ->
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    buildString {
                                        append("${itemIndex + 1}. ")
                                        append(state.movements.getValue(item.movement).name(spanish))
                                        if (block.recordActualSets) {
                                            // Repetitions are confirmed below, never inferred from this prescription.
                                        } else if (block.repScheme != null && item.usesRepScheme) {
                                            append(" \u00b7 ${block.repScheme?.joinToString("-")} reps")
                                        } else {
                                            item.reps?.let { append(" \u00b7 $it reps") }
                                        }
                                        item.distanceM?.let { append(" \u00b7 $it m") }
                                        item.calories?.let { append(" \u00b7 $it cal") }
                                        item.durationSec?.let { append(" \u00b7 ${ScoreRules.clock(it.toLong())}") }
                                        item.rxLoadKg?.let {
                                            val kg = if (state.profile?.rxSex == RxSex.FEMALE) it.female else it.male
                                            append(
                                                " \u00b7 ${ScoreRules.summary(
                                                    dev.trainingplus.core.model.PerformedScore.Load(kg),
                                                    draft.pounds,
                                                )}",
                                            )
                                        }
                                        item.relativeLoad?.let {
                                            val weight = state.profile?.bodyweightKg
                                            append(" \u00b7 ")
                                            if (weight == null) {
                                                append("${it.factor} x ${label("bodyweight", "peso corporal")}")
                                            } else {
                                                append(
                                                    ScoreRules.summary(
                                                        dev.trainingplus.core.model.PerformedScore.Load(weight * it.factor),
                                                        draft.pounds,
                                                    ),
                                                )
                                            }
                                        }
                                    },
                                    Modifier.weight(1f),
                                )
                                MovementDetailButton(state.movements.getValue(item.movement))
                            }
                        }
                        val compatible =
                            state.results.filter {
                                val reference =
                                    TrainingResult(
                                        "preview",
                                        draft.workout,
                                        requireNotNull(state.profile),
                                        draft.blocks.map {
                                            BlockResult(
                                                dev.trainingplus.core.model.PerformedScore.Completion(true),
                                                it.division,
                                                it.modifications.trim(),
                                            )
                                        },
                                        draft.date,
                                        Long.MAX_VALUE,
                                    )
                                !block.recordActualSets && ScoreRules.comparable(reference, it, index)
                            }.sortedWith(compareByDescending<TrainingResult> { it.date }.thenByDescending { it.savedAt })
                        compatible.firstOrNull()?.let {
                            Text("${label("Last", "\u00daltimo")}: ${ScoreRules.summary(it.blocks[index].score, draft.pounds)}")
                        }
                        val distance =
                            raw.primary.replace(',', '.').toDoubleOrNull()
                                ?.times(ScoreRules.metresPerUnit(raw.distanceUnit))?.takeIf { it.isFinite() && it in 0.000001..1_000_000.0 }
                        val best = ScoreRules.best(block, compatible.map { it.blocks[index].score }, distance)
                        if (best != null && ScoreRules.isRanked(block)) {
                            Text(
                                "PR: ${ScoreRules.summary(best, draft.pounds)}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        if (block.recordActualSets) {
                            val movement = block.items.single().movement
                            val history =
                                dev.trainingplus.core.domain.StrengthSets.movementSessions(
                                    state.results,
                                    movement,
                                    draft.date,
                                )
                            ActualSetsInput(
                                "${draft.workout.id}-$index",
                                raw,
                                draft.pounds,
                                history.lastOrNull(),
                                history,
                            ) { updated ->
                                change(
                                    draft.copy(
                                        workout =
                                            draft.workout.copy(
                                                blocks =
                                                    draft.workout.blocks.mapIndexed { i, part ->
                                                        if (i == index) part.copy(rounds = updated.sets.size) else part
                                                    },
                                            ),
                                        blocks = draft.blocks.mapIndexed { i, part -> if (i == index) updated else part },
                                    ),
                                )
                            }
                        } else {
                            ScoreInput(
                                block,
                                raw,
                                draft.pounds,
                                state.profile?.rxSex == RxSex.FEMALE,
                                spanish,
                                distanceLocked = draft.trackId != null && TrackingRules.gpsDistanceLocked(draft.workout, index),
                            ) { updated -> change(draft.copy(blocks = draft.blocks.toMutableList().apply { set(index, updated) })) }
                        }
                        if (dev.trainingplus.core.domain.WorkoutPresentation.usesRx(draft.workout)) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Division.entries.forEach { division ->
                                    FilterChip(
                                        raw.division == division,
                                        {
                                            change(
                                                draft.copy(
                                                    blocks =
                                                        draft.blocks.toMutableList().apply {
                                                            set(
                                                                index,
                                                                raw.copy(division = division),
                                                            )
                                                        },
                                                ),
                                            )
                                        },
                                        label = {
                                            Text(
                                                when (division) {
                                                    Division.RX -> "Rx"
                                                    Division.SCALED -> "Scaled"
                                                    Division.RX_PLUS -> "Rx+"
                                                },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                        if (raw.division != Division.RX) {
                            OutlinedTextField(
                                raw.modifications,
                                {
                                        input ->
                                    change(
                                        draft.copy(
                                            blocks =
                                                draft.blocks.toMutableList().apply {
                                                    set(
                                                        index,
                                                        raw.copy(modifications = input.take(2000)),
                                                    )
                                                },
                                        ),
                                    )
                                },
                                label = {
                                    Text(
                                        label("Changed movements, reps and loads", "Cambios en movimientos, repeticiones y cargas"),
                                    )
                                },
                                colors = trainingFieldColors(),
                                supportingText = {
                                    Text(
                                        label(
                                            "Only identical changes are compared for PRs.",
                                            "Solo se comparan cambios id\u00e9nticos para los PR.",
                                        ),
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
        item {
            if (draft.trackId == null) {
                val legacy =
                    draft.performedDurationMinutes.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 1440 }
                        ?.let { ScoreRules.timeDigits((it * 60).toLong().coerceAtLeast(1)) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        NumericEntry(
                            label("Session duration (optional)", "Duración de la sesión (opcional)"),
                            draft.performedDuration.ifBlank { legacy.orEmpty() },
                            { change(draft.copy(performedDuration = it, performedDurationMinutes = "")) },
                            time = true,
                        )
                    }
                    InfoTip(
                        label(
                            "Record performed time, including normal set rests. " +
                                "Never a prescribed cap or save time. Used for energy estimates.",
                            "Registra el tiempo realizado, incluidos descansos normales. " +
                                "No el límite prescrito ni la hora de guardado. Para estimar energía.",
                        ),
                    )
                }
            }
            Text(label("RPE 1-10 (optional)", "RPE 1-10 (opcional)"))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..10).forEach { rpe ->
                    FilterChip(
                        draft.rpe == rpe.toString(),
                        { change(draft.copy(rpe = if (draft.rpe == rpe.toString()) "" else rpe.toString())) },
                        label = { Text(rpe.toString()) },
                    )
                }
            }
            OpenTrainingTextButton(onClick = { showNotes = !showNotes }) { Text(label("Notes (optional)", "Notas (opcional)")) }
            if (showNotes) {
                OutlinedTextField(
                    draft.notes,
                    { change(draft.copy(notes = it.take(4000))) },
                    colors = trainingFieldColors(),
                    label = { Text(label("Notes", "Notas")) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedTextField(
                draft.date,
                { change(draft.copy(date = it.take(10))) },
                colors = trainingFieldColors(),
                label = { Text(label("Date (YYYY-MM-DD)", "Fecha (AAAA-MM-DD)")) },
                singleLine = true,
                readOnly = draft.trackId != null,
                modifier = Modifier.fillMaxWidth(),
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    submitted = true
                    save()
                },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(label(if (state.saving) "Saving..." else "Save result", if (state.saving) "Guardando..." else "Guardar resultado")) }
            OpenTrainingTextButton(
                onClick = { confirmDiscard = true },
                enabled = !state.saving,
            ) { Text(label("Discard draft", "Descartar borrador")) }
        }
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(label("Discard draft?", "\u00bfDescartar borrador?")) },
            text = { Text(label("This unsaved result will be removed.", "Se eliminar\u00e1 este resultado sin guardar.")) },
            confirmButton = {
                OpenTrainingTextButton(onClick = {
                    confirmDiscard = false
                    discard()
                }) { Text(label("Discard", "Descartar")) }
            },
            dismissButton = { OpenTrainingTextButton(onClick = { confirmDiscard = false }) { Text(label("Cancel", "Cancelar")) } },
        )
    }
}

@Composable
internal fun ResultHistory(
    state: LibraryState,
    delete: (String) -> Unit,
    repeat: (dev.trainingplus.core.model.LibraryWorkout) -> Unit,
    detail: (String) -> Unit = {},
    onlyId: String? = null,
    completeProfile: (() -> Unit)? = null,
    openJournal: (String) -> Unit = {},
) {
    val spanish = state.preferences.locale == "es"
    val pounds = state.preferences.unit == "lb"
    val language = state.preferences.language
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                wording(spanish, "Results & personal records", "Resultados y r\u00e9cords personales"),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                wording(
                    spanish,
                    "Stored on this device. PRs compare the same prescription, division and Rx standard.",
                    "Guardados en este dispositivo. Los PR comparan la misma prescripci\u00f3n, divisi\u00f3n y est\u00e1ndar Rx.",
                ),
            )
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (state.results.isEmpty()) {
                Text(
                    wording(
                        spanish,
                        "No results yet. Open a workout and tap Log result.",
                        "A\u00fan no hay resultados. Abre un entrenamiento y pulsa Registrar resultado.",
                    ),
                )
            }
        }
        items(
            state.results.filter { onlyId == null || it.id == onlyId }.sortedWith(
                compareByDescending<TrainingResult> {
                    it.date
                }.thenByDescending { it.savedAt },
            ),
            key = { it.id },
        ) { result ->
            Card(onClick = { detail(result.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.lastSavedId == result.id) {
                        Text(
                            wording(spanish, "Result saved on this device", "Resultado guardado en este dispositivo"),
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(result.workout.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        ResultDescriptionButton(result.workout.name, result.workout.description, spanish)
                        ShareResultAction(result.id, result.workout.name, spanish, pounds)
                    }
                    dev.trainingplus.feature.share.ClubBranding(result.clubProvenance, spanish)
                    val usesRx = dev.trainingplus.core.domain.WorkoutPresentation.usesRx(result.workout)
                    Text(result.date + if (usesRx) " \u00b7 ${result.profile.rxSex.name} Rx" else "")
                    dev.trainingplus.feature.health.HealthJournalMetrics(result.healthConnect, state.preferences.locale)
                    val energy =
                        if (result.trackId == null && !result.isHealthConnect) {
                            energyCell(EnergyEstimates.forResult(result), spanish, completeProfile)
                        } else {
                            null
                        }
                    val journal = QuickJournal.isJournal(result.workout)
                    result.blocks.forEachIndexed { index, block ->
                        val prescribed = result.workout.blocks[index]
                        Text(
                            historyBlockLabel(state, result, index) +
                                if (usesRx) " \u00b7 ${block.division.name.replace('_', ' ')}" else "",
                        )
                        // Journal blocks keep their typed movements even when unranked (e.g. an AMRAP with calories).
                        if (journal) prescribed.note?.takeIf { it.isNotBlank() }?.let { Text(it) }
                        if (onlyId != null && (!prescribed.freeform || journal)) {
                            result.workout.blocks[index].items.forEach { item ->
                                state.movements[item.movement]?.let { movement ->
                                    MovementDetailLink(
                                        movement,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                }
                            }
                        }
                        if (block.performedSets.isNotEmpty()) {
                            PerformedSetsText(block.performedSets, pounds)
                            val movement = result.workout.blocks[index].items.singleOrNull()?.movement
                            if (movement != null) {
                                StrengthBlockProgress(
                                    result,
                                    index,
                                    state.results,
                                    pounds,
                                    state.movements[movement]?.name(state.preferences.language) ?: movement.replace('_', ' '),
                                )
                            }
                        }
                        if (result.trackId == null || block.score !is dev.trainingplus.core.model.PerformedScore.DistanceTime) {
                            SummaryMetricsGrid(
                                ResultMetrics.forBlock(result.workout.blocks[index], block.score, pounds, spanish),
                                extra = listOfNotNull(energy.takeIf { index == result.blocks.lastIndex }),
                            )
                        }
                        if (
                            ScoreRules.isPr(
                                result,
                                index,
                                state.results,
                            )
                        ) {
                            Text(
                                "PR \u00b7 ${wording(spanish, "Personal record", "R\u00e9cord personal")}",
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        if (block.modifications.isNotBlank()) Text(block.modifications)
                        if (result.workout.blocks[index].freeform) {
                            FreeformBadge(spanish, dev.trainingplus.core.domain.PersonalBests.isHybridEvent(result.workout))
                        } else if (
                            !result.workout.blocks[index].recordActualSets &&
                            !ScoreRules.isRanked(result.workout.blocks[index]) &&
                            !(journal && ExpansionWorkouts.isWarmUp(prescribed))
                        ) {
                            Text(
                                wording(
                                    spanish,
                                    "Tracked without automatic PR ranking",
                                    "Registrado sin clasificaci\u00f3n PR autom\u00e1tica",
                                ),
                            )
                        } else if (result.workout.blocks[index].effectiveScoreType == ScoreType.DISTANCE_TIME) {
                            Text(
                                appText(
                                    currentAppLanguage(),
                                    "PRs compare pace for distances within 1%.",
                                    "Los récords comparan el ritmo entre distancias con una diferencia máxima del 1%.",
                                    "Els rècords comparen el ritme entre distàncies amb una diferència màxima de l’1%.",
                                    "I record confrontano il ritmo tra distanze con una differenza massima dell’1%.",
                                ),
                            )
                        }
                    }
                    if (result.blocks.size > 1) Text(ScoreFormatter.session(result, pounds, spanish))
                    result.rpe?.let { Text("RPE $it / 10") }
                    if (result.notes.isNotBlank()) Text(result.notes)
                    if (result.trackId != null) {
                        GpsResultMetrics(requireNotNull(result.trackId), spanish, completeProfile)
                    }
                    if (state.lastSavedId == result.id || onlyId == result.id) {
                        ResultMuscleMap(
                            dev.trainingplus.core.domain.MovementMuscles.forSession(result.workout.blocks),
                            result.profile.rxSex == RxSex.FEMALE,
                            spanish,
                        )
                    }
                    Row {
                        if (journal) {
                            // Journal days are edited in place, never logged again as a workout.
                            OpenTrainingTextButton(
                                onClick = { openJournal(result.date) },
                                modifier = Modifier.testTag("history-open-journal"),
                            ) {
                                Text(
                                    appText(
                                        language,
                                        "Open in Quick Journal",
                                        "Abrir en Diario rápido",
                                        "Obre al Diari ràpid",
                                        "Apri nel Diario rapido",
                                    ),
                                )
                            }
                        } else {
                            OpenTrainingTextButton(
                                onClick = { repeat(result.workout) },
                            ) { Text(wording(spanish, "Log again", "Registrar otra vez")) }
                        }
                        OpenTrainingTextButton(onClick = { pendingDelete = result.id }) { Text(wording(spanish, "Delete", "Eliminar")) }
                    }
                }
            }
        }
    }
    pendingDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(wording(spanish, "Delete result?", "\u00bfEliminar resultado?")) },
            text = {
                Text(
                    wording(
                        spanish,
                        "This cannot be undone. Personal records will be recalculated.",
                        "No se puede deshacer. Se recalcular\u00e1n los r\u00e9cords personales.",
                    ),
                )
            },
            confirmButton = {
                OpenTrainingTextButton(onClick = {
                    pendingDelete = null
                    delete(id)
                }) { Text(wording(spanish, "Delete", "Eliminar")) }
            },
            dismissButton = { OpenTrainingTextButton(onClick = { pendingDelete = null }) { Text(wording(spanish, "Cancel", "Cancelar")) } },
        )
    }
}

/**
 * The heading of a result block in history. Quick Journal blocks show a localized warm-up / superset label or, for an
 * unlabelled sets or workout block, its movements; other workouts keep their label or block number.
 */
internal fun historyBlockLabel(
    state: LibraryState,
    result: TrainingResult,
    index: Int,
): String {
    val block = result.workout.blocks[index]
    if (!QuickJournal.isJournal(result.workout)) return block.label ?: "${index + 1}"
    val language = state.preferences.language
    val label = block.label
    return when {
        label == ExpansionWorkouts.WARM_UP -> appText(language, "Warm-up", "Calentamiento", "Escalfament", "Riscaldamento")
        label != null && label.startsWith(QuickJournal.SUPERSET_LABEL) -> {
            val number = label.removePrefix(QuickJournal.SUPERSET_LABEL).trim()
            val movement = block.items.singleOrNull()?.movement?.let { state.movements[it]?.name(language) ?: it }
            listOfNotNull(
                appText(language, "Superset", "Superserie", "Supersèrie", "Superserie") + " $number".trimEnd(),
                movement,
            ).joinToString(" \u00b7 ")
        }
        label != null -> label
        else ->
            block.items.map { item -> state.movements[item.movement]?.name(language) ?: item.movement }
                .distinct()
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
                ?: "${index + 1}"
    }
}
