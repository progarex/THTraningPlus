package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TrackingRulesTest {
    @Test
    fun distanceAndFixQualityUseMetresAndMonotonicAge() {
        assertEquals(111.19, TrackingRules.distance(0.0, 0.0, 0.001, 0.0), 0.1)
        assertEquals(0.0, TrackingRules.distance(45.0, 2.0, 45.0, 2.0))
        assertTrue(TrackingRules.accepted(0.0, 0.0, 5f, 10, 20))
        assertFalse(TrackingRules.accepted(91.0, 0.0, 5f, 10, 20))
        assertFalse(TrackingRules.accepted(0.0, Double.NaN, 5f, 10, 20))
        assertFalse(TrackingRules.accepted(0.0, 0.0, 51f, 10, 20))
        assertFalse(TrackingRules.accepted(0.0, 0.0, 5f, 20, 10))
        assertFalse(TrackingRules.accepted(0.0, 0.0, 5f, 10, 30_000_000_011))
    }

    @Test
    fun liveActivitiesAreGpsCapableAndDoNotLabelCyclingAsRunning() {
        assertEquals(5, TrackingRules.activities.size)
        assertTrue(TrackingRules.activities.all { it.supportsGps })
        assertEquals("outdoor-bike", TrackingRules.activities.first { it.id == "live-bike" }.blocks.single().items.single().movement)
    }

    @Test
    fun customValidationEnforcesMatrixAndUsableRoundPrescriptions() {
        val block = WorkoutBlock(WorkoutFormat.AMRAP, ScoreType.ROUNDS_REPS, listOf(Prescription("squat", reps = 10)), durationSec = 600)
        val workout = LibraryWorkout("custom-test", "Test", "CUSTOM", blocks = listOf(block), tags = emptyList(), gpsTracking = true)
        TrackingRules.validateCustom(workout, setOf("squat"))
        assertThrows(IllegalArgumentException::class.java) {
            TrackingRules.validateCustom(workout.copy(blocks = listOf(block.copy(scoreType = ScoreType.LOAD))), setOf("squat"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrackingRules.validateCustom(workout.copy(blocks = listOf(block.copy(items = listOf(Prescription("squat"))))), setOf("squat"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            TrackingRules.validateCustom(workout.copy(blocks = listOf(block.copy(durationSec = null))), setOf("squat"))
        }
    }

    @Test
    fun prefillUsesMeasuredDistanceAndTimeButNeverInventsBlockSplits() {
        val workout = TrackingRules.activities.first()
        val input = TrackingRules.prefill(workout, 272000, 1200.5).single()
        assertEquals("1200.5", input.primary)
        assertEquals("432", input.secondary)
        assertEquals("", TrackingRules.prefill(workout, 272000, 0.0).single().primary)
        val multiple = workout.copy(blocks = workout.blocks + workout.blocks)
        assertTrue(TrackingRules.prefill(multiple, 272000, 1200.5).all { it.primary.isBlank() && it.secondary.isBlank() })
    }
}
