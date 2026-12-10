package dev.trainingplus.feature.workouts

import dev.trainingplus.core.designsystem.BackdropPreset
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import dev.trainingplus.core.designsystem.OpenTrainingTextScale
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.LibraryJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class AppPreferences(val values: JsonObject = JsonObject(emptyMap())) {
    val unit: String get() = value(UNIT, "kg")
    val theme: String get() = value(THEME, "dark")
    val locale: String get() = value(LOCALE, "en")
    val language: AppLanguage get() = AppLanguage.fromTag(locale)
    val palette: String get() = value(PALETTE, OpenTrainingPalette.Default.key)
    val textSize: String get() = value(TEXT_SIZE, OpenTrainingTextScale.Default.key)
    val background: String get() = value(BACKGROUND, BackdropPreset.NONE_KEY)
    val appGuideSeen: Boolean get() = value(APP_GUIDE, "pending") == "seen"
    val workoutGuideSeen: Boolean get() = value(WORKOUT_GUIDE, "pending") == "seen"

    val paletteChoice: OpenTrainingPalette get() = OpenTrainingPalette.fromKey(palette)
    val textScale: OpenTrainingTextScale get() = OpenTrainingTextScale.fromKey(textSize)

    /** Screen backdrop, or null when the user chose a plain background. */
    val backdrop: BackdropPreset? get() = BackdropPreset.fromKey(background)

    init {
        for ((key, allowed) in ALLOWED) {
            require(value(key, allowed.first()) in allowed) { "Unsupported setting value: $key" }
        }
    }

    private fun value(
        key: String,
        default: String,
    ): String =
        values[key]?.let {
            require(it is JsonPrimitive && it.isString) { "Invalid setting: $key" }
            it.jsonPrimitive.content
        } ?: default

    fun update(
        key: String,
        value: String,
    ): AppPreferences {
        require(key in ALLOWED) { "Unknown setting: $key" }
        return AppPreferences(JsonObject(values + (key to JsonPrimitive(value))))
    }

    /** Restores mode, palette, text size and background defaults; every other stored key is kept. */
    fun resetAppearance(): AppPreferences = AppPreferences(JsonObject(values - APPEARANCE_KEYS))

    companion object {
        const val UNIT = "unit"
        const val THEME = "theme"
        const val LOCALE = "locale"
        const val PALETTE = "palette"
        const val TEXT_SIZE = "textSize"
        const val BACKGROUND = "background"
        const val APP_GUIDE = "appGuide"
        const val WORKOUT_GUIDE = "workoutGuide"

        val APPEARANCE_KEYS: Set<String> = setOf(THEME, PALETTE, TEXT_SIZE, BACKGROUND)

        // The first value of each list is the default.
        private val ALLOWED: Map<String, List<String>> =
            mapOf(
                UNIT to listOf("kg", "lb"),
                THEME to listOf("dark", "light", "system"),
                LOCALE to AppLanguage.entries.map { it.tag },
                PALETTE to OpenTrainingPalette.entries.map { it.key },
                TEXT_SIZE to listOf(OpenTrainingTextScale.Default.key) + OpenTrainingTextScale.entries.map { it.key },
                BACKGROUND to listOf(BackdropPreset.NONE_KEY) + BackdropPreset.entries.map { it.key },
                APP_GUIDE to listOf("pending", "seen"),
                WORKOUT_GUIDE to listOf("pending", "seen"),
            )

        fun decode(payload: String): AppPreferences = AppPreferences(LibraryJson.parseToJsonElement(payload).jsonObject)
    }
}
