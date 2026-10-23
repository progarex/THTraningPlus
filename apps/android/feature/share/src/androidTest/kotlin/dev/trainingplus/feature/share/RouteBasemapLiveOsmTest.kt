package dev.trainingplus.feature.share

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Live OpenStreetMap check (bounded: one small route, at most [BasemapPlanner.MAX_TILES] tiles).
 * Skipped unless run with -Pandroid.testInstrumentationRunnerArguments.liveOsm=true.
 */
@RunWith(AndroidJUnit4::class)
class RouteBasemapLiveOsmTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val route = listOf((0..20).map { RoutePoint(-33.4372 + it * .0003, -70.6506 + it * .0004, it, it * 1_000_000_000L) })
    private val noNetwork = TileFetcher { _, _, _ -> throw AssertionError("renderers must never request tiles") }

    @Before fun optIn() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveOsm") == "true")
        RouteBasemapStore(context, noNetwork).enabled = false
    }

    @After fun optOut() {
        RouteBasemapStore(context, noNetwork).enabled = false
    }

    @Test fun liveTilesLoadFreezeAndRenderOffline() {
        val live = RouteBasemapStore(context).apply { enabled = true }
        val plan = requireNotNull(BasemapPlanner.plan(route))
        val result = live.capture("live", route)
        assertNull("provider error: ${result.error}", result.error)
        assertEquals(plan.tiles.size, result.available)

        val frozen = requireNotNull(RouteBasemapStore(context, noNetwork).frozen("live", route))
        assertEquals(plan.tiles.size, frozen.tiles.size)
        frozen.tiles.values.forEach { tile ->
            assertEquals(256, tile.width)
            assertTrue("tile looks blank", distinctColors(tile) > 8)
        }

        val card = ShareCardData(title = "Run", date = "2026-01-01", score = "5 km", route = route, gps = true, basemap = frozen)
        val rendered = ShareCardRenderer.render(context, card, Background(), AspectRatio.entries.first(), ShareLayout.ROUTE)
        try {
            assertTrue("share card shows no map detail", distinctColors(rendered) > 64)
        } finally {
            rendered.recycle()
        }

        live.enabled = false
        assertTrue(!File(context.cacheDir, "osm-tiles").exists())
        assertTrue(!File(context.filesDir, "route-basemaps").exists())
    }

    private fun distinctColors(bitmap: Bitmap): Int {
        val colors = HashSet<Int>()
        for (y in 0 until bitmap.height step 7) for (x in 0 until bitmap.width step 7) colors += bitmap.getPixel(x, y)
        return colors.size
    }
}
