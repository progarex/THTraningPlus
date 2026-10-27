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
import dev.trainingplus.core.domain.ProgramSchedule
import dev.trainingplus.core.domain.SessionTiming
import dev.trainingplus.core.domain.TodayPlan
import dev.trainingplus.core.model.EnrollmentStatus
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramContext
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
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
                program = program,
                followed = state.following(program.id),
                workouts = workouts,
                spanish = spanish,
                error = state.error,
                viewModel = viewModel,
                actions = actions,
                edit = { editing = it },
                back = {
                    selected = null
                    viewModel.clearMessage()
                },
            )
        else ->
            ProgramsHome(
                state = state,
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
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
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
            Text(t("Programs", "Programas"), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        }
        item {
            TabRow(selectedTabIndex = tab) {
                listOf(t("Following", "Siguiendo"), t("Browse", "Explorar"), t("My programs", "Mis programas")).forEachIndexed {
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
                            t(
                                "You are not following a program yet. Browse the built-in plans or create your own.",
                                "Aún no sigues ningún programa. Explora los planes incluidos o crea el tuyo.",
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
                            label = { Text(t("All", "Todos")) },
                            modifier = Modifier.testTag("programs-filter-all"),
                        )
                        ProgramDiscipline.entries.filter { d -> builtIn.any { it.discipline == d } }.forEach { d ->
                            FilterChip(
                                selected = discipline == d.name,
                                onClick = { discipline = if (discipline == d.name) null else d.name },
                                label = { Text(disciplineLabel(d, spanish)) },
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
                            Text(t("Create program", "Crear programa"))
                        }
                        actions.createWithAi?.let {
                            OpenTrainingOutlinedButton(onClick = it, modifier = Modifier.weight(1f).testTag("programs-create-ai")) {
                                Text(t("Create with AI", "Crear con IA"))
                            }
                        }
                    }
                }
                if (mine.isEmpty()) {
                    item {
                        EmptyNote(
                            t(
                                "Programs you create or import appear here.",
                                "Los programas que crees o importes aparecen aquí.",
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
    val colors = homeDesignColors
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HomeChip(disciplineLabel(program.discipline, spanish), colors.emberSoft, colors.emberInk)
        HomeChip(levelLabel(program.level, spanish), colors.muted, colors.ink2)
        HomeChip(
            wording(
                spanish,
                "${program.weeks} wk · ${program.sessionsPerWeek}/wk",
                "${program.weeks} sem · ${program.sessionsPerWeek}/sem",
            ),
            colors.muted,
            colors.ink2,
        )
        if (program.draft) HomeChip(wording(spanish, "Draft", "Borrador"), colors.muted, colors.ink2)
        if (program.source == ProgramSource.IMPORTED) HomeChip(wording(spanish, "Imported", "Importado"), colors.muted, colors.ink2)
        if (!program.reviewed) HomeChip(wording(spanish, "Not coach-reviewed", "Sin revisión de coach"), colors.muted, colors.ink2)
    }
}

@Composable
private fun ProgramCard(
    program: Program,
    following: Boolean,
    spanish: Boolean,
    open: () -> Unit,
) {
    Card(onClick = open, modifier = Modifier.fillMaxWidth().testTag("programs-card-${program.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(program.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (following) {
                    HomeChip(wording(spanish, "Following", "Siguiendo"), homeDesignColors.ember, homeDesignColors.onEmber)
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
                    HomeChip(wording(spanish, "Primary", "Principal"), homeDesignColors.ember, homeDesignColors.onEmber)
                }
            }
            Text(todayLine(followed.today, followed.program, workouts, spanish), style = MaterialTheme.typography.bodyMedium)
            ProgressLine(followed, spanish)
        }
    }
}

@Composable
private fun ProgressLine(
    followed: FollowedProgram,
    spanish: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
            progress = { followed.progress.percent / 100f },
            modifier = Modifier.fillMaxWidth(),
            color = homeDesignColors.ember,
            trackColor = homeDesignColors.muted,
        )
        Text(
            wording(
                spanish,
                "${followed.progress.done} of ${followed.progress.total} sessions · ${followed.progress.percent}%",
                "${followed.progress.done} de ${followed.progress.total} sesiones · ${followed.progress.percent}%",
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
): String =
    session.title?.takeIf { it.isNotBlank() }
        ?: session.workoutId?.let { workouts[it]?.name ?: wording(spanish, "Workout unavailable", "Entrenamiento no disponible") }
        ?: wording(spanish, "Rest", "Descanso")

internal fun formatDay(
    date: LocalDate,
    spanish: Boolean,
): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.forLanguageTag(if (spanish) "es" else "en")))

internal fun todayLine(
    plan: TodayPlan,
    program: Program,
    workouts: Map<String, LibraryWorkout>,
    spanish: Boolean,
): String =
    when (plan) {
        is TodayPlan.Workout ->
            if (plan.timing == SessionTiming.TOMORROW) {
                wording(spanish, "Tomorrow: ", "Mañana: ") + sessionTitle(plan.session, workouts, spanish)
            } else if (plan.timing == SessionTiming.NEXT_SESSION) {
                wording(spanish, "Next session: ", "Próxima sesión: ") + sessionTitle(plan.session, workouts, spanish)
            } else if (plan.behind) {
                wording(spanish, "Catch up: ", "Ponte al día: ") + sessionTitle(plan.session, workouts, spanish) +
                    wording(spanish, " (week ${plan.session.week})", " (semana ${plan.session.week})")
            } else {
                wording(spanish, "Today: ", "Hoy: ") + sessionTitle(plan.session, workouts, spanish)
            }
        is TodayPlan.RestDay ->
            wording(spanish, "Rest day · next ", "Día de descanso · próximo ") + sessionTitle(plan.next, workouts, spanish) + " · " +
                formatDay(plan.nextDate, spanish)
        is TodayPlan.NotStarted -> wording(spanish, "Starts ", "Empieza el ") + formatDay(plan.startDate, spanish)
        TodayPlan.Paused -> wording(spanish, "Paused", "En pausa")
        TodayPlan.Completed -> wording(spanish, "Program completed 🎉", "Programa completado 🎉")
        TodayPlan.Inactive -> wording(spanish, "Left", "Abandonado")
    }.let { if (program.sessions.isEmpty()) wording(spanish, "No sessions yet", "Aún sin sesiones") else it }

internal fun disciplineLabel(
    discipline: ProgramDiscipline,
    spanish: Boolean,
) = when (discipline) {
    ProgramDiscipline.RUNNING -> wording(spanish, "Running", "Running")
    ProgramDiscipline.GYMNASTICS -> wording(spanish, "Gymnastics", "Gimnasia")
    ProgramDiscipline.HYROX -> "HYROX"
    ProgramDiscipline.STRENGTH -> wording(spanish, "Strength", "Fuerza")
    ProgramDiscipline.HYBRID -> wording(spanish, "Hybrid", "Híbrido")
    ProgramDiscipline.OTHER -> wording(spanish, "Other", "Otro")
}

internal fun levelLabel(
    level: ProgramLevel,
    spanish: Boolean,
) = when (level) {
    ProgramLevel.BEGINNER -> wording(spanish, "Beginner", "Principiante")
    ProgramLevel.INTERMEDIATE -> wording(spanish, "Intermediate", "Intermedio")
    ProgramLevel.ADVANCED -> wording(spanish, "Advanced", "Avanzado")
}

private fun dayLabel(
    day: Int,
    spanish: Boolean,
) = java.time.DayOfWeek.of(day).getDisplayName(java.time.format.TextStyle.SHORT, Locale.forLanguageTag(if (spanish) "es" else "en"))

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
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    var options by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var restartPicking by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var primary by rememberSaveable { mutableStateOf(true) }
    val enrollment = followed?.enrollment
    val handled = followed?.completions.orEmpty().associateBy { it.programSessionId }
    val next = followed?.let { ProgramSchedule.next(program, it.completions) }
    val start = enrollment?.let { LocalDate.parse(it.startDate) }
    val active = enrollment?.status == EnrollmentStatus.ACTIVE
    val missing = program.sessions.mapNotNull { it.workoutId }.filterNot { it in workouts }.distinct()

    LazyColumn(
        Modifier.fillMaxSize().testTag("programs-detail"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = back, modifier = Modifier.testTag("programs-detail-back")) { Text(t("Back", "Volver")) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { options = true }, modifier = Modifier.testTag("programs-detail-options")) {
                    Icon(Icons.Default.MoreVert, t("More options", "Más opciones"))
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
                    t(
                        "${missing.size} workout(s) in this program are not on this " +
                            "device. Those sessions can be marked done but not logged.",
                        "${missing.size} entrenamiento(s) de este programa no están en este " +
                            "dispositivo. Esas sesiones se pueden marcar como hechas, pero no registrar.",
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
                        t("Finish this draft in the builder before starting it.", "Termina este borrador en el editor antes de empezarlo."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t("Show on Home", "Mostrar en Inicio"), Modifier.weight(1f))
                            Switch(primary, { primary = it }, modifier = Modifier.testTag("programs-start-primary"))
                        }
                        Button(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().testTag("programs-start")) {
                            Text(t("Start program", "Empezar programa"))
                        }
                    }
                }
            }
        } else {
            item {
                Card(Modifier.fillMaxWidth().testTag("programs-detail-status")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(todayLine(followed.today, program, workouts, spanish), style = MaterialTheme.typography.titleSmall)
                        Text(
                            t("Started ", "Empezado el ") + formatDay(LocalDate.parse(enrollment.startDate), spanish),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        ProgressLine(followed, spanish)
                        when (enrollment.status) {
                            EnrollmentStatus.PAUSED ->
                                Button(onClick = { viewModel.resume(enrollment.id) }, modifier = Modifier.testTag("programs-resume")) {
                                    Text(t("Resume", "Reanudar"))
                                }
                            EnrollmentStatus.COMPLETED ->
                                OpenTrainingOutlinedButton(
                                    onClick = { restartPicking = true },
                                    modifier = Modifier.testTag("programs-restart"),
                                ) {
                                    Text(t("Start again", "Empezar de nuevo"))
                                }
                            else -> Unit
                        }
                    }
                }
            }
        }
        (1..program.weeks).forEach { week ->
            val sessions = program.sessions.filter { it.week == week }.sortedBy { it.index }
            item(key = "week-$week") {
                Text(
                    t("Week $week", "Semana $week"),
                    Modifier.padding(top = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (sessions.isEmpty()) {
                item(key = "week-$week-empty") {
                    Text(t("No sessions planned.", "Sin sesiones planificadas."), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(sessions, key = { it.id }) { session ->
                val completion = handled[session.id]
                val workout = session.workoutId?.let(workouts::get)
                SessionRow(
                    session = session,
                    title = sessionTitle(session, workouts, spanish),
                    date = start?.let { ProgramSchedule.sessionDate(it, session) },
                    status =
                        when {
                            session.rest -> t("Rest", "Descanso")
                            completion?.skipped == true -> t("Skipped", "Omitida")
                            completion != null -> t("Done ✓", "Hecha ✓")
                            session.id == next?.id && enrollment != null -> t("Next", "Siguiente")
                            else -> null
                        },
                    spanish = spanish,
                    actions =
                        if (enrollment == null || session.rest || !active && completion == null) {
                            emptyList()
                        } else if (completion != null) {
                            listOf(t("Undo", "Deshacer") to { viewModel.reopen(enrollment.id, session.id) })
                        } else {
                            listOfNotNull(
                                workout?.let {
                                    t("Start", "Empezar") to { actions.startSession(it, ProgramContext(enrollment.id, session.id)) }
                                },
                                t("Done", "Hecha") to { viewModel.mark(enrollment.id, session.id, false) },
                                t("Skip", "Omitir") to { viewModel.mark(enrollment.id, session.id, true) },
                            )
                        },
                )
            }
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
            closeLabel = t("Close", "Cerrar"),
            tag = "programs-options",
        ) {
            val close = { options = false }
            if (enrollment != null) {
                if (enrollment.status == EnrollmentStatus.ACTIVE) {
                    SheetOption(t("Pause", "Pausar"), "programs-pause") {
                        viewModel.pause(enrollment.id)
                        close()
                    }
                }
                if (enrollment.status == EnrollmentStatus.PAUSED) {
                    SheetOption(t("Resume", "Reanudar"), "programs-option-resume") {
                        viewModel.resume(enrollment.id)
                        close()
                    }
                }
                SheetOption(t("Restart from a date", "Reiniciar desde una fecha"), "programs-option-restart") {
                    restartPicking = true
                    close()
                }
                if (!enrollment.isPrimary && enrollment.status != EnrollmentStatus.COMPLETED) {
                    SheetOption(t("Show on Home", "Mostrar en Inicio"), "programs-make-primary") {
                        viewModel.makePrimary(enrollment.id)
                        close()
                    }
                }
            }
            if (program.source == ProgramSource.BUILT_IN) {
                SheetOption(t("Copy and edit", "Copiar y editar"), "programs-copy") {
                    edit(viewModel.copyOf(program, t("(copy)", "(copia)")))
                    close()
                }
            } else {
                SheetOption(t("Edit", "Editar"), "programs-edit") {
                    edit(program)
                    close()
                }
                SheetOption(t("Duplicate", "Duplicar"), "programs-duplicate") {
                    edit(viewModel.copyOf(program, t("(copy)", "(copia)")))
                    close()
                }
            }
            actions.share?.let { share ->
                SheetOption(t("Export / share", "Exportar / compartir"), "programs-share") {
                    share(program)
                    close()
                }
            }
            if (enrollment != null) {
                SheetOption(t("Leave program", "Dejar programa"), "programs-leave") {
                    viewModel.leave(enrollment.id)
                    close()
                }
            }
            if (program.source != ProgramSource.BUILT_IN) {
                SheetOption(t("Delete program", "Eliminar programa"), "programs-delete") {
                    confirmDelete = true
                    close()
                }
            }
        }
    }

    if (confirmDelete) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(t("Delete program?", "¿Eliminar programa?")) },
            text = {
                Text(
                    t(
                        "Its schedule and progress are removed. Logged results stay in Results.",
                        "Se eliminan su calendario y progreso. Los resultados registrados se mantienen.",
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
                ) { Text(t("Delete", "Eliminar")) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(t("Cancel", "Cancelar")) } },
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
    Card(Modifier.fillMaxWidth().testTag("programs-session-${session.id}")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val meta =
                        listOfNotNull(
                            wording(spanish, "Session ${session.index}", "Sesión ${session.index}"),
                            date?.let { formatDay(it, spanish) } ?: session.suggestedDay?.let { dayLabel(it, spanish) },
                        ).joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                status?.let { HomeChip(it, homeDesignColors.muted, homeDesignColors.ink2) }
            }
            session.notes?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
internal fun StartDateDialog(
    spanish: Boolean,
    dismiss: () -> Unit,
    pick: (LocalDate) -> Unit,
) {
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
            ) { Text(wording(spanish, "Start", "Empezar")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(wording(spanish, "Cancel", "Cancelar")) } },
    ) {
        DatePicker(
            state,
            modifier = Modifier.fillMaxWidth().testTag("programs-start-picker"),
            title = { Text(wording(spanish, "Start date", "Fecha de inicio"), Modifier.padding(start = 24.dp, top = 16.dp)) },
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
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    var program by remember(initial.id) { mutableStateOf(initial) }
    var step by rememberSaveable { mutableStateOf(0) }
    var slot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val workouts = remember(library.workouts) { library.workouts.associateBy { it.id } }
    val trimmed = program.sessions.filter { it.week <= program.weeks && it.index <= program.sessionsPerWeek }
    val sized = program.copy(sessions = trimmed)
    val empty = ProgramSchedule.emptySlots(sized)

    LazyColumn(
        Modifier.fillMaxSize().testTag("program-builder"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (initial.name.isBlank()) t("New program", "Nuevo programa") else t("Edit program", "Editar programa"),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = cancel, modifier = Modifier.testTag("program-builder-cancel")) { Text(t("Cancel", "Cancelar")) }
            }
        }
        item {
            Text(
                t("Step ${step + 1} of 2", "Paso ${step + 1} de 2"),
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
                    label = { Text(t("Name", "Nombre")) },
                    singleLine = true,
                )
            }
            item {
                androidx.compose.material3.OutlinedTextField(
                    program.description,
                    { program = program.copy(description = it.take(2000)) },
                    Modifier.fillMaxWidth().heightIn(min = 96.dp).testTag("program-builder-description"),
                    label = { Text(t("Description (optional)", "Descripción (opcional)")) },
                )
            }
            item {
                Text(t("Discipline", "Disciplina"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramDiscipline.entries.forEach { d ->
                        FilterChip(
                            selected = program.discipline == d,
                            onClick = { program = program.copy(discipline = d) },
                            label = { Text(disciplineLabel(d, spanish)) },
                            modifier = Modifier.testTag("program-builder-discipline-${d.name.lowercase()}"),
                        )
                    }
                }
            }
            item {
                Text(t("Level", "Nivel"), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgramLevel.entries.forEach { l ->
                        FilterChip(
                            selected = program.level == l,
                            onClick = { program = program.copy(level = l) },
                            label = { Text(levelLabel(l, spanish)) },
                            modifier = Modifier.testTag("program-builder-level-${l.name.lowercase()}"),
                        )
                    }
                }
            }
            item {
                Stepper(t("Weeks", "Semanas"), program.weeks, 1..52, "program-builder-weeks") { program = program.copy(weeks = it) }
            }
            item {
                Stepper(t("Sessions per week", "Sesiones por semana"), program.sessionsPerWeek, 1..7, "program-builder-sessions") {
                    program = program.copy(sessionsPerWeek = it)
                }
            }
            item {
                Button(
                    onClick = {
                        program = sized
                        step = 1
                    },
                    enabled = program.name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("program-builder-next"),
                ) { Text(t("Next: plan sessions", "Siguiente: planificar sesiones")) }
            }
        } else {
            item {
                Text(
                    t(
                        "Tap a slot to pick a workout from the library, or mark it as rest.",
                        "Toca un hueco para elegir un entrenamiento de la biblioteca o marcarlo como descanso.",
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
                    ) { Text(t("Repeat week 1 in every week", "Repetir la semana 1 en todas las semanas")) }
                }
            }
            (1..program.weeks).forEach { week ->
                item(key = "builder-week-$week") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            t("Week $week", "Semana $week"),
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
                                            session?.let { sessionTitle(it, workouts, spanish) }
                                                ?: t("Empty — tap to plan", "Vacío — toca para planificar"),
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
                                                dayLabel(it, spanish),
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
                        t(
                            "${empty.size} empty slot(s). Save as a draft to finish later, or fill them in to start the program.",
                            "${empty.size} hueco(s) vacío(s). Guárdalo como borrador " +
                                "para terminar luego, o rellénalos para empezar el programa.",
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
                        Text(t("Back", "Atrás"))
                    }
                    OpenTrainingOutlinedButton(
                        onClick = { save(program.copy(draft = true)) },
                        modifier = Modifier.weight(1f).testTag("program-builder-draft"),
                    ) { Text(t("Save draft", "Guardar borrador")) }
                }
            }
            item {
                Button(
                    onClick = { if (empty.isNotEmpty()) confirmEmpty = true else save(program.copy(draft = false)) },
                    enabled = program.sessions.any { !it.rest },
                    modifier = Modifier.fillMaxWidth().testTag("program-builder-save"),
                ) { Text(t("Save program", "Guardar programa")) }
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
            title = { Text(t("Empty slots", "Huecos vacíos")) },
            text = {
                Text(
                    t(
                        "Empty slots become free days in the schedule. Save anyway?",
                        "Los huecos vacíos quedan como días libres en el calendario. ¿Guardar de todos modos?",
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmEmpty = false
                        save(program.copy(draft = false))
                    },
                    modifier = Modifier.testTag("program-builder-save-confirm"),
                ) { Text(t("Save", "Guardar")) }
            },
            dismissButton = { TextButton(onClick = { confirmEmpty = false }) { Text(t("Keep editing", "Seguir editando")) } },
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
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    var query by rememberSaveable { mutableStateOf("") }
    var day by remember { mutableStateOf(current?.suggestedDay) }
    var notes by remember { mutableStateOf(current?.notes.orEmpty()) }
    val base = current ?: ProgramSession(id = "", week = week, index = index)
    val results =
        remember(query, library.workouts) {
            runCatching { library.find(query, null, null, null) }.getOrDefault(library.workouts).take(40)
        }

    fun commit(session: ProgramSession?) {
        update(session?.copy(suggestedDay = day, notes = notes.trim().ifBlank { null }))
        close()
    }
    OpenTrainingSheet(
        title = t("Week $week · Session $index", "Semana $week · Sesión $index"),
        onClose = close,
        closeLabel = t("Close", "Cerrar"),
        tag = "program-builder-slot-sheet",
    ) {
        Text(t("Suggested day", "Día sugerido"), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { d ->
                FilterChip(
                    selected = day == d,
                    onClick = { day = if (day == d) null else d },
                    label = { Text(dayLabel(d, spanish)) },
                    modifier = Modifier.testTag("program-builder-day-$d"),
                )
            }
        }
        androidx.compose.material3.OutlinedTextField(
            notes,
            { notes = it.take(500) },
            Modifier.fillMaxWidth().testTag("program-builder-notes"),
            label = { Text(t("Notes (optional)", "Notas (opcional)")) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenTrainingOutlinedButton(
                onClick = { commit(base.copy(workoutId = null, title = base.title ?: t("Rest", "Descanso"))) },
                modifier = Modifier.weight(1f).testTag("program-builder-rest"),
            ) { Text(t("Rest day", "Descanso")) }
            OpenTrainingOutlinedButton(
                onClick = {
                    update(null)
                    close()
                },
                enabled = current != null,
                modifier = Modifier.weight(1f).testTag("program-builder-clear"),
            ) { Text(t("Clear", "Vaciar")) }
        }
        if (current?.workoutId != null) {
            Button(onClick = { commit(current) }, modifier = Modifier.fillMaxWidth().testTag("program-builder-keep")) {
                Text(t("Save day and notes", "Guardar día y notas"))
            }
        }
        androidx.compose.material3.OutlinedTextField(
            query,
            { query = it.take(60) },
            Modifier.fillMaxWidth().testTag("program-builder-search"),
            placeholder = { Text(t("Search workouts", "Buscar entrenamientos")) },
            singleLine = true,
        )
        results.forEach { workout ->
            OpenTrainingTextButton(
                onClick = { commit(base.copy(workoutId = workout.id, title = null)) },
                modifier = Modifier.fillMaxWidth().testTag("program-builder-pick-${workout.id}"),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Text(workout.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text(workout.category.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
