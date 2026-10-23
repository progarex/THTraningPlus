package dev.trainingplus.feature.gps

import android.graphics.Paint
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

internal data class MapCoordinate(val latitude: Double, val longitude: Double, val pace: Double? = null)

private const val ROUTE_STYLE = """
{"version":8,"sources":{},"layers":[
{"id":"neutral","type":"background","paint":{"background-color":"#0B1220"}}
]}
"""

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

@Composable
internal fun PrivateRouteMap(
    segments: List<List<MapCoordinate>>,
    colorPace: Boolean,
    canvasOnly: Boolean,
    description: String,
    onFailure: (Throwable) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var unavailable by remember { mutableStateOf(false) }
    val mapView =
        remember(context, canvasOnly, unavailable) {
            if (canvasOnly || unavailable) {
                null
            } else {
                try {
                    MapLibre.getInstance(context)
                    MapView(context).apply { onCreate(Bundle()) }
                } catch (failure: RuntimeException) {
                    Log.e("PrivateRouteMap", "Native map unavailable; displaying offline route canvas", failure)
                    onFailure(failure)
                    null
                } catch (failure: UnsatisfiedLinkError) {
                    Log.e("PrivateRouteMap", "Native map library unavailable; displaying offline route canvas", failure)
                    onFailure(failure)
                    null
                }
            }
        }
    DisposableEffect(mapView, lifecycle) {
        var started = false
        var resumed = false
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START ->
                        if (!started) {
                            mapView?.onStart()
                            started = true
                        }
                    Lifecycle.Event.ON_RESUME ->
                        if (!resumed) {
                            mapView?.onResume()
                            resumed = true
                        }
                    Lifecycle.Event.ON_PAUSE ->
                        if (resumed) {
                            mapView?.onPause()
                            resumed = false
                        }
                    Lifecycle.Event.ON_STOP ->
                        if (started) {
                            mapView?.onStop()
                            started = false
                        }
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (resumed) mapView?.onPause()
            if (started) mapView?.onStop()
            mapView?.onDestroy()
        }
    }
    val accessible = modifier.semantics { contentDescription = description }
    if (mapView == null) {
        RouteCanvas(segments, colorPace, accessible)
    } else {
        val paces = segments.flatten().mapNotNull { it.pace }
        val minimum = paces.minOrNull() ?: 0.0
        val maximum = paces.maxOrNull() ?: 1.0
        val features =
            segments.flatMap { segment ->
                segment.zipWithNext { a, b ->
                    Feature.fromGeometry(
                        LineString.fromLngLats(
                            listOf(Point.fromLngLat(a.longitude, a.latitude), Point.fromLngLat(b.longitude, b.latitude)),
                        ),
                    ).apply {
                        val color = routeColor(b.pace, colorPace, minimum, maximum)
                        addStringProperty("color", String.format("#%06X", color and 0xFFFFFF))
                    }
                }
            }
        val collection = FeatureCollection.fromFeatures(features)
        val endpoints =
            segments.filter { it.isNotEmpty() }.flatMap {
                listOf(
                    Feature.fromGeometry(Point.fromLngLat(it.first().longitude, it.first().latitude)).apply {
                        addStringProperty("color", "#F4F5F7")
                    },
                    Feature.fromGeometry(Point.fromLngLat(it.last().longitude, it.last().latitude)).apply {
                        addStringProperty("color", "#FF5426")
                    },
                )
            }
        AndroidView(
            factory = {
                mapView.addOnDidFailLoadingMapListener { reason ->
                    onFailure(IllegalStateException("Native map failed: $reason; offline route canvas is available"))
                    unavailable = true
                }
                mapView
            },
            modifier = accessible,
            update = { view ->
                view.getMapAsync { map ->
                    fun update(style: Style) {
                        val source = style.getSourceAs<GeoJsonSource>("private-route")
                        if (source == null) {
                            style.addSource(GeoJsonSource("private-route", collection))
                            style.addLayer(
                                LineLayer("route-line", "private-route").withProperties(
                                    PropertyFactory.lineColor(Expression.get("color")),
                                    PropertyFactory.lineWidth(5f),
                                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                                ),
                            )
                            style.addSource(GeoJsonSource("private-endpoints", FeatureCollection.fromFeatures(endpoints)))
                            style.addLayer(
                                CircleLayer("route-endpoints", "private-endpoints").withProperties(
                                    PropertyFactory.circleColor(Expression.get("color")),
                                    PropertyFactory.circleRadius(5f),
                                    PropertyFactory.circleStrokeWidth(2f),
                                    PropertyFactory.circleStrokeColor("#FF5426"),
                                ),
                            )
                            val all = segments.flatten()
                            if (all.distinctBy { it.latitude to it.longitude }.size >= 2) {
                                val bounds = LatLngBounds.Builder().includes(all.map { LatLng(it.latitude, it.longitude) }).build()
                                map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 48))
                            } else {
                                all.firstOrNull()?.let {
                                    map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), 15.0))
                                }
                            }
                        } else {
                            source.setGeoJson(collection)
                            style.getSourceAs<GeoJsonSource>("private-endpoints")?.setGeoJson(FeatureCollection.fromFeatures(endpoints))
                        }
                    }
                    val style = map.style
                    if (style == null) map.setStyle(Style.Builder().fromJson(ROUTE_STYLE), ::update) else update(style)
                }
            },
        )
    }
}

@Composable
private fun RouteCanvas(
    segments: List<List<MapCoordinate>>,
    colorPace: Boolean,
    modifier: Modifier,
) {
    val all = segments.flatten()
    val origin = all.firstOrNull()?.longitude ?: 0.0
    val projected =
        segments.map { segment ->
            segment.map {
                val longitude = ((it.longitude - origin + 540) % 360 - 180) * PI / 180
                val latitude = it.latitude.coerceIn(-85.051128, 85.051128) * PI / 180
                Triple(6_371_000.0 * longitude, 6_371_000.0 * ln(tan(PI / 4 + latitude / 2)), it.pace)
            }
        }
    val flat = projected.flatten()
    val left = flat.minOfOrNull { it.first } ?: 0.0
    val right = flat.maxOfOrNull { it.first } ?: 1.0
    val bottom = flat.minOfOrNull { it.second } ?: 0.0
    val top = flat.maxOfOrNull { it.second } ?: 1.0
    val paces = all.mapNotNull { it.pace }
    val minimum = paces.minOrNull() ?: 0.0
    val maximum = paces.maxOrNull() ?: 1.0
    Canvas(modifier.fillMaxSize()) {
        drawRect(Color(0xFF0B1220))
        val padding = 28.dp.toPx()
        val spanX = (right - left).coerceAtLeast(1.0)
        val spanY = (top - bottom).coerceAtLeast(1.0)
        val scale = minOf((size.width - 2 * padding) / spanX, (size.height - 2 * padding) / spanY).coerceAtLeast(0.001)

        fun coordinate(value: Triple<Double, Double, Double?>) =
            Offset(
                (size.width / 2 + (value.first - (left + right) / 2) * scale).toFloat(),
                (size.height / 2 - (value.second - (top + bottom) / 2) * scale).toFloat(),
            )
        projected.forEach { segment ->
            segment.zipWithNext().forEach { (a, b) ->
                drawLine(Color(routeColor(b.third, colorPace, minimum, maximum)), coordinate(a), coordinate(b), 4.dp.toPx())
            }
            segment.firstOrNull()?.let { drawCircle(Color(0xFFF4F5F7), 5.dp.toPx(), coordinate(it)) }
            segment.lastOrNull()?.let { drawCircle(Color(0xFFFF5426), 5.dp.toPx(), coordinate(it)) }
        }
        val latitude = (all.map { it.latitude }.average().takeIf { it.isFinite() } ?: 0.0) * PI / 180
        val metresPerPixel = cos(latitude).coerceAtLeast(0.01) / scale
        val target = 90.dp.toPx() * metresPerPixel
        val magnitude = 10.0.pow(floor(log10(target.coerceAtLeast(0.1))))
        val bar = listOf(5.0, 2.0, 1.0).firstOrNull { it * magnitude <= target }?.times(magnitude) ?: magnitude
        val width = (bar / metresPerPixel).toFloat()
        val at = Offset(padding, size.height - 20.dp.toPx())
        drawLine(Color(0xFFF4F5F7), at, at.copy(x = at.x + width), 2.dp.toPx())
        drawIntoCanvas {
            val text = if (bar >= 1000) String.format("%.1f km", bar / 1000) else "${bar.toInt()} m"
            it.nativeCanvas.drawText(
                text,
                at.x,
                at.y - 6.dp.toPx(),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.rgb(244, 245, 247)
                    textSize = 12.sp.toPx()
                },
            )
        }
    }
}
