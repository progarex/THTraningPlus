package dev.trainingplus.core.domain

import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import java.time.LocalDate

data class LongTermProgress(val current: Double?, val fraction: Double, val achieved: Boolean)

/** Long-term goals only use confirmed performances: logged heavy sets and finished runs, never prescriptions. */
object LongTermGoals {
    /** Barbell lifts whose heaviest confirmed load can be tracked against a target. */
    val loadMovements: List<String> = PersonalBests.liftGroups.flatMap { it.movements }

    fun validate(
        data: TrainingToolsData,
        today: LocalDate,
    ) {
        require(data.longTerm.map { it.id }.distinct().size == data.longTerm.size) { "Duplicate goal." }
        data.longTerm.forEach {
            require(it.id.isNotBlank() && it.id.length <= 64) { "Invalid goal id." }
            require(it.target.isFinite()) { "Enter a valid target." }
            when (it.kind) {
                LongTermKind.LOAD -> {
                    require(it.movement in loadMovements) { "Choose a supported lift." }
                    require(it.target in 1.0..1000.0) { "Target load must be 1-1000 kg." }
                }
                LongTermKind.DISTANCE -> {
                    require(it.movement == null) { "Distance goals use the longest run." }
                    require(it.target in 100.0..1_000_000.0) { "Target distance must be 0.1-1000 km." }
                }
            }
            val created = LocalDate.parse(it.createdOn)
            require(created <= today) { "Date cannot be in the future." }
        }
        require(data.maxes.map { it.movement }.distinct().size == data.maxes.size) { "One reference per movement." }
        data.maxes.forEach {
            require(Regex("[a-z0-9_]{1,64}").matches(it.movement)) { "Invalid movement." }
            require(it.kg.isFinite() && it.kg in 1.0..1000.0) { "Reference load must be 1-1000 kg." }
            require(LocalDate.parse(it.date) <= today) { "Date cannot be in the future." }
        }
    }

    /** Heaviest confirmed work-set load per movement (kg), from real sets and legacy single-exercise load scores. */
    fun heaviestLoadKg(
        results: List<TrainingResult>,
        movement: String,
    ): Double? =
        results.filterNot { it.isHealthConnect }.flatMap { result ->
            result.workout.blocks.mapIndexedNotNull { index, block ->
                if (block.freeform || block.items.singleOrNull()?.movement != movement) return@mapIndexedNotNull null
                val performed = result.blocks.getOrNull(index) ?: return@mapIndexedNotNull null
                if (block.recordActualSets) {
                    if (performed.modifications.isNotBlank()) return@mapIndexedNotNull null
                    StrengthSets.work(performed.performedSets).maxOfOrNull { requireNotNull(it.loadKg) }
                } else {
                    when (val score = performed.score) {
                        is PerformedScore.Load -> score.kg
                        is PerformedScore.LoadSets -> score.kg.maxOrNull()
                        else -> null
                    }
                }
            }
        }.maxOrNull()

    fun longestRunMetres(
        results: List<TrainingResult>,
        runs: List<RunTrack>,
    ): Double? = PersonalBests.compute(results, runs).firstOrNull { it.group == PersonalBests.LONGEST }?.metres

    fun progress(
        goal: LongTermGoal,
        results: List<TrainingResult>,
        runs: List<RunTrack>,
    ): LongTermProgress {
        val current =
            when (goal.kind) {
                LongTermKind.LOAD -> heaviestLoadKg(results, requireNotNull(goal.movement))
                LongTermKind.DISTANCE -> longestRunMetres(results, runs)
            }?.takeIf { it > 0 }
        val fraction = if (current == null) 0.0 else (current / goal.target).coerceIn(0.0, 1.0)
        return LongTermProgress(current, fraction, current != null && current >= goal.target)
    }
}
