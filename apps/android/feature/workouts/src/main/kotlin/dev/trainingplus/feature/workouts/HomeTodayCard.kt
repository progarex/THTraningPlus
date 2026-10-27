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
    val plan = followed.today
    val session = (plan as? TodayPlan.Workout)?.session
    val workout = session?.workoutId?.let(workouts::get)
    OpenTrainingCard(onClick = open, modifier = Modifier.fillMaxWidth().testTag("home-today")) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeIconBox(BrandR.drawable.ic_nav_programs, colors.emberSoft, colors.emberInk)
                Column(Modifier.weight(1f)) {
                    Text(
                        when (plan) {
                            is TodayPlan.Workout ->
                                if (plan.timing == SessionTiming.TOMORROW) {
                                    wording(spanish, "Tomorrow", "Mañana")
                                } else if (plan.timing == SessionTiming.NEXT_SESSION) {
                                    wording(spanish, "Next session", "Próxima sesión")
                                } else if (plan.behind) {
                                    wording(
                                        spanish,
                                        "Catch-up session",
                                        "Sesión pendiente",
                                    )
                                } else {
                                    wording(spanish, "Today's workout", "Entrenamiento de hoy")
                                }
                            is TodayPlan.RestDay -> wording(spanish, "Rest day", "Día de descanso")
                            is TodayPlan.NotStarted -> wording(spanish, "Program starts soon", "Tu programa empieza pronto")
                            TodayPlan.Paused -> wording(spanish, "Program paused", "Programa en pausa")
                            TodayPlan.Completed -> wording(spanish, "Program completed", "Programa completado")
                            TodayPlan.Inactive -> wording(spanish, "Program", "Programa")
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.ink2,
                    )
                    Text(
                        followed.program.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                session?.let {
                    sessionTitle(it, workouts, spanish) +
                        wording(spanish, " · week ${it.week}, session ${it.index}", " · semana ${it.week}, sesión ${it.index}")
                } ?: todayLine(plan, followed.program, workouts, spanish),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("home-today-session"),
            )
            LinearProgressIndicator(
                progress = { followed.progress.percent / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = colors.ember,
                trackColor = colors.muted,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    wording(
                        spanish,
                        "${followed.progress.done}/${followed.progress.total} sessions",
                        "${followed.progress.done}/${followed.progress.total} sesiones",
                    ),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink2,
                )
                OpenTrainingTextButton(onClick = open, modifier = Modifier.testTag("home-today-plan")) {
                    Text(wording(spanish, "View plan", "Ver plan"))
                }
                if (session != null && workout != null) {
                    Button(
                        onClick = { start(workout, ProgramContext(followed.enrollment.id, session.id)) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.ember, contentColor = colors.onEmber),
                        modifier = Modifier.testTag("home-today-start"),
                    ) { Text(wording(spanish, "Start", "Empezar")) }
                }
            }
        }
    }
}
