package dev.trainingplus.feature.workouts

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import java.text.NumberFormat
import java.util.Locale

@Composable
fun WorkoutLibraryScreen(
    state: LibraryState,
    spanish: Boolean,
    pounds: Boolean,
    retry: () -> Unit,
    log: (LibraryWorkout) -> Unit = {},
    live: (LibraryWorkout) -> Unit = {},
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val localizedContext =
        remember(context, configuration, spanish) {
            context.createConfigurationContext(
                Configuration(configuration).apply {
                    setLocale(Locale(if (spanish) "es" else "en"))
                },
            )
        }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedContext.resources.configuration,
    ) {
        LibraryContent(state, spanish, pounds, retry, log, live)
    }
}

@Composable
private fun LibraryContent(
    state: LibraryState,
    spanish: Boolean,
    pounds: Boolean,
    retry: () -> Unit,
    log: (LibraryWorkout) -> Unit,
    live: (LibraryWorkout) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var score by rememberSaveable { mutableStateOf<String?>(null) }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val workout = state.workouts.firstOrNull { it.id == selected }
    BackHandler(workout != null) { selected = null }
    if (workout != null) {
        LibraryPrescription(workout, state, spanish, pounds, { log(workout) }, { live(workout) }) { selected = null }
        return
    }
    val results = remember(state, query, category, score, tag) { state.find(query, category, score, tag) }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.curated_library), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.library_count, state.workouts.size))
        }
        if (state.loading) item { CircularProgressIndicator() }
        state.error?.let { error ->
            item {
                Text(stringResource(R.string.library_error, error), color = MaterialTheme.colorScheme.error)
                OpenTrainingOutlinedButton(onClick = retry) { Text(stringResource(R.string.library_retry)) }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.library_search)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val categories =
                    listOf(
                        null to R.string.library_all,
                        "GIRL" to R.string.library_girl,
                        "HERO" to R.string.library_hero,
                        "CLASSIC" to R.string.library_classic,
                        "HYROX_SIM" to R.string.library_hyrox,
                        "RUNNING" to R.string.library_running,
                        "STRENGTH_TEST" to R.string.library_strength,
                        "ENGINE" to R.string.library_engine,
                    )
                categories.forEach { (key, label) ->
                    FilterChip(selected = category == key, onClick = { category = key }, label = { Text(stringResource(label)) })
                }
            }
        }
        item {
            LibraryFilter(
                stringResource(R.string.library_score_filter),
                score,
                state.workouts.flatMap { it.blocks }.map { it.effectiveScoreType.name }.distinct().sorted(),
            ) { score = it }
            LibraryFilter(
                stringResource(R.string.library_tag_filter),
                tag,
                state.workouts.flatMap { it.tags }.distinct().sorted(),
            ) { tag = it }
        }
        state.drafts.values.filter { draft -> query.isNotBlank() && results.any { it.id == draft.workout.id } }.forEach { draft ->
            item(key = "draft-${draft.workout.id}") {
                OpenTrainingOutlinedButton(onClick = { log(draft.workout) }) {
                    Text("${wording(spanish, "Resume draft", "Continuar borrador")}: ${draft.workout.name}")
                }
            }
        }
        if (query.isBlank()) {
            item {
                Text(
                    wording(
                        spanish,
                        "Search to find a workout. Nothing is listed until you search.",
                        "Busca un entrenamiento. No se muestran resultados hasta buscar.",
                    ),
                )
            }
        } else if (!state.loading && state.error == null && results.isEmpty()) {
            item { Text(stringResource(R.string.library_empty)) }
        }
        items(results, key = { it.id }) { row ->
            Card(onClick = { selected = row.id }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(row.name, style = MaterialTheme.typography.titleLarge)
                    if (row.supportsGps) GpsBadge(spanish)
                    Text(row.blocks.joinToString(" · ") { it.effectiveScoreType.name.replace('_', ' ') })
                    Text(
                        row.blocks.flatMap { it.items }.map { state.movements.getValue(it.movement).name(spanish) }
                            .distinct().joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (row.category == "HYROX_SIM") Text(stringResource(R.string.library_disclaimer))
                }
            }
        }
    }
}

@Composable
private fun LibraryFilter(
    label: String,
    selected: String?,
    options: List<String>,
    select: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Column {
        OpenTrainingOutlinedButton(onClick = { open = true }) {
            Text("$label: ${selected ?: stringResource(R.string.library_all)}")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.library_all)) },
                onClick = {
                    select(null)
                    open = false
                },
            )
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = {
                    select(option)
                    open = false
                })
            }
        }
    }
}

@Composable
private fun LibraryPrescription(
    workout: LibraryWorkout,
    state: LibraryState,
    spanish: Boolean,
    pounds: Boolean,
    log: () -> Unit,
    live: () -> Unit,
    back: () -> Unit,
) {
    var female by rememberSaveable(workout.id, state.profile?.rxSex) {
        mutableStateOf(state.profile?.rxSex == dev.trainingplus.core.model.RxSex.FEMALE)
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OpenTrainingTextButton(onClick = back) { Text(stringResource(R.string.library_back)) }
            Text(workout.name, style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.library_read_only))
            OpenTrainingOutlinedButton(onClick = log) { Text(wording(spanish, "Log result", "Registrar resultado")) }
            if (workout.supportsGps) {
                GpsBadge(spanish)
                OpenTrainingOutlinedButton(onClick = live) { Text(wording(spanish, "Live tracking", "Seguimiento en vivo")) }
            }
            workout.description?.let { Text(it) }
            if (workout.category == "HYROX_SIM") Text(stringResource(R.string.library_disclaimer))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !female, onClick = { female = false }, label = { Text(stringResource(R.string.library_male_rx)) })
                FilterChip(selected = female, onClick = { female = true }, label = { Text(stringResource(R.string.library_female_rx)) })
            }
            workout.optionalVestKg?.let {
                Text(stringResource(R.string.library_optional_vest, formatLoad(it, female, pounds)))
            }
        }
        items(workout.blocks) { block ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(block.label ?: block.format.name, style = MaterialTheme.typography.titleLarge)
                    Text(block.effectiveScoreType.name.replace('_', ' '))
                    block.rounds?.let { Text(stringResource(R.string.library_rounds, it)) }
                    block.repScheme?.let { Text(stringResource(R.string.library_rep_scheme, it.joinToString("-"))) }
                    block.timeCapSec?.let { Text(stringResource(R.string.library_cap, it)) }
                    block.durationSec?.let { Text(stringResource(R.string.library_duration, it)) }
                    block.intervalSec?.let { Text(stringResource(R.string.library_interval, it)) }
                    block.restBetweenRoundsSec?.let { Text(stringResource(R.string.library_rest, it)) }
                    block.items.forEach { item ->
                        Text(state.movements.getValue(item.movement).name(spanish), style = MaterialTheme.typography.titleMedium)
                        PrescriptionQuantities(item, female, pounds)
                    }
                    block.note?.let { Text(it) }
                }
            }
        }
    }
}

@Composable
private fun number(value: Double): String = NumberFormat.getNumberInstance(LocalConfiguration.current.locales[0]).format(value)

@Composable
private fun formatLoad(
    load: RxLoad,
    female: Boolean,
    pounds: Boolean,
): String {
    val kg = if (female) load.female else load.male
    return "${number(if (pounds) kg / 0.45359237 else kg)} ${if (pounds) "lb" else "kg"}"
}

@Composable
private fun PrescriptionQuantities(
    item: Prescription,
    female: Boolean,
    pounds: Boolean,
) {
    item.reps?.let { Text(stringResource(R.string.library_reps, it)) }
    item.distanceM?.let { Text("${number(it)} m") }
    item.calories?.let { Text("$it cal") }
    item.durationSec?.let { Text("$it s") }
    item.rxLoadKg?.let { Text(formatLoad(it, female, pounds)) }
    item.relativeLoad?.let { Text(stringResource(R.string.library_bodyweight, number(it.factor))) }
    item.rxBoxCm?.let { Text(stringResource(R.string.library_box, number(if (female) it.female else it.male))) }
    item.note?.let { Text(it) }
}
