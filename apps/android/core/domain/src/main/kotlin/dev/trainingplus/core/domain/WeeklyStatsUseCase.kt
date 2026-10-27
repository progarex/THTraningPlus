package dev.trainingplus.core.domain

import java.time.LocalDate
import java.time.temporal.WeekFields
import java.util.Locale

/** Inclusive local-date bounds, suitable for indexed SQL BETWEEN queries. */
data class DatePeriod(val start: LocalDate, val end: LocalDate)

data class PeriodComparison(val current: DatePeriod, val previous: DatePeriod)

data class MetricDelta(val absolute: Double, val percent: Double?, val isNew: Boolean)

object WeeklyStatsUseCase {
    fun rollingPeriods(
        today: LocalDate,
        days: Int,
    ): PeriodComparison {
        require(days in setOf(7, 30, 90)) { "Choose the last7,30 or90 days." }
        val start = today.minusDays(days.toLong() - 1)
        return PeriodComparison(DatePeriod(start, today), DatePeriod(start.minusDays(days.toLong()), start.minusDays(1)))
    }

    fun periods(
        today: LocalDate,
        locale: Locale,
        rolling: Boolean,
    ): PeriodComparison {
        if (rolling) {
            return PeriodComparison(
                DatePeriod(today.minusDays(6), today),
                DatePeriod(today.minusDays(13), today.minusDays(7)),
            )
        }
        val elapsed = today.get(WeekFields.of(locale).dayOfWeek()).toLong() - 1
        val start = today.minusDays(elapsed)
        return PeriodComparison(DatePeriod(start, today), DatePeriod(start.minusWeeks(1), today.minusWeeks(1)))
    }

    fun delta(
        current: Double,
        previous: Double,
    ): MetricDelta {
        require(current.isFinite() && previous.isFinite())
        return MetricDelta(
            absolute = current - previous,
            percent = if (previous == 0.0) null else (current - previous) / kotlin.math.abs(previous) * 100,
            isNew = previous == 0.0 && current > 0.0,
        )
    }
}
