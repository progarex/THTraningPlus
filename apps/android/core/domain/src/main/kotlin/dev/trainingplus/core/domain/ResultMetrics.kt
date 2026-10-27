package dev.trainingplus.core.domain

import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.WorkoutBlock
import java.util.Locale

object ResultMetrics {
    fun forBlock(
        block: WorkoutBlock,
        score: PerformedScore,
        pounds: Boolean,
        spanish: Boolean,
    ): List<Pair<String, String>> {
        fun text(
            en: String,
            es: String,
        ) = if (spanish) es else en
        val result = text("Result", "Resultado")
        return when (score) {
            is PerformedScore.DistanceTime ->
                listOf(
                    text("Distance", "Distancia") to DistanceFormat.display(score.metres, spanish),
                    text("Time", "Tiempo") to ScoreRules.clock(score.seconds),
                    text("Average speed", "Velocidad media") to
                        String.format(
                            if (spanish) Locale.forLanguageTag("es") else Locale.UK,
                            "%.2f km/h", score.metres * 3.6 / score.seconds,
                        ),
                    text("Pace", "Ritmo") to "${ScoreRules.clock((score.seconds * 1000 / score.metres).toLong())} /km",
                )
            is PerformedScore.RoundsReps ->
                listOf(
                    text("Rounds", "Rondas") to score.rounds.toString(),
                    text("Extra reps", "Repeticiones extra") to score.extraReps.toString(),
                )
            is PerformedScore.LoadSets ->
                score.kg.mapIndexed { index, kg ->
                    "${text("Set", "Serie")} ${index + 1}" to ScoreFormatter.score(PerformedScore.Load(kg), pounds, spanish)
                }
            is PerformedScore.RoundTimes ->
                score.seconds.mapIndexed { index, seconds ->
                    "${text("Round", "Ronda")} ${index + 1}" to ScoreRules.clock(seconds)
                }
            is PerformedScore.RoundReps ->
                score.reps.mapIndexed { index, reps ->
                    "${text("Round", "Ronda")} ${index + 1}" to "$reps ${text("reps", "repeticiones")}"
                }
            else -> listOf(result to ScoreFormatter.block(block, score, pounds, spanish))
        }
    }
}
