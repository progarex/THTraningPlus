package dev.trainingplus.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Semantic accent palettes. Every palette keeps the Ink/Chalk neutrals and only swaps the accent roles,
 * so text and surface contrast stay identical across palettes. Contrast is verified in OpenTrainingPaletteTest.
 */
enum class OpenTrainingPalette(
    val key: String,
    internal val darkAccent: Color,
    internal val lightAccent: Color,
    internal val onLightAccent: Color,
    internal val highlight: Color,
) {
    SIGNAL_ORANGE("signal", OpenTrainingColors.Signal, OpenTrainingColors.Signal, OpenTrainingColors.Ink, OpenTrainingColors.Volt),
    ELECTRIC_CYAN("cyan", OpenTrainingColors.Cyan, OpenTrainingColors.CyanDeep, OpenTrainingColors.Ink, OpenTrainingColors.Volt),
    VOLT_LIME("volt", OpenTrainingColors.Volt, OpenTrainingColors.VoltDeep, OpenTrainingColors.Ink, OpenTrainingColors.Signal),
    ULTRAVIOLET(
        "ultraviolet",
        OpenTrainingColors.Ultraviolet,
        OpenTrainingColors.UltravioletDeep,
        OpenTrainingColors.White,
        OpenTrainingColors.Volt,
    ),
    ROSE("rose", Color(0xFFFF8BA7), Color(0xFFB02A55), Color.White, OpenTrainingColors.Volt),
    MINT("mint", Color(0xFF75E6BC), Color(0xFF147354), Color.White, OpenTrainingColors.Volt),
    SKY("sky", Color(0xFF8BB8FF), Color(0xFF2454AD), Color.White, OpenTrainingColors.Volt),
    AMBER("amber", Color(0xFFF6CF65), Color(0xFF9A6300), Color.White, OpenTrainingColors.Cyan),
    ;

    /** Share-card accent (ARGB) drawn over the always-dark Ink card base; >= 3:1 against Ink. */
    val shareAccent: Int get() = darkAccent.toArgb()

    /** Share-card secondary highlight (ARGB), e.g. PR badges; >= 3:1 against Ink and distinct from [shareAccent]. */
    val shareHighlight: Int get() = highlight.toArgb()

    /** Accent shown in previews and swatches for the given mode. */
    fun accent(darkTheme: Boolean): Color = if (darkTheme) darkAccent else lightAccent

    fun colorScheme(darkTheme: Boolean): ColorScheme =
        if (darkTheme) {
            OpenTrainingDarkColors.copy(
                primary = darkAccent,
                onPrimary = OpenTrainingColors.Ink,
                inversePrimary = lightAccent,
                tertiary = highlight,
                onTertiary = OpenTrainingColors.Ink,
            )
        } else {
            OpenTrainingLightColors.copy(
                primary = lightAccent,
                onPrimary = onLightAccent,
                inversePrimary = darkAccent,
                tertiary = highlight,
                onTertiary = OpenTrainingColors.Ink,
            )
        }

    companion object {
        val Default = SIGNAL_ORANGE

        fun fromKey(key: String?): OpenTrainingPalette = entries.firstOrNull { it.key == key } ?: Default
    }
}
