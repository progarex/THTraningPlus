package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// Role: Location Engineer.
class GpsInterruptedCommandsTest {
    @Test
    fun interruptedRunningAndAutoPausedCanBeManuallyPausedWithoutARecordingClock() {
        listOf(GpsState.ACTIVE, GpsState.AUTO_PAUSED).forEach { state ->
            assertEquals(
                GpsInterruptedTransition(GpsState.PAUSED, 100_000, null),
                GpsInterruptedCommands.apply(state, GpsEvent.PAUSE, 100_000, pausedAt = 10),
            )
        }
        assertEquals(
            GpsInterruptedTransition(GpsState.PAUSED, 10, null),
            GpsInterruptedCommands.apply(GpsState.PAUSED, GpsEvent.PAUSE, 100_000, pausedAt = 10),
        )
    }

    @Test
    fun allLiveInterruptedStatesCanFinishAndDiscardWithoutLocationPermission() {
        GpsStateMachine.liveStates.forEach { state ->
            assertEquals(
                GpsInterruptedTransition(GpsState.FINISHED, null, 100_000),
                GpsInterruptedCommands.apply(state, GpsEvent.FINISH, 100_000),
            )
            assertEquals(
                GpsInterruptedTransition(GpsState.DISCARDED, 10, null),
                GpsInterruptedCommands.apply(state, GpsEvent.DISCARD, 100_000, pausedAt = 10),
            )
        }
    }

    @Test
    fun offlineUndoIsAlwaysManualPauseAndCannotRestartLocationOrExtendTheDeadline() {
        assertEquals(
            GpsInterruptedTransition(GpsState.PAUSED, 109_999, null),
            GpsInterruptedCommands.apply(GpsState.DISCARDED, GpsEvent.UNDO_DISCARD, 109_999, undoUntil = 110_000),
        )
        assertNull(GpsInterruptedCommands.apply(GpsState.DISCARDED, GpsEvent.UNDO_DISCARD, 110_000, undoUntil = 110_000))
        assertNull(GpsInterruptedCommands.apply(GpsState.DISCARDED, GpsEvent.UNDO_DISCARD, 100_000))
        assertNull(GpsInterruptedCommands.apply(GpsState.ACTIVE, GpsEvent.RESUME, 100_000))
        assertNull(GpsInterruptedCommands.apply(GpsState.PAUSED, GpsEvent.AUTO_RESUME, 100_000))
    }

    @Test
    fun terminalStatesCannotBeOverwrittenOrResurrectedThroughNonUndoCommands() {
        listOf(GpsState.FINISHED, GpsState.DISCARDED).forEach { state ->
            listOf(GpsEvent.PAUSE, GpsEvent.FINISH, GpsEvent.DISCARD).forEach {
                assertNull(GpsInterruptedCommands.apply(state, it, 100_000))
            }
        }
        assertNull(GpsInterruptedCommands.apply(GpsState.FINISHED, GpsEvent.UNDO_DISCARD, 100_000, undoUntil = 110_000))
    }
}
