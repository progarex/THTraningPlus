package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.isHealthConnect

object WorkoutPresentation {
    private val outdoor =
        setOf(
            "run", "run_backwards", "outdoor-bike", "outdoor-walk", "outdoor-hike", "outdoor-trail-run",
            "easy_jog", "tempo_run", "hill_sprint", "hill_repeat", "track_repeat", "long_run", "fartlek_run",
            "recovery_jog", "progression_run", "fast_walk", "bike_endurance_ride", "strides", "rest",
        )

    fun usesRx(workout: LibraryWorkout): Boolean {
        if (workout.isHealthConnect || workout.blocks.any { it.recordActualSets }) return false
        if (workout.category in setOf("RUNNING", "CYCLING", "ENDURANCE", "LIVE", "STRENGTH", "STRENGTH_TEST", "SWIMMING")) return false
        if (workout.blocks.flatMap { it.items }.let { it.isNotEmpty() && it.all { row -> row.movement in outdoor } }) return false
        return workout.blocks.any {
            it.format in
                setOf(
                    WorkoutFormat.FOR_TIME, WorkoutFormat.AMRAP, WorkoutFormat.EMOM,
                    WorkoutFormat.INTERVALS, WorkoutFormat.TABATA, WorkoutFormat.DEATH_BY,
                )
        }
    }
}
