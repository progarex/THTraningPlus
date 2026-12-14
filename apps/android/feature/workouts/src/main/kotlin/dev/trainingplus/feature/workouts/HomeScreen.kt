package dev.trainingplus.feature.workouts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.designsystem.LocalOpenTrainingAppearance
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.HomeTrainingFacts
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.ProgramContext
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import dev.trainingplus.core.designsystem.R as BrandR

@Composable
internal fun GpsBadge(spanish: Boolean) {
    val language = currentAppLanguage()
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            Icons.Default.LocationOn,
            contentDescription = appText(language, "GPS tracking", "Seguimiento GPS", "Seguiment GPS", "Tracciamento GPS"),
        )
        Text("GPS")
    }
}

@Composable
internal fun TrackLiveLabel(spanish: Boolean) {
    val language = currentAppLanguage()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            Icons.Default.LocationOn,
            contentDescription = appText(language, "GPS tracking", "Seguimiento GPS", "Seguiment GPS", "Tracciamento GPS"),
        )
        Text(appText(language, "Track live", "Seguir en vivo", "Seguiment en directe", "Traccia in diretta"))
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
    rmCalculator: () -> Unit,
    routineSuggestion: () -> Unit = {},
    strengthSets: () -> Unit = {},
    weeklyGoals: () -> Unit = {},
    bodyMeasurements: () -> Unit = {},
    materialProfiles: () -> Unit = {},
    scan: () -> Unit = {},
    competition: () -> Unit = {},
    clubsLive: Boolean = false,
    clock: () -> Unit = {},
    history: () -> Unit = calendar,
    today: FollowedProgram? = null,
    startProgramSession: (LibraryWorkout, ProgramContext) -> Unit = { _, _ -> },
    openProgram: (String) -> Unit = {},
    goalSnapshot: WeeklyGoalSnapshot? = null,
    healthMetrics: (@Composable () -> Unit)? = null,
    journal: () -> Unit = {},
    journalDay: (String) -> Unit = { journal() },
) {
    val spanish = state.preferences.locale == "es"
    val language = state.preferences.language
    val locale = LocalConfiguration.current.locales[0]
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
                    now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink2,
                )
                Text(
                    when (language) {
                        AppLanguage.CATALAN ->
                            (
                                if (now.hour < 12) {
                                    "Bon dia"
                                } else if (now.hour < 20) {
                                    "Bona tarda"
                                } else {
                                    "Bona nit"
                                }
                            ) +
                                state.profile?.name.orEmpty().takeIf(String::isNotBlank)?.let { ", $it" }.orEmpty()
                        AppLanguage.ITALIAN ->
                            (
                                if (now.hour < 12) {
                                    "Buongiorno"
                                } else if (now.hour < 18) {
                                    "Buon pomeriggio"
                                } else {
                                    "Buonasera"
                                }
                            ) +
                                state.profile?.name.orEmpty().takeIf(String::isNotBlank)?.let { ", $it" }.orEmpty()
                        else -> HomeTrainingFacts.greeting(now.hour, state.profile?.name.orEmpty(), spanish)
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.testTag("home-greeting"),
                )
                if (streak >= 2) {
                    HomeChip(
                        appText(
                            language,
                            "$streak-day streak",
                            "Racha de $streak días",
                            "$streak dies seguits",
                            "$streak giorni consecutivi",
                        ),
                        colors.emberSoft,
                        colors.emberInk,
                        BrandR.drawable.ic_streak,
                        Modifier.heightIn(min = 28.dp),
                    )
                }
            }
        }
        if (goalSnapshot != null) {
            item {
                WeeklyGoalCard(goalSnapshot, language, Modifier.testTag("home-weekly-goal"), weeklyGoals)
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
                            appText(
                                language,
                                if (activeTracking) "Return to tracking" else "Track live",
                                if (activeTracking) "Volver al seguimiento" else "Seguir en vivo",
                                if (activeTracking) "Torna al seguiment" else "Seguiment en directe",
                                if (activeTracking) "Torna al tracciamento" else "Traccia in diretta",
                            ),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            appText(
                                language,
                                "Start a session and record as you go",
                                "Inicia una sesión y registra tu recorrido",
                                "Comença una sessió i registra el recorregut",
                                "Inizia una sessione e registra il percorso",
                            ),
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
                    Triple(
                        appText(language, "Quick Journal", "Diario rápido", "Diari ràpid", "Diario rapido"),
                        BrandR.drawable.ic_quick_journal,
                        journal,
                    ),
                    Triple(
                        appText(language, "Find workout", "Buscar entrenamiento", "Cerca un entrenament", "Cerca allenamento"),
                        BrandR.drawable.ic_find_workout,
                        find,
                    ),
                    Triple(
                        appText(
                            language,
                            "More tools",
                            "Más herramientas",
                            "Més eines",
                            "Altri strumenti",
                        ),
                        BrandR.drawable.ic_more_tools,
                        {
                            more = !more
                        },
                    ),
                )
            val tile: @Composable (Int, Modifier) -> Unit = { index, modifier ->
                val action = actions[index]
                HomeActionTile(
                    action.first,
                    action.second,
                    if (index == 2) colors.muted else colors.emberSoft,
                    if (index == 2) colors.ink else colors.emberInk,
                    action.third,
                    modifier.testTag(listOf("home-journal", "home-find", "home-more")[index]),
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
                        Triple(
                            appText(language, "New workout", "Nuevo entrenamiento", "Nou entrenament", "Nuovo allenamento"),
                            BrandR.drawable.ic_new_workout,
                            create,
                        ),
                        Triple(
                            appText(language, "Workout timer", "Temporizador", "Cronòmetre", "Timer allenamento"),
                            BrandR.drawable.ic_stat_training_time,
                            clock,
                        ),
                        Triple(
                            appText(language, "Scan workout", "Escanear entrenamiento", "Escaneja un entrenament", "Scansiona allenamento"),
                            BrandR.drawable.ic_scan_workout,
                            scan,
                        ),
                        Triple(
                            appText(
                                language,
                                "Competition recording",
                                "Grabación de competición",
                                "Gravació de competició",
                                "Registrazione gara",
                            ),
                            BrandR.drawable.ic_record_workout,
                            competition,
                        ),
                        Triple(
                            appText(language, "RM calculator", "Calculadora RM", "Calculadora RM", "Calcolatrice RM"),
                            BrandR.drawable.ic_tool_rm,
                            rmCalculator,
                        ),
                        Triple(
                            appText(
                                language,
                                "Routine suggestion",
                                "Sugerencia de Rutina",
                                "Suggeriment de rutina",
                                "Suggerimento routine",
                            ),
                            BrandR.drawable.ic_tool_suggestion,
                            routineSuggestion,
                        ),
                        Triple(
                            appText(language, "Strength sets", "Fuerza por series", "Força per sèries", "Forza per serie"),
                            BrandR.drawable.ic_tool_strength,
                            strengthSets,
                        ),
                        Triple(
                            appText(language, "Weekly goals", "Objetivos semanales", "Objectius setmanals", "Obiettivi settimanali"),
                            BrandR.drawable.ic_tool_goals,
                            weeklyGoals,
                        ),
                        Triple(
                            appText(language, "Weight & measurements", "Peso y medidas", "Pes i mesures", "Peso e misure"),
                            BrandR.drawable.ic_tool_body,
                            bodyMeasurements,
                        ),
                        Triple(
                            appText(language, "My equipment", "Mi material", "El meu material", "La mia attrezzatura"),
                            BrandR.drawable.ic_tool_material,
                            materialProfiles,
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
                        modifier.testTag(
                            listOf(
                                "home-create",
                                "home-clock",
                                "home-scan",
                                "home-competition",
                                "home-rm",
                                "home-routine-suggestion",
                                "home-strength-sets",
                                "home-weekly-goals",
                                "home-body-measurements",
                                "home-material-profiles",
                            )[index],
                        ),
                    )
                }
                if (largeText) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        tools.indices.forEach { tile(it, Modifier.fillMaxWidth()) }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        tools.indices.chunked(3).forEach { row ->
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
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
                LastWorkoutCard(state, dashboard, detail, create, history, resume, journalDay)
            }
        }
        item {
            Column(Modifier.padding(top = 16.dp)) {
                WeeklyStatsCard(dashboard, dashboardViewModel, calendar, state, healthMetrics)
            }
        }
        state.drafts.values.forEach { draft ->
            item(key = "resume-${draft.workout.id}") {
                Button(onClick = { resume(draft.workout) }, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "${appText(
                            language,
                            "Resume draft",
                            "Continuar borrador",
                            "Reprèn l’esborrany",
                            "Riprendi bozza",
                        )}: ${draft.workout.name}",
                    )
                }
            }
        }
    }
}
