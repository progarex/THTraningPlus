package dev.trainingplus.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val Archivo =
    FontFamily(
        Font(R.font.archivo_medium, FontWeight.Medium),
        Font(R.font.archivo_extrabold, FontWeight.ExtraBold),
    )

val Inter =
    FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
    )

private fun display(
    size: Int,
    lineHeight: Double = 1.0,
) = TextStyle(
    fontFamily = Archivo,
    fontWeight = FontWeight.ExtraBold,
    fontSize = size.sp,
    lineHeight = (size * lineHeight).sp,
    letterSpacing = (-0.03).em,
)

/**
 * App text-size preference. Factors are applied to `sp` sizes, so Android's system font scale still
 * multiplies on top and accessibility settings are never overridden.
 */
enum class OpenTrainingTextScale(
    val key: String,
    val factor: Float,
) {
    COMPACT("compact", 0.92f),
    STANDARD("standard", 1f),
    LARGE("large", 1.12f),
    ;

    companion object {
        val Default = STANDARD

        fun fromKey(key: String?): OpenTrainingTextScale = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** Smallest size compact scaling may produce; base sizes already below it are kept unchanged. */
internal const val MIN_SCALED_TEXT_SP = 12f

/** Scales a base size, rounding to 0.5sp and never shrinking readable text below [MIN_SCALED_TEXT_SP]. */
internal fun scaledTextSize(
    base: Float,
    factor: Float,
): Float {
    val scaled = Math.round(base * factor * 2f) / 2f
    return if (factor >= 1f) maxOf(scaled, base) else maxOf(scaled, minOf(base, MIN_SCALED_TEXT_SP))
}

private fun TextStyle.scaled(factor: Float): TextStyle {
    if (factor == 1f) return this
    val base = fontSize.value
    val size = scaledTextSize(base, factor)
    return copy(fontSize = size.sp, lineHeight = (lineHeight.value * size / base).sp)
}

private val BaseTypography =
    Typography(
        displayLarge = display(48, 1.05),
        displayMedium = display(40, 1.05),
        displaySmall = display(32, 1.1),
        headlineLarge = display(28, 1.15),
        headlineMedium = display(24, 1.15),
        headlineSmall = display(20, 1.2),
        titleLarge =
            TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                lineHeight = 26.sp,
            ),
        titleMedium =
            TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp,
            ),
        titleSmall =
            TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
        bodyLarge =
            TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium =
            TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall =
            TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge =
            TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium =
            TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.06.em,
            ),
        labelSmall =
            TextStyle(
                fontFamily = Inter,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.06.em,
            ),
    )

/** Compact, purposeful type ramp: Archivo for display/headline numbers, Inter for reading text. */
fun openTrainingTypography(scale: OpenTrainingTextScale = OpenTrainingTextScale.STANDARD): Typography {
    val f = scale.factor
    return with(BaseTypography) {
        Typography(
            displayLarge = displayLarge.scaled(f),
            displayMedium = displayMedium.scaled(f),
            displaySmall = displaySmall.scaled(f),
            headlineLarge = headlineLarge.scaled(f),
            headlineMedium = headlineMedium.scaled(f),
            headlineSmall = headlineSmall.scaled(f),
            titleLarge = titleLarge.scaled(f),
            titleMedium = titleMedium.scaled(f),
            titleSmall = titleSmall.scaled(f),
            bodyLarge = bodyLarge.scaled(f),
            bodyMedium = bodyMedium.scaled(f),
            bodySmall = bodySmall.scaled(f),
            labelLarge = labelLarge.scaled(f),
            labelMedium = labelMedium.scaled(f),
            labelSmall = labelSmall.scaled(f),
        )
    }
}

val OpenTrainingTypography = openTrainingTypography()
val OpenTrainingScoreStyle = display(64).copy(fontFeatureSettings = "tnum")
