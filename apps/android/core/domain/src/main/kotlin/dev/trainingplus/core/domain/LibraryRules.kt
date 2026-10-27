package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.WorkoutLibrary
import java.text.Normalizer
import java.util.Locale

object LibraryRules {
    fun decode(source: String): WorkoutLibrary = LibraryJson.decodeFromString<WorkoutLibrary>(source).also(::validate)

    fun validate(library: WorkoutLibrary) {
        library.let { library ->
            require(library.schemaVersion == 1) { "Unsupported workout library schema." }
            require(library.workouts.map { it.id }.distinct().size == library.workouts.size) { "Duplicate workout IDs." }
            require(library.movements.map { it.key }.distinct().size == library.movements.size) { "Duplicate movement keys." }
            val movements = library.movements.associateBy { it.key }
            library.workouts.forEach { workout ->
                require(workout.id.isNotBlank() && workout.name.isNotBlank() && workout.blocks.isNotEmpty()) {
                    "Workout identity or blocks are missing."
                }
                workout.blocks.forEach { block ->
                    WorkoutSchemes.validate(block)
                    require(block.items.isNotEmpty()) { "${workout.id}: empty block." }
                    block.items.forEach { item ->
                        require(item.movement in movements) { "${workout.id}: unknown movement ${item.movement}." }
                        require(item.reps?.let { it >= 0 } != false) { "Negative prescribed reps." }
                    }
                }
            }
        }
    }

    fun allowedScores(
        format: WorkoutFormat,
        capped: Boolean = false,
    ): Set<ScoreType> =
        when (format) {
            WorkoutFormat.FOR_TIME -> setOf(if (capped) ScoreType.TIME_OR_REPS else ScoreType.TIME)
            WorkoutFormat.AMRAP -> setOf(ScoreType.ROUNDS_REPS, ScoreType.REPS, ScoreType.CALORIES, ScoreType.ROUNDS)
            WorkoutFormat.EMOM -> setOf(ScoreType.ROUNDS, ScoreType.COMPLETION)
            WorkoutFormat.INTERVALS, WorkoutFormat.TABATA ->
                setOf(ScoreType.EACH_ROUND_REPS, ScoreType.EACH_ROUND_TIME, ScoreType.REPS)
            WorkoutFormat.STRENGTH -> setOf(ScoreType.LOAD, ScoreType.LOAD_SETS)
            WorkoutFormat.MAX_REPS -> setOf(ScoreType.REPS)
            WorkoutFormat.DEATH_BY -> setOf(ScoreType.ROUNDS_REPS)
            WorkoutFormat.ENDURANCE -> setOf(ScoreType.TIME, ScoreType.DISTANCE, ScoreType.DISTANCE_TIME)
        }

    fun searchable(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "").lowercase(Locale.ROOT)
}
