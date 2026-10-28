package dev.trainingplus.feature.health

import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseLap
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Length
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class HealthRunRecordsTest {
    private val start = Instant.parse("2026-10-28T10:00:00Z")

    private fun session(laps: List<ExerciseLap> = emptyList()) =
        ExerciseSessionRecord(
            startTime = start,
            startZoneOffset = null,
            endTime = start.plusSeconds(3600),
            endZoneOffset = null,
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
            metadata = Metadata.manualEntry(),
            laps = laps,
        )

    private fun distance(
        from: Long,
        to: Long,
        metres: Double,
    ) = DistanceRecord(start.plusSeconds(from), null, start.plusSeconds(to), null, Length.meters(metres), Metadata.manualEntry())

    @Test
    fun sdkKilometreLapsProvideMeasuredRecordsInsideATwelveKilometreSession() {
        val laps = (0 until 12).map { ExerciseLap(start.plusSeconds(it * 300L), start.plusSeconds((it + 1) * 300L), Length.meters(1000.0)) }
        val efforts = sourceRunningEfforts(session(laps), emptyList(), 12000.0)
        assertEquals(300L, efforts.single { it.targetId == "1k" }.seconds)
        assertEquals(1500L, efforts.single { it.targetId == "5k" }.seconds)
        assertEquals(3000L, efforts.single { it.targetId == "10k" }.seconds)
        assertFalse(efforts.single { it.targetId == "5k" }.estimated)
    }

    @Test
    fun fullyCoveringMeasuredLapsCanSupplyMissingTotalDistanceWithoutGuessing() {
        val laps = (0 until 12).map { ExerciseLap(start.plusSeconds(it * 300L), start.plusSeconds((it + 1) * 300L), Length.meters(1000.0)) }
        assertEquals(12000.0, completeLapDistance(session(laps)))
        assertNull(completeLapDistance(session(laps.drop(1))))
        assertNull(completeLapDistance(session(laps.dropLast(1))))
        assertNull(completeLapDistance(session(laps.filterIndexed { index, _ -> index != 5 })))
        assertNull(completeLapDistance(session(listOf(ExerciseLap(start, start.plusSeconds(3600))))))
    }

    @Test
    fun detailedSdkDistanceIntervalsProvideLabelledInterpolatedRecords() {
        val records = (0 until 30).map { distance(it * 100L, (it + 1) * 100L, 400.0) }
        val efforts = sourceRunningEfforts(session(), records, 12000.0)
        assertEquals(250L, efforts.single { it.targetId == "1k" }.seconds)
        assertTrue(efforts.single { it.targetId == "1k" }.estimated)
        assertFalse(efforts.single { it.targetId == "10k" }.estimated)
    }

    @Test
    fun wholeRunRecordsMissingLapLengthsAndOutOfSessionRecordsDoNotInventSplits() {
        val laps = listOf(ExerciseLap(start, start.plusSeconds(3600)))
        assertTrue(sourceRunningEfforts(session(laps), listOf(distance(0, 3600, 12000.0)), 12000.0).isEmpty())
        assertTrue(sourceRunningEfforts(session(), listOf(distance(-60, 300, 1000.0)), 12000.0).isEmpty())
        assertTrue(sourceRunningEfforts(session(), listOf(distance(3300, 3660, 1000.0)), 12000.0).isEmpty())
    }
}
