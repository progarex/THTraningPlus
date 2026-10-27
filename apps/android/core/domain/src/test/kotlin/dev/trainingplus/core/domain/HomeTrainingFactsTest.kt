package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.time.LocalDate

class HomeTrainingFactsTest {
    private val today = LocalDate.of(2026, 1, 2)

    @Test fun streakIncludesTodayOrYesterdayAndCrossesYearBoundary() {
        assertEquals(0, HomeTrainingFacts.streak(emptySet(), today))
        val dates = (0L..130L).map { today.minusDays(it) }.toSet()
        assertEquals(131, HomeTrainingFacts.streak(dates, today))
        assertEquals(130, HomeTrainingFacts.streak(dates - today, today))
        assertEquals(0, HomeTrainingFacts.streak(dates - today - today.minusDays(1), today))
        assertEquals(2, HomeTrainingFacts.streak(dates - today.minusDays(2), today))
    }

    @Test fun greetingUsesExactTimeBoundariesFirstNameAndLocale() {
        for (hour in 0..23) {
            val expected =
                when (hour) {
                    in 5..11 -> "Good morning"
                    in 12..17 -> "Good afternoon"
                    else -> "Good evening"
                }
            assertEquals("$expected, Alex", HomeTrainingFacts.greeting(hour, " Alex Smith ", false))
        }
        assertEquals("Buenos días, Ana", HomeTrainingFacts.greeting(5, "Ana García", true))
        assertEquals("Buenas tardes", HomeTrainingFacts.greeting(12, " ", true))
        assertEquals("Buenas noches", HomeTrainingFacts.greeting(18, "", true))
        assertThrows(IllegalArgumentException::class.java) { HomeTrainingFacts.greeting(24, "", false) }
    }
}
