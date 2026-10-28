package dev.trainingplus.feature.workouts

import dev.trainingplus.core.designsystem.BackdropPreset
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import dev.trainingplus.core.designsystem.OpenTrainingTextScale
import dev.trainingplus.core.model.AppLanguage

internal fun AppearanceOptions.title(language: AppLanguage) = appText(language, "Appearance", "Apariencia", "Aparença", "Aspetto")

internal fun AppearanceOptions.modeTitle(language: AppLanguage) = appText(language, "Mode", "Modo", "Mode", "Modalità")

internal fun AppearanceOptions.paletteTitle(language: AppLanguage) = appText(language, "Palette", "Paleta", "Paleta", "Tavolozza")

internal fun AppearanceOptions.textSizeTitle(language: AppLanguage) =
    appText(language, "Text size", "Tamaño de texto", "Mida del text", "Dimensione testo")

internal fun AppearanceOptions.backgroundTitle(language: AppLanguage) = appText(language, "Background", "Fondo", "Fons", "Sfondo")

internal fun AppearanceOptions.reset(language: AppLanguage) =
    appText(language, "Reset appearance", "Restablecer apariencia", "Restableix l’aparença", "Ripristina aspetto")

internal fun AppearanceOptions.textSizeHint(language: AppLanguage) =
    appText(
        language,
        "Works with your device font size.",
        "Se combina con el tamaño de fuente del dispositivo.",
        "Es combina amb la mida de lletra del dispositiu.",
        "Si combina con la dimensione carattere del dispositivo.",
    )

internal fun AppearanceOptions.modes(language: AppLanguage) =
    listOf(
        AppearanceOption("dark", appText(language, "Dark", "Oscuro", "Fosc", "Scuro")),
        AppearanceOption("light", appText(language, "Light", "Claro", "Clar", "Chiaro")),
        AppearanceOption("system", appText(language, "System", "Sistema", "Sistema", "Sistema")),
    )

internal fun AppearanceOptions.palettes(language: AppLanguage) =
    OpenTrainingPalette.entries.map { palette ->
        AppearanceOption(
            palette.key,
            when (palette) {
                OpenTrainingPalette.SIGNAL_ORANGE ->
                    appText(
                        language,
                        "Signal Orange",
                        "Naranja Señal",
                        "Taronja senyal",
                        "Arancione segnale",
                    )
                OpenTrainingPalette.ELECTRIC_CYAN ->
                    appText(
                        language,
                        "Electric Cyan",
                        "Cian Eléctrico",
                        "Cian elèctric",
                        "Ciano elettrico",
                    )
                OpenTrainingPalette.VOLT_LIME -> appText(language, "Volt Lime", "Lima Voltio", "Llima elèctrica", "Lime elettrico")
                OpenTrainingPalette.ULTRAVIOLET -> appText(language, "Ultraviolet", "Ultravioleta", "Ultraviolat", "Ultravioletto")
                OpenTrainingPalette.ROSE -> appText(language, "Rose", "Rosa", "Rosa", "Rosa")
                OpenTrainingPalette.MINT -> appText(language, "Mint", "Menta", "Menta", "Menta")
                OpenTrainingPalette.SKY -> appText(language, "Sky Blue", "Azul cielo", "Blau cel", "Azzurro cielo")
                OpenTrainingPalette.AMBER -> appText(language, "Amber", "Ámbar", "Ambre", "Ambra")
            },
        )
    }

internal fun AppearanceOptions.textSizes(language: AppLanguage) =
    OpenTrainingTextScale.entries.map { scale ->
        AppearanceOption(
            scale.key,
            when (scale) {
                OpenTrainingTextScale.COMPACT -> appText(language, "Compact", "Compacto", "Compacte", "Compatto")
                OpenTrainingTextScale.STANDARD -> appText(language, "Standard", "Estándar", "Estàndard", "Standard")
                OpenTrainingTextScale.LARGE -> appText(language, "Large", "Grande", "Gran", "Grande")
            },
        )
    }

internal fun AppearanceOptions.backgrounds(language: AppLanguage) =
    listOf(AppearanceOption(BackdropPreset.NONE_KEY, appText(language, "Plain", "Liso", "Llis", "Uniforme"))) +
        BackdropPreset.entries.map { preset ->
            AppearanceOption(
                preset.key,
                when (preset) {
                    BackdropPreset.CONTOUR_MESH ->
                        appText(language, "Contour mesh", "Malla de contorno", "Malla de contorns", "Reticolo di contorni")
                    BackdropPreset.VELOCITY_LINES ->
                        appText(language, "Velocity lines", "Líneas de velocidad", "Línies de velocitat", "Linee di velocità")
                    BackdropPreset.TOPOGRAPHIC_PULSE ->
                        appText(language, "Topographic pulse", "Pulso topográfico", "Pols topogràfic", "Impulso topografico")
                    BackdropPreset.PRISM_GRID ->
                        appText(language, "Prism grid", "Cuadrícula prisma", "Graella prismàtica", "Griglia prismatica")
                },
            )
        }
