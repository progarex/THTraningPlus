package dev.trainingplus.core.domain

import dev.trainingplus.core.model.PerformedStrengthSet
import dev.trainingplus.core.model.StrengthSetDraft
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult

object StrengthSets {
    fun parse(
        rows: List<StrengthSetDraft>,
        pounds: Boolean,
    ): List<PerformedStrengthSet> =
        rows.map { row ->
            require(row.status != StrengthSetStatus.PENDING) { "Confirm or skip every set." }
            if (row.status == StrengthSetStatus.SKIPPED) {
                PerformedStrengthSet(status = StrengthSetStatus.SKIPPED, warmUp = row.warmUp)
            } else {
                PerformedStrengthSet(
                    loadKg =
                        requireNotNull(row.load.replace(',', '.').toDoubleOrNull()) { "Enter the external load (0 for bodyweight)." } *
                            if (pounds) ScoreRules.POUNDS_TO_KG else 1.0,
                    reps = requireNotNull(row.reps.toIntOrNull()) { "Enter completed repetitions." },
                    rir = if (row.rir.isBlank()) null else requireNotNull(row.rir.toIntOrNull()) { "RIR must be 0-10." },
                    warmUp = row.warmUp,
                    status = row.status,
                )
            }
        }.also(::validate)

    fun validate(rows: List<PerformedStrengthSet>) {
        require(rows.size in 1..20) { "Use 1-20 sets per exercise." }
        require(rows.any { it.status == StrengthSetStatus.COMPLETED }) { "Complete at least one set per exercise." }
        rows.forEach {
            require(it.status != StrengthSetStatus.PENDING) { "Pending sets cannot be saved." }
            if (it.status == StrengthSetStatus.SKIPPED) {
                require(it.loadKg == null && it.reps == null && it.rir == null) { "Skipped sets have no performed measurements." }
            } else {
                val load = it.loadKg
                require(load != null && load.isFinite() && load in 0.0..2000.0) { "External load must be 0-2000 kg." }
                require(it.reps != null && it.reps in 1..1000) { "Repetitions must be 1-1000." }
                require(it.rir == null || it.rir in 0..10) { "RIR must be 0-10." }
            }
        }
    }

    fun work(rows: List<PerformedStrengthSet>): List<PerformedStrengthSet> =
        rows.filter { it.status == StrengthSetStatus.COMPLETED && !it.warmUp }

    fun volumeKg(rows: List<PerformedStrengthSet>): Double = work(rows).sumOf { requireNotNull(it.loadKg) * requireNotNull(it.reps) }

    fun loads(rows: List<PerformedStrengthSet>): List<Double> =
        rows.filter { it.status == StrengthSetStatus.COMPLETED }.map { requireNotNull(it.loadKg) }

    fun last(
        results: List<TrainingResult>,
        movement: String,
        beforeOrOn: String,
    ): List<PerformedStrengthSet> =
        results.filter { it.date <= beforeOrOn && !it.isHealthConnect }
            .sortedWith(compareByDescending<TrainingResult> { it.date }.thenByDescending { it.savedAt })
            .firstNotNullOfOrNull { result ->
                result.workout.blocks.indices.firstNotNullOfOrNull { index ->
                    val block = result.workout.blocks[index]
                    result.blocks[index].performedSets.takeIf {
                        block.recordActualSets && block.items.singleOrNull()?.movement == movement &&
                            result.blocks[index].modifications.isBlank() && it.isNotEmpty()
                    }
                }
            }.orEmpty()
}
