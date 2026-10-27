package dev.trainingplus.feature.workouts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.BackdropPreset
import dev.trainingplus.core.designsystem.OpenTrainingBackground
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import dev.trainingplus.core.designsystem.OpenTrainingTextScale
import dev.trainingplus.core.designsystem.OpenTrainingTheme

/** One selectable appearance value: [key] is the stored [AppPreferences] value. */
internal data class AppearanceOption(
    val key: String,
    val label: String,
)

/** Localised option lists for the appearance settings; pure so they can be unit tested. */
internal object AppearanceOptions {
    fun title(spanish: Boolean): String = wording(spanish, "Appearance", "Apariencia")

    fun modeTitle(spanish: Boolean): String = wording(spanish, "Mode", "Modo")

    fun paletteTitle(spanish: Boolean): String = wording(spanish, "Palette", "Paleta")

    fun textSizeTitle(spanish: Boolean): String = wording(spanish, "Text size", "Tama\u00f1o de texto")

    fun backgroundTitle(spanish: Boolean): String = wording(spanish, "Background", "Fondo")

    fun reset(spanish: Boolean): String = wording(spanish, "Reset appearance", "Restablecer apariencia")

    fun textSizeHint(spanish: Boolean): String =
        wording(
            spanish,
            "Works with your device font size.",
            "Se combina con el tama\u00f1o de fuente del dispositivo.",
        )

    fun modes(spanish: Boolean): List<AppearanceOption> =
        listOf(
            AppearanceOption("dark", wording(spanish, "Dark", "Oscuro")),
            AppearanceOption("light", wording(spanish, "Light", "Claro")),
            AppearanceOption("system", wording(spanish, "System", "Sistema")),
        )

    fun palettes(spanish: Boolean): List<AppearanceOption> =
        OpenTrainingPalette.entries.map { palette ->
            AppearanceOption(
                palette.key,
                when (palette) {
                    OpenTrainingPalette.SIGNAL_ORANGE -> wording(spanish, "Signal Orange", "Naranja Se\u00f1al")
                    OpenTrainingPalette.ELECTRIC_CYAN -> wording(spanish, "Electric Cyan", "Cian El\u00e9ctrico")
                    OpenTrainingPalette.VOLT_LIME -> wording(spanish, "Volt Lime", "Lima Voltio")
                    OpenTrainingPalette.ULTRAVIOLET -> wording(spanish, "Ultraviolet", "Ultravioleta")
                    OpenTrainingPalette.ROSE -> wording(spanish, "Rose", "Rosa")
                    OpenTrainingPalette.MINT -> wording(spanish, "Mint", "Menta")
                    OpenTrainingPalette.SKY -> wording(spanish, "Sky Blue", "Azul cielo")
                    OpenTrainingPalette.AMBER -> wording(spanish, "Amber", "Ámbar")
                },
            )
        }

    fun textSizes(spanish: Boolean): List<AppearanceOption> =
        OpenTrainingTextScale.entries.map { scale ->
            AppearanceOption(
                scale.key,
                when (scale) {
                    OpenTrainingTextScale.COMPACT -> wording(spanish, "Compact", "Compacto")
                    OpenTrainingTextScale.STANDARD -> wording(spanish, "Standard", "Est\u00e1ndar")
                    OpenTrainingTextScale.LARGE -> wording(spanish, "Large", "Grande")
                },
            )
        }

    fun backgrounds(spanish: Boolean): List<AppearanceOption> =
        listOf(AppearanceOption(BackdropPreset.NONE_KEY, wording(spanish, "Plain", "Liso"))) +
            BackdropPreset.entries.map { preset ->
                AppearanceOption(
                    preset.key,
                    when (preset) {
                        BackdropPreset.CONTOUR_MESH -> wording(spanish, "Contour mesh", "Malla de contorno")
                        BackdropPreset.VELOCITY_LINES -> wording(spanish, "Velocity lines", "L\u00edneas de velocidad")
                        BackdropPreset.TOPOGRAPHIC_PULSE -> wording(spanish, "Topographic pulse", "Pulso topogr\u00e1fico")
                        BackdropPreset.PRISM_GRID -> wording(spanish, "Prism grid", "Cuadr\u00edcula prisma")
                    },
                )
            }
}

/**
 * Appearance controls with live previews. Each tile renders its choice through a nested [OpenTrainingTheme]
 * or [OpenTrainingBackground], so what is shown is exactly what the app applies.
 *
 * [onPreferenceChange] receives `(key, value)` for the [AppPreferences] keys `theme`, `palette`, `textSize`
 * and `background`; [onReset] should persist [AppPreferences.resetAppearance].
 */
@Composable
internal fun AppearanceSettings(
    preferences: AppPreferences,
    spanish: Boolean,
    onPreferenceChange: (key: String, value: String) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val systemDark = isSystemInDarkTheme()
    val dark =
        when (preferences.theme) {
            "light" -> false
            "system" -> systemDark
            else -> true
        }
    Column(modifier.fillMaxWidth().testTag("appearance-settings"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(AppearanceOptions.title(spanish), style = MaterialTheme.typography.titleLarge)

        Section(AppearanceOptions.modeTitle(spanish)) {
            AppearanceOptions.modes(spanish).forEach { option ->
                val previewDark = option.key == "dark" || (option.key == "system" && systemDark)
                Tile(option, preferences.theme == option.key, enabled, "theme", onPreferenceChange) {
                    OpenTrainingTheme(previewDark, preferences.paletteChoice, preferences.textScale) {
                        Preview(preferences.backdrop)
                    }
                }
            }
        }

        Section(AppearanceOptions.paletteTitle(spanish)) {
            AppearanceOptions.palettes(spanish).forEach { option ->
                Tile(option, preferences.palette == option.key, enabled, "palette", onPreferenceChange) {
                    OpenTrainingTheme(dark, OpenTrainingPalette.fromKey(option.key), preferences.textScale) {
                        Preview(preferences.backdrop)
                    }
                }
            }
        }

        Section(AppearanceOptions.textSizeTitle(spanish)) {
            AppearanceOptions.textSizes(spanish).forEach { option ->
                Tile(option, preferences.textSize == option.key, enabled, "textSize", onPreferenceChange) {
                    OpenTrainingTheme(dark, preferences.paletteChoice, OpenTrainingTextScale.fromKey(option.key)) {
                        Box(
                            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Aa",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        Text(
            AppearanceOptions.textSizeHint(spanish),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Section(AppearanceOptions.backgroundTitle(spanish)) {
            AppearanceOptions.backgrounds(spanish).forEach { option ->
                Tile(option, preferences.background == option.key, enabled, "background", onPreferenceChange) {
                    OpenTrainingTheme(dark, preferences.paletteChoice, preferences.textScale) {
                        Preview(BackdropPreset.fromKey(option.key))
                    }
                }
            }
        }

        OpenTrainingOutlinedButton(
            onClick = onReset,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("appearance-reset"),
        ) { Text(AppearanceOptions.reset(spanish)) }
    }
}

// Options wrap instead of scrolling sideways: every choice stays visible at large font scales and reachable
// by the outer settings scroll (accessibility services and UI tests can't scroll a nested horizontal row into view).
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(
    title: String,
    tiles: @Composable () -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { tiles() }
}

@Composable
private fun Tile(
    option: AppearanceOption,
    selected: Boolean,
    enabled: Boolean,
    key: String,
    onPreferenceChange: (String, String) -> Unit,
    preview: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val outline =
        if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        }
    Column(
        Modifier
            .testTag("appearance-$key-${option.key}")
            .clip(shape)
            .selectable(selected, enabled = enabled, role = Role.RadioButton) {
                if (!selected) onPreferenceChange(key, option.key)
            }.semantics { contentDescription = option.label }
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(width = 96.dp, height = 64.dp).clip(shape).border(outline, shape)) { preview() }
        Text(
            option.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(96.dp),
        )
    }
}

/** Miniature screen: themed background, backdrop, a title line and an accent action. */
@Composable
private fun Preview(backdrop: BackdropPreset?) {
    OpenTrainingBackground(backdrop, Modifier.fillMaxSize()) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                Modifier
                    .size(width = 44.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground),
            )
            Box(
                Modifier
                    .size(width = 28.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}
