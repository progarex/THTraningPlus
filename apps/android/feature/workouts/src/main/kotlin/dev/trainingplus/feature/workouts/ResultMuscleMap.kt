package dev.trainingplus.feature.workouts

import androidx.compose.runtime.Composable
import dev.trainingplus.core.designsystem.BodyMapMuscle
import dev.trainingplus.core.designsystem.MusclesWorkedCard
import dev.trainingplus.core.domain.MuscleGroup
import dev.trainingplus.core.domain.WorkoutMuscleOverview

@Composable
internal fun ResultMuscleMap(
    overview: WorkoutMuscleOverview,
    female: Boolean,
    spanish: Boolean,
) {
    MusclesWorkedCard(
        primary = overview.primary.toBodyMap(),
        secondary = overview.secondary.toBodyMap(),
        primaryLabels = overview.primary.sortedBy { it.ordinal }.map { it.label(spanish) },
        secondaryLabels = overview.secondary.sortedBy { it.ordinal }.map { it.label(spanish) },
        initialFemale = female,
        spanish = spanish,
    )
}

private fun Set<MuscleGroup>.toBodyMap(): Set<BodyMapMuscle> = mapNotNull { group -> group.bodyMapId?.let(BodyMapMuscle::fromId) }.toSet()
