package dev.trainingplus.feature.share

import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class OutdoorDivisionTest {
    private fun result(
        workout: LibraryWorkout,
        division: Division,
    ) = TrainingResult(
        "test",
        workout,
        LocalProfile("Test"),
        workout.blocks.map {
            BlockResult(PerformedScore.Time(300), division, if (division == Division.RX) "" else "Changed")
        },
        "2026-01-01",
        1,
    )

    @Test fun outdoorManualLogsSuppressEveryDivisionEvenWithoutTrack() {
        TrackingRules.activities.forEach { workout ->
            Division.entries.forEach { value ->
                assertEquals("", division(result(workout, value), "Scaled"))
            }
        }
        val runIntervals =
            TrackingRules.activities.first().copy(
                id = "custom-run",
                category = "CUSTOM",
                gpsTracking = false,
                blocks = listOf(WorkoutBlock(WorkoutFormat.INTERVALS, ScoreType.EACH_ROUND_TIME, listOf(Prescription("run")))),
            )
        assertEquals("", division(result(runIntervals, Division.RX_PLUS), "Scaled"))
    }

    @Test fun mixedCrossfitWorkoutRetainsRxAndScaled() {
        val wod =
            LibraryWorkout(
                "helen",
                "Helen",
                "CLASSIC",
                blocks =
                    listOf(
                        WorkoutBlock(
                            WorkoutFormat.FOR_TIME,
                            ScoreType.TIME,
                            listOf(Prescription("run", distanceM = 400.0), Prescription("kb_swing", 21), Prescription("pull_up", 12)),
                        ),
                    ),
                tags = emptyList(),
            )
        assertEquals("Rx", division(result(wod, Division.RX), "Scaled"))
        assertEquals("Rx+", division(result(wod, Division.RX_PLUS), "Scaled"))
        assertEquals("Scaled", division(result(wod, Division.SCALED), "Scaled"))
    }
}
