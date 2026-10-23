package dev.trainingplus.feature.share

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val sequence: Int,
    val elapsedNanos: Long,
    val altitudeM: Double? = null,
    val segment: Int = 0,
    val distanceM: Double? = null,
    val movingMs: Long? = null,
)

data class PrivacyZone(
    val latitude: Double,
    val longitude: Double,
    val radiusM: Double,
) {
    init {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
        require(radiusM.isFinite() && radiusM >= 200.0)
    }

    fun center(): RoutePoint = RoutePoint(latitude, longitude, 0, 0)
}

object RoutePrivacy {
    private fun crossesEndpoint(
        a: RoutePoint,
        b: RoutePoint,
        endpoint: RoutePoint,
        metres: Double,
    ): Boolean {
        val scale = cos(Math.toRadians(endpoint.latitude))

        fun x(point: RoutePoint): Double {
            val delta = ((point.longitude - endpoint.longitude + 540) % 360) - 180
            return Math.toRadians(delta) * scale * 6371000
        }

        fun y(point: RoutePoint) = Math.toRadians(point.latitude - endpoint.latitude) * 6371000

        val ax = x(a)
        val ay = y(a)
        val dx = x(b) - ax
        val dy = y(b) - ay
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) return false
        val t = (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
        val closestX = ax + t * dx
        val closestY = ay + t * dy
        return closestX * closestX + closestY * closestY < metres * metres
    }

    private fun distance(
        a: RoutePoint,
        b: RoutePoint,
    ): Double {
        val lat = Math.toRadians(b.latitude - a.latitude)
        val lon = Math.toRadians(b.longitude - a.longitude)
        val value =
            sin(lat / 2) * sin(lat / 2) +
                cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(lon / 2) * sin(lon / 2)
        return 6371000 * 2 * asin(sqrt(value.coerceIn(0.0, 1.0)))
    }

    fun trim(
        points: List<RoutePoint>,
        metres: Double = 200.0,
        zones: List<PrivacyZone> = emptyList(),
    ): List<List<RoutePoint>> {
        require(metres.isFinite() && metres >= 0)
        if (points.size < 2) return emptyList()
        val first = points.first()
        val last = points.last()
        val cumulative = DoubleArray(points.size)
        for (index in 1 until points.size) {
            cumulative[index] = cumulative[index - 1] + distance(points[index - 1], points[index])
        }
        val segments = mutableListOf<List<RoutePoint>>()
        var segment = mutableListOf<RoutePoint>()

        fun flush() {
            if (segment.size >= 2) segments.add(segment.toList())
            segment = mutableListOf()
        }
        points.forEachIndexed { index, point ->
            val valid =
                point.latitude.isFinite() && point.longitude.isFinite() &&
                    point.latitude in -90.0..90.0 && point.longitude in -180.0..180.0
            val visible =
                valid && cumulative[index] >= metres &&
                    cumulative.last() - cumulative[index] >= metres &&
                    distance(first, point) >= metres && distance(last, point) >= metres &&
                    zones.none { distance(it.center(), point) <= it.radiusM }
            if (!visible) {
                flush()
            } else {
                val previous = segment.lastOrNull()
                if (previous != null &&
                    (
                        point.segment != previous.segment ||
                            point.sequence != previous.sequence + 1 ||
                            point.elapsedNanos <= previous.elapsedNanos ||
                            point.elapsedNanos - previous.elapsedNanos > 30_000_000_000L ||
                            kotlin.math.abs(point.longitude - previous.longitude) > 180 ||
                            crossesEndpoint(previous, point, first, metres) ||
                            crossesEndpoint(previous, point, last, metres) ||
                            zones.any { crossesEndpoint(previous, point, it.center(), it.radiusM) }
                    )
                ) {
                    flush()
                }
                segment.add(point)
            }
        }
        flush()
        return segments
    }
}
