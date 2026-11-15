package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.RmCalculator
import dev.trainingplus.core.domain.RmConfirmedLiftSet
import dev.trainingplus.core.domain.RmEstimate
import dev.trainingplus.core.domain.RmExercise
import dev.trainingplus.core.domain.RmExerciseVariant
import dev.trainingplus.core.domain.RmKnownMax
import dev.trainingplus.core.domain.RmMethod
import dev.trainingplus.core.domain.RmUnit
import java.math.BigDecimal
import java.time.LocalDate

internal enum class RmMode { KNOWN_MAX, SET }

internal enum class RmField { EXERCISE, LOAD, REPS }

internal enum class RmError { EXERCISE, LOAD, REPS, SINGLE }

internal data class RmForm(
    val exercise: RmExercise = RmExercise.BACK_SQUAT,
    val customExercise: String = "",
    val customOlympic: Boolean = false,
    val mode: RmMode = RmMode.KNOWN_MAX,
    val load: String = "",
    val loadKg: Double? = null,
    val reps: String = "",
    val date: String = LocalDate.now().toString(),
    val nearLimit: Boolean = true,
    val method: RmMethod = RmMethod.EPLEY,
    val unit: RmUnit = RmUnit.KG,
) {
    val variant: RmExerciseVariant get() = RmExerciseVariant(exercise, customExercise.trim(), customOlympic)

    fun selectExercise(value: RmExercise): RmForm = copy(exercise = value)

    fun changeUnit(value: RmUnit): RmForm =
        copy(
            unit = value,
            load = loadKg?.let { BigDecimal.valueOf(value.fromKg(it)).stripTrailingZeros().toPlainString() } ?: load,
        )

    fun calculate(): RmCalculation {
        val errors = mutableMapOf<RmField, RmError>()
        if (exercise == RmExercise.OTHER && customExercise.trim().length !in 1..80) {
            errors[RmField.EXERCISE] = RmError.EXERCISE
        }
        val weight = loadKg
        if (weight == null || !weight.isFinite() || weight !in RmCalculator.MIN_LOAD_KG..RmCalculator.MAX_LOAD_KG) {
            errors[RmField.LOAD] = RmError.LOAD
        }
        val repetitions = RmCalculator.parseRepetitions(reps)
        if (mode == RmMode.SET && (repetitions == null || repetitions !in 2..10)) {
            errors[RmField.REPS] = if (repetitions == 1) RmError.SINGLE else RmError.REPS
        }
        if (errors.isNotEmpty()) return RmCalculation(errors = errors)
        val source =
            if (mode == RmMode.KNOWN_MAX) {
                RmKnownMax(requireNotNull(weight), variant, LocalDate.parse(date))
            } else {
                RmConfirmedLiftSet(requireNotNull(weight), requireNotNull(repetitions), nearLimit, variant, LocalDate.parse(date))
            }
        val estimate = RmCalculator.estimate(source, method)
        return RmCalculation(
            result =
                RmResult(
                    estimate,
                    (10 downTo 1).map { RmTargetRow(it, RmCalculator.target(estimate.maximumKg, it, method)) },
                    (50..100 step 5).map { RmTargetRow(it, RmCalculator.percentage(estimate.maximumKg, it.toDouble())) },
                    unit,
                ),
        )
    }

    companion object
}

internal data class RmTargetRow(val target: Int, val weightKg: Double)

internal data class RmResult(
    val estimate: RmEstimate,
    val repetitionRows: List<RmTargetRow>,
    val percentageRows: List<RmTargetRow>,
    val unit: RmUnit,
)

internal data class RmCalculation(val result: RmResult? = null, val errors: Map<RmField, RmError> = emptyMap())

internal fun RmForm.snapshot(): ArrayList<String> =
    arrayListOf(
        "2", exercise.name, customExercise, customOlympic.toString(), mode.name, load, loadKg?.toString().orEmpty(),
        reps, date, nearLimit.toString(), method.name, unit.name,
    )

internal fun RmForm.Companion.restore(snapshot: ArrayList<String>?): RmForm {
    if (snapshot == null) return RmForm()
    return try {
        val values =
            when {
                snapshot.size == 12 && snapshot[0] == "2" -> snapshot
                snapshot.size == 22 && snapshot[0] == "1" ->
                    arrayListOf(
                        "2", snapshot[1], snapshot[2], snapshot[3], snapshot[5], snapshot[6], snapshot[7],
                        snapshot[8], snapshot[9], snapshot[11], snapshot[12], snapshot[13],
                    )
                else -> return RmForm()
            }
        LocalDate.parse(values[8])
        RmForm(
            exercise = RmExercise.valueOf(values[1]), customExercise = values[2], customOlympic = values[3].toBooleanStrict(),
            mode = RmMode.valueOf(values[4]), load = values[5], loadKg = values[6].toDoubleOrNull(), reps = values[7],
            date = values[8], nearLimit = values[9].toBooleanStrict(),
            method =
                RmMethod.valueOf(
                    values[10],
                ),
            unit = RmUnit.valueOf(values[11]),
        )
    } catch (_: IllegalArgumentException) {
        RmForm()
    } catch (_: java.time.format.DateTimeParseException) {
        RmForm()
    }
}
