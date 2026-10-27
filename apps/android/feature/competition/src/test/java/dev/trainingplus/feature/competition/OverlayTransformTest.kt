package dev.trainingplus.feature.competition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayTransformTest {
    @Test
    fun allFourRotationsKeepOverlayInsideCroppedBufferAndUpright() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val transform = OverlayTransform.forCrop(100f, 50f, 1920f, 1080f, rotation)
            val width = if (rotation % 180 == 0) 1920f else 1080f
            val height = if (rotation % 180 == 0) 1080f else 1920f
            for ((x, y) in listOf(0f to 0f, width to 0f, 0f to height, width to height, 40f to 80f)) {
                val (bx, by) = transform.point(x, y)
                assertTrue(bx in 100f..2020f)
                assertTrue(by in 50f..1130f)
                val localX = bx - 100
                val localY = by - 50
                val rotated =
                    when (rotation) {
                        0 -> localX to localY
                        90 -> (1080 - localY) to localX
                        180 -> (1920 - localX) to (1080 - localY)
                        else -> localY to (1920 - localX)
                    }
                assertEquals(x, rotated.first, 0.001f)
                assertEquals(y, rotated.second, 0.001f)
            }
        }
    }

    @Test(expected = IllegalStateException::class)
    fun invalidRotationIsNotSilentlyApproximated() {
        OverlayTransform.forCrop(0f, 0f, 1920f, 1080f, 45)
    }

    @Test
    fun terminalAttemptsCannotBecomeActiveAgain() {
        for (terminal in listOf(AttemptState.SAVED, AttemptState.ERROR, AttemptState.INTERRUPTED)) {
            for (state in AttemptState.entries) assertFalse(AttemptTransitions.canMove(terminal, state))
        }
        assertTrue(AttemptTransitions.canMove(AttemptState.PREPARING, AttemptState.RECORDING))
        assertTrue(AttemptTransitions.canMove(AttemptState.RECORDING, AttemptState.FINALIZING))
        assertTrue(AttemptTransitions.canMove(AttemptState.FINALIZING, AttemptState.SAVED))
        assertFalse(AttemptTransitions.canMove(AttemptState.RECORDING, AttemptState.SAVED))
    }

    @Test
    fun timerFormattingIncludesHoursWithoutDependingOnLocale() {
        assertEquals("01:00:00.0", timerText(MAX_RECORDING_MILLIS))
        assertEquals("00:00:00.1", timerText(100))
    }

    @Test
    fun activeRecorderLeaseRejectsReentryAndOnlyOwnerCanReleaseIt() {
        RecorderLease.acquire("first")
        try {
            assertTrue(RecorderLease.isActive("first"))
            RecorderLease.release("other")
            var rejected = false
            try {
                RecorderLease.acquire("second")
            } catch (_: IllegalStateException) {
                rejected = true
            }
            assertTrue(rejected)
            var deletionRejected = false
            var deletionExecuted = false
            try {
                RecorderLease.whenIdle { deletionExecuted = true }
            } catch (_: IllegalStateException) {
                deletionRejected = true
            }
            assertTrue(deletionRejected)
            assertFalse(deletionExecuted)
        } finally {
            RecorderLease.release("first")
        }
        RecorderLease.acquire("second")
        RecorderLease.release("second")
        assertFalse(RecorderLease.isActive("second"))
        assertEquals(42, RecorderLease.whenIdle { 42 })
    }
}
