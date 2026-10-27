package dev.trainingplus.core.designsystem

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader

/**
 * Shared android.graphics renderer for [BackdropPreset]s, used by Compose screens and share-card bitmaps.
 * Paths and safe alphas are cached, so steady-state frames only replay prepared paths.
 */
object BackdropRenderer {
    private class Prepared(val tone: BackdropTone, val width: Float, val path: Path)

    private data class GeometryKey(val preset: BackdropPreset, val variant: BackdropVariant, val width: Int, val height: Int)

    private data class AlphaKey(val colors: BackdropColors, val variant: BackdropVariant)

    private const val CACHE_SIZE = 8
    private val geometryCache = lruCache<GeometryKey, List<Prepared>>()
    private val alphaCache = lruCache<AlphaKey, Int>()

    private fun <K, V> lruCache(): MutableMap<K, V> =
        object : LinkedHashMap<K, V>(CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?) = size > CACHE_SIZE
        }

    /** Contrast-protected layer alpha (0..255) that [draw] will use for these colours. */
    fun layerAlpha(
        colors: BackdropColors,
        variant: BackdropVariant,
    ): Int =
        synchronized(alphaCache) {
            alphaCache.getOrPut(AlphaKey(colors, variant)) { BackdropContrast.safeLayerAlpha(colors, variant.maxAlpha) }
        }

    /**
     * Draws the base fill (unless [drawBase] is false) and the preset lines into `0..width x 0..height`
     * of [canvas]. Lines are drawn opaque inside one layer composited at [layerAlpha], so no pixel can
     * exceed the contrast-safe opacity even where strokes overlap.
     */
    fun draw(
        canvas: Canvas,
        preset: BackdropPreset,
        variant: BackdropVariant,
        width: Float,
        height: Float,
        colors: BackdropColors,
        drawBase: Boolean = true,
    ) {
        if (width <= 0f || height <= 0f) return
        if (drawBase) {
            val base = Paint()
            if (colors.baseTop == colors.baseBottom) {
                base.color = colors.baseTop
            } else {
                base.shader = LinearGradient(0f, 0f, 0f, height, colors.baseTop, colors.baseBottom, Shader.TileMode.CLAMP)
            }
            canvas.drawRect(0f, 0f, width, height, base)
        }
        val alpha = layerAlpha(colors, variant)
        if (alpha == 0) return
        val strokes = prepared(preset, variant, width, height)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        val save = canvas.saveLayerAlpha(0f, 0f, width, height, alpha)
        for (stroke in strokes) {
            paint.color = colors.tone(stroke.tone)
            paint.strokeWidth = stroke.width
            canvas.drawPath(stroke.path, paint)
        }
        canvas.restoreToCount(save)
    }

    private fun prepared(
        preset: BackdropPreset,
        variant: BackdropVariant,
        width: Float,
        height: Float,
    ): List<Prepared> {
        val key = GeometryKey(preset, variant, width.toInt(), height.toInt())
        synchronized(geometryCache) { geometryCache[key] }?.let { return it }
        val built =
            BackdropGeometry.strokes(preset, variant, key.width.toFloat(), key.height.toFloat())
                .sortedBy { it.tone != BackdropTone.NEUTRAL }
                .map { stroke ->
                    val path = Path()
                    val p = stroke.points
                    path.moveTo(p[0], p[1])
                    var i = 2
                    while (i < p.size) {
                        path.lineTo(p[i], p[i + 1])
                        i += 2
                    }
                    if (stroke.closed) path.close()
                    Prepared(stroke.tone, stroke.width, path)
                }
        synchronized(geometryCache) { geometryCache[key] = built }
        return built
    }
}
