package dev.trainingplus.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppLanguage(val tag: String) {
    ENGLISH("en"),
    SPANISH("es"),
    CATALAN("ca"),
    ITALIAN("it"),
    ;

    companion object {
        fun fromTag(tag: String): AppLanguage =
            entries.firstOrNull { it.tag.equals(tag.substringBefore('-').substringBefore('_'), ignoreCase = true) } ?: ENGLISH
    }
}
