package dev.trainingplus.core.model

import kotlinx.serialization.Serializable

/** Quick Journal canvas: an editable, log-first day that saves as one ordinary [TrainingResult]. */
@Serializable
enum class JournalBlockType { WARM_UP, SETS, SUPERSET, WORKOUT }

@Serializable
enum class JournalWodFormat { FOR_TIME, AMRAP, EMOM, TABATA_OTHER }

@Serializable
enum class JournalVolume { REPS, CALORIES, METRES, TIME }

/** One strength set as typed; [load] is kg or lb per [JournalDay.pounds], blank means no external load. */
@Serializable
data class JournalSet(
    val load: String = "",
    val reps: String = "",
    val done: Boolean = false,
)

@Serializable
data class JournalMovementRow(
    val movement: String? = null,
    /** Reps, calories, metres or time digits (mmss) depending on [volume]. */
    val amount: String = "",
    val volume: JournalVolume = JournalVolume.REPS,
    /** kg or lb per [JournalDay.pounds]; blank means no load. */
    val load: String = "",
)

@Serializable
data class JournalBlock(
    val id: String,
    val type: JournalBlockType,
    /** SETS */
    val movement: String? = null,
    /** SETS */
    val sets: List<JournalSet> = emptyList(),
    /** WARM_UP, SUPERSET, WORKOUT */
    val rows: List<JournalMovementRow> = emptyList(),
    /** SUPERSET, TABATA_OTHER */
    val rounds: String = "",
    val format: JournalWodFormat = JournalWodFormat.FOR_TIME,
    val timeCapMin: String = "",
    /** AMRAP */
    val durationMin: String = "",
    /** EMOM */
    val everyMin: String = "",
    /** EMOM */
    val totalMin: String = "",
    /** FOR_TIME: time digits; AMRAP: rounds; TABATA_OTHER: total reps; capped and unfinished FOR_TIME: reps. */
    val result: String = "",
    /** AMRAP: extra reps */
    val resultReps: String = "",
    /** FOR_TIME with a time cap */
    val finished: Boolean = true,
    /** WARM_UP free text; notes for EMOM / other workouts. */
    val notes: String = "",
)

@Serializable
data class JournalDay(
    /** ISO yyyy-MM-dd */
    val date: String,
    val blocks: List<JournalBlock> = emptyList(),
    val notes: String = "",
    val pounds: Boolean = false,
    /** The saved result for this day, if any. */
    val resultId: String? = null,
    val unsavedChanges: Boolean = false,
)
