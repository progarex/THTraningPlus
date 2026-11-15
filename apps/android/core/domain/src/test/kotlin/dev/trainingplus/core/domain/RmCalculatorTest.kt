package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class RmCalculatorTest {
    private val variant = RmExerciseVariant(RmExercise.BACK_SQUAT)
    private val date = LocalDate.of(2026, 1, 1)
    private val set = RmConfirmedLiftSet(100.0, 5, true, variant, date)
    private val known = RmKnownMax(100.0, variant, date)

    @Test
    fun documentedSetAndKnownMaximumFixtures() {
        val fixtures =
            listOf(
                Triple(set, RmMethod.EPLEY, listOf(116.66666666666667, 106.06060606060606, 100.0, 87.5)),
                Triple(set, RmMethod.BRZYCKI, listOf(112.5, 106.25, 100.0, 84.375)),
                Triple(known, RmMethod.EPLEY, listOf(100.0, 90.9090909090909, 85.71428571428571, 75.0)),
                Triple(known, RmMethod.BRZYCKI, listOf(100.0, 94.44444444444444, 88.88888888888889, 75.0)),
            )
        fixtures.forEach { (source, method, expected) ->
            val estimate = RmCalculator.estimate(source, method)
            listOf(1, 3, 5, 10).zip(expected).forEach { (reps, load) ->
                assertEquals(load, RmCalculator.target(estimate.maximumKg, reps, method), 1e-10)
            }
        }
    }

    @Test
    fun knownMaximumIsExactlyIdentityForBothMethods() {
        for (method in RmMethod.entries) {
            for (weight in listOf(0.01, 20.125, 100.0, 999.123456789, 2_000.0)) {
                val estimate = RmCalculator.estimate(known.copy(loadKg = weight), method)
                assertEquals(weight, estimate.maximumKg)
                assertEquals(weight, RmCalculator.target(estimate.maximumKg, 1, method))
                assertEquals(weight, RmCalculator.percentage(weight, 100.0))
                assertTrue(estimate.isKnownMax)
            }
        }
    }

    @Test
    fun everySupportedSetRoundTripsBeforeRoundingAndPreservesSource() {
        for (method in RmMethod.entries) {
            for (reps in 2..10) {
                for (weight in listOf(0.01, 17.25, 79.123456789, 100.0, 2_000.0)) {
                    val source = set.copy(loadKg = weight, repetitions = reps, nearLimit = false)
                    val estimate = RmCalculator.estimate(source, method)
                    assertEquals(weight, RmCalculator.target(estimate.maximumKg, reps, method), weight * 1e-12)
                    assertEquals(source, estimate.source)
                    assertEquals(method, estimate.method)
                    assertEquals(1, estimate.formulaVersion)
                    assertFalse(estimate.isKnownMax)
                }
            }
        }
    }

    @Test
    fun targetLoadsStrictlyDecreaseWithRepsAndIncreaseWithMaximum() {
        for (method in RmMethod.entries) {
            val targets = (1..15).map { RmCalculator.target(100.0, it, method) }
            assertTrue(targets.zipWithNext().all { (a, b) -> a > b })
            for (reps in 1..15) {
                assertTrue(RmCalculator.target(101.0, reps, method) > RmCalculator.target(100.0, reps, method))
            }
            val maxima = (2..10).map { RmCalculator.estimate(set.copy(repetitions = it), method).maximumKg }
            assertTrue(maxima.zipWithNext().all { (a, b) -> a < b })
        }
        assertEquals(80.0, RmCalculator.percentage(100.0, 80.0))
        assertTrue((1..100).map { RmCalculator.percentage(100.0, it.toDouble()) }.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun invalidLoadsRepsPercentagesAndSingularityAreRejected() {
        for (load in listOf(0.0, -1.0, 0.001, 2_000.01, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertThrows(RmValidationException::class.java) { RmCalculator.estimate(set.copy(loadKg = load), RmMethod.EPLEY) }
        }
        for (reps in listOf(-1, 0, 1, 11, 15, 36, 37, Int.MAX_VALUE)) {
            for (method in RmMethod.entries) {
                assertThrows(RmValidationException::class.java) { RmCalculator.estimate(set.copy(repetitions = reps), method) }
            }
        }
        for (reps in listOf(-1, 0, 16, 37, Int.MAX_VALUE)) {
            assertThrows(RmValidationException::class.java) { RmCalculator.target(100.0, reps, RmMethod.BRZYCKI) }
        }
        for (percent in listOf(0.0, -1.0, 100.01, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(RmValidationException::class.java) { RmCalculator.percentage(100.0, percent) }
        }
        for (maximum in listOf(0.0, -1.0, 4_000.01, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(RmValidationException::class.java) { RmCalculator.target(maximum, 5, RmMethod.EPLEY) }
            assertThrows(RmValidationException::class.java) { RmCalculator.percentage(maximum, 80.0) }
        }
    }

    @Test
    fun localeDecimalParsingIsFiniteAndDoesNotAcceptFractionalRepetitions() {
        assertEquals(123.45, RmCalculator.parseDecimal(" 123,45 "))
        assertEquals(123.45, RmCalculator.parseDecimal("123.45"))
        assertEquals(0.5, RmCalculator.parseDecimal(",5"))
        for (input in listOf("", "NaN", "Infinity", "∞", "1e309", "1,000.5", "1.000,5", "1 000", "--5")) {
            assertNull(RmCalculator.parseDecimal(input), input)
        }
        for (input in listOf("2.5", "2,5", "3.0", "1e1", "NaN", "99999999999999999")) {
            assertNull(RmCalculator.parseRepetitions(input), input)
        }
    }

    @Test
    fun unitsUseTheExistingConversionWithoutRounding() {
        assertEquals(45.359237, RmUnit.LB.toKg(100.0), 1e-12)
        for (kg in listOf(0.01, 20.0, 83.456789, 2_000.0)) {
            assertEquals(kg, RmUnit.LB.toKg(RmUnit.LB.fromKg(kg)), 1e-12)
            assertEquals(kg, RmUnit.KG.toKg(kg))
        }
    }

    @Test
    fun mountingUsesTotalIncrementAndNeverExceedsMathematicalLoad() {
        assertEquals(97.5, RmCalculator.roundDown(99.0, 2.5, 20.0))
        assertEquals(100.0, RmCalculator.roundDown(100.0, 2.5, 20.0))
        assertEquals(20.0, RmCalculator.roundDown(20.0, 2.5, 20.0))
        assertNull(RmCalculator.roundDown(19.99, 2.5, 20.0))
        assertNull(RmCalculator.roundDown(0.5, 2.5))
        assertEquals(0.3, RmCalculator.roundDown(0.3, 0.1))
        for (index in 1..500) {
            val target = index * 0.37
            val rounded = RmCalculator.roundDown(target, 0.1, 20.0)
            if (rounded != null) {
                assertTrue(rounded <= target)
                assertTrue(target - rounded < 0.10000000001)
            }
        }
        for (increment in listOf(0.0, -1.0, 0.00001, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(RmValidationException::class.java) { RmCalculator.roundDown(100.0, increment) }
        }
        for (bar in listOf(-1.0, 2_001.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertThrows(RmValidationException::class.java) { RmCalculator.roundDown(100.0, 2.5, bar) }
        }
    }
}
