package dev.trainingplus.feature.workouts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.domain.BodyEntry
import dev.trainingplus.core.domain.GoalActivity
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrainingTools
import dev.trainingplus.core.domain.WeeklyGoal
import dev.trainingplus.core.model.LibraryJson
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal fun goalActivities(
    results: List<dev.trainingplus.core.model.TrainingResult>,
    tracks: List<LiveTrackRow>,
): List<GoalActivity> {
    val linked = results.mapNotNull { it.trackId }.toSet()
    val byId = tracks.associateBy { it.id }
    return results.map { result ->
        val track = result.trackId?.let(byId::get)?.takeIf { it.status == "FINISHED" }
        GoalActivity(
            "result:${result.id}", LocalDate.parse(result.date),
            track?.elapsedMs?.div(1000)?.takeIf { it > 0 } ?: TrainingTools.duration(result),
        )
    } +
        tracks.filter { it.status == "FINISHED" && it.id !in linked && it.resultId == null }.map {
            GoalActivity(
                "track:${it.id}", Instant.ofEpochMilli(it.startedAt).atZone(ZoneId.of(it.zoneId ?: "UTC")).toLocalDate(),
                (it.elapsedMs / 1000).takeIf { seconds -> seconds > 0 },
            )
        }
}

@Composable
internal fun ToolsPage(
    title: String,
    tag: String,
    model: TrainingToolsViewModel,
    state: TrainingToolsState,
    onBack: () -> Unit,
    content: LazyListScope.() -> Unit,
) {
    val language = currentAppLanguage()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportConfirm by remember { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().imePadding().testTag(tag),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onBack) { Text(appText(language, "Back", "Volver", "Torna", "Indietro")) }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            state.error?.let {
                Text(
                    appText(
                        language,
                        "Could not save/read. Original data preserved.",
                        "No se pudo guardar/leer. Datos originales conservados.",
                        "No s'ha pogut desar/llegir. Dades originals conservades.",
                        "Impossibile salvare/leggere. Dati originali conservati.",
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
                Text(it, color = MaterialTheme.colorScheme.error)
                TextButton(onClick = model::reload) { Text(appText(language, "Retry", "Reintentar", "Torna-ho a provar", "Riprova")) }
            }
        }
        if (state.readable && !state.busy) content()
        if (state.readable) {
            item {
                Text(
                    appText(
                        language,
                        "Private on this phone. Not included in workout images or AI. Global local-data deletion also deletes these tools.",
                        "Privado en este teléfono. No aparece en imágenes de workouts ni IA. " +
                            "Borrar todos los datos locales también elimina estas herramientas.",
                        "Privat en aquest telèfon. No apareix en imatges ni IA. " +
                            "Esborrar totes les dades locals també elimina aquestes eines.",
                        "Privato su questo telefono. Escluso da immagini e IA. " +
                            "Eliminare tutti i dati locali elimina anche questi strumenti.",
                    ),
                )
                TextButton(onClick = { exportConfirm = true }, enabled = !state.busy) {
                    Text(
                        appText(
                            language,
                            "Export tools data…",
                            "Exportar datos de herramientas…",
                            "Exporta dades de les eines…",
                            "Esporta dati strumenti…",
                        ),
                    )
                }
            }
        }
    }
    if (exportConfirm) {
        AlertDialog(
            onDismissRequest = { exportConfirm = false },
            title = {
                Text(
                    appText(
                        language,
                        "Share private data?",
                        "¿Compartir datos privados?",
                        "Vols compartir dades privades?",
                        "Condividere dati privati?",
                    ),
                )
            },
            text = {
                Text(
                    appText(
                        language,
                        "This JSON includes all weight/waist entries, goals and equipment profiles. Choose the recipient yourself. " +
                            "This is an export, not an automatic cloud backup.",
                        "El JSON incluye todo el peso/cintura, metas y perfiles de material. Elige tú el destinatario. " +
                            "Es una exportación, no un respaldo automático en nube.",
                        "El JSON inclou tot el pes/cintura, metes i perfils de material. Tria el destinatari. " +
                            "És una exportació, no una còpia automàtica al núvol.",
                        "Il JSON include peso/vita, obiettivi e profili attrezzatura. Scegli il destinatario. " +
                            "È un'esportazione, non un backup cloud automatico.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    exportConfirm = false
                    scope.launch {
                        try {
                            shareExchangeFile(context, LibraryJson.encodeToString(state.data), "training-tools", "OpenTraining+")
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            model.showError(e.message ?: e.javaClass.simpleName)
                        }
                    }
                }) { Text(appText(language, "Export", "Exportar", "Exporta", "Esporta")) }
            },
            dismissButton = {
                TextButton(onClick = { exportConfirm = false }) { Text(appText(language, "Cancel", "Cancelar", "Cancel·la", "Annulla")) }
            },
        )
    }
}

@Composable
internal fun WeeklyGoalsScreen(
    library: LibraryState,
    tracks: List<LiveTrackRow>,
    model: TrainingToolsViewModel,
    state: TrainingToolsState,
    onBack: () -> Unit,
) {
    val language = library.preferences.language

    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    val today = LocalDate.now()
    val week = TrainingTools.week(today)
    val goal = TrainingTools.goalFor(state.data.goals, week)
    val goalDays = goal?.days
    val perDay = goal?.minutesPerDay ?: goal?.minutes?.let { total -> goalDays?.let { (total + it / 2) / it } }
    var days by rememberSaveable(week.toString(), goal) { mutableStateOf(goal?.days?.toString().orEmpty()) }
    var minutes by rememberSaveable(week.toString(), goal) { mutableStateOf(perDay?.toString().orEmpty()) }
    val dayValue = days.toIntOrNull()?.takeIf { it in 1..7 }
    val minuteValue = minutes.toIntOrNull()?.takeIf { it in 5..300 }
    var showWeeks by rememberSaveable { mutableStateOf(false) }
    val activities = remember(library.results, tracks) { goalActivities(library.results, tracks) }
    val snapshot = weeklyGoalSnapshot(state.data.goals, activities, today)
    ToolsPage(
        text("Weekly goal", "Objetivo semanal", "Objectiu setmanal", "Obiettivo settimanale"),
        "goals-tool",
        model,
        state,
        onBack,
    ) {
        item {
            if (snapshot != null) {
                WeeklyGoalCard(snapshot, language, Modifier.testTag("goal-status"))
            }
            Text(
                text(
                    "Pick how many days you train and how many active minutes you want each training day. " +
                        "Rest days are part of training.",
                    "Elige cuántos días entrenas y cuántos minutos activos quieres cada día de entrenamiento. " +
                        "Descansar es parte del entrenamiento.",
                    "Tria quants dies entrenes i quants minuts actius vols cada dia d'entrenament. " +
                        "Descansar és part de l'entrenament.",
                    "Scegli quanti giorni ti alleni e quanti minuti attivi vuoi ogni giorno di allenamento. " +
                        "Il riposo fa parte dell'allenamento.",
                ),
                modifier = Modifier.padding(top = 12.dp),
            )
            ToolNumber(
                days,
                { days = it },
                text(
                    "Training days per week (1–7)",
                    "Días de entrenamiento por semana (1–7)",
                    "Dies d'entrenament per setmana (1–7)",
                    "Giorni di allenamento a settimana (1–7)",
                ),
                "goal-days",
            )
            ToolNumber(
                minutes,
                { minutes = it },
                text(
                    "Active minutes per training day (5–300)",
                    "Minutos activos por día de entrenamiento (5–300)",
                    "Minuts actius per dia d'entrenament (5–300)",
                    "Minuti attivi per giorno di allenamento (5–300)",
                ),
                "goal-minutes",
            )
            if (dayValue != null && minuteValue != null) {
                Text(
                    text(
                        "= ${dayValue * minuteValue} active minutes per week",
                        "= ${dayValue * minuteValue} minutos activos por semana",
                        "= ${dayValue * minuteValue} minuts actius per setmana",
                        "= ${dayValue * minuteValue} minuti attivi a settimana",
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("goal-total"),
                )
            }
            Button(
                onClick = {
                    model.update { data ->
                        data.copy(
                            goals =
                                data.goals.filterNot { it.week == week.toString() } +
                                    WeeklyGoal(week.toString(), requireNotNull(dayValue), minutesPerDay = requireNotNull(minuteValue)),
                        )
                    }
                },
                enabled = dayValue != null && minuteValue != null,
                modifier = Modifier.testTag("goal-save"),
            ) {
                Text(text("Save weekly goal", "Guardar objetivo semanal", "Desa l'objectiu setmanal", "Salva obiettivo settimanale"))
            }
            if (goal != null) {
                TextButton(onClick = {
                    model.update { data ->
                        val rest = data.goals.filterNot { it.week == week.toString() }
                        data.copy(goals = if (TrainingTools.goalFor(rest, week) != null) rest + WeeklyGoal(week.toString()) else rest)
                    }
                }, modifier = Modifier.testTag("goal-remove")) {
                    Text(text("Remove goal", "Quitar objetivo", "Treu l'objectiu", "Rimuovi obiettivo"))
                }
            }
        }
        longTermGoalItems(library, tracks, model, state)
        item {
            TextButton(onClick = { showWeeks = !showWeeks }, modifier = Modifier.testTag("goal-weeks-toggle")) {
                Text(
                    if (showWeeks) {
                        text(
                            "Hide previous weeks",
                            "Ocultar semanas anteriores",
                            "Amaga setmanes anteriors",
                            "Nascondi settimane precedenti",
                        )
                    } else {
                        text("View previous weeks", "Ver semanas anteriores", "Veure setmanes anteriors", "Vedi settimane precedenti")
                    },
                )
            }
        }
        if (showWeeks) {
            items((0L..3L).toList()) { offset ->
                val start = week.minusWeeks(offset)
                val progress = TrainingTools.progress(activities, start, today)
                val target = TrainingTools.goalFor(state.data.goals, start)
                Column(Modifier.fillMaxWidth().testTag("goal-week-$offset")) {
                    Text("$start — ${start.plusDays(6)}", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "${progress.days}${target?.days?.let { " / $it" }.orEmpty()} ${text(
                            "active days",
                            "días activos",
                            "dies actius",
                            "giorni attivi",
                        )} · ${progress.seconds / 60}${target?.weeklyMinutes?.let { " / $it" }.orEmpty()} min",
                    )
                    if (progress.unknownDurations > 0) {
                        Text(
                            text(
                                "${progress.unknownDurations} sessions have no known duration; minutes are incomplete.",
                                "${progress.unknownDurations} sesiones sin duración conocida; los minutos están incompletos.",
                                "${progress.unknownDurations} sessions sense durada coneguda; els minuts són incomplets.",
                                "${progress.unknownDurations} sessioni senza durata nota; minuti incompleti.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ToolNumber(
    value: String,
    change: (String) -> Unit,
    label: String,
    tag: String,
) {
    OutlinedTextField(
        value,
        change,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        keyboardOptions =
            androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
            ),
    )
}

@Composable
internal fun BodyMeasurementsScreen(
    library: LibraryState,
    model: TrainingToolsViewModel,
    state: TrainingToolsState,
    onBack: () -> Unit,
) {
    val language = library.preferences.language

    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    val pounds = library.preferences.unit == "lb"
    var date by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    var weight by rememberSaveable { mutableStateOf("") }
    var waist by rememberSaveable { mutableStateOf("") }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    val rows = state.data.body.sortedByDescending { it.date }
    ToolsPage(text("Weight & measurements", "Peso y medidas", "Pes i mesures", "Peso e misure"), "body-tool", model, state, onBack) {
        item {
            Text(
                text(
                    "Record at least one measurement. Changes are not automatically good or bad.",
                    "Registra al menos una medida. Los cambios no son automáticamente buenos o malos.",
                    "Registra almenys una mesura. Els canvis no són automàticament bons o dolents.",
                    "Registra almeno una misura. I cambiamenti non sono automaticamente positivi o negativi.",
                ),
            )
            OutlinedTextField(
                date,
                { date = it },
                label = { Text(text("Date (YYYY-MM-DD)", "Fecha (AAAA-MM-DD)", "Data (AAAA-MM-DD)", "Data (AAAA-MM-GG)")) },
                modifier = Modifier.fillMaxWidth().testTag("body-date"),
                singleLine = true,
            )
            ToolNumber(weight, { weight = it }, text("Weight", "Peso", "Pes", "Peso") + if (pounds) " (lb)" else " (kg)", "body-weight")
            ToolNumber(waist, { waist = it }, text("Waist (cm)", "Cintura (cm)", "Cintura (cm)", "Vita (cm)"), "body-waist")
            Button(onClick = {
                model.update { data ->
                    data.copy(
                        body =
                            data.body.filterNot { it.date == date } +
                                BodyEntry(
                                    date,
                                    weight.takeIf { it.isNotBlank() }?.replace(',', '.')?.toDouble()
                                        ?.times(if (pounds) ScoreRules.POUNDS_TO_KG else 1.0),
                                    waist.takeIf { it.isNotBlank() }?.replace(',', '.')?.toDouble(),
                                ),
                    )
                }
            }, modifier = Modifier.testTag("body-save")) {
                Text(
                    text(
                        "Save / replace this date",
                        "Guardar / reemplazar esta fecha",
                        "Desa / substitueix aquesta data",
                        "Salva / sostituisci questa data",
                    ),
                )
            }
            Text(
                text(
                    "Does not change your profile or past workouts.",
                    "No cambia tu perfil ni entrenamientos pasados.",
                    "No canvia el perfil ni entrenaments passats.",
                    "Non modifica profilo o allenamenti passati.",
                ),
            )
        }
        item {
            val values = rows.filter { it.weightKg != null }.take(30).reversed()
            Text(
                text("Weight: last 30 entries", "Peso: últimos 30 registros", "Pes: últims 30 registres", "Peso: ultime 30 misure"),
                style = MaterialTheme.typography.titleMedium,
            )
            if (values.isEmpty()) {
                Text(text("No weight data.", "Sin datos de peso.", "Sense dades de pes.", "Nessun dato sul peso."))
            } else {
                val first = values.first()
                val last = values.last()
                Text("${first.date} → ${last.date}")
                val min = values.minOf { requireNotNull(it.weightKg) }
                val max = values.maxOf { requireNotNull(it.weightKg) }
                val unit = if (pounds) "lb" else "kg"
                val factor = if (pounds) 1 / ScoreRules.POUNDS_TO_KG else 1.0
                Text("${"%.1f".format(min * factor)}–${"%.1f".format(max * factor)} $unit")
                val ink = MaterialTheme.colorScheme.primary
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val firstDay = LocalDate.parse(first.date).toEpochDay()
                    val span = (LocalDate.parse(last.date).toEpochDay() - firstDay).coerceAtLeast(1)
                    val points =
                        values.map { entry ->
                            Offset(
                                8f + ((LocalDate.parse(entry.date).toEpochDay() - firstDay).toFloat() / span) * (size.width - 16),
                                8f + (1 - ((requireNotNull(entry.weightKg) - min) / (max - min).coerceAtLeast(1.0)))
                                    .toFloat() * (size.height - 16),
                            )
                        }
                    // Points do not invent measurements between days.
                    points.forEach { drawCircle(ink, 5f, it) }
                }
            }
            val weekly = rows.groupBy { TrainingTools.week(LocalDate.parse(it.date)) }.toSortedMap(compareByDescending { it })
            weekly.entries.take(4).forEach { (week, entries) ->
                val weights = entries.mapNotNull { it.weightKg }
                val waists = entries.mapNotNull { it.waistCm }
                Text("$week · " + text("Recorded average", "Promedio registrado", "Mitjana registrada", "Media registrata"))
                if (weights.isNotEmpty()) {
                    Text(
                        "${"%.1f".format(weights.average() / if (pounds) ScoreRules.POUNDS_TO_KG else 1.0)} " +
                            "${if (pounds) "lb" else "kg"} (n=${weights.size})",
                    )
                }
                if (waists.isNotEmpty()) Text("${"%.1f".format(waists.average())} cm (n=${waists.size})")
            }
        }
        items(rows, key = { it.date }) { entry ->
            Text(entry.date, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(
                    entry.weightKg?.let {
                        "${"%.1f".format(
                            it / if (pounds) ScoreRules.POUNDS_TO_KG else 1.0,
                        )} ${if (pounds) "lb" else "kg"}"
                    },
                    entry.waistCm?.let { "$it cm" },
                ).joinToString(" · "),
            )
            Row {
                TextButton(onClick = {
                    date = entry.date
                    weight = entry.weightKg?.let { "%.2f".format(it / if (pounds) ScoreRules.POUNDS_TO_KG else 1.0) }.orEmpty()
                    waist = entry.waistCm?.toString().orEmpty()
                }) { Text(text("Edit above", "Editar arriba", "Edita a dalt", "Modifica sopra")) }
                TextButton(onClick = { deleting = entry.date }) { Text(text("Delete", "Eliminar", "Elimina", "Elimina")) }
            }
        }
    }
    deleting?.let { day ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(text("Delete $day?", "¿Eliminar $day?", "Vols eliminar $day?", "Eliminare $day?")) },
            confirmButton = {
                TextButton(onClick = {
                    model.update { it.copy(body = it.body.filterNot { row -> row.date == day }) }
                    deleting = null
                }) {
                    Text(text("Delete", "Eliminar", "Elimina", "Elimina"))
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(text("Cancel", "Cancelar", "Cancel·la", "Annulla")) } },
        )
    }
}
