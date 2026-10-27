package dev.trainingplus.feature.workouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.PbSection
import dev.trainingplus.core.domain.PersonalBest
import dev.trainingplus.core.domain.PersonalBests
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.PerformedScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

/** Results › Personal bests: running distances, lifts by family and hybrid race times. */
@Composable
internal fun PersonalBestsView(
    state: LibraryState,
    dashboard: DashboardViewModel,
    repeat: (LibraryWorkout) -> Unit,
    saveEvent: (LibraryWorkout, Boolean) -> Unit,
) {
    val spanish = state.preferences.locale == "es"
    val pounds = state.preferences.unit == "lb"
    val tracks by dashboard.runTracks.collectAsStateWithLifecycle()
    val bests by produceState<List<PersonalBest>?>(null, state.results, tracks, state.workouts) {
        value = withContext(Dispatchers.Default) { PersonalBests.compute(state.results, tracks, state.workouts) }
    }
    var adding by rememberSaveable { mutableStateOf(false) }
    val events = PersonalBests.hybridEvents(state.workouts)
    val all = bests.orEmpty()

    fun open(best: PersonalBest): (() -> Unit)? = best.resultId?.let { id -> { dashboard.detail(id) } }

    fun logEvent(
        id: String,
        name: String,
    ) {
        val saved = state.workouts.find { it.id == id }
        if (saved != null) repeat(saved) else saveEvent(PersonalBests.hybridEvent(id, name), true)
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).testTag("personal-bests"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    wording(
                        spanish,
                        "Your records from logged results and GPS runs.",
                        "Tus marcas de resultados registrados y carreras GPS.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                InfoTip(
                    wording(
                        spanish,
                        "Running bests include the fastest stretch inside longer GPS runs. Lifts use your heaviest single-movement " +
                            "load. Scanned quick logs are never ranked. Hybrid holds HYROX and any race you add, like DEKA or ATHX.",
                        "Las marcas de carrera incluyen el tramo más rápido dentro de carreras GPS largas. Los levantamientos usan " +
                            "tu carga más alta de un solo movimiento. Los registros rápidos escaneados nunca cuentan. Híbrido incluye " +
                            "HYROX y cualquier carrera que añadas, como DEKA o ATHX.",
                    ),
                )
            }
        }
        if (bests == null) {
            item { Text(wording(spanish, "Calculating…", "Calculando…")) }
            return@LazyColumn
        }
        item {
            PbCard(wording(spanish, "Running", "Carrera"), "pb-section-running") {
                PersonalBests.runTargets.forEach { target ->
                    val best = all.find { it.section == PbSection.RUNNING && it.group == target.id }
                    PbRow(
                        if (spanish) target.es else target.en,
                        best?.seconds?.let(ScoreRules::clock),
                        best?.let {
                                b ->
                            listOfNotNull(pace(b.seconds, target.metres), date(b.date, spanish), gps(b, spanish)).joinToString(" · ")
                        },
                        "pb-run-${target.id}",
                        best?.let(::open),
                    )
                }
                val longest = all.find { it.section == PbSection.RUNNING && it.group == PersonalBests.LONGEST }
                PbRow(
                    wording(spanish, "Longest distance", "Distancia más larga"),
                    longest?.metres?.let { DistanceFormat.display(it, spanish) },
                    longest?.let {
                            b ->
                        listOfNotNull(b.seconds?.let(ScoreRules::clock), date(b.date, spanish), gps(b, spanish)).joinToString(" · ")
                    },
                    "pb-run-longest",
                    longest?.let(::open),
                )
            }
        }
        listOf(
            PbSection.OLYMPIC to wording(spanish, "Weightlifting", "Halterofilia"),
            PbSection.CLASSIC_LIFTS to wording(spanish, "Classic lifts", "Levantamientos clásicos"),
        ).forEach { (section, title) ->
            item {
                PbCard(title, "pb-section-${section.name.lowercase()}") {
                    PersonalBests.liftGroups.filter { it.section == section }.forEachIndexed { index, group ->
                        if (index > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        Text(if (spanish) group.es else group.en, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        val lifts = all.filter { it.group == group.id }
                        if (lifts.isEmpty()) {
                            Text("—", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        lifts.forEach { LiftRow(it, state, spanish, pounds, ::open) }
                    }
                }
            }
        }
        val others = all.filter { it.section == PbSection.OTHER_LIFTS }
        if (others.isNotEmpty()) {
            item {
                PbCard(wording(spanish, "Other lifts", "Otros levantamientos"), "pb-section-other") {
                    others.forEach { LiftRow(it, state, spanish, pounds, ::open) }
                }
            }
        }
        item {
            PbCard(wording(spanish, "Hybrid", "Híbrido"), "pb-section-hybrid") {
                events.forEachIndexed { index, event ->
                    if (index > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    val best = all.find { it.section == PbSection.HYBRID && it.key == event.id }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            PbRow(
                                event.name,
                                best?.seconds?.let(ScoreRules::clock),
                                best?.let { b -> attempts(b, spanish) + " · " + date(b.date, spanish) },
                                "pb-event-${event.id}",
                                best?.let(::open),
                            )
                        }
                        OpenTrainingTextButton(
                            onClick = { logEvent(event.id, event.name) },
                            modifier = Modifier.testTag("pb-log-${event.id}"),
                        ) { Text(wording(spanish, "Log", "Registrar")) }
                    }
                    all.filter { it.section == PbSection.HYBRID && it.group == event.id && it.key != event.id }.forEach { sim ->
                        PbRow(
                            "↳ ${sim.label ?: sim.key}",
                            sim.seconds?.let(ScoreRules::clock),
                            wording(spanish, "Simulation", "Simulación") + " · " + date(sim.date, spanish),
                            "pb-sim-${sim.key}",
                            open(sim),
                        )
                    }
                }
                OpenTrainingOutlinedButton(
                    onClick = { adding = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("pb-add-event"),
                ) { Text(wording(spanish, "Add hybrid event", "Añadir evento híbrido")) }
            }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 24.dp)) }
    }
    if (adding) {
        AddHybridEventDialog(
            spanish,
            existing = events.map { it.name.lowercase() }.toSet(),
            dismiss = { adding = false },
        ) { name ->
            adding = false
            saveEvent(PersonalBests.hybridEvent("custom-hybrid-${UUID.randomUUID()}", name), false)
        }
    }
}

@Composable
private fun AddHybridEventDialog(
    spanish: Boolean,
    existing: Set<String>,
    dismiss: () -> Unit,
    add: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val trimmed = name.trim()
    val duplicate = trimmed.lowercase() in existing
    LocalizedBottomSheet(
        title = wording(spanish, "Add hybrid event", "Añadir evento híbrido"),
        onDismissRequest = dismiss,
        tag = "pb-event-sheet",
    ) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PersonalBests.eventSuggestions.filter { it.lowercase() !in existing }.forEach { suggestion ->
                FilterChip(trimmed == suggestion, { name = suggestion }, label = { Text(suggestion) })
            }
        }
        OutlinedTextField(
            name,
            { name = it.take(100) },
            label = { Text(wording(spanish, "Event name", "Nombre del evento")) },
            singleLine = true,
            isError = duplicate,
            supportingText =
                if (duplicate) {
                    { Text(wording(spanish, "That event already exists.", "Ese evento ya existe.")) }
                } else {
                    null
                },
            modifier = Modifier.fillMaxWidth().testTag("pb-event-name"),
        )
        Button(
            onClick = { add(trimmed) },
            enabled = trimmed.isNotEmpty() && !duplicate,
            modifier = Modifier.fillMaxWidth().testTag("pb-event-save"),
        ) { Text(wording(spanish, "Add", "Añadir")) }
    }
}

@Composable
private fun PbCard(
    title: String,
    tag: String,
    content: @Composable () -> Unit,
) {
    Card(Modifier.fillMaxWidth().testTag(tag)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun PbRow(
    label: String,
    value: String?,
    detail: String?,
    tag: String,
    onClick: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(vertical = 2.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            value ?: "—",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (value != null) FontWeight.Bold else FontWeight.Normal,
            color = if (value != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun LiftRow(
    best: PersonalBest,
    state: LibraryState,
    spanish: Boolean,
    pounds: Boolean,
    open: (PersonalBest) -> (() -> Unit)?,
) {
    val name = state.movements[best.key]?.name(spanish) ?: best.key.replace('_', ' ').replaceFirstChar { it.uppercase() }
    val reps = best.reps?.let { if (it == 1) "1RM" else wording(spanish, "$it reps", "$it reps") }
    PbRow(
        name,
        best.kg?.let { ScoreRules.summary(PerformedScore.Load(it), pounds) },
        listOfNotNull(reps, date(best.date, spanish)).joinToString(" · "),
        "pb-lift-${best.key}",
        open(best),
    )
}

private fun pace(
    seconds: Long?,
    metres: Double,
): String? = seconds?.let { "${ScoreRules.clock(Math.round(it * 1000 / metres))}/km" }

private fun gps(
    best: PersonalBest,
    spanish: Boolean,
): String? = if (best.gps) wording(spanish, "GPS", "GPS") else null

private fun attempts(
    best: PersonalBest,
    spanish: Boolean,
): String =
    if (best.attempts == 1) {
        wording(
            spanish,
            "1 race",
            "1 carrera",
        )
    } else {
        wording(spanish, "${best.attempts} races", "${best.attempts} carreras")
    }

private fun date(
    iso: String,
    spanish: Boolean,
): String =
    runCatching {
        LocalDate.parse(iso).format(DateTimeFormatter.ofPattern("d MMM yyyy", if (spanish) Locale.forLanguageTag("es") else Locale.UK))
    }.getOrDefault(iso)
