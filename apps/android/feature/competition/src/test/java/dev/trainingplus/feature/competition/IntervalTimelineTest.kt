package dev.trainingplus.feature.competition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntervalTimelineTest {
    @Test
    fun tabataWorkRestAndFinalBoundaryAreFrameElapsedDriven() {
        val timeline = IntervalTimeline(20_000, 10_000, 8)
        assertEquals(240_000, timeline.durationMillis)
        assertEquals(IntervalReading(1, 8, IntervalPhase.WORK), timeline.at(0))
        assertEquals(IntervalReading(1, 8, IntervalPhase.WORK), timeline.at(19_999))
        assertEquals(IntervalReading(1, 8, IntervalPhase.REST), timeline.at(20_000))
        assertEquals(IntervalReading(2, 8, IntervalPhase.WORK), timeline.at(30_000))
        assertEquals(IntervalReading(8, 8, IntervalPhase.REST), timeline.at(239_999))
        assertEquals(IntervalReading(8, 8, IntervalPhase.COMPLETE), timeline.at(240_000))
        assertEquals(timeline.at(240_000), timeline.at(Long.MAX_VALUE))
    }

    @Test
    fun continuousEmomRoundsNeedNoInventedRest() {
        val timeline = IntervalTimeline(60_000, 0, 10)
        assertEquals(IntervalReading(1, 10, IntervalPhase.WORK), timeline.at(-1))
        assertEquals(IntervalReading(2, 10, IntervalPhase.WORK), timeline.at(60_000))
        assertEquals(IntervalReading(10, 10, IntervalPhase.COMPLETE), timeline.at(600_000))
    }

    @Test
    fun absentIntervalFieldsDoNotInventPhases() {
        assertNull(IntervalTimeline.from(CompetitionWorkoutSnapshot("id", "Title", "Summary")))
    }

    @Test(expected = IllegalArgumentException::class)
    fun incompleteIntervalMetadataIsRejected() {
        IntervalTimeline.from(CompetitionWorkoutSnapshot("id", "Title", "Summary", intervalMillis = 20_000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeRestIsRejected() {
        IntervalTimeline(20_000, -1, 8)
    }

    @Test(expected = IllegalArgumentException::class)
    fun zeroWorkIsRejected() {
        IntervalTimeline(0, 10_000, 8)
    }

    @Test(expected = IllegalArgumentException::class)
    fun timelineCannotExceedRecordingLimit() {
        IntervalTimeline(60_000, 0, 61)
    }

    @Test
    fun intervalAndOpaquePayloadRoundTripTogether() {
        val snapshot =
            CompetitionWorkoutSnapshot(
                "w1",
                "Tabata",
                "Movement summary",
                payload = """{"original":"workout"}""",
                intervalMillis = 20_000,
                restMillis = 10_000,
                rounds = 8,
            )
        val attempt =
            CompetitionAttempt(
                "a1", "Athlete", "RX", snapshot, CompetitionTimerKind.COUNT_UP,
                null, "1080p", true, 0, AttemptState.PREPARING,
            )
        val restored = decode(encode(attempt))
        assertEquals(snapshot, restored.workout)
        assertEquals(IntervalTimeline(20_000, 10_000, 8), IntervalTimeline.from(restored.workout))
    }
}
