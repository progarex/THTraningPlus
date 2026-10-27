package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.WorkoutScanDraft

/** Quick log for scanned workouts: the reviewed text becomes the description and only the overall result is tracked. */
enum class FreeformType(val format: WorkoutFormat, val scoreType: ScoreType) {
    FOR_TIME(WorkoutFormat.FOR_TIME, ScoreType.TIME),
    AMRAP(WorkoutFormat.AMRAP, ScoreType.ROUNDS_REPS),
    MAX_LOAD(WorkoutFormat.STRENGTH, ScoreType.LOAD),
}

object FreeformWorkouts {
    const val TAG = "freeform"
    private val types = FreeformType.entries.associateBy { it.format }

    fun isFreeform(workout: LibraryWorkout): Boolean = workout.blocks.any { it.freeform }

    /** Best guess from the parsed draft; the user always confirms or changes it. */
    fun suggestedType(draft: WorkoutScanDraft): FreeformType? =
        draft.blocks.firstNotNullOfOrNull { block -> WorkoutFormat.entries.find { it.name == block.format }?.let(types::get) }

    fun suggestedDuration(
        draft: WorkoutScanDraft,
        type: FreeformType?,
    ): String =
        draft.blocks.firstNotNullOfOrNull { block ->
            when (type) {
                FreeformType.FOR_TIME -> block.capSec
                FreeformType.AMRAP -> block.durationSec
                else -> block.durationSec.ifBlank { block.capSec }
            }.takeIf { it.isNotBlank() }
        }.orEmpty()

    fun build(
        id: String,
        name: String,
        description: String,
        type: FreeformType,
        durationSec: Int?,
    ): LibraryWorkout {
        require(name.trim().isNotEmpty()) { "Enter a workout name (1-100 characters)." }
        require(description.trim().isNotEmpty()) { "Add the workout text to the description." }
        require(durationSec == null || durationSec in 1..359999) { "Enter a valid duration." }
        require(type != FreeformType.AMRAP || durationSec != null) { "Enter the AMRAP duration." }
        val block =
            WorkoutBlock(
                format = type.format,
                scoreType = type.scoreType,
                items = emptyList(),
                timeCapSec = durationSec.takeIf { type == FreeformType.FOR_TIME },
                durationSec = durationSec.takeIf { type != FreeformType.FOR_TIME },
                freeform = true,
            )
        return LibraryWorkout(
            id = id,
            name = name.trim().take(100),
            category = "CUSTOM",
            blocks = listOf(block),
            tags = listOf("custom", "photo-import", TAG),
            description = description.trim().take(30_000),
        ).also(::validate)
    }

    fun validate(workout: LibraryWorkout) {
        require(workout.id.startsWith("custom-") && workout.name.trim().length in 1..100) { "Enter a workout name (1-100 characters)." }
        require(!workout.description.isNullOrBlank()) { "Add the workout text to the description." }
        val block = workout.blocks.singleOrNull()
        require(block != null && block.freeform && block.items.isEmpty()) { "Quick-log workouts have exactly one result block." }
        val type = requireNotNull(types[block.format]) { "Unsupported quick-log format." }
        require(block.scoreType == type.scoreType) { "Unsupported quick-log score." }
        require(block.repScheme == null && block.rounds == null && block.intervalSec == null)
        require(block.durationSec?.let { it in 1..359999 } != false)
        require(block.timeCapSec?.let { it in 1..359999 } != false)
        require(type != FreeformType.AMRAP || block.durationSec != null) { "Enter the AMRAP duration." }
        require(type == FreeformType.FOR_TIME || block.timeCapSec == null)
    }
}
