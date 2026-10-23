package dev.trainingplus.feature.workouts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.WeeklyStatsUseCase
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.share.ShareResultAction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun LastWorkoutCard(
    state: LibraryState,
    dashboard: DashboardState,
    open: (String) -> Unit,
    browse: () -> Unit,
) {
    val spanish = state.preferences.locale == "es"
    val pounds = state.preferences.unit == "lb"
    val row = dashboard.latest?.takeIf { it.localDate.isNotBlank() }
    val displayLocale = LocalConfiguration.current.locales[0]
    val result = remember(row?.payload) { row?.let { LibraryJson.decodeFromString<TrainingResult>(it.payload) } }
    if (result == null) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.dashboard_empty), style = MaterialTheme.typography.titleLarge)
                OpenTrainingTextButton(onClick = browse) { Text(stringResource(R.string.dashboard_start)) }
                OpenTrainingTextButton(onClick = browse) { Text(stringResource(R.string.dashboard_browse)) }
            }
        }
    } else {
        val indexed = requireNotNull(row)
        Card(onClick = { open(result.id) }, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(R.string.dashboard_last), style = MaterialTheme.typography.titleMedium)
                    ShareResultAction(result.id, result.workout.name, spanish, pounds)
                }
                Text(result.workout.name, style = MaterialTheme.typography.titleLarge)
                val date = LocalDate.parse(indexed.localDate)
                Text(
                    when (date) {
                        LocalDate.now() -> stringResource(R.string.dashboard_today)
                        LocalDate.now().minusDays(1) -> stringResource(R.string.dashboard_yesterday)
                        else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM", displayLocale))
                    },
                )
                Text(ScoreFormatter.session(result, pounds, spanish), style = MaterialTheme.typography.headlineSmall)
                Text(result.blocks.joinToString(" · ") { it.division.name.replace('_', ' ') })
                if (indexed.prCount > 0) Text("\uD83E\uDD47 ${indexed.prCount} PR")
                result.trackId?.let { dev.trainingplus.feature.share.ResultRouteThumbnail(it, Modifier.fillMaxWidth().height(70.dp)) }
            }
        }
    }
}

@Composable
internal fun WeeklyStatsCard(
    dashboard: DashboardState,
    viewModel: DashboardViewModel,
    calendar: () -> Unit,
    library: LibraryState,
) {
    val rolling by viewModel.rolling.collectAsStateWithLifecycle()
    val sports by viewModel.sports.collectAsStateWithLifecycle()
    var showSports by remember { mutableStateOf(false) }
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    if (showSports) {
        AlertDialog(
            onDismissRequest = { showSports = false },
            title = { Text(resources.getString(R.string.dashboard_breakdown)) },
            text = {
                Column {
                    sports.forEach { sport ->
                        Text(
                            "${library.movements[sport.sport]?.name(library.preferences.locale == "es") ?: sport.sport}: ${String.format(
                                Locale.getDefault(),
                                "%.0f m",
                                sport.distanceM,
                            )}",
                        )
                    }
                    if (sports.isEmpty()) Text("0 m")
                }
            },
            confirmButton = {
                OpenTrainingTextButton(
                    onClick = { showSports = false },
                ) { Text(resources.getString(R.string.search_close)) }
            },
        )
    }
    val signal = MaterialTheme.colorScheme.primary
    val neutral = MaterialTheme.colorScheme.onSurfaceVariant
    Card(onClick = calendar, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.dashboard_week), style = MaterialTheme.typography.titleLarge)
            Column {
                FilterChip(!rolling, { viewModel.rolling(false) }, label = { Text(stringResource(R.string.dashboard_wtd)) })
                FilterChip(rolling, { viewModel.rolling(true) }, label = { Text(stringResource(R.string.dashboard_rolling)) })
            }
            val now = dashboard.current
            val old = dashboard.previous
            val metrics =
                listOf(
                    Triple(R.string.dashboard_sessions, now.sessions.toDouble(), old.sessions.toDouble()),
                    Triple(R.string.dashboard_days, now.activeDays.toDouble(), old.activeDays.toDouble()),
                    Triple(R.string.dashboard_time, now.durationSec.toDouble(), old.durationSec.toDouble()),
                    Triple(R.string.dashboard_distance, now.distanceM, old.distanceM),
                    Triple(R.string.dashboard_prs, now.prCount.toDouble(), old.prCount.toDouble()),
                )
            metrics.forEach { (label, current, previous) ->
                val delta = WeeklyStatsUseCase.delta(current, previous)

                fun value(number: Double): String =
                    when (label) {
                        R.string.dashboard_time -> ScoreRules.clock(number.toLong().coerceAtLeast(0))
                        R.string.dashboard_distance -> String.format(Locale.getDefault(), "%.0f m", number)
                        else -> number.toLong().toString()
                    }
                Row(
                    Modifier.fillMaxWidth().then(
                        if (label == R.string.dashboard_distance) {
                            Modifier.clickable {
                                showSports = true
                            }
                        } else {
                            Modifier
                        },
                    ),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(label), style = MaterialTheme.typography.labelMedium)
                        Text(value(current), style = MaterialTheme.typography.titleLarge)
                    }
                    val change =
                        if (previous == 0.0) {
                            stringResource(R.string.dashboard_new)
                        } else {
                            "${if (delta.absolute > 0) {
                                "\u25b2"
                            } else if (delta.absolute < 0) {
                                "\u25bc"
                            } else {
                                "="
                            }} ${value(
                                kotlin.math.abs(delta.absolute),
                            )} (${String.format(Locale.getDefault(), "%+.0f%%", delta.percent ?: 0.0)})"
                        }
                    Text(change, color = if (delta.absolute > 0) signal else neutral)
                }
            }
            if (now.missingTime > 0) Text(stringResource(R.string.dashboard_unknown_time), style = MaterialTheme.typography.bodySmall)
            val periods = WeeklyStatsUseCase.periods(LocalDate.now(), Locale.getDefault(), rolling)
            val current =
                (0..6).map {
                        day ->
                    dashboard.days.firstOrNull { it.localDate == periods.current.start.plusDays(day.toLong()).toString() }?.sessions ?: 0
                }
            val previous =
                (0..6).map {
                        day ->
                    val date = periods.previous.start.plusDays(day.toLong()).toString()
                    dashboard.previousDays.firstOrNull { it.localDate == date }?.sessions ?: 0
                }
            val description =
                (0..6).joinToString(
                    "; ",
                ) { "${periods.current.start.plusDays(it.toLong())}: ${current[it]} / ${previous[it]}" }
            Canvas(Modifier.fillMaxWidth().height(90.dp).semantics { contentDescription = description }) {
                val max = (current + previous).maxOrNull()?.coerceAtLeast(1) ?: 1
                val slot = size.width / 7
                current.indices.forEach { index ->
                    val x = index * slot + slot * 0.15f
                    val ghost = size.height * previous[index] / max
                    val height = size.height * current[index] / max
                    drawRect(signal.copy(alpha = 0.18f), Offset(x, size.height - ghost), Size(slot * 0.7f, ghost))
                    drawRect(signal, Offset(x + slot * 0.15f, size.height - height), Size(slot * 0.4f, height))
                }
            }
        }
    }
}
