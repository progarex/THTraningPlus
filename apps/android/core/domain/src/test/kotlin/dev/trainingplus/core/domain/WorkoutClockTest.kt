package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class WorkoutClockTest {
    @Test fun preparationHasExactBoundariesAndSupportsZero() {
        val config = WorkoutClock.preset(WorkoutClockMode.COUNT_DOWN)
        assertEquals(10L, WorkoutClock.frame(config, 0).displaySeconds)
        assertEquals(1L, WorkoutClock.frame(config, 9999).displaySeconds)
        assertEquals(WorkoutClockPhase.WORK, WorkoutClock.frame(config, 10000).phase)
        assertEquals(600L, WorkoutClock.frame(config, 10000).displaySeconds)
        assertEquals(WorkoutClockPhase.WORK, WorkoutClock.frame(config.copy(prepareSeconds = 0), 0).phase)
        assertEquals(120L, WorkoutClock.frame(config.copy(prepareSeconds = 120), 0).displaySeconds)
    }

    @Test fun countUpAndCountDownFinishExactlyAtTarget() {
        for (mode in listOf(WorkoutClockMode.COUNT_UP, WorkoutClockMode.COUNT_DOWN)) {
            val config = WorkoutClockConfig(mode, 60, prepareSeconds = 0)
            assertEquals(if (mode == WorkoutClockMode.COUNT_UP) 0 else 60, WorkoutClock.frame(config, 0).displaySeconds.toInt())
            assertEquals(if (mode == WorkoutClockMode.COUNT_UP) 59 else 1, WorkoutClock.frame(config, 59999).displaySeconds.toInt())
            assertEquals(WorkoutClockPhase.FINISHED, WorkoutClock.frame(config, 60000).phase)
            assertEquals(WorkoutClockPhase.FINISHED, WorkoutClock.frame(config, Long.MAX_VALUE).phase)
        }
    }

    @Test fun tabataHasEightWorkPhasesAndNoTrailingRest() {
        val config = WorkoutClock.preset(WorkoutClockMode.TABATA).copy(prepareSeconds = 0)
        assertEquals(230000L, config.totalMs)
        for (round in 1..8) {
            val start = (round - 1) * 30000L
            val frame = WorkoutClock.frame(config, start)
            assertEquals(round, frame.round)
            assertEquals(WorkoutClockPhase.WORK, frame.phase)
            assertEquals(20L, frame.displaySeconds)
            if (round < 8) {
                assertEquals(WorkoutClockPhase.REST, WorkoutClock.frame(config, start + 20000).phase)
                assertEquals(10L, WorkoutClock.frame(config, start + 20000).displaySeconds)
            }
        }
        assertEquals(WorkoutClockPhase.FINISHED, WorkoutClock.frame(config, 230000).phase)
    }

    @Test fun delayedFramesSkipDirectlyToCorrectRoundWithoutDrift() {
        val config = WorkoutClockConfig(WorkoutClockMode.INTERVALS, 40, 20, 5, 10)
        val frame = WorkoutClock.frame(config, 195250)
        assertEquals(4, frame.round)
        assertEquals(WorkoutClockPhase.WORK, frame.phase)
        assertEquals(35L, frame.displaySeconds)
        assertEquals(0.13125f, frame.progress)
        assertEquals(WorkoutClockPhase.REST, WorkoutClock.frame(config, 230000).phase)
    }

    @Test fun emomAndZeroRestIntervalsSwitchDirectlyToNextRound() {
        for (mode in listOf(WorkoutClockMode.EMOM, WorkoutClockMode.INTERVALS)) {
            val config = WorkoutClockConfig(mode, 60, rounds = 3, prepareSeconds = 0)
            assertEquals(2, WorkoutClock.frame(config, 60000).round)
            assertEquals(60L, WorkoutClock.frame(config, 60000).displaySeconds)
            assertEquals(WorkoutClockPhase.FINISHED, WorkoutClock.frame(config, 180000).phase)
        }
        assertEquals(20000L, WorkoutClockConfig(WorkoutClockMode.TABATA, 20, 10, 1, 0).totalMs)
    }

    @Test fun invalidInputsAreRejectedAndMaximumDurationsDoNotOverflow() {
        val config = WorkoutClockConfig(WorkoutClockMode.INTERVALS, 5999, 5999, 999, 120)
        assertEquals(11980123000L, config.totalMs)
        assertThrows(IllegalArgumentException::class.java) { config.copy(workSeconds = 0) }
        assertThrows(IllegalArgumentException::class.java) { config.copy(restSeconds = -1) }
        assertThrows(IllegalArgumentException::class.java) { config.copy(rounds = 1000) }
        assertThrows(IllegalArgumentException::class.java) { config.copy(prepareSeconds = 121) }
        assertThrows(IllegalArgumentException::class.java) { WorkoutClock.frame(config, -1) }
    }
}
