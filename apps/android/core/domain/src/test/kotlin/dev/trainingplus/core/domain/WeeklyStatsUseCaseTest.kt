package dev.trainingplus.core.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.Locale

class WeeklyStatsUseCaseTest {
    private val wednesday = LocalDate.of(2026, 10, 21)

    @Test
    fun weekToDateMatchesElapsedWeekdaysAndFullLocale() {
        for (locale in listOf(Locale.UK, Locale.forLanguageTag("es-ES"))) {
            val periods = WeeklyStatsUseCase.periods(wednesday, locale, false)
            assertEquals(DatePeriod(LocalDate.of(2026, 10, 19), wednesday), periods.current)
            assertEquals(DatePeriod(LocalDate.of(2026, 10, 12), LocalDate.of(2026, 10, 14)), periods.previous)
        }
        val us = WeeklyStatsUseCase.periods(wednesday, Locale.US, false)
        assertEquals(LocalDate.of(2026, 10, 18), us.current.start)
        assertEquals(LocalDate.of(2026, 10, 11), us.previous.start)
        assertEquals(LocalDate.of(2026, 10, 14), us.previous.end)
    }

    @Test
    fun rollingWindowsContainSevenDatesAcrossYearBoundary() {
        val today = LocalDate.of(2026, 1, 2)
        val periods = WeeklyStatsUseCase.periods(today, Locale.US, true)
        assertEquals(DatePeriod(LocalDate.of(2025, 12, 27), today), periods.current)
        assertEquals(DatePeriod(LocalDate.of(2025, 12, 20), LocalDate.of(2025, 12, 26)), periods.previous)
    }

    @Test
    fun firstDayComparesOnlyOneDay() {
        val periods = WeeklyStatsUseCase.periods(LocalDate.of(2026, 10, 19), Locale.UK, false)
        assertEquals(periods.current.start, periods.current.end)
        assertEquals(periods.previous.start, periods.previous.end)
    }

    @Test
    fun deltasHaveNoInfiniteZeroBaselinePercent() {
        val fresh = WeeklyStatsUseCase.delta(3.0, 0.0)
        assertEquals(3.0, fresh.absolute)
        assertNull(fresh.percent)
        assertTrue(fresh.isNew)
        assertFalse(WeeklyStatsUseCase.delta(0.0, 0.0).isNew)
        assertEquals(50.0, WeeklyStatsUseCase.delta(3.0, 2.0).percent)
        assertEquals(-100.0, WeeklyStatsUseCase.delta(0.0, 2.0).percent)
        assertThrows(IllegalArgumentException::class.java) { WeeklyStatsUseCase.delta(Double.NaN, 0.0) }
    }

    @Test fun allRollingRangesHaveExactInclusiveDaysAndEqualAdjacentComparison() {
        for (today in listOf(LocalDate.of(2026, 1, 2), LocalDate.of(2024, 3, 1))) {
            for (days in listOf(7, 30, 90)) {
                val periods = WeeklyStatsUseCase.rollingPeriods(today, days)
                assertEquals(days.toLong(), java.time.temporal.ChronoUnit.DAYS.between(periods.current.start, periods.current.end) + 1)
                assertEquals(days.toLong(), java.time.temporal.ChronoUnit.DAYS.between(periods.previous.start, periods.previous.end) + 1)
                assertEquals(today, periods.current.end)
                assertEquals(periods.current.start.minusDays(1), periods.previous.end)
            }
        }
        assertThrows(IllegalArgumentException::class.java) { WeeklyStatsUseCase.rollingPeriods(wednesday, 8) }
    }
}
