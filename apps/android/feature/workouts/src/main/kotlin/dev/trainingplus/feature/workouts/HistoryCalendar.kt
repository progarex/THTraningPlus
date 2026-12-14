package dev.trainingplus.feature.workouts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.share.ShareResultAction
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryScreen(
    state: LibraryState,
    dashboard: DashboardViewModel,
    delete: (String) -> Unit,
    repeat: (dev.trainingplus.core.model.LibraryWorkout) -> Unit,
    completeProfile: (() -> Unit)? = null,
    saveEvent: (dev.trainingplus.core.model.LibraryWorkout, Boolean) -> Unit = { _, _ -> },
    openJournal: (String) -> Unit = {},
) {
    val calendar by dashboard.calendar.collectAsStateWithLifecycle()
    val records by dashboard.records.collectAsStateWithLifecycle()
    val day by dashboard.selectedDay.collectAsStateWithLifecycle()
    val dayRows by dashboard.day.collectAsStateWithLifecycle()
    val detail by dashboard.detail.collectAsStateWithLifecycle()
    if (detail != null) {
        SessionDetail(state, requireNotNull(detail), dashboard, delete, repeat, completeProfile, openJournal)
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                !calendar && !records,
                { dashboard.calendar(false) },
                label = { Text(stringResource(R.string.history_list)) },
                modifier = Modifier.testTag("history-list"),
            )
            FilterChip(
                calendar,
                { dashboard.calendar(true) },
                label = { Text(stringResource(R.string.history_calendar)) },
                modifier = Modifier.testTag("history-calendar"),
            )
            FilterChip(
                records,
                dashboard::records,
                label = { Text(stringResource(R.string.history_records)) },
                modifier = Modifier.testTag("history-records"),
            )
        }
        if (records) {
            PersonalBestsView(state, dashboard, repeat, saveEvent)
        } else if (!calendar) {
            ResultHistory(state, delete, repeat, dashboard::detail, completeProfile = completeProfile, openJournal = openJournal)
        } else {
            MonthCalendar(dashboard)
        }
    }
    day?.let { selectedDate ->
        LocalizedBottomSheet(
            title = selectedDate,
            onDismissRequest = { dashboard.day(null) },
            tag = "day-sheet",
            closeTag = "day-close",
            scrollable = false,
        ) {
            LazyColumn(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (dayRows.isEmpty()) item { Text(stringResource(R.string.history_no_sessions)) }
                items(dayRows, key = { it.id }) { row ->
                    val result = remember(row.payload) { LibraryJson.decodeFromString<TrainingResult>(row.payload) }
                    Card(onClick = {
                        dashboard.day(null)
                        dashboard.detail(result.id)
                    }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(result.workout.name, style = MaterialTheme.typography.titleMedium)
                                    row.startedAt?.let { start ->
                                        Text(
                                            java.time.Instant.ofEpochMilli(
                                                start,
                                            ).atZone(
                                                java.time.ZoneId.of(requireNotNull(row.zoneId)),
                                            ).toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                                        )
                                    }
                                }
                                ShareResultAction(
                                    result.id,
                                    result.workout.name,
                                    state.preferences.locale == "es",
                                    state.preferences.unit == "lb",
                                )
                            }
                            Text(ScoreFormatter.session(result, state.preferences.unit == "lb", state.preferences.locale == "es"))
                            Text(result.blocks.joinToString(" · ") { it.division.name.replace('_', ' ') })
                            if (result.trackId != null) GpsBadge(state.preferences.locale == "es")
                            if (row.prCount > 0) Text("\uD83E\uDD47 ${row.prCount} PR")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthCalendar(dashboard: DashboardViewModel) {
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val firstDate by dashboard.firstDate.collectAsStateWithLifecycle()
    val savedMonth by dashboard.month.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val displayLocale = LocalConfiguration.current.locales[0]
    val last = YearMonth.from(today)
    val first = firstDate?.let { YearMonth.parse(it.take(7)).coerceAtMost(last) } ?: last
    val count = ChronoUnit.MONTHS.between(first, last).toInt() + 1
    val initial = ChronoUnit.MONTHS.between(first, YearMonth.parse(savedMonth).coerceIn(first, last)).toInt()
    val pager = rememberPagerState(initialPage = initial) { count }
    val scope = rememberCoroutineScope()
    var picker by remember { mutableStateOf(false) }
    var emptyDay by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(savedMonth, first) {
        val target = ChronoUnit.MONTHS.between(first, YearMonth.parse(savedMonth).coerceIn(first, last)).toInt()
        if (pager.currentPage != target) pager.scrollToPage(target)
    }
    LaunchedEffect(pager, first) {
        snapshotFlow { pager.settledPage }.drop(1).collect { dashboard.month(first.plusMonths(it.toLong())) }
    }
    if (picker) {
        var chosen by remember { mutableStateOf(YearMonth.parse(savedMonth).coerceIn(first, last)) }
        LocalizedBottomSheet(
            title = resources.getString(R.string.history_month_picker),
            onDismissRequest = { picker = false },
            tag = "month-sheet",
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OpenTrainingTextButton(onClick = {
                    chosen = chosen.minusYears(1).coerceAtLeast(first)
                }, enabled = chosen.year > first.year) { Text("\u2039") }
                Text(chosen.year.toString(), Modifier.padding(12.dp), style = MaterialTheme.typography.titleMedium)
                OpenTrainingTextButton(
                    onClick = { chosen = chosen.plusYears(1).coerceAtMost(last) },
                    enabled = chosen.year < last.year,
                ) { Text("\u203a") }
            }
            (1..12).chunked(4).forEach { months ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    months.forEach { month ->
                        val candidate = YearMonth.of(chosen.year, month)
                        FilterChip(
                            candidate == chosen,
                            {
                                chosen = candidate
                                dashboard.month(candidate)
                                picker = false
                            },
                            enabled = candidate in first..last,
                            label = { Text(candidate.month.getDisplayName(java.time.format.TextStyle.SHORT, displayLocale)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
    Column {
        emptyDay?.let { Text(stringResource(R.string.history_no_sessions), Modifier.padding(horizontal = 20.dp)) }
        HorizontalPager(pager, beyondViewportPageCount = 1, modifier = Modifier.fillMaxSize()) { page ->
            val month = first.plusMonths(page.toLong())
            val rows by remember(month) { dashboard.monthRows(month) }.collectAsStateWithLifecycle(emptyList())
            val counts = remember(rows) { rows.associateBy { it.localDate } }
            val locale = displayLocale
            val startOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek
            val start = month.atDay(1).minusDays(((month.atDay(1).dayOfWeek.value - startOfWeek.value + 7) % 7).toLong())
            val previousLabel = stringResource(R.string.history_previous)
            val nextLabel = stringResource(R.string.history_next)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    OpenTrainingTextButton(onClick = {
                        scope.launch {
                            pager.animateScrollToPage((page - 1).coerceAtLeast(0))
                        }
                    }, enabled = page > 0, modifier = Modifier.semantics { contentDescription = previousLabel }) { Text("\u2039") }
                    OpenTrainingTextButton(onClick = { picker = true }) {
                        Text(
                            stringResource(
                                R.string.history_month,
                                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale)),
                                rows.sumOf { it.sessions },
                            ),
                        )
                    }
                    OpenTrainingTextButton(onClick = {
                        scope.launch {
                            pager.animateScrollToPage((page + 1).coerceAtMost(count - 1))
                        }
                    }, enabled = page < count - 1, modifier = Modifier.semantics { contentDescription = nextLabel }) { Text("\u203a") }
                }
                Row {
                    (0..6).forEach { offset ->
                        Text(
                            start.plusDays(offset.toLong()).format(DateTimeFormatter.ofPattern("EEEEE", locale)),
                            Modifier.weight(1f).padding(4.dp),
                        )
                    }
                }
                (0..5).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        (0..6).forEach { weekday ->
                            val date = start.plusDays((week * 7 + weekday).toLong())
                            val entry = counts[date.toString()]
                            val sessions = entry?.sessions ?: 0
                            val isCurrent = YearMonth.from(date) == month
                            val record = (entry?.prCount ?: 0) > 0
                            val description =
                                stringResource(
                                    R.string.history_day_description,
                                    date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale)),
                                    sessions,
                                    if (record) stringResource(R.string.history_record) else "",
                                )
                            val color = MaterialTheme.colorScheme.primary
                            Box(
                                Modifier.weight(1f).heightIn(min = 56.dp)
                                    .background(
                                        color.copy(alpha = if (sessions == 0) 0f else (0.08f + sessions * 0.08f).coerceAtMost(0.55f)),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .then(if (date == today) Modifier.border(2.dp, color, RoundedCornerShape(8.dp)) else Modifier)
                                    .clickable(role = Role.Button) {
                                        if (sessions > 0) {
                                            emptyDay = null
                                            dashboard.day(date.toString())
                                        } else {
                                            emptyDay = date.toString()
                                        }
                                    }
                                    .semantics(mergeDescendants = true) { contentDescription = description },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        date.dayOfMonth.toString(),
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isCurrent) 1f else 0.38f),
                                    )
                                    if (sessions > 0) {
                                        Text(
                                            if (sessions < 3) "\u2022".repeat(sessions) else sessions.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                    if (record) Text("\uD83E\uDD47", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionDetail(
    state: LibraryState,
    id: String,
    dashboard: DashboardViewModel,
    delete: (String) -> Unit,
    repeat: (dev.trainingplus.core.model.LibraryWorkout) -> Unit,
    completeProfile: (() -> Unit)? = null,
    openJournal: (String) -> Unit = {},
) {
    val result = state.results.firstOrNull { it.id == id }
    androidx.activity.compose.BackHandler { dashboard.detail(null) }
    if (result == null) {
        Column(Modifier.padding(20.dp)) {
            Text(stringResource(R.string.history_deleted))
            OpenTrainingTextButton(onClick = { dashboard.detail(null) }) { Text(stringResource(R.string.history_back)) }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OpenTrainingTextButton(onClick = { dashboard.detail(null) }) { Text(stringResource(R.string.history_back)) }
            Text(stringResource(R.string.history_detail), Modifier.weight(1f))
            ShareResultAction(result.id, result.workout.name, state.preferences.locale == "es", state.preferences.unit == "lb")
        }
        ResultHistory(state, delete, repeat, {}, onlyId = id, completeProfile = completeProfile, openJournal = openJournal)
    }
}
