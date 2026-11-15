package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.domain.OneRmReference
import dev.trainingplus.core.domain.RoutineLift
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.WorkoutBlock
import java.util.Locale

private const val PLATE_STEP_KG = 2.5
private const val SECONDS_PER_MINUTE = 60

/** Turns the % of 1RM prescriptions into kilos only from a 1RM the athlete typed in; nothing is guessed. */
@Composable
internal fun RoutineLoads(
    lifts: List<RoutineLift>,
    library: LibraryState,
    maxes: List<OneRmReference>,
    save: (String, Double) -> Unit,
) {
    val language = library.preferences.language
    Column(Modifier.fillMaxWidth().testTag("routine-loads"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            appText(language, "Your loads", "Tus cargas", "Les teves càrregues", "I tuoi carichi"),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            appText(
                language,
                "Enter your one-rep max (1RM) once to see the weight for each percentage. " +
                    "Not sure of it? Estimate it with the RM calculator; never test a true max without a spotter.",
                "Escribe tu 1RM una vez para ver el peso de cada porcentaje. " +
                    "¿No lo sabes? Estímalo con la calculadora de RM; nunca pruebes un máximo real sin un compañero.",
                "Escriu el teu 1RM una vegada per veure el pes de cada percentatge. " +
                    "No el saps? Estima'l amb la calculadora de RM; mai provis un màxim real sense ajut.",
                "Inserisci il tuo 1RM una volta per vedere il peso di ogni percentuale. " +
                    "Non lo conosci? Stimalo con il calcolatore RM; non testare mai un massimale senza assistenza.",
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        lifts.forEach { lift -> RoutineLoadRow(lift, library, maxes.firstOrNull { it.movement == lift.movement }, save) }
    }
}

@Composable
private fun RoutineLoadRow(
    lift: RoutineLift,
    library: LibraryState,
    reference: OneRmReference?,
    save: (String, Double) -> Unit,
) {
    val language = library.preferences.language
    val pounds = library.preferences.unit == "lb"
    var text by rememberSaveable(lift.movement, reference?.kg) {
        mutableStateOf(reference?.kg?.let { plain(if (pounds) it / ScoreRules.POUNDS_TO_KG else it) }.orEmpty())
    }
    val entered = text.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
    val kg = entered?.let { Math.round((if (pounds) it * ScoreRules.POUNDS_TO_KG else it) * 100) / 100.0 }
    val valid = kg != null && kg in 1.0..1000.0
    val unit = if (pounds) "lb" else "kg"
    OpenTrainingCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(movementLabel(library, lift.movement), style = MaterialTheme.typography.titleSmall)
            Text("${lift.sets} × ${lift.reps} @ ${lift.percent}% 1RM")
            reference?.let {
                val load = Math.round(it.kg * lift.percent / 100.0 / PLATE_STEP_KG) * PLATE_STEP_KG
                Text(
                    "≈ ${ScoreRules.summary(PerformedScore.Load(load), pounds)}",
                    Modifier.testTag("routine-load-${lift.movement}"),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            ToolNumber(
                text,
                { text = it.take(7) },
                appText(language, "Your 1RM ($unit)", "Tu 1RM ($unit)", "El teu 1RM ($unit)", "Il tuo 1RM ($unit)"),
                "routine-1rm-${lift.movement}",
            )
            OutlinedButton(
                onClick = { save(lift.movement, requireNotNull(kg)) },
                enabled = valid && kg != reference?.kg,
                modifier = Modifier.testTag("routine-1rm-save-${lift.movement}"),
            ) { Text(appText(language, "Save 1RM", "Guardar 1RM", "Desa 1RM", "Salva 1RM")) }
        }
    }
}

/** One planned block: effort/exercise title, per-item timing for intervals, and the how-to note. */
@Composable
internal fun RoutineBlockCard(
    block: WorkoutBlock,
    library: LibraryState,
) {
    val language = library.preferences.language
    val minutes =
        block.durationSec?.takeIf { block.items.size > 1 || block.rounds != null }
            ?.let { "${(it + SECONDS_PER_MINUTE - 1) / SECONDS_PER_MINUTE} min" }
    val title = listOfNotNull(block.label, minutes).joinToString(" · ")
    OpenTrainingCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title.isNotBlank()) Text(title, style = MaterialTheme.typography.titleMedium)
            block.items.forEach { item ->
                val name = library.movements[item.movement]?.name(language) ?: movementLabel(library, item.movement)
                Text(listOfNotNull(name, item.durationSec?.let(::seconds)).joinToString(" · "))
            }
            block.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

private fun seconds(value: Int): String =
    if (value >= SECONDS_PER_MINUTE && value % SECONDS_PER_MINUTE == 0) "${value / SECONDS_PER_MINUTE} min" else "$value s"

private fun plain(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.1f", value)
