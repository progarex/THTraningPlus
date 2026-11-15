package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.domain.GoalActivity
import dev.trainingplus.core.domain.GoalPace
import dev.trainingplus.core.domain.GoalStatus
import dev.trainingplus.core.domain.TrainingTools
import dev.trainingplus.core.domain.WeeklyGoal
import dev.trainingplus.core.model.AppLanguage
import java.time.LocalDate

/** The weekly goal in force today with its pace, or null when no goal is set. */
internal data class WeeklyGoalSnapshot(val goal: WeeklyGoal, val pace: GoalPace)

internal fun weeklyGoalSnapshot(
    goals: List<WeeklyGoal>,
    activities: List<GoalActivity>,
    today: LocalDate,
): WeeklyGoalSnapshot? {
    val week = TrainingTools.week(today)
    val goal = TrainingTools.goalFor(goals, week) ?: return null
    return WeeklyGoalSnapshot(goal, TrainingTools.pace(goal, TrainingTools.progress(activities, week, today), week, today))
}

private fun sessionsText(
    language: AppLanguage,
    n: Int,
): String =
    appText(
        language,
        if (n == 1) "1 session" else "$n sessions",
        if (n == 1) "1 sesión" else "$n sesiones",
        if (n == 1) "1 sessió" else "$n sessions",
        if (n == 1) "1 sessione" else "$n sessioni",
    )

private fun daysText(
    language: AppLanguage,
    n: Int,
): String =
    appText(
        language,
        if (n == 1) "1 day" else "$n days",
        if (n == 1) "1 día" else "$n días",
        if (n == 1) "1 dia" else "$n dies",
        if (n == 1) "1 giorno" else "$n giorni",
    )

internal fun goalHeadline(
    language: AppLanguage,
    status: GoalStatus,
): String =
    when (status) {
        GoalStatus.ACHIEVED ->
            appText(
                language,
                "Weekly goal achieved",
                "Objetivo semanal cumplido",
                "Objectiu setmanal assolit",
                "Obiettivo settimanale raggiunto",
            )
        GoalStatus.ON_TRACK ->
            appText(
                language,
                "On track with your weekly goal",
                "Vas bien con tu objetivo semanal",
                "Vas bé amb l'objectiu setmanal",
                "Sei in linea con l'obiettivo settimanale",
            )
        GoalStatus.BEHIND ->
            appText(
                language,
                "Behind on your weekly goal",
                "Vas atrasado con tu objetivo semanal",
                "Vas endarrerit amb l'objectiu setmanal",
                "Sei indietro con l'obiettivo settimanale",
            )
    }

/** "2 of 4 days · 80 of 180 min": only the parts that have a target. */
internal fun goalProgressLine(
    language: AppLanguage,
    pace: GoalPace,
): String =
    listOfNotNull(
        pace.targetDays?.let {
            appText(
                language,
                "${pace.doneDays} of $it days",
                "${pace.doneDays} de $it días",
                "${pace.doneDays} de $it dies",
                "${pace.doneDays} di $it giorni",
            )
        },
        pace.targetMinutes?.let {
            appText(
                language,
                "${pace.doneMinutes} of $it min",
                "${pace.doneMinutes} de $it min",
                "${pace.doneMinutes} de $it min",
                "${pace.doneMinutes} di $it min",
            )
        },
    ).joinToString(" · ")

/** One sentence saying what is still needed, or encouragement once the goal is met. */
internal fun goalAdvice(
    language: AppLanguage,
    pace: GoalPace,
): String =
    when {
        pace.status == GoalStatus.ACHIEVED ->
            appText(
                language,
                "Well done. Anything extra is a bonus.",
                "Bien hecho. Cualquier extra es un bonus.",
                "Ben fet. Qualsevol extra és un bonus.",
                "Ottimo lavoro. Ogni extra è un bonus.",
            )
        pace.unreachable ->
            appText(
                language,
                "${sessionsText(language, pace.needDays)} needed but only ${daysText(language, pace.daysLeft)} left. " +
                    "Do what you can; the goal restarts on Monday.",
                "Faltan ${sessionsText(language, pace.needDays)} y solo quedan ${daysText(language, pace.daysLeft)}. " +
                    "Haz lo que puedas; el objetivo se reinicia el lunes.",
                "Falten ${sessionsText(language, pace.needDays)} i només queden ${daysText(language, pace.daysLeft)}. " +
                    "Fes el que puguis; l'objectiu es reinicia dilluns.",
                "Mancano ${sessionsText(language, pace.needDays)} e restano solo ${daysText(language, pace.daysLeft)}. " +
                    "Fai quello che puoi; l'obiettivo riparte lunedì.",
            )
        pace.needDays > 0 ->
            appText(
                language,
                "To go: ${sessionsText(language, pace.needDays)} in the ${daysText(language, pace.daysLeft)} left.",
                "Faltan ${sessionsText(language, pace.needDays)} en los ${daysText(language, pace.daysLeft)} que quedan.",
                "Falten ${sessionsText(language, pace.needDays)} en els ${daysText(language, pace.daysLeft)} que queden.",
                "Mancano ${sessionsText(language, pace.needDays)} nei ${daysText(language, pace.daysLeft)} rimasti.",
            )
        else -> {
            val minutes = ((pace.targetMinutes ?: 0) - pace.doneMinutes).coerceAtLeast(0)
            appText(
                language,
                "Days done. $minutes min still to add.",
                "Días cumplidos. Faltan $minutes min por sumar.",
                "Dies complerts. Falten $minutes min per sumar.",
                "Giorni completati. Mancano $minutes min.",
            )
        }
    }

@Composable
internal fun WeeklyGoalCard(
    snapshot: WeeklyGoalSnapshot,
    language: AppLanguage,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val pace = snapshot.pace
    val container =
        when (pace.status) {
            GoalStatus.ACHIEVED -> MaterialTheme.colorScheme.primaryContainer
            GoalStatus.ON_TRACK -> MaterialTheme.colorScheme.secondaryContainer
            GoalStatus.BEHIND -> MaterialTheme.colorScheme.errorContainer
        }
    val content =
        when (pace.status) {
            GoalStatus.ACHIEVED -> MaterialTheme.colorScheme.onPrimaryContainer
            GoalStatus.ON_TRACK -> MaterialTheme.colorScheme.onSecondaryContainer
            GoalStatus.BEHIND -> MaterialTheme.colorScheme.onErrorContainer
        }
    val body: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(goalHeadline(language, pace.status), style = MaterialTheme.typography.titleMedium)
            Text(goalProgressLine(language, pace), style = MaterialTheme.typography.bodyLarge)
            val fraction =
                listOfNotNull(
                    pace.targetDays?.let { pace.doneDays / it.toFloat() },
                    pace.targetMinutes?.let { pace.doneMinutes / it.toFloat() },
                ).minOrNull()?.coerceIn(0f, 1f) ?: 0f
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            Text(goalAdvice(language, pace), style = MaterialTheme.typography.bodyMedium)
        }
    }
    val semanticsModifier = modifier.fillMaxWidth().semantics { stateDescription = goalHeadline(language, pace.status) }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = MaterialTheme.shapes.large,
            color = container,
            contentColor = content,
            modifier = semanticsModifier,
        ) {
            body()
        }
    } else {
        Surface(shape = MaterialTheme.shapes.large, color = container, contentColor = content, modifier = semanticsModifier) { body() }
    }
}
