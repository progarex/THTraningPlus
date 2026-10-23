package dev.trainingplus.feature.workouts

import dev.trainingplus.core.model.LibraryJson
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class AppPreferences(val values: JsonObject = JsonObject(emptyMap())) {
    val unit: String get() = value("unit", "kg")
    val theme: String get() = value("theme", "dark")
    val locale: String get() = value("locale", "en")

    init {
        require(unit in setOf("kg", "lb")) { "Unsupported load unit." }
        require(theme in setOf("dark", "light", "system")) { "Unsupported appearance." }
        require(locale in setOf("en", "es")) { "Unsupported language." }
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
        require(key in setOf("unit", "theme", "locale")) { "Unknown setting: $key" }
        return AppPreferences(JsonObject(values + (key to JsonPrimitive(value))))
    }

    companion object {
        fun decode(payload: String): AppPreferences = AppPreferences(LibraryJson.parseToJsonElement(payload).jsonObject)
    }
}
