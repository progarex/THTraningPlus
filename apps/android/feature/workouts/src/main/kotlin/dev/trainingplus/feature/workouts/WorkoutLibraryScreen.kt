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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.SearchSort
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.NumberFormat
import java.util.Locale

@Composable
fun WorkoutLibraryScreen(
    state: LibraryState,
    spanish: Boolean,
    pounds: Boolean,
    retry: () -> Unit,
    search: SearchViewModel,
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
        LibraryContent(state, spanish, pounds, retry, search, log, live)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryContent(
    state: LibraryState,
    spanish: Boolean,
    pounds: Boolean,
    retry: () -> Unit,
    search: SearchViewModel,
    log: (LibraryWorkout) -> Unit,
    live: (LibraryWorkout) -> Unit,
) {
    val ui by search.state.collectAsStateWithLifecycle()
    val query by search.query.collectAsStateWithLifecycle()
    val selected by search.selected.collectAsStateWithLifecycle()
    var showFilters by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState(search.scrollIndex, search.scrollOffset)
    LaunchedEffect(state) { search.bind(state) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .distinctUntilChanged().collect { (index, offset) -> search.scroll(index, offset) }
    }
    val workout = state.workouts.firstOrNull { it.id == selected }
    BackHandler(workout != null) { search.select(null) }
    if (workout != null) {
        LibraryPrescription(workout, state, spanish, pounds, { log(workout) }, { live(workout) }) { search.select(null) }
        return
    }
    val results = ui.results
    if (showFilters) {
        LocalizedBottomSheet(onDismissRequest = { showFilters = false }) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryFilter(
                    stringResource(R.string.library_score_filter),
                    ui.filters.score,
                    state.workouts.flatMap {
                        it.blocks
                    }.map { it.effectiveScoreType.name }.distinct().sorted(),
                ) { search.filter("score", it) }
                LibraryFilter(stringResource(R.string.search_duration), ui.filters.duration, listOf("short", "medium", "long")) {
                    search.filter("duration", it)
                }

                Text(stringResource(R.string.search_equipment))
                FilterChip(ui.filters.equipment != null, {
                    search.filter("equipment", if (ui.filters.equipment == null) "UNKNOWN" else null)
                }, label = { Text(stringResource(R.string.search_unknown_equipment)) })
                Text(stringResource(R.string.search_equipment_note), style = MaterialTheme.typography.bodySmall)
                FilterChip(
                    ui.filters.logged,
                    { search.logged(!ui.filters.logged) },
                    label = { Text(stringResource(R.string.search_logged)) },
                )
                FilterChip(ui.filters.hasPr, { search.pr(!ui.filters.hasPr) }, label = { Text(stringResource(R.string.search_pr)) })
                OpenTrainingTextButton(onClick = { search.clear() }) { Text(stringResource(R.string.search_clear)) }
                OpenTrainingOutlinedButton(onClick = { showFilters = false }) { Text(stringResource(R.string.search_close)) }
            }
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).testTag("library-feed"),
        state = listState,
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
                onValueChange = search::text,
                label = { Text(stringResource(R.string.library_search)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                colors = trainingFieldColors(),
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
                    FilterChip(
                        selected = ui.filters.category == key,
                        onClick = { search.category(key) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OpenTrainingOutlinedButton(
                    onClick = { showFilters = true },
                ) { Text(stringResource(R.string.search_filters, ui.filters.count)) }
                var sorting by remember { mutableStateOf(false) }
                Column {
                    OpenTrainingOutlinedButton(onClick = { sorting = true }) { Text(stringResource(R.string.search_sort)) }
                    DropdownMenu(sorting, { sorting = false }) {
                        SearchSort.entries.forEach { sort ->
                            DropdownMenuItem(text = {
                                Text(
                                    stringResource(
                                        when (sort) {
                                            SearchSort.NAME -> R.string.search_sort_name
                                            SearchSort.RECENT -> R.string.search_sort_recent
                                            SearchSort.MOST_LOGGED -> R.string.search_sort_count
                                        },
                                    ),
                                )
                            }, onClick = {
                                search.sort(sort)
                                sorting = false
                            })
                        }
                    }
                }
            }
            val categoryLabel =
                when (ui.filters.category) {
                    "GIRL" -> R.string.library_girl
                    "HERO" -> R.string.library_hero
                    "CLASSIC" -> R.string.library_classic
                    "HYROX_SIM" -> R.string.library_hyrox
                    "RUNNING" -> R.string.library_running
                    "STRENGTH_TEST" -> R.string.library_strength
                    "ENGINE" -> R.string.library_engine
                    else -> R.string.library_all
                }
            Text("${stringResource(R.string.search_count, results.size)} · ${stringResource(categoryLabel)}")
        }
        state.drafts.values.filter { draft -> results.any { it.id == draft.workout.id } }.forEach { draft ->
            item(key = "draft-${draft.workout.id}") {
                OpenTrainingOutlinedButton(onClick = { log(draft.workout) }) {
                    Text("${wording(spanish, "Resume draft", "Continuar borrador")}: ${draft.workout.name}")
                }
            }
        }
        if (!state.loading && state.error == null && results.isEmpty()) {
            item {
                Text(stringResource(R.string.search_no_matches))
                OpenTrainingOutlinedButton(onClick = search::clear) { Text(stringResource(R.string.search_clear)) }
            }
        }
        items(results, key = { it.id }) { row ->
            Card(onClick = { search.select(row.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(row.name, style = MaterialTheme.typography.titleLarge)
                    if (row.supportsGps) GpsBadge(spanish)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            if (row.blocks.any { it.format == dev.trainingplus.core.model.WorkoutFormat.STRENGTH }) {
                                Icons.Default.Star
                            } else if (row.supportsGps) {
                                Icons.Default.Place
                            } else {
                                Icons.Default.DateRange
                            },
                            contentDescription = null,
                        )
                        Text(row.blocks.joinToString(" · ") { it.effectiveScoreType.name.replace('_', ' ') })
                    }
                    Text(
                        row.blocks.firstOrNull()?.repScheme?.joinToString("-").orEmpty() + " · " +
                            row.blocks.flatMap { it.items }.map { state.movements[it.movement]?.name(spanish) ?: it.movement }
                                .distinct().joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    val logged =
                        remember(
                            row.id,
                            state.results,
                        ) { state.results.filter { it.workout.id == row.id }.sortedByDescending { it.savedAt } }
                    logged.firstOrNull()?.let { latest ->
                        latest.blocks.indices.forEach { index ->
                            val comparable = logged.filter { ScoreRules.comparable(latest, it, index) }
                            val best =
                                comparable.reduce { best, candidate ->
                                    val compared =
                                        ScoreRules.compare(
                                            latest.workout.blocks[index],
                                            candidate.blocks[index].score,
                                            best.blocks[index].score,
                                        )
                                    if (compared == 1) candidate else best
                                }
                            Text(
                                "${if (ScoreRules.isPr(
                                        best,
                                        index,
                                        logged,
                                    )
                                ) {
                                    "\uD83E\uDD47 "
                                } else {
                                    ""
                                }}${ScoreFormatter.block(
                                    best.workout.blocks[index],
                                    best.blocks[index].score,
                                    pounds,
                                    spanish,
                                )} · ${best.blocks[index].division.name}",
                            )
                        }
                    }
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
            dev.trainingplus.feature.share.ClubBranding(workout.clubProvenance, spanish)
            Text(stringResource(R.string.library_read_only))
            OpenTrainingOutlinedButton(onClick = log) { Text(wording(spanish, "Log result", "Registrar resultado")) }
            if (workout.supportsGps) {
                OpenTrainingOutlinedButton(onClick = live, modifier = Modifier.testTag("library-track-live")) {
                    TrackLiveLabel(spanish)
                }
            }
            workout.description?.let { Text(it) }
            MuscleEducationNote(spanish)
            WorkoutMuscleGroups(workout.blocks.flatMap { it.items }.map { it.movement }, spanish)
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
                        Text(
                            state.movements[item.movement]?.name(spanish) ?: item.movement,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        PrescriptionQuantities(item, female, pounds)
                        MuscleGroups(item.movement, spanish)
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
internal fun PrescriptionQuantities(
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
