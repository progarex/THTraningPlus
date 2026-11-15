package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.RmConfirmedLiftSet
import dev.trainingplus.core.domain.RmExercise
import dev.trainingplus.core.domain.RmKnownMax
import dev.trainingplus.core.domain.RmMethod
import dev.trainingplus.core.domain.RmUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class RmFormTest {
    private val valid = RmForm(load = "100", loadKg = 100.0)

    @Test
    fun minimalKnownMaximumProducesBothCompleteOrderedTablesWithoutExtraConfirmation() {
        val result = requireNotNull(valid.calculate().result)
        assertTrue(result.estimate.source is RmKnownMax)
        assertEquals(100.0, result.estimate.maximumKg, 0.0)
        assertEquals((10 downTo 1).toList(), result.repetitionRows.map { it.target })
        assertEquals((50..100 step 5).toList(), result.percentageRows.map { it.target })
        assertEquals(75.0, result.repetitionRows.first().weightKg, 1e-10)
        assertEquals(100.0, result.repetitionRows.last().weightKg, 0.0)
        listOf(50.0, 55.0, 60.0, 65.0, 70.0, 75.0, 80.0, 85.0, 90.0, 95.0, 100.0).zip(result.percentageRows).forEach { (expected, row) ->
            assertEquals(expected, row.weightKg, 1e-10)
        }
    }

    @Test
    fun maximumRepSetUsesActualLoadAndRepsAndInvertsTheSameFormula() {
        val result = requireNotNull(valid.copy(mode = RmMode.SET, reps = "5").calculate().result)
        assertTrue(result.estimate.source is RmConfirmedLiftSet)
        assertEquals(116.66666666666667, result.estimate.maximumKg, 1e-10)
        assertEquals(100.0, result.repetitionRows.single { it.target == 5 }.weightKg, 1e-10)
        assertEquals(58.333333333333336, result.percentageRows.first().weightKg, 1e-10)
    }

    @Test
    fun invalidLoadsRepetitionsAndUnnamedMovementAreExplicitErrors() {
        listOf(null, Double.NaN, Double.POSITIVE_INFINITY, -1.0, 0.0, 2_001.0).forEach {
            assertEquals(RmError.LOAD, valid.copy(loadKg = it).calculate().errors[RmField.LOAD])
        }
        listOf("", "0", "-1", "11", "2,5", "3.0", "NaN", "37").forEach {
            assertEquals(RmError.REPS, valid.copy(mode = RmMode.SET, reps = it).calculate().errors[RmField.REPS])
        }
        assertEquals(RmError.SINGLE, valid.copy(mode = RmMode.SET, reps = "1").calculate().errors[RmField.REPS])
        assertEquals(RmError.EXERCISE, valid.copy(exercise = RmExercise.OTHER).calculate().errors[RmField.EXERCISE])
        assertNull(RmForm().calculate().result)
    }

    @Test
    fun olympicMovementRetainsChosenInputAndStillProducesBothOrientativeTables() {
        val selected = valid.copy(mode = RmMode.SET, reps = "3").selectExercise(RmExercise.POWER_CLEAN)
        assertEquals(RmMode.SET, selected.mode)
        val result = requireNotNull(selected.calculate().result)
        assertTrue(result.estimate.source.exercise.olympic)
        assertEquals(10, result.repetitionRows.size)
        assertEquals(11, result.percentageRows.size)
    }

    @Test
    fun oldDraftMigrationKeepsSourceMethodUnitAndUnknownReserveButRemovesOldSetupGates() {
        val old =
            arrayListOf(
                "1", "BENCH_PRESS", "", "false", "false", "SET", "100", "100.0", "5", "2026-11-01",
                "false", "false", "BRZYCKI", "KG", "REPETITIONS", "3;5", "50;100", "2.5", "2.5", "20", "20.0", "false",
            )
        val restored = RmForm.restore(old)
        assertEquals(RmMethod.BRZYCKI, restored.method)
        assertFalse(restored.nearLimit)
        assertEquals(112.5, requireNotNull(restored.calculate().result).estimate.maximumKg, 0.0)
        assertEquals(11, requireNotNull(restored.calculate().result).percentageRows.size)
        val pounds = restored.changeUnit(RmUnit.LB)
        assertEquals(pounds, RmForm.restore(pounds.snapshot()))
        assertEquals(restored.loadKg, pounds.changeUnit(RmUnit.KG).loadKg)
        val invalid = restored.copy(load = "NaN", loadKg = null)
        assertEquals(invalid, RmForm.restore(invalid.snapshot()))
        assertNull(RmForm.restore(invalid.snapshot()).calculate().result)
    }
}
