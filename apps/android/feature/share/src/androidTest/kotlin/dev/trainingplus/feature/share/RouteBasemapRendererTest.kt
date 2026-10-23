package dev.trainingplus.feature.share

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/** Opt-in basemap: capture through a fake provider, then prove renders read only frozen local tiles. */
@RunWith(AndroidJUnit4::class)
class RouteBasemapRendererTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val tileColor = Color.rgb(0, 200, 0)
    private val route = listOf((0..20).map { RoutePoint(-33.45 + it * .0004, -70.66 + it * .0006, it, it * 1_000_000_000L) })
    private var now = 1_000_000L
    private val requests = mutableListOf<TileKey>()

    private val png: ByteArray by lazy {
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(tileColor) }
        ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            bitmap.recycle()
            it.toByteArray()
        }
    }
    private val online =
        TileFetcher { tile, _, _ ->
            requests += tile
            TileResponse.Image(png, now + 60_000, "\"etag\"", null)
        }
    private val offline =
        TileFetcher { tile, _, _ ->
            requests += tile
            TileResponse.Failure("Network unavailable (UnknownHostException)")
        }
    private val noNetwork = TileFetcher { _, _, _ -> throw AssertionError("renderers must never request tiles") }

    private fun store(fetcher: TileFetcher) = RouteBasemapStore(context, fetcher) { now }

    private fun countTilePixels(bitmap: Bitmap): Int {
        var count = 0
        for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) if (bitmap.getPixel(x, y) == tileColor) count++
        return count
    }

    @Before fun reset() {
        store(noNetwork).enabled = false
    }

    @After fun cleanUp() {
        store(noNetwork).enabled = false
    }

    @Test fun disabledByDefaultNeverFreezesOrRequests() {
        val store = store(noNetwork)
        assertTrue(!store.enabled)
        assertNull(store.frozen("track", route))
    }

    @Test fun captureFreezesPlannedTilesAndRouteCardRendersThemOffline() {
        val capturing = store(online).apply { enabled = true }
        val plan = BasemapPlanner.plan(route)!!
        val result = capturing.capture("track", route)
        assertEquals(BasemapCapture(plan.tiles.size, plan.tiles.size, null), result)
        assertEquals(plan.tiles.toSet(), requests.toSet())
        requests.clear()
        capturing.capture("track", route)
        assertTrue("fresh cache hits must not hit the network", requests.isEmpty())

        val frozen = requireNotNull(store(noNetwork).frozen("track", route))
        assertEquals(plan.zoom, frozen.zoom)
        val card = ShareCardData(title = "Run", date = "2026-01-01", score = "5 km", route = route, gps = true)
        val withMap =
            ShareCardRenderer.render(
                context,
                card.copy(basemap = frozen),
                Background(),
                AspectRatio.entries.first(),
                ShareLayout.ROUTE,
            )
        val without = ShareCardRenderer.render(context, card, Background(), AspectRatio.entries.first(), ShareLayout.ROUTE)
        try {
            assertTrue(countTilePixels(withMap) > 1_000)
            assertEquals(0, countTilePixels(without))
        } finally {
            withMap.recycle()
            without.recycle()
        }
    }

    @Test fun providerFailureIsExplicitAndKeepsFrozenTiles() {
        store(online).apply { enabled = true }.capture("track", route)
        now += 120_000
        requests.clear()
        val result = store(offline).capture("track", route)
        assertEquals("Network unavailable (UnknownHostException)", result.error)
        assertEquals(result.required, result.available)
        assertTrue(requests.isNotEmpty())
        assertNotNull(store(noNetwork).frozen("track", route))
    }

    @Test fun firstCaptureOfflineReportsErrorWithoutTiles() {
        val result = store(offline).apply { enabled = true }.capture("track", route)
        assertEquals(0, result.available)
        assertNotNull(result.error)
        assertNull(store(noNetwork).frozen("track", route))
    }

    @Test fun disablingDeletesCacheAndFrozenTiles() {
        val store = store(online).apply { enabled = true }
        store.capture("track", route)
        store.enabled = false
        assertTrue(!File(context.cacheDir, "osm-tiles").exists())
        assertTrue(!File(context.filesDir, "route-basemaps").exists())
        store.enabled = true
        assertNull(store.frozen("track", route))
    }
}
