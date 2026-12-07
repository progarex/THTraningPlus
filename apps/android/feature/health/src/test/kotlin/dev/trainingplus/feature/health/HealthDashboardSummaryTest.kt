package dev.trainingplus.feature.health

import dev.trainingplus.core.database.HealthActivityRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

class HealthDashboardSummaryTest {
    private val now = Instant.parse("2026-12-04T12:00:00Z")

    private fun window(days: Int = 7) =
        HealthSummaryWindow.create(days, now, ZoneId.of("UTC"), now.minusSeconds(90L * 86400).toEpochMilli())

    @Test
    fun localCalendarWindowsRespectDaylightSavingAndAccessibleHistory() {
        val selected =
            HealthSummaryWindow.create(
                7,
                Instant.parse("2026-03-09T12:00:00Z"),
                ZoneId.of("America/New_York"),
                null,
            )
        assertEquals(Instant.parse("2026-03-09T04:00:00Z"), selected.todayStart)
        assertEquals(143L, Duration.between(selected.periodStart, selected.todayStart).toHours())
        val limited = HealthSummaryWindow.create(90, now, ZoneId.of("UTC"), null)
        assertTrue(limited.partialCoverage)
        assertEquals(now.minusSeconds(30L * 86400), limited.readStart)
        assertFalse(limited.todayPartialCoverage)
    }

    @Test
    fun todayAndPeriodStepsAreSeparateAndMissingIsNotZero() =
        runBlocking {
            val selected = window()
            val summary =
                healthDashboardSummary(
                    7,
                    selected,
                    true,
                    true,
                    readSteps = { start, _ -> if (start == selected.todayReadStart) 0 else 13600 },
                    readWorkoutHeartRate = { null },
                )
            assertEquals(0L, summary.todaySteps)
            assertEquals(13600L, summary.periodSteps)
            assertNull(summary.workoutAverageHeartRate)
            assertNull(summary.error)
        }

    @Test
    fun deniedTypesNeverInvokeTheirReaders() =
        runBlocking {
            val summary =
                healthDashboardSummary(
                    7,
                    window(),
                    false,
                    false,
                    readSteps = { _, _ -> error("Steps read without permission") },
                    readWorkoutHeartRate = { error("Heart rate read without permission") },
                )
            assertNull(summary.todaySteps)
            assertNull(summary.periodSteps)
            assertNull(summary.workoutAverageHeartRate)
            assertNull(summary.error)
        }

    @Test
    fun metricFailureIsExplicitAndDoesNotInventValuesOrHideOtherMetrics() =
        runBlocking {
            val summary =
                healthDashboardSummary(
                    7,
                    window(),
                    true,
                    true,
                    readSteps = { _, _ -> throw IllegalStateException("Provider unavailable") },
                    readWorkoutHeartRate = { 142.0 },
                )
            assertNull(summary.todaySteps)
            assertNull(summary.periodSteps)
            assertEquals(142.0, summary.workoutAverageHeartRate)
            assertEquals("refresh", summary.error)
        }

    @Test
    fun securityFailureIsExplicitAndCancellationIsNotSwallowed() {
        val denied =
            runBlocking {
                healthDashboardSummary(
                    7,
                    window(),
                    true,
                    false,
                    readSteps = { _, _ -> throw SecurityException() },
                    readWorkoutHeartRate = { null },
                )
            }
        assertEquals("permissions", denied.error)
        assertThrows(CancellationException::class.java) {
            runBlocking {
                healthDashboardSummary(
                    7,
                    window(),
                    true,
                    false,
                    readSteps = { _, _ -> throw CancellationException() },
                    readWorkoutHeartRate = { null },
                )
            }
        }
    }

    @Test
    fun heartRateUsesActualSamplesAndDeduplicatesOverlap() {
        val start = now.minusSeconds(3600)

        fun activity(
            id: String,
            from: Instant,
            to: Instant,
        ) = HealthActivityRow(
            id, "source", null, "Run", 56, from.toEpochMilli(), to.toEpochMilli(),
            null, null, null, null, null,
        )
        val intervals =
            healthWorkoutIntervals(
                listOf(
                    activity("one", start, start.plusSeconds(1800)),
                    activity("overlap", start.plusSeconds(1200), start.plusSeconds(2400)),
                    activity("ongoing", start, now.plusSeconds(100)),
                ),
                window(),
            )
        assertEquals(1, intervals.size)
        val samples = HealthWorkoutHeartRate(intervals)
        samples.add("source", start.plusSeconds(10), 120)
        samples.add("source", start.plusSeconds(1300), 180)
        samples.add("source", start.plusSeconds(1300), 180)
        samples.add("source", start.plusSeconds(2000), 180)
        samples.add("unrelated", start.plusSeconds(20), 210)
        samples.add("source", start.plusSeconds(2500), 210)
        assertEquals(160.0, requireNotNull(samples.average()), 0.0)
        assertNull(HealthWorkoutHeartRate(emptyList()).average())
    }
}
