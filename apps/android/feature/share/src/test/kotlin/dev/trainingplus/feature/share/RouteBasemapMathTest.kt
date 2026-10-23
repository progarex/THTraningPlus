package dev.trainingplus.feature.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteBasemapMathTest {
    private fun line(
        latitude: Double,
        longitude: Double,
        degrees: Double,
    ) = listOf((0..20).map { RoutePoint(latitude, longitude + it * degrees / 20, it, it * 1_000_000_000L) })

    @Test fun mercatorMatchesKnownTileOrigins() {
        assertEquals(128.0, WebMercator.x(0.0, 0), 1e-9)
        assertEquals(128.0, WebMercator.y(0.0, 0), 1e-9)
        assertEquals(0.0, WebMercator.x(-180.0, 3), 1e-9)
        assertEquals(0.0, WebMercator.y(85.05112878, 1), 1e-3)
        assertEquals(156_543.03, WebMercator.metresPerPixel(0.0, 0), 0.1)
    }

    @Test fun planIsEmptyWithoutRouteAndBoundedForEverySpan() {
        assertNull(BasemapPlanner.plan(emptyList()))
        listOf(0.0, 0.001, 0.01, 0.1, 1.0, 10.0, 120.0).forEach { span ->
            val plan = requireNotNull(BasemapPlanner.plan(line(-33.45, -70.66, span)))
            assertTrue(plan.tiles.size in 1..BasemapPlanner.MAX_TILES)
            assertTrue(plan.zoom in BasemapPlanner.MIN_ZOOM..BasemapPlanner.MAX_ZOOM)
            assertEquals(plan.tiles.distinct(), plan.tiles)
            assertTrue(plan.tiles.all { it.zoom == plan.zoom && it.y in 0 until (1 shl it.zoom) && it.x in 0 until (1 shl it.zoom) })
        }
        assertEquals(BasemapPlanner.MAX_ZOOM, BasemapPlanner.plan(line(51.5, -0.12, 0.001))!!.zoom)
        assertTrue(BasemapPlanner.plan(line(51.5, -0.12, 1.0))!!.zoom < BasemapPlanner.plan(line(51.5, -0.12, 0.01))!!.zoom)
    }

    @Test fun plannedTilesCoverTheFittedRouteInAnyFrame() {
        val route = line(40.0, -3.7, 0.05)
        val plan = BasemapPlanner.plan(route)!!
        listOf(1080f to 1080f, 1080f to 1920f, 1920f to 1080f, 600f to 300f).forEach { (width, height) ->
            val viewport = RouteViewport.fit(route, 40f, 40f, width - 80f, height - 80f, plan.zoom)!!
            route.flatten().forEach { point ->
                val x = viewport.x(point.longitude)
                val y = viewport.y(point.latitude)
                assertTrue(x in 40f - 0.5f..width - 40f + 0.5f && y in 40f - 0.5f..height - 40f + 0.5f)
                assertTrue(
                    plan.tiles.any {
                        val left = viewport.tileLeft(it)
                        val top = viewport.tileTop(it)
                        x in left..left + viewport.tileSize() && y in top..top + viewport.tileSize()
                    },
                )
            }
        }
    }

    @Test fun antimeridianTilesStayContiguous() {
        val route = listOf(listOf(RoutePoint(0.0, 179.999, 0, 0L), RoutePoint(0.0, 179.9999, 1, 1L)))
        val plan = BasemapPlanner.plan(route)!!
        val viewport = RouteViewport.fit(route, 0f, 0f, 512f, 512f, plan.zoom)!!
        plan.tiles.forEach { assertTrue(viewport.tileLeft(it) in -1024f..1024f) }
    }

    @Test fun cachePolicyHonoursProviderHeaders() {
        val now = 1_000_000L
        assertEquals(now + 3_600_000, TileCachePolicy.expiresAt(now, "public, max-age=3600", null))
        assertEquals(now, TileCachePolicy.expiresAt(now, "no-store", now + 99))
        assertEquals(now, TileCachePolicy.expiresAt(now, "No-Cache", null))
        assertEquals(now + 500, TileCachePolicy.expiresAt(now, null, now + 500))
        assertEquals(now + TileCachePolicy.DEFAULT_LIFETIME_MS, TileCachePolicy.expiresAt(now, null, null))
        assertEquals("17_1_2.png", TileKey(17, 1, 2).fileName)
    }
}
