package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat

/** The same score text for history, previews and exported cards. */
object ScoreFormatter {
    fun performedSet(
        set: dev.trainingplus.core.model.PerformedStrengthSet,
        pounds: Boolean,
        language: AppLanguage,
    ): String {
        val words =
            when (language) {
                AppLanguage.ENGLISH -> "Skipped" to "warm-up"
                AppLanguage.SPANISH -> "Omitida" to "calentamiento"
                AppLanguage.CATALAN -> "Omesa" to "escalfament"
                AppLanguage.ITALIAN -> "Saltata" to "riscaldamento"
            }
        val value =
            if (set.status == dev.trainingplus.core.model.StrengthSetStatus.SKIPPED) {
                words.first
            } else {
                "${score(PerformedScore.Load(requireNotNull(set.loadKg)), pounds, language)} × ${set.reps}" +
                    (set.rir?.let { " · RIR $it" } ?: "")
            }
        return value +
            (if (set.warmUp) " (${words.second})" else "") +
            set.notes.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
    }

    fun score(
        score: PerformedScore,
        pounds: Boolean = false,
        language: AppLanguage,
    ): String {
        if (language == AppLanguage.ENGLISH || language == AppLanguage.SPANISH) {
            return score(score, pounds, language == AppLanguage.SPANISH)
        }
        val italian = language == AppLanguage.ITALIAN
        val reps = if (italian) "ripetizioni" else "repeticions"
        val rounds = if (italian) "giri" else "rondes"
        return when (score) {
            is PerformedScore.Completion ->
                if (score.done) {
                    if (italian) "Completato" else "Completat"
                } else {
                    if (italian) "Non completato" else "Sense completar"
                }
            is PerformedScore.Capped ->
                if (!score.finished) {
                    "${score.reps} $reps (${if (italian) "limite" else "límit"})"
                } else {
                    score(score, pounds, false)
                }
            is PerformedScore.RoundsReps -> "${score.rounds} $rounds + ${score.extraReps} $reps"
            is PerformedScore.RoundReps -> "${ScoreRules.summary(score, pounds)} $reps"
            is PerformedScore.RoundTimes -> ScoreRules.summary(score, pounds).replace("avg", if (italian) "media" else "mitjana")
            else -> ScoreRules.summary(score, pounds).replace(Regex("(\\d)\\.(\\d)"), "$1,$2")
        }
    }

    fun block(
        block: WorkoutBlock,
        score: PerformedScore,
        pounds: Boolean = false,
        language: AppLanguage,
    ): String {
        val value = this.score(score, pounds, language)
        if (score !is PerformedScore.Count) return value
        val unit =
            when (block.effectiveScoreType) {
                ScoreType.ROUNDS ->
                    when (language) {
                        AppLanguage.ENGLISH -> "rounds"
                        AppLanguage.SPANISH -> "rondas"
                        AppLanguage.CATALAN -> "rondes"
                        AppLanguage.ITALIAN -> "giri"
                    }
                ScoreType.CALORIES ->
                    when (language) {
                        AppLanguage.SPANISH -> "calorías"
                        AppLanguage.ITALIAN -> "calorie"
                        else -> "calories"
                    }
                else ->
                    when (language) {
                        AppLanguage.ENGLISH -> "reps"
                        AppLanguage.SPANISH -> "repeticiones"
                        AppLanguage.CATALAN -> "repeticions"
                        AppLanguage.ITALIAN -> "ripetizioni"
                    }
            }
        return "$value $unit"
    }

    fun blocks(
        result: TrainingResult,
        pounds: Boolean = false,
        language: AppLanguage,
    ): List<String> =
        result.blocks.mapIndexed { index, resultBlock ->
            if (resultBlock.performedSets.isNotEmpty()) {
                resultBlock.performedSets.mapIndexed { setIndex, set ->
                    "${setIndex + 1}: ${performedSet(set, pounds, language)}"
                }.joinToString("; ")
            } else {
                block(result.workout.blocks[index], resultBlock.score, pounds, language)
            }
        }

    fun session(
        result: TrainingResult,
        pounds: Boolean = false,
        language: AppLanguage,
    ): String {
        if (result.blocks.all { it.performedSets.isNotEmpty() }) {
            val sets = result.blocks.flatMap { StrengthSets.work(it.performedSets) }
            val label =
                when (language) {
                    AppLanguage.ENGLISH -> "work sets"
                    AppLanguage.SPANISH -> "series de trabajo"
                    AppLanguage.CATALAN -> "sèries de treball"
                    AppLanguage.ITALIAN -> "serie di lavoro"
                }
            return "${sets.size} $label · ${sets.sumOf { requireNotNull(it.reps) }} reps"
        }
        if (result.blocks.size > 1 && result.workout.blocks.size == result.blocks.size &&
            result.workout.blocks.all { it.format == WorkoutFormat.STRENGTH && it.effectiveScoreType == ScoreType.LOAD } &&
            result.blocks.all { it.score is PerformedScore.Load }
        ) {
            val total = result.blocks.sumOf { (it.score as PerformedScore.Load).kg }
            return "${if (language == AppLanguage.ITALIAN) "Totale" else "Total"}: ${score(PerformedScore.Load(total), pounds, language)}"
        }
        return blocks(result, pounds, language).joinToString(" · ")
    }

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
    ): List<String> = blocks(result, pounds, if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH)

    fun session(
        result: TrainingResult,
        pounds: Boolean = false,
        spanish: Boolean = false,
    ): String {
        if (result.blocks.all { it.performedSets.isNotEmpty() }) {
            return session(result, pounds, if (spanish) AppLanguage.SPANISH else AppLanguage.ENGLISH)
        }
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
