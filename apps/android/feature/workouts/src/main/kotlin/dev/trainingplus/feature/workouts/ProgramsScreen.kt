package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingSheet
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.ContentLocalization
import dev.trainingplus.core.domain.ProgramSchedule
import dev.trainingplus.core.domain.SessionTiming
import dev.trainingplus.core.domain.TodayPlan
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramContext
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.ProgramTarget
import dev.trainingplus.core.model.ProgramTargetComparison
import dev.trainingplus.core.model.ProgramTargetMetric
import dev.trainingplus.core.model.SessionCompletionStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

/** Callbacks the Programs area needs from the rest of the app. */
internal class ProgramActions(
    val startSession: (LibraryWorkout, ProgramContext) -> Unit,
    val share: ((Program) -> Unit)? = null,
    val createWithAi: (() -> Unit)? = null,
)

/** Programs tab: Following, Browse, My programs, plus detail and builder sub-screens. */
@Composable
internal fun ProgramsScreen(
    state: ProgramsState,
    library: LibraryState,
    spanish: Boolean,
    viewModel: ProgramsViewModel,
    actions: ProgramActions,
    openProgramId: String? = null,
    onOpened: () -> Unit = {},
) {
    val language = library.preferences.language
    val displayState =
        remember(state, language) {
            state.copy(
                programs = state.programs.map { ContentLocalization.program(it, language) },
                followed = state.followed.map { it.copy(program = ContentLocalization.program(it.program, language)) },
            )
        }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Program?>(null) }
    androidx.compose.runtime.LaunchedEffect(openProgramId) {
        if (openProgramId != null) {
            selected = openProgramId
            onOpened()
        }
    }
    androidx.activity.compose.BackHandler(editing != null || selected != null) {
        if (editing != null) editing = null else selected = null
    }
    val workouts = remember(library.workouts) { library.workouts.associateBy { it.id } }
    val edit = editing
    val program = selected?.let(state::program)
    when {
        edit != null ->
            ProgramBuilder(
                initial = edit,
                library = library,
                spanish = spanish,
                error = state.error,
                save = { draft ->
                    viewModel.save(draft) { id ->
                        editing = null
                        selected = id
                    }
                },
                cancel = {
                    editing = null
                    viewModel.clearMessage()
                },
            )
        program != null ->
            ProgramDetail(
                program = ContentLocalization.program(program, language),
                followed = state.following(program.id),
                workouts = workouts,
                spanish = spanish,
                error = state.error,
                viewModel = viewModel,
                actions = actions,
                edit = { editing = state.program(it.id) ?: it },
                back = {
                    selected = null
                    viewModel.clearMessage()
                },
            )
        else ->
            ProgramsHome(
                state = displayState,
                workouts = workouts,
                spanish = spanish,
                actions = actions,
                open = { selected = it },
                create = { editing = blankProgram() },
            )
    }
}

private fun blankProgram() =
    Program(
        id = "user-${java.util.UUID.randomUUID()}",
        name = "",
        discipline = ProgramDiscipline.OTHER,
        level = ProgramLevel.BEGINNER,
        weeks = 4,
        sessionsPerWeek = 3,
        source = ProgramSource.USER,
        sessions = emptyList(),
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgramsHome(
    state: ProgramsState,
    workouts: Map<String, LibraryWorkout>,
    spanish: Boolean,
    actions: ProgramActions,
    open: (String) -> Unit,
    create: () -> Unit,
) {
    val language = currentAppLanguage()
    val following = state.followed.filter { it.enrollment.status != EnrollmentStatus.ABANDONED }
    var tab by rememberSaveable { mutableStateOf(if (following.isEmpty()) 1 else 0) }
    var discipline by rememberSaveable { mutableStateOf<String?>(null) }
    val builtIn = state.programs.filter { it.source == ProgramSource.BUILT_IN }
    val mine = state.programs.filter { it.source != ProgramSource.BUILT_IN }
    LazyColumn(
        Modifier.fillMaxSize().testTag("programs-screen"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                appText(language, "Programs", "Programas", "Programes", "Programmi"),
                Modifier.semantics {
                    heading()
                },
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        item {
            TabRow(selectedTabIndex = tab) {
                listOf(
                    appText(language, "Following", "Siguiendo", "Seguint", "In corso"),
                    appText(language, "Browse", "Explorar", "Explora", "Esplora"),
                    appText(language, "My programs", "Mis programas", "Els meus programes", "I miei programmi"),
                ).forEachIndexed {
                        index,
                        label,
                    ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(label, maxLines = 1) },
                        modifier = Modifier.testTag("programs-tab-$index"),
                    )
                }
            }
        }
        when (tab) {
            0 -> {
                if (following.isEmpty()) {
                    item {
                        EmptyNote(
                            appText(
                                language,
                                "You are not following a program yet. Browse the built-in plans or create your own.",
                                "Aún no sigues ningún programa. Explora los planes incluidos o crea el tuyo.",
                                "Encara no segueixes cap programa. Explora els plans inclosos o crea el teu.",
                                "Non stai ancora seguendo un programma. Esplora i piani inclusi o crea il tuo.",
                            ),
                            "programs-following-empty",
                        )
                    }
                }
                items(following, key = { it.enrollment.id }) { followed ->
                    FollowedCard(followed, workouts, spanish) { open(followed.program.id) }
                }
            }
            1 -> {
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = discipline == null,
                            onClick = { discipline = null },
                            label = { Text(appText(language, "All", "Todos", "Tots", "Tutti")) },
                            modifier = Modifier.testTag("programs-filter-all"),
                        )
                        ProgramDiscipline.entries.filter { d -> builtIn.any { it.discipline == d } }.forEach { d ->
                            FilterChip(
                                selected = discipline == d.name,
                                onClick = { discipline = if (discipline == d.name) null else d.name },
                                label = { Text(disciplineLabel(d, spanish, language)) },
                                modifier = Modifier.testTag("programs-filter-${d.name.lowercase()}"),
                            )
                        }
                    }
                }
                val shown = builtIn.filter { discipline == null || it.discipline.name == discipline }
                items(shown, key = { it.id }) { program ->
                    ProgramCard(program, state.following(program.id) != null, spanish) { open(program.id) }
                }
            }
            else -> {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = create, modifier = Modifier.weight(1f).testTag("programs-create")) {
                            Text(appText(language, "Create program", "Crear programa", "Crea un programa", "Crea programma"))
                        }
                        actions.createWithAi?.let {
                            OpenTrainingOutlinedButton(onClick = it, modifier = Modifier.weight(1f).testTag("programs-create-ai")) {
                                Text(appText(language, "Create with AI", "Crear con IA", "Crea amb IA", "Crea con IA"))
                            }
                        }
                    }
                }
                if (mine.isEmpty()) {
                    item {
                        EmptyNote(
                            appText(
                                language,
                                "Programs you create or import appear here.",
                                "Los programas que crees o importes aparecen aquí.",
                                "Els programes que creïs o importis apareixen aquí.",
                                "I programmi creati o importati appaiono qui.",
                            ),
                            "programs-mine-empty",
                        )
                    }
                }
                items(mine, key = { it.id }) { program ->
                    ProgramCard(program, state.following(program.id) != null, spanish) { open(program.id) }
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(
    text: String,
    tag: String,
) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag(tag),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgramChips(
    program: Program,
    spanish: Boolean,
) {
    val language = currentAppLanguage()
    val colors = homeDesignColors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HomeChip(disciplineLabel(program.discipline, spanish, language), colors.emberSoft, colors.emberInk)
        HomeChip(levelLabel(program.level, spanish, language), colors.muted, colors.ink2)
        HomeChip(
            appText(
                language,
                "${program.weeks} wk · ${program.sessionsPerWeek}/wk",
                "${program.weeks} sem · ${program.sessionsPerWeek}/sem",
                "${program.weeks} setm. · ${program.sessionsPerWeek}/setm.",
                "${program.weeks} sett. · ${program.sessionsPerWeek}/sett.",
            ),
            colors.muted,
            colors.ink2,
        )
        if (program.scheduleMode != ProgramScheduleMode.CALENDAR) {
            HomeChip(scheduleModeLabel(program.scheduleMode, spanish, language), colors.muted, colors.ink2)
        }
        program.targets.firstOrNull()?.let {
            HomeChip(targetLabel(it, language), colors.emberSoft, colors.emberInk)
        }
        if (program.draft) HomeChip(appText(language, "Draft", "Borrador", "Esborrany", "Bozza"), colors.muted, colors.ink2)
        if (program.source == ProgramSource.IMPORTED) {
            HomeChip(
                appText(language, "Imported", "Importado", "Importat", "Importato"),
                colors.muted,
                colors.ink2,
            )
        }
        if (!program.reviewed) {
            HomeChip(
                appText(
                    language,
                    "Not coach-reviewed",
                    "Sin revisión de coach",
                    "Sense revisió d'un entrenador",
                    "Non verificato da un allenatore",
                ),
                colors.muted,
                colors.ink2,
            )
        }
    }
}

private fun scheduleModeLabel(
    mode: ProgramScheduleMode,
    spanish: Boolean,
    language: AppLanguage = if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH,
) = when (mode) {
    ProgramScheduleMode.CALENDAR ->
        appText(language, "Calendar", "Calendario", "Calendari", "Calendario")
    ProgramScheduleMode.FLEXIBLE_WEEK ->
        appText(language, "Flexible week", "Semana flexible", "Setmana flexible", "Settimana flessibile")
    ProgramScheduleMode.ROLLING_SEQUENCE ->
        appText(language, "Rolling sequence", "Secuencia continua", "Seqüència contínua", "Sequenza continua")
}

private fun targetMetricLabel(
    metric: ProgramTargetMetric,
    language: AppLanguage,
) = when (metric) {
    ProgramTargetMetric.DISTANCE_M -> appText(language, "Distance", "Distancia", "Distància", "Distanza")
    ProgramTargetMetric.DURATION_SEC -> appText(language, "Duration", "Duración", "Durada", "Durata")
    ProgramTargetMetric.REPETITIONS -> appText(language, "Repetitions", "Repeticiones", "Repeticions", "Ripetizioni")
    ProgramTargetMetric.LOAD_KG -> appText(language, "Load", "Carga", "Càrrega", "Carico")
    ProgramTargetMetric.CALORIES -> appText(language, "Calories", "Calorías", "Calories", "Calorie")
    ProgramTargetMetric.POWER_W -> appText(language, "Power", "Potencia", "Potència", "Potenza")
    ProgramTargetMetric.HEART_RATE -> appText(language, "Heart rate", "Pulsaciones", "Pols", "Frequenza")
    ProgramTargetMetric.RPE -> "RPE"
    ProgramTargetMetric.PERCENT -> appText(language, "Percent", "Porcentaje", "Percentatge", "Percentuale")
    ProgramTargetMetric.SESSIONS -> appText(language, "Sessions", "Sesiones", "Sessions", "Sessioni")
}

internal fun targetLabel(
    target: ProgramTarget,
    language: AppLanguage,
): String {
    val unit =
        when (target.metric) {
            ProgramTargetMetric.DISTANCE_M -> "m"
            ProgramTargetMetric.DURATION_SEC -> "s"
            ProgramTargetMetric.REPETITIONS -> appText(language, "reps", "reps", "reps", "rip.")
            ProgramTargetMetric.LOAD_KG -> "kg"
            ProgramTargetMetric.CALORIES -> "kcal"
            ProgramTargetMetric.POWER_W -> "W"
            ProgramTargetMetric.HEART_RATE -> "bpm"
            ProgramTargetMetric.RPE -> "RPE"
            ProgramTargetMetric.PERCENT -> "%"
            ProgramTargetMetric.SESSIONS -> appText(language, "sessions", "sesiones", "sessions", "sessioni")
        }
    val value = target.value.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
    val upper = target.upperValue?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
    val amount =
        when (target.comparison) {
            ProgramTargetComparison.AT_LEAST -> "≥ $value $unit"
            ProgramTargetComparison.AT_MOST -> "≤ $value $unit"
            ProgramTargetComparison.EXACTLY -> "$value $unit"
            ProgramTargetComparison.BETWEEN -> "$value–${upper ?: value} $unit"
        }
    return target.label?.takeIf { it.isNotBlank() } ?: amount
}

internal fun editedProgramTarget(
    original: ProgramTarget?,
    metric: ProgramTargetMetric?,
    value: Double?,
    label: String,
): ProgramTarget? {
    if (metric == null || value == null || value <= 0) return null
    val normalizedLabel = label.trim().ifBlank { null }
    return if (original?.metric == metric) {
        original.copy(value = value, label = normalizedLabel)
    } else {
        ProgramTarget(metric = metric, value = value, label = normalizedLabel)
    }
}

@Composable
private fun ProgramCard(
    program: Program,
    following: Boolean,
    spanish: Boolean,
    open: () -> Unit,
) {
    val language = currentAppLanguage()
    Card(onClick = open, modifier = Modifier.fillMaxWidth().testTag("programs-card-${program.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(program.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (following) {
                    HomeChip(
                        appText(language, "Following", "Siguiendo", "Seguint", "In corso"),
                        homeDesignColors.ember,
                        homeDesignColors.onEmber,
                    )
                }
            }
            if (program.description.isNotBlank()) {
                Text(
                    program.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            ProgramChips(program, spanish)
        }
    }
}

@Composable
private fun FollowedCard(
    followed: FollowedProgram,
    workouts: Map<String, LibraryWorkout>,
    spanish: Boolean,
    open: () -> Unit,
) {
    val language = currentAppLanguage()
    Card(onClick = open, modifier = Modifier.fillMaxWidth().testTag("programs-following-${followed.program.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    followed.program.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (followed.enrollment.isPrimary) {
                    HomeChip(
                        appText(language, "Primary", "Principal", "Principal", "Principale"),
                        homeDesignColors.ember,
                        homeDesignColors.onEmber,
                    )
                }
            }
            Text(todayLine(followed.today, followed.program, workouts, spanish, language), style = MaterialTheme.typography.bodyMedium)
            ProgressLine(followed, spanish)
        }
    }
}

@Composable
private fun ProgressLine(
    followed: FollowedProgram,
    spanish: Boolean,
) {
    val language = currentAppLanguage()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
            progress = { followed.progress.percent / 100f },
            modifier = Modifier.fillMaxWidth(),
            color = homeDesignColors.ember,
            trackColor = homeDesignColors.muted,
        )
        Text(
            appText(
                language,
                "${followed.progress.done} of ${followed.progress.total} sessions · ${followed.progress.percent}%",
                "${followed.progress.done} de ${followed.progress.total} sesiones · ${followed.progress.percent}%",
                "${followed.progress.done} de ${followed.progress.total} sessions · ${followed.progress.percent}%",
                "${followed.progress.done} di ${followed.progress.total} sessioni · ${followed.progress.percent}%",
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

internal fun sessionTitle(
    session: ProgramSession,
    workouts: Map<String, LibraryWorkout>,
    spanish: Boolean,
    language: AppLanguage = if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH,
): String =
    session.title?.takeIf { it.isNotBlank() }
        ?: session.workoutId?.let {
            workouts[it]?.let { workout -> ContentLocalization.workout(workout, language).name }
                ?: appText(
                    language,
                    "Workout unavailable",
                    "Entrenamiento no disponible",
                    "Entrenament no disponible",
                    "Allenamento non disponibile",
                )
        }
        ?: appText(language, "Rest", "Descanso", "Descans", "Riposo")

internal fun formatDay(
    date: LocalDate,
    spanish: Boolean,
    language: AppLanguage = if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH,
): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.forLanguageTag(language.tag)))

internal fun todayLine(
    plan: TodayPlan,
    program: Program,
    workouts: Map<String, LibraryWorkout>,
    spanish: Boolean,
    language: AppLanguage = if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH,
): String {
    fun title(session: ProgramSession): String =
        sessionTitle(
            localizedScheduledSession(program, session),
            workouts,
            spanish,
            language,
        )
    return when (plan) {
        is TodayPlan.Workout ->
            if (plan.timing == SessionTiming.TOMORROW) {
                appText(language, "Tomorrow: ", "Mañana: ", "Demà: ", "Domani: ") + title(plan.session)
            } else if (plan.timing == SessionTiming.NEXT_SESSION) {
                appText(language, "Next session: ", "Próxima sesión: ", "Pròxima sessió: ", "Prossima sessione: ") + title(plan.session)
            } else if (plan.behind) {
                appText(language, "Catch up: ", "Ponte al día: ", "Posa't al dia: ", "Recupera: ") + title(plan.session) +
                    appText(
                        language,
                        " (week ${plan.session.week})",
                        " (semana ${plan.session.week})",
                        " (setmana ${plan.session.week})",
                        " (settimana ${plan.session.week})",
                    )
            } else {
                appText(language, "Today: ", "Hoy: ", "Avui: ", "Oggi: ") + title(plan.session)
            }
        is TodayPlan.RestDay ->
            appText(
                language,
                "Rest day · next ",
                "Día de descanso · próximo ",
                "Dia de descans · següent ",
                "Giorno di riposo · prossima ",
            ) + title(plan.next) + " · " +
                formatDay(plan.nextDate, spanish, language)
        is TodayPlan.NotStarted ->
            appText(language, "Starts ", "Empieza el ", "Comença el ", "Inizia il ") + formatDay(plan.startDate, spanish, language)
        TodayPlan.Paused -> appText(language, "Paused", "En pausa", "En pausa", "In pausa")
        TodayPlan.Completed ->
            appText(
                language,
                "Program completed 🎉",
                "Programa completado 🎉",
                "Programa completat 🎉",
                "Programma completato 🎉",
            )
        TodayPlan.Inactive -> appText(language, "Left", "Abandonado", "Abandonat", "Abbandonato")
    }.let {
        if (program.sessions.isEmpty()) {
            appText(
                language,
                "No sessions yet",
                "Aún sin sesiones",
                "Encara no hi ha sessions",
                "Ancora nessuna sessione",
            )
        } else {
            it
        }
    }
}

internal fun localizedScheduledSession(
    program: Program,
    session: ProgramSession,
): ProgramSession {
    val original =
        program.sessions.firstOrNull { it.id == session.id }
            ?: program.sessions.firstOrNull { session.id.endsWith("--${it.id}") }
            ?: return session
    return if (original.workoutId != session.workoutId) {
        session
    } else {
        original.copy(
            id = session.id,
            week = session.week,
            index = session.index,
            notes = session.notes,
            targets = session.targets,
        )
    }
}

internal fun disciplineLabel(
    discipline: ProgramDiscipline,
    spanish: Boolean,
    language: AppLanguage = if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH,
) = when (discipline) {
    ProgramDiscipline.RUNNING -> appText(language, "Running", "Running", "Cursa", "Corsa")
    ProgramDiscipline.GYMNASTICS -> appText(language, "Gymnastics", "Gimnasia", "Gimnàstica", "Ginnastica")
    ProgramDiscipline.HYROX -> "HYROX"
    ProgramDiscipline.STRENGTH -> appText(language, "Strength", "Fuerza", "Força", "Forza")
    ProgramDiscipline.HYBRID -> appText(language, "Hybrid", "Híbrido", "Híbrid", "Ibrido")
    ProgramDiscipline.OTHER -> appText(language, "Other", "Otro", "Altres", "Altro")
}

internal fun levelLabel(
    level: ProgramLevel,
    spanish: Boolean,
    language: AppLanguage = if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH,
) = when (level) {
    ProgramLevel.BEGINNER -> appText(language, "Beginner", "Principiante", "Principiant", "Principiante")
    ProgramLevel.INTERMEDIATE -> appText(language, "Intermediate", "Intermedio", "Intermedi", "Intermedio")
    ProgramLevel.ADVANCED -> appText(language, "Advanced", "Avanzado", "Avançat", "Avanzato")
}

private fun dayLabel(
    day: Int,
    spanish: Boolean,
    language: AppLanguage = if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH,
) = java.time.DayOfWeek.of(day).getDisplayName(java.time.format.TextStyle.SHORT, Locale.forLanguageTag(language.tag))

@Composable
private fun ProgramDetail(
    program: Program,
    followed: FollowedProgram?,
    workouts: Map<String, LibraryWorkout>,
    spanish: Boolean,
    error: String?,
    viewModel: ProgramsViewModel,
    actions: ProgramActions,
    edit: (Program) -> Unit,
    back: () -> Unit,
) {
    val language = currentAppLanguage()
    var options by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var restartPicking by rememberSaveable { mutableStateOf(false) }
    var rescheduling by remember { mutableStateOf<ProgramSession?>(null) }
    var moving by remember { mutableStateOf<ProgramSession?>(null) }
    var swapping by remember { mutableStateOf<ProgramSession?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var primary by rememberSaveable { mutableStateOf(true) }
    val enrollment = followed?.enrollment
    val handled = followed?.completions.orEmpty().associateBy { it.programSessionId }
    val scheduled =
        if (followed != null) {
            ProgramSchedule.scheduled(program, followed.enrollment)
        } else {
            ProgramSchedule.ordered(program).map {
                dev.trainingplus.core.domain.ScheduledProgramSession(it, it.id)
            }
        }
    val next = followed?.let { ProgramSchedule.next(program, it.enrollment, it.completions) }
    val active = enrollment?.status == EnrollmentStatus.ACTIVE
    val missing = scheduled.mapNotNull { it.session.workoutId }.filterNot { it in workouts }.distinct()

    LazyColumn(
        Modifier.fillMaxSize().testTag("programs-detail"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = back, modifier = Modifier.testTag("programs-detail-back")) {
                    Text(appText(language, "Back", "Volver", "Torna", "Indietro"))
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { options = true }, modifier = Modifier.testTag("programs-detail-options")) {
                    Icon(Icons.Default.MoreVert, appText(language, "More options", "Más opciones", "Més opcions", "Altre opzioni"))
                }
            }
        }
        item {
            Text(program.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        }
        item { ProgramChips(program, spanish) }
        if (program.description.isNotBlank()) {
            item { Text(program.description, style = MaterialTheme.typography.bodyMedium) }
        }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("programs-error")) } }
        if (missing.isNotEmpty()) {
            item {
                Text(
                    appText(
                        language,
                        "${missing.size} workout(s) in this program are not on this " +
                            "device. Those sessions can be marked done but not logged.",
                        "${missing.size} entrenamiento(s) de este programa no están en este " +
                            "dispositivo. Esas sesiones se pueden marcar como hechas, pero no registrar.",
                        "${missing.size} entrenament(s) d'aquest programa no són en aquest dispositiu. " +
                            "Pots marcar aquestes sessions com a fetes, però no registrar-les.",
                        "${missing.size} allenamento/i di questo programma non sono su questo dispositivo. " +
                            "Puoi contrassegnare queste sessioni come completate, ma non registrarle.",
                    ),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (followed == null || enrollment == null) {
            item {
                if (program.draft) {
                    Text(
                        appText(
                            language,
                            "Finish this draft in the builder before starting it.",
                            "Termina este borrador en el editor antes de empezarlo.",
                            "Acaba aquest esborrany a l'editor abans de començar.",
                            "Completa questa bozza nell'editor prima di iniziare.",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                appText(
                                    language,
                                    "Show on Home",
                                    "Mostrar en Inicio",
                                    "Mostra a l'inici",
                                    "Mostra nella schermata iniziale",
                                ),
                                Modifier.weight(1f),
                            )
                            Switch(primary, { primary = it }, modifier = Modifier.testTag("programs-start-primary"))
                        }
                        Button(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().testTag("programs-start")) {
                            Text(appText(language, "Start program", "Empezar programa", "Comença el programa", "Inizia programma"))
                        }
                    }
                }
            }
        } else {
            item {
                Card(Modifier.fillMaxWidth().testTag("programs-detail-status")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(todayLine(followed.today, program, workouts, spanish, language), style = MaterialTheme.typography.titleSmall)
                        Text(
                            appText(language, "Started ", "Empezado el ", "Començat el ", "Iniziato il ") +
                                formatDay(LocalDate.parse(enrollment.startDate), spanish, language),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ProgressLine(followed, spanish)
                        when (enrollment.status) {
                            EnrollmentStatus.PAUSED ->
                                Button(onClick = { viewModel.resume(enrollment.id) }, modifier = Modifier.testTag("programs-resume")) {
                                    Text(appText(language, "Resume", "Reanudar", "Reprèn", "Riprendi"))
                                }
                            EnrollmentStatus.COMPLETED ->
                                OpenTrainingOutlinedButton(
                                    onClick = { restartPicking = true },
                                    modifier = Modifier.testTag("programs-restart"),
                                ) {
                                    Text(appText(language, "Start again", "Empezar de nuevo", "Torna a començar", "Ricomincia"))
                                }
                            else -> Unit
                        }
                    }
                }
            }
        }
        (1..(scheduled.maxOfOrNull { it.session.week } ?: program.weeks)).forEach { week ->
            val sessions = scheduled.filter { it.session.week == week }
            val repeatSourceWeek = ProgramSchedule.singleSourceWeek(program, sessions)
            item(key = "week-$week") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        appText(language, "Week $week", "Semana $week", "Setmana $week", "Settimana $week"),
                        Modifier.padding(top = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (active && repeatSourceWeek != null && sessions.any { it.sourceSessionId == it.id }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OpenTrainingOutlinedButton(
                                onClick = {
                                    viewModel.repeatWeek(enrollment!!.id, repeatSourceWeek, insertAfterWeek = week)
                                },
                                modifier = Modifier.testTag("programs-repeat-week-$week"),
                            ) {
                                Text(appText(language, "Repeat week", "Repetir semana", "Repeteix setmana", "Ripeti settimana"))
                            }
                            OpenTrainingOutlinedButton(
                                onClick = {
                                    viewModel.repeatWeek(
                                        enrollment!!.id,
                                        repeatSourceWeek,
                                        recovery = true,
                                        insertAfterWeek = week,
                                    )
                                },
                                modifier = Modifier.testTag("programs-recovery-week-$week"),
                            ) {
                                Text(
                                    appText(
                                        language,
                                        "Add recovery week",
                                        "Añadir semana de descarga",
                                        "Afegeix setmana de descàrrega",
                                        "Aggiungi settimana di recupero",
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            if (sessions.isEmpty()) {
                item(key = "week-$week-empty") {
                    Text(
                        appText(
                            language,
                            "No sessions planned.",
                            "Sin sesiones planificadas.",
                            "No hi ha sessions planificades.",
                            "Nessuna sessione pianificata.",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(sessions, key = { it.id }) { scheduledSession ->
                val session = scheduledSession.session
                val completion = handled[session.id]
                val workout = session.workoutId?.let(workouts::get)
                SessionRow(
                    session = session,
                    title = sessionTitle(session, workouts, spanish, language),
                    date =
                        followed?.let {
                            ProgramSchedule.scheduledDate(program, it.enrollment, scheduledSession, it.completions)
                        },
                    status =
                        when {
                            session.rest -> appText(language, "Rest", "Descanso", "Descans", "Riposo")
                            completion?.status == SessionCompletionStatus.SKIPPED ||
                                completion?.skipped == true ->
                                appText(language, "Skipped", "Omitida", "Omesa", "Saltata")
                            completion?.status == SessionCompletionStatus.MISSED ->
                                appText(language, "Missed", "Perdida", "Perduda", "Mancata")
                            completion?.status == SessionCompletionStatus.MODIFIED ->
                                appText(language, "Modified ✓", "Modificada ✓", "Modificada ✓", "Modificata ✓")
                            completion != null -> appText(language, "Done ✓", "Hecha ✓", "Feta ✓", "Completata ✓")
                            scheduledSession.recovery ->
                                appText(language, "Recovery", "Descarga", "Descàrrega", "Recupero")
                            session.id == next?.id && enrollment != null ->
                                appText(language, "Next", "Siguiente", "Següent", "Successiva")
                            else -> null
                        },
                    spanish = spanish,
                    actions =
                        if (enrollment == null || session.rest || !active && completion == null) {
                            emptyList()
                        } else if (completion != null) {
                            listOf(
                                appText(language, "Undo", "Deshacer", "Desfés", "Annulla") to {
                                    viewModel.reopen(enrollment.id, session.id)
                                },
                            )
                        } else {
                            listOfNotNull(
                                workout?.let {
                                    appText(language, "Start", "Empezar", "Comença", "Inizia") to {
                                        actions.startSession(it, ProgramContext(enrollment.id, session.id))
                                    }
                                },
                                appText(language, "Done", "Hecha", "Feta", "Completata") to {
                                    viewModel.mark(enrollment.id, session.id, false)
                                },
                                appText(language, "Modified", "Modificada", "Modificada", "Modificata") to {
                                    viewModel.mark(enrollment.id, session.id, SessionCompletionStatus.MODIFIED)
                                },
                                appText(language, "Skip", "Omitir", "Omet", "Salta") to {
                                    viewModel.mark(enrollment.id, session.id, true)
                                },
                                appText(language, "Missed", "Perdida", "Perduda", "Mancata") to {
                                    viewModel.mark(enrollment.id, session.id, SessionCompletionStatus.MISSED)
                                },
                                appText(language, "Reschedule", "Reprogramar", "Reprograma", "Riprogramma") to {
                                    rescheduling = session
                                },
                                appText(language, "Move", "Mover", "Mou", "Sposta") to {
                                    moving = session
                                },
                                appText(
                                    language,
                                    "Swap workout",
                                    "Cambiar entrenamiento",
                                    "Canvia entrenament",
                                    "Sostituisci allenamento",
                                ) to {
                                    swapping = session
                                },
                            )
                        },
                )
            }
        }
    }

    rescheduling?.let { session ->
        if (enrollment != null) {
            EnrollmentDateDialog(
                title =
                    appText(
                        language,
                        "Reschedule session",
                        "Reprogramar sesión",
                        "Reprograma la sessió",
                        "Riprogramma sessione",
                    ),
                dismiss = { rescheduling = null },
                pick = { date ->
                    viewModel.reschedule(enrollment.id, session.id, date)
                    rescheduling = null
                },
            )
        }
    }

    moving?.let { session ->
        if (enrollment != null) {
            MoveSessionSheet(
                session = session,
                program = program,
                close = { moving = null },
                move = { week, index ->
                    viewModel.move(enrollment.id, session.id, week, index)
                    moving = null
                },
            )
        }
    }

    swapping?.let { session ->
        if (enrollment != null) {
            WorkoutSwapSheet(
                workouts = workouts.values.toList(),
                close = { swapping = null },
                pick = { workout ->
                    viewModel.swapWorkout(enrollment.id, session.id, workout.id)
                    swapping = null
                },
            )
        }
    }

    if (picking || restartPicking) {
        StartDateDialog(
            spanish = spanish,
            dismiss = {
                picking = false
                restartPicking = false
            },
            pick = { date ->
                if (restartPicking && enrollment != null) {
                    viewModel.restart(
                        enrollment.id,
                        date,
                    )
                } else {
                    viewModel.start(program.id, date, primary)
                }
                picking = false
                restartPicking = false
            },
        )
    }

    if (options) {
        OpenTrainingSheet(
            title = program.name,
            onClose = { options = false },
            closeLabel = appText(language, "Close", "Cerrar", "Tanca", "Chiudi"),
            tag = "programs-options",
        ) {
            val close = { options = false }
            if (enrollment != null) {
                if (enrollment.status == EnrollmentStatus.ACTIVE) {
                    SheetOption(appText(language, "Pause", "Pausar", "Pausa", "Metti in pausa"), "programs-pause") {
                        viewModel.pause(enrollment.id)
                        close()
                    }
                }
                if (enrollment.status == EnrollmentStatus.PAUSED) {
                    SheetOption(appText(language, "Resume", "Reanudar", "Reprèn", "Riprendi"), "programs-option-resume") {
                        viewModel.resume(enrollment.id)
                        close()
                    }
                }
                if (enrollment.adjustments.isNotEmpty()) {
                    SheetOption(
                        appText(
                            language,
                            "Undo last schedule change",
                            "Deshacer último cambio del plan",
                            "Desfés l'últim canvi del pla",
                            "Annulla l'ultima modifica al piano",
                        ),
                        "programs-undo-schedule",
                    ) {
                        viewModel.undoScheduleChange(enrollment.id)
                        close()
                    }
                }
                SheetOption(
                    appText(
                        language,
                        "Restart from a date",
                        "Reiniciar desde una fecha",
                        "Reinicia des d'una data",
                        "Ricomincia da una data",
                    ),
                    "programs-option-restart",
                ) {
                    restartPicking = true
                    close()
                }
                if (!enrollment.isPrimary && enrollment.status != EnrollmentStatus.COMPLETED) {
                    SheetOption(
                        appText(language, "Show on Home", "Mostrar en Inicio", "Mostra a l'inici", "Mostra nella schermata iniziale"),
                        "programs-make-primary",
                    ) {
                        viewModel.makePrimary(enrollment.id)
                        close()
                    }
                }
            }
            if (program.source == ProgramSource.BUILT_IN) {
                SheetOption(appText(language, "Copy and edit", "Copiar y editar", "Copia i edita", "Copia e modifica"), "programs-copy") {
                    edit(viewModel.copyOf(program, appText(language, "(copy)", "(copia)", "(còpia)", "(copia)")))
                    close()
                }
            } else {
                SheetOption(appText(language, "Edit", "Editar", "Edita", "Modifica"), "programs-edit") {
                    edit(program)
                    close()
                }
                SheetOption(appText(language, "Duplicate", "Duplicar", "Duplica", "Duplica"), "programs-duplicate") {
                    edit(viewModel.copyOf(program, appText(language, "(copy)", "(copia)", "(còpia)", "(copia)")))
                    close()
                }
            }
            actions.share?.let { share ->
                SheetOption(
                    appText(language, "Export / share", "Exportar / compartir", "Exporta / comparteix", "Esporta / condividi"),
                    "programs-share",
                ) {
                    share(program)
                    close()
                }
            }
            if (enrollment != null) {
                SheetOption(
                    appText(language, "Leave program", "Dejar programa", "Deixa el programa", "Abbandona programma"),
                    "programs-leave",
                ) {
                    viewModel.leave(enrollment.id)
                    close()
                }
            }
            if (program.source != ProgramSource.BUILT_IN) {
                SheetOption(
                    appText(language, "Delete program", "Eliminar programa", "Elimina el programa", "Elimina programma"),
                    "programs-delete",
                ) {
                    confirmDelete = true
                    close()
                }
            }
        }
    }

    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = {
                Text(
                    appText(language, "Delete program?", "¿Eliminar programa?", "Vols eliminar el programa?", "Eliminare il programma?"),
                )
            },
            text = {
                Text(
                    appText(
                        language,
                        "Its schedule and progress are removed. Logged results stay in Results.",
                        "Se eliminan su calendario y progreso. Los resultados registrados se mantienen.",
                        "S'eliminen el calendari i el progrés. Els resultats registrats es conserven a Resultats.",
                        "Il calendario e i progressi vengono rimossi. I risultati registrati restano in Risultati.",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.delete(program.id)
                        back()
                    },
                    modifier = Modifier.testTag("programs-delete-confirm"),
                ) { Text(appText(language, "Delete", "Eliminar", "Elimina", "Elimina")) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(appText(language, "Cancel", "Cancelar", "Cancel·la", "Annulla")) }
            },
        )
    }
}

@Composable
private fun SheetOption(
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    OpenTrainingTextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) {
        Text(label, Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionRow(
    session: ProgramSession,
    title: String,
    date: LocalDate?,
    status: String?,
    spanish: Boolean,
    actions: List<Pair<String, () -> Unit>>,
) {
    val language = currentAppLanguage()
    Card(Modifier.fillMaxWidth().testTag("programs-session-${session.id}")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val meta =
                        listOfNotNull(
                            appText(
                                language,
                                "Session ${session.index}",
                                "Sesión ${session.index}",
                                "Sessió ${session.index}",
                                "Sessione ${session.index}",
                            ),
                            date?.let { formatDay(it, spanish, language) } ?: session.suggestedDay?.let { dayLabel(it, spanish, language) },
                        ).joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                status?.let { HomeChip(it, homeDesignColors.muted, homeDesignColors.ink2) }
            }
            session.notes?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (session.targets.isNotEmpty()) {
                Text(
                    session.targets.joinToString(" · ") { targetLabel(it, language) },
                    style = MaterialTheme.typography.labelMedium,
                    color = homeDesignColors.emberInk,
                )
            }
            if (actions.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    actions.forEachIndexed { index, (label, action) ->
                        if (index == 0) {
                            Button(onClick = action, modifier = Modifier.testTag("programs-session-${session.id}-$index")) { Text(label) }
                        } else {
                            OpenTrainingOutlinedButton(
                                onClick = action,
                                modifier = Modifier.testTag("programs-session-${session.id}-$index"),
                            ) {
                                Text(label)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EnrollmentDateDialog(
    title: String,
    dismiss: () -> Unit,
    pick: (LocalDate) -> Unit,
) {
    val language = currentAppLanguage()
    val today = LocalDate.now()
    val earliest = today.minusDays(365).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val latest = today.plusDays(730).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = today.year - 1..today.year + 2,
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in earliest..latest
                },
        )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            Button(
                onClick = { state.selectedDateMillis?.let { pick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
                enabled = state.selectedDateMillis != null,
                modifier = Modifier.testTag("programs-reschedule-confirm"),
            ) { Text(appText(language, "Apply", "Aplicar", "Aplica", "Applica")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(appText(language, "Cancel", "Cancelar", "Cancel·la", "Annulla")) } },
    ) {
        DatePicker(
            state,
            modifier = Modifier.fillMaxWidth().testTag("programs-reschedule-picker"),
            title = { Text(title, Modifier.padding(start = 24.dp, top = 16.dp)) },
        )
    }
}

@Composable
private fun MoveSessionSheet(
    session: ProgramSession,
    program: Program,
    close: () -> Unit,
    move: (Int, Int) -> Unit,
) {
    val language = currentAppLanguage()
    var week by rememberSaveable(session.id) { mutableStateOf(session.week) }
    var index by rememberSaveable(session.id) { mutableStateOf(session.index) }
    OpenTrainingSheet(
        title =
            appText(
                language,
                "Move session",
                "Mover sesión",
                "Mou la sessió",
                "Sposta sessione",
            ),
        onClose = close,
        closeLabel = appText(language, "Close", "Cerrar", "Tanca", "Chiudi"),
        tag = "programs-move-session",
    ) {
        Stepper(
            appText(language, "Week", "Semana", "Setmana", "Settimana"),
            week,
            1..104,
            "programs-move-week",
        ) { week = it }
        Stepper(
            appText(language, "Position", "Posición", "Posició", "Posizione"),
            index,
            1..program.sessionsPerWeek,
            "programs-move-index",
        ) { index = it }
        Text(
            appText(
                language,
                "If that slot is occupied, the two sessions exchange places.",
                "Si ese hueco está ocupado, las dos sesiones intercambian posición.",
                "Si aquest espai està ocupat, les dues sessions intercanvien la posició.",
                "Se lo spazio è occupato, le due sessioni si scambiano.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = { move(week, index) },
            modifier = Modifier.fillMaxWidth().testTag("programs-move-confirm"),
        ) { Text(appText(language, "Move", "Mover", "Mou", "Sposta")) }
    }
}

@Composable
private fun WorkoutSwapSheet(
    workouts: List<LibraryWorkout>,
    close: () -> Unit,
    pick: (LibraryWorkout) -> Unit,
) {
    val language = currentAppLanguage()
    var query by rememberSaveable { mutableStateOf("") }
    val shown =
        remember(query, workouts) {
            workouts
                .asSequence()
                .filter { workout ->
                    query.isBlank() || ContentLocalization.workout(workout, language).name.contains(query, ignoreCase = true)
                }.take(50)
                .toList()
        }
    OpenTrainingSheet(
        title =
            appText(
                language,
                "Swap workout",
                "Cambiar entrenamiento",
                "Canvia l'entrenament",
                "Sostituisci allenamento",
            ),
        onClose = close,
        closeLabel = appText(language, "Close", "Cerrar", "Tanca", "Chiudi"),
        tag = "programs-swap-workout",
    ) {
        androidx.compose.material3.OutlinedTextField(
            query,
            { query = it.take(80) },
            Modifier.fillMaxWidth().testTag("programs-swap-search"),
            label = { Text(appText(language, "Find workout", "Buscar entrenamiento", "Cerca entrenament", "Trova allenamento")) },
            singleLine = true,
        )
        shown.forEach { workout ->
            OpenTrainingTextButton(
                onClick = { pick(workout) },
                modifier = Modifier.fillMaxWidth().testTag("programs-swap-${workout.id}"),
            ) {
                Text(
                    ContentLocalization.workout(workout, language).name,
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StartDateDialog(
    spanish: Boolean,
    dismiss: () -> Unit,
    pick: (LocalDate) -> Unit,
) {
    val language = currentAppLanguage()
    val today = LocalDate.now()
    val earliest = today.minusDays(28).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val latest = today.plusDays(90).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = today.year - 1..today.year + 1,
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in earliest..latest
                },
        )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            Button(
                onClick = { state.selectedDateMillis?.let { pick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
                enabled = state.selectedDateMillis != null,
                modifier = Modifier.testTag("programs-start-confirm"),
            ) { Text(appText(language, "Start", "Empezar", "Comença", "Inizia")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(appText(language, "Cancel", "Cancelar", "Cancel·la", "Annulla")) } },
    ) {
        DatePicker(
            state,
            modifier = Modifier.fillMaxWidth().testTag("programs-start-picker"),
            title = {
                Text(
                    appText(language, "Start date", "Fecha de inicio", "Data d'inici", "Data di inizio"),
                    Modifier.padding(start = 24.dp, top = 16.dp),
                )
            },
        )
    }
}

/** Two-step builder: program details, then a week × session grid filled from the library. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgramBuilder(
    initial: Program,
    library: LibraryState,
    spanish: Boolean,
    error: String?,
    save: (Program) -> Unit,
    cancel: () -> Unit,
) {
    val language = currentAppLanguage()
    var program by remember(initial.id) { mutableStateOf(initial) }
    var step by rememberSaveable { mutableStateOf(0) }
    var slot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val initialTarget = remember(initial.id) { initial.targets.firstOrNull() }
    var targetMetric by remember(initial.id) { mutableStateOf(initialTarget?.metric) }
    var targetValue by remember(initial.id) { mutableStateOf(initialTarget?.value?.toString().orEmpty()) }
    var targetLabel by remember(initial.id) { mutableStateOf(initialTarget?.label.orEmpty()) }
    val workouts = remember(library.workouts) { library.workouts.associateBy { it.id } }
    val trimmed = program.sessions.filter { it.week <= program.weeks && it.index <= program.sessionsPerWeek }
    val sized = program.copy(sessions = trimmed)
    val empty = ProgramSchedule.emptySlots(sized)
    val targetIsValid = targetMetric == null || targetValue.replace(',', '.').toDoubleOrNull()?.let { it > 0 } == true

    fun withTarget(): Program {
        val value = targetValue.replace(',', '.').toDoubleOrNull()
        val target = editedProgramTarget(initialTarget, targetMetric, value, targetLabel)
        return program.copy(targets = listOfNotNull(target) + program.targets.drop(1))
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("program-builder"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (initial.name.isBlank()) {
                        appText(
                            language,
                            "New program",
                            "Nuevo programa",
                            "Programa nou",
                            "Nuovo programma",
                        )
                    } else {
                        appText(language, "Edit program", "Editar programa", "Edita el programa", "Modifica programma")
                    },
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = cancel, modifier = Modifier.testTag("program-builder-cancel")) {
                    Text(appText(language, "Cancel", "Cancelar", "Cancel·la", "Annulla"))
                }
            }
        }
        item {
            Text(
                appText(language, "Step ${step + 1} of 2", "Paso ${step + 1} de 2", "Pas ${step + 1} de 2", "Passaggio ${step + 1} di 2"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("program-builder-error")) } }
        if (step == 0) {
            item {
                androidx.compose.material3.OutlinedTextField(
                    program.name,
                    { program = program.copy(name = it.take(80)) },
                    Modifier.fillMaxWidth().testTag("program-builder-name"),
                    label = { Text(appText(language, "Name", "Nombre", "Nom", "Nome")) },
                    singleLine = true,
                )
            }
            item {
                androidx.compose.material3.OutlinedTextField(
                    program.description,
                    { program = program.copy(description = it.take(2000)) },
                    Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("program-builder-description"),
                    label = {
                        Text(
                            appText(
                                language,
                                "Description (optional)",
                                "Descripción (opcional)",
                                "Descripció (opcional)",
                                "Descrizione (facoltativa)",
                            ),
                        )
                    },
                )
            }
            item {
                Text(appText(language, "Discipline", "Disciplina", "Disciplina", "Disciplina"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramDiscipline.entries.forEach { d ->
                        FilterChip(
                            selected = program.discipline == d,
                            onClick = { program = program.copy(discipline = d) },
                            label = { Text(disciplineLabel(d, spanish, language)) },
                            modifier = Modifier.testTag("program-builder-discipline-${d.name.lowercase()}"),
                        )
                    }
                }
            }
            item {
                Text(appText(language, "Level", "Nivel", "Nivell", "Livello"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramLevel.entries.forEach { l ->
                        FilterChip(
                            selected = program.level == l,
                            onClick = { program = program.copy(level = l) },
                            label = { Text(levelLabel(l, spanish, language)) },
                            modifier = Modifier.testTag("program-builder-level-${l.name.lowercase()}"),
                        )
                    }
                }
            }
            item {
                Stepper(appText(language, "Weeks", "Semanas", "Setmanes", "Settimane"), program.weeks, 1..52, "program-builder-weeks") {
                    program = program.copy(weeks = it)
                }
            }
            item {
                Stepper(
                    appText(language, "Sessions per week", "Sesiones por semana", "Sessions per setmana", "Sessioni a settimana"),
                    program.sessionsPerWeek,
                    1..7,
                    "program-builder-sessions",
                ) {
                    program = program.copy(sessionsPerWeek = it)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        appText(language, "Schedule", "Calendario", "Calendari", "Calendario"),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ProgramScheduleMode.entries.forEach { mode ->
                            FilterChip(
                                selected = program.scheduleMode == mode,
                                onClick = { program = program.copy(scheduleMode = mode) },
                                label = { Text(scheduleModeLabel(mode, spanish, language)) },
                                modifier = Modifier.testTag("program-builder-schedule-${mode.name.lowercase()}"),
                            )
                        }
                    }
                    Text(
                        when (program.scheduleMode) {
                            ProgramScheduleMode.CALENDAR ->
                                appText(
                                    language,
                                    "Sessions follow their suggested weekdays from the start date.",
                                    "Las sesiones siguen sus días sugeridos desde la fecha inicial.",
                                    "Les sessions segueixen els dies suggerits des de la data inicial.",
                                    "Le sessioni seguono i giorni suggeriti dalla data iniziale.",
                                )
                            ProgramScheduleMode.FLEXIBLE_WEEK ->
                                appText(
                                    language,
                                    "Do each week's sessions in any order and on any day of that week.",
                                    "Haz las sesiones de cada semana en cualquier orden y día.",
                                    "Fes les sessions de cada setmana en qualsevol ordre i dia.",
                                    "Esegui le sessioni della settimana in qualsiasi ordine e giorno.",
                                )
                            ProgramScheduleMode.ROLLING_SEQUENCE ->
                                appText(
                                    language,
                                    "The next session starts after the previous one is completed.",
                                    "La siguiente sesión empieza después de completar la anterior.",
                                    "La sessió següent comença després de completar l'anterior.",
                                    "La sessione successiva parte dopo il completamento della precedente.",
                                )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (program.scheduleMode == ProgramScheduleMode.ROLLING_SEQUENCE) {
                        Stepper(
                            appText(language, "Rest days", "Días de descanso", "Dies de descans", "Giorni di riposo"),
                            program.restDaysBetweenSessions,
                            0..14,
                            "program-builder-rest-days",
                        ) { program = program.copy(restDaysBetweenSessions = it) }
                    }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        appText(
                            language,
                            "Program target (optional)",
                            "Objetivo del programa (opcional)",
                            "Objectiu del programa (opcional)",
                            "Obiettivo del programma (facoltativo)",
                        ),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = targetMetric == null,
                            onClick = { targetMetric = null },
                            label = { Text(appText(language, "None", "Ninguno", "Cap", "Nessuno")) },
                            modifier = Modifier.testTag("program-builder-target-none"),
                        )
                        ProgramTargetMetric.entries.forEach { metric ->
                            FilterChip(
                                selected = targetMetric == metric,
                                onClick = { targetMetric = metric },
                                label = { Text(targetMetricLabel(metric, language)) },
                                modifier = Modifier.testTag("program-builder-target-${metric.name.lowercase()}"),
                            )
                        }
                    }
                    if (targetMetric != null) {
                        androidx.compose.material3.OutlinedTextField(
                            targetValue,
                            { targetValue = it.take(12) },
                            Modifier.fillMaxWidth().testTag("program-builder-target-value"),
                            label = {
                                Text(appText(language, "Target value", "Valor objetivo", "Valor objectiu", "Valore obiettivo"))
                            },
                            isError = !targetIsValid,
                            singleLine = true,
                        )
                        androidx.compose.material3.OutlinedTextField(
                            targetLabel,
                            { targetLabel = it.take(80) },
                            Modifier.fillMaxWidth().testTag("program-builder-target-label"),
                            label = {
                                Text(
                                    appText(
                                        language,
                                        "Display label (optional)",
                                        "Etiqueta visible (opcional)",
                                        "Etiqueta visible (opcional)",
                                        "Etichetta visibile (facoltativa)",
                                    ),
                                )
                            },
                            singleLine = true,
                        )
                    }
                }
            }
            item {
                Button(
                    onClick = {
                        program = sized
                        step = 1
                    },
                    enabled = program.name.isNotBlank() && targetIsValid,
                    modifier = Modifier.fillMaxWidth().testTag("program-builder-next"),
                ) {
                    Text(
                        appText(
                            language,
                            "Next: plan sessions",
                            "Siguiente: planificar sesiones",
                            "Següent: planifica les sessions",
                            "Avanti: pianifica sessioni",
                        ),
                    )
                }
            }
        } else {
            item {
                Text(
                    appText(
                        language,
                        "Tap a slot to pick a workout from the library, or mark it as rest.",
                        "Toca un hueco para elegir un entrenamiento de la biblioteca o marcarlo como descanso.",
                        "Toca un espai per triar un entrenament de la biblioteca o marcar-lo com a descans.",
                        "Tocca uno spazio per scegliere un allenamento dalla libreria o contrassegnarlo come riposo.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (program.weeks > 1) {
                item {
                    OpenTrainingOutlinedButton(
                        onClick = {
                            val first = program.sessions.filter { it.week == 1 }
                            program =
                                program.copy(
                                    sessions =
                                        first +
                                            (2..program.weeks).flatMap { week ->
                                                first.map { it.copy(id = "${program.id}-w$week-s${it.index}", week = week) }
                                            },
                                )
                        },
                        enabled = program.sessions.any { it.week == 1 },
                        modifier = Modifier.fillMaxWidth().testTag("program-builder-repeat"),
                    ) {
                        Text(
                            appText(
                                language,
                                "Repeat week 1 in every week",
                                "Repetir la semana 1 en todas las semanas",
                                "Repeteix la setmana 1 a totes les setmanes",
                                "Ripeti la settimana 1 in tutte le settimane",
                            ),
                        )
                    }
                }
            }
            (1..program.weeks).forEach { week ->
                item(key = "builder-week-$week") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            appText(language, "Week $week", "Semana $week", "Setmana $week", "Settimana $week"),
                            Modifier.semantics { heading() },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        (1..program.sessionsPerWeek).forEach { index ->
                            val session = program.sessions.firstOrNull { it.week == week && it.index == index }
                            Card(
                                onClick = { slot = week to index },
                                modifier = Modifier.fillMaxWidth().testTag("program-builder-slot-$week-$index"),
                            ) {
                                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("$index", Modifier.size(24.dp), style = MaterialTheme.typography.labelLarge)
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            session?.let { sessionTitle(it, workouts, spanish, language) }
                                                ?: appText(
                                                    language,
                                                    "Empty — tap to plan",
                                                    "Vacío — toca para planificar",
                                                    "Buit — toca per planificar",
                                                    "Vuoto — tocca per pianificare",
                                                ),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color =
                                                if (session == null) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                        )
                                        session?.suggestedDay?.let {
                                            Text(
                                                dayLabel(it, spanish, language),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (empty.isNotEmpty()) {
                item {
                    Text(
                        appText(
                            language,
                            "${empty.size} empty slot(s). Save as a draft to finish later, or fill them in to start the program.",
                            "${empty.size} hueco(s) vacío(s). Guárdalo como borrador " +
                                "para terminar luego, o rellénalos para empezar el programa.",
                            "${empty.size} espai(s) buit(s). Desa l'esborrany per acabar més tard, " +
                                "o omple'ls per començar el programa.",
                            "${empty.size} spazio/i vuoti. Salva una bozza per finire più tardi, " +
                                "oppure compilali per iniziare il programma.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("program-builder-empty-warning"),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OpenTrainingOutlinedButton(onClick = { step = 0 }, modifier = Modifier.weight(1f).testTag("program-builder-back")) {
                        Text(appText(language, "Back", "Atrás", "Torna", "Indietro"))
                    }
                    OpenTrainingOutlinedButton(
                        onClick = { save(withTarget().copy(draft = true)) },
                        modifier = Modifier.weight(1f).testTag("program-builder-draft"),
                    ) { Text(appText(language, "Save draft", "Guardar borrador", "Desa l'esborrany", "Salva bozza")) }
                }
            }
            item {
                Button(
                    onClick = { if (empty.isNotEmpty()) confirmEmpty = true else save(withTarget().copy(draft = false)) },
                    enabled = program.sessions.any { !it.rest } && targetIsValid,
                    modifier = Modifier.fillMaxWidth().testTag("program-builder-save"),
                ) { Text(appText(language, "Save program", "Guardar programa", "Desa el programa", "Salva programma")) }
            }
        }
    }

    slot?.let { (week, index) ->
        SlotSheet(
            week = week,
            index = index,
            current = program.sessions.firstOrNull { it.week == week && it.index == index },
            library = library,
            spanish = spanish,
            close = { slot = null },
            update = { session ->
                program =
                    program.copy(
                        sessions =
                            program.sessions.filterNot { it.week == week && it.index == index } +
                                listOfNotNull(session?.copy(id = session.id.ifBlank { "${program.id}-w$week-s$index" })),
                    )
            },
        )
    }

    if (confirmEmpty) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text(appText(language, "Empty slots", "Huecos vacíos", "Espais buits", "Spazi vuoti")) },
            text = {
                Text(
                    appText(
                        language,
                        "Empty slots become free days in the schedule. Save anyway?",
                        "Los huecos vacíos quedan como días libres en el calendario. ¿Guardar de todos modos?",
                        "Els espais buits esdevenen dies lliures al calendari. Vols desar igualment?",
                        "Gli spazi vuoti diventano giorni liberi nel calendario. Salvare comunque?",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEmpty = false
                        save(withTarget().copy(draft = false))
                    },
                    modifier = Modifier.testTag("program-builder-save-confirm"),
                ) { Text(appText(language, "Save", "Guardar", "Desa", "Salva")) }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmEmpty = false
                }) { Text(appText(language, "Keep editing", "Seguir editando", "Continua editant", "Continua a modificare")) }
            },
        )
    }
}

@Composable
private fun Stepper(
    label: String,
    value: Int,
    range: IntRange,
    tag: String,
    change: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        OpenTrainingOutlinedButton(
            onClick = { change(value - 1) },
            enabled = value > range.first,
            modifier = Modifier.testTag("$tag-minus"),
        ) {
            Text("−")
        }
        Text("$value", Modifier.padding(horizontal = 16.dp).testTag("$tag-value"), style = MaterialTheme.typography.titleMedium)
        OpenTrainingOutlinedButton(
            onClick = { change(value + 1) },
            enabled = value < range.last,
            modifier = Modifier.testTag("$tag-plus"),
        ) {
            Text("+")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SlotSheet(
    week: Int,
    index: Int,
    current: ProgramSession?,
    library: LibraryState,
    spanish: Boolean,
    close: () -> Unit,
    update: (ProgramSession?) -> Unit,
) {
    val language = currentAppLanguage()
    var query by rememberSaveable { mutableStateOf("") }
    var day by remember { mutableStateOf(current?.suggestedDay) }
    var notes by remember { mutableStateOf(current?.notes.orEmpty()) }
    var targetMetric by remember { mutableStateOf(current?.targets?.firstOrNull()?.metric) }
    var targetValue by remember { mutableStateOf(current?.targets?.firstOrNull()?.value?.toString().orEmpty()) }
    val base = current ?: ProgramSession(id = "", week = week, index = index)
    val results =
        remember(query, library.workouts) {
            runCatching { library.find(query, null, null, null) }.getOrDefault(library.workouts).take(40)
        }

    fun commit(session: ProgramSession?) {
        val value = targetValue.replace(',', '.').toDoubleOrNull()
        val originalTarget = current?.targets?.firstOrNull()
        val targets =
            listOfNotNull(
                editedProgramTarget(originalTarget, targetMetric, value, originalTarget?.label.orEmpty()),
            ) + current?.targets.orEmpty().drop(1)
        update(
            session?.copy(
                suggestedDay = day,
                notes = notes.trim().ifBlank { null },
                targets = targets,
            ),
        )
        close()
    }
    OpenTrainingSheet(
        title =
            appText(
                language,
                "Week $week · Session $index",
                "Semana $week · Sesión $index",
                "Setmana $week · Sessió $index",
                "Settimana $week · Sessione $index",
            ),
        onClose = close,
        closeLabel = appText(language, "Close", "Cerrar", "Tanca", "Chiudi"),
        tag = "program-builder-slot-sheet",
    ) {
        Text(
            appText(language, "Suggested day", "Día sugerido", "Dia suggerit", "Giorno suggerito"),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { d ->
                FilterChip(
                    selected = day == d,
                    onClick = { day = if (day == d) null else d },
                    label = { Text(dayLabel(d, spanish, language)) },
                    modifier = Modifier.testTag("program-builder-day-$d"),
                )
            }
        }
        androidx.compose.material3.OutlinedTextField(
            notes,
            { notes = it.take(500) },
            Modifier.fillMaxWidth().testTag("program-builder-notes"),
            label = { Text(appText(language, "Notes (optional)", "Notas (opcional)", "Notes (opcional)", "Note (facoltative)")) },
        )
        Text(
            appText(
                language,
                "Session target (optional)",
                "Objetivo de sesión (opcional)",
                "Objectiu de sessió (opcional)",
                "Obiettivo sessione (facoltativo)",
            ),
            style = MaterialTheme.typography.titleSmall,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = targetMetric == null,
                onClick = { targetMetric = null },
                label = { Text(appText(language, "None", "Ninguno", "Cap", "Nessuno")) },
            )
            listOf(
                ProgramTargetMetric.DISTANCE_M,
                ProgramTargetMetric.DURATION_SEC,
                ProgramTargetMetric.REPETITIONS,
                ProgramTargetMetric.LOAD_KG,
                ProgramTargetMetric.RPE,
            ).forEach { metric ->
                FilterChip(
                    selected = targetMetric == metric,
                    onClick = { targetMetric = metric },
                    label = { Text(targetMetricLabel(metric, language)) },
                    modifier = Modifier.testTag("program-builder-session-target-${metric.name.lowercase()}"),
                )
            }
        }
        if (targetMetric != null) {
            androidx.compose.material3.OutlinedTextField(
                targetValue,
                { targetValue = it.take(12) },
                Modifier.fillMaxWidth().testTag("program-builder-session-target-value"),
                label = { Text(appText(language, "Target value", "Valor objetivo", "Valor objectiu", "Valore obiettivo")) },
                singleLine = true,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenTrainingOutlinedButton(
                onClick = {
                    commit(
                        base.copy(workoutId = null, title = base.title ?: appText(language, "Rest", "Descanso", "Descans", "Riposo")),
                    )
                },
                modifier = Modifier.weight(1f).testTag("program-builder-rest"),
            ) { Text(appText(language, "Rest day", "Descanso", "Dia de descans", "Giorno di riposo")) }
            OpenTrainingOutlinedButton(
                onClick = {
                    update(null)
                    close()
                },
                enabled = current != null,
                modifier = Modifier.weight(1f).testTag("program-builder-clear"),
            ) { Text(appText(language, "Clear", "Vaciar", "Buida", "Svuota")) }
        }
        if (current?.workoutId != null) {
            Button(onClick = { commit(current) }, modifier = Modifier.fillMaxWidth().testTag("program-builder-keep")) {
                Text(appText(language, "Save day and notes", "Guardar día y notas", "Desa el dia i les notes", "Salva giorno e note"))
            }
        }
        androidx.compose.material3.OutlinedTextField(
            query,
            { query = it.take(60) },
            Modifier.fillMaxWidth().testTag("program-builder-search"),
            placeholder = {
                Text(
                    appText(language, "Search workouts", "Buscar entrenamientos", "Cerca entrenaments", "Cerca allenamenti"),
                )
            },
            singleLine = true,
        )
        results.forEach { workout ->
            OpenTrainingTextButton(
                onClick = { commit(base.copy(workoutId = workout.id, title = null)) },
                modifier = Modifier.fillMaxWidth().testTag("program-builder-pick-${workout.id}"),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        ContentLocalization.workout(workout, language).name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
