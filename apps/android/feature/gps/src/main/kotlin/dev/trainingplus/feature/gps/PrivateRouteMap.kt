package dev.trainingplus.feature.gps

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.trainingplus.feature.share.BasemapPlanner
import dev.trainingplus.feature.share.FrozenBasemap
import dev.trainingplus.feature.share.RouteBasemapRenderer
import dev.trainingplus.feature.share.RoutePoint
import dev.trainingplus.feature.share.RouteViewport
import dev.trainingplus.feature.share.WebMercator
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

internal data class MapCoordinate(val latitude: Double, val longitude: Double, val pace: Double? = null)

private fun routeColor(
    pace: Double?,
    enabled: Boolean,
    minimum: Double,
    maximum: Double,
): Int {
    if (!enabled || pace == null) return android.graphics.Color.rgb(255, 84, 38)
    val fraction = ((pace - minimum) / (maximum - minimum).coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
    return android.graphics.Color.rgb(255, (84 + 150 * fraction).toInt(), (38 + 195 * fraction).toInt())
}

/**
 * Private route over the opt-in OpenStreetMap basemap. Uses the same Web Mercator fit and frozen
 * tiles as the share snapshot and Studio Route frame, so all three show identical geography.
 * Without tiles (off, offline, provider error) it remains a route-only view on a dark canvas.
 */
@Composable
internal fun PrivateRouteMap(
    segments: List<List<MapCoordinate>>,
    colorPace: Boolean,
    basemap: FrozenBasemap?,
    description: String,
    modifier: Modifier = Modifier,
) {
    val route =
        remember(segments) {
            segments.map { segment -> segment.mapIndexed { index, it -> RoutePoint(it.latitude, it.longitude, index, 0L) } }
        }
    val zoom = remember(route, basemap) { basemap?.zoom ?: BasemapPlanner.plan(route)?.zoom ?: BasemapPlanner.MAX_ZOOM }
    val all = segments.flatten()
    val paces = all.mapNotNull { it.pace }
    val minimum = paces.minOrNull() ?: 0.0
    val maximum = paces.maxOrNull() ?: 1.0
    val scaleTextSize = MaterialTheme.typography.labelSmall.fontSize
    Canvas(modifier.semantics { contentDescription = description }.fillMaxSize()) {
        drawRect(Color(0xFF0B1220))
        val padding = 28.dp.toPx()
        val viewport =
            RouteViewport.fit(route, padding, padding, size.width - 2 * padding, size.height - 2 * padding, zoom)
                ?: return@Canvas
        val frame = RectF(0f, 0f, size.width, size.height)
        if (basemap != null) drawIntoCanvas { RouteBasemapRenderer.drawTiles(it.nativeCanvas, basemap, viewport, frame) }

        fun coordinate(value: MapCoordinate) = Offset(viewport.x(value.longitude), viewport.y(value.latitude))
        if (basemap != null) {
            segments.forEach { segment ->
                segment.zipWithNext().forEach { (a, b) ->
                    drawLine(Color.White, coordinate(a), coordinate(b), 7.dp.toPx())
                }
            }
        }
        segments.forEach { segment ->
            segment.zipWithNext().forEach { (a, b) ->
                drawLine(Color(routeColor(b.pace, colorPace, minimum, maximum)), coordinate(a), coordinate(b), 4.dp.toPx())
            }
            segment.firstOrNull()?.let {
                drawCircle(Color(0xFFFF5426), 6.dp.toPx(), coordinate(it))
                drawCircle(Color(0xFFF4F5F7), 4.dp.toPx(), coordinate(it))
            }
            segment.lastOrNull()?.let { drawCircle(Color(0xFFFF5426), 5.dp.toPx(), coordinate(it)) }
        }
        val latitude = all.map { it.latitude }.average().takeIf { it.isFinite() } ?: 0.0
        val metresPerPixel = WebMercator.metresPerPixel(latitude, zoom) / viewport.scale
        val target = 90.dp.toPx() * metresPerPixel
        val magnitude = 10.0.pow(floor(log10(target.coerceAtLeast(0.1))))
        val bar = listOf(5.0, 2.0, 1.0).firstOrNull { it * magnitude <= target }?.times(magnitude) ?: magnitude
        val width = (bar / metresPerPixel).toFloat()
        val at = Offset(padding, size.height - 20.dp.toPx())
        val ink = if (basemap != null) Color(0xFF222222) else Color(0xFFF4F5F7)
        drawLine(ink, at, at.copy(x = at.x + width), 2.dp.toPx())
        drawIntoCanvas {
            val text = if (bar >= 1000) String.format(java.util.Locale.ROOT, "%.1f km", bar / 1000) else "${bar.toInt()} m"
            it.nativeCanvas.drawText(
                text,
                at.x,
                at.y - 6.dp.toPx(),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (basemap != null) android.graphics.Color.rgb(34, 34, 34) else android.graphics.Color.rgb(244, 245, 247)
                    textSize = scaleTextSize.toPx()
                },
            )
            if (basemap != null) RouteBasemapRenderer.drawAttribution(it.nativeCanvas, frame, basemap.attribution)
        }
    }
}
