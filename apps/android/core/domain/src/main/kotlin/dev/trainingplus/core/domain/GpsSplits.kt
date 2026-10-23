package dev.trainingplus.core.domain

import kotlin.math.roundToLong

data class GpsProgressPoint(
    val sequence: Int,
    val segment: Int,
    val elapsedNanos: Long,
    val distanceM: Double?,
    val movingMs: Long?,
)

data class GpsSplit(val number: Int, val distanceM: Double, val movingMs: Long, val complete: Boolean) {
    val averageSpeedKmh: Double? get() = averageMovingSpeedKmh(distanceM, movingMs)
}

fun averageMovingSpeedKmh(
    distanceM: Double,
    movingMs: Long?,
): Double? {
    if (!distanceM.isFinite() || distanceM < 0 || movingMs == null || movingMs <= 0) return null
    return (distanceM / movingMs * 3600).takeIf { it.isFinite() }
}

object GpsSplits {
    fun calculate(points: List<GpsProgressPoint>): List<GpsSplit> {
        if (points.size < 2 ||
            points.any {
                val distance = it.distanceM
                val moving = it.movingMs
                distance == null || !distance.isFinite() || distance < 0 || moving == null || moving < 0
            }
        ) {
            return emptyList()
        }
        if (points.first().distanceM != 0.0 || points.first().movingMs != 0L) return emptyList()
        val splits = mutableListOf<GpsSplit>()
        var boundary = 1000.0
        var lastBoundaryTime: Long? = 0
        for ((a, b) in points.zipWithNext()) {
            val before = requireNotNull(a.distanceM)
            val distance = requireNotNull(b.distanceM)
            val start = requireNotNull(a.movingMs)
            val duration = requireNotNull(b.movingMs) - start
            val delta = distance - before
            val nanos = b.elapsedNanos - a.elapsedNanos
            val continuous = a.segment == b.segment && b.sequence == a.sequence + 1 && nanos in 1..10_000_000_000L
            val reliable = continuous && delta > 0 && duration > 0 && delta <= 65.0 * nanos / 1_000_000_000
            while (distance >= boundary) {
                if (reliable && boundary > before) {
                    val atBoundary = start + (duration * (boundary - before) / delta).roundToLong()
                    lastBoundaryTime?.let { previous ->
                        if (atBoundary > previous) splits += GpsSplit((boundary / 1000).toInt(), 1000.0, atBoundary - previous, true)
                    }
                    lastBoundaryTime = atBoundary
                } else {
                    lastBoundaryTime = null
                }
                boundary += 1000
            }
        }
        val last = points.last()
        val remaining = requireNotNull(last.distanceM) - (boundary - 1000)
        lastBoundaryTime?.let { previous ->
            val duration = requireNotNull(last.movingMs) - previous
            if (remaining > 0 && remaining < 1000 && duration > 0) {
                splits += GpsSplit((boundary / 1000).toInt(), remaining, duration, false)
            }
        }
        return splits
    }
}
