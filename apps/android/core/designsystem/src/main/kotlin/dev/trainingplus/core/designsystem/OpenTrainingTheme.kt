package dev.trainingplus.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/** Resolved appearance currently applied by [OpenTrainingTheme]. */
data class OpenTrainingAppearance(
    val darkTheme: Boolean,
    val palette: OpenTrainingPalette,
    val textScale: OpenTrainingTextScale,
)

val LocalOpenTrainingAppearance =
    staticCompositionLocalOf {
        OpenTrainingAppearance(true, OpenTrainingPalette.Default, OpenTrainingTextScale.Default)
    }

@Composable
fun OpenTrainingTheme(
    darkTheme: Boolean,
    palette: OpenTrainingPalette = OpenTrainingPalette.Default,
    textScale: OpenTrainingTextScale = OpenTrainingTextScale.Default,
    content: @Composable () -> Unit,
) {
    val colorScheme =
        remember(darkTheme, palette) {
            (if (darkTheme) HomeDesignColors.Dark else HomeDesignColors.Light).withPalette(palette, darkTheme).scheme()
        }
    val typography = remember(textScale) { homeTypography(textScale) }
    CompositionLocalProvider(LocalOpenTrainingAppearance provides OpenTrainingAppearance(darkTheme, palette, textScale)) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
