package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.MovementMuscles
import dev.trainingplus.core.domain.MuscleGroup
import dev.trainingplus.core.domain.MuscleMappingStatus

@Composable
internal fun MuscleGroups(
    movementId: String,
    spanish: Boolean,
) {
    val profile = MovementMuscles.forMovement(movementId)
    Column(
        Modifier.testTag("muscle-groups-$movementId"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        when (profile.status) {
            MuscleMappingStatus.REVIEWED -> {
                MuscleLine(wording(spanish, "Primary", "Principales"), profile.primary, spanish)
                if (profile.secondary.isNotEmpty()) {
                    MuscleLine(wording(spanish, "Secondary / support", "Secundarios / apoyo"), profile.secondary, spanish)
                }
            }
            MuscleMappingStatus.UNKNOWN ->
                Text(
                    wording(spanish, "Muscle groups: not yet reviewed", "Grupos musculares: sin revisión disponible"),
                    style = MaterialTheme.typography.bodySmall,
                )
            MuscleMappingStatus.NOT_APPLICABLE ->
                Text(
                    wording(spanish, "Muscle groups: not applicable (rest)", "Grupos musculares: no corresponde (descanso)"),
                    style = MaterialTheme.typography.bodySmall,
                )
        }
    }
}

@Composable
internal fun MuscleEducationNote(spanish: Boolean) {
    Text(
        wording(
            spanish,
            "Potential muscle involvement, for education only. Technique, load and variation change involvement; " +
                "these are not activation measurements or medical advice.",
            "Posible participación muscular, solo con fines educativos. La técnica, la carga y la variante cambian " +
                "la participación; no son mediciones de activación ni consejos médicos.",
        ),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
internal fun WorkoutMuscleGroups(
    movementIds: List<String>,
    spanish: Boolean,
) {
    var expanded by rememberSaveable(movementIds) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OpenTrainingTextButton(onClick = { expanded = !expanded }, modifier = Modifier.testTag("workout-muscles-toggle")) {
            Text(
                if (expanded) {
                    wording(spanish, "Hide muscle overview", "Ocultar resumen muscular")
                } else {
                    wording(spanish, "Show muscle overview", "Ver resumen muscular")
                },
            )
        }
        if (expanded) {
            val overview = MovementMuscles.overview(movementIds)
            Column(Modifier.testTag("workout-muscles-overview"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (overview.primary.isNotEmpty()) {
                    MuscleLine(wording(spanish, "Primary (combined)", "Principales (en conjunto)"), overview.primary, spanish)
                }
                if (overview.secondary.isNotEmpty()) {
                    MuscleLine(wording(spanish, "Secondary / support", "Secundarios / apoyo"), overview.secondary, spanish)
                }
                if (overview.unknownMovements > 0) {
                    Text(
                        wording(
                            spanish,
                            "${overview.unknownMovements} distinct movement(s) without reviewed metadata.",
                            "${overview.unknownMovements} movimiento(s) distinto(s) sin metadatos revisados.",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    wording(
                        spanish,
                        "Combined groups, not equal activation or a measure of workout balance. Rest is excluded.",
                        "Grupos combinados, no activación igual ni una medida del equilibrio del entrenamiento. Se excluye el descanso.",
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun MuscleLine(
    title: String,
    groups: Set<MuscleGroup>,
    spanish: Boolean,
) {
    Text(
        "$title: ${groups.sortedBy { it.ordinal }.joinToString(", ") { it.label(spanish) }}",
        style = MaterialTheme.typography.bodySmall,
    )
}
