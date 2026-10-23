package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

// Role: Location Engineer.
class GpsEngineTest {
    private val run = GpsSportPolicy.forSport("free-run")

    private fun fix(
        seconds: Long,
        longitude: Double = 0.0,
        speed: Double? = null,
        accuracy: Float = 5f,
    ) = GpsFix(0.0, longitude, accuracy, seconds * 1_000_000_000, seconds * 1000, speed)

    @Test
    fun everyStateEventPairHasAnExplicitTransition() {
        val expected =
            mapOf(
                GpsState.ACTIVE to listOf("PAUSED", "ACTIVE", "AUTO_PAUSED", "ACTIVE", "FINISHED", "DISCARDED", "ACTIVE"),
                GpsState.PAUSED to listOf("PAUSED", "ACTIVE", "PAUSED", "PAUSED", "FINISHED", "DISCARDED", "PAUSED"),
                GpsState.AUTO_PAUSED to listOf("PAUSED", "ACTIVE", "AUTO_PAUSED", "ACTIVE", "FINISHED", "DISCARDED", "AUTO_PAUSED"),
                GpsState.FINISHED to List(7) { "FINISHED" },
                GpsState.DISCARDED to listOf("DISCARDED", "DISCARDED", "DISCARDED", "DISCARDED", "DISCARDED", "DISCARDED", "PAUSED"),
            )
        GpsState.entries.forEach { state ->
            GpsEvent.entries.forEachIndexed { index, event ->
                assertEquals(expected.getValue(state)[index], GpsStateMachine.transition(state, event).name, "$state / $event")
            }
        }
        GpsStateMachine.liveStates.forEach {
            assertEquals(it, GpsStateMachine.transition(GpsState.DISCARDED, GpsEvent.UNDO_DISCARD, it))
        }
        assertEquals(GpsState.DISCARDED, GpsStateMachine.transition(GpsState.DISCARDED, GpsEvent.UNDO_DISCARD, GpsState.FINISHED))
    }

    @Test
    fun normalStartAndRestartBeginWithAnchorsNeverARouteBridge() {
        val beforeReboot = fix(900, 0.0)
        val afterReboot = fix(2, 1.0)
        assertNull(GpsFilter.accept(afterReboot, beforeReboot, afterReboot.elapsedNanos, run))
        val recovered = requireNotNull(GpsFilter.accept(afterReboot, null, afterReboot.elapsedNanos, run))
        assertTrue(recovered.startsSegment)
        assertEquals(0.0, recovered.distanceM)
        assertEquals(0, recovered.movingMs)
        assertEquals(0, GpsPausePolicy.recoveryDelta(GpsState.ACTIVE, 1000, 90_000))
        assertEquals(89_000, GpsPausePolicy.recoveryDelta(GpsState.PAUSED, 1000, 90_000))
        assertEquals(89_000, GpsPausePolicy.recoveryDelta(GpsState.AUTO_PAUSED, 1000, 90_000))
        assertEquals(0, GpsPausePolicy.recoveryDelta(GpsState.PAUSED, null, 90_000))
    }

    @Test
    fun qualityFreshnessOutOfOrderAndSpeedAreGuarded() {
        val first = fix(10)
        assertNull(GpsFilter.accept(first.copy(latitude = 91.0), null, first.elapsedNanos, run))
        assertNull(GpsFilter.accept(first.copy(accuracyM = Float.NaN), null, first.elapsedNanos, run))
        assertNull(GpsFilter.accept(first.copy(accuracyM = 21f), null, first.elapsedNanos, run))
        assertNotNull(GpsFilter.accept(first.copy(accuracyM = 50f), null, first.elapsedNanos, run, startAnyway = true))
        assertNull(GpsFilter.accept(first.copy(accuracyM = 51f), null, first.elapsedNanos, run, startAnyway = true))
        assertNull(GpsFilter.accept(first, null, first.elapsedNanos + 10_000_000_001, run))
        assertNull(GpsFilter.accept(first, null, first.elapsedNanos - 1, run))
        assertNull(GpsFilter.accept(first, first, first.elapsedNanos, run))
        assertNull(GpsFilter.accept(fix(11, 1.0), first, 11_000_000_000, run))
        assertNull(GpsFilter.accept(fix(11, speed = 16.0), first, 11_000_000_000, run))
        assertNull(GpsFilter.accept(fix(11, speed = Double.NaN), first, 11_000_000_000, run))
    }

    @Test
    fun driftDoesNotAccumulateButMeasuredMovementAndProviderGapsDoNotBridge() {
        val first = fix(10)
        val drift = requireNotNull(GpsFilter.accept(fix(11, 0.000004, 0.0), first, 11_000_000_000, run))
        assertEquals(0.0, drift.distanceM)
        assertEquals(0, drift.movingMs)
        val moving = requireNotNull(GpsFilter.accept(fix(12, 0.00005, 3.0), first, 12_000_000_000, run))
        assertEquals(5.56, moving.distanceM, 0.02)
        assertEquals(2000, moving.movingMs)
        // Low-speed walking still records credible 1 m steps with sensor speed.
        assertTrue(requireNotNull(GpsFilter.accept(fix(11, 0.000009, 1.0), first, 11_000_000_000, run)).distanceM > 0)
        val gap = requireNotNull(GpsFilter.accept(fix(26, 0.01), first, 26_000_000_000, run))
        assertTrue(gap.startsSegment)
        assertEquals(0.0, gap.distanceM)
        assertEquals(0, gap.movingMs)
    }

    @Test
    fun optInAutoPauseHasSportSpecificDwellAndHysteresisNotManualPause() {
        listOf("free-run", "hike", "bike", "walk", "trail-run").forEach { sport ->
            val policy = GpsSportPolicy.forSport(sport)
            val detector = GpsAutoPause()
            assertNull(detector.event(GpsState.ACTIVE, 0.0, 0, policy, false))
            assertNull(detector.event(GpsState.ACTIVE, 0.0, 100_000, policy, false))
            assertNull(detector.event(GpsState.ACTIVE, 0.0, 0, policy, true))
            assertNull(detector.event(GpsState.ACTIVE, 0.0, policy.dwellMs - 1, policy, true))
            assertEquals(GpsEvent.AUTO_PAUSE, detector.event(GpsState.ACTIVE, 0.0, policy.dwellMs, policy, true), sport)
            assertNull(detector.event(GpsState.AUTO_PAUSED, policy.stationarySpeedMps, 20_000, policy, true))
            assertEquals(GpsEvent.AUTO_RESUME, detector.event(GpsState.AUTO_PAUSED, policy.resumeSpeedMps, 21_000, policy, true))
            assertNull(detector.event(GpsState.PAUSED, policy.resumeSpeedMps, 22_000, policy, true))
        }
        assertEquals(2_000, GpsSportPolicy.forSport("bike").intervalMs)
        assertEquals(1_000, GpsSportPolicy.forSport("hike").intervalMs)
    }

    @Test
    fun uncertainSpeedAndMovementResetTheDwell() {
        val detector = GpsAutoPause()
        assertNull(detector.event(GpsState.ACTIVE, 0.0, 0, run, true))
        assertNull(detector.event(GpsState.ACTIVE, null, 9_000, run, true))
        assertNull(detector.event(GpsState.ACTIVE, 0.0, 10_000, run, true))
        assertNull(detector.event(GpsState.ACTIVE, 2.0, 19_000, run, true))
        assertNull(detector.event(GpsState.ACTIVE, 0.0, 20_000, run, true))
        assertEquals(GpsEvent.AUTO_PAUSE, detector.event(GpsState.ACTIVE, 0.0, 30_000, run, true))
    }

    @Test
    fun longPauseFinishesAtOriginalPauseNotAtWorkerDeliveryTime() {
        assertFalse(GpsPausePolicy.shouldFinish(null, Long.MAX_VALUE))
        assertFalse(GpsPausePolicy.shouldFinish(1000, 1000 + GpsPausePolicy.FINISH_MS - 1))
        assertTrue(GpsPausePolicy.shouldFinish(1000, 1000 + GpsPausePolicy.FINISH_MS))
        assertEquals(30_000, GpsPausePolicy.elapsedAtPause(60_000, 90_000, 60_000))
        assertEquals(60_000, GpsPausePolicy.elapsedAtPause(60_000, null, 60_000))
        assertEquals(0, GpsPausePolicy.elapsedAtPause(1000, 90_000, 60_000))
        assertEquals(0, GpsPausePolicy.recoveryDelta(GpsState.PAUSED, 2000, 1000))
        assertEquals(10_000, GpsPausePolicy.UNDO_MS)
    }
}
