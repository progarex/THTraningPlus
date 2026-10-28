package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.HealthConnectSource
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RunningEffortsTest {
    private fun imported(
        metres: Double,
        seconds: Long,
        intervals: List<TimedRunDistance> = emptyList(),
    ) = TrainingResult(
        "imported",
        TrackingRules.activities.first { it.id == "live-free-run" },
        LocalProfile("Runner"),
        listOf(BlockResult(PerformedScore.DistanceTime(metres, seconds), Division.RX)),
        "2026-10-28",
        1,
        healthConnect =
            HealthConnectSource(
                "source",
                "garmin",
                "Garmin",
                56,
                runningEfforts = RunningEfforts.fromIntervals(intervals, metres),
            ),
    )

    @Test
    fun twelveKilometreImportUpdatesOneFiveTenKilometresAndLongest() {
        var time = 0L
        val intervals =
            (0 until 12).map { km ->
                val start = time
                time += if (km < 2) 600_000 else 240_000
                TimedRunDistance(start, time, 1000.0)
            }
        val run = imported(12000.0, 3600, intervals)
        val previous =
            run.copy(
                id = "previous",
                date = "2026-10-27",
                healthConnect = null,
                blocks = listOf(BlockResult(PerformedScore.DistanceTime(5000.0, 1400), Division.RX)),
            )
        val bests = PersonalBests.compute(listOf(previous, run))
        assertEquals(240L, bests.single { it.group == "1k" }.seconds)
        assertEquals(1200L, bests.single { it.group == "5k" }.seconds)
        assertEquals(2400L, bests.single { it.group == "10k" }.seconds)
        assertEquals(12000.0, bests.single { it.group == PersonalBests.LONGEST }.metres)
        bests.forEach {
            assertEquals("imported", it.resultId)
            assertEquals("Garmin", it.sourceName)
            if (it.group != "mile") assertFalse(it.estimated)
        }
        assertEquals(2, bests.single { it.group == "5k" }.attempts)
        assertTrue(PersonalBests.compute(listOf(previous)).none { it.group == "10k" })
    }

    @Test
    fun wholeRunTotalsCannotInventShorterDistanceRecords() {
        val run = imported(12000.0, 3600, listOf(TimedRunDistance(0, 3_600_000, 12000.0)))
        assertTrue(run.healthConnect!!.runningEfforts.isEmpty())
        assertEquals(listOf(PersonalBests.LONGEST), PersonalBests.compute(listOf(run)).map { it.group })
        val five = PersonalBests.compute(listOf(imported(5000.0, 1500)))
        assertEquals(1500L, five.single { it.group == "5k" }.seconds)
        assertTrue(five.none { it.group == "1k" })
    }

    @Test
    fun interpolatedBoundariesAreLabelledButMeasuredLapBoundariesAreNot() {
        val intervals = (0 until 30).map { TimedRunDistance(it * 100_000L, (it + 1) * 100_000L, 400.0) }
        val bests = PersonalBests.compute(listOf(imported(12000.0, 3000, intervals)))
        assertEquals(250L, bests.single { it.group == "1k" }.seconds)
        assertTrue(bests.single { it.group == "1k" }.estimated)
        assertTrue(bests.single { it.group == "5k" }.estimated)
        assertEquals(2500L, bests.single { it.group == "10k" }.seconds)
        assertFalse(bests.single { it.group == "10k" }.estimated)
    }

    @Test
    fun coarseMeasuredLapCountsOnlyItsActualDistance() {
        val efforts = RunningEfforts.fromIntervals(listOf(TimedRunDistance(0, 1_500_000, 5000.0)), 12000.0)
        assertEquals(listOf("5k"), efforts.map { it.targetId })
        assertFalse(efforts.single().estimated)
    }

    @Test
    fun missingIntervalsAreNotBridgedAndElapsedPausesAreNotRemoved() {
        val gap = listOf(TimedRunDistance(0, 100_000, 500.0), TimedRunDistance(200_000, 300_000, 500.0))
        assertTrue(RunningEfforts.fromIntervals(gap, 1000.0).isEmpty())
        val withPause = listOf(gap.first(), TimedRunDistance(100_000, 200_000, 0.0), gap.last())
        assertEquals(300L, RunningEfforts.fromIntervals(withPause, 1000.0).single().seconds)
    }

    @Test
    fun overlapsAreNotAddedTogetherAndIdenticalRecordsAreDeduplicated() {
        val first = TimedRunDistance(0, 240_000, 1000.0)
        assertEquals(240L, RunningEfforts.fromIntervals(listOf(first, first), 1000.0).single().seconds)
        assertTrue(
            RunningEfforts.fromIntervals(
                listOf(first, TimedRunDistance(0, 480_000, 2000.0), TimedRunDistance(240_000, 480_000, 1000.0)),
                2000.0,
            ).isEmpty(),
        )
    }

    @Test
    fun fastestWindowMayEndBetweenSamplesRatherThanAtASample() {
        val points = listOf(RunPoint(0.0, 0), RunPoint(1000.0, 600_000), RunPoint(2000.0, 800_000), RunPoint(3000.0, 1_300_000))
        assertEquals(450L, PersonalBests.bestEffortSeconds(points, 1500.0))
        assertTrue(RunningEfforts.best(points, 1500.0)!!.estimated)
    }

    @Test
    fun invalidSourceSamplesFailExplicitly() {
        assertThrows(IllegalArgumentException::class.java) {
            RunningEfforts.fromIntervals(listOf(TimedRunDistance(10, 5, 1000.0)), 1000.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RunningEfforts.fromIntervals(listOf(TimedRunDistance(0, 10, Double.NaN)), 1000.0)
        }
    }
}
