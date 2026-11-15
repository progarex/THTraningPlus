package dev.trainingplus.core.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class RmMethod { EPLEY, BRZYCKI }

enum class RmUnit(val symbol: String) {
    KG("kg"),
    LB("lb"),
    ;

    fun toKg(value: Double): Double = if (this == LB) value * 0.45359237 else value

    fun fromKg(value: Double): Double = if (this == LB) value / 0.45359237 else value
}

enum class RmExercise(val olympic: Boolean = false) {
    BACK_SQUAT,
    FRONT_SQUAT,
    BENCH_PRESS,
    DEADLIFT,
    STRICT_PRESS,
    SNATCH(true),
    POWER_SNATCH(true),
    SQUAT_CLEAN(true),
    POWER_CLEAN(true),
    SPLIT_JERK(true),
    POWER_JERK(true),
    OTHER,
}

data class RmExerciseVariant(
    val exercise: RmExercise,
    val customName: String = "",
    val customOlympic: Boolean = false,
) {
    val olympic: Boolean get() = exercise.olympic || (exercise == RmExercise.OTHER && customOlympic)
}

sealed interface RmInput {
    val loadKg: Double
    val exercise: RmExerciseVariant
    val performedOn: LocalDate
}

data class RmConfirmedLiftSet(
    override val loadKg: Double,
    val repetitions: Int,
    val nearLimit: Boolean,
    override val exercise: RmExerciseVariant,
    override val performedOn: LocalDate,
) : RmInput

/** This input is created only after the athlete confirms a maximum for this exact variant. */
data class RmKnownMax(
    override val loadKg: Double,
    override val exercise: RmExerciseVariant,
    override val performedOn: LocalDate,
) : RmInput

enum class RmProblem {
    LOAD,
    EXERCISE,
    SINGLE_NOT_MAX,
    SOURCE_REPETITIONS,
    TARGET_REPETITIONS,
    PERCENTAGE,
    INCREMENT,
    BAR,
    MAXIMUM,
}

class RmValidationException(val problem: RmProblem) : IllegalArgumentException(problem.name)

data class RmEstimate(
    val source: RmInput,
    val method: RmMethod,
    val maximumKg: Double,
    val formulaVersion: Int = RmCalculator.FORMULA_VERSION,
) {
    val isKnownMax: Boolean get() = source is RmKnownMax
}

/** Pure local calculations. Values are canonical, unrounded kg, never training-log records. */
object RmCalculator {
    const val FORMULA_VERSION = 1
    const val MIN_LOAD_KG = 0.01
    const val MAX_LOAD_KG = 2_000.0
    val quickTargets: List<Int> = listOf(1, 2, 3, 4, 5, 6, 8, 10)
    val defaultPercentages: List<Double> = listOf(50.0, 60.0, 70.0, 75.0, 80.0, 85.0, 90.0, 95.0, 100.0)

    fun estimate(
        source: RmInput,
        method: RmMethod,
    ): RmEstimate {
        validateLoad(source.loadKg)
        if (source.exercise.exercise == RmExercise.OTHER &&
            (source.exercise.customName.isBlank() || source.exercise.customName.length > 80)
        ) {
            throw RmValidationException(RmProblem.EXERCISE)
        }
        val maximum =
            when (source) {
                is RmKnownMax -> source.loadKg
                is RmConfirmedLiftSet -> {
                    if (source.repetitions == 1) throw RmValidationException(RmProblem.SINGLE_NOT_MAX)
                    if (source.repetitions !in 2..10) throw RmValidationException(RmProblem.SOURCE_REPETITIONS)
                    when (method) {
                        RmMethod.EPLEY -> source.loadKg * (1.0 + source.repetitions / 30.0)
                        RmMethod.BRZYCKI -> source.loadKg * 36.0 / (37.0 - source.repetitions)
                    }
                }
            }
        return RmEstimate(source, method, maximum)
    }

    fun target(
        maximumKg: Double,
        repetitions: Int,
        method: RmMethod,
    ): Double {
        validateMaximum(maximumKg)
        if (repetitions !in 1..15) throw RmValidationException(RmProblem.TARGET_REPETITIONS)
        if (repetitions == 1) return maximumKg
        return when (method) {
            RmMethod.EPLEY -> maximumKg / (1.0 + repetitions / 30.0)
            RmMethod.BRZYCKI -> maximumKg * (37.0 - repetitions) / 36.0
        }
    }

    fun percentage(
        maximumKg: Double,
        percentage: Double,
    ): Double {
        validateMaximum(maximumKg)
        if (!percentage.isFinite() || percentage <= 0.0 || percentage > 100.0) {
            throw RmValidationException(RmProblem.PERCENTAGE)
        }
        val load = maximumKg * (percentage / 100.0)
        if (load <= 0.0) throw RmValidationException(RmProblem.PERCENTAGE)
        return load
    }

    /** Increment is TOTAL bar load, not a plate on one side. Null means the bar is too heavy. */
    fun roundDown(
        targetKg: Double,
        incrementKg: Double,
        barKg: Double = 0.0,
    ): Double? {
        if (!targetKg.isFinite() || targetKg <= 0.0) throw RmValidationException(RmProblem.LOAD)
        if (!incrementKg.isFinite() || incrementKg < 0.001 || incrementKg > MAX_LOAD_KG) {
            throw RmValidationException(RmProblem.INCREMENT)
        }
        if (!barKg.isFinite() || barKg < 0.0 || barKg > MAX_LOAD_KG) throw RmValidationException(RmProblem.BAR)
        if (targetKg < barKg) return null
        val bar = BigDecimal.valueOf(barKg)
        val increment = BigDecimal.valueOf(incrementKg)
        val steps = BigDecimal.valueOf(targetKg).subtract(bar).divide(increment, 0, RoundingMode.FLOOR)
        val rounded = bar.add(steps.multiply(increment)).toDouble()
        return rounded.takeIf { it > 0.0 && it <= targetKg }
    }

    fun validateLoad(loadKg: Double) {
        if (!loadKg.isFinite() || loadKg < MIN_LOAD_KG || loadKg > MAX_LOAD_KG) {
            throw RmValidationException(RmProblem.LOAD)
        }
    }

    private fun validateMaximum(maximumKg: Double) {
        if (!maximumKg.isFinite() || maximumKg < MIN_LOAD_KG || maximumKg > 4_000.0) {
            throw RmValidationException(RmProblem.MAXIMUM)
        }
    }

    /** Follows the app's comma-decimal convention, without accepting grouping or non-finite values. */
    fun parseDecimal(text: String): Double? {
        val normalized = text.trim().replace(',', '.')
        if (!decimal.matches(normalized)) return null
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun parseRepetitions(text: String): Int? = text.trim().takeIf { digits.matches(it) }?.toIntOrNull()

    private val decimal = Regex("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)")
    private val digits = Regex("[0-9]+")
}
