package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import java.time.LocalDate
import java.util.Locale

object ScoreRules {
    const val POUNDS_TO_KG = 0.45359237

    fun metresPerUnit(unit: String): Double =
        when (unit) {
            "m" -> 1.0
            "km" -> 1000.0
            "mi" -> 1609.344
            else -> throw IllegalArgumentException("Unsupported distance unit.")
        }

    fun time(digits: String): Long {
        require(digits.matches(Regex("[0-9]{1,6}"))) { "Enter time as digits, e.g. 432 for 04:32." }
        val number = digits.toLong()
        val seconds = number % 100
        val minutes = number / 100 % 100
        val hours = number / 10000
        require(seconds < 60 && minutes < 60) { "Minutes and seconds must be below 60." }
        return (hours * 3600 + minutes * 60 + seconds).also { require(it > 0) { "Time must be greater than zero." } }
    }

    /** The single app-wide time style: zero-padded `MM:SS` under an hour, `HH:MM:SS` from one hour (e.g. 35:10, 01:09:30). */
    fun clock(seconds: Long): String =
        if (seconds >= 3600) {
            String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
        } else {
            String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
        }

    /** Formats typed time digits the same way as [clock]: "435" -> "04:35", "10930" -> "01:09:30". */
    fun previewTime(digits: String): String {
        val padded = digits.padStart(4, '0')
        return if (padded.length > 4) {
            "${padded.dropLast(4).padStart(2, '0')}:${padded.takeLast(4).take(2)}:${padded.takeLast(2)}"
        } else {
            "${padded.dropLast(2)}:${padded.takeLast(2)}"
        }
    }

    /** Converts whole seconds to the digit form used by time inputs ("90" -> "130"). */
    fun timeDigits(seconds: Long): String = if (seconds <= 0) "" else clock(seconds).replace(":", "").trimStart('0').ifEmpty { "0" }

    fun rowCount(block: WorkoutBlock): Int? =
        block.rounds ?: block.durationSec?.let { duration ->
            block.intervalSec?.takeIf { it > 0 }?.let { duration / it }
        }

    private fun count(raw: String): Int =
        requireNotNull(raw.toIntOrNull()) { "Enter a whole number." }.also {
            require(it in 0..1_000_000) { "Enter a number between 0 and 1000000." }
        }

    private fun quantity(raw: String): Double =
        requireNotNull(raw.replace(',', '.').toDoubleOrNull()) { "Enter a number." }.also {
            require(it.isFinite() && it > 0 && it <= 1_000_000) { "Enter a positive number up to 1000000." }
        }

    fun parse(
        block: WorkoutBlock,
        draft: ScoreDraft,
        pounds: Boolean,
    ): PerformedScore {
        require(draft.division == Division.RX || draft.modifications.trim().isNotEmpty()) {
            "Describe the prescription changes for Scaled or Rx+."
        }
        val kg = if (pounds) POUNDS_TO_KG else 1.0
        val result =
            when (block.effectiveScoreType) {
                ScoreType.TIME -> PerformedScore.Time(time(draft.primary))
                ScoreType.TIME_OR_REPS ->
                    if (draft.finished) {
                        PerformedScore.Capped(true, seconds = time(draft.primary))
                    } else {
                        PerformedScore.Capped(false, reps = count(draft.primary))
                    }
                ScoreType.ROUNDS_REPS -> PerformedScore.RoundsReps(count(draft.primary), count(draft.secondary))
                ScoreType.ROUNDS, ScoreType.REPS, ScoreType.CALORIES -> PerformedScore.Count(count(draft.primary))
                ScoreType.LOAD -> PerformedScore.Load(quantity(draft.primary) * kg)
                ScoreType.LOAD_SETS ->
                    PerformedScore.LoadSets(
                        if (block.recordActualSets) {
                            StrengthSets.loads(StrengthSets.parse(draft.sets, pounds))
                        } else {
                            draft.rows.map { quantity(it) * kg }
                        },
                    )
                ScoreType.DISTANCE -> PerformedScore.Distance(quantity(draft.primary) * metresPerUnit(draft.distanceUnit))
                ScoreType.DISTANCE_TIME ->
                    PerformedScore.DistanceTime(quantity(draft.primary) * metresPerUnit(draft.distanceUnit), time(draft.secondary))
                ScoreType.EACH_ROUND_REPS -> PerformedScore.RoundReps(draft.rows.map(::count))
                ScoreType.EACH_ROUND_TIME -> PerformedScore.RoundTimes(draft.rows.map(::time))
                ScoreType.COMPLETION -> PerformedScore.Completion(draft.finished)
            }
        validate(block, result)
        return result
    }

    fun validate(
        block: WorkoutBlock,
        score: PerformedScore,
    ) {
        val type = block.effectiveScoreType
        when (score) {
            is PerformedScore.Time -> {
                require(type == ScoreType.TIME)
                require(score.seconds in 1..359999)
            }
            is PerformedScore.Capped -> {
                require(type == ScoreType.TIME_OR_REPS)
                if (score.finished) {
                    val seconds = requireNotNull(score.seconds) { "Enter a finish time." }
                    require(score.reps == null && seconds in 1L..359999L)
                    block.timeCapSec?.let { require(seconds <= it) { "Finish time must not exceed the time cap." } }
                } else {
                    val reps = requireNotNull(score.reps) { "Enter completed reps." }
                    require(score.seconds == null && reps in 0..1_000_000)
                }
            }
            is PerformedScore.RoundsReps -> {
                require(type == ScoreType.ROUNDS_REPS && score.rounds in 0..100000 && score.extraReps >= 0)
                if (block.freeform) {
                    require(score.extraReps <= 100000)
                    return
                }
                if (block.format != WorkoutFormat.DEATH_BY && block.repScheme != null && score.rounds == block.repScheme?.size) {
                    require(score.extraReps == 0) { "All prescribed rounds are complete." }
                    return
                }
                val roundSize = requireNotNull(block.repsInRound(score.rounds)) { "Missing reps-per-round prescription." }
                require(score.extraReps < roundSize) { "Extra reps must be below $roundSize." }
            }
            is PerformedScore.Count -> {
                require(type in setOf(ScoreType.ROUNDS, ScoreType.REPS, ScoreType.CALORIES) && score.value in 0..1_000_000)
                if (type == ScoreType.ROUNDS) {
                    val maximum = rowCount(block)
                    require(maximum == null || score.value <= maximum) { "Rounds cannot exceed $maximum." }
                }
            }
            is PerformedScore.Load -> {
                require(type == ScoreType.LOAD)
                positive(score.kg)
            }
            is PerformedScore.LoadSets -> {
                require(type == ScoreType.LOAD_SETS)
                validateRows(block, score.kg)
                if (block.recordActualSets) {
                    score.kg.forEach { require(it.isFinite() && it in 0.0..2000.0) }
                } else {
                    score.kg.forEach(::positive)
                }
            }
            is PerformedScore.Distance -> {
                require(type == ScoreType.DISTANCE)
                positive(score.metres)
            }
            is PerformedScore.DistanceTime -> {
                require(type == ScoreType.DISTANCE_TIME && score.seconds in 1..359999)
                positive(score.metres)
            }
            is PerformedScore.RoundReps -> {
                require(type == ScoreType.EACH_ROUND_REPS)
                validateRows(block, score.reps)
                require(score.reps.all { it in 0..1_000_000 })
            }
            is PerformedScore.RoundTimes -> {
                require(type == ScoreType.EACH_ROUND_TIME)
                validateRows(block, score.seconds)
                require(score.seconds.all { it in 1..359999 })
            }
            is PerformedScore.Completion -> require(type == ScoreType.COMPLETION && score.done) { "Check Done to save completion." }
        }
    }

    private fun positive(value: Double) {
        require(value.isFinite() && value > 0 && value <= 1_000_000)
    }

    private fun validateRows(
        block: WorkoutBlock,
        rows: List<*>,
    ) {
        require(rows.size in 1..1000) { "Enter at least one completed set or round." }
        require(rowCount(block)?.let { if (block.recordActualSets) rows.size <= it else rows.size == it } != false) {
            "Enter every prescribed set or round."
        }
    }

    fun validate(
        result: TrainingResult,
        checkFutureDate: Boolean = true,
    ) {
        require(result.id.isNotBlank())
        require(result.blocks.size == result.workout.blocks.size && result.blocks.isNotEmpty())
        val date = LocalDate.parse(result.date)
        require(!checkFutureDate || !date.isAfter(LocalDate.now())) { "Date cannot be in the future." }
        require(result.rpe == null || result.rpe in 1..10) { "RPE must be 1-10." }
        require(result.notes.length <= 4000)
        require(
            result.workout.blocks.none {
                    block ->
                block.items.any { it.relativeLoad != null }
            } || result.profile.bodyweightKg != null,
        ) {
            "Add bodyweight in Settings > Local account before logging bodyweight-relative loads."
        }
        result.blocks.forEachIndexed { index, block ->
            require(block.modifications.length <= 2000)
            require(block.division == Division.RX || block.modifications.isNotBlank())
            validate(result.workout.blocks[index], block.score)
            val prescription = result.workout.blocks[index]
            WorkoutSchemes.validate(prescription)
            if (prescription.recordActualSets) {
                StrengthSets.validate(block.performedSets)
                require(block.performedSets.size == prescription.rounds)
                require((block.score as? PerformedScore.LoadSets)?.kg == StrengthSets.loads(block.performedSets)) {
                    "Loads must match confirmed sets."
                }
            } else {
                require(block.performedSets.isEmpty()) { "Unexpected performed sets." }
            }
        }
    }

    fun blocks(draft: LogDraft): List<BlockResult> {
        require(draft.blocks.size == draft.workout.blocks.size)
        return draft.blocks.mapIndexed { index, raw ->
            BlockResult(
                parse(draft.workout.blocks[index], raw, draft.pounds),
                raw.division,
                raw.modifications.trim(),
                if (draft.workout.blocks[index].recordActualSets) StrengthSets.parse(raw.sets, draft.pounds) else emptyList(),
            )
        }
    }

    fun comparable(
        left: TrainingResult,
        right: TrainingResult,
        index: Int,
    ): Boolean {
        if (index !in left.blocks.indices || index !in right.blocks.indices) return false
        val block = left.workout.blocks[index]
        return (left.workout.benchmarkKey ?: left.workout.id) == (right.workout.benchmarkKey ?: right.workout.id) &&
            block == right.workout.blocks[index] &&
            left.blocks[index].division == right.blocks[index].division &&
            left.blocks[index].modifications == right.blocks[index].modifications &&
            left.profile.rxSex == right.profile.rxSex &&
            (block.items.none { it.relativeLoad != null } || left.profile.bodyweightKg == right.profile.bodyweightKg)
    }

    fun isRanked(block: WorkoutBlock): Boolean =
        !block.freeform && !block.recordActualSets && block.effectiveScoreType != ScoreType.COMPLETION &&
            (
                block.effectiveScoreType != ScoreType.DISTANCE_TIME ||
                    (
                        block.format == WorkoutFormat.ENDURANCE && block.items.singleOrNull()?.let {
                            it.movement in setOf("run", "outdoor-walk") && it.distanceM == null && it.durationSec == null
                        } == true
                    )
            )

    private fun similarDistance(
        left: PerformedScore.DistanceTime,
        right: PerformedScore.DistanceTime,
    ): Boolean = kotlin.math.abs(left.metres - right.metres) <= minOf(left.metres, right.metres) * 0.01

    // Positive means improved. Open runs/walks compare pace only within a 1% distance window.
    fun compare(
        block: WorkoutBlock,
        candidate: PerformedScore,
        previous: PerformedScore,
    ): Int? {
        validate(block, candidate)
        validate(block, previous)
        if (!isRanked(block)) return null
        if (candidate is PerformedScore.DistanceTime && previous is PerformedScore.DistanceTime) {
            if (!similarDistance(candidate, previous)) return null
            return (previous.seconds / previous.metres).compareTo(candidate.seconds / candidate.metres)
        }
        if (candidate is PerformedScore.Capped && previous is PerformedScore.Capped && candidate.finished != previous.finished) {
            return if (candidate.finished) 1 else -1
        }
        return metric(block, candidate).compareTo(metric(block, previous))
    }

    fun best(
        block: WorkoutBlock,
        scores: List<PerformedScore>,
        distanceMetres: Double? = null,
    ): PerformedScore? {
        scores.forEach { validate(block, it) }
        if (!isRanked(block)) return null
        if (block.effectiveScoreType == ScoreType.DISTANCE_TIME) {
            if (distanceMetres == null) return null
            val reference = PerformedScore.DistanceTime(distanceMetres, 1)
            validate(block, reference)
            return scores.filterIsInstance<PerformedScore.DistanceTime>()
                .filter { similarDistance(reference, it) }.minByOrNull { it.seconds / it.metres }
        }
        return scores.reduceOrNull { current, next -> if (compare(block, next, current) == 1) next else current }
    }

    private fun metric(
        block: WorkoutBlock,
        score: PerformedScore,
    ): Double =
        when (score) {
            is PerformedScore.Time -> -score.seconds.toDouble()
            is PerformedScore.Capped ->
                if (score.finished) {
                    -requireNotNull(
                        score.seconds,
                    ).toDouble()
                } else {
                    requireNotNull(score.reps).toDouble()
                }
            is PerformedScore.RoundsReps ->
                if (block.format == WorkoutFormat.DEATH_BY) {
                    score.rounds.toDouble() * (score.rounds + 1) / 2 + score.extraReps
                } else if (block.repScheme != null) {
                    (0 until score.rounds).sumOf { requireNotNull(block.repsInRound(it)).toDouble() } + score.extraReps
                } else {
                    score.rounds.toDouble() * requireNotNull(block.repsInRound(score.rounds)) + score.extraReps
                }
            is PerformedScore.Count -> score.value.toDouble()
            is PerformedScore.Load -> score.kg
            is PerformedScore.LoadSets -> score.kg.max()
            is PerformedScore.Distance -> score.metres
            is PerformedScore.RoundReps -> score.reps.sumOf { it.toDouble() }
            is PerformedScore.RoundTimes -> -score.seconds.average()
            is PerformedScore.DistanceTime, is PerformedScore.Completion -> error("Unranked score")
        }

    fun isPr(
        result: TrainingResult,
        index: Int,
        all: List<TrainingResult>,
    ): Boolean {
        val block = result.workout.blocks[index]
        if (block.recordActualSets) return StrengthSets.isPr(result, index, all)
        // Each journal day is its own one-off workout, so a journal WOD has nothing to beat.
        if (!isRanked(block) || QuickJournal.isJournal(result)) return false
        val earlier =
            all.filter {
                it.id != result.id && comparable(result, it, index) &&
                    (it.date < result.date || (it.date == result.date && it.savedAt < result.savedAt))
            }
        return earlier.mapNotNull { compare(block, result.blocks[index].score, it.blocks[index].score) }.all { it == 1 }
    }

    fun summary(
        score: PerformedScore,
        pounds: Boolean,
    ): String {
        fun number(value: Double): String = String.format(Locale.ROOT, "%.2f", value).trimEnd('0').trimEnd('.')

        fun load(kg: Double): String = "${number(if (pounds) kg / POUNDS_TO_KG else kg)} ${if (pounds) "lb" else "kg"}"
        return when (score) {
            is PerformedScore.Time -> clock(score.seconds)
            is PerformedScore.Capped -> if (score.finished) clock(requireNotNull(score.seconds)) else "${score.reps} reps (cap)"
            is PerformedScore.RoundsReps -> "${score.rounds} + ${score.extraReps}"
            is PerformedScore.Count -> score.value.toString()
            is PerformedScore.Load -> load(score.kg)
            is PerformedScore.LoadSets -> score.kg.joinToString(" / ") { load(it) }
            is PerformedScore.Distance -> DistanceFormat.display(score.metres)
            is PerformedScore.DistanceTime ->
                "${DistanceFormat.display(
                    score.metres,
                )} / ${clock(score.seconds)} / ${clock((score.seconds * 1000 / score.metres).toLong())}/km"
            is PerformedScore.RoundReps -> "${score.reps.joinToString(" / ")} = ${score.reps.sumOf { it.toLong() }}"
            is PerformedScore.RoundTimes -> "${score.seconds.joinToString(
                " / ",
            ) { clock(it) }} (avg ${clock(score.seconds.average().toLong())})"
            is PerformedScore.Completion -> "Done"
        }
    }
}
