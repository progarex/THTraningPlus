package dev.trainingplus.feature.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.content.res.ResourcesCompat
import dev.trainingplus.core.designsystem.BackdropColors
import dev.trainingplus.core.designsystem.BackdropRenderer
import dev.trainingplus.core.designsystem.BackdropVariant
import kotlin.math.max
import kotlin.math.min
import dev.trainingplus.core.designsystem.R as BrandR

/** Graphics & Media Engineer: one deterministic geometry for preview, PNG and video overlay. */
object ShareCardRenderer {
    fun render(
        context: Context,
        data: ShareCardData,
        background: Background,
        ratio: AspectRatio,
        layout: ShareLayout,
        preview: Boolean = false,
        photo: Bitmap? = null,
        videoOverlay: Boolean = false,
        lowerResolution: Boolean = false,
        spanish: Boolean = false,
    ): Bitmap {
        require(layout in applicableLayouts(data))
        val (width, height) = ratio.dimensions(preview, lowerResolution)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(width.toFloat() / ratio.width, height.toFloat() / ratio.height)
            val w = ratio.width.toFloat()
            val h = ratio.height.toFloat()
            val resources = shareResources(context, spanish)
            val transparent = background.kind == BackgroundKind.TRANSPARENT && layout.overlay
            val media = background.kind == BackgroundKind.PHOTO || background.kind == BackgroundKind.VIDEO
            val ink = (transparent || media) && background.inkText
            val foreground = if (ink) CardContrast.INK else Color.WHITE
            // Accents follow the explicit palette; card sizes and text sizes never follow app appearance.
            val cardColors = BackdropColors.share(background.palette)
            val accent = cardColors.accent
            val highlight = cardColors.secondary
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val headline = ResourcesCompat.getFont(context, BrandR.font.archivo_extrabold)
            val body = ResourcesCompat.getFont(context, BrandR.font.inter_regular)
            if (!videoOverlay && !transparent) {
                canvas.drawColor(CardContrast.INK)
                // Logical card coordinates keep preview, PNG and video geometry identical at any output size.
                background.kind.backdrop?.let { preset ->
                    BackdropRenderer.draw(canvas, preset, BackdropVariant.SHARE, w, h, cardColors)
                }
                if (media && photo != null) drawPhoto(canvas, photo, RectF(0f, 0f, w, h), background)
            }
            if (media && background.scrim) {
                // Full-region bound is stronger than sparse text-only samples and covers every glyph.
                val samples =
                    if (background.kind == BackgroundKind.VIDEO || photo == null) {
                        listOf(
                            Color.WHITE,
                            Color.BLACK,
                        )
                    } else {
                        sampleColors(photo)
                    }
                val alpha = CardContrast.scrimAlpha(samples, ink)
                val scrimColor = if (ink) Color.WHITE else Color.BLACK
                paint.color = scrimColor
                paint.alpha = (alpha * 255).toInt().coerceAtMost(255)
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.alpha = 255
                val edgeColor = Color.argb(32, Color.red(scrimColor), Color.green(scrimColor), Color.blue(scrimColor))
                paint.shader = LinearGradient(0f, 0f, 0f, h, Color.TRANSPARENT, edgeColor, Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
            }
            val landscape = ratio == AspectRatio.LANDSCAPE
            val left = if (landscape) RectF(72f, 72f, w * .48f, h - 180f) else RectF(72f, 72f, w - 72f, h * .49f)
            val right = if (landscape) RectF(w * .54f, 72f, w - 72f, h - 180f) else RectF(72f, h * .52f, w - 72f, h - 190f)

            fun text(
                value: String,
                x: Float,
                y: Float,
                size: Float,
                available: Float,
                hero: Boolean = false,
                color: Int = foreground,
                minimum: Float = 14f,
            ) {
                paint.color = color
                paint.typeface = if (hero) headline else body
                paint.fontFeatureSettings = if (hero) "tnum" else ""
                paint.textSize = max(size, minimum)
                while (paint.measureText(value) > available && paint.textSize > minimum) paint.textSize = max(minimum, paint.textSize - 1f)
                val safe = value.replace('\n', ' ')
                var end = safe.length
                while (end > 0 && paint.measureText(safe.take(end) + if (end < safe.length) "…" else "") > available) end--
                if (layout.overlay) paint.setShadowLayer(3f, 0f, 2f, if (ink) Color.argb(60, 255, 255, 255) else Color.argb(140, 0, 0, 0))
                canvas.drawText(safe.take(end) + if (end < safe.length) "…" else "", x, y, paint)
                paint.clearShadowLayer()
            }

            fun ring(
                bounds: RectF,
                subtle: Boolean = false,
            ) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = if (subtle) 16f else 8f
                paint.strokeCap = Paint.Cap.ROUND
                paint.color = if (layout.overlay) foreground else accent
                paint.alpha = if (subtle) 24 else 255
                canvas.drawArc(bounds, 42f, 285f, false, paint)
                paint.style = Paint.Style.FILL
                paint.alpha = 255
            }

            fun title(bounds: RectF) {
                text(data.title, bounds.left, bounds.top + 52f, 48f, bounds.width(), true, minimum = 26f)
                text(data.date, bounds.left, bounds.top + 98f, 26f, bounds.width())
            }

            fun stats(bounds: RectF) {
                data.stats.take(3).forEachIndexed { index, stat ->
                    val cell = bounds.width() / 3f
                    text(stat.value, bounds.left + index * cell, bounds.top + 55f, 46f, cell - 20f, true)
                    text(stat.label, bounds.left + index * cell, bounds.top + 100f, 24f, cell - 20f)
                }
            }

            when (layout) {
                ShareLayout.SCORE_HERO -> {
                    title(left)
                    if (data.healthSource != null) {
                        text(
                            data.score,
                            left.left,
                            if (landscape) 330f else h * .29f,
                            130f,
                            left.width(),
                            true,
                            minimum = 44f,
                        )
                        val area = if (landscape) right else RectF(72f, h * .38f, w - 72f, h - 200f)
                        val cellWidth = area.width() / 2f
                        val cellHeight = area.height() / ((data.stats.size + 1) / 2).coerceAtLeast(1)
                        data.stats.forEachIndexed { index, stat ->
                            val x = area.left + index % 2 * cellWidth
                            val y = area.top + index / 2 * cellHeight
                            text(stat.label, x, y + 26f, 24f, cellWidth - 20f)
                            text(stat.value, x, y + 72f, 42f, cellWidth - 20f, true, minimum = 24f)
                        }
                    } else {
                        val frame =
                            if (landscape) {
                                RectF(
                                    left.left,
                                    220f,
                                    left.right,
                                    870f,
                                )
                            } else {
                                RectF(130f, h * .22f, w - 130f, h * .22f + min(700f, h * .48f))
                            }
                        ring(frame)
                        text(data.score, frame.left + 36f, frame.centerY() + 34f, 160f, frame.width() - 72f, true, minimum = 48f)
                        val support = if (landscape) right else RectF(72f, frame.bottom + 45f, w - 72f, h - 190f)
                        text(data.supporting, support.left, support.top + 38f, 30f, support.width())
                        if (data.personalRecord) {
                            text(
                                "PR",
                                support.left,
                                support.top + 100f,
                                42f,
                                support.width(),
                                true,
                                highlight,
                            )
                        }
                        if (landscape) stats(RectF(right.left, right.top + 250f, right.right, right.bottom))
                        if (support.top + 160f < h - 190f) text(data.notes, support.left, support.top + 160f, 26f, support.width())
                    }
                }
                ShareLayout.BREAKDOWN -> {
                    title(left)
                    text(data.score, left.left, left.top + 210f, 110f, left.width(), true, minimum = 44f)
                    ring(RectF(left.left, left.top + 250f, left.left + 280f, left.top + 530f), true)
                    val area = if (landscape) right else RectF(72f, 400f, w - 72f, h - 260f)
                    val plan = planBreakdown(data.rows, area.height())
                    plan.rows.forEachIndexed { index, row ->
                        val y = area.top + (index + 1) * plan.textSize * 2.4f
                        text(row.label, area.left, y - plan.textSize, plan.textSize, area.width() * .48f)
                        text(row.value, area.left + area.width() * .5f, y - plan.textSize, plan.textSize, area.width() * .5f)
                        text(row.detail, area.left, y, plan.textSize * .75f, area.width())
                    }
                    if (plan.omitted > 0) {
                        text(
                            resources.getString(R.string.studio_more, plan.omitted),
                            area.left,
                            area.bottom,
                            28f,
                            area.width(),
                        )
                    }
                    text(data.supporting, area.left, h - 200f, 26f, area.width())
                    if (data.personalRecord) text("PR", w - 200f, h - 200f, 32f, 128f, true, highlight)
                }
                ShareLayout.SPLITS -> {
                    title(left)
                    text(data.score, left.left, left.top + 220f, 120f, left.width(), true, minimum = 44f)
                    val area = if (landscape) right else RectF(72f, 420f, w - 72f, h - 220f)
                    val values = data.splits.filter { it.seconds > 0 && it.seconds.isFinite() }
                    val visible = values.take(((area.height() - 40f) / 68f).toInt().coerceAtLeast(1))
                    val largest = values.maxOfOrNull { it.seconds } ?: 1.0
                    val fastest = values.minOfOrNull { it.seconds }
                    visible.forEachIndexed { index, split ->
                        val y = area.top + index * 68f
                        paint.color = if (split.seconds == fastest) accent else foreground
                        paint.alpha = 100
                        canvas.drawRoundRect(
                            RectF(area.left, y, area.left + (area.width() * split.seconds / largest).toFloat(), y + 48f),
                            8f,
                            8f,
                            paint,
                        )
                        paint.alpha = 255
                        text("${split.label} · ${duration(split.seconds.toLong())}", area.left + 12f, y + 35f, 28f, area.width() - 24f)
                    }
                    if (visible.size < values.size) {
                        text(
                            resources.getString(R.string.studio_more, values.size - visible.size),
                            area.left,
                            area.bottom,
                            26f,
                            area.width(),
                        )
                    }
                }
                ShareLayout.ROUTE -> {
                    val frame = if (landscape) RectF(72f, 72f, w * .55f, h - 190f) else RectF(72f, 220f, w - 72f, h - 420f)
                    if (landscape) title(right) else title(left)
                    paint.color = foreground
                    paint.alpha = 18
                    canvas.drawRoundRect(frame, 42f, 42f, paint)
                    paint.alpha = 255
                    drawRoute(
                        canvas,
                        data.route,
                        RectF(frame.left + 36f, frame.top + 36f, frame.right - 36f, frame.bottom - 36f),
                        accent,
                        basemap = data.basemap,
                        basemapClip = frame,
                    )
                    if (data.route.isEmpty()) {
                        text(
                            resources.getString(R.string.share_result_no_trace),
                            frame.left + 24f,
                            frame.centerY(),
                            30f,
                            frame.width() - 48f,
                        )
                    }
                    val area = if (landscape) RectF(right.left, 340f, right.right, 700f) else RectF(72f, h - 350f, w - 72f, h - 190f)
                    text(data.score, area.left, area.top, 100f, area.width(), true, minimum = 44f)
                    stats(RectF(area.left, area.top + 30f, area.right, area.bottom))
                    text(data.supporting, area.left, if (landscape) 740f else h - 200f, 24f, area.width())
                }
                ShareLayout.OVERLAY_MINIMAL -> {
                    val area = if (landscape) left else RectF(72f, h * .30f, w - 72f, h - 220f)
                    text(data.title.uppercase(), area.left, area.top + 50f, 34f, area.width())
                    text(data.score, area.left, area.top + 250f, 180f, area.width(), true, minimum = 48f)
                    text(
                        data.supporting + if (data.personalRecord) " · PR" else "",
                        if (landscape) right.left else area.left,
                        if (landscape) right.centerY() else area.top + 325f,
                        30f,
                        if (landscape) right.width() else area.width(),
                    )
                }
                ShareLayout.OVERLAY_STATS -> {
                    val area = if (landscape) left else RectF(120f, 100f, w - 120f, h * .6f)
                    if (data.gps) {
                        drawRoute(
                            canvas,
                            data.route,
                            area,
                            foreground,
                            2f,
                        )
                    } else {
                        ring(RectF(area.left + 80f, area.top + 20f, area.right - 80f, area.bottom - 40f))
                    }
                    val strip = if (landscape) RectF(right.left, 350f, right.right, 650f) else RectF(72f, h - 390f, w - 72f, h - 190f)
                    text(data.title, strip.left, strip.top - 30f, 30f, strip.width())
                    stats(strip)
                }
            }
            val logo =
                requireNotNull(
                    ResourcesCompat.getDrawable(
                        resources,
                        if (ink) BrandR.drawable.logo_horizontal else BrandR.drawable.logo_horizontal_white,
                        context.theme,
                    ),
                )
            val logoWidth = min(420f, w * .35f)
            val logoHeight = logoWidth * logo.intrinsicHeight / logo.intrinsicWidth.coerceAtLeast(1)
            val save = canvas.save()
            canvas.translate(72f, h - 68f - logoHeight)
            if (ink && !transparent) {
                paint.color = Color.WHITE
                canvas.drawRoundRect(RectF(-12f, -12f, logoWidth + 12f, logoHeight + 12f), 12f, 12f, paint)
            }
            logo.setBounds(0, 0, logoWidth.toInt(), logoHeight.toInt())
            logo.draw(canvas)
            canvas.restoreToCount(save)
            data.healthSource?.let { text(it, w * .48f, h - 110f, 26f, w * .52f - 72f) }
            data.clubProvenance?.let { club ->
                val brandLeft = w * .48f
                val brandTop = h - 150f
                val imageSize = 64f
                val image = club.logoSnapshot?.let(ClubLogoImages::decode)
                if (image != null) {
                    try {
                        canvas.drawBitmap(image, null, RectF(brandLeft, brandTop, brandLeft + imageSize, brandTop + imageSize), paint)
                    } finally {
                        image.recycle()
                    }
                } else {
                    text(clubInitials(club.clubName), brandLeft, brandTop + 46f, 34f, imageSize, true)
                }
                text(club.clubName, brandLeft + 80f, brandTop + 28f, 26f, w - brandLeft - 152f)
                text(club.date, brandLeft + 80f, brandTop + 62f, 22f, w - brandLeft - 152f)
            }
            return bitmap
        } catch (exception: Throwable) {
            bitmap.recycle()
            throw exception
        }
    }

    fun drawPhoto(
        canvas: Canvas,
        photo: Bitmap,
        bounds: RectF,
        background: Background,
    ) {
        val scale = max(bounds.width() / photo.width, bounds.height() / photo.height) * background.zoom.coerceIn(1f, 4f)
        val width = photo.width * scale
        val height = photo.height * scale
        val x = bounds.centerX() - width / 2 + background.panX.coerceIn(-1f, 1f) * (width - bounds.width()) / 2
        val y = bounds.centerY() - height / 2 + background.panY.coerceIn(-1f, 1f) * (height - bounds.height()) / 2
        canvas.drawBitmap(photo, null, RectF(x, y, x + width, y + height), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    fun sampleColors(bitmap: Bitmap): List<Int> {
        // Per-channel extrema form conservative sRGB bounds, including tiny bright details.
        var minR = 255
        var minG = 255
        var minB = 255
        var maxR = 0
        var maxG = 0
        var maxB = 0
        val pixels = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(pixels, 0, bitmap.width, 0, y, bitmap.width, 1)
            pixels.forEach { pixel ->
                minR = min(minR, Color.red(pixel))
                maxR = max(maxR, Color.red(pixel))
                minG = min(minG, Color.green(pixel))
                maxG = max(maxG, Color.green(pixel))
                minB = min(minB, Color.blue(pixel))
                maxB = max(maxB, Color.blue(pixel))
            }
        }
        return listOf(Color.rgb(minR, minG, minB), Color.rgb(maxR, maxG, maxB))
    }

    /** Shared Web Mercator fit; frozen basemap tiles (if any) are drawn beneath with attribution. */
    fun drawRoute(
        canvas: Canvas,
        segments: List<List<RoutePoint>>,
        bounds: RectF,
        color: Int,
        stroke: Float = 7f,
        basemap: FrozenBasemap? = null,
        basemapClip: RectF = bounds,
    ) {
        val points = segments.flatten()
        if (points.size < 2) return
        val viewport =
            RouteViewport.fit(
                segments,
                bounds.left,
                bounds.top,
                bounds.width(),
                bounds.height(),
                basemap?.zoom ?: BasemapPlanner.plan(segments)?.zoom ?: BasemapPlanner.MAX_ZOOM,
            ) ?: return
        if (basemap != null) RouteBasemapRenderer.drawTiles(canvas, basemap, viewport, basemapClip)
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
        val paths =
            segments.map { segment ->
                Path().apply {
                    segment.forEachIndexed { index, point ->
                        val x = viewport.x(point.longitude)
                        val y = viewport.y(point.latitude)
                        if (index == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
            }
        if (basemap != null) {
            // White casing keeps the route legible over light and dark map features.
            paint.color = Color.WHITE
            paint.strokeWidth = stroke * 1.8f
            paths.forEach { canvas.drawPath(it, paint) }
        }
        paint.color = color
        paint.strokeWidth = stroke
        paths.forEach { canvas.drawPath(it, paint) }
        if (basemap != null) RouteBasemapRenderer.drawAttribution(canvas, basemapClip, basemap.attribution)
    }
}

internal fun duration(seconds: Long): String = dev.trainingplus.core.domain.ScoreRules.clock(seconds)
