package dev.trainingplus.core.domain

import dev.trainingplus.core.model.EnergyEstimate
import dev.trainingplus.core.model.EnergyInputs
import dev.trainingplus.core.model.EnergyStatus
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.MetabolicSex
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingIntensity
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutFormat

/** Versioned, deliberately coarse MET estimates, not measurements or nutrition targets. */
object EnergyEstimates {
    const val COMPENDIUM = "https://pacompendium.com/"
    const val CONDITIONING = "https://pacompendium.com/conditioning-exercise/"
    const val MIFFLIN = "https://reference.medscape.com/calculator/846/mifflin-st-jeor-equation-calculator"
    const val RUNNING_COST = "https://pubmed.ncbi.nlm.nih.gov/13932993/"

    fun forResult(result: TrainingResult): EnergyEstimate {
        if (result.isHealthConnect) return estimate(null, result.profile, null, null)
        result.energyEstimate?.let { return it }
        if (result.trackId != null) {
            return estimate(null, result.profile, null, null).copy(
                status = EnergyStatus.LINKED_ACTIVITY,
                assumptions = listOf("linked_gps"),
            )
        }
        val times =
            result.blocks.mapIndexed { index, performed ->
                val planned = result.workout.blocks.getOrNull(index)
                val fixedWindow =
                    planned?.durationSec?.toLong()?.takeIf {
                        it > 0 && (planned.freeform || planned.format in setOf(WorkoutFormat.AMRAP, WorkoutFormat.EMOM))
                    }
                when (val score = performed.score) {
                    is PerformedScore.Completion -> fixedWindow?.takeIf { score.done }
                    is PerformedScore.Time -> score.seconds.takeIf { seconds -> seconds > 0 }
                    is PerformedScore.DistanceTime -> score.seconds.takeIf { seconds -> seconds > 0 }
                    is PerformedScore.RoundTimes ->
                        score.seconds.takeIf { rows -> rows.isNotEmpty() && rows.all { s -> s > 0 } }
                            ?.fold(0L) { total, seconds -> if (Long.MAX_VALUE - total < seconds) Long.MIN_VALUE else total + seconds }
                            ?.takeIf { seconds -> seconds > 0 }
                    is PerformedScore.Capped ->
                        if (score.finished) {
                            score.seconds?.takeIf { seconds -> seconds > 0 }
                        } else {
                            planned?.timeCapSec?.toLong()?.takeIf { planned.freeform }
                        }
                    else -> fixedWindow
                }
            }
        val duration =
            result.performedDurationSec?.takeIf { it > 0 } ?: if (times.isNotEmpty() && times.all { it != null }) {
                times.filterNotNull().fold(0L) { total, seconds ->
                    if (total < 0 || Long.MAX_VALUE - total < seconds) Long.MIN_VALUE else total + seconds
                }.takeIf { it > 0 }
            } else {
                null
            }
        // Warm-up completion blocks add time but never decide the activity type.
        val main = result.workout.blocks.withIndex().filterNot { ExpansionWorkouts.isWarmUp(it.value) }
        val mainBlocks = main.map { it.value }
        val runningOnly =
            mainBlocks.isNotEmpty() &&
                mainBlocks.all { block ->
                    block.format == WorkoutFormat.ENDURANCE && block.items.isNotEmpty() &&
                        block.items.all { it.movement in RUNNING_MOVEMENTS }
                }
        val mainScores = main.mapNotNull { result.blocks.getOrNull(it.index)?.score }
        if (runningOnly && mainScores.size == main.size && mainScores.all { it is PerformedScore.DistanceTime }) {
            val distance = mainScores.sumOf { (it as PerformedScore.DistanceTime).metres }
            val runningSeconds = mainScores.sumOf { (it as PerformedScore.DistanceTime).seconds }
            return running(distance, if (main.size == result.workout.blocks.size) duration else runningSeconds, result.profile)
        }
        val strength = mainBlocks.isNotEmpty() && mainBlocks.all { it.format == WorkoutFormat.STRENGTH }
        val circuit =
            !strength && mainBlocks.isNotEmpty() &&
                mainBlocks.all {
                    it.format in
                        setOf(
                            WorkoutFormat.FOR_TIME,
                            WorkoutFormat.AMRAP,
                            WorkoutFormat.EMOM,
                            WorkoutFormat.INTERVALS,
                            WorkoutFormat.TABATA,
                            WorkoutFormat.STRENGTH,
                        )
                }
        val vigorous = result.profile.trainingIntensity == TrainingIntensity.VIGOROUS
        val met =
            when {
                strength -> if (vigorous) 6.0 else 3.5
                circuit -> 5.0
                else -> null
            }
        val code =
            when {
                strength -> if (vigorous) "02050" else "02054"
                circuit -> "02035"
                else -> null
            }
        return estimate(duration, result.profile, met, code).copy(
            assumptions =
                listOfNotNull(
                    if (strength) {
                        "resistance_met"
                    } else if (circuit) {
                        "circuit_met"
                    } else {
                        null
                    },
                    if (result.performedDurationSec != null) "recorded_session_duration" else "recorded_score_duration_only",
                    "lifted_load_not_calorie_formula",
                ),
        )
    }

    /** Profile must be the activity-start snapshot. Null means a legacy/reference activity. */
    fun forActivity(
        sport: String?,
        durationSec: Long?,
        profile: LocalProfile? = null,
        distanceM: Double? = null,
    ): EnergyEstimate {
        if (sport?.lowercase() in setOf("running", "run", "free-run", "trail-run") && distanceM != null) {
            return running(distanceM, durationSec, profile)
        }
        // Curated general-effort entries; no speed-dependent intensity is inferred from GPS.
        val (met, code) =
            when (sport?.lowercase()) {
                "walking", "walk" -> 3.5 to "17250"
                "running", "run", "free-run" -> 7.5 to "12020"
                "trail-run" -> 9.3 to "12140"
                "hiking", "hike" -> 6.0 to "17080"
                "cycling", "cycle", "bike", "biking" -> 7.0 to "01014"
                else -> null to null
            }

        return estimate(durationSec, profile, met, code).copy(
            assumptions =
                listOf("general_effort_no_speed_inference", "moving_duration_only") +
                    if (profile == null) listOf("no_historical_profile") else emptyList(),
        )
    }

    internal val RUNNING_MOVEMENTS =
        setOf(
            "run", "outdoor-trail-run", "easy_jog", "tempo_run", "long_run", "progression_run", "fartlek_run", "recovery_jog",
            "treadmill_run",
        )

    private fun running(
        distanceM: Double,
        durationSec: Long?,
        profile: LocalProfile?,
    ): EnergyEstimate {
        val distance = distanceM.takeIf { it.isFinite() && it > 0 }
        val hours = durationSec?.takeIf { it > 0 }?.div(3600.0)
        // Average net level-ground cost: 1 kcal/kg/km, not a measurement of personal effort.
        val met = if (distance != null && hours != null) 1 + distance / 1000 / hours else null
        val base = estimate(durationSec, profile, met, null)
        val weight = profile?.bodyweightKg ?: 70.0
        val active = if (base.activeKcal != null && distance != null) weight * distance / 1000 else null
        return base.copy(
            methodVersion = "running-distance-v1/mifflin-v1",
            activeKcal = active,
            grossKcal = active?.let { it + weight * requireNotNull(hours) },
            inputs = base.inputs.copy(distanceM = distance, runningKcalPerKgKm = 1.0),
            assumptions =
                listOf("average_level_ground_running_cost", "terrain_efficiency_not_calibrated", "moving_duration_only") +
                    if (profile == null) listOf("no_historical_profile") else emptyList(),
            missing =
                base.missing.filterNot { it == "supported_activity" } +
                    if (distance == null) listOf("recorded_distance") else emptyList(),
            sources = base.sources + RUNNING_COST,
        )
    }

    private fun estimate(
        durationSec: Long?,
        profile: LocalProfile?,
        met: Double?,
        code: String?,
    ): EnergyEstimate {
        val duration = durationSec?.takeIf { it > 0 }
        val weight = profile?.bodyweightKg
        val missing =
            buildList {
                if (weight == null) add("bodyweight")
                if (profile?.metabolicSex == null) add("metabolic_sex")
                if (profile?.ageYears == null) add("age")
                if (profile?.ageAsOf == null) add("age_as_of")
                if (profile?.heightCm == null) add("height")
                if (profile?.trainingIntensity == null) add("intensity")
                if (duration == null) add("recorded_duration")
                if (met == null) add("supported_activity")
            }
        val adult = profile?.ageYears?.takeIf { it >= 18 && profile.ageAsOf != null }
        val height = profile?.heightCm
        val sex = profile?.metabolicSex
        val rmr =
            if (weight != null && adult != null && height != null && sex != null) {
                10 * weight + 6.25 * height - 5 * adult +
                    if (sex == MetabolicSex.MALE) 5 else -161
            } else {
                null
            }
        val effectiveWeight = weight ?: 70.0
        val hours = duration?.div(3600.0)
        val unsupportedAge = profile?.ageYears?.let { it < 18 || it > 59 } ?: false
        val available = hours != null && met != null && !unsupportedAge
        return EnergyEstimate(
            status =
                when {
                    unsupportedAge -> EnergyStatus.UNSUPPORTED_AGE
                    !available -> EnergyStatus.UNAVAILABLE
                    weight == null -> EnergyStatus.REFERENCE
                    else -> EnergyStatus.ESTIMATE
                },
            activeKcal = if (available) (met!! - 1) * effectiveWeight * hours!! else null,
            grossKcal = if (available) met!! * effectiveWeight * hours!! else null,
            restingKcalPerDay = rmr?.takeIf { it > 0 && !unsupportedAge },
            inputs =
                EnergyInputs(
                    weight, if (weight == null) 70.0 else null, duration, met, code,
                    profile?.metabolicSex, profile?.ageYears, profile?.ageAsOf, profile?.heightCm, profile?.trainingIntensity,
                ),
            missing = missing,
            sources =
                listOf(
                    COMPENDIUM,
                    CONDITIONING,
                    "https://pacompendium.com/walking/",
                    "https://pacompendium.com/running/",
                    "https://pacompendium.com/bicycling/",
                    MIFFLIN,
                ),
        )
    }
}
