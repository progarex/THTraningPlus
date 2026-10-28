package dev.trainingplus.core.domain

import dev.trainingplus.core.model.TrainingResult

/** Spreadsheet-friendly export: one row per scored block. Text cells are quoted and formula-like cells are neutralised. */
object ResultsCsv {
    val header = listOf("date", "workout", "category", "part", "score", "division", "rpe", "duration", "kcal", "notes")

    fun encode(
        results: List<TrainingResult>,
        pounds: Boolean = false,
    ): String =
        buildString {
            append(header.joinToString(",")).append("\r\n")
            results.filterNot { it.isHealthConnect }.sortedWith(compareBy({ it.date }, { it.savedAt })).forEach { result ->
                val scores = ScoreFormatter.blocks(result, pounds)
                result.blocks.forEachIndexed { index, block ->
                    val row =
                        listOf(
                            result.date,
                            result.workout.name,
                            result.workout.category,
                            (index + 1).toString(),
                            scores.getOrElse(index) { "" },
                            block.division.name,
                            result.rpe?.toString().orEmpty(),
                            result.performedDurationSec?.let { ScoreRules.clock(it) }.orEmpty(),
                            result.energyEstimate?.activeKcal?.let { Math.round(it).toString() }.orEmpty(),
                            result.notes,
                        )
                    append(row.joinToString(",", transform = ::cell)).append("\r\n")
                }
            }
        }

    fun cell(value: String): String {
        val safe = if (value.firstOrNull() in setOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
