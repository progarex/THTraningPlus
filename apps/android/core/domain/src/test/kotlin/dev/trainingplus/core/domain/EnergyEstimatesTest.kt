package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.EnergyStatus
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.MetabolicSex
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxSex
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingIntensity
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EnergyEstimatesTest {
    @Test
    fun everyRecordableGpsSportHasAnExplicitReferenceEstimate() {
        val expected =
            mapOf(
                "free-run" to (7.5 to "12020"),
                "trail-run" to (9.3 to "12140"),
                "hike" to (6.0 to "17080"),
                "walk" to (3.5 to "17250"),
                "bike" to (7.0 to "01014"),
            )
        assertEquals(expected.keys, TrackingRules.activities.map { it.id.removePrefix("live-") }.toSet())
        expected.forEach { (sport, activity) ->
            val estimate = EnergyEstimates.forActivity(sport, 3600)
            assertEquals(EnergyStatus.REFERENCE, estimate.status, sport)
            assertEquals(activity.first, estimate.inputs.met, sport)
            assertEquals(activity.second, estimate.inputs.activityCode, sport)
            assertEquals((activity.first - 1) * 70, estimate.activeKcal!!, 0.001, sport)
        }
    }

    private val profile =
        LocalProfile(
            "Athlete",
            bodyweightKg = 80.0,
            metabolicSex = MetabolicSex.MALE,
            ageYears = 30,
            ageAsOf = "2026-10-23",
            heightCm = 180.0,
        )

    private fun result(
        score: PerformedScore = PerformedScore.Time(3600),
        format: WorkoutFormat = WorkoutFormat.STRENGTH,
    ) = TrainingResult(
        "one",
        LibraryWorkout(
            "lift",
            "Lift",
            "strength",
            blocks = listOf(WorkoutBlock(format, ScoreType.TIME, listOf(Prescription("squat", reps = 10, durationSec = 9999)))),
            tags = emptyList(),
        ),
        profile,
        listOf(BlockResult(score, Division.RX)),
        "2026-10-23",
        999999,
    )

    @Test fun resistanceUsesNetAndGrossSeparatelyFromResting() {
        val estimate = EnergyEstimates.forResult(result())
        assertEquals(200.0, estimate.activeKcal!!, 0.001)
        assertEquals(280.0, estimate.grossKcal!!, 0.001)
        assertEquals(1780.0, estimate.restingKcalPerDay!!, 0.001)
        assertEquals("02054", estimate.inputs.activityCode)
    }

    @Test fun metabolicSexIsIndependentOfRx() {
        val maleRx = profile.copy(metabolicSex = MetabolicSex.FEMALE)
        val estimate = EnergyEstimates.forResult(result().copy(profile = maleRx))
        assertEquals(1614.0, estimate.restingKcalPerDay!!, 0.001)
        assertEquals(200.0, estimate.activeKcal!!, 0.001)
    }

    @Test fun selectedVigorousResistanceChangesMetNotLiftedLoad() {
        val vigorous = result().copy(profile = profile.copy(trainingIntensity = TrainingIntensity.VIGOROUS))
        assertEquals(400.0, EnergyEstimates.forResult(vigorous).activeKcal!!, 0.001)
        assertEquals("02050", EnergyEstimates.forResult(vigorous).inputs.activityCode)
    }

    @Test fun loadAndPrescriptionAndTimestampsNeverBecomeEffort() {
        val lift = result(PerformedScore.Load(150.0)).copy(startedAt = 1, endedAt = 3600001)
        assertNull(EnergyEstimates.forResult(lift).activeKcal)
        assertEquals(EnergyStatus.UNAVAILABLE, EnergyEstimates.forResult(lift).status)
        val recorded = lift.copy(performedDurationSec = 1800)
        assertEquals(100.0, EnergyEstimates.forResult(recorded).activeKcal!!, 0.001)
    }

    @Test fun incompleteProfileStillEstimatesWithoutInventingDemographics() {
        val estimate = EnergyEstimates.forResult(result().copy(profile = LocalProfile("Athlete", bodyweightKg = 80.0)))
        assertEquals(200.0, estimate.activeKcal!!, 0.001)
        assertNull(estimate.restingKcalPerDay)
        assertTrue(estimate.missing.containsAll(listOf("metabolic_sex", "age", "height")))
        assertNull(estimate.inputs.metabolicSex)
    }

    @Test fun missingWeightIsExplicitReference() {
        val estimate = EnergyEstimates.forActivity("running", 3600)
        assertEquals(EnergyStatus.REFERENCE, estimate.status)
        assertEquals(70.0, estimate.inputs.referenceWeightKg)
        assertNull(estimate.inputs.bodyweightKg)
        assertEquals(455.0, estimate.activeKcal!!, 0.001)
        assertNull(estimate.restingKcalPerDay)
        assertTrue("no_historical_profile" in estimate.assumptions)
    }

    @Test fun adultEquationNeedsAgeDateAndAdultAge() {
        assertNull(EnergyEstimates.forActivity("run", 3600, profile.copy(ageAsOf = null)).restingKcalPerDay)
        assertNull(EnergyEstimates.forActivity("run", 3600, profile.copy(ageYears = 17)).restingKcalPerDay)
        assertEquals(1780.0, EnergyEstimates.forActivity("run", 3600, profile.copy(ageAsOf = "2000-01-01")).restingKcalPerDay!!, 0.001)
        val child = EnergyEstimates.forActivity("run", 3600, profile.copy(ageYears = 17))
        assertEquals(EnergyStatus.UNSUPPORTED_AGE, child.status)
        assertNull(child.activeKcal)
        assertNull(child.grossKcal)
    }

    @Test fun missingOrZeroDurationAndUnsupportedActivityUnavailable() {
        listOf(null, 0, -1).forEach { assertNull(EnergyEstimates.forActivity("run", it?.toLong(), profile).activeKcal) }
        assertNull(EnergyEstimates.forActivity("unknown", 3600, profile).activeKcal)
    }

    @Test fun linkedGpsNotCountedAgain() {
        assertEquals(EnergyStatus.LINKED_ACTIVITY, EnergyEstimates.forResult(result().copy(trackId = "gps")).status)
        assertNull(EnergyEstimates.forResult(result().copy(trackId = "gps")).activeKcal)
    }

    @Test fun partialBlocksNeverExtrapolateDuration() {
        val original = result()
        val mixed = original.copy(blocks = original.blocks + BlockResult(PerformedScore.Load(200.0), Division.RX))
        assertNull(EnergyEstimates.forResult(mixed).activeKcal)
    }

    @Test fun savedEstimateAndInputSnapshotRoundTripWithoutRecomputation() {
        val original = result()
        val saved = original.copy(energyEstimate = EnergyEstimates.forResult(original))
        val decoded = LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(saved))
        assertEquals(saved, decoded)
        assertEquals(saved.energyEstimate, EnergyEstimates.forResult(decoded.copy(profile = profile.copy(bodyweightKg = 100.0))))
        assertEquals("met-net-v1/mifflin-v1", decoded.energyEstimate?.methodVersion)
    }

    @Test fun olderStrictJsonUsesSafeDefaults() {
        val legacy = """{"name":"Legacy","rxSex":"FEMALE","bodyweightKg":65.0}"""
        val decoded = LibraryJson.decodeFromString<LocalProfile>(legacy)
        assertEquals(RxSex.FEMALE, decoded.rxSex)
        assertNull(decoded.metabolicSex)
        assertNull(decoded.ageYears)
        assertNull(decoded.heightCm)
        assertThrows(IllegalArgumentException::class.java) { profile.copy(heightCm = Double.NaN) }
    }

    @Test fun recordedRunningUsesDistanceAndSnapshotWeightNotTimeAlone() {
        val run = EnergyEstimates.forActivity("free-run", 1800, profile, 5000.0)
        assertEquals(400.0, run.activeKcal!!, 0.001)
        assertEquals(440.0, run.grossKcal!!, 0.001)
        assertEquals(5000.0, run.inputs.distanceM)
        assertEquals(1.0, run.inputs.runningKcalPerKgKm)
        assertEquals("running-distance-v1/mifflin-v1", run.methodVersion)
        assertEquals(400.0, EnergyEstimates.forActivity("running", 3600, profile, 5000.0).activeKcal!!, 0.001)
        assertEquals(800.0, EnergyEstimates.forActivity("run", 3600, profile, 10000.0).activeKcal!!, 0.001)
        assertEquals(300.0, EnergyEstimates.forActivity("trail-run", 1800, profile.copy(bodyweightKg = 60.0), 5000.0).activeKcal!!, 0.001)
        assertTrue(EnergyEstimates.RUNNING_COST in run.sources)
    }

    @Test fun distanceBasedRunningRejectsInvalidFactsAndDisclosesReferenceWeight() {
        listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY).forEach {
            assertNull(EnergyEstimates.forActivity("run", 600, profile, it).activeKcal)
        }
        assertNull(EnergyEstimates.forActivity("run", 0, profile, 1000.0).activeKcal)
        assertNull(EnergyEstimates.forActivity("run", 600, profile.copy(ageYears = 17), 1000.0).activeKcal)
        val reference = EnergyEstimates.forActivity("run", 600, null, 1000.0)
        assertEquals(EnergyStatus.REFERENCE, reference.status)
        assertEquals(70.0, reference.activeKcal!!, 0.001)
    }

    @Test fun manualRunningAndGpsUseSameDistanceCostWithoutDoubleCounting() {
        val workout = TrackingRules.activities.first()
        val manual = result(PerformedScore.DistanceTime(5000.0, 1800)).copy(workout = workout)
        assertEquals(400.0, EnergyEstimates.forResult(manual).activeKcal!!, 0.001)
        assertNull(EnergyEstimates.forResult(manual.copy(trackId = "recorded")).activeKcal)
        val frozen = manual.copy(energyEstimate = EnergyEstimates.forResult(manual))
        assertEquals(400.0, EnergyEstimates.forResult(frozen.copy(profile = profile.copy(bodyweightKg = 100.0))).activeKcal!!, 0.001)
    }
}
