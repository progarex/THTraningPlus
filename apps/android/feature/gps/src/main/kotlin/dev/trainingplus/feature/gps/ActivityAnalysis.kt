package dev.trainingplus.feature.gps

import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.core.domain.GpsProgressPoint
import dev.trainingplus.core.domain.GpsSplit
import dev.trainingplus.core.domain.GpsSplits
import dev.trainingplus.feature.share.RouteElevation
import dev.trainingplus.feature.share.RoutePoint
import kotlin.math.abs

internal data class PaceSample(val distanceM: Double, val secondsPerKm: Double)

internal data class ElevationSample(val distanceM: Double, val altitudeM: Double)

internal data class ActivityAnalysis(
    val splits: List<GpsSplit>,
    val pace: List<List<PaceSample>>,
    val elevation: List<List<ElevationSample>>,
    val gainM: Double?,
) {
    val fastest: GpsSplit?
        get() = splits.filter { it.complete }.minByOrNull { it.movingMs }
}

internal fun analyzeActivity(points: List<TrackPointRow>): ActivityAnalysis {
    if (points.size < 2) return ActivityAnalysis(emptyList(), emptyList(), emptyList(), null)
    val splits = GpsSplits.calculate(points.map { GpsProgressPoint(it.sequence, it.segment, it.elapsedNanos, it.distanceM, it.movingMs) })
    val pace = mutableListOf<MutableList<PaceSample>>()
    val elevation = mutableListOf<MutableList<ElevationSample>>()
    var previous: TrackPointRow? = null
    var currentPace: MutableList<PaceSample>? = null
    var currentElevation: MutableList<ElevationSample>? = null
    for (point in points) {
        val before = previous
        val nanos = before?.let { point.elapsedNanos - it.elapsedNanos } ?: 0
        val continuous =
            before != null && before.segment == point.segment && point.sequence == before.sequence + 1 &&
                nanos in 1..10_000_000_000L
        val distance = point.distanceM?.takeIf { it.isFinite() && it >= 0 }
        val oldDistance = before?.distanceM?.takeIf { it.isFinite() && it >= 0 }
        val moving = point.movingMs?.takeIf { it >= 0 }
        val oldMoving = before?.movingMs?.takeIf { it >= 0 }
        val delta = if (distance != null && oldDistance != null) distance - oldDistance else null
        val duration = if (moving != null && oldMoving != null) moving - oldMoving else null
        val reliable =
            continuous && delta != null && delta >= 0 && duration != null && duration >= 0 &&
                delta <= 65.0 * nanos / 1_000_000_000.0
        if (!reliable) {
            currentPace = null
            currentElevation = null
        }
        if (reliable && distance != null && oldDistance != null && delta > 0 && duration > 0) {
            val secondsPerKm = duration / delta
            if (secondsPerKm.isFinite() && secondsPerKm in 15.0..7200.0) {
                val sample = PaceSample(distance, secondsPerKm)
                val series =
                    currentPace ?: mutableListOf<PaceSample>().also {
                        pace += it
                        currentPace = it
                    }
                series += sample
            }
        }
        val altitude = point.altitudeM?.takeIf { it.isFinite() && it in -500.0..9000.0 }
        val oldAltitude = before?.altitudeM?.takeIf { it.isFinite() && it in -500.0..9000.0 }
        if (reliable && distance != null && altitude != null && oldAltitude != null &&
            abs(altitude - oldAltitude) <= 3.0 * nanos / 1_000_000_000.0
        ) {
            val series =
                currentElevation ?: mutableListOf<ElevationSample>().also {
                    elevation += it
                    currentElevation = it
                    if (oldDistance != null) it += ElevationSample(oldDistance, oldAltitude)
                }
            series += ElevationSample(distance, altitude)
        } else {
            currentElevation = null
        }
        previous = point
    }
    val gain =
        RouteElevation.recordedGain(
            points.map {
                RoutePoint(it.latitude, it.longitude, it.sequence, it.elapsedNanos, it.altitudeM, it.segment)
            },
        )
    return ActivityAnalysis(splits, pace, elevation, gain)
}
