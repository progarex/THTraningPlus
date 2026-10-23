package dev.trainingplus.feature.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF

/** Graphics & Media Engineer: blocking, shared privacy boundary; call on Dispatchers.IO. */
fun loadPrivateRoute(
    context: Context,
    trackId: String,
): List<List<RoutePoint>> =
    ShareStore(context).use { store ->
        RoutePrivacy.trim(store.route(trackId), metres = 200.0, zones = store.privacyZones())
    }

/**
 * Network-free snapshot: same Web Mercator route fit as the summary and Studio Route frame.
 * Draws only frozen basemap tiles already on disk (opt-in OpenStreetMap), never requests tiles.
 */
fun renderPrivateRouteSnapshot(
    context: Context,
    trackId: String,
    width: Int = 1080,
    height: Int = 1080,
): Bitmap {
    require(width in 64..4096 && height in 64..4096)
    val route = loadPrivateRoute(context, trackId)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawColor(CardContrast.INK)
        val inset = minOf(width, height) / 30f
        ShareCardRenderer.drawRoute(
            canvas,
            route,
            RectF(inset, inset, width - inset, height - inset),
            Color.rgb(255, 84, 38),
            7f * minOf(width, height) / 1080,
            basemap = RouteBasemapStore(context).frozen(trackId, route),
            basemapClip = RectF(0f, 0f, width.toFloat(), height.toFloat()),
        )
    }
}
