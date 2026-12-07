package dev.trainingplus.feature.health

import dev.trainingplus.core.database.HealthActivityRow
import kotlinx.coroutines.CancellationException
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class HealthDashboardSummary(
    val periodDays: Int,
    val todaySteps: Long?,
    val periodSteps: Long?,
    val workoutAverageHeartRate: Double?,
    val partialCoverage: Boolean = false,
    val error: String? = null,
    val todayPartialCoverage: Boolean = false,
)

internal data class HealthSummaryWindow(
    val periodStart: Instant,
    val todayStart: Instant,
    val readStart: Instant,
    val todayReadStart: Instant,
    val end: Instant,
) {
    val partialCoverage: Boolean get() = readStart > periodStart
    val todayPartialCoverage: Boolean get() = todayReadStart > todayStart

    companion object {
        fun create(
            days: Int,
            now: Instant,
            zone: ZoneId,
            readFromMillis: Long?,
        ): HealthSummaryWindow {
            require(days in setOf(7, 30, 90))
            val date = now.atZone(zone).toLocalDate()
            val today = date.atStartOfDay(zone).toInstant()
            val period = date.minusDays(days - 1L).atStartOfDay(zone).toInstant()
            val allowed = readFromMillis?.let(Instant::ofEpochMilli) ?: now.minus(30, ChronoUnit.DAYS)
            return HealthSummaryWindow(period, today, maxOf(period, allowed), maxOf(today, allowed), now)
        }
    }
}

internal suspend fun healthDashboardSummary(
    periodDays: Int,
    window: HealthSummaryWindow,
    stepsGranted: Boolean,
    workoutHeartRateGranted: Boolean,
    readSteps: suspend (Instant, Instant) -> Long?,
    readWorkoutHeartRate: suspend () -> Double?,
): HealthDashboardSummary {
    var failed = false
    var permissionFailure = false

    suspend fun <T> metric(read: suspend () -> T?): T? =
        try {
            read()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            permissionFailure = true
            null
        } catch (_: Exception) {
            failed = true
            null
        }
    val todaySteps =
        metric { if (stepsGranted && window.todayReadStart < window.end) readSteps(window.todayReadStart, window.end) else null }
    val periodSteps =
        metric { if (stepsGranted && window.readStart < window.end) readSteps(window.readStart, window.end) else null }
    val heartRate = metric { if (workoutHeartRateGranted && window.readStart < window.end) readWorkoutHeartRate() else null }
    return HealthDashboardSummary(
        periodDays,
        todaySteps,
        periodSteps,
        heartRate,
        partialCoverage = window.partialCoverage,
        error =
            if (permissionFailure) {
                "permissions"
            } else if (failed) {
                "refresh"
            } else {
                null
            },
        todayPartialCoverage = window.todayPartialCoverage,
    )
}

internal data class HealthWorkoutInterval(val origin: String, val start: Instant, val end: Instant)

internal fun healthWorkoutIntervals(
    activities: List<HealthActivityRow>,
    window: HealthSummaryWindow,
): List<HealthWorkoutInterval> {
    val completed = activities.filter { it.endMillis > it.startMillis && it.endMillis <= window.end.toEpochMilli() }
    val intervals =
        HealthImportPolicy.preferredActivities(completed).mapNotNull { activity ->
            val start = maxOf(Instant.ofEpochMilli(activity.startMillis), window.readStart)
            val end = minOf(Instant.ofEpochMilli(activity.endMillis), window.end)
            if (start < end) HealthWorkoutInterval(activity.origin, start, end) else null
        }
    return intervals.groupBy { it.origin }.flatMap { (_, sourceIntervals) ->
        val merged = mutableListOf<HealthWorkoutInterval>()
        sourceIntervals.sortedBy { it.start }.forEach { interval ->
            val previous = merged.lastOrNull()
            if (previous != null && interval.start <= previous.end) {
                merged[merged.lastIndex] = previous.copy(end = maxOf(previous.end, interval.end))
            } else {
                merged += interval
            }
        }
        merged
    }
}

internal class HealthWorkoutHeartRate(intervals: List<HealthWorkoutInterval>) {
    private val byOrigin = intervals.groupBy { it.origin }
    private val seen = hashSetOf<Pair<String, Instant>>()
    private var total = 0.0
    private var count = 0L

    fun add(
        origin: String,
        time: Instant,
        beatsPerMinute: Long,
    ) {
        if (beatsPerMinute <= 0 ||
            byOrigin[origin].orEmpty().none { time >= it.start && time < it.end } ||
            !seen.add(origin to time)
        ) {
            return
        }
        total += beatsPerMinute
        count++
    }

    fun average(): Double? = if (count == 0L) null else total / count
}
