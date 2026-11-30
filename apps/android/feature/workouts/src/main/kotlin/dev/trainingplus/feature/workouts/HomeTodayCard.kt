package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.designsystem.homeDesignColors
import dev.trainingplus.core.domain.ContentLocalization
import dev.trainingplus.core.domain.SessionTiming
import dev.trainingplus.core.domain.TodayPlan
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.ProgramContext
import dev.trainingplus.core.designsystem.R as BrandR

/** Home's "Today's workout" card for the primary program enrollment. */
@Composable
internal fun HomeTodayCard(
    followed: FollowedProgram,
    workouts: Map<String, LibraryWorkout>,
    spanish: Boolean,
    start: (LibraryWorkout, ProgramContext) -> Unit,
    open: () -> Unit,
) {
    val colors = homeDesignColors
    val language = currentAppLanguage()
    val program = ContentLocalization.program(followed.program, language)
    val plan = followed.today
    val session =
        (plan as? TodayPlan.Workout)?.session?.let { original ->
            localizedScheduledSession(program, original)
        }
    val workout = session?.workoutId?.let(workouts::get)
    OpenTrainingCard(onClick = open, modifier = Modifier.fillMaxWidth().testTag("home-today")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeIconBox(BrandR.drawable.ic_nav_programs, colors.emberSoft, colors.emberInk)
                Column(Modifier.weight(1f)) {
                    Text(
                        when (plan) {
                            is TodayPlan.Workout ->
                                if (plan.recovery) {
                                    appText(
                                        language,
                                        "Recovery week",
                                        "Semana de descarga",
                                        "Setmana de descàrrega",
                                        "Settimana di recupero",
                                    )
                                } else if (plan.timing == SessionTiming.TOMORROW) {
                                    appText(language, "Tomorrow", "Mañana", "Demà", "Domani")
                                } else if (plan.timing == SessionTiming.NEXT_SESSION) {
                                    appText(language, "Next session", "Próxima sesión", "Pròxima sessió", "Prossima sessione")
                                } else if (plan.behind) {
                                    appText(
                                        language,
                                        "Catch-up session",
                                        "Sesión pendiente",
                                        "Sessió pendent",
                                        "Sessione da recuperare",
                                    )
                                } else {
                                    appText(
                                        language,
                                        "Today's workout",
                                        "Entrenamiento de hoy",
                                        "Entrenament d'avui",
                                        "Allenamento di oggi",
                                    )
                                }
                            is TodayPlan.RestDay -> appText(language, "Rest day", "Día de descanso", "Dia de descans", "Giorno di riposo")
                            is TodayPlan.NotStarted ->
                                appText(
                                    language,
                                    "Program starts soon",
                                    "Tu programa empieza pronto",
                                    "El programa comença aviat",
                                    "Il programma inizia presto",
                                )
                            TodayPlan.Paused ->
                                appText(
                                    language,
                                    "Program paused",
                                    "Programa en pausa",
                                    "Programa en pausa",
                                    "Programma in pausa",
                                )
                            TodayPlan.Completed ->
                                appText(
                                    language,
                                    "Program completed",
                                    "Programa completado",
                                    "Programa completat",
                                    "Programma completato",
                                )
                            TodayPlan.Inactive -> appText(language, "Program", "Programa", "Programa", "Programma")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.ink2,
                    )
                    Text(
                        program.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                session?.let {
                    sessionTitle(it, workouts, spanish, language) +
                        appText(
                            language, " · week ${it.week}, session ${it.index}", " · semana ${it.week}, sesión ${it.index}",
                            " · setmana ${it.week}, sessió ${it.index}", " · settimana ${it.week}, sessione ${it.index}",
                        )
                } ?: todayLine(plan, program, workouts, spanish, language),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("home-today-session"),
            )
            session?.targets?.firstOrNull()?.let { target ->
                Text(
                    targetLabel(target, language),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.emberInk,
                    modifier = Modifier.testTag("home-today-target"),
                )
            }
            LinearProgressIndicator(
                progress = { followed.progress.percent / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = colors.ember,
                trackColor = colors.muted,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    appText(
                        language,
                        "${followed.progress.done}/${followed.progress.total} sessions",
                        "${followed.progress.done}/${followed.progress.total} sesiones",
                        "${followed.progress.done}/${followed.progress.total} sessions",
                        "${followed.progress.done}/${followed.progress.total} sessioni",
                    ),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink2,
                )
                OpenTrainingTextButton(onClick = open, modifier = Modifier.testTag("home-today-plan")) {
                    Text(appText(language, "View plan", "Ver plan", "Mostra el pla", "Vedi piano"))
                }
                if (session != null && workout != null) {
                    Button(
                        onClick = { start(workout, ProgramContext(followed.enrollment.id, session.id)) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.ember, contentColor = colors.onEmber),
                        modifier = Modifier.testTag("home-today-start"),
                    ) { Text(appText(language, "Start", "Empezar", "Comença", "Inizia")) }
                }
            }
        }
    }
}
