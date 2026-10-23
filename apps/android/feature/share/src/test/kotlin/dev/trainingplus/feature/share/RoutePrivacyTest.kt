package dev.trainingplus.feature.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutePrivacyTest {
    private fun point(
        index: Int,
        longitude: Double = index * 0.001,
    ) = RoutePoint(0.0, longitude, index, index * 1_000_000_000L)

    @Test
    fun endpointsTrimmedByDefault() {
        val segments = RoutePrivacy.trim((0..10).map { point(it) })
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 8), segments.single().map { it.sequence })
    }

    @Test
    fun shortAndMissingRoutesAreNeverDrawn() {
        assertTrue(RoutePrivacy.trim(emptyList()).isEmpty())
        assertTrue(RoutePrivacy.trim((0..3).map { point(it) }).isEmpty())
        assertTrue(RoutePrivacy.trim(listOf(point(0))).isEmpty())
    }

    @Test
    fun returningThroughHiddenEndpointDoesNotBridgePrivateGap() {
        val points =
            listOf(0.0, 0.001, 0.003, 0.004, 0.001, 0.004, 0.005, 0.008, 0.009, 0.010)
                .mapIndexed { index, longitude -> point(index, longitude) }
        val segments = RoutePrivacy.trim(points)
        assertEquals(listOf(listOf(2, 3), listOf(5, 6, 7)), segments.map { it.map(RoutePoint::sequence) })
    }

    @Test
    fun lostFixAndSequenceGapsAreNeverConnected() {
        val points = (0..12).map { point(it) }.filter { it.sequence != 6 }
        assertEquals(2, RoutePrivacy.trim(points).size)
        val paused = (0..12).map { point(it).let { p -> if (it > 5) p.copy(elapsedNanos = p.elapsedNanos + 60_000_000_000L) else p } }
        assertEquals(2, RoutePrivacy.trim(paused).size)
    }

    @Test
    fun largerPrivacyDistanceOnlyRemovesPoints() {
        val points = (0..20).map { point(it) }
        val small = RoutePrivacy.trim(points).flatten().toSet()
        assertTrue(small.containsAll(RoutePrivacy.trim(points, 500.0).flatten()))
    }

    @Test
    fun straightLineThroughHiddenEndpointIsSplitEvenWithoutHiddenSamples() {
        val points =
            listOf(0.0, 0.003, 0.004, -0.004, -0.003, -0.008, -0.010)
                .mapIndexed { index, longitude -> point(index, longitude) }
        val segments = RoutePrivacy.trim(points)
        assertEquals(listOf(listOf(1, 2), listOf(3, 4, 5)), segments.map { it.map(RoutePoint::sequence) })
    }

    @Test
    fun savedZoneRemovesInteriorPointsWithoutConnectingGap() {
        val points = (0..20).map { point(it) }
        val zone = PrivacyZone(0.0, 0.010, 200.0)
        val segments = RoutePrivacy.trim(points, zones = listOf(zone))
        assertEquals(listOf((2..8).toList(), (12..18).toList()), segments.map { it.map(RoutePoint::sequence) })
    }

    @Test
    fun segmentCrossingZoneIsSplitEvenWhenNoPointIsInside() {
        val coordinates = listOf(0.0, 0.002, 0.003, 0.007, 0.008, 0.010)
        val points = coordinates.mapIndexed { index, longitude -> point(index, longitude) }
        val segments = RoutePrivacy.trim(points, zones = listOf(PrivacyZone(0.0, 0.005, 200.0)))
        assertEquals(listOf(listOf(1, 2), listOf(3, 4)), segments.map { it.map(RoutePoint::sequence) })
    }

    @Test
    fun multipleZonesAndEntirelyHiddenRouteFailClosed() {
        val points = (0..20).map { point(it) }
        val zones = listOf(PrivacyZone(0.0, 0.006, 200.0), PrivacyZone(0.0, 0.014, 200.0))
        val segments = RoutePrivacy.trim(points, zones = zones)
        assertEquals(
            listOf(listOf(2, 3, 4), listOf(8, 9, 10, 11, 12), listOf(16, 17, 18)),
            segments.map { it.map(RoutePoint::sequence) },
        )
        assertTrue(RoutePrivacy.trim(points, zones = listOf(PrivacyZone(0.0, 0.010, 2000.0))).isEmpty())
    }

    @Test
    fun zonesRejectInvalidCoordinatesAndRadii() {
        val invalid =
            listOf(
                Triple(Double.NaN, 0.0, 200.0),
                Triple(91.0, 0.0, 200.0),
                Triple(0.0, -181.0, 200.0),
                Triple(0.0, Double.POSITIVE_INFINITY, 200.0),
                Triple(0.0, 0.0, 199.0),
                Triple(0.0, 0.0, Double.NaN),
                Triple(0.0, 0.0, Double.POSITIVE_INFINITY),
            )
        invalid.forEach { (latitude, longitude, radius) ->
            org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { PrivacyZone(latitude, longitude, radius) }
        }
        assertEquals(200.0, PrivacyZone(-90.0, 180.0, 200.0).radiusM, 0.0)
    }
}
