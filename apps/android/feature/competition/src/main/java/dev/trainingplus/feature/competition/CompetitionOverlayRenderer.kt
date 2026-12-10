package dev.trainingplus.feature.competition

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import dev.trainingplus.core.designsystem.R as BrandR

/** Same bundled typography, ink/signal palette and footer mark as sharing images. */
internal class CompetitionOverlayRenderer(context: Context) {
    private val headline = checkNotNull(ResourcesCompat.getFont(context, BrandR.font.archivo_extrabold))
    private val body = checkNotNull(ResourcesCompat.getFont(context, BrandR.font.inter_regular))
    private val logo = checkNotNull(ContextCompat.getDrawable(context, BrandR.drawable.logo_horizontal_white)).mutate()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = 0xF20B1220.toInt()
    private val signal = 0xFFFF5426.toInt()

    fun draw(
        canvas: Canvas,
        height: Float,
        position: CompetitionTimerPosition,
        labels: OverlayLabels,
        reading: ClockReading,
        interval: String?,
        options: CompetitionOverlayOptions = CompetitionOverlayOptions(),
    ) {
        val layout = CompetitionOverlayLayout(height, position, options, labels.category.isNotBlank())
        val identity = layout.identity
        if (options.identityBackground) panel(canvas, identity)
        canvas.save()
        canvas.translate(identity.left, identity.top)
        canvas.scale(options.identitySize.scale, options.identitySize.scale)
        val identityRight = options.identityPosition.isRightAligned
        val identityPadding = OVERLAY_TEXT_PADDING / options.identitySize.scale
        val identityX = if (identityRight) 440f - identityPadding else identityPadding
        val identityWidth = 440f - 2 * identityPadding
        if (options.identityBackground) {
            paint.color = signal
            val lineLeft = if (identityRight) 436f else 0f
            canvas.drawRoundRect(RectF(lineLeft, 16f, lineLeft + 4f, identity.height / options.identitySize.scale - 16f), 2f, 2f, paint)
        }
        text(canvas, labels.athlete, identityX, 34f, 25f, identityWidth, hero = true, alignRight = identityRight)
        if (labels.category.isNotBlank()) text(canvas, labels.category, identityX, 60f, 18f, identityWidth, alignRight = identityRight)
        text(canvas, labels.workout, identityX, if (labels.category.isNotBlank()) 86f else 60f, 19f, identityWidth, alignRight = identityRight)
        canvas.restore()

        val timer = layout.timer
        if (options.timerBackground) panel(canvas, timer)
        canvas.save()
        canvas.translate(timer.left, timer.top)
        canvas.scale(options.timerSize.scale, options.timerSize.scale)
        val timerRight = position.isRightAligned
        val timerPadding = OVERLAY_TEXT_PADDING / options.timerSize.scale
        val timerX = if (timerRight) 326f - timerPadding else timerPadding
        val timerWidth = 326f - 2 * timerPadding
        if (options.timerBackground) {
            paint.color = signal
            val dotLeft = if (timerRight) 326f - timerPadding * .65f else timerPadding * .35f
            canvas.drawRoundRect(RectF(dotLeft, 16f, dotLeft + timerPadding * .30f, 28f), 2f, 2f, paint)
        }
        text(canvas, labels.phases[reading.phase.ordinal], timerX, 28f, 17f, timerWidth, alignRight = timerRight)
        text(canvas, overlayTimerText(reading), timerX, 79f, 42f, timerWidth, hero = true, alignRight = timerRight)
        text(canvas, interval ?: labels.workout, timerX, 108f, 16f, timerWidth, alignRight = timerRight)
        canvas.restore()

        val logoWidth = minOf(layout.logo.width, layout.logo.height * logo.intrinsicWidth / logo.intrinsicHeight.coerceAtLeast(1))
        val logoHeight = logoWidth * logo.intrinsicHeight / logo.intrinsicWidth.coerceAtLeast(1)
        canvas.save()
        canvas.translate(layout.logo.right - logoWidth, layout.logo.bottom - logoHeight)
        logo.setBounds(0, 0, logoWidth.toInt(), logoHeight.toInt())
        logo.draw(canvas)
        canvas.restore()
    }

    private fun panel(
        canvas: Canvas,
        box: OverlayBox,
    ) {
        paint.color = ink
        canvas.drawRoundRect(RectF(box.left, box.top, box.right, box.bottom), 14f, 14f, paint)
    }

    private fun text(
        canvas: Canvas,
        value: String,
        x: Float,
        baseline: Float,
        size: Float,
        width: Float,
        hero: Boolean = false,
        alignRight: Boolean = false,
    ) {
        paint.color = Color.WHITE
        paint.typeface = if (hero) headline else body
        paint.fontFeatureSettings = "tnum"
        paint.textSize = size
        paint.textAlign = if (alignRight) Paint.Align.RIGHT else Paint.Align.LEFT
        val safe = value.replace('\n', ' ').replace('\r', ' ')
        if (hero) {
            while (paint.measureText(safe) > width && paint.textSize > size * .8f) paint.textSize -= 1f
        }
        var end = safe.length
        while (end > 0 && paint.measureText(safe.take(end) + if (end < safe.length) "…" else "") > width) {
            end -= Character.charCount(safe.codePointBefore(end))
        }
        canvas.drawText(safe.take(end) + if (end < safe.length) "…" else "", x, baseline, paint)
    }
}
