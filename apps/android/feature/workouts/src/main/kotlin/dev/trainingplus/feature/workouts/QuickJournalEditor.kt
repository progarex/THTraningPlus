package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.JournalBlock
import dev.trainingplus.core.model.JournalBlockType
import dev.trainingplus.core.model.JournalDay
import dev.trainingplus.core.model.JournalMovementRow
import dev.trainingplus.core.model.JournalSet
import dev.trainingplus.core.model.JournalVolume
import dev.trainingplus.core.model.JournalWodFormat
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.TrainingResult
import java.time.LocalDate

/** Plain text fields of a [JournalBlock] edited through [QuickJournalEvent.UpdateBlockField]. */
enum class JournalBlockField { ROUNDS, TIME_CAP, DURATION, EVERY, TOTAL, RESULT, RESULT_REPS, NOTES }

/** What the save button offers for the current canvas. */
enum class JournalSaveLabel { SAVE, UPDATE, SAVED }

sealed interface QuickJournalEvent {
    data class SelectDate(val date: String) : QuickJournalEvent

    data object PreviousDay : QuickJournalEvent

    /** Never moves beyond today. */
    data object NextDay : QuickJournalEvent

    data class AddBlock(val type: JournalBlockType) : QuickJournalEvent

    data class RemoveBlock(val id: String) : QuickJournalEvent

    /**
     * Undo for [RemoveBlock]: puts [block] back at [index] (clamped). Ignored when [date] is given and another day is open,
     * so an undo never lands in the wrong day.
     */
    data class RestoreBlock(val block: JournalBlock, val index: Int, val date: String? = null) : QuickJournalEvent

    data class MoveBlock(val id: String, val up: Boolean) : QuickJournalEvent

    /**
     * Chooses the movement of a SETS block ([rowIndex] null) or of a row. [movement] may carry a movement created on the
     * fly that the library has not reloaded yet.
     */
    data class SelectMovement(
        val blockId: String,
        val rowIndex: Int?,
        val key: String,
        val movement: CatalogMovement? = null,
    ) : QuickJournalEvent

    /** Duplicates the previous set (load and reps); the copy is not confirmed. */
    data class AddSet(val blockId: String) : QuickJournalEvent

    data class UpdateSet(
        val blockId: String,
        val index: Int,
        val load: String? = null,
        val reps: String? = null,
        val done: Boolean? = null,
    ) : QuickJournalEvent

    data class RemoveSet(val blockId: String, val index: Int) : QuickJournalEvent

    data class AddRow(val blockId: String) : QuickJournalEvent

    data class UpdateRow(
        val blockId: String,
        val index: Int,
        val amount: String? = null,
        val volume: JournalVolume? = null,
        val load: String? = null,
    ) : QuickJournalEvent

    data class RemoveRow(val blockId: String, val index: Int) : QuickJournalEvent

    data class UpdateWodFormat(val blockId: String, val format: JournalWodFormat) : QuickJournalEvent

    data class UpdateBlockField(val blockId: String, val field: JournalBlockField, val value: String) : QuickJournalEvent

    /** FOR_TIME with a time cap: finished under the cap (time) or capped (reps). */
    data class UpdateFinished(val blockId: String, val finished: Boolean) : QuickJournalEvent

    data class UpdateNotes(val notes: String) : QuickJournalEvent

    /** Null asks first when sets with data are still unchecked; true marks them done; false saves checked sets only. */
    data class Save(val markPendingDone: Boolean? = null) : QuickJournalEvent

    data object DismissPrompt : QuickJournalEvent

    /** The screen has shown the "saved" confirmation. */
    data object ConsumeSaved : QuickJournalEvent
}

/** Pure canvas edits and helpers behind [QuickJournalViewModel], kept free of Android for JVM tests. */
internal object QuickJournalEditor {
    const val MAX_ROWS = 30
    private const val BLOCK_PREFIX = "block-"

    /** The edited day, or null when [event] is not a canvas edit. Unknown blocks or indexes leave the day unchanged. */
    fun edit(
        day: JournalDay,
        event: QuickJournalEvent,
        movements: Map<String, CatalogMovement> = emptyMap(),
    ): JournalDay? =
        when (event) {
            is QuickJournalEvent.AddBlock ->
                if (day.blocks.size >= QuickJournal.MAX_BLOCKS) {
                    day
                } else {
                    day.copy(blocks = day.blocks + QuickJournal.newBlock(event.type, nextId(day)))
                }
            is QuickJournalEvent.RemoveBlock -> day.copy(blocks = day.blocks.filterNot { it.id == event.id })
            is QuickJournalEvent.RestoreBlock ->
                if ((event.date != null && event.date != day.date) || day.blocks.size >= QuickJournal.MAX_BLOCKS) {
                    day
                } else {
                    // A block added meanwhile may have reused the deleted id: give the restored one a fresh id.
                    val restored = if (day.blocks.any { it.id == event.block.id }) event.block.copy(id = nextId(day)) else event.block
                    day.copy(blocks = day.blocks.toMutableList().apply { add(event.index.coerceIn(0, size), restored) })
                }
            is QuickJournalEvent.MoveBlock -> move(day, event.id, event.up)
            is QuickJournalEvent.SelectMovement ->
                block(day, event.blockId) { block ->
                    val rowIndex = event.rowIndex
                    if (rowIndex == null) {
                        block.copy(movement = event.key)
                    } else {
                        row(block, rowIndex) { row ->
                            val measure = (event.movement ?: movements[event.key])?.measure
                            val volume =
                                when {
                                    block.type == JournalBlockType.SUPERSET -> JournalVolume.REPS
                                    row.amount.isNotBlank() || measure == null -> row.volume
                                    else -> defaultVolume(measure)
                                }
                            row.copy(movement = event.key, volume = volume)
                        }
                    }
                }
            is QuickJournalEvent.AddSet ->
                block(day, event.blockId) { if (it.sets.size >= QuickJournal.MAX_SETS) it else QuickJournal.addSet(it) }
            is QuickJournalEvent.UpdateSet ->
                block(day, event.blockId) { block ->
                    set(block, event.index) {
                        it.copy(load = event.load ?: it.load, reps = event.reps ?: it.reps, done = event.done ?: it.done)
                    }
                }
            is QuickJournalEvent.RemoveSet ->
                block(day, event.blockId) { block -> block.copy(sets = block.sets.filterIndexed { index, _ -> index != event.index }) }
            is QuickJournalEvent.AddRow ->
                block(day, event.blockId) { if (it.rows.size >= MAX_ROWS) it else it.copy(rows = it.rows + JournalMovementRow()) }
            is QuickJournalEvent.UpdateRow ->
                block(day, event.blockId) { block ->
                    row(block, event.index) {
                        val volume = event.volume ?: it.volume
                        // A new unit changes what the amount means (and its input rules): start it empty.
                        val amount = if (volume != it.volume) event.amount.orEmpty() else event.amount ?: it.amount
                        it.copy(amount = amount, volume = volume, load = event.load ?: it.load)
                    }
                }
            is QuickJournalEvent.RemoveRow ->
                block(day, event.blockId) { block -> block.copy(rows = block.rows.filterIndexed { index, _ -> index != event.index }) }
            is QuickJournalEvent.UpdateWodFormat -> block(day, event.blockId) { it.copy(format = event.format) }
            is QuickJournalEvent.UpdateBlockField -> block(day, event.blockId) { field(it, event.field, event.value) }
            is QuickJournalEvent.UpdateFinished ->
                block(day, event.blockId) {
                    // The result switches between a time and reps: never reinterpret one as the other.
                    if (it.finished == event.finished) it else it.copy(finished = event.finished, result = "")
                }
            is QuickJournalEvent.UpdateNotes -> day.copy(notes = event.notes.take(QuickJournal.NOTES_LIMIT))
            else -> null
        }

    /** The block an edit touches, so the screen can clear that block's error. */
    fun blockId(event: QuickJournalEvent): String? =
        when (event) {
            is QuickJournalEvent.RemoveBlock -> event.id
            is QuickJournalEvent.MoveBlock -> event.id
            is QuickJournalEvent.SelectMovement -> event.blockId
            is QuickJournalEvent.AddSet -> event.blockId
            is QuickJournalEvent.UpdateSet -> event.blockId
            is QuickJournalEvent.RemoveSet -> event.blockId
            is QuickJournalEvent.AddRow -> event.blockId
            is QuickJournalEvent.UpdateRow -> event.blockId
            is QuickJournalEvent.RemoveRow -> event.blockId
            is QuickJournalEvent.UpdateWodFormat -> event.blockId
            is QuickJournalEvent.UpdateBlockField -> event.blockId
            is QuickJournalEvent.UpdateFinished -> event.blockId
            else -> null
        }

    /** "block-N" one above the highest numeric id, matching the ids [QuickJournal.fromResult] assigns. */
    fun nextId(day: JournalDay): String =
        BLOCK_PREFIX + ((day.blocks.mapNotNull { it.id.removePrefix(BLOCK_PREFIX).toIntOrNull() }.maxOrNull() ?: 0) + 1)

    fun defaultVolume(measure: Measure): JournalVolume =
        when (measure) {
            Measure.REPS -> JournalVolume.REPS
            Measure.CALORIES -> JournalVolume.CALORIES
            Measure.DISTANCE -> JournalVolume.METRES
            Measure.TIME -> JournalVolume.TIME
        }

    fun saveLabel(day: JournalDay): JournalSaveLabel =
        when {
            day.resultId == null -> JournalSaveLabel.SAVE
            day.unsavedChanges -> JournalSaveLabel.UPDATE
            else -> JournalSaveLabel.SAVED
        }

    /** A valid ISO date no later than [today], or null. */
    fun selectableDate(
        raw: String,
        today: LocalDate,
    ): LocalDate? = runCatching { LocalDate.parse(raw) }.getOrNull()?.takeUnless { it.isAfter(today) }

    /** Marks every unchecked set that has data as done, as saving with "Mark done & save" does. */
    fun markPendingDone(day: JournalDay): JournalDay =
        day.copy(
            blocks =
                day.blocks.map { block ->
                    if (block.type != JournalBlockType.SETS) {
                        block
                    } else {
                        block.copy(sets = block.sets.map { if (!it.done && QuickJournal.hasData(it)) it.copy(done = true) else it })
                    }
                },
        )

    /** True when there is nothing worth keeping as a draft for an unsaved day. */
    fun isBlank(day: JournalDay): Boolean = day.resultId == null && day.notes.isBlank() && day.blocks.all(QuickJournal::isEmpty)

    /** Movement keys from the most recent results first, without duplicates, limited to known [movements]. */
    fun recentMovements(
        results: List<TrainingResult>,
        movements: Map<String, CatalogMovement>,
        limit: Int = 10,
    ): List<String> =
        results
            .sortedWith(compareByDescending<TrainingResult> { it.date }.thenByDescending { it.savedAt })
            .asSequence()
            .flatMap { result -> result.workout.blocks.asSequence().flatMap { block -> block.items.asSequence().map { it.movement } } }
            .filter { it in movements }
            .distinct()
            .take(limit)
            .toList()

    private fun move(
        day: JournalDay,
        id: String,
        up: Boolean,
    ): JournalDay {
        val index = day.blocks.indexOfFirst { it.id == id }
        val target = if (up) index - 1 else index + 1
        if (index < 0 || target !in day.blocks.indices) return day
        return day.copy(blocks = day.blocks.toMutableList().apply { add(target, removeAt(index)) })
    }

    private fun block(
        day: JournalDay,
        id: String,
        change: (JournalBlock) -> JournalBlock,
    ): JournalDay = day.copy(blocks = day.blocks.map { if (it.id == id) change(it) else it })

    private fun set(
        block: JournalBlock,
        index: Int,
        change: (JournalSet) -> JournalSet,
    ): JournalBlock = block.copy(sets = block.sets.mapIndexed { i, set -> if (i == index) change(set) else set })

    private fun row(
        block: JournalBlock,
        index: Int,
        change: (JournalMovementRow) -> JournalMovementRow,
    ): JournalBlock = block.copy(rows = block.rows.mapIndexed { i, row -> if (i == index) change(row) else row })

    private fun field(
        block: JournalBlock,
        field: JournalBlockField,
        value: String,
    ): JournalBlock =
        when (field) {
            JournalBlockField.ROUNDS -> block.copy(rounds = value)
            JournalBlockField.TIME_CAP ->
                if (value.isBlank() && !block.finished) {
                    // Without a cap the result is a time again; drop the capped reps.
                    block.copy(timeCapMin = value, finished = true, result = "")
                } else {
                    block.copy(timeCapMin = value)
                }
            JournalBlockField.DURATION -> block.copy(durationMin = value)
            JournalBlockField.EVERY -> block.copy(everyMin = value)
            JournalBlockField.TOTAL -> block.copy(totalMin = value)
            JournalBlockField.RESULT -> block.copy(result = value)
            JournalBlockField.RESULT_REPS -> block.copy(resultReps = value)
            JournalBlockField.NOTES -> block.copy(notes = value.take(QuickJournal.NOTES_LIMIT))
        }
}
