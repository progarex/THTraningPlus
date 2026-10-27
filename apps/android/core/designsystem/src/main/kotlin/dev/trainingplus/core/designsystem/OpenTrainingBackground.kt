package dev.trainingplus.core.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb

/** Screen backdrop colours derived from the active theme roles. */
fun ColorScheme.backdropColors(): BackdropColors =
    BackdropColors.screen(
        background = background.toArgb(),
        accent = primary.toArgb(),
        secondary = tertiary.toArgb(),
        onBackground = onBackground.toArgb(),
        onBackgroundMuted = onSurfaceVariant.toArgb(),
    )

/**
 * Fills with `colorScheme.background` and draws the static [preset] (or nothing when `null`) behind
 * [content]. Content placed directly on it must use onBackground/onSurfaceVariant text; containers
 * above it (e.g. Scaffold) should use a transparent container colour so the backdrop stays visible.
 */
@Composable
fun OpenTrainingBackground(
    preset: BackdropPreset?,
    modifier: Modifier = Modifier,
    variant: BackdropVariant = BackdropVariant.SCREEN,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val background = scheme.background
    val colors = remember(scheme) { scheme.backdropColors() }
    Box(
        modifier =
            modifier.drawBehind {
                drawRect(background)
                if (preset != null) {
                    drawIntoCanvas {
                        BackdropRenderer.draw(it.nativeCanvas, preset, variant, size.width, size.height, colors, drawBase = false)
                    }
                }
            },
    ) {
        CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
            content()
        }
    }
}
