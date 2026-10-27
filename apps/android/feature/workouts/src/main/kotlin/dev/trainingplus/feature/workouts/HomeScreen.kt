package dev.trainingplus.feature.workouts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.designsystem.LocalOpenTrainingAppearance
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.HomeTrainingFacts
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.ProgramContext
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import dev.trainingplus.core.designsystem.R as BrandR

@Composable
internal fun GpsBadge(spanish: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Default.LocationOn, contentDescription = wording(spanish, "GPS tracking", "Seguimiento GPS"))
        Text("GPS")
    }
}

@Composable
internal fun TrackLiveLabel(spanish: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Default.LocationOn, contentDescription = wording(spanish, "GPS tracking", "Seguimiento GPS"))
        Text(wording(spanish, "Track live", "Seguir en vivo"))
    }
}

@Composable
internal fun HomeScreen(
    state: LibraryState,
    find: () -> Unit,
    create: () -> Unit,
    live: (LibraryWorkout?) -> Unit,
    resume: (LibraryWorkout) -> Unit,
    activeTracking: Boolean,
    dashboard: DashboardState,
    dashboardViewModel: DashboardViewModel,
    detail: (String) -> Unit,
    calendar: () -> Unit,
    clubs: () -> Unit,
    scan: () -> Unit = {},
    competition: () -> Unit = {},
    clubsLive: Boolean = false,
    clock: () -> Unit = {},
    history: () -> Unit = calendar,
    today: FollowedProgram? = null,
    startProgramSession: (LibraryWorkout, ProgramContext) -> Unit = { _, _ -> },
    openProgram: (String) -> Unit = {},
) {
    val spanish = state.preferences.locale == "es"
    val colors = homeDesignColors
    val largeText = LocalDensity.current.fontScale * LocalOpenTrainingAppearance.current.textScale.factor >= 1.5f
    var more by rememberSaveable { mutableStateOf(false) }
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            delay(60_000)
            value = LocalDateTime.now()
        }
    }
    val activeDates by dashboardViewModel.activeDates.collectAsStateWithLifecycle()
    val streak = HomeTrainingFacts.streak(activeDates.map { LocalDate.parse(it.localDate) }.toSet(), now.toLocalDate())
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).testTag("home-feed"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp),
    ) {
        item {
            Column(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", if (spanish) Locale.forLanguageTag("es") else Locale.UK)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink2,
                )
                Text(
                    HomeTrainingFacts.greeting(now.hour, state.profile?.name.orEmpty(), spanish),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.testTag("home-greeting"),
                )
                if (streak >= 2) {
                    HomeChip(
                        wording(spanish, "$streak-day streak", "Racha de $streak días"),
                        colors.emberSoft,
                        colors.emberInk,
                        BrandR.drawable.ic_streak,
                        Modifier.heightIn(min = 28.dp),
                    )
                }
            }
        }
        if (today != null) {
            item {
                val workouts = remember(state.workouts) { state.workouts.associateBy { it.id } }
                HomeTodayCard(today, workouts, spanish, startProgramSession) { openProgram(today.program.id) }
            }
        }
        item {
            Surface(
                onClick = { live(null) },
                shape = RoundedCornerShape(24.dp),
                color = colors.ember,
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("home-track-live"),
            ) {
                Row(
                    Modifier.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HomeIconBox(BrandR.drawable.ic_track_live, Color.White.copy(alpha = .2f), colors.onEmber, 52.dp, 28.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            wording(
                                spanish,
                                if (activeTracking) "Return to tracking" else "Track live",
                                if (activeTracking) "Volver al seguimiento" else "Seguir en vivo",
                            ),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            wording(spanish, "Start a session and record as you go", "Inicia una sesión y registra tu recorrido"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onEmber.copy(alpha = .9f),
                        )
                    }
                    Box(Modifier.size(44.dp).background(colors.onEmber, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(painterResource(BrandR.drawable.ic_play), null, Modifier.size(20.dp), tint = colors.ember)
                    }
                }
            }
        }
        item {
            val actions =
                listOf(
                    Triple(wording(spanish, "New workout", "Nuevo entrenamiento"), BrandR.drawable.ic_new_workout, create),
                    Triple(wording(spanish, "Find workout", "Buscar entrenamiento"), BrandR.drawable.ic_find_workout, find),
                    Triple(wording(spanish, "More tools", "Más herramientas"), BrandR.drawable.ic_more_tools, { more = !more }),
                )
            val tile: @Composable (Int, Modifier) -> Unit = { index, modifier ->
                val action = actions[index]
                HomeActionTile(
                    action.first,
                    action.second,
                    if (index == 2) colors.muted else colors.emberSoft,
                    if (index == 2) colors.ink else colors.emberInk,
                    action.third,
                    modifier.testTag(listOf("home-create", "home-find", "home-more")[index]),
                )
            }
            if (largeText) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    actions.indices.forEach { tile(it, Modifier.fillMaxWidth()) }
                }
            } else {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    actions.indices.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
        if (more) {
            item {
                val tools =
                    listOf(
                        Triple(wording(spanish, "Workout timer", "Temporizador"), BrandR.drawable.ic_stat_training_time, clock),
                        Triple(
                            wording(spanish, "Scan workout", "Escanear entrenamiento"),
                            BrandR.drawable.ic_scan_workout,
                            scan,
                        ),
                        Triple(
                            wording(spanish, "Competition recording", "Grabación de competición"),
                            BrandR.drawable.ic_record_workout,
                            competition,
                        ),
                    )
                val tile: @Composable (Int, Modifier) -> Unit = { index, modifier ->
                    val tool = tools[index]
                    HomeActionTile(
                        tool.first,
                        tool.second,
                        colors.emberSoft,
                        colors.emberInk,
                        tool.third,
                        modifier.testTag(listOf("home-clock", "home-scan", "home-competition")[index]),
                    )
                }
                if (largeText) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        tools.indices.forEach { tile(it, Modifier.fillMaxWidth()) }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        tools.indices.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        }
        if (clubsLive) {
            item {
                Button(onClick = clubs, modifier = Modifier.fillMaxWidth().testTag("home-clubs")) {
                    Text(wording(spanish, "Discover clubs", "Descubrir clubes"))
                }
            }
        }
        item {
            Column(Modifier.padding(top = 16.dp)) {
                LastWorkoutCard(state, dashboard, detail, create, history, resume)
            }
        }
        item {
            Column(Modifier.padding(top = 16.dp)) {
                WeeklyStatsCard(dashboard, dashboardViewModel, calendar, state)
            }
        }
        state.drafts.values.forEach { draft ->
            item(key = "resume-${draft.workout.id}") {
                Button(onClick = { resume(draft.workout) }, modifier = Modifier.fillMaxWidth()) {
                    Text("${wording(spanish, "Resume draft", "Continuar borrador")}: ${draft.workout.name}")
                }
            }
        }
    }
}
