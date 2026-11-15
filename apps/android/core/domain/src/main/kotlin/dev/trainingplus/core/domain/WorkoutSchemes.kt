package dev.trainingplus.core.domain

import dev.trainingplus.core.model.WorkoutBlock

/** A scheme supplies the reps for each rep-based row, in round order; other measures stay fixed. */
object WorkoutSchemes {
    fun parse(value: String): List<Int>? {
        if (value.isBlank()) return null
        require(value.trim().matches(Regex("\\d+(?:\\s*[-,]\\s*\\d+)*"))) {
            "Enter a rep scheme such as 21-15-9 or 3-6-9."
        }
        return value.trim().split(Regex("\\s*[-,]\\s*")).map {
            requireNotNull(it.toIntOrNull()) { "Enter reps between 1 and 100000." }
        }.also(::validate)
    }

    fun validate(scheme: List<Int>) {
        require(scheme.size in 1..1000 && scheme.all { it in 1..100000 }) {
            "Enter 1-1000 rounds with reps between 1 and 100000."
        }
    }

    fun validate(block: WorkoutBlock) {
        if (block.recordActualSets) {
            require(
                block.format == dev.trainingplus.core.model.WorkoutFormat.STRENGTH &&
                    block.effectiveScoreType == dev.trainingplus.core.model.ScoreType.LOAD_SETS &&
                    block.items.size == 1 && block.rounds in 1..20 && block.repScheme == null && !block.freeform,
            ) { "Actual sets require one strength movement and 1-20 sets." }
        }
        block.repScheme?.let {
            validate(it)
            require(block.rounds == null || block.rounds == it.size) {
                "Rounds must match the rep scheme."
            }
        }
    }
}
