package dev.trainingplus.feature.competition

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitionStartGateTest {
    @Test
    fun completedFieldsAndPermissionsStillWaitForFirstCameraFrame() {
        assertFalse(gate(cameraReady = false))
        assertTrue(gate(cameraReady = true))
    }

    @Test
    fun approvingBothPermissionsEnablesStartWithoutChangingCompletedFields() {
        assertFalse(gate(cameraGranted = false, microphoneGranted = false))
        assertFalse(gate(microphoneGranted = false))
        assertTrue(gate())
    }

    @Test
    fun silentRecordingOnlyBypassesMicrophonePermission() {
        assertTrue(gate(microphoneGranted = false, silent = true))
        assertFalse(gate(cameraGranted = false, microphoneGranted = false, silent = true))
    }

    @Test
    fun invalidTimerAndBlankRequiredFieldsRemainBlocked() {
        assertFalse(gate(timerValid = false))
        assertFalse(gate(workoutTitle = " "))
        assertFalse(gate(athlete = " "))
        assertTrue(gate(category = " "))
        assertTrue(gate(category = ""))
        assertFalse(gate(category = "x".repeat(81)))
        assertFalse(gate(athlete = "x".repeat(81)))
        assertFalse(gate(workoutTitle = "x".repeat(161)))
        assertTrue(gate(workoutTitle = "x".repeat(160), athlete = "x".repeat(80), category = "x".repeat(80)))
    }

    private fun gate(
        cameraReady: Boolean = true,
        cameraGranted: Boolean = true,
        microphoneGranted: Boolean = true,
        silent: Boolean = false,
        timerValid: Boolean = true,
        workoutTitle: String = "Workout",
        athlete: String = "Athlete",
        category: String = "RX",
    ): Boolean =
        canStartCompetitionRecording(
            cameraReady,
            cameraGranted,
            microphoneGranted,
            silent,
            timerValid,
            workoutTitle,
            athlete,
            category,
        )
}
