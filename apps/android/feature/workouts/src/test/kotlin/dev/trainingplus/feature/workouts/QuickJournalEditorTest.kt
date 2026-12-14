package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.JournalBlockType
import dev.trainingplus.core.model.JournalDay
import dev.trainingplus.core.model.JournalSet
import dev.trainingplus.core.model.JournalVolume
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class QuickJournalEditorTest {
    private val squat = CatalogMovement("back_squat", "Back Squat", "Sentadilla trasera", Measure.REPS, "WEIGHTLIFTING")
    private val row = CatalogMovement("row", "Rowing", "Remo", Measure.CALORIES, "MONOSTRUCTURAL")
    private val run = CatalogMovement("run", "Run", "Carrera", Measure.DISTANCE, "MONOSTRUCTURAL")
    private val movements = listOf(squat, row, run).associateBy { it.key }

    private fun edit(
        day: JournalDay,
        vararg events: QuickJournalEvent,
    ): JournalDay = events.fold(day) { current, event -> requireNotNull(QuickJournalEditor.edit(current, event, movements)) }

    @Test
    fun duplicatedSetRepeatsLoadAndRepsButStaysPending() {
        val day =
            edit(
                JournalDay("2026-12-14"),
                QuickJournalEvent.AddBlock(JournalBlockType.SETS),
                QuickJournalEvent.SelectMovement("block-1", null, "back_squat"),
                QuickJournalEvent.UpdateSet("block-1", 0, load = "120", reps = "5", done = true),
                QuickJournalEvent.AddSet("block-1"),
            )
        val sets = day.blocks.single().sets
        assertEquals(listOf(JournalSet("120", "5", true), JournalSet("120", "5", false)), sets)
        assertEquals("back_squat", day.blocks.single().movement)
        assertEquals(1, QuickJournal.pendingSets(day))
        val marked = QuickJournalEditor.markPendingDone(day)
        assertTrue(marked.blocks.single().sets.all { it.done })
        assertEquals(0, QuickJournal.pendingSets(marked))
    }

    @Test
    fun blocksGetUniqueIdsAndMoveRemoveAndUndoKeepOrder() {
        val day =
            edit(
                JournalDay("2026-12-14"),
                QuickJournalEvent.AddBlock(JournalBlockType.WARM_UP),
                QuickJournalEvent.AddBlock(JournalBlockType.SETS),
                QuickJournalEvent.AddBlock(JournalBlockType.WORKOUT),
            )
        assertEquals(listOf("block-1", "block-2", "block-3"), day.blocks.map { it.id })
        val moved = edit(day, QuickJournalEvent.MoveBlock("block-3", up = true))
        assertEquals(listOf("block-1", "block-3", "block-2"), moved.blocks.map { it.id })
        assertEquals(moved, edit(moved, QuickJournalEvent.MoveBlock("block-1", up = true)))
        val removed = edit(moved, QuickJournalEvent.RemoveBlock("block-3"))
        assertEquals(listOf("block-1", "block-2"), removed.blocks.map { it.id })
        val restored = edit(removed, QuickJournalEvent.RestoreBlock(moved.blocks[1], 1))
        assertEquals(moved, restored)
        assertEquals("block-4", QuickJournalEditor.nextId(restored))
        // A second undo of the same block must not be a silent no-op: it comes back under a fresh id.
        val twice = edit(restored, QuickJournalEvent.RestoreBlock(moved.blocks[1], 0))
        assertEquals(listOf("block-4", "block-1", "block-3", "block-2"), twice.blocks.map { it.id })
        assertEquals(moved.blocks[1].type, twice.blocks.first().type)
    }

    @Test
    fun undoIsIgnoredOnceTheDateHasChanged() {
        val day = edit(JournalDay("2026-12-14"), QuickJournalEvent.AddBlock(JournalBlockType.SETS))
        val removed = edit(day, QuickJournalEvent.RemoveBlock("block-1"))
        val otherDay = JournalDay("2026-12-13")
        assertEquals(otherDay, edit(otherDay, QuickJournalEvent.RestoreBlock(day.blocks.single(), 0, "2026-12-14")))
        assertEquals(day, edit(removed, QuickJournalEvent.RestoreBlock(day.blocks.single(), 0, "2026-12-14")))
    }

    @Test
    fun changingARowUnitClearsTheAmountTypedForTheOldUnit() {
        val day =
            edit(
                JournalDay("2026-12-14"),
                QuickJournalEvent.AddBlock(JournalBlockType.WORKOUT),
                QuickJournalEvent.SelectMovement("block-1", 0, "run"),
                QuickJournalEvent.UpdateRow("block-1", 0, amount = "1.5"),
            )
        val switched = edit(day, QuickJournalEvent.UpdateRow("block-1", 0, volume = JournalVolume.REPS))
        val row = switched.blocks.single().rows.single()
        assertEquals(JournalVolume.REPS, row.volume)
        assertEquals("", row.amount)
        val same = edit(day, QuickJournalEvent.UpdateRow("block-1", 0, amount = "2"))
        assertEquals("2", same.blocks.single().rows.single().amount)
    }

    @Test
    fun selectingARowMovementDefaultsItsUnitFromTheMeasure() {
        val day =
            edit(
                JournalDay("2026-12-14"),
                QuickJournalEvent.AddBlock(JournalBlockType.WORKOUT),
                QuickJournalEvent.SelectMovement("block-1", 0, "row"),
                QuickJournalEvent.AddRow("block-1"),
                QuickJournalEvent.UpdateRow("block-1", 1, amount = "400"),
                QuickJournalEvent.SelectMovement("block-1", 1, "run"),
            )
        assertEquals(JournalVolume.CALORIES, day.blocks.single().rows[0].volume)
        // A typed amount keeps the unit the athlete already used.
        assertEquals(JournalVolume.REPS, day.blocks.single().rows[1].volume)
        val created = CatalogMovement("user-sled", "Sled", "Trineo", Measure.DISTANCE, "MONOSTRUCTURAL")
        val sled =
            edit(
                JournalDay("2026-12-14"),
                QuickJournalEvent.AddBlock(JournalBlockType.WARM_UP),
                QuickJournalEvent.AddRow("block-1"),
                QuickJournalEvent.SelectMovement("block-1", 0, created.key, created),
            )
        assertEquals(JournalVolume.METRES, sled.blocks.single().rows[0].volume)
    }

    @Test
    fun finishedAndTimeCapChangesNeverReinterpretTheResult() {
        val day =
            edit(
                JournalDay("2026-12-14"),
                QuickJournalEvent.AddBlock(JournalBlockType.WORKOUT),
                QuickJournalEvent.UpdateBlockField("block-1", JournalBlockField.TIME_CAP, "20"),
                QuickJournalEvent.UpdateBlockField("block-1", JournalBlockField.RESULT, "1500"),
                QuickJournalEvent.UpdateFinished("block-1", false),
            )
        assertEquals("", day.blocks.single().result)
        val capped = edit(day, QuickJournalEvent.UpdateBlockField("block-1", JournalBlockField.RESULT, "180"))
        val uncapped = edit(capped, QuickJournalEvent.UpdateBlockField("block-1", JournalBlockField.TIME_CAP, ""))
        assertTrue(uncapped.blocks.single().finished)
        assertEquals("", uncapped.blocks.single().result)
    }

    @Test
    fun nonEditEventsAndUnknownTargetsAreIgnored() {
        val day = JournalDay("2026-12-14")
        assertNull(QuickJournalEditor.edit(day, QuickJournalEvent.Save(), movements))
        assertNull(QuickJournalEditor.edit(day, QuickJournalEvent.NextDay, movements))
        assertEquals(day, QuickJournalEditor.edit(day, QuickJournalEvent.AddSet("missing"), movements))
        val full =
            (1..QuickJournal.MAX_BLOCKS).fold(
                day,
            ) { current, _ -> edit(current, QuickJournalEvent.AddBlock(JournalBlockType.WARM_UP)) }
        assertEquals(full, edit(full, QuickJournalEvent.AddBlock(JournalBlockType.SETS)))
        assertEquals("block-2", QuickJournalEditor.blockId(QuickJournalEvent.UpdateSet("block-2", 0, reps = "5")))
        assertNull(QuickJournalEditor.blockId(QuickJournalEvent.UpdateNotes("x")))
    }

    @Test
    fun saveLabelFollowsSavedResultAndChanges() {
        val day = JournalDay("2026-12-14")
        assertEquals(JournalSaveLabel.SAVE, QuickJournalEditor.saveLabel(day))
        assertEquals(JournalSaveLabel.SAVED, QuickJournalEditor.saveLabel(day.copy(resultId = "journal-2026-12-14")))
        assertEquals(
            JournalSaveLabel.UPDATE,
            QuickJournalEditor.saveLabel(day.copy(resultId = "journal-2026-12-14", unsavedChanges = true)),
        )
        assertTrue(QuickJournalEditor.isBlank(edit(day, QuickJournalEvent.AddBlock(JournalBlockType.SETS))))
        assertFalse(QuickJournalEditor.isBlank(day.copy(notes = "Felt good")))
    }

    @Test
    fun futureAndInvalidDatesAreNotSelectable() {
        val today = LocalDate.of(2026, 12, 14)
        assertEquals(today, QuickJournalEditor.selectableDate("2026-12-14", today))
        assertEquals(LocalDate.of(2026, 12, 1), QuickJournalEditor.selectableDate("2026-12-01", today))
        assertNull(QuickJournalEditor.selectableDate("2026-12-15", today))
        assertNull(QuickJournalEditor.selectableDate("14/12/2026", today))
    }

    @Test
    fun recentMovementsComeFromTheLatestResultsFirst() {
        val profile = LocalProfile("Athlete")

        fun result(
            id: String,
            date: String,
            vararg keys: String,
        ) = TrainingResult(
            id = id,
            workout =
                LibraryWorkout(
                    id = id,
                    name = id,
                    category = "CUSTOM",
                    blocks = listOf(WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, keys.map { Prescription(it, reps = 10) })),
                    tags = emptyList(),
                ),
            profile = profile,
            blocks = listOf(dev.trainingplus.core.model.BlockResult(PerformedScore.Time(300), Division.RX)),
            date = date,
            savedAt = 1,
        )
        val results = listOf(result("old", "2026-12-01", "run", "row"), result("new", "2026-12-10", "back_squat", "unknown", "run"))
        assertEquals(listOf("back_squat", "run", "row"), QuickJournalEditor.recentMovements(results, movements))
        assertEquals(listOf("back_squat"), QuickJournalEditor.recentMovements(results, movements, limit = 1))
    }

    @Test
    fun movementSearchRanksNamesInEveryLanguageAndListsRecentsFirst() {
        val press = CatalogMovement("push_press", "Push Press", "Push press", Measure.REPS, "WEIGHTLIFTING")
        val front = CatalogMovement("front_squat", "Front Squat", "Sentadilla frontal", Measure.REPS, "WEIGHTLIFTING")
        val all = listOf(squat, row, run, press, front)
        val english = JournalMovementSearch.rank(all, "squat", AppLanguage.ENGLISH)
        assertEquals(listOf("back_squat", "front_squat"), english.map { it.key })
        assertEquals(listOf("back_squat"), JournalMovementSearch.rank(all, "Back Squat", AppLanguage.ENGLISH).map { it.key }.take(1))
        // Spanish names are searchable from the English UI, accents ignored.
        assertTrue(
            JournalMovementSearch.rank(all, "sentadilla", AppLanguage.ENGLISH).map {
                it.key
            }.containsAll(listOf("back_squat", "front_squat")),
        )
        assertEquals(listOf("row"), JournalMovementSearch.rank(all, "remo", AppLanguage.SPANISH).map { it.key })
        val empty = JournalMovementSearch.rank(all, " ", AppLanguage.ENGLISH, recents = listOf("run", "push_press"))
        assertEquals(listOf("run", "push_press"), empty.take(2).map { it.key })
        assertEquals(all.size, empty.map { it.key }.distinct().size)
    }

    @Test
    fun numberFieldsAcceptOnlyTheirKind() {
        assertEquals("120,5", JournalNumberKind.DECIMAL.accept("120,5"))
        assertNull(JournalNumberKind.DECIMAL.accept("1.2.3"))
        assertNull(JournalNumberKind.DECIMAL.accept("12a"))
        assertEquals("", JournalNumberKind.WHOLE.accept(""))
        assertNull(JournalNumberKind.WHOLE.accept("5.5"))
        assertEquals("1500", JournalNumberKind.TIME.accept("1500"))
        assertNull(JournalNumberKind.TIME.accept("1234567"))
    }
}
