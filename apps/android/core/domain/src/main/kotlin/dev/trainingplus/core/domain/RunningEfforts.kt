package dev.trainingplus.core.domain

import dev.trainingplus.core.model.HealthRunningEffort
import kotlin.math.abs
import kotlin.math.ceil

/** Source-reported distance covered during an elapsed-time interval; no location coordinates. */
data class TimedRunDistance(val startMillis: Long, val endMillis: Long, val metres: Double)

object RunningEfforts {
    data class Effort(val seconds: Long, val estimated: Boolean)

    private data class Boundary(val millis: Double, val estimated: Boolean)

    fun best(
        points: List<RunPoint>,
        target: Double,
        maxInterpolationMetres: Double = Double.POSITIVE_INFINITY,
    ): Effort? {
        require(target.isFinite() && target > 0) { "Running target must be a positive distance." }
        require(points.all { it.distanceM.isFinite() && it.distanceM >= 0 && it.movingMs >= 0 }) { "Invalid running sample." }
        require(points.zipWithNext().all { (a, b) -> b.distanceM >= a.distanceM && b.movingMs >= a.movingMs }) {
            "Running samples must be chronological and cumulative."
        }
        if (points.size < 2 || points.last().distanceM - points.first().distanceM < target) return null

        fun boundary(
            distance: Double,
            start: Boolean,
        ): Boundary? {
            var low = 0
            var high = points.size
            while (low < high) {
                val mid = (low + high) / 2
                if (points[mid].distanceM < distance) low = mid + 1 else high = mid
            }
            val exact = points.getOrNull(low)
            if (exact != null && abs(exact.distanceM - distance) < 0.000001) {
                var index = low
                if (start) {
                    while (index + 1 < points.size && abs(points[index + 1].distanceM - distance) < 0.000001) index++
                }
                return Boundary(points[index].movingMs.toDouble(), false)
            }
            val before = points.getOrNull(low - 1) ?: return null
            val after = points.getOrNull(low) ?: return null
            val span = after.distanceM - before.distanceM
            if (span <= 0 || span > maxInterpolationMetres) return null
            return Boundary(
                before.movingMs + (after.movingMs - before.movingMs) * ((distance - before.distanceM) / span),
                true,
            )
        }

        var best: Effort? = null

        fun offer(startDistance: Double) {
            if (startDistance < points.first().distanceM || startDistance + target > points.last().distanceM) return
            val start = boundary(startDistance, true) ?: return
            val end = boundary(startDistance + target, false) ?: return
            val duration = end.millis - start.millis
            if (duration <= 0) return
            val effort = Effort(ceil(duration / 1000).toLong(), start.estimated || end.estimated)
            val current = best
            if (current == null || effort.seconds < current.seconds ||
                (effort.seconds == current.seconds && current.estimated && !effort.estimated)
            ) {
                best = effort
            }
        }
        // A piecewise-linear window can be fastest at either a start or an end sample boundary.
        points.asSequence().map { it.distanceM }.flatMap { sequenceOf(it, it - target) }.distinct().forEach(::offer)
        return best
    }

    fun fromIntervals(
        intervals: List<TimedRunDistance>,
        totalMetres: Double,
    ): List<HealthRunningEffort> {
        require(totalMetres.isFinite() && totalMetres >= 0) { "Invalid running distance." }
        require(intervals.all { it.endMillis > it.startMillis && it.metres.isFinite() && it.metres >= 0 }) {
            "Invalid source running interval."
        }
        val sorted = intervals.distinct().sortedWith(compareBy<TimedRunDistance> { it.startMillis }.thenBy { it.endMillis })
        val overlaps = BooleanArray(sorted.size)
        var furthest = -1
        sorted.forEachIndexed { index, interval ->
            if (furthest >= 0 && interval.startMillis < sorted[furthest].endMillis) {
                overlaps[index] = true
                overlaps[furthest] = true
            }
            if (furthest < 0 || interval.endMillis > sorted[furthest].endMillis) furthest = index
        }
        val groups = mutableListOf<MutableList<TimedRunDistance>>()
        sorted.filterIndexed { index, _ -> !overlaps[index] }.forEach { interval ->
            val group = groups.lastOrNull()
            if (group == null || group.last().endMillis != interval.startMillis) {
                groups += mutableListOf(interval)
            } else {
                group += interval
            }
        }
        val samples =
            groups.map { group ->
                var distance = 0.0
                listOf(RunPoint(0.0, 0)) +
                    group.map {
                        distance += it.metres
                        RunPoint(distance, it.endMillis - group.first().startMillis)
                    }
            }
        return PersonalBests.runTargets.filter { it.metres <= totalMetres }.mapNotNull { target ->
            samples.mapNotNull { best(it, target.metres, maxInterpolationMetres = 1000.0) }
                .minWithOrNull(compareBy<Effort> { it.seconds }.thenBy { it.estimated })
                ?.let { HealthRunningEffort(target.id, it.seconds, it.estimated) }
        }
    }
}
