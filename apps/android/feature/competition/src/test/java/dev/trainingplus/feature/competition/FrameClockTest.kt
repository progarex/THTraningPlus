package dev.trainingplus.feature.competition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameClockTest {
    @Test
    fun pauseFreezesCountdownAndResumeExcludesPausedTime() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        clock.onFrame(0, 0)
        clock.start(0, 10000)
        clock.pause(3_000_000_000)
        assertEquals(7000, clock.current(20_000_000_000).displayMillis)
        clock.resume(23_000_000_000)
        assertEquals(ClockPhase.COUNTDOWN, clock.current(29_000_000_000).phase)
        assertEquals(ClockReading(ClockPhase.RUNNING, 2000, 2000), clock.current(32_000_000_000))
        clock.pause(33_000_000_000)
        assertEquals(3000, clock.current(50_000_000_000).elapsedMillis)
        clock.resume(53_000_000_000)
        assertEquals(4000, clock.current(54_000_000_000).elapsedMillis)
    }

    @Test
    fun stopWhilePausedFreezesAtPauseRatherThanIncludingGap() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_DOWN, 60000)
        clock.onFrame(0, 0)
        clock.start(0, 0)
        clock.pause(2_000_000_000)
        clock.finish(20_000_000_000)
        assertEquals(ClockReading(ClockPhase.FINISHED, 2000, 58000), clock.current(30_000_000_000))
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        clock.start(40_000_000_000, 0)
        assertEquals(1000, clock.current(41_000_000_000).elapsedMillis)
    }

    @Test
    fun arbitraryCameraTimebaseAndDelayedUiDoNotChangeFrameElapsedTime() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        clock.onFrame(9_000_000_000, 100_000_000_000)
        clock.start(101_000_000_000, 0)
        assertEquals(ClockPhase.READY, clock.onFrame(9_500_000_000, 105_000_000_000).phase)
    }

    @Test
    fun framesAdvanceIndependentlyOfArrivalLatency() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        clock.onFrame(9_000_000_000, 100_000_000_000)
        clock.start(101_000_000_000, 0)
        assertEquals(500, clock.onFrame(10_500_000_000, 110_000_000_000).elapsedMillis)
        assertEquals(533, clock.onFrame(10_533_000_000, 120_000_000_000).elapsedMillis)
        assertEquals(533, clock.onFrame(10_510_000_000, 130_000_000_000).elapsedMillis)
    }

    @Test
    fun countdownAndRecordingAreSeparate() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        assertEquals(ClockPhase.READY, clock.onFrame(0, 100_000_000_000).phase)
        clock.start(101_000_000_000, 10_000)
        assertEquals(ClockReading(ClockPhase.COUNTDOWN, 0, 10_000), clock.onFrame(1_000_000_000, 101_000_000_000))
        assertEquals(ClockReading(ClockPhase.RUNNING, 0, 0), clock.onFrame(11_000_000_000, 111_000_000_000))
        assertEquals(25_000, clock.onFrame(36_000_000_000, 136_000_000_000).elapsedMillis)
        clock.finish(137_000_000_000)
        assertEquals(26_000, clock.onFrame(50_000_000_000, 150_000_000_000).elapsedMillis)
    }

    @Test
    fun oneHourCountdownClampsAtZeroAndNeverGoesNegative() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_DOWN, MAX_RECORDING_MILLIS)
        clock.onFrame(0, 0)
        clock.start(0, 0)
        val last = clock.onFrame(3_600_000_000_000, 3_600_000_000_000)
        assertEquals(ClockPhase.FINISHED, last.phase)
        assertEquals(MAX_RECORDING_MILLIS, last.elapsedMillis)
        assertEquals(0, last.displayMillis)
        assertEquals(last, clock.onFrame(4_000_000_000_000, 4_000_000_000_000))
    }

    @Test
    fun finishDuringCountdownDoesNotInventElapsedScore() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        clock.onFrame(0, 0)
        clock.start(0, 10_000)
        clock.finish(5_000_000_000)
        assertEquals(ClockReading(ClockPhase.FINISHED, 0, 0), clock.onFrame(20_000_000_000, 20_000_000_000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownTimerRequiresExplicitChoice() {
        FrameClock().reset(CompetitionTimerKind.UNKNOWN, null)
    }

    @Test(expected = IllegalArgumentException::class)
    fun countDownRequiresValidDuration() {
        FrameClock().reset(CompetitionTimerKind.COUNT_DOWN, 0)
    }

    @Test(expected = IllegalStateException::class)
    fun workoutCannotStartWithoutCameraAnchor() {
        FrameClock().start(0, 0)
    }

    @Test(expected = IllegalStateException::class)
    fun workoutCannotRestartInsideAnAttempt() {
        val clock = FrameClock()
        clock.onFrame(0, 0)
        clock.start(0, 0)
        clock.start(1, 0)
    }

    @Test
    fun resetPreservesCameraAnchorButClearsPreviousAttempt() {
        val clock = FrameClock()
        assertFalse(clock.hasFrame())
        clock.onFrame(0, 0)
        assertTrue(clock.hasFrame())
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        clock.start(0, 0)
        clock.finish(1_000_000_000)
        clock.reset(CompetitionTimerKind.COUNT_DOWN, 60_000)
        assertEquals(ClockPhase.READY, clock.current(2_000_000_000).phase)
        clock.start(2_000_000_000, 0)
        assertEquals(59_000, clock.onFrame(3_000_000_000, 3_000_000_000).displayMillis)
    }

    @Test
    fun simulatedSixtyMinutesOfFrameDeltasDoNotAccumulateMillisecondRoundingDrift() {
        val clock = FrameClock()
        clock.reset(CompetitionTimerKind.COUNT_UP, null)
        clock.onFrame(0, 1_000_000_000)
        clock.start(1_000_000_000, 0)
        for (frame in 1L..108_000L) {
            val cameraNanos = frame * 33_333_333L
            val arrival = cameraNanos + 1_000_000_000 + (frame % 10) * 1_000_000
            assertEquals(cameraNanos / 1_000_000, clock.onFrame(cameraNanos, arrival).elapsedMillis)
        }
    }
}
