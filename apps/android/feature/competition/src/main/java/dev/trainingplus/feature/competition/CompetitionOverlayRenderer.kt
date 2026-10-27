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
    ) {
        val layout = CompetitionOverlayLayout(height, position)
        panel(canvas, layout.identity)
        paint.color = signal
        canvas.drawRoundRect(RectF(28f, 44f, 32f, 116f), 2f, 2f, paint)
        text(canvas, labels.athlete, 48f, 62f, 25f, 624f, hero = true)
        text(canvas, labels.category, 48f, 88f, 18f, 624f)
        text(canvas, labels.workout, 48f, 114f, 19f, 624f)

        val timer = layout.timer
        panel(canvas, timer)
        paint.color = signal
        canvas.drawRoundRect(RectF(timer.left + 16f, timer.top + 16f, timer.left + 22f, timer.top + 28f), 3f, 3f, paint)
        text(canvas, labels.phases[reading.phase.ordinal], timer.left + 30f, timer.top + 28f, 17f, 280f)
        text(canvas, overlayTimerText(reading), timer.left + 16f, timer.top + 79f, 42f, 294f, hero = true)
        text(canvas, interval ?: labels.workout, timer.left + 16f, timer.top + 108f, 16f, 294f)

        panel(canvas, layout.footer)
        val logoWidth = minOf(192f, 28f * logo.intrinsicWidth / logo.intrinsicHeight.coerceAtLeast(1))
        val logoHeight = logoWidth * logo.intrinsicHeight / logo.intrinsicWidth.coerceAtLeast(1)
        canvas.save()
        canvas.translate((720f - logoWidth) / 2, layout.footer.top + (40f - logoHeight) / 2)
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
    ) {
        paint.color = Color.WHITE
        paint.typeface = if (hero) headline else body
        paint.fontFeatureSettings = "tnum"
        paint.textSize = size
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
