package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object TrackingRules {
    fun activityName(
        workout: LibraryWorkout,
        language: AppLanguage,
    ): String {
        if (language == AppLanguage.ENGLISH || language == AppLanguage.SPANISH) {
            return activityName(
                workout,
                language == AppLanguage.SPANISH,
            )
        }
        val index = listOf("live-free-run", "live-hike", "live-bike", "live-walk", "live-trail-run").indexOf(workout.id)
        val original = activities.getOrNull(index) ?: return workout.name
        if (original.name != workout.name) return workout.name
        return (
            if (language == AppLanguage.ITALIAN) {
                listOf("Corsa libera", "Escursionismo", "Bicicletta", "Camminata", "Corsa in montagna")
            } else {
                listOf("Cursa lliure", "Senderisme", "Bicicleta", "Caminada", "Cursa de muntanya")
            }
        )[index]
    }

    fun activityName(
        workout: LibraryWorkout,
        spanish: Boolean,
    ): String =
        if (!spanish) {
            workout.name
        } else {
            when (workout.id) {
                "live-free-run" -> "Carrera libre"
                "live-hike" -> "Senderismo"
                "live-bike" -> "Bicicleta"
                "live-walk" -> "Caminata"
                "live-trail-run" -> "Carrera de monta\u00f1a"
                else -> workout.name
            }
        }

    val movements =
        listOf(
            CatalogMovement("outdoor-hike", "Hiking", "Senderismo", Measure.DISTANCE, "ENDURANCE"),
            CatalogMovement("outdoor-bike", "Cycling", "Ciclismo", Measure.DISTANCE, "ENDURANCE"),
            CatalogMovement("outdoor-walk", "Walking", "Caminata", Measure.DISTANCE, "ENDURANCE"),
            CatalogMovement("outdoor-trail-run", "Trail running", "Carrera de monta\u00f1a", Measure.DISTANCE, "ENDURANCE"),
        )
    val activities: List<LibraryWorkout> =
        listOf(
            "free-run" to "Free run",
            "hike" to "Hike",
            "bike" to "Bike",
            "walk" to "Walk",
            "trail-run" to "Trail run",
        ).map { (id, name) ->
            LibraryWorkout(
                id = "live-$id",
                name = name,
                category = "LIVE",
                blocks =
                    listOf(
                        WorkoutBlock(
                            WorkoutFormat.ENDURANCE,
                            ScoreType.DISTANCE_TIME,
                            listOf(Prescription(if (id == "free-run") "run" else "outdoor-$id")),
                        ),
                    ),
                tags = listOf("outdoor", id),
                gpsTracking = true,
                description = "Open-ended outdoor activity. GPS is optional; manual logging is always available.",
            )
        }

    fun validateCustom(
        workout: LibraryWorkout,
        movementKeys: Set<String>,
    ) {
        require(workout.id.startsWith("custom-") && workout.name.trim().length in 1..100) { "Enter a workout name (1-100 characters)." }
        require(workout.blocks.isNotEmpty()) { "Add at least one workout block." }
        if (workout.blocks.any { it.freeform }) return FreeformWorkouts.validate(workout)
        workout.blocks.forEach { block ->
            WorkoutSchemes.validate(block)
            require(block.effectiveScoreType in LibraryRules.allowedScores(block.format, block.timeCapSec != null))
            require(block.items.isNotEmpty() && block.items.all { it.movement in movementKeys })
            require(block.rounds == null || block.rounds?.let { it in 1..1000 } == true)
            require(block.durationSec == null || block.durationSec?.let { it in 1..359999 } == true)
            require(block.timeCapSec == null || block.timeCapSec?.let { it in 1..359999 } == true)
            require(block.intervalSec == null || block.intervalSec?.let { it in 1..359999 } == true)
            require(block.format != WorkoutFormat.AMRAP || block.durationSec != null) { "Enter the AMRAP duration." }
            require(
                block.format !in setOf(WorkoutFormat.EMOM, WorkoutFormat.INTERVALS, WorkoutFormat.TABATA) || block.rounds != null,
            ) { "Enter the number of rounds." }
            if (block.effectiveScoreType in setOf(ScoreType.LOAD_SETS, ScoreType.EACH_ROUND_REPS, ScoreType.EACH_ROUND_TIME)) {
                require(block.rounds != null) { "Enter the number of rounds / sets." }
            }
            block.items.forEach { item ->
                require(item.reps == null || item.reps?.let { it in 1..100000 } == true)
                require(item.distanceM == null || item.distanceM?.let { it.isFinite() && it > 0 } == true)
                require(item.calories == null || item.calories?.let { it in 1..100000 } == true)
                require(item.durationSec == null || item.durationSec?.let { it in 1..359999 } == true)
                item.rxLoadKg?.let { require(it.male.isFinite() && it.female.isFinite() && it.male > 0 && it.female > 0) }
            }
            if ((block.effectiveScoreType == ScoreType.ROUNDS_REPS && block.format != WorkoutFormat.DEATH_BY) ||
                block.effectiveScoreType == ScoreType.LOAD_SETS
            ) {
                require(block.repsInRound(0) != null) { "Enter reps for every movement to score rounds + reps." }
            }
        }
    }

    fun prefill(
        workout: LibraryWorkout,
        elapsedMs: Long,
        distanceM: Double,
    ): List<ScoreDraft> {
        val eligible = gpsScoreIndex(workout)
        return workout.blocks.mapIndexed { index, block ->
            if (eligible != index) return@mapIndexed ScoreDraft(finished = block.effectiveScoreType != ScoreType.COMPLETION)
            val time = ScoreRules.timeDigits((elapsedMs / 1000).coerceAtLeast(1))
            val distance = if (distanceM > 0 && distanceM.isFinite()) DistanceFormat.wholeMetres(distanceM).toLong().toString() else ""
            when (block.effectiveScoreType) {
                ScoreType.TIME -> ScoreDraft(primary = time)
                ScoreType.DISTANCE -> ScoreDraft(primary = distance)
                ScoreType.DISTANCE_TIME -> ScoreDraft(primary = distance, secondary = time)
                else -> error("Unsupported GPS score")
            }
        }
    }

    fun gpsScoreIndex(workout: LibraryWorkout): Int? =
        workout.blocks.indices.filter {
            val block = workout.blocks[it]
            (block.autoFillFromGps || workout.gpsTracking) &&
                block.effectiveScoreType in setOf(ScoreType.TIME, ScoreType.DISTANCE, ScoreType.DISTANCE_TIME)
        }.singleOrNull()

    fun gpsDistanceLocked(
        workout: LibraryWorkout,
        index: Int,
    ): Boolean =
        gpsScoreIndex(workout) == index &&
            workout.blocks[index].effectiveScoreType in setOf(ScoreType.DISTANCE, ScoreType.DISTANCE_TIME)

    fun distance(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val radians = Math.PI / 180
        val dLat = (lat2 - lat1) * radians
        val dLon = (lon2 - lon1) * radians
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(lat1 * radians) * cos(lat2 * radians) * sin(dLon / 2) * sin(dLon / 2)
        return 6371000 * 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun accepted(
        latitude: Double,
        longitude: Double,
        accuracy: Float,
        fixNanos: Long,
        nowNanos: Long,
    ): Boolean =
        latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            accuracy.isFinite() && accuracy in 0f..50f && fixNanos > 0 && nowNanos >= fixNanos &&
            nowNanos - fixNanos <= 30_000_000_000L
}
