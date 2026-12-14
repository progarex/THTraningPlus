package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.HealthConnectSource
import dev.trainingplus.core.model.JournalBlock
import dev.trainingplus.core.model.JournalBlockType
import dev.trainingplus.core.model.JournalDay
import dev.trainingplus.core.model.JournalMovementRow
import dev.trainingplus.core.model.JournalSet
import dev.trainingplus.core.model.JournalVolume
import dev.trainingplus.core.model.JournalWodFormat
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.PerformedStrengthSet
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.time.LocalDate

class QuickJournalTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val timed = UserMovements.create("Hollow hold", UserMovements.Kind.TIME, emptySet())
    private val movements: Map<String, CatalogMovement> = seed.movements.associateBy { it.key } + (timed.key to timed)
    private val profile = LocalProfile("Athlete")
    private val date = "2026-03-10"
    private val today = LocalDate.parse(date)

    private fun build(
        day: JournalDay,
        markPendingDone: Boolean = false,
        savedAt: Long = 1_000L,
    ) = QuickJournal.build(day, profile, movements, "Quick Journal · $date", savedAt, markPendingDone, today)

    private fun day(
        vararg blocks: JournalBlock,
        pounds: Boolean = false,
        notes: String = "",
    ) = JournalDay(date, blocks.toList(), notes = notes, pounds = pounds)

    private fun done(
        load: String,
        reps: String,
    ) = JournalSet(load, reps, done = true)

    private fun sets(
        id: String,
        movement: String?,
        vararg sets: JournalSet,
    ) = JournalBlock(id, JournalBlockType.SETS, movement = movement, sets = sets.toList())

    private fun row(
        movement: String?,
        amount: String,
        volume: JournalVolume = JournalVolume.REPS,
        load: String = "",
    ) = JournalMovementRow(movement, amount, volume, load)

    private fun wod(
        id: String,
        format: JournalWodFormat,
        vararg rows: JournalMovementRow,
        timeCapMin: String = "",
        durationMin: String = "",
        everyMin: String = "",
        totalMin: String = "",
        rounds: String = "",
        result: String = "",
        resultReps: String = "",
        finished: Boolean = true,
        notes: String = "",
    ) = JournalBlock(
        id,
        JournalBlockType.WORKOUT,
        rows = rows.toList(),
        format = format,
        timeCapMin = timeCapMin,
        durationMin = durationMin,
        everyMin = everyMin,
        totalMin = totalMin,
        rounds = rounds,
        result = result,
        resultReps = resultReps,
        finished = finished,
        notes = notes,
    )

    private fun superset(
        id: String,
        rounds: String,
        vararg rows: JournalMovementRow,
    ) = JournalBlock(id, JournalBlockType.SUPERSET, rows = rows.toList(), rounds = rounds)

    private fun error(block: JournalBlock): JournalError? =
        build(day(block)).let {
            assertNull(it.result)
            it.errors[block.id]
        }

    private fun saved(vararg blocks: JournalBlock): TrainingResult =
        build(day(*blocks)).let {
            assertEquals(emptyMap<String, JournalError>(), it.errors)
            assertNull(it.dayError)
            requireNotNull(it.result).also { result -> ScoreRules.validate(result, checkFutureDate = true) }
        }

    @Test fun acceptanceExampleSavesThreeBlocksWithoutIntermediateScreens() {
        var squat = QuickJournal.newBlock(JournalBlockType.SETS, "squat").copy(movement = "back_squat")
        squat = squat.copy(sets = listOf(done("120", "5")))
        squat = QuickJournal.addSet(QuickJournal.addSet(squat))
        assertEquals(listOf(JournalSet("120", "5", true), JournalSet("120", "5", false), JournalSet("120", "5", false)), squat.sets)
        val press = sets("press", "push_press", done("80", "5"), done("80", "5"), done("80", "5"))
        val metcon =
            wod(
                "metcon",
                JournalWodFormat.FOR_TIME,
                row("row_cal", "100", JournalVolume.CALORIES),
                row("box_jump", "90"),
                row("burpee", "80"),
                timeCapMin = "20",
                result = "1500",
            )
        val journal = day(squat, press, metcon)
        assertEquals(2, QuickJournal.pendingSets(journal))
        val build = build(journal, markPendingDone = true)
        val result = requireNotNull(build.result)
        ScoreRules.validate(result, checkFutureDate = true)
        assertEquals(3, result.workout.blocks.size)
        assertEquals("journal-$date", result.id)
        assertEquals(result.id, result.workout.id)
        assertEquals(listOf(QuickJournal.TAG), result.workout.tags)
        assertEquals("CUSTOM", result.workout.category)
        assertEquals("Quick Journal · $date", result.workout.name)
        assertTrue(QuickJournal.isJournal(result.workout))
        assertEquals(PerformedScore.LoadSets(listOf(120.0, 120.0, 120.0)), result.blocks[0].score)
        assertEquals(List(3) { PerformedStrengthSet(120.0, 5) }, result.blocks[0].performedSets)
        assertEquals(PerformedScore.LoadSets(listOf(80.0, 80.0, 80.0)), result.blocks[1].score)
        val wodBlock = result.workout.blocks[2]
        assertEquals(WorkoutFormat.FOR_TIME, wodBlock.format)
        assertEquals(1200, wodBlock.timeCapSec)
        assertEquals(
            listOf(Prescription("row_cal", calories = 100), Prescription("box_jump", reps = 90), Prescription("burpee", reps = 80)),
            wodBlock.items,
        )
        // A capped For Time block scores as finished-under-cap with the 15:00 time.
        assertEquals(PerformedScore.Capped(true, seconds = 900), result.blocks[2].score)
        assertEquals(result, LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(result)))

        val uncapped = saved(metcon.copy(timeCapMin = ""))
        assertEquals(PerformedScore.Time(900), uncapped.blocks.single().score)
        assertEquals(ScoreType.TIME, uncapped.workout.blocks.single().effectiveScoreType)
    }

    @Test fun journalDayRoundTripsThroughLibraryJson() {
        val journal =
            JournalDay(
                date,
                listOf(
                    sets("a", "back_squat", done("100,5", "3")),
                    wod("b", JournalWodFormat.AMRAP, row("run", "400", JournalVolume.METRES)),
                ),
                notes = "Felt good",
                pounds = true,
                resultId = "journal-$date",
                unsavedChanges = true,
            )
        assertEquals(journal, LibraryJson.decodeFromString<JournalDay>(LibraryJson.encodeToString(journal)))
        assertEquals(
            JournalBlock("x", JournalBlockType.WARM_UP),
            LibraryJson.decodeFromString<JournalBlock>("""{"id":"x","type":"WARM_UP"}"""),
        )
    }

    @Test fun addSetDuplicatesTheLastSetWithoutConfirmingIt() {
        val first = QuickJournal.addSet(JournalBlock("s", JournalBlockType.SETS))
        assertEquals(listOf(JournalSet()), first.sets)
        val block = QuickJournal.addSet(sets("s", "deadlift", done("140", "3"), JournalSet("150", "2", done = true)))
        assertEquals(JournalSet("150", "2", done = false), block.sets.last())
        assertEquals(3, block.sets.size)
    }

    @Test fun newBlocksAreEmptyAndSkippedSilently() {
        val blocks = JournalBlockType.entries.mapIndexed { index, type -> QuickJournal.newBlock(type, "b$index") }
        assertEquals(JournalBlockType.entries, blocks.map { it.type })
        assertEquals(1, blocks[1].sets.size)
        assertEquals(2, blocks[2].rows.size)
        assertEquals(1, blocks[3].rows.size)
        assertTrue(blocks.all(QuickJournal::isEmpty))
        val build = build(day(*blocks.toTypedArray()))
        assertEquals(JournalError.NO_BLOCKS, build.dayError)
        assertTrue(build.errors.isEmpty())
        assertNull(build.result)
        assertEquals(JournalError.NO_BLOCKS, build(day()).dayError)
        // Empty blocks next to real ones are dropped from the saved result.
        assertEquals(1, saved(blocks[0], sets("real", "back_squat", done("60", "5")), blocks[3]).workout.blocks.size)
    }

    @Test fun pendingSetsAreSavedOnlyWhenMarkedDone() {
        val block =
            sets(
                "s",
                "back_squat",
                done("100", "5"),
                JournalSet("100", "5"),
                JournalSet("", "8"),
                JournalSet("100", ""),
                JournalSet(),
            )
        val journal = day(block)
        assertEquals(2, QuickJournal.pendingSets(journal))
        val confirmedOnly = requireNotNull(build(journal).result)
        assertEquals(1, confirmedOnly.workout.blocks.single().rounds)
        assertEquals(5, confirmedOnly.workout.blocks.single().items.single().reps)
        val marked = requireNotNull(build(journal, markPendingDone = true).result)
        ScoreRules.validate(marked)
        assertEquals(3, marked.workout.blocks.single().rounds)
        // A blank load is bodyweight / no external load.
        assertEquals(listOf(100.0, 100.0, 0.0), (marked.blocks.single().score as PerformedScore.LoadSets).kg)
        assertEquals(PerformedStrengthSet(0.0, 8), marked.blocks.single().performedSets[2])
        val allPending = sets("p", "back_squat", JournalSet("100", "5"))
        assertEquals(JournalError.NO_COMPLETED_SET, error(allPending))
        assertNotNull(build(day(allPending), markPendingDone = true).result)
    }

    @Test fun supersetSavesOneSetsBlockPerMovementAndRoundTrips() {
        val first = superset("ss1", "3", row("thruster", "10", load = "40"), row("pull_up", "8"))
        val single = sets("bench", "bench_press", done("70", "8"), done("72,5", "6"))
        val second = superset("ss2", "2", row("front_squat", "5", load = "60"), row("air_squat", "15"), row("pull_up", "5"))
        val result = saved(first, single, second)
        val blocks = result.workout.blocks
        assertEquals(6, blocks.size)
        assertEquals(listOf("Superset 1", "Superset 1", null, "Superset 2", "Superset 2", "Superset 2"), blocks.map { it.label })
        assertTrue(blocks.all { it.recordActualSets && it.format == WorkoutFormat.STRENGTH && it.scoreType == ScoreType.LOAD_SETS })
        assertEquals(listOf(3, 3, 2, 2, 2, 2), blocks.map { it.rounds })
        assertEquals(List(3) { PerformedStrengthSet(40.0, 10) }, result.blocks[0].performedSets)
        assertEquals(PerformedScore.LoadSets(listOf(0.0, 0.0, 0.0)), result.blocks[1].score)
        assertEquals(PerformedScore.LoadSets(listOf(70.0, 72.5)), result.blocks[2].score)

        val reopened = QuickJournal.fromResult(result)
        assertEquals(result.id, reopened.resultId)
        assertEquals(date, reopened.date)
        assertEquals(listOf(JournalBlockType.SUPERSET, JournalBlockType.SETS, JournalBlockType.SUPERSET), reopened.blocks.map { it.type })
        assertEquals(listOf(row("thruster", "10", load = "40"), row("pull_up", "8")), reopened.blocks[0].rows)
        assertEquals("3", reopened.blocks[0].rounds)
        assertEquals(listOf(done("70", "8"), done("72.5", "6")), reopened.blocks[1].sets)
        assertEquals(result, build(reopened).result)
    }

    @Test fun reopeningInPoundsShowsTheLoadsTheUserTyped() {
        val lbDay =
            day(
                sets("bs", "back_squat", done("225", "5")),
                superset("ss", "3", row("thruster", "10", load = "95"), row("pull_up", "8")),
            ).copy(pounds = true)
        val result = requireNotNull(build(lbDay).result)
        assertEquals(225 * ScoreRules.POUNDS_TO_KG, result.blocks[0].performedSets.single().loadKg!!, 1e-9)
        val reopened = QuickJournal.fromResult(result, pounds = true)
        assertTrue(reopened.pounds)
        assertEquals(listOf(done("225", "5")), reopened.blocks[0].sets)
        assertEquals("95", reopened.blocks[1].rows[0].load)
        assertEquals("", reopened.blocks[1].rows[1].load)
        assertEquals(result, build(reopened).result)
        assertEquals("102.058", QuickJournal.fromResult(result).blocks[0].sets.single().load)
    }

    @Test fun journalWorkoutBlocksAreNeverPersonalRecords() {
        val first = saved(wod("ft", JournalWodFormat.FOR_TIME, row("burpee", "50"), timeCapMin = "10", result = "500"))
        assertFalse(ScoreRules.isPr(first, 0, listOf(first)))
    }

    @Test fun everyBlockKindRoundTripsThroughFromResult() {
        val warmUp =
            JournalBlock(
                "w",
                JournalBlockType.WARM_UP,
                rows = listOf(row("row_cal", "10", JournalVolume.CALORIES), row("air_squat", ""), row(timed.key, "45", JournalVolume.TIME)),
                notes = "Mobility flow",
            )
        val notesOnlyWarmUp = JournalBlock("w2", JournalBlockType.WARM_UP, notes = "Easy 10 min jog")
        val capped =
            wod(
                "ft",
                JournalWodFormat.FOR_TIME,
                row("run", "400", JournalVolume.METRES),
                row("thruster", "21", load = "42,5"),
                timeCapMin = "12",
                result = "150",
                finished = false,
            )
        val amrap =
            wod(
                "am",
                JournalWodFormat.AMRAP,
                row("pull_up", "5"),
                row("air_squat", "15"),
                durationMin = "20",
                result = "12",
                resultReps = "7",
            )
        val emom = wod("em", JournalWodFormat.EMOM, row("burpee", "10"), everyMin = "1,5", totalMin = "15", notes = "Steady")
        val tabata = wod("tb", JournalWodFormat.TABATA_OTHER, row("air_squat", "20"), result = "140")
        val result = saved(warmUp, notesOnlyWarmUp, capped, amrap, emom, tabata)
        assertTrue(ExpansionWorkouts.isWarmUp(result.workout.blocks[0]))
        assertEquals(ExpansionWorkouts.WARM_UP, result.workout.blocks[1].label)
        assertEquals(emptyList<Prescription>(), result.workout.blocks[1].items)
        assertEquals(Prescription(timed.key, durationSec = 45), result.workout.blocks[0].items[2])
        assertEquals(Prescription("thruster", reps = 21, rxLoadKg = RxLoad(42.5, 42.5)), result.workout.blocks[2].items[1])
        assertEquals(PerformedScore.Capped(false, reps = 150), result.blocks[2].score)
        assertEquals(PerformedScore.RoundsReps(12, 7), result.blocks[3].score)
        assertFalse(result.workout.blocks[3].freeform)
        assertEquals(90, result.workout.blocks[4].intervalSec)
        assertEquals(10, result.workout.blocks[4].rounds)
        assertEquals("Steady", result.workout.blocks[4].note)
        assertEquals(ScoreType.REPS, result.workout.blocks[5].scoreType)
        assertEquals(8, result.workout.blocks[5].rounds)
        assertEquals(PerformedScore.Count(140), result.blocks[5].score)

        val reopened = QuickJournal.fromResult(result)
        assertEquals(6, reopened.blocks.size)
        assertEquals("12", reopened.blocks[2].timeCapMin)
        assertFalse(reopened.blocks[2].finished)
        assertEquals("1.5", reopened.blocks[4].everyMin)
        assertEquals(result, build(reopened).result)
    }

    @Test fun amrapWithNonRepRowsIsFreeformAndSkipsExtraRepValidation() {
        val mixed =
            wod(
                "a",
                JournalWodFormat.AMRAP,
                row("wall_ball", "20", load = "9"),
                row("row_cal", "15", JournalVolume.CALORIES),
                durationMin = "15",
                result = "5",
                resultReps = "40",
            )
        val result = saved(mixed)
        assertTrue(result.workout.blocks.single().freeform)
        assertFalse(ScoreRules.isRanked(result.workout.blocks.single()))
        assertEquals(PerformedScore.RoundsReps(5, 40), result.blocks.single().score)
        val reps = wod("a", JournalWodFormat.AMRAP, row("pull_up", "5"), row("air_squat", "15"), durationMin = "15", result = "7")
        assertEquals(PerformedScore.RoundsReps(7, 0), saved(reps).blocks.single().score)
        assertFalse(saved(reps).workout.blocks.single().freeform)
        assertEquals(JournalError.RESULT_INVALID, error(reps.copy(resultReps = "20")))
        assertNotNull(saved(reps.copy(resultReps = "19")))
    }

    @Test fun emomRoundsAreTotalOverEvery() {
        val emom = wod("e", JournalWodFormat.EMOM, row("burpee", "12"), everyMin = "2", totalMin = "20")
        val block = saved(emom).workout.blocks.single()
        assertEquals(10, block.rounds)
        assertEquals(120, block.intervalSec)
        assertEquals(1200, block.durationSec)
        assertEquals(ScoreType.COMPLETION, block.scoreType)
        assertFalse(ExpansionWorkouts.isWarmUp(block))
        assertEquals(JournalError.ROUNDS_INVALID, error(emom.copy(everyMin = "3")))
        assertEquals(JournalError.ROUNDS_INVALID, error(emom.copy(everyMin = "30")))
        assertEquals(JournalError.DURATION_MISSING, error(emom.copy(everyMin = "")))
        assertEquals(JournalError.DURATION_MISSING, error(emom.copy(totalMin = "")))
        assertEquals(JournalError.DURATION_MISSING, error(emom.copy(totalMin = "x")))
        assertEquals(1, saved(emom.copy(everyMin = "20")).workout.blocks.single().rounds)
    }

    @Test fun tabataDefaultsToEightRoundsAndCompletion() {
        val tabata = wod("t", JournalWodFormat.TABATA_OTHER, row("air_squat", "20"))
        val result = saved(tabata)
        assertEquals(8, result.workout.blocks.single().rounds)
        assertEquals(WorkoutFormat.TABATA, result.workout.blocks.single().format)
        assertEquals(ScoreType.COMPLETION, result.workout.blocks.single().scoreType)
        assertEquals(PerformedScore.Completion(true), result.blocks.single().score)
        assertEquals(6, saved(tabata.copy(rounds = "6")).workout.blocks.single().rounds)
        assertEquals(JournalError.ROUNDS_INVALID, error(tabata.copy(rounds = "0")))
        assertEquals(JournalError.ROUNDS_INVALID, error(tabata.copy(rounds = "abc")))
        assertEquals(JournalError.RESULT_INVALID, error(tabata.copy(result = "-1")))
    }

    @Test fun dayLevelErrors() {
        val ok = sets("s", "back_squat", done("100", "5"))
        assertEquals(JournalError.FUTURE_DATE, build(day(ok).copy(date = "2026-03-11")).dayError)
        assertNull(build(day(ok).copy(date = "2026-03-11")).result)
        assertNotNull(build(day(ok).copy(date = "2025-12-31")).result)
        assertEquals(JournalError.RESULT_INVALID, build(day(ok).copy(date = "2026-02-30")).dayError)
        assertEquals(JournalError.RESULT_INVALID, build(day(ok, notes = "x".repeat(4001))).dayError)
        assertEquals("trimmed", build(day(ok, notes = "  trimmed  ")).result?.notes)
        val many = (1..QuickJournal.MAX_BLOCKS + 1).map { sets("s$it", "back_squat", done("100", "5")) }
        assertEquals(JournalError.TOO_MANY_BLOCKS, build(day(*many.toTypedArray())).dayError)
        assertNotNull(build(day(*many.drop(1).toTypedArray())).result)
        // A superset counts one saved block per movement.
        val supersets = (1..7).map { superset("ss$it", "3", row("thruster", "5"), row("pull_up", "5"), row("burpee", "5")) }
        assertEquals(JournalError.TOO_MANY_BLOCKS, build(day(*supersets.toTypedArray())).dayError)
    }

    @Test fun setErrors() {
        assertEquals(JournalError.MOVEMENT_MISSING, error(sets("s", null, done("100", "5"))))
        assertEquals(JournalError.MOVEMENT_MISSING, error(sets("s", "unknown_move", done("100", "5"))))
        assertEquals(JournalError.NO_COMPLETED_SET, error(sets("s", "back_squat", JournalSet())))
        assertEquals(JournalError.SET_INCOMPLETE, error(sets("s", "back_squat", done("100", ""))))
        assertEquals(JournalError.SET_INCOMPLETE, error(sets("s", "back_squat", done("100", "0"))))
        assertEquals(JournalError.SET_INCOMPLETE, error(sets("s", "back_squat", done("100", "1001"))))
        assertEquals(JournalError.SET_INCOMPLETE, error(sets("s", "back_squat", done("2001", "1"))))
        assertEquals(JournalError.SET_INCOMPLETE, error(sets("s", "back_squat", done("-5", "1"))))
        assertEquals(JournalError.SET_INCOMPLETE, error(sets("s", "back_squat", done("abc", "1"))))
        assertEquals(JournalError.SET_INCOMPLETE, error(sets("s", "back_squat", done("100", "five"))))
        assertEquals(JournalError.ROUNDS_INVALID, error(sets("s", "back_squat", *Array(21) { done("100", "5") })))
        assertEquals(20, saved(sets("s", "back_squat", *Array(20) { done("100", "5") })).workout.blocks.single().rounds)
        assertNotNull(saved(sets("s", "back_squat", done("2000", "1000"))))
    }

    @Test fun errorsAreKeyedByBlockIdAndBlockSaving() {
        val good = sets("good", "back_squat", done("100", "5"))
        val bad = sets("bad", "back_squat", done("100", ""))
        val worse = wod("worse", JournalWodFormat.FOR_TIME, row("burpee", "50"))
        val build = build(day(good, bad, worse))
        assertNull(build.result)
        assertNull(build.dayError)
        assertEquals(mapOf("bad" to JournalError.SET_INCOMPLETE, "worse" to JournalError.RESULT_MISSING), build.errors)
    }

    @Test fun supersetErrors() {
        assertEquals(JournalError.ROWS_MISSING, error(superset("x", "3", row("thruster", "10"))))
        assertEquals(JournalError.ROWS_MISSING, error(superset("x", "3", row("thruster", "10"), row(null, "", load = ""))))
        assertEquals(JournalError.ROUNDS_INVALID, error(superset("x", "", row("thruster", "10"), row("pull_up", "8"))))
        assertEquals(JournalError.ROUNDS_INVALID, error(superset("x", "21", row("thruster", "10"), row("pull_up", "8"))))
        assertEquals(JournalError.ROW_INCOMPLETE, error(superset("x", "3", row("thruster", ""), row("pull_up", "8"))))
        assertEquals(JournalError.ROW_INCOMPLETE, error(superset("x", "3", row("thruster", "10", load = "kg"), row("pull_up", "8"))))
        assertEquals(JournalError.MOVEMENT_MISSING, error(superset("x", "3", row(null, "10"), row("pull_up", "8"))))
        assertEquals(20, saved(superset("x", "20", row("thruster", "10"), row("pull_up", "8"))).workout.blocks.first().rounds)
    }

    @Test fun workoutErrors() {
        val rows = arrayOf(row("burpee", "50"))
        assertEquals(JournalError.ROWS_MISSING, error(wod("w", JournalWodFormat.FOR_TIME, result = "1000")))
        assertEquals(JournalError.ROW_INCOMPLETE, error(wod("w", JournalWodFormat.FOR_TIME, row("burpee", ""), result = "1000")))
        assertEquals(JournalError.MOVEMENT_MISSING, error(wod("w", JournalWodFormat.FOR_TIME, row(null, "50"), result = "1000")))
        assertEquals(JournalError.ROW_INCOMPLETE, error(wod("w", JournalWodFormat.FOR_TIME, row("burpee", "0"), result = "1000")))
        assertEquals(
            JournalError.ROW_INCOMPLETE,
            error(wod("w", JournalWodFormat.FOR_TIME, row("run", "-3", JournalVolume.METRES), result = "1000")),
        )
        assertEquals(
            JournalError.ROW_INCOMPLETE,
            error(wod("w", JournalWodFormat.FOR_TIME, row(timed.key, "99", JournalVolume.TIME), result = "1000")),
        )
        assertEquals(
            JournalError.ROW_INCOMPLETE,
            error(wod("w", JournalWodFormat.FOR_TIME, row("thruster", "21", load = "x"), result = "1000")),
        )
        assertEquals(
            JournalError.ROW_INCOMPLETE,
            error(wod("w", JournalWodFormat.FOR_TIME, row("thruster", "21", load = "2500"), result = "1000")),
        )
        assertEquals(JournalError.RESULT_MISSING, error(wod("w", JournalWodFormat.FOR_TIME, *rows)))
        assertEquals(JournalError.RESULT_INVALID, error(wod("w", JournalWodFormat.FOR_TIME, *rows, result = "1575")))
        assertEquals(JournalError.RESULT_INVALID, error(wod("w", JournalWodFormat.FOR_TIME, *rows, result = "0")))
        assertEquals(JournalError.TIME_OVER_CAP, error(wod("w", JournalWodFormat.FOR_TIME, *rows, timeCapMin = "10", result = "1001")))
        assertNotNull(saved(wod("w", JournalWodFormat.FOR_TIME, *rows, timeCapMin = "10", result = "1000")))
        assertEquals(JournalError.RESULT_MISSING, error(wod("w", JournalWodFormat.FOR_TIME, *rows, timeCapMin = "10", finished = false)))
        assertEquals(
            JournalError.RESULT_INVALID,
            error(wod("w", JournalWodFormat.FOR_TIME, *rows, timeCapMin = "10", result = "x", finished = false)),
        )
        assertEquals(JournalError.DURATION_MISSING, error(wod("w", JournalWodFormat.FOR_TIME, *rows, timeCapMin = "0", result = "1000")))
        // Without a cap the finished flag is irrelevant and a time is expected.
        assertEquals(
            PerformedScore.Time(600),
            saved(wod("w", JournalWodFormat.FOR_TIME, *rows, result = "1000", finished = false)).blocks.single().score,
        )
        assertEquals(JournalError.DURATION_MISSING, error(wod("w", JournalWodFormat.AMRAP, *rows, result = "5")))
        assertEquals(JournalError.RESULT_MISSING, error(wod("w", JournalWodFormat.AMRAP, *rows, durationMin = "12")))
        assertEquals(JournalError.RESULT_INVALID, error(wod("w", JournalWodFormat.AMRAP, *rows, durationMin = "12", result = "-2")))
        assertEquals(
            JournalError.RESULT_INVALID,
            error(wod("w", JournalWodFormat.AMRAP, *rows, durationMin = "12", result = "2", resultReps = "x")),
        )
    }

    @Test fun poundsAreConvertedToKilograms() {
        assertEquals(225 * ScoreRules.POUNDS_TO_KG, requireNotNull(QuickJournal.loadKg("225", pounds = true)), 1e-9)
        assertEquals(102.5, QuickJournal.loadKg(" 102,5 ", pounds = false))
        assertEquals(0.0, QuickJournal.loadKg("0", pounds = true))
        assertNull(QuickJournal.loadKg("", pounds = false))
        assertNull(QuickJournal.loadKg("  ", pounds = true))
        assertNull(QuickJournal.loadKg("abc", pounds = false))
        val result =
            requireNotNull(
                build(
                    day(
                        sets("s", "back_squat", done("225", "5")),
                        wod("w", JournalWodFormat.FOR_TIME, row("thruster", "21", load = "95"), result = "500"),
                        pounds = true,
                    ),
                ).result,
            )
        ScoreRules.validate(result)
        assertEquals(225 * ScoreRules.POUNDS_TO_KG, requireNotNull(result.blocks[0].performedSets.single().loadKg), 1e-9)
        assertEquals(95 * ScoreRules.POUNDS_TO_KG, requireNotNull(result.workout.blocks[1].items.single().rxLoadKg).male, 1e-9)
        // 2000 kg is the ceiling after conversion.
        assertEquals(JournalError.SET_INCOMPLETE, build(day(sets("s", "back_squat", done("4500", "1")), pounds = true)).errors["s"])
    }

    // ---------------------------------------------------------------- Personal records

    private fun strengthResult(
        id: String,
        resultDate: String,
        movement: String,
        vararg sets: PerformedStrengthSet,
        modifications: String = "",
        healthConnect: HealthConnectSource? = null,
        label: String? = null,
    ): TrainingResult {
        val block =
            WorkoutBlock(
                WorkoutFormat.STRENGTH,
                ScoreType.LOAD_SETS,
                listOf(Prescription(movement, reps = sets.first().reps)),
                rounds = sets.size,
                label = label,
                recordActualSets = true,
            )
        val performed =
            BlockResult(
                PerformedScore.LoadSets(StrengthSets.loads(sets.toList())),
                if (modifications.isBlank()) Division.RX else Division.SCALED,
                modifications,
                sets.toList(),
            )
        return TrainingResult(
            id,
            LibraryWorkout("w-$id", "Strength", "STRENGTH", blocks = listOf(block), tags = emptyList()),
            profile,
            listOf(performed),
            resultDate,
            1L,
            healthConnect = healthConnect,
        )
    }

    @Test fun recordsAndBadgesNeedAPreviousMark() {
        assertEquals(emptyMap<String, MovementPersonalRecord>(), QuickJournal.records(emptyList(), null, null))
        // First-ever lift: no record, so no badge.
        assertEquals(
            emptySet<JournalPrKind>(),
            QuickJournal.evaluate(120.0, 5, QuickJournal.records(emptyList(), null, null)["back_squat"]),
        )

        val prior = strengthResult("old", "2026-03-01", "back_squat", PerformedStrengthSet(100.0, 5), PerformedStrengthSet(110.0, 5))
        val record = requireNotNull(QuickJournal.records(listOf(prior), null, date)["back_squat"])
        assertEquals(110.0, record.maxLoadKg)
        assertEquals("2026-03-01", record.maxLoadDate)
        assertEquals(110.0 * (1 + 5 / 30.0), requireNotNull(record.bestOneRepMaxKg), 1e-9)
        assertEquals("2026-03-01", record.bestOneRepMaxDate)

        assertEquals(setOf(JournalPrKind.MAX_LOAD, JournalPrKind.EST_ONE_REP_MAX), QuickJournal.evaluate(120.0, 5, record))
        assertEquals(setOf(JournalPrKind.MAX_LOAD), QuickJournal.evaluate(120.0, null, record))
        assertEquals(setOf(JournalPrKind.MAX_LOAD), QuickJournal.evaluate(111.0, 12, record))
        assertEquals(setOf(JournalPrKind.EST_ONE_REP_MAX), QuickJournal.evaluate(100.0, 10, record))
        assertEquals(emptySet<JournalPrKind>(), QuickJournal.evaluate(110.0, 5, record))
        assertEquals(emptySet<JournalPrKind>(), QuickJournal.evaluate(null, 5, record))
        assertEquals(emptySet<JournalPrKind>(), QuickJournal.evaluate(0.0, 5, record))
        assertEquals(emptySet<JournalPrKind>(), QuickJournal.evaluate(-10.0, 5, record))
        assertEquals(emptySet<JournalPrKind>(), QuickJournal.evaluate(200.0, 1, null))
        val loadOnly = MovementPersonalRecord("x", 100.0, "2026-01-01", null, null)
        assertEquals(setOf(JournalPrKind.MAX_LOAD), QuickJournal.evaluate(101.0, 3, loadOnly))
    }

    @Test fun acceptancePriorBackSquatMakesTheNewSetAPr() {
        val prior = strengthResult("old", "2026-03-01", "back_squat", PerformedStrengthSet(110.0, 5))
        val current = saved(sets("s", "back_squat", done("120", "5")))
        val records = QuickJournal.records(listOf(prior, current), excludeResultId = current.id, onOrBefore = date)
        assertEquals(110.0, records["back_squat"]?.maxLoadKg)
        assertTrue(JournalPrKind.MAX_LOAD in QuickJournal.evaluate(120.0, 5, records["back_squat"]))
        // Without exclusion the day's own sets are already the record.
        assertEquals(120.0, QuickJournal.records(listOf(prior, current), null, null)["back_squat"]?.maxLoadKg)
    }

    @Test fun recordsIgnoreExcludedSources() {
        val base = strengthResult("base", "2026-02-01", "deadlift", PerformedStrengthSet(150.0, 3))
        val health =
            strengthResult(
                "health",
                "2026-02-02",
                "deadlift",
                PerformedStrengthSet(300.0, 1),
                healthConnect = HealthConnectSource("rec", "origin", "Strength", 1),
            )
        val modified = strengthResult("mod", "2026-02-03", "deadlift", PerformedStrengthSet(250.0, 1), modifications = "Blocks")
        val warmUpSet = strengthResult("warm", "2026-02-04", "deadlift", PerformedStrengthSet(260.0, 1, warmUp = true))
        val skipped =
            strengthResult(
                "skip",
                "2026-02-05",
                "deadlift",
                PerformedStrengthSet(status = StrengthSetStatus.SKIPPED),
                PerformedStrengthSet(140.0, 3),
            )
        val bodyweight = strengthResult("bw", "2026-02-06", "pull_up", PerformedStrengthSet(0.0, 10))
        val later = strengthResult("later", "2026-04-01", "deadlift", PerformedStrengthSet(200.0, 1))
        val excluded = strengthResult("excluded", "2026-02-07", "deadlift", PerformedStrengthSet(210.0, 1))
        val warmUpBlock =
            TrainingResult(
                "wu",
                LibraryWorkout(
                    "wu",
                    "Warm",
                    "CUSTOM",
                    blocks =
                        listOf(
                            WorkoutBlock(
                                WorkoutFormat.EMOM,
                                ScoreType.COMPLETION,
                                listOf(Prescription("deadlift", reps = 5, rxLoadKg = RxLoad(400.0, 400.0))),
                                label = ExpansionWorkouts.WARM_UP,
                            ),
                        ),
                    tags = listOf(QuickJournal.TAG),
                ),
                profile,
                listOf(BlockResult(PerformedScore.Completion(true), Division.RX)),
                "2026-02-08",
                1L,
            )
        val records =
            QuickJournal.records(
                listOf(base, health, modified, warmUpSet, skipped, bodyweight, later, excluded, warmUpBlock),
                excludeResultId = "excluded",
                onOrBefore = "2026-03-01",
            )
        assertEquals(setOf("deadlift"), records.keys)
        assertEquals(150.0, records.getValue("deadlift").maxLoadKg)
        assertEquals(150.0 * 1.1, requireNotNull(records.getValue("deadlift").bestOneRepMaxKg), 1e-9)
        assertEquals(200.0, QuickJournal.records(listOf(base, later), null, null).getValue("deadlift").maxLoadKg)
    }

    @Test fun recordTiesKeepTheEarliestDateAndSingleLoadScoresCount() {
        val first = strengthResult("a", "2026-01-05", "back_squat", PerformedStrengthSet(100.0, 1))
        val second = strengthResult("b", "2026-01-10", "back_squat", PerformedStrengthSet(100.0, 1))
        val record = QuickJournal.records(listOf(second, first), null, null).getValue("back_squat")
        assertEquals("2026-01-05", record.maxLoadDate)
        assertEquals(100.0, record.bestOneRepMaxKg)
        val maxLoad =
            TrainingResult(
                "max",
                LibraryWorkout(
                    "max",
                    "1RM",
                    "STRENGTH",
                    blocks = listOf(WorkoutBlock(WorkoutFormat.STRENGTH, ScoreType.LOAD, listOf(Prescription("snatch", reps = 1)))),
                    tags = emptyList(),
                ),
                profile,
                listOf(BlockResult(PerformedScore.Load(80.0), Division.RX)),
                "2026-01-12",
                1L,
            )
        val snatch = QuickJournal.records(listOf(maxLoad), null, null).getValue("snatch")
        assertEquals(80.0, snatch.maxLoadKg)
        assertEquals(80.0, snatch.bestOneRepMaxKg)
    }

    @Test fun workoutRowLoadsCountOnlyForJournalResults() {
        val journal =
            saved(
                wod("w", JournalWodFormat.FOR_TIME, row("thruster", "21", load = "60"), row("pull_up", "21"), result = "800"),
                wod(
                    "a",
                    JournalWodFormat.AMRAP,
                    row("wall_ball", "20", load = "9"),
                    row("row_cal", "10", JournalVolume.CALORIES),
                    durationMin = "10",
                    result = "4",
                ),
            )
        val records = QuickJournal.records(listOf(journal), null, null)
        assertEquals(setOf("thruster", "wall_ball"), records.keys)
        assertEquals(60.0, records.getValue("thruster").maxLoadKg)
        assertEquals(date, records.getValue("thruster").maxLoadDate)
        assertNull(records.getValue("thruster").bestOneRepMaxKg)
        val notJournal = journal.copy(id = "lib", workout = journal.workout.copy(id = "lib", tags = emptyList()))
        assertFalse(QuickJournal.isJournal(notJournal.workout))
        assertEquals(emptyMap<String, MovementPersonalRecord>(), QuickJournal.records(listOf(notJournal), null, null))
    }

    @Test fun resultIdAndJournalTag() {
        assertEquals("journal-2026-03-10", QuickJournal.resultId("2026-03-10"))
        assertFalse(QuickJournal.isJournal(LibraryWorkout("x", "x", "CUSTOM", blocks = emptyList(), tags = listOf("custom"))))
    }
}
