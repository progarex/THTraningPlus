package dev.trainingplus.feature.competition

import dev.trainingplus.core.domain.WorkoutClockConfig
import dev.trainingplus.core.domain.WorkoutClockMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitionClockTest {
    private val tabata = WorkoutClockConfig(WorkoutClockMode.TABATA, 20, 10, 8, 10)
    private val labels = listOf("Round", "Work", "Rest", "Done")

    @Test
    fun everyModeRoundTripsAndCorruptValuesAreRejected() {
        WorkoutClockMode.entries.forEach { mode ->
            val config = WorkoutClockConfig(mode, 45, 15, 4, 7)
            assertEquals(config, CompetitionClock.decode(CompetitionClock.encode(config)))
        }
        assertNull(CompetitionClock.decode(null))
        assertNull(CompetitionClock.decode("TABATA|20|10"))
        assertNull(CompetitionClock.decode("FUTURE|20|10|8|10"))
        assertNull(CompetitionClock.decode("TABATA|x|10|8|10"))
    }

    @Test
    fun countUpIsCappedAndIntervalModesCountDownTheWholeWorkout() {
        val up = WorkoutClockConfig(WorkoutClockMode.COUNT_UP, 600, 0, 1, 10)
        assertEquals(CompetitionTimerKind.COUNT_UP, CompetitionClock.timerKind(up))
        assertEquals(600_000, CompetitionClock.durationMillis(up))
        assertEquals(CompetitionTimerKind.COUNT_DOWN, CompetitionClock.timerKind(tabata))
        // 8 x 20 s work + 7 x 10 s rest; no rest after the final round.
        assertEquals(230_000, CompetitionClock.durationMillis(tabata))
        assertTrue(CompetitionClock.fitsRecording(tabata))
        assertFalse(CompetitionClock.fitsRecording(WorkoutClockConfig(WorkoutClockMode.EMOM, 5999, 0, 999, 0)))
    }

    @Test
    fun intervalOverlayShowsPhaseTimeLeftAndRound() {
        val work = CompetitionClock.overlay(tabata, ClockReading(ClockPhase.RUNNING, 5_000, 225_000), labels)
        assertEquals(15_000, work.first.displayMillis)
        assertEquals("Round 1/8 · Work", work.second)
        val rest = CompetitionClock.overlay(tabata, ClockReading(ClockPhase.RUNNING, 24_000, 206_000), labels)
        assertEquals(6_000, rest.first.displayMillis)
        assertEquals("Round 1/8 · Rest", rest.second)
        val done = CompetitionClock.overlay(tabata, ClockReading(ClockPhase.FINISHED, 230_000, 0), labels)
        assertEquals(0, done.first.displayMillis)
        assertTrue(done.second!!.endsWith("Done"))
    }

    @Test
    fun countdownAndSinglePhaseModesKeepTheFrameClockReading() {
        val countdown = ClockReading(ClockPhase.COUNTDOWN, 0, 4_000)
        assertEquals(countdown to null, CompetitionClock.overlay(tabata, countdown, labels))
        val up = WorkoutClockConfig(WorkoutClockMode.COUNT_UP, 600, 0, 1, 0)
        val running = ClockReading(ClockPhase.RUNNING, 12_000, 12_000)
        assertEquals(running to null, CompetitionClock.overlay(up, running, labels))
    }

    @Test
    fun phaseKeyChangesOnlyAtBoundaries() {
        assertEquals(CompetitionClock.phaseKey(tabata, 1_000), CompetitionClock.phaseKey(tabata, 19_000))
        assertNotEquals(CompetitionClock.phaseKey(tabata, 19_000), CompetitionClock.phaseKey(tabata, 21_000))
        assertNotEquals(CompetitionClock.phaseKey(tabata, 29_000), CompetitionClock.phaseKey(tabata, 31_000))
        assertNotEquals(CompetitionClock.phaseKey(tabata, 229_000), CompetitionClock.phaseKey(tabata, 231_000))
    }

    @Test
    fun countUpCapFinishesTheFrameClockAndLongPrepareIsAllowed() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_UP, 60_000)
        clock.onFrame(0, 0)
        clock.start(0, MAX_COUNTDOWN_MILLIS)
        assertEquals(ClockPhase.COUNTDOWN, clock.current(100_000_000_000).phase)
        assertEquals(ClockReading(ClockPhase.RUNNING, 30_000, 30_000), clock.current(150_000_000_000))
        assertEquals(ClockReading(ClockPhase.FINISHED, 60_000, 60_000), clock.current(300_000_000_000))
    }

    @Test
    fun attemptClockSetupSurvivesJournalRoundTrip() {
        val attempt =
            CompetitionAttempt(
                id = "uuid",
                athlete = "Ana",
                category = "RX",
                workout = CompetitionWorkoutSnapshot("w1", "Tabata", "", CompetitionTimerKind.COUNT_DOWN),
                timerKind = CompetitionTimerKind.COUNT_DOWN,
                timerDurationMillis = 230_000,
                quality = "1080p",
                audio = true,
                createdAtMillis = 1,
                state = AttemptState.PREPARING,
                clockSetup = CompetitionClock.encode(tabata),
            )
        val restored = decode(encode(attempt))
        assertEquals(attempt, restored)
        assertEquals(tabata, CompetitionClock.decode(restored.clockSetup))
        val legacy = org.json.JSONObject(encode(attempt)).apply { remove("clockSetup") }.toString()
        assertNull(decode(legacy).clockSetup)
    }
}
