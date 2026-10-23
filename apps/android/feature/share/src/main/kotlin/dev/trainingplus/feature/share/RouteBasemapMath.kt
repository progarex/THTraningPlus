package dev.trainingplus.feature.share

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** One OpenStreetMap standard raster tile (Web Mercator, 256 px). */
data class TileKey(val zoom: Int, val x: Int, val y: Int) {
    val fileName: String get() = "${zoom}_${x}_$y.png"
}

/** Deterministic tile set chosen only from the privacy-trimmed route; never prefetches beyond it. */
data class BasemapPlan(val zoom: Int, val tiles: List<TileKey>)

object WebMercator {
    const val TILE_SIZE = 256
    private const val MAX_LATITUDE = 85.05112878

    fun worldSize(zoom: Int): Double = TILE_SIZE * 2.0.pow(zoom)

    fun x(
        longitude: Double,
        zoom: Int,
    ): Double = (longitude + 180.0) / 360.0 * worldSize(zoom)

    fun y(
        latitude: Double,
        zoom: Int,
    ): Double {
        val sine = sin(latitude.coerceIn(-MAX_LATITUDE, MAX_LATITUDE) * PI / 180.0)
        return (0.5 - ln((1 + sine) / (1 - sine)) / (4 * PI)) * worldSize(zoom)
    }

    /** Ground metres covered by one world pixel at [latitude]. */
    fun metresPerPixel(
        latitude: Double,
        zoom: Int,
    ): Double = 40_075_016.686 * cos(latitude * PI / 180.0).coerceAtLeast(0.01) / worldSize(zoom)
}

object BasemapPlanner {
    const val MAX_ZOOM = 17
    const val MIN_ZOOM = 3
    const val MAX_TILES = 30
    private const val TARGET_ROUTE_SPAN_PX = 384.0
    private const val MIN_HALF_EXTENT_PX = 192.0

    /** Half-extent covers any frame aspect from 1:2 to 2:1 around the fitted route plus insets. */
    fun plan(route: List<List<RoutePoint>>): BasemapPlan? {
        val points = route.flatten().filter { it.latitude.isFinite() && it.longitude.isFinite() }
        if (points.isEmpty()) return null
        for (zoom in MAX_ZOOM downTo MIN_ZOOM) {
            val xs = points.map { WebMercator.x(it.longitude, zoom) }
            val ys = points.map { WebMercator.y(it.latitude, zoom) }
            val span = max(xs.max() - xs.min(), ys.max() - ys.min())
            if (span > TARGET_ROUTE_SPAN_PX && zoom > MIN_ZOOM) continue
            val tiles = cover(zoom, (xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2, max(span * 1.1, MIN_HALF_EXTENT_PX))
            if (tiles.size <= MAX_TILES || zoom == MIN_ZOOM) return BasemapPlan(zoom, tiles.take(MAX_TILES))
        }
        return null
    }

    private fun cover(
        zoom: Int,
        centerX: Double,
        centerY: Double,
        half: Double,
    ): List<TileKey> {
        val count = 1 shl zoom
        val left = floor((centerX - half) / WebMercator.TILE_SIZE).toInt()
        val right = floor((centerX + half) / WebMercator.TILE_SIZE).toInt()
        val top = floor((centerY - half) / WebMercator.TILE_SIZE).toInt().coerceAtLeast(0)
        val bottom = floor((centerY + half) / WebMercator.TILE_SIZE).toInt().coerceAtMost(count - 1)
        return (top..bottom).flatMap { y ->
            (left..right).map { x -> TileKey(zoom, ((x % count) + count) % count, y) }
        }.distinct()
    }
}

/** Aspect-preserving fit of the route into a frame, in Web Mercator world pixels at [zoom]. */
class RouteViewport(
    val zoom: Int,
    private val centerX: Double,
    private val centerY: Double,
    val scale: Double,
    private val frameCenterX: Double,
    private val frameCenterY: Double,
) {
    fun x(longitude: Double): Float = (frameCenterX + (WebMercator.x(longitude, zoom) - centerX) * scale).toFloat()

    fun y(latitude: Double): Float = (frameCenterY + (WebMercator.y(latitude, zoom) - centerY) * scale).toFloat()

    fun tileLeft(tile: TileKey): Float = (frameCenterX + (unwrap(tile.x) * WebMercator.TILE_SIZE - centerX) * scale).toFloat()

    fun tileTop(tile: TileKey): Float = (frameCenterY + (tile.y.toDouble() * WebMercator.TILE_SIZE - centerY) * scale).toFloat()

    fun tileSize(): Float = (WebMercator.TILE_SIZE * scale).toFloat()

    /** Choose the tile copy nearest the route centre so wrapped longitudes stay contiguous. */
    private fun unwrap(x: Int): Double {
        val count = 1 shl zoom
        val centreTile = centerX / WebMercator.TILE_SIZE
        var value = x.toDouble()
        while (value - centreTile > count / 2.0) value -= count
        while (centreTile - value > count / 2.0) value += count
        return value
    }

    companion object {
        private const val MIN_SPAN_PX = 128.0

        /** Summary canvas, snapshot and Studio all fit with this function so geometry stays identical. */
        fun fit(
            route: List<List<RoutePoint>>,
            left: Float,
            top: Float,
            width: Float,
            height: Float,
            zoom: Int = BasemapPlanner.plan(route)?.zoom ?: BasemapPlanner.MAX_ZOOM,
        ): RouteViewport? {
            val points = route.flatten()
            if (points.isEmpty() || width <= 0f || height <= 0f) return null
            val xs = points.map { WebMercator.x(it.longitude, zoom) }
            val ys = points.map { WebMercator.y(it.latitude, zoom) }
            val spanX = (xs.max() - xs.min()).coerceAtLeast(MIN_SPAN_PX)
            val spanY = (ys.max() - ys.min()).coerceAtLeast(MIN_SPAN_PX)
            val scale = min(width / spanX, height / spanY)
            return RouteViewport(
                zoom,
                (xs.min() + xs.max()) / 2,
                (ys.min() + ys.max()) / 2,
                scale,
                left + width / 2.0,
                top + height / 2.0,
            )
        }
    }
}

/** HTTP cache freshness per the tile response headers; 7 days only when the provider sends none. */
object TileCachePolicy {
    const val DEFAULT_LIFETIME_MS = 7L * 24 * 60 * 60 * 1000

    fun expiresAt(
        now: Long,
        cacheControl: String?,
        expires: Long?,
    ): Long {
        val directives = cacheControl.orEmpty().lowercase().split(',').map { it.trim() }
        if (directives.any { it == "no-store" || it == "no-cache" }) return now
        directives.firstOrNull { it.startsWith("max-age=") }?.removePrefix("max-age=")?.toLongOrNull()?.let {
            return now + it.coerceAtLeast(0) * 1000
        }
        if (expires != null && expires > 0) return expires
        return now + DEFAULT_LIFETIME_MS
    }
}
