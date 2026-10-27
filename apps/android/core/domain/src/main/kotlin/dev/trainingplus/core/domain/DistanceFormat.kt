package dev.trainingplus.core.domain

import java.util.Locale
import kotlin.math.ceil

object DistanceFormat {
    fun wholeMetres(metres: Double): Double {
        require(metres.isFinite() && metres >= 0) { "Distance must be finite and non-negative." }
        return ceil(metres)
    }

    fun display(
        metres: Double,
        spanish: Boolean = false,
    ): String {
        val rounded = wholeMetres(metres)
        return if (rounded >= 1000) {
            String.format(if (spanish) Locale.forLanguageTag("es") else Locale.UK, "%.2f km", rounded / 1000)
        } else {
            "${rounded.toLong()} m"
        }
    }
}
