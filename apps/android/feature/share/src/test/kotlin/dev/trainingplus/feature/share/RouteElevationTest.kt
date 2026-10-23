package dev.trainingplus.feature.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteElevationTest {
    private fun points(altitudes: List<Double?>): List<RoutePoint> =
        altitudes.mapIndexed { index, altitude ->
            RoutePoint(0.0, index * 0.001, index, index * 5_000_000_000L, altitude)
        }

    @Test
    fun measuredAscentCountsPositiveChangesOnly() {
        assertEquals(8.0, requireNotNull(RouteElevation.gain(listOf(points(listOf(100.0, 103.0, 101.0, 106.0))))), 0.0)
        assertEquals(0.0, requireNotNull(RouteElevation.gain(listOf(points(List(4) { 100.0 })))), 0.0)
    }

    @Test
    fun oldTracksMissingAltitudeAndInsufficientPairsAreUnavailable() {
        assertNull(RouteElevation.gain(listOf(points(List(10) { null }))))
        assertNull(RouteElevation.gain(listOf(points(listOf(100.0, 102.0, 103.0)))))
        assertNull(RouteElevation.gain(listOf(points(listOf(100.0, 101.0, null, 104.0, 105.0, 106.0)))))
    }

    @Test
    fun hiddenSegmentsDoNotAddAnAltitudeBridge() {
        val all = points(listOf(100.0, 101.0, 102.0, 103.0, 200.0, 201.0, 202.0, 203.0))
        assertEquals(6.0, requireNotNull(RouteElevation.gain(listOf(all.take(4), all.drop(4)))), 0.0)
    }

    @Test
    fun recordedAthleticTotalIsIndependentOfRoutePrivacy() {
        val all = points((0..20).map { 100.0 + it })
        val privateGeometry = RoutePrivacy.trim(all, zones = listOf(PrivacyZone(0.0, .010, 200.0)))
        assertEquals(20.0, requireNotNull(RouteElevation.recordedGain(all)), 0.0)
        assertEquals(12.0, requireNotNull(RouteElevation.gain(privateGeometry)), 0.0)
        assertEquals(20.0, requireNotNull(RouteElevation.recordedGain(all)), 0.0)
    }

    @Test
    fun implausibleAltitudeTimeAndSequenceGapsAreUnavailable() {
        assertNull(RouteElevation.gain(listOf(points(listOf(100.0, 200.0, 300.0, 400.0)))))
        assertNull(RouteElevation.gain(listOf(points(listOf(100.0, Double.NaN, 102.0, 103.0)))))
        val route = points(listOf(100.0, 101.0, 102.0, 103.0))
        assertNull(RouteElevation.gain(listOf(route.mapIndexed { index, point -> point.copy(sequence = index * 2) })))
        assertNull(RouteElevation.gain(listOf(route.mapIndexed { index, point -> point.copy(elapsedNanos = index * 60_000_000_000L) })))
    }
}
