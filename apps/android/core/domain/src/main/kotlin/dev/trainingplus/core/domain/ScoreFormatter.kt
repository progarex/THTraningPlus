package dev.trainingplus.core.domain

import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat

/** The same score text for history, previews and exported cards. */
object ScoreFormatter {
    fun score(
        score: PerformedScore,
        pounds: Boolean = false,
        spanish: Boolean = false,
    ): String {
        val summary = ScoreRules.summary(score, pounds)
        return when (score) {
            is PerformedScore.Completion ->
                if (score.done) {
                    if (spanish) "Completado" else "Done"
                } else {
                    if (spanish) "Sin completar" else "Not completed"
                }
            is PerformedScore.Capped ->
                if (!score.finished && spanish) "${score.reps} repeticiones (límite)" else summary
            is PerformedScore.RoundsReps ->
                if (spanish) {
                    "${score.rounds} rondas + ${score.extraReps} repeticiones"
                } else {
                    "${score.rounds} rounds + ${score.extraReps} reps"
                }
            is PerformedScore.RoundReps -> "$summary ${if (spanish) "repeticiones" else "reps"}"
            is PerformedScore.RoundTimes -> if (spanish) summary.replace("avg", "media") else summary
            else -> if (spanish) summary.replace(Regex("(\\d)\\.(\\d)"), "$1,$2") else summary
        }
    }

    fun block(
        block: WorkoutBlock,
        score: PerformedScore,
        pounds: Boolean = false,
        spanish: Boolean = false,
    ): String {
        val value = this.score(score, pounds, spanish)
        if (score !is PerformedScore.Count) return value
        val unit =
            when (block.effectiveScoreType) {
                ScoreType.ROUNDS -> if (spanish) "rondas" else "rounds"
                ScoreType.CALORIES -> if (spanish) "calorías" else "calories"
                else -> if (spanish) "repeticiones" else "reps"
            }
        return "$value $unit"
    }

    fun blocks(
        result: TrainingResult,
        pounds: Boolean = false,
        spanish: Boolean = false,
    ): List<String> =
        result.blocks.mapIndexed { index, resultBlock ->
            block(result.workout.blocks[index], resultBlock.score, pounds, spanish)
        }

    fun session(
        result: TrainingResult,
        pounds: Boolean = false,
        spanish: Boolean = false,
    ): String {
        if (result.blocks.size > 1 &&
            result.workout.blocks.size == result.blocks.size &&
            result.workout.blocks.all { it.format == WorkoutFormat.STRENGTH && it.effectiveScoreType == ScoreType.LOAD } &&
            result.blocks.all { it.score is PerformedScore.Load }
        ) {
            val total = result.blocks.sumOf { (it.score as PerformedScore.Load).kg }
            return "Total: ${score(PerformedScore.Load(total), pounds, spanish)}"
        }
        return blocks(result, pounds, spanish).joinToString(" · ")
    }
}
