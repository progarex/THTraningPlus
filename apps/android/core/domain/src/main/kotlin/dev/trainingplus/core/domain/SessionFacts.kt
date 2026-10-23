package dev.trainingplus.core.domain

import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock

data class SessionMetrics(val durationSec: Long?, val distanceM: Double)

/** Facts describe performed work, never an assumed prescription duration or sensor reading. */
object SessionFacts {
    fun calculate(
        result: TrainingResult,
        gpsDurationSec: Long? = null,
        gpsDistanceM: Double? = null,
        gpsMovingSec: Long? = null,
        gpsSport: String? = null,
    ): SessionMetrics {
        require(gpsDurationSec == null || gpsDurationSec >= 0)
        require(gpsMovingSec == null || gpsMovingSec >= 0)
        require(gpsDistanceM == null || (gpsDistanceM.isFinite() && gpsDistanceM >= 0))
        val times =
            result.blocks.map { performed ->
                when (val score = performed.score) {
                    is PerformedScore.Time -> score.seconds
                    is PerformedScore.Capped -> if (score.finished) score.seconds else null
                    is PerformedScore.DistanceTime -> score.seconds
                    is PerformedScore.RoundTimes -> score.seconds.sum()
                    else -> null
                }
            }
        val typedTime =
            times.takeIf { it.isNotEmpty() && it.all { time -> time != null } }
                ?.sumOf { requireNotNull(it) }
        val startedAt = result.startedAt
        val endedAt = result.endedAt
        val measuredTime =
            if (startedAt != null && endedAt != null) {
                require(endedAt >= startedAt)
                (endedAt - startedAt) / 1000
            } else {
                null
            }
        val distance = sports(result, gpsDistanceM, gpsSport).values.sum()
        return SessionMetrics(gpsMovingSec ?: gpsDurationSec ?: measuredTime ?: typedTime, distance)
    }

    fun sports(
        result: TrainingResult,
        gpsDistanceM: Double? = null,
        gpsSport: String? = null,
    ): Map<String, Double> {
        fun sport(block: WorkoutBlock): String {
            val movements =
                block.items.filter {
                    it.distanceM != null || it.movement in setOf("run", "row", "bike", "swim", "ski_erg", "ski")
                }.map { it.movement }.distinct()
            return movements.singleOrNull() ?: block.items.singleOrNull()?.movement ?: "mixed"
        }
        val totals = mutableMapOf<String, Double>()
        val gpsIndices =
            if (gpsDistanceM != null) {
                require(gpsDistanceM.isFinite() && gpsDistanceM >= 0)
                val blocks = result.workout.blocks
                val marked = blocks.indices.filter { blocks[it].autoFillFromGps }
                val replaced = marked.ifEmpty { blocks.indices.toList() }
                val override =
                    when (gpsSport) {
                        "free-run" -> "run"
                        "bike" -> "outdoor-bike"
                        "hike" -> "outdoor-hike"
                        "walk" -> "outdoor-walk"
                        "trail-run" -> "outdoor-trail-run"
                        else -> gpsSport
                    }
                val key = override ?: replaced.singleOrNull()?.let { sport(blocks[it]) } ?: "mixed"
                totals[key] = gpsDistanceM
                replaced.toSet()
            } else {
                emptySet()
            }
        result.blocks.forEachIndexed { index, performed ->
            if (index in gpsIndices) return@forEachIndexed
            if (performed.modifications.isNotBlank() &&
                performed.score !is PerformedScore.Distance && performed.score !is PerformedScore.DistanceTime
            ) {
                return@forEachIndexed
            }
            val block = result.workout.blocks[index]
            if (performed.score is PerformedScore.Distance || performed.score is PerformedScore.DistanceTime) {
                val key = sport(block)
                totals[key] = (totals[key] ?: 0.0) + distance(block, performed.score)
            } else {
                block.items.filter { it.distanceM != null }.map { it.movement }.distinct().forEach { key ->
                    totals[key] = (totals[key] ?: 0.0) + distance(block, performed.score, key)
                }
            }
        }
        require(totals.values.all { it.isFinite() && it >= 0 })
        return totals.filterValues { it > 0 }
    }

    private fun distance(
        block: WorkoutBlock,
        score: PerformedScore,
        movement: String? = null,
    ): Double {
        val perRound = block.items.filter { movement == null || it.movement == movement }.sumOf { it.distanceM ?: 0.0 }

        fun partial(reps: Int): Double {
            // Without explicit rep counts there is no unambiguous conversion from score reps to distance.
            if (block.items.any { it.reps == null }) return 0.0
            val roundSize = block.items.sumOf { requireNotNull(it.reps) }
            if (roundSize <= 0) return 0.0
            var remaining = reps % roundSize
            return perRound * (reps / roundSize) +
                block.items.sumOf { item ->
                    val count = requireNotNull(item.reps)
                    val completed = minOf(remaining, count)
                    remaining -= completed
                    if (count == 0 || (movement != null && item.movement != movement)) {
                        0.0
                    } else {
                        (item.distanceM ?: 0.0) * completed / count
                    }
                }
        }
        return when (score) {
            is PerformedScore.Distance -> score.metres
            is PerformedScore.DistanceTime -> score.metres
            is PerformedScore.RoundsReps -> perRound * score.rounds + partial(score.extraReps)
            is PerformedScore.Count ->
                if (block.effectiveScoreType == ScoreType.ROUNDS) {
                    perRound * score.value
                } else if (block.effectiveScoreType == ScoreType.REPS) {
                    partial(score.value)
                } else {
                    0.0
                }
            is PerformedScore.Capped ->
                if (score.finished) {
                    perRound * (block.rounds ?: block.repScheme?.size ?: 1)
                } else {
                    partial(requireNotNull(score.reps))
                }
            is PerformedScore.Time -> perRound * (block.rounds ?: block.repScheme?.size ?: 1)
            is PerformedScore.RoundTimes -> perRound * score.seconds.size
            is PerformedScore.RoundReps -> score.reps.sumOf(::partial)
            is PerformedScore.Completion -> if (score.done) perRound * (block.rounds ?: 1) else 0.0
            else -> 0.0
        }
    }
}
