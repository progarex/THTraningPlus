package dev.trainingplus.feature.workouts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.database.DayAggregate
import dev.trainingplus.core.designsystem.LocalOpenTrainingAppearance
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.WeeklyStatsUseCase
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.share.ShareResultAction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import dev.trainingplus.core.designsystem.R as BrandR

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LastWorkoutCard(
    state: LibraryState,
    dashboard: DashboardState,
    open: (String) -> Unit,
    create: () -> Unit,
    history: () -> Unit,
    repeat: (LibraryWorkout) -> Unit,
    openJournal: (String) -> Unit = {},
) {
    val spanish = state.preferences.locale == "es"
    val pounds = state.preferences.unit == "lb"
    val colors = homeDesignColors
    val row = dashboard.latest?.takeIf { it.localDate.isNotBlank() }
    val result = remember(row?.payload) { row?.let { LibraryJson.decodeFromString<TrainingResult>(it.payload) } }
    if (result == null) {
        HomeCard {
            Text(wording(spanish, "No workouts yet", "Aún no hay entrenamientos"), style = MaterialTheme.typography.titleMedium)
            Button(onClick = create, modifier = Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp)) {
                Text(wording(spanish, "Create your first workout", "Crea tu primer entrenamiento"))
            }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HomeSectionHeader(wording(spanish, "Last workout", "Último entrenamiento")) {
            TextButton(onClick = history, modifier = Modifier.heightIn(min = 48.dp).testTag("home-history")) {
                Text(wording(spanish, "History", "Historial"), color = colors.emberInk)
                Icon(painterResource(BrandR.drawable.ic_chevron_right), null, Modifier.size(18.dp), tint = colors.emberInk)
            }
        }
        HomeCard {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(result.workout.name, style = MaterialTheme.typography.titleMedium)
                    val date = LocalDate.parse(requireNotNull(row).localDate)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            when (date) {
                                LocalDate.now() -> wording(spanish, "Today", "Hoy")
                                LocalDate.now().minusDays(1) -> wording(spanish, "Yesterday", "Ayer")
                                else ->
                                    date.format(
                                        DateTimeFormatter.ofPattern("EEE d MMM", if (spanish) Locale.forLanguageTag("es") else Locale.UK),
                                    )
                            },
                            color = colors.ink2,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        HomeChip(
                            result.blocks.map { it.division.name.replace('_', ' ') }.distinct().joinToString(" · "),
                            colors.ink,
                            colors.background,
                        )
                    }
                }
                ShareResultAction(
                    result.id,
                    result.workout.name,
                    spanish,
                    pounds,
                    Modifier.background(colors.muted, CircleShape),
                )
            }
            val resultLabel =
                when (result.workout.blocks.singleOrNull()?.effectiveScoreType) {
                    ScoreType.TIME -> wording(spanish, "Result · time", "Resultado · tiempo")
                    ScoreType.REPS -> wording(spanish, "Result · reps", "Resultado · repeticiones")
                    ScoreType.LOAD -> wording(spanish, "Result · load", "Resultado · carga")
                    else -> wording(spanish, "Result", "Resultado")
                }
            Column(Modifier.testTag("last-workout-result")) {
                Text(
                    ScoreFormatter.session(result, pounds, spanish),
                    style = if (result.blocks.size == 1) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displayMedium,
                )
                Text(resultLabel, style = MaterialTheme.typography.bodyMedium, color = colors.ink2)
            }
            if (requireNotNull(row).prCount > 0) {
                HomeChip(
                    "${row.prCount} PR",
                    colors.emberSoft,
                    colors.emberInk,
                    BrandR.drawable.ic_stat_pr,
                )
            }
            result.trackId?.let { dev.trainingplus.feature.share.ResultRouteThumbnail(it, Modifier.fillMaxWidth().height(70.dp)) }
            dev.trainingplus.feature.health.HealthJournalMetrics(result.healthConnect, state.preferences.locale)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // A Quick Journal day is never repeated as a workout; it reopens in the journal on its own date.
                val journal = QuickJournal.isJournal(result.workout)
                Button(
                    onClick = { if (journal) openJournal(result.date) else repeat(result.workout) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(if (journal) "home-open-journal" else "home-repeat"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(colors.emberSoft, colors.emberInk),
                ) {
                    Icon(
                        painterResource(if (journal) BrandR.drawable.ic_quick_journal else BrandR.drawable.ic_repeat),
                        null,
                        Modifier.size(18.dp),
                    )
                    Text(
                        if (journal) {
                            appText(state.preferences.language, "Open journal", "Abrir diario", "Obre el diari", "Apri diario")
                        } else {
                            wording(spanish, "Repeat", "Repetir")
                        },
                        Modifier.padding(start = 6.dp),
                    )
                }
                OutlinedButton(
                    onClick = { open(result.id) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("home-last-details"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, colors.line),
                ) { Text(wording(spanish, "View details", "Ver detalles"), color = colors.ink) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeeklyStatsCard(
    dashboard: DashboardState,
    viewModel: DashboardViewModel,
    calendar: () -> Unit,
    library: LibraryState,
    healthMetrics: (@Composable () -> Unit)? = null,
) {
    val periodDays by viewModel.periodDays.collectAsStateWithLifecycle()
    val spanish = library.preferences.locale == "es"
    val colors = homeDesignColors
    val sports by viewModel.sports.collectAsStateWithLifecycle()
    var showSports by remember { mutableStateOf(false) }
    if (showSports) {
        LocalizedBottomSheet(
            title = wording(spanish, "Distance by activity", "Distancia por actividad"),
            onDismissRequest = { showSports = false },
            tag = "sports-sheet",
        ) {
            sports.forEach {
                Row(Modifier.fillMaxWidth()) {
                    Text(library.movements[it.sport]?.name(spanish) ?: it.sport, Modifier.weight(1f))
                    Text(DistanceFormat.display(it.distanceM, spanish), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HomeSectionHeader(wording(spanish, "Your training", "Tu entrenamiento"))
        Row(
            Modifier.fillMaxWidth().background(colors.muted, RoundedCornerShape(14.dp)).padding(4.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            listOf(7, 30, 90).forEach { days ->
                val selected = periodDays == days
                Surface(
                    modifier =
                        Modifier.weight(1f).heightIn(min = 48.dp)
                            .selectable(
                                selected,
                                role = Role.Tab,
                                onClick = { viewModel.periodDays(days) },
                            ).testTag("dashboard-period-$days"),
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) colors.card else androidx.compose.ui.graphics.Color.Transparent,
                    shadowElevation = if (selected) 1.dp else 0.dp,
                ) {
                    Box(Modifier.padding(6.dp), contentAlignment = Alignment.Center) {
                        Text(
                            wording(spanish, "$days days", "$days días"),
                            color = if (selected) colors.ink else colors.ink2,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
        HomeCard(Modifier.testTag("dashboard-stats"), gap = 20.dp) {
            Row(
                Modifier.fillMaxWidth().heightIn(
                    min = 48.dp,
                ).clickable(onClickLabel = wording(spanish, "Open calendar", "Abrir calendario"), onClick = calendar),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(BrandR.drawable.ic_stat_active_days), null, Modifier.size(18.dp), tint = colors.ink2)
                Text(
                    wording(spanish, "Active days", "Días activos"),
                    Modifier.weight(1f).padding(start = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink2,
                )
                Text(
                    buildAnnotatedString {
                        append(dashboard.current.activeDays.toString())
                        withStyle(
                            SpanStyle(
                                fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                                fontSize = MaterialTheme.typography.labelMedium.fontSize,
                                color = colors.ink2,
                            ),
                        ) {
                            append(wording(spanish, " of $periodDays", " de $periodDays"))
                        }
                    },
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
                )
            }
            ActiveDaysStrip(dashboard.days, periodDays, spanish)
            HorizontalDivider(color = colors.line)
            val metrics =
                listOf(
                    HomeMetric(
                        wording(spanish, "Sessions", "Sesiones"),
                        BrandR.drawable.ic_stat_sessions,
                        dashboard.current.sessions.toDouble(),
                        dashboard.previous.sessions.toDouble(),
                        "count",
                    ),
                    HomeMetric(
                        wording(spanish, "Training time", "Tiempo de entrenamiento"),
                        BrandR.drawable.ic_stat_training_time,
                        dashboard.current.durationSec.toDouble(),
                        dashboard.previous.durationSec.toDouble(),
                        "time",
                    ),
                    HomeMetric(
                        wording(spanish, "Distance", "Distancia"),
                        BrandR.drawable.ic_stat_distance,
                        dashboard.current.distanceM,
                        dashboard.previous.distanceM,
                        "distance",
                    ),
                    HomeMetric(
                        "PRs",
                        BrandR.drawable.ic_stat_pr,
                        dashboard.current.prCount.toDouble(),
                        dashboard.previous.prCount.toDouble(),
                        "count",
                    ),
                )
            BoxWithConstraints(Modifier.testTag("home-metrics-grid")) {
                val largeText = LocalDensity.current.fontScale * LocalOpenTrainingAppearance.current.textScale.factor >= 1.5f
                val columns = if (largeText || maxWidth < 280.dp) 1 else 2
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    metrics.chunked(columns).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            row.forEach { metric ->
                                HomeMetricCell(
                                    metric,
                                    dashboard.previous.sessions > 0,
                                    spanish,
                                    Modifier.weight(1f).then(
                                        if (metric.kind == "distance" && metric.value > 0) {
                                            Modifier.clickable(
                                                onClickLabel = wording(spanish, "Distance by activity", "Distancia por actividad"),
                                            ) { showSports = true }
                                        } else {
                                            Modifier
                                        },
                                    ),
                                )
                            }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (dashboard.previous.sessions > 0) {
                Text(
                    wording(spanish, "Compared with the previous $periodDays days", "Comparado con los $periodDays días anteriores"),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.ink2,
                )
            }
            if (dashboard.current.missingTime > 0) {
                Text(
                    wording(spanish, "Some sessions have no duration recorded.", "Algunas sesiones no tienen duración registrada."),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.ink2,
                )
            }
            if (healthMetrics != null) {
                HorizontalDivider(color = colors.line)
                healthMetrics()
            }
        }
    }
}

private data class HomeMetric(val label: String, val icon: Int, val value: Double, val previous: Double, val kind: String)

@Composable
private fun HomeMetricCell(
    metric: HomeMetric,
    comparison: Boolean,
    spanish: Boolean,
    modifier: Modifier,
) {
    val colors = homeDesignColors

    fun format(value: Double): String =
        when (metric.kind) {
            "time" -> ScoreRules.clock(value.toLong())
            "distance" -> DistanceFormat.display(value, spanish)
            else -> value.toLong().toString()
        }
    val display = if (metric.kind == "distance" && metric.value == 0.0) "—" else format(metric.value)
    Column(
        modifier.semantics(mergeDescendants = true) {}.testTag("home-metric-${metric.icon}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(metric.icon), null, Modifier.size(18.dp), tint = colors.ink2)
            Text(metric.label, color = colors.ink2, style = MaterialTheme.typography.labelMedium)
        }
        Text(
            buildAnnotatedString {
                val unit = if (metric.kind == "distance") display.substringAfterLast(' ', "") else ""
                if (unit.isEmpty()) {
                    append(display)
                } else {
                    append(display.substringBeforeLast(' '))
                    withStyle(
                        SpanStyle(
                            fontSize = MaterialTheme.typography.titleMedium.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = colors.ink2,
                        ),
                    ) {
                        append(" $unit")
                    }
                }
            },
            style = MaterialTheme.typography.displayMedium,
        )
        if (comparison && metric.value != metric.previous && !(metric.kind == "distance" && metric.value == 0.0)) {
            val delta = WeeklyStatsUseCase.delta(metric.value, metric.previous)
            val up = delta.absolute > 0
            val percent =
                delta.percent?.let {
                    " · ${if (up) "+" else "−"}${String.format(Locale.getDefault(), "%.0f", kotlin.math.abs(it))}%"
                }.orEmpty()
            HomeChip(
                format(kotlin.math.abs(delta.absolute)) + percent,
                if (up) colors.upSoft else colors.downSoft,
                if (up) colors.up else colors.down,
                if (up) BrandR.drawable.ic_delta_up else BrandR.drawable.ic_delta_down,
                iconSize = 12.dp,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveDaysStrip(
    days: List<DayAggregate>,
    period: Int,
    spanish: Boolean,
) {
    val colors = homeDesignColors
    val today = LocalDate.now()
    val active = days.filter { it.sessions > 0 }.map { it.localDate }.toSet()
    val dates = (period - 1 downTo 0).map { today.minusDays(it.toLong()) }
    if (period == 7) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            dates.forEach { date ->
                val trained = date.toString() in active
                Column(
                    Modifier.weight(1f).semantics(mergeDescendants = true) {
                        contentDescription =
                            "$date, " +
                            wording(
                                spanish,
                                if (trained) "active" else "no activity",
                                if (trained) "activo" else "sin actividad",
                            )
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        Modifier.size(34.dp),
                        shape = CircleShape,
                        color = if (trained) colors.ember else colors.muted,
                        border = if (date == today && !trained) BorderStroke(2.dp, colors.ink) else null,
                    ) {
                        if (trained) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(painterResource(BrandR.drawable.ic_check), null, Modifier.size(16.dp), tint = colors.onEmber)
                            }
                        }
                    }
                    Text(
                        date.format(DateTimeFormatter.ofPattern("EEEEE", if (spanish) Locale.forLanguageTag("es") else Locale.UK)),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.ink2,
                    )
                }
            }
        }
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            dates.forEach { date ->
                Box(Modifier.size(10.dp).background(if (date.toString() in active) colors.ember else colors.muted, CircleShape))
            }
        }
    }
}
